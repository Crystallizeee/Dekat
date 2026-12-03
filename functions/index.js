const { onDocumentCreated, onDocumentWritten } = require("firebase-functions/v2/firestore");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");

initializeApp();
const db = getFirestore();
const messaging = getMessaging();

function haversineMeters(lat1, lng1, lat2, lng2) {
  const R = 6371000;
  const toRad = (deg) => (deg * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLng = toRad(lng2 - lng1);
  const a =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLng / 2) ** 2;
  return 2 * R * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

function formatDistance(meters) {
  if (meters < 1000) return `${Math.round(meters)} m`;
  return `${(meters / 1000).toFixed(1)} km`;
}

async function getPartnerTokens(coupleId, excludeUid) {
  const coupleSnap = await db.collection("couples").doc(coupleId).get();
  if (!coupleSnap.exists) return [];
  const memberUids = coupleSnap.data()?.memberUids || [];
  const partnerUids = memberUids.filter((uid) => uid && uid !== excludeUid);
  if (partnerUids.length === 0) return [];

  const tokens = [];
  for (const uid of partnerUids) {
    const snap = await db.collection("users").doc(uid).collection("fcmTokens").get();
    snap.forEach((doc) => {
      const token = doc.data()?.token || doc.id;
      if (token) tokens.push({ uid, token });
    });
  }
  return tokens;
}

async function sendPushToTargets(targets, payload) {
  if (!targets.length) return;
  const tokenList = targets.map((t) => t.token);
  const res = await messaging.sendEachForMulticast({
    tokens: tokenList,
    data: {
      type: payload.type,
      title: payload.title,
      body: payload.body,
    },
    android: {
      priority: "high",
    },
  });

  // Clean up invalid/unregistered tokens
  const removals = [];
  res.responses.forEach((r, idx) => {
    if (!r.success) {
      const code = r.error?.code || "";
      if (
        code === "messaging/registration-token-not-registered" ||
        code === "messaging/invalid-registration-token"
      ) {
        const target = targets[idx];
        removals.push(
          db.collection("users").doc(target.uid).collection("fcmTokens").doc(target.token).delete()
        );
      }
    }
  });
  if (removals.length) await Promise.allSettled(removals);
}

// 1. Pesan chat baru
exports.onChatMessageCreated = onDocumentCreated(
  "couples/{coupleId}/messages/{messageId}",
  async (event) => {
    const msg = event.data?.data();
    if (!msg) return;
    const { coupleId } = event.params;
    const senderName = msg.senderName || "Pasangan";
    let body = msg.text || "";
    switch (msg.messageType) {
      case "PHOTO":
        body = body || "Mengirim foto";
        break;
      case "VOICE_NOTE":
        body = `Mengirim voice note (${msg.audioDurationSec || 0} detik)`;
        break;
      case "LOCATION_PIN":
        body = msg.locationLabel ? `Berbagi lokasi: ${msg.locationLabel}` : "Berbagi titik lokasi";
        break;
      case "SOS_ALERT":
        body = body || "Mengirim sinyal darurat SOS!";
        break;
      default:
        body = body || "Mengirim pesan baru";
    }
    const targets = await getPartnerTokens(coupleId, msg.senderId);
    await sendPushToTargets(targets, {
      type: msg.messageType === "SOS_ALERT" ? "sos" : "chat",
      title: msg.messageType === "SOS_ALERT" ? `SOS DARURAT dari ${senderName}!` : senderName,
      body,
    });
  }
);

// 2. Panggilan masuk (video / suara)
exports.onCallCreated = onDocumentCreated(
  "couples/{coupleId}/calls/{callId}",
  async (event) => {
    const call = event.data?.data();
    if (!call || call.status !== "RINGING") return;
    const { coupleId } = event.params;
    const callerName = call.callerName || "Pasangan";
    const isVideo = call.callType === "VIDEO";
    const targets = await getPartnerTokens(coupleId, call.callerId);
    await sendPushToTargets(targets, {
      type: "call",
      title: isVideo ? `Panggilan Video dari ${callerName}` : `Panggilan Suara dari ${callerName}`,
      body: "Ketuk untuk mengangkat panggilan",
    });
  }
);

// 3. SOS Darurat + Jarak Aman & Zona Aman
exports.onMemberPresenceUpdated = onDocumentWritten(
  "couples/{coupleId}/members/{memberUid}",
  async (event) => {
    const after = event.data?.after?.data();
    if (!after) return;
    const before = event.data?.before?.data() || {};
    const { coupleId, memberUid } = event.params;
    const name = after.displayName || "Pasangan";
    const targets = await getPartnerTokens(coupleId, memberUid);
    if (!targets.length) return;

    // 3a. SOS trigger
    const sosTriggered =
      after.sosActive === true &&
      (before.sosActive !== true ||
        (after.sosTriggeredAtMillis || 0) > (before.sosTriggeredAtMillis || 0));
    if (sosTriggered) {
      const place = after.locationLabel || "Lihat titik di peta";
      await sendPushToTargets(targets, {
        type: "sos",
        title: `SOS DARURAT dari ${name}!`,
        body: `Butuh bantuan segera • ${place} • Baterai ${after.batteryPercent ?? 100}%`,
      });
    }

    if (typeof after.lat !== "number" || typeof after.lng !== "number") return;

    const coupleSnap = await db.collection("couples").doc(coupleId).get();
    const couple = coupleSnap.data();
    if (!couple) return;

    const alertStateRef = db
      .collection("couples")
      .doc(coupleId)
      .collection("alertState")
      .doc(memberUid);
    const alertStateSnap = await alertStateRef.get();
    const prevState = alertStateSnap.data() || {};
    const stateUpdates = {};

    // 3b. Safe distance transition
    const partnerUid = (couple.memberUids || []).find((uid) => uid !== memberUid);
    if (couple.safeDistanceAlertEnabled !== false && partnerUid) {
      const partnerSnap = await db
        .collection("couples")
        .doc(coupleId)
        .collection("members")
        .doc(partnerUid)
        .get();
      const partner = partnerSnap.data();
      if (partner && typeof partner.lat === "number" && typeof partner.lng === "number") {
        const dist = haversineMeters(after.lat, after.lng, partner.lat, partner.lng);
        const maxDist = couple.maxSafeDistanceMeters || 5000;
        const outside = dist > maxDist;
        const wasOutside = prevState.outsideSafeDistance === true;
        if (outside !== wasOutside) {
          stateUpdates.outsideSafeDistance = outside;
          await sendPushToTargets(targets, {
            type: "safety",
            title: outside ? "Di Luar Jarak Aman" : "Kembali dalam Jarak Aman",
            body: outside
              ? `${name} berjarak ${formatDistance(dist)} darimu (batas ${formatDistance(maxDist)}).`
              : `${name} kini berada dalam jangkauan aman (${formatDistance(dist)}).`,
          });
        }
      }
    }

    // 3c. Safe zones enter/exit transitions
    const zonesSnap = await db.collection("couples").doc(coupleId).collection("safeZones").get();
    const prevZones = prevState.zones || {};
    const nextZones = { ...prevZones };
    let zonesChanged = false;

    for (const zDoc of zonesSnap.docs) {
      const zone = zDoc.data();
      const inside =
        haversineMeters(after.lat, after.lng, zone.lat, zone.lng) <= (zone.radiusMeters || 300);
      const prevInside = prevZones[zDoc.id];
      if (prevInside !== inside) {
        nextZones[zDoc.id] = inside;
        zonesChanged = true;
        if (prevInside !== undefined) {
          if (inside && zone.notifyOnEnter !== false) {
            await sendPushToTargets(targets, {
              type: "safety",
              title: `${name} Tiba di ${zone.name}`,
              body: `Pasanganmu baru saja memasuki zona aman ${zone.name}.`,
            });
          } else if (!inside && zone.notifyOnExit !== false) {
            await sendPushToTargets(targets, {
              type: "safety",
              title: `${name} Meninggalkan ${zone.name}`,
              body: `Pasanganmu baru saja keluar dari zona aman ${zone.name}.`,
            });
          }
        }
      }
    }

    if (zonesChanged) stateUpdates.zones = nextZones;
    if (Object.keys(stateUpdates).length > 0) {
      stateUpdates.updatedAt = FieldValue.serverTimestamp();
      await alertStateRef.set(stateUpdates, { merge: true });
    }
  }
);

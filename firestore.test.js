const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";
const EVE_UID = "eve_intruder_003";
const COUPLE_ID = "couple_dekat_001";
const INVITE_CODE = "DK789A";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const pastTime = (offsetMs = 2000) => new Date(Date.now() - offsetMs);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

async function seedPairedCouple() {
  const now = pastTime(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("couples").doc(COUPLE_ID).set({
      creatorUid: ALICE_UID,
      partnerUid: BOB_UID,
      memberUids: [ALICE_UID, BOB_UID],
      inviteCode: INVITE_CODE,
      maxSafeDistanceMeters: 5000,
      safeDistanceAlertEnabled: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("inviteCodes").doc(INVITE_CODE).set({
      coupleId: COUPLE_ID,
      creatorUid: ALICE_UID,
      claimed: true,
      claimedBy: BOB_UID,
      createdAt: now,
    });
  });
}

// --- 1. UNAUTHENTICATED DENIAL ---

test("Unauthenticated user: denied across all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("inviteCodes").doc(INVITE_CODE).get());
  await assertFails(unauth.collection("couples").doc(COUPLE_ID).get());
  await assertFails(
    unauth.collection("couples").doc(COUPLE_ID).collection("messages").get()
  );
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Anon",
      privacyMode: "PRECISE",
      privacyRadiusMeters: 1500,
      privacyUntilMillis: 0,
      powerMode: "BALANCED",
      autoPowerSaverEnabled: true,
      createdAt: pastTime(),
      updatedAt: pastTime(),
    })
  );
});

// --- 2. USER PROFILE & PII ISOLATION ---

test("UserProfile: owner create/update succeeds; cross-user get, list, shadow fields, future timestamps fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const t0 = pastTime(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Nadia",
      email: "nadia@example.com",
      privacyMode: "PRECISE",
      privacyRadiusMeters: 1500,
      privacyUntilMillis: 0,
      powerMode: "BALANCED",
      autoPowerSaverEnabled: true,
      createdAt: t0,
      updatedAt: t0,
    })
  );

  // Partial update allowed fields
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      privacyMode: "APPROXIMATE",
      privacyRadiusMeters: 2000,
      powerMode: "POWER_SAVER",
      updatedAt: pastTime(1000),
    })
  );

  // Cross-user PII read MUST fail
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(aliceDb.collection("users").get());

  // Shadow field injection MUST fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastTime(500),
    })
  );

  // Immutable createdAt change MUST fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastTime(500),
      updatedAt: pastTime(500),
    })
  );

  // Future timestamp MUST fail
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Raka",
      privacyMode: "PRECISE",
      privacyRadiusMeters: 1500,
      privacyUntilMillis: 0,
      powerMode: "BALANCED",
      autoPowerSaverEnabled: true,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

// --- 3. COUPLE CREATION & INVITE PAIRING ATOMIC BATCH ---

test("Couple pairing: Alice creates room+invite+presence batch; Bob joins via invite code; Eve blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const t0 = pastTime(5000);

  // Alice atomic create batch
  const createBatch = aliceDb.batch();
  createBatch.set(aliceDb.collection("couples").doc(COUPLE_ID), {
    creatorUid: ALICE_UID,
    memberUids: [ALICE_UID],
    inviteCode: INVITE_CODE,
    maxSafeDistanceMeters: 5000,
    safeDistanceAlertEnabled: true,
    createdAt: t0,
    updatedAt: t0,
  });
  createBatch.set(aliceDb.collection("inviteCodes").doc(INVITE_CODE), {
    coupleId: COUPLE_ID,
    creatorUid: ALICE_UID,
    claimed: false,
    createdAt: t0,
  });
  createBatch.set(
    aliceDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("members")
      .doc(ALICE_UID),
    {
      userId: ALICE_UID,
      coupleId: COUPLE_ID,
      displayName: "Nadia",
      privacyMode: "PRECISE",
      privacyRadiusMeters: 1500,
      privacyUntilMillis: 0,
      powerMode: "BALANCED",
      batteryPercent: 86,
      lat: -6.2088,
      lng: 106.8456,
      accuracyMeters: 18,
      locationLabel: "Jakarta Selatan",
      createdAt: t0,
      updatedAt: t0,
    }
  );
  await assertSucceeds(createBatch.commit());

  // Listing inviteCodes MUST fail (anti-scraping)
  await assertFails(bobDb.collection("inviteCodes").get());

  // Bob looks up exact invite code
  await assertSucceeds(bobDb.collection("inviteCodes").doc(INVITE_CODE).get());

  // Bob joins in an atomic batch
  const joinBatch = bobDb.batch();
  joinBatch.update(bobDb.collection("couples").doc(COUPLE_ID), {
    memberUids: [ALICE_UID, BOB_UID],
    partnerUid: BOB_UID,
    updatedAt: pastTime(2000),
  });
  joinBatch.update(bobDb.collection("inviteCodes").doc(INVITE_CODE), {
    claimed: true,
    claimedBy: BOB_UID,
  });
  joinBatch.set(
    bobDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("members")
      .doc(BOB_UID),
    {
      userId: BOB_UID,
      coupleId: COUPLE_ID,
      displayName: "Raka",
      privacyMode: "PRECISE",
      privacyRadiusMeters: 1500,
      privacyUntilMillis: 0,
      powerMode: "BALANCED",
      batteryPercent: 74,
      createdAt: pastTime(2000),
      updatedAt: pastTime(2000),
    }
  );
  await assertSucceeds(joinBatch.commit());

  // Bob can now read Alice's live presence and update safe distance settings
  await assertSucceeds(
    bobDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("members")
      .doc(ALICE_UID)
      .get()
  );
  await assertSucceeds(
    bobDb.collection("couples").doc(COUPLE_ID).update({
      maxSafeDistanceMeters: 3000,
      safeDistanceAlertEnabled: true,
      updatedAt: pastTime(1000),
    })
  );

  // Eve cannot read couple, cannot join already-full couple, cannot read presence
  await assertFails(eveDb.collection("couples").doc(COUPLE_ID).get());
  await assertFails(
    eveDb.collection("couples").doc(COUPLE_ID).update({
      memberUids: [ALICE_UID, BOB_UID, EVE_UID],
      partnerUid: EVE_UID,
      updatedAt: pastTime(500),
    })
  );
  await assertFails(
    eveDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("members")
      .doc(ALICE_UID)
      .get()
  );

  // Bob cannot overwrite Alice's presence
  await assertFails(
    bobDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("members")
      .doc(ALICE_UID)
      .update({
        privacyMode: "PRECISE",
        updatedAt: pastTime(500),
      })
  );
});

// --- 4. LOCATIONS, SAFE ZONES & CHAT MESSAGES ---

test("Subcollections: memberUids-filtered queries succeed; unfiltered queries and intruder access fail", async () => {
  await seedPairedCouple();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const now = pastTime(2000);

  // Create LocationHistoryPoint
  await assertSucceeds(
    aliceDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("locations")
      .doc("loc_001")
      .set({
        userId: ALICE_UID,
        coupleId: COUPLE_ID,
        memberUids: [ALICE_UID, BOB_UID],
        dateKey: "2026-12-02",
        lat: -6.2088,
        lng: 106.8456,
        accuracyMeters: 15,
        placeLabel: "Rumah",
        privacyApplied: "PRECISE",
        batteryPercent: 85,
        recordedAt: now,
      })
  );

  // Create SafeZone
  await assertSucceeds(
    aliceDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("safeZones")
      .doc("zone_home")
      .set({
        coupleId: COUPLE_ID,
        createdBy: ALICE_UID,
        memberUids: [ALICE_UID, BOB_UID],
        name: "Rumah Kita",
        iconType: "HOME",
        lat: -6.2088,
        lng: 106.8456,
        radiusMeters: 250,
        notifyOnEnter: true,
        notifyOnExit: true,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Bob updates SafeZone
  await assertSucceeds(
    bobDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("safeZones")
      .doc("zone_home")
      .update({
        radiusMeters: 400,
        notifyOnExit: false,
        updatedAt: pastTime(1000),
      })
  );

  // Create ChatMessage (LOCATION_PIN)
  await assertSucceeds(
    bobDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("messages")
      .doc("msg_001")
      .set({
        coupleId: COUPLE_ID,
        senderId: BOB_UID,
        senderName: "Raka",
        memberUids: [ALICE_UID, BOB_UID],
        messageType: "LOCATION_PIN",
        text: "Aku lagi di sini ya",
        lat: -6.21,
        lng: 106.85,
        locationLabel: "Kafe Senja",
        createdAt: now,
      })
  );

  // Filtered Kotlin-aligned list queries SUCCEED
  await assertSucceeds(
    bobDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("locations")
      .where("memberUids", "array-contains", BOB_UID)
      .get()
  );
  await assertSucceeds(
    bobDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("safeZones")
      .where("memberUids", "array-contains", BOB_UID)
      .get()
  );
  await assertSucceeds(
    aliceDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("messages")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );

  // Unfiltered list queries MUST FAIL
  await assertFails(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("locations").get()
  );
  await assertFails(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("safeZones").get()
  );
  await assertFails(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("messages").get()
  );

  // Intruder Eve direct get, cross-UID query & writes MUST FAIL; own-UID query leaks 0 docs
  await assertFails(
    eveDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("messages")
      .doc("msg_001")
      .get()
  );
  await assertFails(
    eveDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("messages")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );
  const eveOwnQuery = await assertSucceeds(
    eveDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("messages")
      .where("memberUids", "array-contains", EVE_UID)
      .get()
  );
  if (!eveOwnQuery.empty) {
    throw new Error("Expected empty snapshot for non-member UID query");
  }
  await assertFails(
    eveDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("messages")
      .doc("msg_eve")
      .set({
        coupleId: COUPLE_ID,
        senderId: EVE_UID,
        senderName: "Eve",
        memberUids: [EVE_UID],
        messageType: "TEXT",
        text: "Spoof",
        createdAt: now,
      })
  );

  // Invalid coordinates / oversized text / @DocumentId 'id' key MUST FAIL
  await assertFails(
    aliceDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("messages")
      .doc("msg_bad")
      .set({
        id: "msg_bad",
        coupleId: COUPLE_ID,
        senderId: ALICE_UID,
        senderName: "Nadia",
        memberUids: [ALICE_UID, BOB_UID],
        messageType: "TEXT",
        text: "Extra id key",
        createdAt: now,
      })
  );
  await assertFails(
    aliceDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("locations")
      .doc("loc_bad")
      .set({
        userId: ALICE_UID,
        coupleId: COUPLE_ID,
        memberUids: [ALICE_UID, BOB_UID],
        dateKey: "2026-12-02",
        lat: 120.0,
        lng: 106.8456,
        accuracyMeters: 15,
        privacyApplied: "PRECISE",
        batteryPercent: 85,
        recordedAt: now,
      })
  );
});

// --- 5. NEW FEATURES: SCHEDULE, SOS/CHARGING, MOMENTS, MEDIA & REACTIONS ---

test("New features: privacy schedule, charging+SOS presence, moments, chat photo/voice/reaction", async () => {
  await seedPairedCouple();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const now = pastTime(2000);

  // Privacy schedule on UserProfile
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Nadia",
      privacyMode: "PRECISE",
      privacyRadiusMeters: 1500,
      privacyUntilMillis: 0,
      privacyScheduleEnabled: true,
      privacyScheduleMode: "APPROXIMATE",
      privacyScheduleStartHour: 22,
      privacyScheduleEndHour: 6,
      powerMode: "BALANCED",
      autoPowerSaverEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Charging + SOS on MemberPresence
  await assertSucceeds(
    aliceDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("members")
      .doc(ALICE_UID)
      .set({
        userId: ALICE_UID,
        coupleId: COUPLE_ID,
        displayName: "Nadia",
        privacyMode: "PRECISE",
        privacyRadiusMeters: 1500,
        privacyUntilMillis: 0,
        powerMode: "BALANCED",
        batteryPercent: 14,
        charging: false,
        sosActive: true,
        sosTriggeredAtMillis: Date.now(),
        lat: -6.2088,
        lng: 106.8456,
        createdAt: now,
        updatedAt: now,
      })
  );

  // SharedMoment create & query
  await assertSucceeds(
    aliceDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("moments")
      .doc("mom_001")
      .set({
        coupleId: COUPLE_ID,
        createdBy: ALICE_UID,
        memberUids: [ALICE_UID, BOB_UID],
        title: "Kopi Sore Pertama",
        note: "Hujan rintik tapi hangat",
        category: "DATE",
        lat: -6.21,
        lng: 106.84,
        placeLabel: "Kemang, Jakarta",
        dateKey: "2026-12-02",
        createdAt: now,
      })
  );
  await assertSucceeds(
    bobDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("moments")
      .where("memberUids", "array-contains", BOB_UID)
      .get()
  );
  await assertFails(
    eveDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("moments")
      .doc("mom_001")
      .get()
  );

  // Photo + Voice Note + SOS chat & partner reaction update
  await assertSucceeds(
    aliceDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("messages")
      .doc("msg_photo")
      .set({
        coupleId: COUPLE_ID,
        senderId: ALICE_UID,
        senderName: "Nadia",
        memberUids: [ALICE_UID, BOB_UID],
        messageType: "PHOTO",
        text: "Foto momen",
        mediaBase64: "iVBORw0KGgoAAAANSUhEUg==",
        createdAt: now,
      })
  );
  await assertSucceeds(
    bobDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("messages")
      .doc("msg_photo")
      .update({
        reaction: "❤️",
      })
  );
  // Partner cannot alter message text while reacting
  await assertFails(
    bobDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("messages")
      .doc("msg_photo")
      .update({
        text: "Edited by Bob",
        reaction: "👍",
      })
  );
});

// --- 6. WEBRTC VIDEO/VOICE CALL SIGNALING ---

test("WebRTC calls & ICE candidates: couple members negotiate call; intruders blocked", async () => {
  await seedPairedCouple();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const now = pastTime(2000);

  // Alice starts a VIDEO call with offerSdp
  await assertSucceeds(
    aliceDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("calls")
      .doc("call_001")
      .set({
        coupleId: COUPLE_ID,
        memberUids: [ALICE_UID, BOB_UID],
        callerId: ALICE_UID,
        callerName: "Nadia",
        callType: "VIDEO",
        status: "RINGING",
        offerSdp: "v=0\r\no=- 12345 2 IN IP4 127.0.0.1\r\n",
        createdAt: now,
        updatedAt: now,
      })
  );

  // Bob queries calls using memberUids filter
  await assertSucceeds(
    bobDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("calls")
      .where("memberUids", "array-contains", BOB_UID)
      .get()
  );

  // Bob answers with answerSdp & CONNECTED
  await assertSucceeds(
    bobDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("calls")
      .doc("call_001")
      .update({
        calleeId: BOB_UID,
        status: "CONNECTED",
        answerSdp: "v=0\r\no=- 67890 2 IN IP4 127.0.0.1\r\n",
        updatedAt: pastTime(500),
      })
  );

  // Alice adds an ICE candidate
  await assertSucceeds(
    aliceDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("calls")
      .doc("call_001")
      .collection("candidates")
      .doc("cand_001")
      .set({
        coupleId: COUPLE_ID,
        callId: "call_001",
        senderId: ALICE_UID,
        memberUids: [ALICE_UID, BOB_UID],
        sdpMid: "0",
        sdpMLineIndex: 0,
        candidate: "candidate:1 1 UDP 2122252543 192.168.1.5 54321 typ host",
        createdAt: now,
      })
  );

  // Bob reads candidates via memberUids filter
  await assertSucceeds(
    bobDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("calls")
      .doc("call_001")
      .collection("candidates")
      .where("memberUids", "array-contains", BOB_UID)
      .get()
  );

  // Intruder Eve is denied call get, candidate get, and call creation
  await assertFails(
    eveDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("calls")
      .doc("call_001")
      .get()
  );
  await assertFails(
    eveDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("calls")
      .doc("call_001")
      .collection("candidates")
      .doc("cand_001")
      .get()
  );
  await assertFails(
    eveDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("calls")
      .doc("call_eve")
      .set({
        coupleId: COUPLE_ID,
        memberUids: [EVE_UID],
        callerId: EVE_UID,
        callerName: "Eve",
        callType: "VIDEO",
        status: "RINGING",
        createdAt: now,
        updatedAt: now,
      })
  );
});


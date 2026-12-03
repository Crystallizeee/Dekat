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

  // Eve cannot read couple, cannot probe non-existent couple, cannot join already-full couple, cannot read presence
  await assertFails(eveDb.collection("couples").doc(COUPLE_ID).get());
  await assertFails(eveDb.collection("couples").doc("missing_couple_id").get());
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

  // Owner with a stale/missing coupleId in their own profile gets an empty doc instead of PERMISSION_DENIED
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Nadia",
      coupleId: "stale_missing_couple",
      privacyMode: "PRECISE",
      privacyRadiusMeters: 1500,
      privacyUntilMillis: 0,
      powerMode: "BALANCED",
      autoPowerSaverEnabled: true,
      createdAt: t0,
      updatedAt: t0,
    })
  );
  const missingSnap = await assertSucceeds(
    aliceDb.collection("couples").doc("stale_missing_couple").get()
  );
  if (missingSnap.exists) {
    throw new Error("Expected missing couple doc to not exist");
  }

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

// --- 7. COUPLE MINI-GAMES: SEBERAPA KENAL & TEBAK GAMBAR LIVE ---

test("Couple mini-games: quizRounds & drawRounds enforce member access and player role isolation", async () => {
  await seedPairedCouple();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const now = pastTime(2000);

  // 1. Seberapa Kenal: Alice starts a round
  const quizRefAlice = aliceDb
    .collection("couples")
    .doc(COUPLE_ID)
    .collection("quizRounds")
    .doc("quiz_001");
  await assertSucceeds(
    quizRefAlice.set({
      coupleId: COUPLE_ID,
      memberUids: [ALICE_UID, BOB_UID],
      createdBy: ALICE_UID,
      category: "KENCAN",
      questionId: "kencan_01",
      questionText: "Malam minggu paling ideal menurutmu?",
      optionA: "Nonton film sambil pelukan di rumah",
      optionB: "Kulineran malam cari jajanan kaki lima",
      player1Uid: ALICE_UID,
      player1Answer: "A",
      player2Uid: BOB_UID,
      roundNumber: 1,
      status: "PLAYING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob queries quizRounds with memberUids filter
  await assertSucceeds(
    bobDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("quizRounds")
      .where("memberUids", "array-contains", BOB_UID)
      .get()
  );

  // Bob CANNOT spoof Alice's answer
  await assertFails(
    bobDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("quizRounds")
      .doc("quiz_001")
      .update({
        player1Answer: "B",
        updatedAt: pastTime(1000),
      })
  );

  // Bob submits his own answer and reveals the round
  await assertSucceeds(
    bobDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("quizRounds")
      .doc("quiz_001")
      .update({
        player2Uid: BOB_UID,
        player2Answer: "A",
        status: "REVEALED",
        updatedAt: pastTime(1000),
      })
  );

  // 2. Tebak Gambar Live: Alice creates a drawing round
  const drawRefAlice = aliceDb
    .collection("couples")
    .doc(COUPLE_ID)
    .collection("drawRounds")
    .doc("draw_001");
  await assertSucceeds(
    drawRefAlice.set({
      coupleId: COUPLE_ID,
      memberUids: [ALICE_UID, BOB_UID],
      drawerUid: ALICE_UID,
      drawerName: "Nadia",
      guesserUid: BOB_UID,
      secretWord: "Kopi Susu",
      hintCategory: "Makanan & Minuman",
      strokesJson: "",
      guessCount: 0,
      status: "DRAWING",
      roundEndsAtMillis: Date.now() + 60000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice updates strokes live
  await assertSucceeds(
    drawRefAlice.update({
      strokesJson: "#C85A3F|6|0.200,0.300;0.400,0.500",
      updatedAt: pastTime(1000),
    })
  );

  // Bob CANNOT overwrite drawer's strokes
  await assertFails(
    bobDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("drawRounds")
      .doc("draw_001")
      .update({
        strokesJson: "",
        updatedAt: pastTime(900),
      })
  );

  // Bob submits winning guess
  await assertSucceeds(
    bobDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("drawRounds")
      .doc("draw_001")
      .update({
        guesserUid: BOB_UID,
        lastGuess: "kopi susu",
        lastGuessBy: BOB_UID,
        guessCount: 1,
        winnerUid: BOB_UID,
        status: "GUESSED",
        updatedAt: pastTime(800),
      })
  );

  // Intruder Eve is denied both game subcollections
  await assertFails(
    eveDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("quizRounds")
      .doc("quiz_001")
      .get()
  );
  await assertFails(
    eveDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("drawRounds")
      .doc("draw_001")
      .get()
  );
  await assertFails(
    eveDb
      .collection("couples")
      .doc(COUPLE_ID)
      .collection("quizRounds")
      .get()
  );
});

// --- 8. COUPLE HUB: PET, POLAROID, WHEEL, DAILY QUESTION, SPECIAL DATES, BUCKET LIST ---

test("Couple Hub subcollections: members collaborate securely; role isolation & intruder blocks hold", async () => {
  await seedPairedCouple();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const now = pastTime(2000);

  // 1. Couple Pet create, care update & dog bed shop purchase/equip
  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("petState").doc("main").set({
      coupleId: COUPLE_ID,
      memberUids: [ALICE_UID, BOB_UID],
      name: "Boba",
      species: "DOG",
      hunger: 75,
      happiness: 80,
      energy: 85,
      xp: 20,
      level: 1,
      coins: 120,
      ownedBeds: ["NONE"],
      equippedBedId: "NONE",
      lastActionText: "Nadia mengadopsi Boba",
      lastActionBy: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("couples").doc(COUPLE_ID).collection("petState").doc("main").update({
      hunger: 95,
      happiness: 90,
      xp: 45,
      coins: 52,
      ownedBeds: ["NONE", "DONUT_PLUSH"],
      equippedBedId: "DONUT_PLUSH",
      lastActionText: "Raka membelikan Kasur Donat Empuk untuk Boba",
      lastActionBy: BOB_UID,
      updatedAt: pastTime(1000),
    })
  );
  // Completing a pet walk updates totalWalks, totalWalkMeters, lastWalkPlace & rewards
  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("petState").doc("main").update({
      energy: 65,
      happiness: 100,
      cleanliness: 70,
      xp: 85,
      coins: 97,
      totalWalks: 1,
      totalWalkMeters: 200,
      lastWalkPlace: "Pantai Senja",
      lastActionText: "Nadia mengajak Boba jalan-jalan ke Pantai Senja (200m)",
      lastActionBy: ALICE_UID,
      updatedAt: pastTime(950),
    })
  );
  // Giving Boba a bath restores cleanliness to 100 and increments totalBaths
  await assertSucceeds(
    bobDb.collection("couples").doc(COUPLE_ID).collection("petState").doc("main").update({
      cleanliness: 100,
      happiness: 100,
      xp: 113,
      level: 2,
      coins: 120,
      totalBaths: 1,
      lastActionText: "Raka memandikan Boba pakai Shampo Lavender (+23 Koin)",
      lastActionBy: BOB_UID,
      updatedAt: pastTime(920),
    })
  );
  // Invalid bed ID, negative coins, negative walk meters, or out-of-bounds cleanliness/baths MUST fail
  await assertFails(
    bobDb.collection("couples").doc(COUPLE_ID).collection("petState").doc("main").update({
      equippedBedId: "INVALID_BED",
      updatedAt: pastTime(900),
    })
  );
  await assertFails(
    bobDb.collection("couples").doc(COUPLE_ID).collection("petState").doc("main").update({
      coins: -10,
      updatedAt: pastTime(900),
    })
  );
  await assertFails(
    bobDb.collection("couples").doc(COUPLE_ID).collection("petState").doc("main").update({
      totalWalkMeters: -50,
      updatedAt: pastTime(900),
    })
  );
  await assertFails(
    bobDb.collection("couples").doc(COUPLE_ID).collection("petState").doc("main").update({
      cleanliness: 120,
      updatedAt: pastTime(900),
    })
  );
  await assertFails(
    bobDb.collection("couples").doc(COUPLE_ID).collection("petState").doc("main").update({
      totalBaths: -1,
      updatedAt: pastTime(900),
    })
  );

  // 2. Polaroid Memory create & member query
  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("polaroids").doc("pol_001").set({
      coupleId: COUPLE_ID,
      createdBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      title: "Senja di Ancol",
      story: "Angin laut sejuk banget sambil makan jagung bakar.",
      dateLabel: "2 Des 2026",
      moodTag: "Romantis",
      rotationDeg: -2.5,
      createdAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("couples").doc(COUPLE_ID).collection("polaroids").where("memberUids", "array-contains", BOB_UID).get()
  );

  // 3. Spin the Wheel record
  await assertSucceeds(
    bobDb.collection("couples").doc(COUPLE_ID).collection("wheelSpins").doc("spin_001").set({
      coupleId: COUPLE_ID,
      spunBy: BOB_UID,
      spunByName: "Raka",
      memberUids: [ALICE_UID, BOB_UID],
      category: "MAKAN",
      options: ["Ramen", "Sate", "Sushi", "Bakso"],
      winnerOption: "Ramen",
      createdAt: now,
    })
  );

  // 4. Daily Question secret answer + partner answer + anti-spoof
  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("dailyQuestions").doc("2026-12-02").set({
      coupleId: COUPLE_ID,
      memberUids: [ALICE_UID, BOB_UID],
      dateKey: "2026-12-02",
      questionId: "dq_01",
      questionText: "Hal kecil apa dari pasanganmu yang paling kamu syukuri hari ini?",
      player1Uid: ALICE_UID,
      player1Answer: "Selalu ingat tanya sudah makan belum.",
      player2Uid: BOB_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("couples").doc(COUPLE_ID).collection("dailyQuestions").doc("2026-12-02").update({
      player1Answer: "Spoofed!",
      updatedAt: pastTime(900),
    })
  );
  await assertSucceeds(
    bobDb.collection("couples").doc(COUPLE_ID).collection("dailyQuestions").doc("2026-12-02").update({
      player2Uid: BOB_UID,
      player2Answer: "Senyumanmu waktu video call tadi malam.",
      updatedAt: pastTime(800),
    })
  );

  // 5. Special Dates (Anniversary Counter)
  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("specialDates").doc("evt_anniv").set({
      coupleId: COUPLE_ID,
      createdBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      title: "Hari Jadian Kita",
      eventType: "ANNIVERSARY",
      dateKey: "2025-06-14",
      recurringYearly: true,
      primaryAnniversary: true,
      note: "Awal cerita kita berdua",
      createdAt: now,
      updatedAt: now,
    })
  );

  // 6. Bucket List create & partner toggle completed
  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("bucketItems").doc("bkt_001").set({
      coupleId: COUPLE_ID,
      createdBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      title: "Piknik sore di Kebun Raya Bogor",
      category: "KENCAN",
      note: "Bawa kopi dan sandwich buatan sendiri",
      completed: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("couples").doc(COUPLE_ID).collection("bucketItems").doc("bkt_001").update({
      completed: true,
      completedBy: BOB_UID,
      completedDateLabel: "2 Des 2026",
      updatedAt: pastTime(700),
    })
  );

  // Intruder Eve blocked across all 6 new subcollections
  await assertFails(eveDb.collection("couples").doc(COUPLE_ID).collection("petState").doc("main").get());
  await assertFails(eveDb.collection("couples").doc(COUPLE_ID).collection("polaroids").doc("pol_001").get());
  await assertFails(eveDb.collection("couples").doc(COUPLE_ID).collection("wheelSpins").doc("spin_001").get());
  await assertFails(eveDb.collection("couples").doc(COUPLE_ID).collection("dailyQuestions").doc("2026-12-02").get());
  await assertFails(eveDb.collection("couples").doc(COUPLE_ID).collection("specialDates").doc("evt_anniv").get());
  await assertFails(eveDb.collection("couples").doc(COUPLE_ID).collection("bucketItems").doc("bkt_001").get());
});




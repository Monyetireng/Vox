const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfilePayload(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    displayName: "Alice Gamer",
    photoUrl: "https://example.com/avatar.png",
    targetOverlayApp: "Discord",
    calibratedVocalTone: "Tenor Hangat",
    calibratedPitchHz: 145,
    calibratedResonance: "Studio Crisp",
    calibratedNoiseDb: -48,
    autoAdaptationEnabled: true,
    createdAt: now,
    updatedAt: now,
  };
}

function validPresetPayload(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    name: "Cyber Radio",
    description: "Suara radio taktis untuk game FPS",
    iconName: "radio",
    pitch: 0.95,
    formant: -2.5,
    echoDelay: 120,
    reverbDecay: 0.25,
    distortion: 0.35,
    customCreated: true,
    createdAt: now,
    updatedAt: now,
  };
}

function validStatPayload(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    dayOfWeek: "Jumat",
    durationSeconds: 45,
    presetName: "Cyber Radio",
    appsOverlaid: "Discord",
    createdAt: now,
  };
}

function validPluginPayload(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    name: "Tactical Walkie Filter",
    description: "Bandpass komunikasi radio jarak jauh",
    developer: "AuraBrain Gemini AI",
    algorithmType: "MEGAPHONE_BANDPASS",
    param1: 0.72,
    param2: 0.45,
    pluginEnabled: true,
    createdAt: now,
    updatedAt: now,
  };
}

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

test("Unauthenticated users cannot read or write any AuraVoice collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("presets").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("presets")
      .doc("preset_1")
      .set(validPresetPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("usageStats").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("dspPlugins").get()
  );
});

test("User profile: owner create, partial update, cross-user denial, and immutable field checks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, created))
  );

  // Partial update matching Kotlin FirestoreVoiceRepository.updateProfilePreferences
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      targetOverlayApp: "PUBG Mobile",
      calibratedVocalTone: "Bariton Jernih",
      calibratedPitchHz: 118,
      calibratedResonance: "Tactical Bright",
      calibratedNoiseDb: -54,
      autoAdaptationEnabled: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hijack" })
  );

  // Reject ghost field & immutable createdAt tampering
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set(
      validProfilePayload(BOB_UID, new Date(Date.now() + 60000))
    )
  );
});

test("Cloud presets: Kotlin-mirrored create, query, delete, and bounds enforcement", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const alicePresets = aliceDb.collection("users").doc(ALICE_UID).collection("presets");

  await assertSucceeds(alicePresets.doc("p_1").set(validPresetPayload(ALICE_UID)));

  // Mirror repository query: orderBy("createdAt", "desc")
  await assertSucceeds(alicePresets.orderBy("createdAt", "desc").get());

  // Cross-user read/list/delete denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("presets").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("presets").doc("p_1").delete()
  );

  // Reject redundant @DocumentId `id` field inside document body
  const withId = { ...validPresetPayload(ALICE_UID), id: "p_2" };
  await assertFails(alicePresets.doc("p_2").set(withId));

  // Reject out-of-range pitch (> 2.0)
  const badPitch = { ...validPresetPayload(ALICE_UID), pitch: 5.5 };
  await assertFails(alicePresets.doc("p_3").set(badPitch));

  // Owner delete succeeds
  await assertSucceeds(alicePresets.doc("p_1").delete());
});

test("Usage stats: create and query succeed for owner; updates blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const aliceStats = aliceDb.collection("users").doc(ALICE_UID).collection("usageStats");

  await assertSucceeds(aliceStats.doc("s_1").set(validStatPayload(ALICE_UID)));
  await assertSucceeds(aliceStats.orderBy("createdAt", "desc").limit(50).get());

  // Stats are append-only (update denied)
  await assertFails(aliceStats.doc("s_1").update({ durationSeconds: 999 }));
});

test("DSP plugins: create, param update, enum validation, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const alicePlugins = aliceDb.collection("users").doc(ALICE_UID).collection("dspPlugins");

  await assertSucceeds(alicePlugins.doc("ai_sdk_1").set(validPluginPayload(ALICE_UID)));
  await assertSucceeds(alicePlugins.orderBy("createdAt", "desc").get());

  // Mirror Kotlin updateCloudDspPlugin
  await assertSucceeds(
    alicePlugins.doc("ai_sdk_1").update({
      pluginEnabled: false,
      param1: 0.88,
      param2: 0.31,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject unknown algorithm enum
  const badAlgo = { ...validPluginPayload(ALICE_UID), algorithmType: "ARBITRARY_EXEC" };
  await assertFails(alicePlugins.doc("ai_sdk_bad").set(badAlgo));

  // Reject cross-user list
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("dspPlugins").get()
  );
});

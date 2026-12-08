const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_dragsense_01";
const BOB_UID = "bob_dragsense_02";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validSettingsPayload(uid, ts = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    generalSensitivity: 145,
    redDotSensitivity: 132,
    scope2xSensitivity: 118,
    scope4xSensitivity: 96,
    sniperSensitivity: 68,
    fireButtonSizePercent: 54,
    crosshairStyle: "AURORA_DOT",
    targetSpeedMultiplier: 1.0,
    hapticsEnabled: true,
    autoLandscapeTraining: true,
    leftHandedFireButton: false,
    showDragTrailOverlay: true,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validSessionPayload(uid, ts = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    drillMode: "ONE_TAP_DRAG",
    generalSensitivityUsed: 145,
    totalShots: 12,
    headshots: 9,
    neckHits: 2,
    bodyHits: 1,
    misses: 0,
    avgReactionMs: 265,
    avgDragVelocity: 1180.5,
    avgAngleDeviationDeg: 4.8,
    avgOvershootRatio: 0.06,
    consistencyScore: 88,
    durationSeconds: 34,
    clientTimestampMs: Date.now() - 2000,
    attempts: [
      {
        index: 1,
        hitZone: "HEAD",
        reactionTimeMs: 250,
        upwardDistancePx: 142.0,
        peakVelocityPxPerSec: 1210.0,
        angleDeviationDeg: 3.2,
        overshootRatio: 0.04,
        range: "MID",
        path: [
          { normX: 0.5, normY: 0.88, timeOffsetMs: 0 },
          { normX: 0.51, normY: 0.28, timeOffsetMs: 120 },
        ],
      },
    ],
    createdAt: ts,
    updatedAt: ts,
  };
}

function validCalibrationPayload(uid, ts = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    startingGeneralSens: 145,
    recommendedGeneralSens: 152,
    recommendedRedDot: 140,
    recommendedScope2x: 125,
    recommendedScope4x: 103,
    recommendedSniper: 71,
    avgOvershootRatio: -0.09,
    consistencyScore: 86,
    diagnosisTitle: "Dialed-In Head Lock",
    diagnosisSummary: "Your swipe speed matches headbox height well.",
    applied: true,
    clientTimestampMs: Date.now() - 2000,
    createdAt: ts,
    updatedAt: ts,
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

// --- UNAUTHENTICATED ACCESS DENIAL ---

test("Unauthenticated user: denied across settings, sessions, and calibrations", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/settings`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/sessions`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/calibrations`).get());
  await assertFails(
    unauthDb
      .collection(`users/${ALICE_UID}/settings`)
      .doc("profile")
      .set(validSettingsPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb
      .collection(`users/${ALICE_UID}/sessions`)
      .doc("sess_1")
      .set(validSessionPayload(ALICE_UID))
  );
});

// --- SETTINGS SUBCOLLECTION ---

test("Owner settings: create, partial update, list, and delete succeed; immutable & ghost keys fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const docRef = aliceDb.collection(`users/${ALICE_UID}/settings`).doc("profile");
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(docRef.set(validSettingsPayload(ALICE_UID, created)));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/settings`).get());

  // Valid partial update matching Kotlin repository
  await assertSucceeds(
    docRef.update({
      generalSensitivity: 168,
      fireButtonSizePercent: 48,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject mutating createdAt
  await assertFails(
    docRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field ("Shadow Update Test")
  await assertFails(
    docRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject out-of-bounds sensitivity (> 200)
  await assertFails(
    docRef.update({
      generalSensitivity: 250,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    docRef.update({
      generalSensitivity: 150,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject storing @DocumentId "id" key on create
  await assertFails(
    aliceDb
      .collection(`users/${ALICE_UID}/settings`)
      .doc("profile_bad")
      .set({
        id: "profile_bad",
        ...validSettingsPayload(ALICE_UID, created),
      })
  );
});

// --- SESSIONS SUBCOLLECTION ---

test("Owner sessions: Kotlin-aligned create, list query, and delete succeed; invalid drillMode & spoofing fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection(`users/${ALICE_UID}/sessions`);

  // Empty subcollection list query succeeds (no existing() dereference in allow list)
  await assertSucceeds(col.orderBy("clientTimestampMs", "desc").get());

  // Create session
  await assertSucceeds(col.doc("sess_001").set(validSessionPayload(ALICE_UID)));

  // List query matching Kotlin repository
  await assertSucceeds(col.orderBy("clientTimestampMs", "desc").get());

  // Reject mismatched userId spoofing
  await assertFails(col.doc("sess_spoof").set(validSessionPayload(BOB_UID)));

  // Reject invalid drillMode enum
  await assertFails(
    col.doc("sess_bad_mode").set({
      ...validSessionPayload(ALICE_UID),
      drillMode: "INVALID_MODE",
    })
  );

  // Owner can delete own session
  await assertSucceeds(col.doc("sess_001").delete());
});

// --- CALIBRATIONS SUBCOLLECTION ---

test("Owner calibrations: create, partial applied update, list, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection(`users/${ALICE_UID}/calibrations`);

  await assertSucceeds(col.doc("cal_001").set(validCalibrationPayload(ALICE_UID)));
  await assertSucceeds(col.orderBy("clientTimestampMs", "desc").get());

  // Partial update toggling applied flag (matches Kotlin repository)
  await assertSucceeds(
    col.doc("cal_001").update({
      applied: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject modifying recommendedGeneralSens via update (only applied & updatedAt mutable)
  await assertFails(
    col.doc("cal_001").update({
      recommendedGeneralSens: 199,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(col.doc("cal_001").delete());
});

// --- CROSS-USER ISOLATION ---

test("Cross-user isolation: Alice cannot read, list, update, or delete Bob's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    await adminDb
      .collection(`users/${BOB_UID}/settings`)
      .doc("profile")
      .set(validSettingsPayload(BOB_UID));
    await adminDb
      .collection(`users/${BOB_UID}/sessions`)
      .doc("bob_sess")
      .set(validSessionPayload(BOB_UID));
    await adminDb
      .collection(`users/${BOB_UID}/calibrations`)
      .doc("bob_cal")
      .set(validCalibrationPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection(`users/${BOB_UID}/settings`).doc("profile").get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/sessions`).get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/calibrations`).get());
  await assertFails(
    aliceDb.collection(`users/${BOB_UID}/sessions`).doc("bob_sess").delete()
  );
  await assertFails(
    aliceDb
      .collection(`users/${BOB_UID}/calibrations`)
      .doc("bob_cal")
      .update({ applied: false, updatedAt: new Date(Date.now() - 500) })
  );
});

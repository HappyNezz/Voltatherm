const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

test("Unauthenticated user: cannot read or write any user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("telemetry_snapshots").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("alert_events").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("alert_preferences").doc("default").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("telemetry_snapshots").doc("snap_1").set({
      userId: ALICE_UID,
      deviceName: "Pixel 9",
      tempCelsius: 34.5,
      batteryPercent: 80,
      voltageMilliVolts: 4180,
      healthStatus: "GOOD",
      chargingStatus: "CHARGING",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner: telemetry snapshot create, partial note update, query, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("telemetry_snapshots").doc("snap_1").set({
      userId: ALICE_UID,
      deviceName: "Pixel 9",
      tempCelsius: 36.2,
      batteryPercent: 74,
      voltageMilliVolts: 4120,
      currentMilliAmps: 1450,
      healthStatus: "GOOD",
      chargingStatus: "CHARGING",
      note: "Fast charge check",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("telemetry_snapshots").doc("snap_1").update({
      note: "Updated label",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("telemetry_snapshots").orderBy("createdAt", "desc").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("telemetry_snapshots").doc("snap_1").delete()
  );
});

test("Security bounds: reject ghost fields, immutable mutation, future timestamps, and out-of-range metrics", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Reject @DocumentId 'id' or ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("telemetry_snapshots").doc("snap_bad_id").set({
      id: "snap_bad_id",
      userId: ALICE_UID,
      deviceName: "Pixel 9",
      tempCelsius: 35.0,
      batteryPercent: 60,
      voltageMilliVolts: 4000,
      healthStatus: "GOOD",
      chargingStatus: "DISCHARGING",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject tampered future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("telemetry_snapshots").doc("snap_future").set({
      userId: ALICE_UID,
      deviceName: "Pixel 9",
      tempCelsius: 35.0,
      batteryPercent: 60,
      voltageMilliVolts: 4000,
      healthStatus: "GOOD",
      chargingStatus: "DISCHARGING",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject out-of-range battery percent
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("telemetry_snapshots").doc("snap_pct").set({
      userId: ALICE_UID,
      deviceName: "Pixel 9",
      tempCelsius: 35.0,
      batteryPercent: 140,
      voltageMilliVolts: 4000,
      healthStatus: "GOOD",
      chargingStatus: "DISCHARGING",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Create valid doc then reject immutable createdAt update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("telemetry_snapshots").doc("snap_ok").set({
      userId: ALICE_UID,
      deviceName: "Pixel 9",
      tempCelsius: 35.0,
      batteryPercent: 60,
      voltageMilliVolts: 4000,
      healthStatus: "GOOD",
      chargingStatus: "DISCHARGING",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("telemetry_snapshots").doc("snap_ok").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Alert events & alert preferences: owner create/update succeed, cross-user access denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("alert_events").doc("evt_1").set({
      userId: ALICE_UID,
      deviceName: "Pixel 9",
      category: "HIGH_TEMPERATURE",
      severity: "WARNING",
      title: "High Battery Temperature",
      message: "Battery warmed to 41.2°C",
      valueSnapshot: "41.2°C",
      acknowledged: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("alert_events").doc("evt_1").update({
      acknowledged: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("alert_preferences").doc("default").set({
      userId: ALICE_UID,
      unit: "CELSIUS",
      highTempEnabled: true,
      highTempThresholdCelsius: 40.0,
      criticalTempEnabled: true,
      criticalTempThresholdCelsius: 45.0,
      lowBatteryEnabled: true,
      lowBatteryThresholdPercent: 20,
      chargeLimitEnabled: false,
      chargeLimitPercent: 80,
      healthFaultAlertEnabled: true,
      thermalThrottleAlertEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user read & write must fail
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("alert_events").doc("evt_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("alert_events").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("telemetry_snapshots").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("alert_preferences").doc("default").update({
      highTempThresholdCelsius: 50.0,
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

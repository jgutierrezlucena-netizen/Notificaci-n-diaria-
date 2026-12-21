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

test("Unauthenticated user cannot read or write user profiles or payment days", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("paymentDays").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("paymentDays").doc("2026-12-21").set({
      userId: ALICE_UID,
      dateIso: "2026-12-21",
      status: "PAID",
      sample: false,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create and partially update UserProfile with schedule preferences", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      scheduleMode: "WEEKDAYS",
      selectedWeekdays: [1, 2, 3, 4, 5],
      selectedMonthDays: [],
      sampleSeeded: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Partial update of schedule and daily amount succeeds while preserving createdAt
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      scheduleMode: "MONTH_DAYS",
      selectedMonthDays: [1, 15, 30],
      dailyAmount: 5000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Ghost field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Tampering createdAt rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create, update, list, and delete PaymentDay entries", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Empty collection list succeeds for owner
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("paymentDays").get()
  );

  // Create PaymentDay
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("paymentDays").doc("2026-12-21").set({
      userId: ALICE_UID,
      dateIso: "2026-12-21",
      status: "PAID",
      sample: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update status + note
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("paymentDays").doc("2026-12-21").update({
      status: "UNPAID",
      note: "Pago pendiente",
      sample: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Invalid dateIso document ID mismatch rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("paymentDays").doc("2026-12-22").set({
      userId: ALICE_UID,
      dateIso: "2026-12-21",
      status: "PAID",
      sample: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Extra id field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("paymentDays").doc("2026-12-23").set({
      id: "2026-12-23",
      userId: ALICE_UID,
      dateIso: "2026-12-23",
      status: "PAID",
      sample: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("paymentDays").doc("2026-12-24").set({
      userId: ALICE_UID,
      dateIso: "2026-12-24",
      status: "PAID",
      sample: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Delete succeeds for owner
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("paymentDays").doc("2026-12-21").delete()
  );
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      scheduleMode: "WEEKDAYS",
      selectedWeekdays: [1, 2, 3, 4, 5, 6, 7],
      selectedMonthDays: [],
      sampleSeeded: true,
      createdAt: new Date(Date.now() - 5000),
      updatedAt: new Date(Date.now() - 5000),
    });
    await db.collection("users").doc(ALICE_UID).collection("paymentDays").doc("2026-12-21").set({
      userId: ALICE_UID,
      dateIso: "2026-12-21",
      status: "PAID",
      sample: false,
      createdAt: new Date(Date.now() - 5000),
      updatedAt: new Date(Date.now() - 5000),
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("paymentDays").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("paymentDays").doc("2026-12-21").update({
      status: "UNPAID",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("paymentDays").doc("2026-12-21").delete()
  );
});

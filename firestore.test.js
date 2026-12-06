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

test("Unauthenticated user: cannot read or write periods or expenses", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("periods").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("periods").doc("p1").set({
      userId: ALICE_UID,
      title: "Desember",
      initialBudget: 1500000,
      additionalIncome: 0,
      reservePercent: 10,
      mealsPerDay: 3,
      startDateEpochDay: 20420,
      endDateEpochDay: 20450,
      active: true,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner: valid Kotlin-mirrored period, expense, and income CRUD succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const periodRef = aliceDb.collection("users").doc(ALICE_UID).collection("periods").doc("period_1");

  await assertSucceeds(
    periodRef.set({
      userId: ALICE_UID,
      title: "Anggaran Desember",
      initialBudget: 2000000,
      additionalIncome: 0,
      reservePercent: 10,
      mealsPerDay: 3,
      startDateEpochDay: 20420,
      endDateEpochDay: 20450,
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List periods query (matches repository)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("periods").get()
  );

  // Partial update on period (top-up income & edit)
  await assertSucceeds(
    periodRef.update({
      additionalIncome: 300000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Create expense under existing period
  const expenseRef = periodRef.collection("expenses").doc("exp_1");
  await assertSucceeds(
    expenseRef.set({
      userId: ALICE_UID,
      periodId: "period_1",
      amount: 18000,
      note: "Makan siang warteg",
      category: "MAKAN",
      dateEpochDay: 20425,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List expenses under period (matches repository)
  await assertSucceeds(periodRef.collection("expenses").get());

  // Update expense
  await assertSucceeds(
    expenseRef.update({
      amount: 22000,
      note: "Makan siang warteg + es teh",
      category: "MAKAN",
      dateEpochDay: 20425,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Create income top-up record
  await assertSucceeds(
    periodRef.collection("incomes").doc("inc_1").set({
      userId: ALICE_UID,
      periodId: "period_1",
      amount: 300000,
      note: "Bonus freelance",
      dateEpochDay: 20425,
      createdAt: created,
    })
  );

  // Delete expense
  await assertSucceeds(expenseRef.delete());
});

test("Security bounds: reject cross-user access, ghost fields, invalid category, future timestamp, and orphan expense", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("periods").doc("p1").set({
      userId: ALICE_UID,
      title: "Gaji Bulanan",
      initialBudget: 3000000,
      additionalIncome: 0,
      reservePercent: 15,
      mealsPerDay: 3,
      startDateEpochDay: 20420,
      endDateEpochDay: 20450,
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob cannot read or write Alice's periods
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("periods").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("periods").doc("p1").delete());

  // Reject @DocumentId `id` field or ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("periods").doc("p2").set({
      id: "p2",
      userId: ALICE_UID,
      title: "Ghost ID",
      initialBudget: 1000000,
      additionalIncome: 0,
      reservePercent: 0,
      mealsPerDay: 3,
      startDateEpochDay: 20420,
      endDateEpochDay: 20450,
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("periods").doc("p1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject tampered future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("periods").doc("p1").collection("expenses").doc("e_future").set({
      userId: ALICE_UID,
      periodId: "p1",
      amount: 15000,
      note: "Kopi",
      category: "JAJAN",
      dateEpochDay: 20425,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject invalid category enum
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("periods").doc("p1").collection("expenses").doc("e_cat").set({
      userId: ALICE_UID,
      periodId: "p1",
      amount: 15000,
      note: "Kopi",
      category: "INVALID_CAT",
      dateEpochDay: 20425,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject orphan expense for non-existent period
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("periods").doc("missing_period").collection("expenses").doc("e_orphan").set({
      userId: ALICE_UID,
      periodId: "missing_period",
      amount: 15000,
      note: "Kopi",
      category: "JAJAN",
      dateEpochDay: 20425,
      createdAt: created,
      updatedAt: created,
    })
  );
});

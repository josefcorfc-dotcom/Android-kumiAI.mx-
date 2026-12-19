const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

let testEnv;

function validAuditRecord(uid, now = new Date(Date.now() - 1000)) {
  return {
    userId: uid,
    title: "Auditoría integral (86/86 PASS) · n=3000",
    category: "EVIDENCE",
    summary: "MV 29/29 · Fase 24/24 · TP 21/21 · v2.6 6/6 · Gemini 6/6",
    passedCount: 86,
    totalCount: 86,
    createdAt: now,
    updatedAt: now,
  };
}

function validCoherenceWorkspace(uid, now = new Date(Date.now() - 1000)) {
  return {
    userId: uid,
    checkedIndices: [0, 2, 5],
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

test("Unauthenticated user: denied read and write across all paths", async () => {
  const anonDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    anonDb.doc(`users/${ALICE_UID}/audit_records/rec1`).get()
  );
  await assertFails(
    anonDb
      .doc(`users/${ALICE_UID}/audit_records/rec1`)
      .set(validAuditRecord(ALICE_UID))
  );
  await assertFails(
    anonDb.doc(`users/${ALICE_UID}/workspace/coherence_state`).get()
  );
  await assertFails(
    anonDb
      .doc(`users/${ALICE_UID}/workspace/coherence_state`)
      .set(validCoherenceWorkspace(ALICE_UID))
  );
});

test("Owner CRUD, ordered query, and partial update on audit_records", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.doc(`users/${ALICE_UID}/audit_records/rec_01`);

  await assertSucceeds(ref.set(validAuditRecord(ALICE_UID)));
  await assertSucceeds(ref.get());

  // Mirrors Kotlin repository query: orderBy("createdAt", DESCENDING).limit(50)
  await assertSucceeds(
    aliceDb
      .collection(`users/${ALICE_UID}/audit_records`)
      .orderBy("createdAt", "desc")
      .limit(50)
      .get()
  );

  // Partial update matching Kotlin mutable keys
  await assertSucceeds(
    ref.update({
      title: "Auditoría revisada · n=5000",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(ref.delete());
});

test("Cross-user isolation on audit_records and workspace", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb
      .doc(`users/${ALICE_UID}/audit_records/rec_private`)
      .set(validAuditRecord(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb
      .doc(`users/${ALICE_UID}/workspace/coherence_state`)
      .set(validCoherenceWorkspace(ALICE_UID))
  );

  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/audit_records/rec_private`).get()
  );
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/audit_records`).get()
  );
  await assertFails(
    bobDb
      .doc(`users/${ALICE_UID}/audit_records/rec_forged`)
      .set(validAuditRecord(BOB_UID))
  );
  await assertFails(
    bobDb
      .doc(`users/${ALICE_UID}/audit_records/rec_private`)
      .update({ title: "Tampered", updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/audit_records/rec_private`).delete()
  );
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/workspace/coherence_state`).get()
  );
  await assertFails(
    bobDb
      .doc(`users/${ALICE_UID}/workspace/coherence_state`)
      .update({ checkedIndices: [1], updatedAt: new Date(Date.now() - 500) })
  );
});

test("Schema, bounds, immutability, and timestamp constraints on audit_records", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.doc(`users/${ALICE_UID}/audit_records/rec_strict`);

  // Reject extra @DocumentId "id" key in document payload
  await assertFails(
    ref.set({ ...validAuditRecord(ALICE_UID), id: "rec_strict" })
  );

  // Reject unknown category
  await assertFails(
    ref.set({ ...validAuditRecord(ALICE_UID), category: "UNKNOWN" })
  );

  // Reject passedCount > totalCount
  await assertFails(
    ref.set({
      ...validAuditRecord(ALICE_UID),
      passedCount: 90,
      totalCount: 86,
    })
  );

  // Reject future createdAt
  await assertFails(
    ref.set(validAuditRecord(ALICE_UID, new Date(Date.now() + 3600_000)))
  );

  // Seed valid record
  await assertSucceeds(ref.set(validAuditRecord(ALICE_UID)));

  // Reject mutating immutable userId or createdAt
  await assertFails(ref.update({ userId: BOB_UID }));
  await assertFails(ref.update({ createdAt: new Date(Date.now() - 20000) }));

  // Reject shadow update injecting ghost field
  await assertFails(
    ref.update({
      title: "Valid title",
      updatedAt: new Date(Date.now() - 500),
      ghostField: "injected",
    })
  );

  // Reject oversized title (> 120 chars)
  await assertFails(
    ref.update({
      title: "x".repeat(121),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Singleton docId, list bounds, and immutability on coherence_state", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Reject arbitrary workspace docId
  await assertFails(
    aliceDb
      .doc(`users/${ALICE_UID}/workspace/other_doc`)
      .set(validCoherenceWorkspace(ALICE_UID))
  );

  const ref = aliceDb.doc(`users/${ALICE_UID}/workspace/coherence_state`);

  // Reject list longer than 7 items
  await assertFails(
    ref.set({
      ...validCoherenceWorkspace(ALICE_UID),
      checkedIndices: [0, 1, 2, 3, 4, 5, 6, 7],
    })
  );

  // Valid create + partial update + immutability checks
  await assertSucceeds(ref.set(validCoherenceWorkspace(ALICE_UID)));
  await assertSucceeds(
    ref.update({
      checkedIndices: [0, 1, 2, 3, 4, 5, 6],
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(ref.update({ createdAt: new Date(Date.now() - 10000) }));
  await assertFails(ref.update({ userId: BOB_UID }));
  await assertSucceeds(ref.delete());
});

const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_123";
const BOB_UID = "bob_user_456";
const ADMIN_UID = "admin_x4linx_001";
const ADMIN_EMAIL = "x4linx@gmail.com";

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

test("Unauthenticated requests: denied across users and admins", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(unauthDb.collection("admins").doc(ADMIN_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Anon",
      role: "user",
      planTier: "free",
      unlimitedAccess: false,
      registrationComplete: true,
      editsCount: 0,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Standard user registration & partial update: valid Kotlin payloads succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Studio",
      email: "alice@example.com",
      role: "user",
      planTier: "free",
      unlimitedAccess: false,
      registrationComplete: true,
      editsCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Pro",
      planTier: "pro",
      editsCount: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
});

test("Security bounds: prevent self-escalation, extra @DocumentId field, future timestamps, and PII leakage", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();
  const nowPast = new Date(Date.now() - 2000);

  // Reject creating self-assigned admin role or unlimitedAccess
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Hacker Alice",
      role: "admin",
      planTier: "admin_unlimited",
      unlimitedAccess: true,
      registrationComplete: true,
      editsCount: 0,
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );

  // Reject unexpected @DocumentId "id" key or ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      id: ALICE_UID,
      userId: ALICE_UID,
      displayName: "Alice",
      role: "user",
      planTier: "free",
      unlimitedAccess: false,
      registrationComplete: true,
      editsCount: 0,
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );

  // Reject future timestamps
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      role: "user",
      planTier: "free",
      unlimitedAccess: false,
      registrationComplete: true,
      editsCount: 0,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Valid create for Alice
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      role: "user",
      planTier: "free",
      unlimitedAccess: false,
      registrationComplete: true,
      editsCount: 0,
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );

  // Reject updating own role or unlimitedAccess
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      unlimitedAccess: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "admin",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject cross-user PII read & collection listing
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());
  await assertFails(
    bobDb.collection("admins").doc(BOB_UID).set({
      uid: BOB_UID,
      email: "bob@example.com",
      label: "Fake Admin",
      grantedBy: BOB_UID,
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );
});

test("Email spoofing defense: unverified admin email is strictly rejected", async () => {
  const spoofedDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  const nowPast = new Date(Date.now() - 2000);

  await assertFails(
    spoofedDb.collection("admins").doc("spoof_uid").set({
      uid: "spoof_uid",
      email: ADMIN_EMAIL,
      label: "Spoofed",
      grantedBy: "spoof",
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );
  await assertFails(
    spoofedDb.collection("users").doc("spoof_uid").set({
      userId: "spoof_uid",
      displayName: "Spoof",
      email: ADMIN_EMAIL,
      role: "admin",
      planTier: "admin_unlimited",
      unlimitedAccess: true,
      registrationComplete: true,
      editsCount: 0,
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );
});

test("Bootstrapped verified admin: creates admin record & unlimited profile cleanly", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const nowPast = new Date(Date.now() - 2000);

  await assertSucceeds(
    adminDb.collection("admins").doc(ADMIN_UID).set({
      uid: ADMIN_UID,
      email: ADMIN_EMAIL,
      label: "Unlimited Admin",
      grantedBy: ADMIN_EMAIL,
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );

  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      displayName: "Studio Admin",
      email: ADMIN_EMAIL,
      role: "admin",
      planTier: "admin_unlimited",
      unlimitedAccess: true,
      registrationComplete: true,
      editsCount: 0,
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );

  await assertSucceeds(adminDb.collection("users").get());
  await assertSucceeds(adminDb.collection("admins").get());
});

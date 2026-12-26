const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const crypto = require("node:crypto");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const OWNER_UID = "owner_allens";
const OWNER_EMAIL = "lxkinekixl@gmail.com";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";
const ALICE_DEVICE = "K7M29P4X";
const BOB_DEVICE = "R4T8W3Y6";
const SAMPLE_CODE = "ABCD2345EFGH"; // 12 valid Base32 chars (no 0,1,I,O)
const SAMPLE_CODE_FORMATTED = "ABCD-2345-EFGH";

function sha256Hex(str) {
  return crypto.createHash("sha256").update(str, "utf8").digest("hex");
}

function makeCodeHash(uid, deviceCode, rawCode) {
  return sha256Hex(`${uid}|${deviceCode}|${rawCode}`);
}

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

function ownerDb(emailVerified = true) {
  return testEnv
    .authenticatedContext(OWNER_UID, {
      email: OWNER_EMAIL,
      email_verified: emailVerified,
    })
    .firestore();
}

function userDb(uid, email = "cliente@gmail.com", emailVerified = true) {
  return testEnv
    .authenticatedContext(uid, { email, email_verified: emailVerified })
    .firestore();
}

function basePendingPayload(uid, email, displayName, deviceCode, nowOffsetMs = 1000) {
  const ts = new Date(Date.now() - nowOffsetMs);
  return {
    userId: uid,
    email,
    displayName,
    deviceCode,
    deviceModel: "Samsung SM-A556E",
    status: "PENDING",
    planType: "NONE",
    expiresAtMillis: 0,
    activatedAtMillis: 0,
    codeExpiresAtMillis: 0,
    requestedAt: ts,
    createdAt: ts,
    updatedAt: ts,
  };
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("license_requests").get());
  await assertFails(
    unauth
      .collection("license_requests")
      .doc(ALICE_UID)
      .set(basePendingPayload(ALICE_UID, "alice@gmail.com", "Alice", ALICE_DEVICE))
  );
  await assertFails(unauth.collection("issued_codes").get());
});

test("User can create their own PENDING request, cannot spoof ACTIVE or extra fields", async () => {
  const alice = userDb(ALICE_UID, "alice@gmail.com");

  // Valid create
  await assertSucceeds(
    alice
      .collection("license_requests")
      .doc(ALICE_UID)
      .set(basePendingPayload(ALICE_UID, "alice@gmail.com", "Alice", ALICE_DEVICE))
  );

  // Reject creating ACTIVE directly
  await assertFails(
    alice.collection("license_requests").doc(ALICE_UID).set({
      ...basePendingPayload(ALICE_UID, "alice@gmail.com", "Alice", ALICE_DEVICE),
      status: "ACTIVE",
      planType: "ONE_YEAR",
    })
  );

  // Reject creating with unexpected @DocumentId `id` field
  await assertFails(
    userDb(BOB_UID, "bob@gmail.com")
      .collection("license_requests")
      .doc(BOB_UID)
      .set({
        ...basePendingPayload(BOB_UID, "bob@gmail.com", "Bob", BOB_DEVICE),
        id: BOB_UID,
      })
  );

  // Reject future timestamp
  await assertFails(
    userDb(BOB_UID, "bob@gmail.com")
      .collection("license_requests")
      .doc(BOB_UID)
      .set(basePendingPayload(BOB_UID, "bob@gmail.com", "Bob", BOB_DEVICE, -60000))
  );
});

test("Cross-user isolation and spoofed unverified owner email are denied", async () => {
  const alice = userDb(ALICE_UID, "alice@gmail.com");
  const bob = userDb(BOB_UID, "bob@gmail.com");
  const spoofedOwner = ownerDb(false); // email_verified: false

  await assertSucceeds(
    alice
      .collection("license_requests")
      .doc(ALICE_UID)
      .set(basePendingPayload(ALICE_UID, "alice@gmail.com", "Alice", ALICE_DEVICE))
  );

  // Bob cannot get or list Alice's request
  await assertFails(bob.collection("license_requests").doc(ALICE_UID).get());
  await assertFails(bob.collection("license_requests").get());

  // Bob CAN run his own filtered list query
  await assertSucceeds(
    bob.collection("license_requests").where("userId", "==", BOB_UID).get()
  );

  // Unverified owner email MUST be denied list/get/update
  await assertFails(spoofedOwner.collection("license_requests").get());
  await assertFails(spoofedOwner.collection("license_requests").doc(ALICE_UID).get());
});

test("Owner can list all requests, issue a 1-month/3-month/1-year code, and store vault record", async () => {
  const alice = userDb(ALICE_UID, "alice@gmail.com");
  const owner = ownerDb(true);
  const now = Date.now();
  const oneYearLater = now + 365 * 24 * 60 * 60 * 1000;
  const codeHash = makeCodeHash(ALICE_UID, ALICE_DEVICE, SAMPLE_CODE);

  await assertSucceeds(
    alice
      .collection("license_requests")
      .doc(ALICE_UID)
      .set(basePendingPayload(ALICE_UID, "alice@gmail.com", "Alice", ALICE_DEVICE))
  );

  // Owner lists all license requests (mirrors Kotlin query)
  await assertSucceeds(owner.collection("license_requests").get());

  // Owner issues code atomically via batch
  const batch = owner.batch();
  batch.update(owner.collection("license_requests").doc(ALICE_UID), {
    status: "CODE_ISSUED",
    planType: "ONE_YEAR",
    issuedCodeHash: codeHash,
    codeExpiresAtMillis: oneYearLater,
    expiresAtMillis: 0,
    activatedAtMillis: 0,
    updatedAt: new Date(now - 500),
  });
  batch.set(owner.collection("issued_codes").doc(codeHash), {
    targetUserId: ALICE_UID,
    targetEmail: "alice@gmail.com",
    targetDisplayName: "Alice",
    deviceCode: ALICE_DEVICE,
    formattedKey: SAMPLE_CODE_FORMATTED,
    planType: "ONE_YEAR",
    durationDays: 365,
    expiresAtMillis: oneYearLater,
    createdAt: new Date(now - 500),
    updatedAt: new Date(now - 500),
  });
  await assertSucceeds(batch.commit());

  // Alice CANNOT peek at plaintext code in issued_codes
  await assertFails(alice.collection("issued_codes").doc(codeHash).get());
  await assertFails(alice.collection("issued_codes").get());

  // Owner CAN read issued code vault
  await assertSucceeds(owner.collection("issued_codes").doc(codeHash).get());
  await assertSucceeds(
    owner.collection("issued_codes").where("targetUserId", "==", ALICE_UID).get()
  );
});

test("User can activate ONLY with exact matching code hash and cannot tamper plan or expiry", async () => {
  const alice = userDb(ALICE_UID, "alice@gmail.com");
  const owner = ownerDb(true);
  const now = Date.now();
  const oneMonthLater = now + 30 * 24 * 60 * 60 * 1000;
  const codeHash = makeCodeHash(ALICE_UID, ALICE_DEVICE, SAMPLE_CODE);

  await assertSucceeds(
    alice
      .collection("license_requests")
      .doc(ALICE_UID)
      .set(basePendingPayload(ALICE_UID, "alice@gmail.com", "Alice", ALICE_DEVICE))
  );

  await assertSucceeds(
    owner.collection("license_requests").doc(ALICE_UID).update({
      status: "CODE_ISSUED",
      planType: "ONE_MONTH",
      issuedCodeHash: codeHash,
      codeExpiresAtMillis: oneMonthLater,
      updatedAt: new Date(now - 500),
    })
  );

  // Wrong code MUST fail
  await assertFails(
    alice.collection("license_requests").doc(ALICE_UID).update({
      status: "ACTIVE",
      redeemedCode: "ZZZZ9999YYYY",
      activatedAtMillis: now,
      expiresAtMillis: oneMonthLater,
      updatedAt: new Date(now - 200),
    })
  );

  // Right code + tampered plan MUST fail
  await assertFails(
    alice.collection("license_requests").doc(ALICE_UID).update({
      status: "ACTIVE",
      redeemedCode: SAMPLE_CODE,
      planType: "LIFETIME",
      activatedAtMillis: now,
      expiresAtMillis: 0,
      updatedAt: new Date(now - 200),
    })
  );

  // Right code + tampered expiry MUST fail
  await assertFails(
    alice.collection("license_requests").doc(ALICE_UID).update({
      status: "ACTIVE",
      redeemedCode: SAMPLE_CODE,
      activatedAtMillis: now,
      expiresAtMillis: oneMonthLater + 9999999,
      updatedAt: new Date(now - 200),
    })
  );

  // Exact matching code + matching plan expiry MUST succeed!
  await assertSucceeds(
    alice.collection("license_requests").doc(ALICE_UID).update({
      status: "ACTIVE",
      redeemedCode: SAMPLE_CODE,
      activatedAtMillis: now,
      expiresAtMillis: oneMonthLater,
      updatedAt: new Date(now - 100),
    })
  );

  // Once ACTIVE, user cannot mutate plan or expiry or inject ghost fields
  await assertFails(
    alice.collection("license_requests").doc(ALICE_UID).update({
      planType: "ONE_YEAR",
      updatedAt: new Date(now - 50),
    })
  );
  await assertFails(
    alice.collection("license_requests").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(now - 50),
    })
  );
});

test("Timed ACTIVE license can be marked EXPIRED once server time passes, then re-requested", async () => {
  const alice = userDb(ALICE_UID, "alice@gmail.com");
  const pastExpiry = Date.now() - 60000;
  const created = new Date(Date.now() - 120000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("license_requests").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@gmail.com",
      displayName: "Alice",
      deviceCode: ALICE_DEVICE,
      deviceModel: "Samsung SM-A556E",
      status: "ACTIVE",
      planType: "ONE_MONTH",
      expiresAtMillis: pastExpiry,
      activatedAtMillis: pastExpiry - 30 * 86400000,
      codeExpiresAtMillis: pastExpiry,
      issuedCodeHash: makeCodeHash(ALICE_UID, ALICE_DEVICE, SAMPLE_CODE),
      redeemedCode: SAMPLE_CODE,
      requestedAt: created,
      createdAt: created,
      updatedAt: created,
    });
  });

  // Mark EXPIRED
  await assertSucceeds(
    alice.collection("license_requests").doc(ALICE_UID).update({
      status: "EXPIRED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Re-request renewal -> PENDING
  await assertSucceeds(
    alice.collection("license_requests").doc(ALICE_UID).update({
      status: "PENDING",
      requestedAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

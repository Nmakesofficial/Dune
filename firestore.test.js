const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const PARENT_UID = "parent_uid_001";
const PARENT_EMAIL = "parent@example.com";
const PARENT_EMAIL_HASH = "a".repeat(64);
const PARENT_DEVICE_1 = "dev_parent_primary_01";
const PARENT_DEVICE_2 = "dev_parent_rogue_02";
const PARENT_PUB_KEY_1 = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEprimarykeybase64data==";
const PARENT_PUB_KEY_2 = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEreplacementkeybase64==";
const CHILD_UID = "child_uid_002";
const CHILD_DEVICE_1 = "dev_child_tablet_01";
const STRANGER_UID = "stranger_uid_999";
const CODE_HASH_1 = "b".repeat(64);
const PAYLOAD_HASH_1 = "c".repeat(64);
const GENESIS_HASH = "0".repeat(64);
const ENTRY_HASH_1 = "d".repeat(64);
const RECOVERY_HASH_1 = "e".repeat(64);
const RECOVERY_HASH_2 = "f".repeat(64);

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 2000) {
  return new Date(Date.now() - msAgo);
}

function futureDate(msAhead = 60000) {
  return new Date(Date.now() + msAhead);
}

function makeFamilyPayload(created = pastDate(5000)) {
  return {
    parentUid: PARENT_UID,
    parentEmail: PARENT_EMAIL,
    parentEmailHash: PARENT_EMAIL_HASH,
    activeParentDeviceId: PARENT_DEVICE_1,
    parentDeviceName: "Pixel 9 Pro",
    parentPublicKeyBase64: PARENT_PUB_KEY_1,
    parentKeyHardwareBacked: true,
    parentKeyAlgorithm: "EC_P256_SHA256",
    parentDeviceStatus: "ACTIVE",
    recoveryCodeHash: RECOVERY_HASH_1,
    revokedDeviceCount: 0,
    protectionEnabled: false,
    securityLevel: "BALANCED",
    activePolicyVersion: 0,
    summaryEnabled: false,
    summaryShareEmail: PARENT_EMAIL,
    memberUids: [PARENT_UID],
    createdAt: created,
    updatedAt: created,
  };
}

function parentDb(emailVerified = true, email = PARENT_EMAIL) {
  return testEnv
    .authenticatedContext(PARENT_UID, { email, email_verified: emailVerified })
    .firestore();
}

function childDb() {
  return testEnv
    .authenticatedContext(CHILD_UID, {
      email: "child@example.com",
      email_verified: true,
    })
    .firestore();
}

function strangerDb(email = "stranger@example.com", emailVerified = true) {
  return testEnv
    .authenticatedContext(STRANGER_UID, { email, email_verified: emailVerified })
    .firestore();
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

test("Unauthenticated users cannot read or write any security collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("families").doc(PARENT_UID).get());
  await assertFails(unauth.collection("families").doc(PARENT_UID).set(makeFamilyPayload()));
  await assertFails(unauth.collection("pairingCodes").doc(CODE_HASH_1).get());
  await assertFails(unauth.collection("childMemberships").doc(CHILD_UID).get());
  await assertFails(unauth.collection("parentEmailLocks").doc(PARENT_EMAIL_HASH).get());
});

test("Email spoofing & unverified email blocked on parent family creation", async () => {
  await assertFails(
    parentDb(false, PARENT_EMAIL)
      .collection("families")
      .doc(PARENT_UID)
      .set(makeFamilyPayload())
  );
  await assertFails(
    parentDb(true, "other@example.com")
      .collection("families")
      .doc(PARENT_UID)
      .set(makeFamilyPayload())
  );
  // Stranger knowing parent email with unverified token cannot create under parent UID
  await assertFails(
    strangerDb(PARENT_EMAIL, false)
      .collection("families")
      .doc(PARENT_UID)
      .set(makeFamilyPayload())
  );
});

test("Single Parent Email Lock prevents duplicate family registration", async () => {
  const pDb = parentDb();
  const sDb = strangerDb();
  await assertSucceeds(
    pDb.collection("parentEmailLocks").doc(PARENT_EMAIL_HASH).set({
      parentUid: PARENT_UID,
      familyId: PARENT_UID,
      createdAt: pastDate(),
    })
  );
  // Stranger cannot claim same email hash or read parent's lock
  await assertFails(sDb.collection("parentEmailLocks").doc(PARENT_EMAIL_HASH).get());
  await assertFails(
    sDb.collection("parentEmailLocks").doc(PARENT_EMAIL_HASH).set({
      parentUid: STRANGER_UID,
      familyId: STRANGER_UID,
      createdAt: pastDate(),
    })
  );
});

test("Single Trusted Parent Device: silent replacement blocked while ACTIVE, allowed only after REVOKED", async () => {
  const pDb = parentDb();
  const created = pastDate(10000);

  await assertSucceeds(
    pDb.collection("families").doc(PARENT_UID).set(makeFamilyPayload(created))
  );

  // Reject shadow ghost field on update
  await assertFails(
    pDb.collection("families").doc(PARENT_UID).update({
      securityLevel: "STRICT",
      isVerified: true,
      updatedAt: pastDate(),
    })
  );

  // Reject future tampered timestamp
  await assertFails(
    pDb.collection("families").doc(PARENT_UID).update({
      securityLevel: "STRICT",
      updatedAt: futureDate(),
    })
  );

  // CRITICAL: Cannot replace activeParentDeviceId while current parent device is ACTIVE
  await assertFails(
    pDb.collection("families").doc(PARENT_UID).update({
      activeParentDeviceId: PARENT_DEVICE_2,
      parentDeviceName: "Second Rogue Phone",
      parentPublicKeyBase64: PARENT_PUB_KEY_2,
      updatedAt: pastDate(),
    })
  );

  // Explicit revocation transition ACTIVE -> REVOKED increments revokedDeviceCount
  await assertSucceeds(
    pDb.collection("families").doc(PARENT_UID).update({
      parentDeviceStatus: "REVOKED",
      revokedDeviceCount: 1,
      updatedAt: pastDate(1500),
    })
  );

  // While REVOKED, normal settings changes are blocked
  await assertFails(
    pDb.collection("families").doc(PARENT_UID).update({
      securityLevel: "STANDARD",
      updatedAt: pastDate(1000),
    })
  );

  // After REVOKED, high-assurance replacement with a NEW device ID and NEW public key succeeds
  await assertSucceeds(
    pDb.collection("families").doc(PARENT_UID).update({
      activeParentDeviceId: PARENT_DEVICE_2,
      parentDeviceName: "Pixel 10 Replacement",
      parentPublicKeyBase64: PARENT_PUB_KEY_2,
      parentKeyHardwareBacked: true,
      parentDeviceStatus: "ACTIVE",
      recoveryCodeHash: RECOVERY_HASH_2,
      updatedAt: pastDate(500),
    })
  );
});

test("Signed policies: monotonic anti-rollback, immutable, child read-only", async () => {
  const pDb = parentDb();
  const cDb = childDb();
  const sDb = strangerDb();
  const created = pastDate(10000);

  await assertSucceeds(
    pDb.collection("families").doc(PARENT_UID).set(makeFamilyPayload(created))
  );
  await assertSucceeds(
    pDb.collection("families").doc(PARENT_UID).update({
      memberUids: [PARENT_UID, CHILD_UID],
      updatedAt: pastDate(5000),
    })
  );

  const policyV1 = {
    familyId: PARENT_UID,
    parentUid: PARENT_UID,
    memberUids: [PARENT_UID, CHILD_UID],
    version: 1,
    protectionEnabled: true,
    securityLevel: "BALANCED",
    summaryEnabled: true,
    requireApprovalActions: ["PURCHASE", "EXTERNAL_MESSAGE"],
    rules: [
      {
        ruleId: "sys_no_purchase",
        title: "No unapproved purchases",
        category: "PURCHASES",
        enforcement: "REQUIRE_APPROVAL",
        mandatory: true,
        enabled: true,
      },
    ],
    canonicalPayload: "v1|BALANCED|true",
    payloadSha256: PAYLOAD_HASH_1,
    signatureBase64: "MEUCIQDsigdata==",
    signerDeviceId: PARENT_DEVICE_1,
    signerPublicKeyBase64: PARENT_PUB_KEY_1,
    issuedAtEpochMs: Date.now() - 4000,
    createdAt: pastDate(4000),
  };

  // Unauthorized device ID cannot publish policy
  await assertFails(
    pDb
      .collection("families")
      .doc(PARENT_UID)
      .collection("policies")
      .doc("v1")
      .set({ ...policyV1, signerDeviceId: PARENT_DEVICE_2 })
  );

  // Child cannot create policy
  await assertFails(
    cDb.collection("families").doc(PARENT_UID).collection("policies").doc("v1").set(policyV1)
  );

  // Parent creates v1 and advances activePolicyVersion to 1
  await assertSucceeds(
    pDb.collection("families").doc(PARENT_UID).collection("policies").doc("v1").set(policyV1)
  );
  await assertSucceeds(
    pDb.collection("families").doc(PARENT_UID).update({
      protectionEnabled: true,
      activePolicyVersion: 1,
      updatedAt: pastDate(3000),
    })
  );

  // Anti-rollback: cannot downgrade activePolicyVersion to 0 or publish duplicate v1
  await assertFails(
    pDb.collection("families").doc(PARENT_UID).update({
      activePolicyVersion: 0,
      updatedAt: pastDate(2000),
    })
  );
  await assertFails(
    pDb
      .collection("families")
      .doc(PARENT_UID)
      .collection("policies")
      .doc("v1_dup")
      .set({ ...policyV1, version: 1 })
  );

  // Immutable: parent and child cannot update or delete policy v1
  await assertFails(
    pDb
      .collection("families")
      .doc(PARENT_UID)
      .collection("policies")
      .doc("v1")
      .update({ protectionEnabled: false })
  );
  await assertFails(
    cDb.collection("families").doc(PARENT_UID).collection("policies").doc("v1").delete()
  );

  // Paired child can query with memberUids filter; stranger cannot read
  await assertSucceeds(
    cDb
      .collection("families")
      .doc(PARENT_UID)
      .collection("policies")
      .where("memberUids", "array-contains", CHILD_UID)
      .get()
  );
  await assertFails(
    sDb.collection("families").doc(PARENT_UID).collection("policies").doc("v1").get()
  );

  // Child cannot modify family settings or promote themselves
  await assertFails(
    cDb.collection("families").doc(PARENT_UID).update({
      protectionEnabled: false,
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    cDb.collection("families").doc(PARENT_UID).update({
      parentUid: CHILD_UID,
      updatedAt: pastDate(),
    })
  );
});

test("Pairing tickets: single-use, child can only CLAIM, cannot self-approve or list", async () => {
  const pDb = parentDb();
  const cDb = childDb();
  await assertSucceeds(
    pDb.collection("families").doc(PARENT_UID).set(makeFamilyPayload(pastDate(10000)))
  );

  const ticket = {
    familyId: PARENT_UID,
    parentUid: PARENT_UID,
    parentDeviceId: PARENT_DEVICE_1,
    parentPublicKeyBase64: PARENT_PUB_KEY_1,
    nonce: "nonce_abc_123",
    signatureBase64: "MEQCIticketSig==",
    status: "OPEN",
    expiresAtEpochMs: Date.now() + 300000,
    createdAt: pastDate(4000),
    updatedAt: pastDate(4000),
  };

  await assertSucceeds(pDb.collection("pairingCodes").doc(CODE_HASH_1).set(ticket));

  // Child cannot enumerate pairing codes
  await assertFails(cDb.collection("pairingCodes").get());

  // Parent CAN list own pairing codes using where("parentUid", "==", PARENT_UID)
  await assertSucceeds(
    pDb.collection("pairingCodes").where("parentUid", "==", PARENT_UID).get()
  );

  // Child CANNOT jump straight to APPROVED
  await assertFails(
    cDb.collection("pairingCodes").doc(CODE_HASH_1).update({
      status: "APPROVED",
      childUid: CHILD_UID,
      childDeviceId: CHILD_DEVICE_1,
      childDeviceName: "Galaxy Tab",
      childProfileLabel: "Sami",
      updatedAt: pastDate(3000),
    })
  );

  // Child claims OPEN ticket -> CLAIMED
  await assertSucceeds(
    cDb.collection("pairingCodes").doc(CODE_HASH_1).update({
      status: "CLAIMED",
      childUid: CHILD_UID,
      childDeviceId: CHILD_DEVICE_1,
      childDeviceName: "Galaxy Tab",
      childProfileLabel: "Sami",
      updatedAt: pastDate(3000),
    })
  );

  // Stranger cannot re-claim an already CLAIMED ticket
  await assertFails(
    strangerDb().collection("pairingCodes").doc(CODE_HASH_1).update({
      status: "CLAIMED",
      childUid: STRANGER_UID,
      childDeviceId: "dev_stranger",
      childDeviceName: "Bad Phone",
      childProfileLabel: "Attacker",
      updatedAt: pastDate(2000),
    })
  );

  // Parent approves CLAIMED -> APPROVED
  await assertSucceeds(
    pDb.collection("pairingCodes").doc(CODE_HASH_1).update({
      status: "APPROVED",
      updatedAt: pastDate(1500),
    })
  );

  // Terminal state lock: APPROVED cannot be modified again
  await assertFails(
    pDb.collection("pairingCodes").doc(CODE_HASH_1).update({
      status: "OPEN",
      updatedAt: pastDate(500),
    })
  );

  // Child cannot self-create childMemberships or children docs
  await assertFails(
    cDb.collection("childMemberships").doc(CHILD_UID).set({
      childUid: CHILD_UID,
      familyId: PARENT_UID,
      parentUid: PARENT_UID,
      childDeviceId: CHILD_DEVICE_1,
      parentPublicKeyBase64: PARENT_PUB_KEY_1,
      status: "ACTIVE",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("Approval requests: child cannot self-approve, payload immutable, single-use CONSUMED lock", async () => {
  const pDb = parentDb();
  const cDb = childDb();
  await assertSucceeds(
    pDb.collection("families").doc(PARENT_UID).set(makeFamilyPayload(pastDate(10000)))
  );
  await assertSucceeds(
    pDb.collection("families").doc(PARENT_UID).update({
      memberUids: [PARENT_UID, CHILD_UID],
      updatedAt: pastDate(8000),
    })
  );

  const reqRef = (db) =>
    db.collection("families").doc(PARENT_UID).collection("approvals").doc("req_001");

  const baseReq = {
    familyId: PARENT_UID,
    parentUid: PARENT_UID,
    childUid: CHILD_UID,
    childDeviceId: CHILD_DEVICE_1,
    childProfileLabel: "Sami",
    memberUids: [PARENT_UID, CHILD_UID],
    operationType: "PURCHASE",
    operationTitle: "Checkout item ($29.99)",
    destination: "store.example.com",
    affectedResources: "Payment method ending 4242",
    consequences: "Charges $29.99 to family account",
    payloadSha256: PAYLOAD_HASH_1,
    challengeNonce: "chal_nonce_998877",
    challengeExpiresAtEpochMs: Date.now() + 180000,
    status: "PENDING",
    createdAt: pastDate(5000),
    updatedAt: pastDate(5000),
  };

  // Child cannot forge an already-APPROVED request
  await assertFails(
    reqRef(cDb).set({
      ...baseReq,
      status: "APPROVED",
      decisionSignatureBase64: "forged",
      decisionSignerDeviceId: PARENT_DEVICE_1,
      decisionExpiresAtEpochMs: Date.now() + 60000,
      decidedAtEpochMs: Date.now(),
    })
  );

  // Child creates valid PENDING request
  await assertSucceeds(reqRef(cDb).set(baseReq));

  // Child cannot approve their own request
  await assertFails(
    reqRef(cDb).update({
      status: "APPROVED",
      decisionSignatureBase64: "forged",
      decisionSignerDeviceId: PARENT_DEVICE_1,
      decisionExpiresAtEpochMs: Date.now() + 60000,
      decidedAtEpochMs: Date.now(),
      updatedAt: pastDate(4000),
    })
  );

  // Parent approves with registered activeParentDeviceId
  await assertSucceeds(
    reqRef(pDb).update({
      status: "APPROVED",
      decisionSignatureBase64: "MEUCIQDvalidParentSig==",
      decisionSignerDeviceId: PARENT_DEVICE_1,
      decisionExpiresAtEpochMs: Date.now() + 120000,
      decidedAtEpochMs: Date.now() - 3000,
      updatedAt: pastDate(3000),
    })
  );

  // Child cannot alter destination/payloadSha256 after approval (no transfer to another op!)
  await assertFails(
    reqRef(cDb).update({
      destination: "evil.example.com",
      status: "CONSUMED",
      consumedAtEpochMs: Date.now() - 2000,
      updatedAt: pastDate(2000),
    })
  );

  // Consume single-use approval once -> CONSUMED
  await assertSucceeds(
    reqRef(cDb).update({
      status: "CONSUMED",
      consumedAtEpochMs: Date.now() - 2000,
      updatedAt: pastDate(2000),
    })
  );

  // Replay attempt blocked: CONSUMED is terminal
  await assertFails(
    reqRef(cDb).update({
      status: "APPROVED",
      updatedAt: pastDate(1000),
    })
  );
});

test("Audit logs: strictly append-only, parent-only read, no update or delete", async () => {
  const pDb = parentDb();
  const cDb = childDb();
  await assertSucceeds(
    pDb.collection("families").doc(PARENT_UID).set(makeFamilyPayload(pastDate(10000)))
  );
  await assertSucceeds(
    pDb.collection("families").doc(PARENT_UID).update({
      memberUids: [PARENT_UID, CHILD_UID],
      updatedAt: pastDate(8000),
    })
  );

  const logEntry = {
    familyId: PARENT_UID,
    parentUid: PARENT_UID,
    actorUid: PARENT_UID,
    actorRole: "PARENT",
    actorDeviceId: PARENT_DEVICE_1,
    memberUids: [PARENT_UID, CHILD_UID],
    eventType: "POLICY_SIGNED",
    summary: "Signed policy v1 (BALANCED)",
    outcome: "VERIFIED",
    policyVersion: 1,
    prevHash: GENESIS_HASH,
    entryHash: ENTRY_HASH_1,
    occurredAtEpochMs: Date.now() - 2000,
    createdAt: pastDate(2000),
  };

  await assertSucceeds(
    pDb.collection("families").doc(PARENT_UID).collection("auditLogs").doc("log_1").set(logEntry)
  );

  // Child cannot impersonate PARENT actorRole
  await assertFails(
    cDb
      .collection("families")
      .doc(PARENT_UID)
      .collection("auditLogs")
      .doc("log_spoof")
      .set({ ...logEntry, actorUid: CHILD_UID, actorRole: "PARENT" })
  );

  // Parent lists audit logs with parentUid filter
  await assertSucceeds(
    pDb
      .collection("families")
      .doc(PARENT_UID)
      .collection("auditLogs")
      .where("parentUid", "==", PARENT_UID)
      .get()
  );

  // Child cannot read parent's audit log
  await assertFails(
    cDb.collection("families").doc(PARENT_UID).collection("auditLogs").doc("log_1").get()
  );

  // Strictly immutable — even parent cannot edit or delete audit log entries
  await assertFails(
    pDb
      .collection("families")
      .doc(PARENT_UID)
      .collection("auditLogs")
      .doc("log_1")
      .update({ summary: "Erased" })
  );
  await assertFails(
    pDb.collection("families").doc(PARENT_UID).collection("auditLogs").doc("log_1").delete()
  );
});

// -----------------------------------------------------------------------------
// Admin-Gated User Accounts & /admins/{uid} Tests
// -----------------------------------------------------------------------------
const ADMIN_UID = "admin_uid_001";
const ADMIN_EMAIL = "admin-claim@example.com";
const DOC_ADMIN_UID = "admin_doc_uid_002";
const DOC_ADMIN_EMAIL = "admin-doc@example.com";
const USER_A_UID = "user_alpha_001";
const USER_A_EMAIL = "AlphaUser@example.com";
const USER_B_UID = "user_beta_002";

function adminDb(emailVerified = true, adminClaim = true, email = ADMIN_EMAIL) {
  return testEnv
    .authenticatedContext(ADMIN_UID, {
      email,
      email_verified: emailVerified,
      admin: adminClaim,
    })
    .firestore();
}

function docAdminDb(emailVerified = true) {
  return testEnv
    .authenticatedContext(DOC_ADMIN_UID, {
      email: DOC_ADMIN_EMAIL,
      email_verified: emailVerified,
    })
    .firestore();
}

function userADb(emailVerified = true) {
  return testEnv
    .authenticatedContext(USER_A_UID, {
      email: USER_A_EMAIL,
      email_verified: emailVerified,
    })
    .firestore();
}

function userBDb() {
  return testEnv
    .authenticatedContext(USER_B_UID, {
      email: "beta@example.com",
      email_verified: true,
    })
    .firestore();
}

function makeUserAccount(uid, email, overrides = {}) {
  const ts = pastDate(3000);
  return {
    uid,
    email,
    emailLower: email.toLowerCase(),
    displayName: "Test User",
    status: "PENDING",
    role: "USER",
    imagePlan: "FREE",
    dailyImageLimit: 20,
    imageGenerationEnabled: true,
    createdAt: ts,
    updatedAt: ts,
    lastSignInAt: ts,
    ...overrides,
  };
}

test("admins allowlist: clients cannot self-grant, list, or modify /admins/{uid}", async () => {
  const aDb = userADb(true);
  const dDb = docAdminDb(true);
  const claimDb = adminDb(true, true);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("admins").doc(DOC_ADMIN_UID).set({
      enabled: true,
    });
    await ctx.firestore().collection("admins").doc(USER_B_UID).set({
      enabled: false,
    });
  });

  // Regular user can read only their own /admins/{uid} doc check, never another user's or list
  await assertSucceeds(aDb.collection("admins").doc(USER_A_UID).get());
  await assertFails(aDb.collection("admins").doc(DOC_ADMIN_UID).get());
  await assertFails(aDb.collection("admins").get());

  // Regular user cannot create, update, or delete /admins/{uid}
  await assertFails(
    aDb.collection("admins").doc(USER_A_UID).set({ enabled: true })
  );
  await assertFails(
    userBDb().collection("admins").doc(USER_B_UID).update({ enabled: true })
  );
  await assertFails(dDb.collection("admins").doc(DOC_ADMIN_UID).delete());

  // Doc-provisioned admin with enabled=true can read /admins doc and list /userAccounts;
  // user with enabled=false is denied admin directory access
  await assertSucceeds(dDb.collection("admins").doc(DOC_ADMIN_UID).get());
  await assertSucceeds(dDb.collection("userAccounts").get());
  await assertFails(userBDb().collection("userAccounts").get());

  // Custom-claim admin can list /admins; doc-only admin cannot list /admins
  await assertSucceeds(claimDb.collection("admins").get());
  await assertFails(dDb.collection("admins").get());
});

test("userAccounts: unauthenticated and unverified users are denied", async () => {
  const anon = testEnv.unauthenticatedContext().firestore();
  await assertFails(anon.collection("userAccounts").doc(USER_A_UID).get());
  await assertFails(anon.collection("userAccounts").get());
  await assertFails(
    anon
      .collection("userAccounts")
      .doc(USER_A_UID)
      .set(makeUserAccount(USER_A_UID, USER_A_EMAIL))
  );

  // Unverified email cannot create account or act as admin even with admin claim
  await assertFails(
    userADb(false)
      .collection("userAccounts")
      .doc(USER_A_UID)
      .set(makeUserAccount(USER_A_UID, USER_A_EMAIL))
  );
  await assertFails(adminDb(false, true).collection("userAccounts").get());
});

test("userAccounts: new user must register as PENDING USER, cannot self-approve, and may only self-delete own non-admin record", async () => {
  const aDb = userADb(true);
  const bDb = userBDb();

  // Cannot create as APPROVED
  await assertFails(
    aDb
      .collection("userAccounts")
      .doc(USER_A_UID)
      .set(makeUserAccount(USER_A_UID, USER_A_EMAIL, { status: "APPROVED" }))
  );

  // Cannot escalate role to ADMIN
  await assertFails(
    aDb
      .collection("userAccounts")
      .doc(USER_A_UID)
      .set(
        makeUserAccount(USER_A_UID, USER_A_EMAIL, {
          status: "APPROVED",
          role: "ADMIN",
        })
      )
  );

  // Cannot spoof another email
  await assertFails(
    aDb
      .collection("userAccounts")
      .doc(USER_A_UID)
      .set(makeUserAccount(USER_A_UID, "spoof@example.com"))
  );

  // Cannot create another user's doc
  await assertFails(
    aDb
      .collection("userAccounts")
      .doc(USER_B_UID)
      .set(makeUserAccount(USER_B_UID, USER_A_EMAIL))
  );

  // Valid PENDING USER self-registration succeeds
  await assertSucceeds(
    aDb
      .collection("userAccounts")
      .doc(USER_A_UID)
      .set(makeUserAccount(USER_A_UID, USER_A_EMAIL))
  );

  // User A can read own doc and refresh heartbeat fields
  await assertSucceeds(aDb.collection("userAccounts").doc(USER_A_UID).get());
  await assertSucceeds(
    aDb.collection("userAccounts").doc(USER_A_UID).update({
      displayName: "Alpha Updated",
      lastSignInAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // User A cannot self-approve or change role
  await assertFails(
    aDb.collection("userAccounts").doc(USER_A_UID).update({
      status: "APPROVED",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aDb.collection("userAccounts").doc(USER_A_UID).update({
      role: "ADMIN",
      updatedAt: pastDate(500),
    })
  );

  // Regular users cannot list all accounts, read other users, or delete another user's doc
  await assertFails(aDb.collection("userAccounts").get());
  await assertFails(bDb.collection("userAccounts").doc(USER_A_UID).get());
  await assertFails(bDb.collection("userAccounts").doc(USER_A_UID).delete());

  // User A CAN delete their own non-admin record (in-app account deletion)
  await assertSucceeds(aDb.collection("userAccounts").doc(USER_A_UID).delete());
});

test("userAccounts: server-verified admin (custom claim or /admins doc) manages lifecycle and cannot ban/delete self", async () => {
  const aDb = userADb(true);
  const admDb = adminDb(true, true, ADMIN_EMAIL);

  // Admin creates own APPROVED ADMIN record
  await assertSucceeds(
    admDb
      .collection("userAccounts")
      .doc(ADMIN_UID)
      .set(
        makeUserAccount(ADMIN_UID, ADMIN_EMAIL, {
          displayName: "Dune Admin",
          status: "APPROVED",
          role: "ADMIN",
        })
      )
  );

  // User A registers as PENDING
  await assertSucceeds(
    aDb
      .collection("userAccounts")
      .doc(USER_A_UID)
      .set(makeUserAccount(USER_A_UID, USER_A_EMAIL))
  );

  // Admin can list all users
  await assertSucceeds(admDb.collection("userAccounts").get());

  // Admin approves, suspends, bans, rejects, and restores User A
  for (const [status, note] of [
    ["APPROVED", "Welcome to Dune"],
    ["SUSPENDED", "Temporary pause"],
    ["BANNED", "Policy violation"],
    ["REJECTED", "Not invited"],
    ["APPROVED", "Restored access"],
  ]) {
    await assertSucceeds(
      admDb.collection("userAccounts").doc(USER_A_UID).update({
        status,
        statusNote: note,
        reviewedByEmail: ADMIN_EMAIL.toLowerCase(),
        reviewedAt: pastDate(1000),
        updatedAt: pastDate(1000),
      })
    );
  }

  // Admin cannot ban/suspend or delete own admin account
  await assertFails(
    admDb.collection("userAccounts").doc(ADMIN_UID).update({
      status: "BANNED",
      reviewedByEmail: ADMIN_EMAIL.toLowerCase(),
      reviewedAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );
  await assertFails(admDb.collection("userAccounts").doc(ADMIN_UID).delete());

  // Admin cannot spoof reviewedByEmail
  await assertFails(
    admDb.collection("userAccounts").doc(USER_A_UID).update({
      status: "BANNED",
      reviewedByEmail: "someoneelse@example.com",
      reviewedAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Admin can delete a non-admin user record
  await assertSucceeds(admDb.collection("userAccounts").doc(USER_A_UID).delete());
});



test("image quota: users cannot upgrade themselves; verified admins control plan and image access", async () => {
  const userDb = userADb(true);
  const admDb = adminDb(true, true);

  await assertSucceeds(
    userDb.collection("userAccounts").doc(USER_A_UID).set(
      makeUserAccount(USER_A_UID, USER_A_EMAIL)
    )
  );

  await assertFails(
    userDb.collection("userAccounts").doc(USER_A_UID).update({
      imagePlan: "MAX",
      dailyImageLimit: 45,
      updatedAt: pastDate(100),
    })
  );

  await assertSucceeds(
    admDb.collection("userAccounts").doc(USER_A_UID).update({
      imagePlan: "PRO",
      dailyImageLimit: 20,
      updatedAt: pastDate(100),
    })
  );

  await assertSucceeds(
    admDb.collection("userAccounts").doc(USER_A_UID).update({
      imageGenerationEnabled: false,
      updatedAt: pastDate(100),
    })
  );

  await assertFails(
    admDb.collection("userAccounts").doc(USER_A_UID).update({
      imagePlan: "MAX",
      dailyImageLimit: 20,
      updatedAt: pastDate(100),
    })
  );
});

// -----------------------------------------------------------------------------
// Server-Side Admin Security: admin-owned fields on /userAccounts/{uid}
// -----------------------------------------------------------------------------
async function seedUserAccounts(userAOverrides = {}) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("admins").doc(DOC_ADMIN_UID).set({ enabled: true });
    await db
      .collection("userAccounts")
      .doc(USER_A_UID)
      .set(makeUserAccount(USER_A_UID, USER_A_EMAIL, userAOverrides));
    await db
      .collection("userAccounts")
      .doc(USER_B_UID)
      .set(makeUserAccount(USER_B_UID, "beta@example.com"));
  });
}

test("admin security: user cannot self-approve", async () => {
  await seedUserAccounts();
  const ref = userADb().collection("userAccounts").doc(USER_A_UID);

  await assertFails(ref.update({ status: "APPROVED", updatedAt: pastDate(100) }));
  await assertFails(ref.update({ role: "ADMIN", status: "APPROVED", updatedAt: pastDate(100) }));
  await assertFails(
    ref.update({
      status: "APPROVED",
      reviewedByEmail: USER_A_EMAIL.toLowerCase(),
      reviewedAt: pastDate(100),
      updatedAt: pastDate(100),
    })
  );
  await assertFails(ref.set(makeUserAccount(USER_A_UID, USER_A_EMAIL, { status: "APPROVED" })));
});

test("admin security: user cannot change plan, limit or image access", async () => {
  await seedUserAccounts({ status: "APPROVED" });
  const ref = userADb().collection("userAccounts").doc(USER_A_UID);

  for (const change of [
    { imagePlan: "MAX" },
    { dailyImageLimit: 45 },
    { imageGenerationEnabled: false },
  ]) {
    await assertFails(ref.update({ ...change, updatedAt: pastDate(100) }));
  }
});

test("admin security: restricted user cannot reset fields by delete and re-register", async () => {
  for (const overrides of [
    { status: "BANNED" },
    { status: "SUSPENDED" },
    { status: "REJECTED" },
    { status: "APPROVED", imageGenerationEnabled: false },
  ]) {
    await seedUserAccounts(overrides);
    await assertFails(userADb().collection("userAccounts").doc(USER_A_UID).delete());
  }
});

test("admin security: non-admin cannot read, list or modify others", async () => {
  await seedUserAccounts({ status: "APPROVED" });
  const db = userADb();

  await assertFails(db.collection("userAccounts").doc(USER_B_UID).get());
  await assertFails(db.collection("userAccounts").get());
  await assertFails(
    db.collection("userAccounts").doc(USER_B_UID).update({
      status: "BANNED",
      reviewedByEmail: USER_A_EMAIL.toLowerCase(),
      reviewedAt: pastDate(100),
      updatedAt: pastDate(100),
    })
  );
  await assertFails(db.collection("userAccounts").doc(USER_B_UID).delete());
  await assertFails(db.collection("adminAuditLogs").get());
  await assertFails(db.collection("adminAuditLogs").doc("log_1").set({ action: "x" }));
});

test("admin security: claim admin and /admins doc admin can do all moderation", async () => {
  for (const [db, email] of [
    [adminDb(), ADMIN_EMAIL],
    [docAdminDb(), DOC_ADMIN_EMAIL],
  ]) {
    await seedUserAccounts();
    const ref = db.collection("userAccounts").doc(USER_A_UID);

    await assertSucceeds(ref.get());
    await assertSucceeds(db.collection("userAccounts").get());
    await assertSucceeds(
      ref.update({
        status: "APPROVED",
        reviewedByEmail: email.toLowerCase(),
        reviewedAt: pastDate(100),
        updatedAt: pastDate(100),
      })
    );
    await assertSucceeds(
      ref.update({ imagePlan: "MAX", dailyImageLimit: 45, updatedAt: pastDate(100) })
    );
    await assertSucceeds(ref.update({ imageGenerationEnabled: false, updatedAt: pastDate(100) }));
    await assertSucceeds(ref.delete());
  }
});

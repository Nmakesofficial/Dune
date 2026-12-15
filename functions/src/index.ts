import { initializeApp } from "firebase-admin/app";
import { getAuth, UserRecord } from "firebase-admin/auth";
import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { logger } from "firebase-functions";
import { HttpsError, onCall } from "firebase-functions/v2/https";

initializeApp();

const USERS = "userAccounts";
const ADMINS = "admins";
const AUDIT = "adminAuditLogs";

async function findAuthUser(uid: string): Promise<UserRecord | null> {
  try {
    return await getAuth().getUser(uid);
  } catch (error) {
    if ((error as { code?: string }).code === "auth/user-not-found") return null;
    throw error;
  }
}

export const deleteUserAccount = onCall(async (request) => {
  const caller = request.auth;
  if (!caller) {
    throw new HttpsError("unauthenticated", "Sign-in is required.");
  }

  const db = getFirestore();

  // Same admin definition as firestore.rules
  const isAdmin =
    caller.token.email_verified === true &&
    (caller.token.admin === true ||
      (await db.collection(ADMINS).doc(caller.uid).get()).get("enabled") === true);
  if (!isAdmin) {
    throw new HttpsError("permission-denied", "Verified administrator required.");
  }

  const uid: unknown = request.data?.uid;
  if (typeof uid !== "string" || !/^[a-zA-Z0-9_-]{1,128}$/.test(uid)) {
    throw new HttpsError("invalid-argument", "A valid uid is required.");
  }
  if (uid === caller.uid) {
    throw new HttpsError("failed-precondition", "Admin cannot delete own account.");
  }

  const userRef = db.collection(USERS).doc(uid);
  const [authUser, userDoc, adminDoc] = await Promise.all([
    findAuthUser(uid),
    userRef.get(),
    db.collection(ADMINS).doc(uid).get(),
  ]);
  if (adminDoc.exists || authUser?.customClaims?.admin === true || userDoc.get("role") === "ADMIN") {
    throw new HttpsError("failed-precondition", "Admin accounts cannot be deleted.");
  }

  // Written before deleting, so no deletion can happen without a record
  const auditRef = await db.collection(AUDIT).add({
    action: "DELETE_USER_ACCOUNT",
    actorUid: caller.uid,
    actorEmail: caller.token.email ?? null,
    targetUid: uid,
    targetEmail: authUser?.email ?? userDoc.get("email") ?? null,
    outcome: "STARTED",
    createdAt: FieldValue.serverTimestamp(),
  });

  try {
    // Auth first: blocks new sign-ins while data is removed. A retry is safe.
    if (authUser) await getAuth().deleteUser(uid);
    await db.recursiveDelete(userRef);
  } catch (error) {
    logger.error("deleteUserAccount failed", { targetUid: uid, error });
    await auditRef.update({ outcome: "FAILED", completedAt: FieldValue.serverTimestamp() });
    throw new HttpsError("internal", "Could not delete the user account.");
  }

  await auditRef.update({ outcome: "SUCCESS", completedAt: FieldValue.serverTimestamp() });
  return { deleted: true };
});

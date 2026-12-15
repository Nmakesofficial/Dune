# Privacy checklist (com.nmakes.Dune) - keep in sync with code before each release

## Data collected
- Account (Firebase Auth + Firestore `userAccounts/{uid}`): email, display name, uid, role/status/plan, admin notes.
- Chat content (prompts, attached images/files, voice-dictated text): sent to Gemini via Firebase AI Logic; web-search
  queries go via the Cloudflare search proxy to TinyFish; image prompts go to the Cloudflare image worker.
  The app keeps chat history in memory only (no session persistence found in code).
- Device-local (DataStore): preferences, display name/email, parental PIN/rules/parent email, usage counters. No backup (`allowBackup=false`).
- Parental security (Firestore `families/*`, `pairingCodes`, `parentEmailLocks`): policies, child device ids, hashed parent email.
- Crashlytics: stack traces, app version, build type, last error source. No user id/email; messages sanitized (`LogSanitizer`).
- Analytics (opt-in, default OFF): `feature_used{mode}`, `web_search_used`, `app_error{error_type}`. No content, no user id, no ad id.

## Retention
- Account + Auth user: until the user deletes the account. Crashlytics: Firebase default (90 days). Analytics: set event retention to 2 months in console.
- Gemini/TinyFish/Cloudflare: provider terms apply; the app stores nothing from them.

## Deletion flow (Account page -> Delete account)
1. Re-authenticate (Google) -> 2. delete `userAccounts/{uid}` (admins protected) -> 3. delete Firebase Auth user ->
4. wipe DataStore, policy cache, image cache, reset Analytics data -> 5. sign out.
- OPEN ITEM: `families/*` data created by a parent account is not removed by this flow; add a Cloud Function or document manual deletion.

## Play Data Safety answers
- Data collected: Email address, Name, User IDs; Crash logs + Diagnostics; In-app messages / user content (chats, files, images);
  App interactions (only if analytics opt-in is on); Voice/audio ONLY if the device recognizer uses cloud speech (verify).
- Data shared: with service providers only (Google Firebase/Gemini, Cloudflare, TinyFish search). No ads, no data sold, no Advertising ID (permission removed).
- Security: encrypted in transit (HTTPS only, cleartext disabled); users can request deletion (in-app + support contact); analytics optional.
- Purposes: App functionality, Account management, Analytics (optional), Fraud prevention/security (App Check), Developer communications: none.
- Account-creation + deletion URL: provide a web deletion-request URL in Play Console (required for apps with accounts).

## Pre-release checks
- [ ] CI green: unit + Compose tests, lint, R8 verify, emulator smoke test.
- [ ] No new `Log.*` (use `AppLog`), no PII in Crashlytics keys/logs, no new analytics params outside `AppAnalytics.allowedParams`.
- [ ] Re-confirm Data Safety form and privacy policy URL match this file; confirm target audience / Families policy status for parental features.

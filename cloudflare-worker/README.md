# Dune Image Engine (Worker)
1. `cd cloudflare-worker && npm i`
2. Set `FIREBASE_PROJECT_ID` in wrangler.toml.
3. `npx wrangler secret put FIREBASE_SA_JSON` (service-account JSON, role: Cloud Datastore Viewer).
4. Verify model IDs in the Workers AI catalog (`MODEL_STANDARD`/`MODEL_HQ`) and input schema.
5. `npx wrangler deploy`, then build the app with `-PIMAGE_ENGINE_URL=https://<worker>.workers.dev`.
Enforced server-side: ID token + App Check verification, APPROVED account, admin switch, atomic UTC-daily quota (Durable Object), 6 req/min, input validation, refund on failure.

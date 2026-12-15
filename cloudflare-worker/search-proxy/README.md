# Dune Search Proxy (Worker)
1. `cd cloudflare-worker/search-proxy && npm i`
2. Set `FIREBASE_PROJECT_ID` in wrangler.toml.
3. `npx wrangler secret put TINYFISH_API_KEY`
4. `npx wrangler deploy`, then build the app with `-PSEARCH_PROXY_URL=https://<worker>.workers.dev` (or env `SEARCH_PROXY_URL`).
`GET /search?query=&language=` with `Authorization: Bearer <Firebase ID token>` and `X-Firebase-AppCheck: <token>`.
Enforced: ID token + App Check verification, 20 req/min per uid (Durable Object), query capped at 400 chars, 10s upstream timeout, max 6 results.

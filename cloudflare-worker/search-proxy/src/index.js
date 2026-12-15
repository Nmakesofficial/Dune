// Dune Search Proxy: Firebase-authenticated, rate-limited proxy for the TinyFish Search API.
const UPSTREAM = "https://api.search.tinyfish.ai";
const MAX_QUERY = 400, MAX_RESULTS = 6, TIMEOUT_MS = 10_000;
import { verifyJwt } from "../../shared/jwt.js";

const json = (status, code, message, retryable = false, extra = {}) =>
  new Response(JSON.stringify({ error: { code, message, retryable } }), {
    status, headers: { "content-type": "application/json", "cache-control": "no-store", ...extra },
  });

const str = (v, max) => (typeof v === "string" ? v : "").slice(0, max);

export default {
  async fetch(req, env) {
    const url = new URL(req.url);
    if (url.pathname === "/health") return new Response("ok");
    if (url.pathname !== "/search") return json(404, "not_found", "Not found.");
    if (req.method !== "GET") return json(405, "method_not_allowed", "Use GET.", false, { allow: "GET" });

    const bearer = (req.headers.get("authorization") || "").replace(/^Bearer /, "");
    const pid = env.FIREBASE_PROJECT_ID;
    let user;
    try {
      user = await verifyJwt(bearer, "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com",
        { iss: `https://securetoken.google.com/${pid}`, aud: pid });
    } catch { return json(401, "invalid_token", "Invalid ID token."); }

    const ac = req.headers.get("x-firebase-appcheck");
    if (!ac) return json(401, "app_check_missing", "App Check token missing.");
    try {
      await verifyJwt(ac, "https://firebaseappcheck.googleapis.com/v1/jwks",
        { iss: `https://firebaseappcheck.googleapis.com/${pid}`, aud: `projects/${pid}` });
    } catch { return json(401, "app_check_invalid", "Invalid App Check token."); }

    const query = (url.searchParams.get("query") || "").trim().slice(0, MAX_QUERY);
    if (!query) return json(400, "bad_query", "Query is required.");
    const language = url.searchParams.get("language") === "ar" ? "ar" : "en";

    let rl;
    try {
      const stub = env.RATE.get(env.RATE.idFromName(user.sub));
      rl = await (await stub.fetch("https://do/hit", {
        method: "POST", body: JSON.stringify({ perMinute: Number(env.RATE_PER_MINUTE) || 20 }),
      })).json();
    } catch { return json(503, "rate_unavailable", "Try again shortly.", true); }
    if (rl.error === "rate_limited") return json(429, "rate_limited", "Too many requests.", true, { "retry-after": "60" });

    if (!env.TINYFISH_API_KEY) return json(503, "not_configured", "Search is not configured.");

    const ctl = new AbortController();
    const timer = setTimeout(() => ctl.abort(), TIMEOUT_MS);
    try {
      const r = await fetch(`${UPSTREAM}?query=${encodeURIComponent(query)}&language=${language}`, {
        headers: { "X-API-Key": env.TINYFISH_API_KEY, accept: "application/json" }, signal: ctl.signal,
      });
      if (!r.ok) {
        console.error("upstream_status", r.status);
        return json(502, "upstream_failed", "Search provider error.", r.status >= 500 || r.status === 429);
      }
      const data = await r.json();
      const results = (Array.isArray(data?.results) ? data.results : [])
        .map((o) => ({
          title: str(o?.title, 300), snippet: str(o?.snippet, 1000),
          url: str(o?.url, 2000), site_name: str(o?.site_name, 200),
        }))
        .filter((o) => /^https?:\/\//i.test(o.url))
        .slice(0, MAX_RESULTS);
      return new Response(JSON.stringify({ results }), {
        headers: { "content-type": "application/json", "cache-control": "no-store" },
      });
    } catch (e) {
      if (e?.name === "AbortError") return json(504, "upstream_timeout", "Search timed out.", true);
      console.error("search_failed", e?.message);
      return json(502, "upstream_failed", "Search failed.", true);
    } finally { clearTimeout(timer); }
  },
};

// One instance per user: sliding per-minute limiter.
export class RateDO {
  constructor(state) { this.s = state; }
  async fetch(req) {
    const { perMinute } = await req.json();
    const now = Date.now();
    const hits = ((await this.s.storage.get("hits")) || []).filter((t) => now - t < 60_000);
    if (hits.length >= perMinute) return Response.json({ error: "rate_limited" });
    hits.push(now);
    await this.s.storage.put("hits", hits);
    return Response.json({ ok: true });
  }
}

// Dune Image Engine: Firebase-authenticated, quota-enforced image generation.
const PLAN_LIMIT = { FREE: 20, PRO: 20, MAX: 45 };
const MAX_BODY = 4_000_000, MAX_PROMPT = 2000, MAX_REFS = 4, DIMS = [512, 768, 1024];
import { b64u, verifyJwt } from "../shared/jwt.js";

const json = (status, code, message, retryable = false, extra = {}) =>
  new Response(JSON.stringify({ error: { code, message, retryable } }), {
    status, headers: { "content-type": "application/json", "cache-control": "no-store", ...extra },
  });

let saToken = null;
async function googleToken(env) {
  if (saToken && saToken.exp > Date.now() + 60_000) return saToken.value;
  const sa = JSON.parse(env.FIREBASE_SA_JSON);
  const now = Math.floor(Date.now() / 1000);
  const enc = (o) => btoa(JSON.stringify(o)).replace(/=/g, "").replace(/\+/g, "-").replace(/\//g, "_");
  const unsigned = `${enc({ alg: "RS256", typ: "JWT" })}.${enc({
    iss: sa.client_email, scope: "https://www.googleapis.com/auth/datastore",
    aud: "https://oauth2.googleapis.com/token", iat: now, exp: now + 3600,
  })}`;
  const der = Uint8Array.from(atob(sa.private_key.replace(/-----[^-]+-----|\s/g, "")), (c) => c.charCodeAt(0));
  const key = await crypto.subtle.importKey("pkcs8", der, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
  const sig = new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(unsigned)));
  const sigB64 = btoa(String.fromCharCode(...sig)).replace(/=/g, "").replace(/\+/g, "-").replace(/\//g, "_");
  const r = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST", headers: { "content-type": "application/x-www-form-urlencoded" },
    body: `grant_type=urn:ietf:params:oauth:grant-type:jwt-bearer&assertion=${unsigned}.${sigB64}`,
  });
  if (!r.ok) throw new Error("sa_token");
  const j = await r.json();
  saToken = { value: j.access_token, exp: Date.now() + j.expires_in * 1000 };
  return saToken.value;
}

async function readPolicy(env, uid) {
  const r = await fetch(
    `https://firestore.googleapis.com/v1/projects/${env.FIREBASE_PROJECT_ID}/databases/${encodeURIComponent(env.FIRESTORE_DATABASE_ID || "(default)")}/documents/userAccounts/${encodeURIComponent(uid)}`,
    { headers: { authorization: `Bearer ${await googleToken(env)}` } });
  if (r.status === 404) return null;
  if (!r.ok) throw new Error("firestore");
  const f = (await r.json()).fields || {};
  const plan = (f.imagePlan?.stringValue || "FREE").toUpperCase();
  const planLimit = PLAN_LIMIT[plan] ?? PLAN_LIMIT.FREE;
  const stored = Number(f.dailyImageLimit?.integerValue);
  return {
    status: f.status?.stringValue, role: f.role?.stringValue,
    enabled: f.imageGenerationEnabled?.booleanValue !== false,
    // Never exceed the highest plan even if the document is tampered with.
    limit: Number.isFinite(stored) && stored >= 1 ? Math.min(stored, PLAN_LIMIT.MAX) : planLimit,
  };
}

function validate(b) {
  if (!b || typeof b.prompt !== "string" || !b.prompt.trim() || b.prompt.length > MAX_PROMPT) return "bad_prompt";
  if (!DIMS.includes(b.width) || !DIMS.includes(b.height)) return "bad_size";
  if (b.quality !== "hq" && b.quality !== "standard") return "bad_quality";
  if (b.references != null && (!Array.isArray(b.references) || b.references.length > MAX_REFS ||
      b.references.some((x) => typeof x !== "string" || x.length > 900_000))) return "bad_refs";
  return null;
}

async function generate(env, b) {
  const model = b.quality === "hq" ? env.MODEL_HQ : env.MODEL_STANDARD;
  const form = new FormData();
  form.append("prompt", b.prompt.trim());
  form.append("width", String(b.width));
  form.append("height", String(b.height));
  (b.references || []).forEach((r, i) =>
    form.append(`input_image_${i}`, new Blob([b64u(r.replace(/\+/g, "-").replace(/\//g, "_"))], { type: "image/jpeg" })));
  const probe = new Response(form);
  const out = await env.AI.run(model, { multipart: { body: probe.body, contentType: probe.headers.get("content-type") } });
  const img = out?.image;
  if (!img) throw new Error("no_image");
  return Uint8Array.from(atob(img), (c) => c.charCodeAt(0));
}

export default {
  async fetch(req, env) {
    const url = new URL(req.url);
    if (url.pathname === "/health") return new Response("ok");
    if (url.pathname !== "/v1/images/generate" || req.method !== "POST") return json(404, "not_found", "Not found.");
    const len = Number(req.headers.get("content-length") || 0);
    if (len > MAX_BODY) return json(413, "too_large", "Request too large.");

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

    let body;
    try { body = JSON.parse(await req.text()); } catch { return json(400, "bad_json", "Invalid JSON."); }
    const bad = validate(body);
    if (bad) return json(400, bad, "Invalid request.");

    let policy;
    try { policy = await readPolicy(env, user.sub); } catch { return json(503, "policy_unavailable", "Try again shortly.", true); }
    if (!policy || policy.status !== "APPROVED" || !policy.enabled) return json(403, "blocked", "Image generation is disabled.");

    const stub = env.QUOTA.get(env.QUOTA.idFromName(user.sub));
    const q = await (await stub.fetch("https://do/consume", {
      method: "POST", body: JSON.stringify({ limit: policy.limit, perMinute: Number(env.RATE_PER_MINUTE) || 6 }),
    })).json();
    if (q.error === "rate_limited") return json(429, "rate_limited", "Too many requests.", false, { "retry-after": "60" });
    if (q.error === "quota_exceeded")
      return json(429, "quota_exceeded", "Daily quota used.", false, { "x-quota-limit": String(policy.limit), "x-quota-remaining": "0" });

    try {
      const bytes = await generate(env, body);
      return new Response(bytes, { headers: {
        "content-type": "image/png", "cache-control": "no-store",
        "x-quota-limit": String(policy.limit), "x-quota-remaining": String(q.remaining) } });
    } catch (e) {
      await stub.fetch("https://do/refund", { method: "POST" }); // failed generations are never charged
      console.error("generate_failed", e?.message);
      return json(502, "generation_failed", "Generation failed.", true);
    }
  },
};

// One instance per user: atomic daily counter (UTC) + sliding per-minute limiter.
export class QuotaDO {
  constructor(state) { this.s = state; }
  async fetch(req) {
    const path = new URL(req.url).pathname;
    const day = new Date().toISOString().slice(0, 10);
    const now = Date.now();
    let used = (await this.s.storage.get("used")) || { day, n: 0 };
    if (used.day !== day) used = { day, n: 0 };
    if (path === "/refund") {
      used.n = Math.max(0, used.n - 1);
      await this.s.storage.put("used", used);
      return Response.json({ ok: true });
    }
    const { limit, perMinute } = await req.json();
    let hits = ((await this.s.storage.get("hits")) || []).filter((t) => now - t < 60_000);
    if (hits.length >= perMinute) return Response.json({ error: "rate_limited" });
    if (used.n >= limit) return Response.json({ error: "quota_exceeded" });
    used.n++; hits.push(now);
    await this.s.storage.put({ used, hits });
    return Response.json({ remaining: limit - used.n });
  }
}

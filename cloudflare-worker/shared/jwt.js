const jwksCache = {};

export const b64u = (s) => Uint8Array.from(atob(s.replace(/-/g, "+").replace(/_/g, "/")), (c) => c.charCodeAt(0));
const b64uStr = (s) => new TextDecoder().decode(b64u(s));

export async function jwks(url, force = false) {
  const c = jwksCache[url];
  if (!force && c && c.exp > Date.now()) return c.keys;
  const r = await fetch(url);
  if (!r.ok) throw new Error("jwks_fetch");
  const keys = (await r.json()).keys;
  jwksCache[url] = { keys, exp: Date.now() + 3600_000 };
  return keys;
}

export async function verifyJwt(token, jwksUrl, { iss, aud }) {
  const [h, p, s] = token.split(".");
  if (!s) throw new Error("malformed");
  const head = JSON.parse(b64uStr(h)), pl = JSON.parse(b64uStr(p));
  if (head.alg !== "RS256") throw new Error("alg");
  let jwk = (await jwks(jwksUrl)).find((k) => k.kid === head.kid);
  if (!jwk) jwk = (await jwks(jwksUrl, true)).find((k) => k.kid === head.kid); // key rotation
  if (!jwk) throw new Error("kid");
  const key = await crypto.subtle.importKey("jwk", jwk, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["verify"]);
  const ok = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", key, b64u(s), new TextEncoder().encode(`${h}.${p}`));
  const now = Date.now() / 1000;
  const audOk = Array.isArray(pl.aud) ? pl.aud.includes(aud) : pl.aud === aud;
  if (!ok || pl.iss !== iss || !audOk || pl.exp < now || pl.iat > now + 60 || !pl.sub) throw new Error("claims");
  return pl;
}


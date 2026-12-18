import { assert, assertEquals, assertFalse, assertNotEquals, assertRejects } from "jsr:@std/assert@1";
import { signRequest, verifySignedRequest } from "./security.ts";
import { decryptToken, encryptToken } from "./crypto.ts";
import { pkceChallenge, stateValid } from "./oauth.ts";

const now = 1_700_000_000_000, ts = String(now / 1000);

Deno.test("webhook: valid signature accepted", async () => {
  const sig = await signRequest("{}", ts, "s3cret");
  assert(await verifySignedRequest("{}", sig, ts, "s3cret", now));
});
Deno.test("webhook: invalid signature rejected", async () => {
  assertFalse(await verifySignedRequest("{}", "00".repeat(32), ts, "s3cret", now));
  const sig = await signRequest("{}", ts, "other");
  assertFalse(await verifySignedRequest("{}", sig, ts, "s3cret", now));
});
Deno.test("webhook: tampered body rejected", async () => {
  const sig = await signRequest('{"a":1}', ts, "s3cret");
  assertFalse(await verifySignedRequest('{"a":2}', sig, ts, "s3cret", now));
});
Deno.test("webhook: stale timestamp (replay) rejected", async () => {
  const old = String(now / 1000 - 3600);
  const sig = await signRequest("{}", old, "s3cret");
  assertFalse(await verifySignedRequest("{}", sig, old, "s3cret", now));
});
Deno.test("token crypto: roundtrip, random IV, tamper detected, wrong key fails", async () => {
  const k = btoa(String.fromCharCode(...crypto.getRandomValues(new Uint8Array(32))));
  const k2 = btoa(String.fromCharCode(...crypto.getRandomValues(new Uint8Array(32))));
  const a = await encryptToken("tok", k), b = await encryptToken("tok", k);
  assertNotEquals(a, b);
  assertEquals(await decryptToken(a, k), "tok");
  assertFalse(a.includes("tok"));
  await assertRejects(() => decryptToken(a, k2));
  const raw = Uint8Array.from(atob(a), (c) => c.charCodeAt(0)); raw[raw.length - 1] ^= 1;
  await assertRejects(() => decryptToken(btoa(String.fromCharCode(...raw)), k));
});
Deno.test("oauth: PKCE S256 matches RFC 7636 vector", async () => {
  assertEquals(await pkceChallenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"), "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM");
});
Deno.test("oauth: CSRF state checks", () => {
  const ok = { user_id: "u1", expires_at: new Date(now + 60_000).toISOString(), used_at: null };
  assert(stateValid(ok, "u1", now));
  assertFalse(stateValid(null, "u1", now));                                   // unknown state
  assertFalse(stateValid({ ...ok, used_at: "x" }, "u1", now));                // replayed
  assertFalse(stateValid({ ...ok, expires_at: new Date(now - 1).toISOString() }, "u1", now)); // expired
  assertFalse(stateValid(ok, "attacker", now));                               // different user
});

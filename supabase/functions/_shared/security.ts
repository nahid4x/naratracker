export const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json" } });

const hex = (s: string) => Uint8Array.from(s.replace(/^sha256=/, "").match(/.{1,2}/g)?.map((b) => parseInt(b, 16)) ?? []);

/** Constant-time HMAC-SHA256 verification of `${timestamp}.${body}`; rejects stale timestamps (replay window). */
export async function verifySignedRequest(
  rawBody: string, signatureHex: string, timestamp: string, secret: string,
  nowMs = Date.now(), toleranceSec = 300,
): Promise<boolean> {
  const ts = Number(timestamp);
  if (!Number.isFinite(ts) || Math.abs(nowMs / 1000 - ts) > toleranceSec) return false;
  const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(secret),
    { name: "HMAC", hash: "SHA-256" }, false, ["verify"]);
  return crypto.subtle.verify("HMAC", key, hex(signatureHex), new TextEncoder().encode(`${timestamp}.${rawBody}`));
}
export async function signRequest(rawBody: string, timestamp: string, secret: string): Promise<string> {
  const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(secret),
    { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  const sig = new Uint8Array(await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(`${timestamp}.${rawBody}`)));
  return [...sig].map((b) => b.toString(16).padStart(2, "0")).join("");
}

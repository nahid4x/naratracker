// AES-256-GCM for OAuth tokens at rest. Key: TOKEN_ENC_KEY (base64, 32 bytes), server-side only.
const b64 = (u: Uint8Array) => btoa(String.fromCharCode(...u));
const unb64 = (s: string) => Uint8Array.from(atob(s), (c) => c.charCodeAt(0));
async function key(keyB64: string, usage: KeyUsage[]) {
  const raw = unb64(keyB64);
  if (raw.length !== 32) throw new Error("TOKEN_ENC_KEY must be 32 bytes");
  return crypto.subtle.importKey("raw", raw, "AES-GCM", false, usage);
}
export async function encryptToken(plain: string, keyB64: string): Promise<string> {
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const ct = new Uint8Array(await crypto.subtle.encrypt({ name: "AES-GCM", iv }, await key(keyB64, ["encrypt"]), new TextEncoder().encode(plain)));
  const out = new Uint8Array(iv.length + ct.length); out.set(iv); out.set(ct, iv.length);
  return b64(out);
}
export async function decryptToken(blobB64: string, keyB64: string): Promise<string> {
  const all = unb64(blobB64);
  const pt = await crypto.subtle.decrypt({ name: "AES-GCM", iv: all.slice(0, 12) }, await key(keyB64, ["decrypt"]), all.slice(12));
  return new TextDecoder().decode(pt);
}
/** PostgREST bytea literal. */
export const toPgBytea = (b64s: string) => "\\x" + [...unb64(b64s)].map((b) => b.toString(16).padStart(2, "0")).join("");

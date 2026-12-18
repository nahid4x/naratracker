const b64url = (u: Uint8Array) => btoa(String.fromCharCode(...u)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
export const randomToken = (bytes = 32) => b64url(crypto.getRandomValues(new Uint8Array(bytes)));

/** RFC 7636 S256 challenge. */
export async function pkceChallenge(verifier: string): Promise<string> {
  return b64url(new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(verifier))));
}
export interface StateRow { user_id: string; expires_at: string; used_at: string | null }
/** CSRF check: state must exist, be unused, unexpired and bound to the same user that started the flow. */
export function stateValid(row: StateRow | null | undefined, expectedUserId: string | null, nowMs = Date.now()): boolean {
  if (!row || row.used_at) return false;
  if (new Date(row.expires_at).getTime() < nowMs) return false;
  return expectedUserId === null || row.user_id === expectedUserId;
}

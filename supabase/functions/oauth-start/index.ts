import { createClient } from "npm:@supabase/supabase-js@2";
import { json } from "../_shared/security.ts";
import { pkceChallenge, randomToken } from "../_shared/oauth.ts";

// Authenticated. Creates state + PKCE verifier and returns the provider authorize URL.
// Only platforms with an official API are supported; Instagram/WhatsApp are User Shared only.
Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ error: "method" }, 405);
  const userDb = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_ANON_KEY")!,
    { global: { headers: { Authorization: req.headers.get("Authorization") ?? "" } } });
  const { data: u } = await userDb.auth.getUser();
  if (!u.user) return json({ error: "unauthorized" }, 401);
  const { platform } = await req.json().catch(() => ({}));
  if (platform !== "facebook") return json({ error: "unsupported_platform" }, 400);

  const admin = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
  const { data: ok } = await admin.rpc("check_rate_limit", { p_key: `oauth:${u.user.id}`, p_max: 10, p_window_secs: 3600 });
  if (!ok) return json({ error: "rate_limited" }, 429);

  const state = randomToken(), verifier = randomToken(48);
  await admin.from("oauth_states").insert({
    state, user_id: u.user.id, platform, code_verifier: verifier,
    expires_at: new Date(Date.now() + 10 * 60_000).toISOString(),
  });
  const q = new URLSearchParams({
    client_id: Deno.env.get("FB_APP_ID")!, redirect_uri: Deno.env.get("OAUTH_REDIRECT_URI")!,
    state, response_type: "code", scope: Deno.env.get("FB_SCOPES") ?? "public_profile",
    code_challenge: await pkceChallenge(verifier), code_challenge_method: "S256",
  });
  return json({ url: `https://www.facebook.com/v21.0/dialog/oauth?${q}` });
});

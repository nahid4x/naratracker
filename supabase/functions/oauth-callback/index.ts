import { createClient } from "npm:@supabase/supabase-js@2";
import { encryptToken, toPgBytea } from "../_shared/crypto.ts";
import { stateValid } from "../_shared/oauth.ts";

const back = (ok: boolean) => Response.redirect(`${Deno.env.get("APP_LINK")}/oauth-done?ok=${ok ? 1 : 0}`, 302);

// Provider redirect (no JWT). Trust comes from single-use state bound to the user + PKCE verifier.
Deno.serve(async (req) => {
  const url = new URL(req.url);
  const state = url.searchParams.get("state"), code = url.searchParams.get("code");
  if (!state || !code) return back(false);
  const admin = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
  const { data: row } = await admin.from("oauth_states").select("*").eq("state", state).maybeSingle();
  if (!stateValid(row, null)) return back(false);
  // consume atomically: only one caller can flip used_at from null
  const { data: used } = await admin.from("oauth_states").update({ used_at: new Date().toISOString() })
    .eq("state", state).is("used_at", null).select("state");
  if (!used?.length) return back(false);

  const tokenUrl = new URL("https://graph.facebook.com/v21.0/oauth/access_token");
  tokenUrl.search = new URLSearchParams({
    client_id: Deno.env.get("FB_APP_ID")!, client_secret: Deno.env.get("FB_APP_SECRET")!,
    redirect_uri: Deno.env.get("OAUTH_REDIRECT_URI")!, code, code_verifier: row.code_verifier,
  }).toString();
  const res = await fetch(tokenUrl);
  if (!res.ok) return back(false);
  const { access_token } = await res.json();
  if (!access_token) return back(false);

  const { data: acct } = await admin.from("social_accounts").upsert(
    { user_id: row.user_id, platform: row.platform, status: "connected", scopes: [Deno.env.get("FB_SCOPES") ?? "public_profile"], connected_at: new Date().toISOString() },
    { onConflict: "user_id,platform" }).select("id").single();
  const enc = await encryptToken(access_token, Deno.env.get("TOKEN_ENC_KEY")!);
  await admin.from("social_tokens").upsert({ account_id: acct!.id, token_ciphertext: toPgBytea(enc), updated_at: new Date().toISOString() });
  await admin.from("audit_log").insert({ user_id: row.user_id, action: "oauth_connected", meta: { platform: row.platform } });
  return back(true);
});

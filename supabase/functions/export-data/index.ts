import { createClient } from "npm:@supabase/supabase-js@2";
import { json } from "../_shared/security.ts";
// Exports ONLY the caller's own data using the caller's JWT (RLS applies).
Deno.serve(async (req) => {
  const db = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_ANON_KEY")!,
    { global: { headers: { Authorization: req.headers.get("Authorization") ?? "" } } });
  const { data: u } = await db.auth.getUser();
  if (!u.user) return json({ error: "unauthorized" }, 401);
  const [profile, events, perms, accounts] = await Promise.all([
    db.from("profiles").select("*").eq("id", u.user.id),
    db.from("activity_events").select("*").eq("actor_id", u.user.id),
    db.from("sharing_permissions").select("*").eq("owner_id", u.user.id),
    db.from("social_accounts").select("platform,status,scopes,connected_at"),
  ]);
  return json({ profile: profile.data, events: events.data, permissions: perms.data, accounts: accounts.data });
});

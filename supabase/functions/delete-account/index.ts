import { createClient } from "npm:@supabase/supabase-js@2";
import { json } from "../_shared/security.ts";
// Full cleanup: FK ON DELETE CASCADE from auth.users -> profiles -> every owned table.
Deno.serve(async (req) => {
  const user = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_ANON_KEY")!,
    { global: { headers: { Authorization: req.headers.get("Authorization") ?? "" } } });
  const { data } = await user.auth.getUser();
  if (!data.user) return json({ error: "unauthorized" }, 401);
  const admin = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
  const { error } = await admin.auth.admin.deleteUser(data.user.id);
  return error ? json({ error: "failed" }, 500) : json({ ok: true });
});

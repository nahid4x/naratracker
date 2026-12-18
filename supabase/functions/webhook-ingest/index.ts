import { createClient } from "npm:@supabase/supabase-js@2";
import { json, verifySignedRequest } from "../_shared/security.ts";

// Verified events from an official, user-authorized platform webhook.
// Headers: x-signature-256 (HMAC of `${x-timestamp}.${body}`), x-timestamp (unix seconds).
Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ error: "method" }, 405);
  const raw = await req.text();
  if (raw.length > 64_000) return json({ error: "too_large" }, 413);
  const ok = await verifySignedRequest(raw, req.headers.get("x-signature-256") ?? "",
    req.headers.get("x-timestamp") ?? "", Deno.env.get("WEBHOOK_SECRET")!);
  if (!ok) return json({ error: "bad_signature" }, 401);

  let body: any; try { body = JSON.parse(raw); } catch { return json({ error: "bad_json" }, 400); }
  if (!["facebook"].includes(body.platform) || !["story", "status", "shared_link", "post"].includes(body.category)
      || !body.event_id || !body.account_id || isNaN(Date.parse(body.occurred_at))) return json({ error: "invalid" }, 400);

  const db = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
  const { data: allowed } = await db.rpc("check_rate_limit", { p_key: `webhook:${body.provider}`, p_max: 600, p_window_secs: 60 });
  if (!allowed) return json({ error: "rate_limited" }, 429);

  const { error: replay } = await db.from("webhook_receipts").insert({ provider: String(body.provider), event_id: String(body.event_id) });
  if (replay) return json({ ok: true, duplicate: true });          // replay: unique (provider,event_id)

  const { data: acct } = await db.from("social_accounts").select("user_id,status")
    .eq("platform", body.platform).eq("id", body.account_id).maybeSingle();
  if (!acct || acct.status !== "connected") return json({ error: "unknown_account" }, 404);

  await db.from("activity_events").upsert({
    actor_id: acct.user_id, platform: body.platform, category: body.category, source_type: "verified",
    source_ref: `${body.provider}:${body.event_id}`, occurred_at: body.occurred_at, dedupe_key: `${body.provider}:${body.event_id}`,
  }, { onConflict: "actor_id,dedupe_key", ignoreDuplicates: true });
  return json({ ok: true });
});

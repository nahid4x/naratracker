import { createClient } from "npm:@supabase/supabase-js@2";
import { json } from "../_shared/security.ts";

// Called by a Supabase Database Webhook on INSERT into notifications.
// Payload is data-only and minimal: just the notification id. The app fetches details after authenticating.
const b64u = (b: ArrayBuffer | string) => btoa(typeof b === "string" ? b : String.fromCharCode(...new Uint8Array(b))).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");

async function fcmAccessToken(sa: { client_email: string; private_key: string }) {
  const now = Math.floor(Date.now() / 1000);
  const head = b64u(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claim = b64u(JSON.stringify({ iss: sa.client_email, scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: "https://oauth2.googleapis.com/token", iat: now, exp: now + 3600 }));
  const pem = sa.private_key.replace(/-----[^-]+-----|\s/g, "");
  const key = await crypto.subtle.importKey("pkcs8", Uint8Array.from(atob(pem), (c) => c.charCodeAt(0)),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
  const sig = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(`${head}.${claim}`));
  const res = await fetch("https://oauth2.googleapis.com/token", { method: "POST",
    headers: { "content-type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion: `${head}.${claim}.${b64u(sig)}` }) });
  return (await res.json()).access_token as string;
}

Deno.serve(async (req) => {
  if (req.headers.get("x-webhook-secret") !== Deno.env.get("PUSH_WEBHOOK_SECRET")) return json({ error: "unauthorized" }, 401);
  const { record } = await req.json();
  if (!record?.recipient_id || !record?.id) return json({ error: "invalid" }, 400);
  const db = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
  const { data: devices } = await db.from("user_devices").select("id,fcm_token").eq("user_id", record.recipient_id).not("fcm_token", "is", null);
  if (!devices?.length) return json({ ok: true, sent: 0 });
  const sa = JSON.parse(Deno.env.get("FCM_SERVICE_ACCOUNT")!);
  const token = await fcmAccessToken(sa);
  let sent = 0;
  for (const d of devices) {
    const r = await fetch(`https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`, { method: "POST",
      headers: { authorization: `Bearer ${token}`, "content-type": "application/json" },
      body: JSON.stringify({ message: { token: d.fcm_token, data: { nid: String(record.id) }, android: { priority: "HIGH" } } }) });
    if (r.ok) sent++; else if (r.status === 404) await db.from("user_devices").update({ fcm_token: null }).eq("id", d.id);
  }
  return json({ ok: true, sent });
});

import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "jsr:@supabase/supabase-js@2";

const headers = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json",
  "Cache-Control": "no-store",
};
const reply = (status: number, body: unknown) =>
  new Response(JSON.stringify(body), { status, headers });
function key(name: string, legacy: string): string {
  const raw = Deno.env.get(name);
  if (raw) {
    try {
      const parsed = JSON.parse(raw);
      if (typeof parsed.default === "string") return parsed.default;
      const first = Object.values(parsed).find((v) => typeof v === "string");
      if (typeof first === "string") return first;
    } catch { return raw; }
  }
  const old = Deno.env.get(legacy);
  if (old) return old;
  throw new Error("configuration_unavailable");
}
async function sha(value: string) {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
  return Array.from(new Uint8Array(digest)).map((b) => b.toString(16).padStart(2, "0")).join("");
}
const uuid = (value: string) =>
  /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(value);

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers });
  if (req.method !== "POST") return reply(405, { ok: false, error: "method_not_allowed" });
  try {
    const raw = await req.text();
    if (raw.length > 4096) return reply(413, { ok: false, error: "request_too_large" });
    const body = JSON.parse(raw);
    const action = String(body.action ?? "");
    const base = Deno.env.get("SUPABASE_URL");
    if (!base) throw new Error("configuration_unavailable");
    const publishable = key("SUPABASE_PUBLISHABLE_KEYS", "SUPABASE_ANON_KEY");
    if (req.headers.get("apikey") !== publishable) return reply(401, { ok: false, error: "invalid_api_key" });
    const secret = key("SUPABASE_SECRET_KEYS", "SUPABASE_SERVICE_ROLE_KEY");
    const db = createClient(base, secret, {
      auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
    });
    const bearer = req.headers.get("authorization")?.match(/^Bearer\s+(.+)$/i)?.[1] ?? "";

    if (action === "counts") {
      if (!bearer) return reply(401, { ok: false, error: "admin_session_required" });
      const auth = createClient(base, publishable, {
        auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
      });
      const { data: userData, error: userError } = await auth.auth.getUser(bearer);
      if (userError || !userData.user) return reply(401, { ok: false, error: "invalid_admin_session" });
      const { data: role, error: roleError } = await db.rpc("check_64tv_admin", { p_user_id: userData.user.id });
      if (roleError || !["owner", "admin"].includes(String(role ?? ""))) {
        return reply(403, { ok: false, error: "admin_required" });
      }
      const { data, error } = await db.rpc("get_live_viewer_counts");
      if (error) return reply(503, { ok: false, error: "viewer_counts_unavailable" });
      const counts: Record<string, number> = {};
      for (const row of data ?? []) counts[String(row.live_channel_id)] = Number(row.viewer_count ?? 0);
      return reply(200, { ok: true, counts, generated_at: new Date().toISOString() });
    }

    if (!bearer || !/^[A-Za-z0-9_-]{40,60}$/.test(bearer)) {
      return reply(401, { ok: false, error: "subscriber_session_required" });
    }
    const { data: session, error: sessionError } = await db.from("subscriber_sessions")
      .select("user_id,expires_at,revoked_at")
      .eq("token_hash", await sha(bearer)).maybeSingle();
    if (sessionError || !session || session.revoked_at ||
        new Date(String(session.expires_at)).getTime() <= Date.now()) {
      return reply(401, { ok: false, error: "invalid_subscriber_session" });
    }
    const { data: account } = await db.from("subscriber_accounts")
      .select("status,expires_at").eq("user_id", session.user_id).maybeSingle();
    if (!account || account.status !== "active" ||
        (account.expires_at && new Date(String(account.expires_at)).getTime() <= Date.now())) {
      return reply(403, { ok: false, error: "subscription_inactive" });
    }

    const sessionId = String(body.session_id ?? "");
    const channelId = String(body.channel_id ?? "");
    if (!uuid(sessionId)) return reply(400, { ok: false, error: "invalid_view_session" });

    if (action === "stop") {
      const { error } = await db.from("live_viewer_sessions")
        .update({ ended_at: new Date().toISOString(), last_seen_at: new Date().toISOString() })
        .eq("session_id", sessionId).eq("user_id", session.user_id).is("ended_at", null);
      if (error) return reply(503, { ok: false, error: "viewer_session_stop_failed" });
      return reply(200, { ok: true });
    }
    if (!["start", "heartbeat"].includes(action) || !uuid(channelId)) {
      return reply(400, { ok: false, error: "invalid_viewer_presence_request" });
    }
    const { data: entitlement } = await db.from("subscriber_live_access")
      .select("live_channel_id").eq("user_id", session.user_id).eq("live_channel_id", channelId).maybeSingle();
    if (!entitlement) return reply(403, { ok: false, error: "channel_not_entitled" });
    const { data: channel } = await db.from("live_channels")
      .select("id").eq("id", channelId).eq("is_active", true).eq("is_published", true).maybeSingle();
    if (!channel) return reply(404, { ok: false, error: "channel_unavailable" });

    const now = new Date().toISOString();
    const { error } = await db.from("live_viewer_sessions").upsert({
      session_id: sessionId,
      user_id: session.user_id,
      live_channel_id: channelId,
      last_seen_at: now,
      ended_at: null,
    }, { onConflict: "session_id" });
    if (error) return reply(503, { ok: false, error: "viewer_presence_update_failed" });
    await db.from("subscriber_sessions").update({ last_used_at: now })
      .eq("token_hash", await sha(bearer)).is("revoked_at", null);
    return reply(200, { ok: true, heartbeat_interval_seconds: 25 });
  } catch {
    return reply(500, { ok: false, error: "internal_error" });
  }
});

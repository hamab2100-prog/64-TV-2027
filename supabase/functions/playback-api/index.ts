import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "jsr:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json",
};

function key(envName: string, legacyName: string): string {
  const raw = Deno.env.get(envName);
  if (raw) {
    try {
      const parsed = JSON.parse(raw);
      if (typeof parsed.default === "string") return parsed.default;
      const first = Object.values(parsed).find((v) => typeof v === "string");
      if (typeof first === "string") return first;
    } catch { return raw; }
  }
  const legacy = Deno.env.get(legacyName);
  if (legacy) return legacy;
  throw new Error("Server configuration unavailable");
}
function response(status: number, body: unknown) {
  return new Response(JSON.stringify(body), { status, headers: cors });
}
function hex(bytes: Uint8Array): string {
  return Array.from(bytes).map((b) => b.toString(16).padStart(2, "0")).join("");
}
function base64url(bytes: Uint8Array): string {
  let binary = "";
  for (const b of bytes) binary += String.fromCharCode(b);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}
async function sha256(value: string): Promise<string> {
  return hex(new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value))));
}
const uuidPattern = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
type Viewer = { userId: string; isAdmin: boolean };
async function authenticateViewer(req: Request, url: string, anonKey: string, admin: ReturnType<typeof createClient>): Promise<Viewer | null> {
  const bearer = req.headers.get("authorization")?.match(/^Bearer\s+(.+)$/i)?.[1];
  if (!bearer) return null;

  // The administrator app continues to use Supabase Auth.
  const auth = createClient(url, anonKey, { auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false } });
  const { data, error } = await auth.auth.getUser(bearer);
  if (!error && data.user) {
    const { data: role } = await admin.rpc("check_64tv_admin", { p_user_id: data.user.id });
    if (["owner", "admin"].includes(String(role ?? ""))) return { userId: data.user.id, isAdmin: true };
  }

  // Viewer-only accounts use opaque, rotating username/password sessions.
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(bearer));
  const tokenHash = Array.from(new Uint8Array(digest)).map((b) => b.toString(16).padStart(2, "0")).join("");
  const { data: session, error: sessionError } = await admin.from("subscriber_sessions")
    .select("id,user_id,expires_at,revoked_at").eq("token_hash", tokenHash).maybeSingle();
  if (sessionError || !session || session.revoked_at ||
      new Date(String(session.expires_at)).getTime() <= Date.now()) return null;

  const { data: account, error: accountError } = await admin.from("subscriber_accounts")
    .select("user_id,status,expires_at").eq("user_id", session.user_id).maybeSingle();
  if (accountError || !account || account.status !== "active" ||
      (account.expires_at && new Date(String(account.expires_at)).getTime() <= Date.now())) return null;
  await admin.from("subscriber_sessions").update({ last_used_at: new Date().toISOString() }).eq("id", session.id);
  return { userId: session.user_id, isAdmin: false };
}
async function hasEntitlement(admin: ReturnType<typeof createClient>, viewer: Viewer, kind: "live" | "media", id: string): Promise<boolean> {
  if (viewer.isAdmin) return true;
  const table = kind === "live" ? "subscriber_live_access" : "subscriber_media_access";
  const column = kind === "live" ? "live_channel_id" : "content_item_id";
  const { data, error } = await admin.from(table).select("user_id")
    .eq("user_id", viewer.userId).eq(column, id).maybeSingle();
  return !error && !!data;
}


Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return response(405, { ok: false, error: "method_not_allowed" });

  try {
    const raw = await req.text();
    if (raw.length > 8192) return response(413, { ok: false, error: "request_too_large" });
    let body: Record<string, unknown>;
    try { body = JSON.parse(raw); } catch { return response(400, { ok: false, error: "invalid_json" }); }

    const url = Deno.env.get("SUPABASE_URL");
    if (!url) throw new Error("Server configuration unavailable");
    const anonKey = key("SUPABASE_PUBLISHABLE_KEYS", "SUPABASE_ANON_KEY");
    if (req.headers.get("apikey") !== anonKey) return response(401, { ok: false, error: "invalid_api_key" });
    const secretKey = key("SUPABASE_SECRET_KEYS", "SUPABASE_SERVICE_ROLE_KEY");
    const admin = createClient(url, secretKey, {
      auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
    });

    const forwarded = req.headers.get("cf-connecting-ip") ??
      req.headers.get("x-forwarded-for")?.split(",")[0]?.trim() ?? "unknown-client";
    const rateHash = await sha256("64tv-live-playback:" + forwarded);
    const { data: allowed, error: rateError } = await admin.rpc("consume_live_playback_limit", {
      p_key_hash: rateHash, p_limit: 30, p_window_seconds: 60,
    });
    if (rateError || allowed !== true) return response(429, { ok: false, error: "rate_limit_exceeded" });

    const action = body.action;
    if (action === "issue_content") {
      const contentId = String(body.content_id ?? "");
      if (!uuidPattern.test(contentId)) return response(400, { ok: false, error: "invalid_content_id" });
      const viewer = await authenticateViewer(req, url, anonKey, admin);
      if (!viewer) return response(403, { ok: false, error: "subscription_or_admin_required" });
      if (!await hasEntitlement(admin, viewer, "media", contentId)) return response(403, { ok: false, error: "content_not_in_subscription" });
      const userId = viewer.userId;
      const token = base64url(crypto.getRandomValues(new Uint8Array(32)));
      const tokenHash = await sha256(token);
      const { data, error } = await admin.rpc("issue_content_playback_token", {
        p_content_id: contentId, p_token_hash: tokenHash, p_user_id: userId, p_ttl_seconds: 180,
      });
      if (error || !data) return response(404, { ok: false, error: "playback_unavailable" });
      return response(200, { ok: true, playback_uri: "64tv://content-play/" + token, token, expires_at: data.expires_at });
    }

    if (action === "resolve_content") {
      const rawToken = String(body.token ?? body.playback_uri ?? "");
      const token = rawToken.startsWith("64tv://content-play/") ? rawToken.slice("64tv://content-play/".length) : rawToken;
      if (!/^[A-Za-z0-9_-]{40,60}$/.test(token)) return response(400, { ok: false, error: "invalid_playback_token" });
      const tokenHash = await sha256(token);
      const viewer = await authenticateViewer(req, url, anonKey, admin);
      if (!viewer) return response(403, { ok: false, error: "subscription_or_admin_required" });
      const { data, error } = await admin.rpc("resolve_content_playback_token", {
        p_token_hash: tokenHash, p_request_user_id: viewer.userId,
      });
      if (error || !data) return response(410, { ok: false, error: "playback_token_expired" });
      const sources = Array.isArray(data.sources) ? data.sources.slice(0, 8) : [];
      if (sources.length === 0) return response(404, { ok: false, error: "playback_unavailable" });
      return response(200, { ok: true, content_id: data.content_id, servers: sources.map((s: Record<string, unknown>) => ({
        url: s.source_url, type: s.source_kind, headers: s.request_headers ?? {}, quality: s.quality_label ?? "",
      })) });
    }

    if (action === "resolve_all") {
      const channelId = String(body.channel_id ?? "");
      if (!uuidPattern.test(channelId)) return response(400, { ok: false, error: "invalid_channel_id" });
      const viewer = await authenticateViewer(req, url, anonKey, admin);
      if (!viewer) return response(403, { ok: false, error: "subscription_or_admin_required" });
      if (!await hasEntitlement(admin, viewer, "live", channelId)) return response(403, { ok: false, error: "content_not_in_subscription" });
      const { data: serverRows, error: serverError } = await admin.rpc("get_live_channel_servers", {
        p_channel_id: channelId,
      });
      if (serverError || !Array.isArray(serverRows) || serverRows.length === 0) {
        return response(404, { ok: false, error: "servers_unavailable" });
      }
      const resolvedServers: Array<Record<string, unknown>> = [];
      for (const server of serverRows.slice(0, 8)) {
        const sourceId = String(server.source_id ?? "");
        if (!uuidPattern.test(sourceId)) continue;
        try {
          const token = base64url(crypto.getRandomValues(new Uint8Array(32)));
          const tokenHash = await sha256(token);
          const { data: issued, error: issueError } = await admin.rpc("issue_live_playback_token", {
            p_channel_id: channelId,
            p_source_id: sourceId,
            p_token_hash: tokenHash,
            p_user_id: viewer.userId,
            p_ttl_seconds: 180,
          });
          if (issueError || !issued) continue;
          const { data: stream, error: resolveError } = await admin.rpc("resolve_live_playback_token", {
            p_token_hash: tokenHash, p_request_user_id: viewer.userId,
          });
          if (resolveError || !stream || typeof stream.source_url !== "string") continue;
          resolvedServers.push({
            name: server.server_name ?? "سيرفر",
            quality: server.quality_label ?? "",
            priority: server.priority ?? 100,
            url: stream.source_url,
            type: stream.source_kind,
            headers: stream.request_headers ?? {},
            expires_at: stream.expires_at,
          });
        } catch {
          // An unavailable backup is skipped; the remaining servers stay usable.
        }
      }
      if (resolvedServers.length === 0) return response(404, { ok: false, error: "playback_unavailable" });
      return response(200, { ok: true, servers: resolvedServers });
    }

    if (action === "servers") {
      const channelId = String(body.channel_id ?? "");
      if (!uuidPattern.test(channelId)) return response(400, { ok: false, error: "invalid_channel_id" });
      const viewer = await authenticateViewer(req, url, anonKey, admin);
      if (!viewer) return response(403, { ok: false, error: "subscription_or_admin_required" });
      if (!await hasEntitlement(admin, viewer, "live", channelId)) return response(403, { ok: false, error: "content_not_in_subscription" });
      const { data, error } = await admin.rpc("get_live_channel_servers", { p_channel_id: channelId });
      if (error) return response(404, { ok: false, error: "servers_unavailable" });
      return response(200, { ok: true, servers: data ?? [] });
    }

    if (action === "issue") {
      const channelId = String(body.channel_id ?? "");
      const sourceId = body.source_id == null ? null : String(body.source_id);
      if (!uuidPattern.test(channelId) || (sourceId && !uuidPattern.test(sourceId))) {
        return response(400, { ok: false, error: "invalid_playback_selection" });
      }
      const viewer = await authenticateViewer(req, url, anonKey, admin);
      if (!viewer) return response(403, { ok: false, error: "subscription_or_admin_required" });
      if (!await hasEntitlement(admin, viewer, "live", channelId)) return response(403, { ok: false, error: "content_not_in_subscription" });
      const userId = viewer.userId;
      const bytes = crypto.getRandomValues(new Uint8Array(32));
      const token = base64url(bytes);
      const tokenHash = await sha256(token);
      const { data, error } = await admin.rpc("issue_live_playback_token", {
        p_channel_id: channelId, p_source_id: sourceId, p_token_hash: tokenHash,
        p_user_id: userId, p_ttl_seconds: 180,
      });
      if (error || !data) return response(404, { ok: false, error: "playback_unavailable" });
      return response(200, {
        ok: true, playback_uri: "64tv://play/" + token,
        token, source_id: data.source_id, expires_at: data.expires_at,
      });
    }

    if (action === "resolve") {
      const rawToken = String(body.token ?? body.playback_uri ?? "");
      const token = rawToken.startsWith("64tv://play/") ? rawToken.slice("64tv://play/".length) : rawToken;
      if (!/^[A-Za-z0-9_-]{40,60}$/.test(token)) return response(400, { ok: false, error: "invalid_playback_token" });
      const tokenHash = await sha256(token);
      const viewer = await authenticateViewer(req, url, anonKey, admin);
      if (!viewer) return response(403, { ok: false, error: "subscription_or_admin_required" });
      const { data, error } = await admin.rpc("resolve_live_playback_token", {
        p_token_hash: tokenHash, p_request_user_id: viewer.userId,
      });
      if (error || !data) return response(410, { ok: false, error: "playback_token_expired" });
      return response(200, {
        ok: true,
        stream: {
          url: data.source_url,
          type: data.source_kind,
          headers: data.request_headers,
          quality: data.quality_label,
          expires_at: data.expires_at,
        },
      });
    }

    return response(400, { ok: false, error: "unsupported_action" });
  } catch {
    return response(500, { ok: false, error: "internal_error" });
  }
});

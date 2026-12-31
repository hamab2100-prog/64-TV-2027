import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "jsr:@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json",
};

function defaultKey(envName: string, legacyName: string): string {
  const raw = Deno.env.get(envName);
  if (raw) {
    try {
      const parsed = JSON.parse(raw);
      if (typeof parsed.default === "string") return parsed.default;
      const first = Object.values(parsed).find((v) => typeof v === "string");
      if (typeof first === "string") return first;
    } catch {
      return raw;
    }
  }
  const legacy = Deno.env.get(legacyName);
  if (legacy) return legacy;
  throw new Error("Required server configuration is unavailable");
}

function respond(status: number, body: Record<string, unknown>) {
  return new Response(JSON.stringify(body), { status, headers: corsHeaders });
}

const liveReadActions = new Set([
  "live_channels.list", "live_channel_sources.list", "classification_rules.list",
]);
const readOnlyActions = new Set([
  "overview", "repositories.list", "addons.list", "categories.list", "sync_runs.list",
  ...liveReadActions,
]);
const operatorActions = new Set([...readOnlyActions, "content.assign_category", "live_channels.set_category"]);
const liveAdminActions = new Set([
  "live_channels.list", "live_channel_sources.list", "classification_rules.list",
  "live_channels.set_category", "live_channels.reclassify", "live_channels.set_status",
  "live_channel_sources.set_priority",
]);
const ownerAdminRoles = new Set(["owner", "admin"]);

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return respond(405, { ok: false, error: "method_not_allowed" });

  const authorization = req.headers.get("authorization") ?? "";
  const match = authorization.match(/^Bearer\s+(.+)$/i);
  if (!match) return respond(401, { ok: false, error: "authentication_required" });

  let body: { action?: unknown; payload?: unknown };
  try {
    const raw = await req.text();
    if (raw.length > 32768) return respond(413, { ok: false, error: "request_too_large" });
    body = JSON.parse(raw);
  } catch {
    return respond(400, { ok: false, error: "invalid_json" });
  }

  if (typeof body.action !== "string" || body.action.length > 80) {
    return respond(400, { ok: false, error: "invalid_action" });
  }
  const payload = body.payload ?? {};
  if (typeof payload !== "object" || payload === null || Array.isArray(payload)) {
    return respond(400, { ok: false, error: "invalid_payload" });
  }

  try {
    const url = Deno.env.get("SUPABASE_URL");
    if (!url) throw new Error("Required server configuration is unavailable");
    const publishableKey = defaultKey("SUPABASE_PUBLISHABLE_KEYS", "SUPABASE_ANON_KEY");
    const secretKey = defaultKey("SUPABASE_SECRET_KEYS", "SUPABASE_SERVICE_ROLE_KEY");

    const authClient = createClient(url, publishableKey, {
      auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
    });
    const { data: authData, error: authError } = await authClient.auth.getUser(match[1]);
    if (authError || !authData.user) return respond(401, { ok: false, error: "invalid_session" });

    const adminClient = createClient(url, secretKey, {
      auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
    });

    const logSecurity = async (reason: string, role: string | null = null) => {
      await adminClient.rpc("log_64tv_security_event", {
        p_actor_id: authData.user.id,
        p_action: body.action as string,
        p_reason: reason,
        p_role: role,
      });
    };

    const { data: role, error: roleError } = await adminClient.rpc("check_64tv_admin", {
      p_user_id: authData.user.id,
    });
    if (roleError || !role) {
      await logSecurity("admin_access_denied");
      return respond(403, { ok: false, error: "admin_access_denied" });
    }

    if (role === "auditor" && !readOnlyActions.has(body.action)) {
      await logSecurity("role_forbidden", role);
      return respond(403, { ok: false, error: "role_not_permitted" });
    }
    if (role === "operator" && !operatorActions.has(body.action)) {
      await logSecurity("role_forbidden", role);
      return respond(403, { ok: false, error: "role_not_permitted" });
    }

    const { data: allowed, error: limitError } = await adminClient.rpc("consume_64tv_admin_limit", {
      p_actor_id: authData.user.id,
      p_action: body.action,
      p_limit: 90,
      p_window_seconds: 60,
    });
    if (limitError) return respond(503, { ok: false, error: "security_check_unavailable" });
    if (allowed !== true) {
      await logSecurity("rate_limit_exceeded", role);
      return respond(429, { ok: false, error: "rate_limit_exceeded" });
    }

    const rpcName = liveAdminActions.has(body.action) ? "live_admin_api" : "admin_api";
    const { data, error } = await adminClient.rpc(rpcName, {
      p_actor_id: authData.user.id,
      p_action: body.action,
      p_payload: payload,
    });
    if (error) {
      const msg = error.message ?? "";
      await logSecurity("admin_action_rejected", role);
      if (msg.includes("forbidden") || msg.includes("unauthorized")) {
        return respond(403, { ok: false, error: "admin_access_denied" });
      }
      if (msg.includes("not_found")) return respond(404, { ok: false, error: "resource_not_found" });
      if (msg.includes("unsupported_action") || msg.includes("invalid_") ||
          msg.includes("approval_required")) {
        return respond(400, { ok: false, error: "invalid_request" });
      }
      return respond(400, { ok: false, error: "request_rejected" });
    }

    let safeData = data;
    if (!ownerAdminRoles.has(role) && Array.isArray(data)) {
      safeData = data.map((item: Record<string, unknown>) => {
        const clean = { ...item };
        delete clean.source_url;
        delete clean.repository_url;
        return clean;
      });
    }
    return respond(200, { ok: true, role, data: safeData });
  } catch {
    return respond(500, { ok: false, error: "internal_error" });
  }
});

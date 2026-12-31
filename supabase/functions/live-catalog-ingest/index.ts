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
function respond(status: number, body: unknown) {
  return new Response(JSON.stringify(body), { status, headers: cors });
}
function encodePathPart(value: string): string {
  return encodeURIComponent(value).replace(/[!'()*]/g, (c) =>
    "%" + c.charCodeAt(0).toString(16).toUpperCase()
  );
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return respond(405, { ok: false, error: "method_not_allowed" });

  const bearer = req.headers.get("authorization")?.match(/^Bearer\s+(.+)$/i)?.[1];
  if (!bearer) return respond(401, { ok: false, error: "authentication_required" });

  try {
    const raw = await req.text();
    if (raw.length > 1_500_000) return respond(413, { ok: false, error: "request_too_large" });
    let body: Record<string, unknown>;
    try { body = JSON.parse(raw); } catch { return respond(400, { ok: false, error: "invalid_json" }); }

    const items = body.items;
    if (!Array.isArray(items) || items.length === 0 || items.length > 500) {
      return respond(400, { ok: false, error: "invalid_catalog_batch" });
    }

    const url = Deno.env.get("SUPABASE_URL");
    if (!url) throw new Error("Server configuration unavailable");
    const publishable = key("SUPABASE_PUBLISHABLE_KEYS", "SUPABASE_ANON_KEY");
    const secret = key("SUPABASE_SECRET_KEYS", "SUPABASE_SERVICE_ROLE_KEY");

    const auth = createClient(url, publishable, {
      auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
    });
    const { data: userData, error: authError } = await auth.auth.getUser(bearer);
    if (authError || !userData.user) return respond(401, { ok: false, error: "invalid_session" });

    const admin = createClient(url, secret, {
      auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
    });
    const { data: role, error: roleError } = await admin.rpc("check_64tv_admin", {
      p_user_id: userData.user.id,
    });
    if (roleError || !["owner", "admin"].includes(role)) {
      return respond(403, { ok: false, error: "admin_access_denied" });
    }

    const { data: allowed, error: limitError } = await admin.rpc("consume_64tv_admin_limit", {
      p_actor_id: userData.user.id,
      p_action: "live_catalog.ingest",
      p_limit: 8,
      p_window_seconds: 60,
    });
    if (limitError || allowed !== true) return respond(429, { ok: false, error: "rate_limit_exceeded" });

    const safeItems = items.flatMap((rawItem) => {
      if (!rawItem || typeof rawItem !== "object") return [];
      const item = rawItem as Record<string, unknown>;
      const pluginId = String(item.plugin_id ?? "").trim().slice(0, 160);
      const itemUrl = String(item.item_url ?? "").trim().slice(0, 2048);
      const title = String(item.title ?? "").trim().slice(0, 200);
      const addonSourceUrl = String(item.addon_source_url ?? "").trim().slice(0, 2048);
      if (!pluginId || !/^https?:\/\//i.test(itemUrl) || !title || !/^https:\/\//i.test(addonSourceUrl)) return [];
      const pluginRef = "cs3://" + encodePathPart(pluginId) + "/0/" + encodePathPart(itemUrl);
      const logo = String(item.logo_url ?? "").trim().slice(0, 2048);
      return [{
        plugin_id: pluginId,
        item_url: itemUrl,
        title,
        addon_source_url: addonSourceUrl,
        plugin_ref: pluginRef,
        category_name: String(item.category_name ?? "").trim().slice(0, 120),
        country_code: String(item.country_code ?? "").trim().slice(0, 3),
        country_name: String(item.country_name ?? "").trim().slice(0, 80),
        language: String(item.language ?? "").trim().slice(0, 40),
        logo_url: /^https:\/\//i.test(logo) ? logo : "",
        priority: Number.isInteger(item.priority) ? item.priority : 100,
      }];
    });

    if (safeItems.length === 0) return respond(400, { ok: false, error: "no_valid_live_catalog_items" });
    const { data, error } = await admin.rpc("ingest_live_catalog_batch", {
      p_actor_id: userData.user.id,
      p_items: safeItems,
    });
    if (error) return respond(400, { ok: false, error: "catalog_ingestion_rejected" });
    return respond(200, { ok: true, result: data });
  } catch {
    return respond(500, { ok: false, error: "internal_error" });
  }
});

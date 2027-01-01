import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "jsr:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json",
  "Cache-Control": "no-store",
};
const reply = (status: number, body: unknown) =>
  new Response(JSON.stringify(body), { status, headers: cors });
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
const str = (value: unknown, max: number) => String(value ?? "").trim().slice(0, max);
Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return reply(405, { ok: false, error: "method_not_allowed" });
  const bearer = req.headers.get("authorization")?.match(/^Bearer\s+(.+)$/i)?.[1];
  if (!bearer) return reply(401, { ok: false, error: "authentication_required" });
  try {
    const raw = await req.text();
    if (raw.length > 1500000) return reply(413, { ok: false, error: "request_too_large" });
    let body: Record<string, unknown>;
    try { body = JSON.parse(raw); } catch { return reply(400, { ok: false, error: "invalid_json" }); }
    const section = str(body.section, 20).toLowerCase();
    if (!["movies", "series"].includes(section)) return reply(400, { ok: false, error: "invalid_section" });
    if (!Array.isArray(body.items) || body.items.length === 0 || body.items.length > 500) {
      return reply(400, { ok: false, error: "invalid_catalog_batch" });
    }

    const base = Deno.env.get("SUPABASE_URL");
    if (!base) throw new Error("configuration_unavailable");
    const publishable = key("SUPABASE_PUBLISHABLE_KEYS", "SUPABASE_ANON_KEY");
    if (req.headers.get("apikey") !== publishable) return reply(401, { ok: false, error: "invalid_api_key" });
    const auth = createClient(base, publishable, {
      auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
    });
    const { data: userData, error: authError } = await auth.auth.getUser(bearer);
    if (authError || !userData.user) return reply(401, { ok: false, error: "invalid_session" });

    const db = createClient(base, key("SUPABASE_SECRET_KEYS", "SUPABASE_SERVICE_ROLE_KEY"), {
      auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
    });
    const { data: role, error: roleError } = await db.rpc("check_64tv_admin", { p_user_id: userData.user.id });
    if (roleError || !["owner", "admin"].includes(String(role ?? ""))) {
      return reply(403, { ok: false, error: "admin_required" });
    }
    const { data: allowed, error: rateError } = await db.rpc("consume_64tv_admin_limit", {
      p_actor_id: userData.user.id,
      p_action: "media.cs3.catalog.sync",
      p_limit: 8,
      p_window_seconds: 60,
    });
    if (rateError || allowed !== true) return reply(429, { ok: false, error: "rate_limit_exceeded" });

    const safeItems: Record<string, unknown>[] = [];
    const skippedItems: Array<{ addon: string; title: string; reason: string }> = [];
    let edgeSkipped = 0;
    const addSkipped = (addon: string, title: string, reason: string) => {
      edgeSkipped++;
      if (skippedItems.length < 200) skippedItems.push({ addon, title, reason });
    };

    for (const rawItem of body.items) {
      if (!rawItem || typeof rawItem !== "object" || Array.isArray(rawItem)) {
        addSkipped("إضافة غير معروفة", "عنصر بلا عنوان", "صيغة العنصر ليست كائناً صالحاً");
        continue;
      }
      const item = rawItem as Record<string, unknown>;
      const pluginId = str(item.plugin_id, 160);
      const pluginName = str(item.plugin_name, 200) || pluginId || "إضافة غير معروفة";
      const itemUrl = str(item.item_url, 2048);
      const addonSourceUrl = str(item.addon_source_url, 2048);
      const pluginRef = str(item.plugin_ref, 4096);
      const title = str(item.title, 200) || "عنصر بلا عنوان";
      const itemType = str(item.content_type, 16).toLowerCase();

      const restrictedText = [
        title, str(item.category_name, 120), str(item.tv_type, 80), pluginName,
      ].join(" ").toLowerCase();
      if (item.is_adult === true || item.nsfw === true ||
          /(^|[^a-z])(adult|xxx|porn|pornography|hentai|erotic)([^a-z]|$)|18\s*\+/i.test(restrictedText)) {
        addSkipped(pluginName, "محتوى محجوب لملاءمة العمر", "محتوى مقيّد عمرياً");
        continue;
      }

      let reason = "";
      if (!pluginId) reason = "معرّف الإضافة مفقود";
      else if (!/^https?:\/\//i.test(itemUrl)) reason = "مرجع العنصر ليس رابط HTTP/HTTPS صالحاً";
      else if (!/^https:\/\//i.test(addonSourceUrl)) reason = "رابط مصدر الإضافة غير صالح";
      else if (!/^cs3:\/\/[A-Za-z0-9._%+_-]{1,240}\/0\/https?%3A%2F%2F/i.test(pluginRef)) reason = "مرجع تشغيل CS3 غير صالح";
      else if (!title || title === "عنصر بلا عنوان") reason = "عنوان العنصر مفقود";
      else if (itemType !== (section === "movies" ? "movie" : "series")) reason = "نوع العنصر لا يطابق القسم";
      if (reason) {
        addSkipped(pluginName, title, reason);
        continue;
      }

      safeItems.push({
        plugin_id: pluginId,
        plugin_name: pluginName,
        item_url: itemUrl,
        addon_source_url: addonSourceUrl,
        plugin_ref: pluginRef,
        content_type: itemType,
        title,
        category_name: str(item.category_name, 120),
        poster_url: str(item.poster_url, 2048),
        backdrop_url: str(item.backdrop_url, 2048),
        year: Number.isInteger(item.year) ? item.year : null,
        tv_type: str(item.tv_type, 80),
        is_anime: item.is_anime === true,
        episode_count: Number.isInteger(item.episode_count) ? item.episode_count : null,
      });
    }

    if (safeItems.length === 0) {
      await db.rpc("log_64tv_security_event", {
        p_actor_id: userData.user.id,
        p_action: "media.cs3.catalog.sync",
        p_reason: "section=" + section + "; saved=0; skipped=" + edgeSkipped,
        p_role: String(role),
      });
      return reply(200, {
        ok: true,
        section,
        result: { saved: 0, sources: 0, skipped: edgeSkipped, skipped_items: skippedItems },
      });
    }

    const { data, error } = await db.rpc("ingest_cs3_media_batch", {
      p_actor_id: userData.user.id,
      p_items: safeItems,
    });
    if (error) return reply(400, { ok: false, error: "cs3_catalog_ingestion_rejected" });
    const databaseDetails = Array.isArray(data?.skipped_items) ? data.skipped_items : [];
    const result = {
      ...(data ?? {}),
      skipped: Number(data?.skipped ?? 0) + edgeSkipped,
      skipped_items: [...skippedItems, ...databaseDetails].slice(0, 250),
    };
    await db.rpc("log_64tv_security_event", {
      p_actor_id: userData.user.id,
      p_action: "media.cs3.catalog.sync",
      p_reason: "section=" + section + "; saved=" + String(data?.saved ?? 0) + "; skipped=" + String(result.skipped),
      p_role: String(role),
    });
    return reply(200, { ok: true, section, result });
  } catch {
    return reply(500, { ok: false, error: "internal_error" });
  }
});

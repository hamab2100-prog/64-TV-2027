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

function secret(name: string, legacy: string): string {
  const raw = Deno.env.get(name);
  if (raw) {
    try {
      const obj = JSON.parse(raw);
      if (typeof obj.default === "string") return obj.default;
      const value = Object.values(obj).find((x) => typeof x === "string");
      if (typeof value === "string") return value;
    } catch { return raw; }
  }
  const old = Deno.env.get(legacy);
  if (old) return old;
  throw new Error("server_configuration_unavailable");
}

function catalogUrl(raw: string): URL | null {
  try {
    const url = new URL(raw);
    if (url.protocol !== "https:" || url.username || url.password || url.port ||
        url.hostname.toLowerCase() !== "raw.githubusercontent.com" ||
        url.pathname.split("/").filter(Boolean).length < 4) return null;
    return url;
  } catch { return null; }
}

function arrayFor(root: unknown, section: string): unknown[] {
  if (Array.isArray(root)) return root;
  if (!root || typeof root !== "object") return [];
  const obj = root as Record<string, unknown>;
  const keys = section === "movies"
    ? ["movies", "movie", "videos", "video", "films", "film", "content", "catalog", "items", "results", "data"]
    : ["series", "shows", "tvshows", "tv_shows", "seasons", "content", "catalog", "items", "results", "data"];
  for (const key of keys) {
    if (Array.isArray(obj[key])) return obj[key] as unknown[];
  }
  return [];
}

const str = (value: unknown, max = 200) => String(value ?? "").trim().slice(0, max);

function headersOf(value: unknown): Record<string, string> {
  if (!value || typeof value !== "object" || Array.isArray(value)) return {};
  const out: Record<string, string> = {};
  for (const [key, raw] of Object.entries(value as Record<string, unknown>).slice(0, 10)) {
    const name = key.trim();
    const content = str(raw, 512);
    if (/^[A-Za-z0-9-]{1,64}$/.test(name) && content &&
        !/^(host|content-length|connection|transfer-encoding|proxy-)/i.test(name)) out[name] = content;
  }
  return out;
}

async function readCatalog(url: URL): Promise<unknown> {
  const response = await fetch(url, {
    redirect: "manual",
    signal: AbortSignal.timeout(25000),
    headers: { Accept: "application/json" },
  });
  if (!response.ok || [301, 302, 303, 307, 308].includes(response.status)) {
    throw new Error("catalog_unavailable");
  }
  const bytes = new Uint8Array(await response.arrayBuffer());
  if (bytes.length > 12_000_000) throw new Error("catalog_too_large");
  return JSON.parse(new TextDecoder("utf-8", { fatal: true }).decode(bytes).replace(/^\uFEFF/, ""));
}

type SkippedItem = { addon: string; title: string; reason: string };

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return reply(405, { ok: false, error: "method_not_allowed" });

  try {
    const base = Deno.env.get("SUPABASE_URL");
    if (!base) throw new Error("server_configuration_unavailable");
    const anon = secret("SUPABASE_PUBLISHABLE_KEYS", "SUPABASE_ANON_KEY");
    if (req.headers.get("apikey") !== anon) return reply(401, { ok: false, error: "invalid_api_key" });
    const bearer = req.headers.get("authorization")?.match(/^Bearer\s+(.+)$/i)?.[1];
    if (!bearer) return reply(401, { ok: false, error: "admin_session_required" });

    const auth = createClient(base, anon, {
      auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
    });
    const { data: userData, error: userError } = await auth.auth.getUser(bearer);
    if (userError || !userData.user) return reply(401, { ok: false, error: "invalid_session" });

    const db = createClient(base, secret("SUPABASE_SECRET_KEYS", "SUPABASE_SERVICE_ROLE_KEY"), {
      auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
    });
    const { data: role, error: roleError } = await db.rpc("check_64tv_admin", { p_user_id: userData.user.id });
    if (roleError || !["owner", "admin"].includes(String(role ?? ""))) {
      return reply(403, { ok: false, error: "admin_required" });
    }
    const { data: rate, error: rateError } = await db.rpc("consume_64tv_admin_limit", {
      p_actor_id: userData.user.id, p_action: "media.catalog.sync", p_limit: 8, p_window_seconds: 60,
    });
    if (rateError || rate !== true) return reply(429, { ok: false, error: "rate_limit_exceeded" });

    const raw = await req.text();
    if (raw.length > 1024) return reply(413, { ok: false, error: "request_too_large" });
    let body: Record<string, unknown>;
    try { body = JSON.parse(raw); } catch { return reply(400, { ok: false, error: "invalid_json" }); }
    const section = str(body.section, 20).toLowerCase();
    if (!["movies", "series"].includes(section)) return reply(400, { ok: false, error: "invalid_section" });

    const { data: addons, error: addonError } = await db.rpc("get_approved_addon_sources", { p_section: section });
    if (addonError || !Array.isArray(addons)) return reply(503, { ok: false, error: "addon_catalog_unavailable" });

    let saved = 0;
    let sources = 0;
    let skipped = 0;
    let addonsRead = 0;
    const skippedItems: SkippedItem[] = [];
    const addSkipped = (addon: string, title: string, reason: string, count = 1) => {
      skipped += count;
      if (skippedItems.length < 250) skippedItems.push({ addon, title, reason });
    };

    const jsonAddons = addons.filter((item) =>
      String((item as Record<string, unknown>).source_type ?? "").toLowerCase() === "json"
    );
    let cursor = 0;

    async function worker() {
      while (true) {
        const index = cursor++;
        if (index >= jsonAddons.length) return;
        const addon = jsonAddons[index] as Record<string, unknown>;
        const addonName = str(addon.name, 200) || "إضافة بلا اسم";
        const url = catalogUrl(str(addon.source_url, 2048));
        if (!url) {
          addSkipped(addonName, "مصدر الإضافة", "رابط المصدر ليس رابط JSON خاماً صالحاً على GitHub");
          continue;
        }

        let root: unknown;
        try {
          root = await readCatalog(url);
          addonsRead++;
        } catch (error) {
          const reason = error instanceof Error && error.message === "catalog_too_large"
            ? "حجم ملف الكتالوج أكبر من الحد الآمن (12 MB)"
            : "تعذر قراءة ملف الكتالوج أو أن JSON غير صالح";
          addSkipped(addonName, "ملف الإضافة", reason);
          continue;
        }

        const rawItems = arrayFor(root, section);
        if (rawItems.length === 0) {
          addSkipped(addonName, section, "لم يُعثر على قائمة عناصر لهذا القسم داخل ملف JSON");
          continue;
        }

        const batch: Record<string, unknown>[] = [];
        const seen = new Set<string>();

        for (const [index, rawItem] of rawItems.entries()) {
          if (!rawItem || typeof rawItem !== "object" || Array.isArray(rawItem)) {
            addSkipped(addonName, "عنصر رقم " + (index + 1), "صيغة العنصر ليست كائناً صالحاً");
            continue;
          }
          const item = rawItem as Record<string, unknown>;
          const stream = str(item.stream_url ?? item.streamUrl ?? item.url ?? item.link, 2048);
          const title = str(item.title ?? item.name ?? item.label, 200) || addonName + " " + (index + 1);
          const restrictedText = [
            title, str(item.group_title, 120), str(item.category, 120),
            ...(Array.isArray(item.genres) ? item.genres.map((value) => str(value, 60)) : []),
          ].join(" ").toLowerCase();
          if (item.adult === true || item.is_adult === true || item.nsfw === true ||
              /(^|[^a-z])(adult|xxx|porn|pornography|hentai|erotic)([^a-z]|$)|18\\s*\\+/i.test(restrictedText)) {
            addSkipped(addonName, "محتوى محجوب لملاءمة العمر", "محتوى مقيّد عمرياً");
            continue;
          }
          if (!/^https?:\/\//i.test(stream)) {
            addSkipped(addonName, title, "لا يحتوي العنصر على رابط تشغيل HTTP/HTTPS صالح");
            continue;
          }

          const year = Number(item.year) || null;
          const identity = str(item.id ?? item.slug, 180) || title.toLowerCase() + "|" + String(year ?? "");
          const key = (identity + "|" + stream).toLowerCase();
          if (seen.has(key)) {
            addSkipped(addonName, title, "عنصر مكرر داخل الإضافة؛ تم الاحتفاظ بنسخة واحدة");
            continue;
          }
          seen.add(key);
          const genres = Array.isArray(item.genres)
            ? item.genres.map((value) => str(value, 60)).filter(Boolean).slice(0, 12)
            : [];

          batch.push({
            addon_id: addon.id,
            source_item_id: identity,
            content_type: section === "movies" ? "movie" : "series",
            title,
            original_title: str(item.original_title, 200) || null,
            description: str(item.description ?? item.plot, 4000) || null,
            poster_url: str(item.poster_url ?? item.poster ?? item.logo, 2048) || null,
            backdrop_url: str(item.backdrop_url ?? item.backdrop, 2048) || null,
            year,
            language: str(item.language, 60) || null,
            country: str(item.country, 80) || null,
            genres,
            duration_minutes: Number(item.duration_minutes ?? item.duration) || null,
            season_count: Number(item.season_count) || null,
            episode_count: Number(item.episode_count) || null,
            source_url: stream,
            request_headers: headersOf(item.headers ?? item.headers_json),
            quality_label: str(item.quality, 40) || null,
            category_name: str(item.group_title ?? item.category ?? addonName, 120),
          });
        }

        for (let offset = 0; offset < batch.length; offset += 100) {
          const part = batch.slice(offset, offset + 100);
          const { data, error } = await db.rpc("ingest_approved_media_batch", { p_items: part });
          if (error) {
            addSkipped(addonName, "دفعة من " + part.length + " عنصر", "رفضت قاعدة البيانات حفظ هذه الدفعة", part.length);
            continue;
          }
          saved += Number(data?.saved ?? 0);
          sources += Number(data?.sources ?? 0);
          const dbSkipped = Number(data?.skipped ?? 0);
          if (dbSkipped > 0) {
            addSkipped(addonName, "عناصر من دفعة الحفظ", "رفضت قاعدة البيانات بعض العناصر؛ راجع سجل التدقيق", dbSkipped);
          }
          const details = Array.isArray(data?.skipped_items) ? data.skipped_items : [];
          for (const detail of details) {
            if (skippedItems.length >= 250) break;
            const item = detail as Record<string, unknown>;
            skippedItems.push({
              addon: str(item.addon, 200) || addonName,
              title: str(item.title, 200) || "(بدون عنوان)",
              reason: str(item.reason, 300) || "سبب غير محدد",
            });
          }
        }
      }
    }

    await Promise.all(Array.from({ length: Math.min(6, jsonAddons.length) }, () => worker()));

    await db.rpc("log_64tv_security_event", {
      p_actor_id: userData.user.id,
      p_action: "media.catalog.sync",
      p_reason: "section=" + section + "; addons=" + jsonAddons.length + "; read=" + addonsRead +
        "; saved=" + saved + "; sources=" + sources + "; skipped=" + skipped,
      p_role: String(role),
    });

    return reply(200, {
      ok: true, section, addons_seen: jsonAddons.length, addons_read: addonsRead,
      saved, sources, skipped, skipped_items: skippedItems,
      skipped_items_truncated: skipped > skippedItems.length,
    });
  } catch {
    return reply(500, { ok: false, error: "internal_error" });
  }
});

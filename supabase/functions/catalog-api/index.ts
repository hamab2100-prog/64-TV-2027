import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "jsr:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "GET, OPTIONS",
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

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "GET") return response(405, { ok: false, error: "method_not_allowed" });
  try {
    const url = Deno.env.get("SUPABASE_URL");
    if (!url) throw new Error("Server configuration unavailable");
    const anonKey = key("SUPABASE_PUBLISHABLE_KEYS", "SUPABASE_ANON_KEY");
    if (req.headers.get("apikey") !== anonKey) return response(401, { ok: false, error: "invalid_api_key" });

    const client = createClient(url, anonKey, {
      auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
    });
    const params = new URL(req.url).searchParams;
    const limit = Math.max(1, Math.min(Number(params.get("limit") ?? "200") || 200, 300));
    const categoryId = params.get("category_id");
    const search = (params.get("q") ?? "").trim().slice(0, 80);

    const [categoryResult, channelResult] = await Promise.all([
      client.from("categories")
        .select("id,slug,name,content_type,parent_id,display_order,icon_url,poster_url")
        .eq("content_type", "live_tv").eq("is_active", true)
        .order("display_order", { ascending: true }).order("name", { ascending: true }),
      (async () => {
        let query = client.from("live_channel_catalog")
          .select("id,title,country_code,country_name,language,category_id,category_slug,category_name,category_parent_id,logo_url,poster_url,available_servers,display_order,updated_at")
          .order("display_order", { ascending: true }).order("title", { ascending: true }).limit(limit);
        if (categoryId) query = query.eq("category_id", categoryId);
        if (search) query = query.ilike("title", `%${search.replace(/[%_]/g, "")}%`);
        return await query;
      })(),
    ]);
    if (categoryResult.error || channelResult.error) {
      return response(503, { ok: false, error: "catalog_unavailable" });
    }
    return response(200, {
      ok: true,
      schema_version: 1,
      categories: categoryResult.data ?? [],
      channels: channelResult.data ?? [],
      count: channelResult.data?.length ?? 0,
    });
  } catch {
    return response(500, { ok: false, error: "internal_error" });
  }
});

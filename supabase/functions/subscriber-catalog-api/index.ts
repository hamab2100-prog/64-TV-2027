import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "jsr:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "GET, OPTIONS",
  "Content-Type": "application/json",
  "Cache-Control": "no-store",
};
const out = (status: number, body: unknown) =>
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
function active(account: Record<string, unknown> | null) {
  if (!account || account.status !== "active") return false;
  return account.expires_at == null || new Date(String(account.expires_at)).getTime() > Date.now();
}
async function sha(value: string) {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
  return Array.from(new Uint8Array(digest)).map((b) => b.toString(16).padStart(2, "0")).join("");
}
Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "GET") return out(405, { ok: false, error: "method_not_allowed" });
  try {
    const base = Deno.env.get("SUPABASE_URL");
    if (!base) throw new Error("configuration_unavailable");
    const publishable = key("SUPABASE_PUBLISHABLE_KEYS", "SUPABASE_ANON_KEY");
    if (req.headers.get("apikey") !== publishable) return out(401, { ok: false, error: "invalid_api_key" });
    const bearer = req.headers.get("authorization")?.match(/^Bearer\s+(.+)$/i)?.[1];
    if (!bearer) return out(401, { ok: false, error: "authentication_required" });

    const db = createClient(base, key("SUPABASE_SECRET_KEYS", "SUPABASE_SERVICE_ROLE_KEY"), {
      auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
    });
    const tokenHash = await sha(bearer);
    const { data: session, error: sessionError } = await db.from("subscriber_sessions")
      .select("id,user_id,expires_at,revoked_at")
      .eq("token_hash", tokenHash).maybeSingle();
    if (sessionError || !session || session.revoked_at ||
        new Date(String(session.expires_at)).getTime() <= Date.now()) {
      return out(401, { ok: false, error: "invalid_session" });
    }
    const { data: account } = await db.from("subscriber_accounts")
      .select("user_id,username,subscription_plan,status,expires_at")
      .eq("user_id", session.user_id).maybeSingle();
    if (!active(account)) {
      await db.from("subscriber_sessions").update({ revoked_at: new Date().toISOString() }).eq("id", session.id);
      return out(403, { ok: false, error: "subscription_inactive" });
    }
    await db.from("subscriber_sessions").update({ last_used_at: new Date().toISOString() }).eq("id", session.id);

    const [liveAccess, mediaAccess] = await Promise.all([
      db.from("subscriber_live_access").select("live_channel_id").eq("user_id", userData.user.id),
      db.from("subscriber_media_access").select("content_item_id").eq("user_id", userData.user.id),
    ]);
    if (liveAccess.error || mediaAccess.error) return out(503, { ok: false, error: "entitlements_unavailable" });
    const liveIds = (liveAccess.data ?? []).map((row) => row.live_channel_id);
    const mediaIds = (mediaAccess.data ?? []).map((row) => row.content_item_id);

    const [channels, media] = await Promise.all([
      liveIds.length
        ? db.from("live_channels").select("id,title,logo_url,category_id,display_order")
            .in("id", liveIds).eq("is_active", true).eq("is_published", true)
            .order("display_order", { ascending: true }).order("title", { ascending: true })
        : Promise.resolve({ data: [], error: null }),
      mediaIds.length
        ? db.from("content_items").select("id,content_type,title,original_title,description,poster_url,backdrop_url,year,language,country,genres,duration_minutes,season_count,episode_count,display_order")
            .in("id", mediaIds).eq("is_published", true)
            .order("display_order", { ascending: true }).order("title", { ascending: true })
        : Promise.resolve({ data: [], error: null }),
    ]);
    if (channels.error || media.error) return out(503, { ok: false, error: "catalog_unavailable" });

    const categoryIds = [...new Set((channels.data ?? []).map((row) => row.category_id).filter(Boolean))];
    const { data: categories, error: categoryError } = categoryIds.length
      ? await db.from("categories").select("id,slug,name,content_type,parent_id,display_order,icon_url,poster_url")
          .in("id", categoryIds).eq("is_active", true)
      : { data: [], error: null };
    if (categoryError) return out(503, { ok: false, error: "categories_unavailable" });

    return out(200, {
      ok: true,
      schema_version: 1,
      subscriber: {
        username: account.username,
        subscription_plan: account.subscription_plan,
        expires_at: account.expires_at,
      },
      categories: categories ?? [],
      live_channels: channels.data ?? [],
      media_items: media.data ?? [],
      counts: {
        live_channels: channels.data?.length ?? 0,
        movies: media.data?.filter((item) => item.content_type === "movie").length ?? 0,
        series: media.data?.filter((item) => item.content_type === "series").length ?? 0,
      },
    });
  } catch {
    return out(500, { ok: false, error: "internal_error" });
  }
});

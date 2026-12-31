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
function allowedGithubUrl(raw: string): URL | null {
  try {
    const u = new URL(raw);
    if (u.protocol !== "https:" || u.username || u.password || u.port) return null;
    const allowed = new Set([
      "raw.githubusercontent.com", "github.com",
      "release-assets.githubusercontent.com", "objects.githubusercontent.com",
    ]);
    return allowed.has(u.hostname.toLowerCase()) ? u : null;
  } catch { return null; }
}
async function fetchSafeText(raw: string, maxBytes: number): Promise<string> {
  let current = raw;
  for (let hop = 0; hop <= 3; hop++) {
    const url = allowedGithubUrl(current);
    if (!url) throw new Error("repository_url_not_allowed");
    const res = await fetch(url, { redirect: "manual", signal: AbortSignal.timeout(15000) });
    if ([301, 302, 303, 307, 308].includes(res.status)) {
      const location = res.headers.get("location");
      if (!location || hop === 3) throw new Error("repository_redirect_rejected");
      current = new URL(location, url).toString();
      continue;
    }
    if (!res.ok) throw new Error("repository_fetch_failed");
    const length = Number(res.headers.get("content-length") ?? "0");
    if (length > maxBytes) throw new Error("repository_too_large");
    const bytes = new Uint8Array(await res.arrayBuffer());
    if (bytes.byteLength > maxBytes) throw new Error("repository_too_large");
    return new TextDecoder("utf-8", { fatal: true }).decode(bytes);
  }
  throw new Error("repository_redirect_rejected");
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return response(405, { ok: false, error: "method_not_allowed" });
  const bearer = req.headers.get("authorization")?.match(/^Bearer\s+(.+)$/i)?.[1];
  if (!bearer) return response(401, { ok: false, error: "authentication_required" });

  try {
    const raw = await req.text();
    if (raw.length > 4096) return response(413, { ok: false, error: "request_too_large" });
    const body = JSON.parse(raw);
    const repositoryId = String(body.repository_id ?? "");
    if (!/^[0-9a-f-]{36}$/i.test(repositoryId)) return response(400, { ok: false, error: "invalid_repository_id" });

    const url = Deno.env.get("SUPABASE_URL");
    if (!url) throw new Error("Server configuration unavailable");
    const publishable = key("SUPABASE_PUBLISHABLE_KEYS", "SUPABASE_ANON_KEY");
    const secret = key("SUPABASE_SECRET_KEYS", "SUPABASE_SERVICE_ROLE_KEY");
    const auth = createClient(url, publishable, { auth: { persistSession: false, autoRefreshToken: false } });
    const { data: userData, error: userError } = await auth.auth.getUser(bearer);
    if (userError || !userData.user) return response(401, { ok: false, error: "invalid_session" });

    const admin = createClient(url, secret, { auth: { persistSession: false, autoRefreshToken: false } });
    const { data: role, error: roleError } = await admin.rpc("check_64tv_admin", { p_user_id: userData.user.id });
    if (roleError || !["owner", "admin"].includes(role)) return response(403, { ok: false, error: "admin_access_denied" });

    const { data: allowed, error: limitError } = await admin.rpc("consume_64tv_admin_limit", {
      p_actor_id: userData.user.id, p_action: "repositories.sync",
      p_limit: 15, p_window_seconds: 60,
    });
    if (limitError || allowed !== true) return response(429, { ok: false, error: "rate_limit_exceeded" });

    const { data: repositories, error: repoError } = await admin.rpc("admin_api", {
      p_actor_id: userData.user.id, p_action: "repositories.list", p_payload: {},
    });
    if (repoError || !Array.isArray(repositories)) return response(503, { ok: false, error: "repository_list_unavailable" });
    const repo = repositories.find((r: Record<string, unknown>) => r.id === repositoryId);
    if (!repo) return response(404, { ok: false, error: "repository_not_found" });
    if (repo.repository_type !== "json_index") return response(400, { ok: false, error: "repository_type_not_supported_for_auto_sync" });

    const indexUrl = String(repo.repository_url ?? "");
    const parsedIndex = allowedGithubUrl(indexUrl);
    if (!parsedIndex || parsedIndex.hostname !== "raw.githubusercontent.com") {
      return response(400, { ok: false, error: "only_raw_github_json_indexes_are_supported" });
    }
    const text = await fetchSafeText(indexUrl, 1_500_000);
    let parsed: unknown;
    try { parsed = JSON.parse(text.replace(/^\uFEFF/, "")); }
    catch { return response(400, { ok: false, error: "invalid_repository_json" }); }
    const extractPluginArray = (value: unknown): unknown[] | null => {
      if (Array.isArray(value)) return value;
      if (!value || typeof value !== "object") return null;
      const object = value as Record<string, unknown>;
      if (Array.isArray(object.addons)) return object.addons;
      if (Array.isArray(object.plugins)) return object.plugins;
      if (object.addons && typeof object.addons === "object") {
        return Object.values(object.addons as Record<string, unknown>);
      }
      return null;
    };

    // CloudStream repository URLs may point to a manifest whose pluginLists
    // array contains the actual plugin-index JSON URLs.
    let list: unknown[] = extractPluginArray(parsed) ?? [];
    if (list.length === 0 && parsed && typeof parsed === "object" && !Array.isArray(parsed)) {
      const manifest = parsed as Record<string, unknown>;
      const pluginLists = Array.isArray(manifest.pluginLists) ? manifest.pluginLists : [];
      if (pluginLists.length > 20) return response(400, { ok: false, error: "too_many_plugin_lists" });
      for (const candidate of pluginLists) {
        if (typeof candidate !== "string" || candidate.length > 2048) continue;
        const pluginListUrl = allowedGithubUrl(candidate);
        if (!pluginListUrl || pluginListUrl.hostname.toLowerCase() !== "raw.githubusercontent.com") continue;
        let pluginText: string;
        try {
          pluginText = await fetchSafeText(pluginListUrl.toString(), 1_500_000);
        } catch {
          return response(502, { ok: false, error: "plugin_list_fetch_failed" });
        }
        let pluginJson: unknown;
        try {
          pluginJson = JSON.parse(pluginText.replace(/^\\uFEFF/, ""));
        } catch {
          return response(400, { ok: false, error: "invalid_plugin_list_json" });
        }
        const entries = extractPluginArray(pluginJson);
        if (entries) list.push(...entries);
        if (list.length > 5000) return response(413, { ok: false, error: "repository_addon_limit_exceeded" });
      }
    }
    if (list.length > 5000) {
      return response(413, { ok: false, error: "repository_addon_limit_exceeded" });
    }
    if (list.length === 0) {
      return response(400, { ok: false, error: "empty_repository" });
    }

    const seenAddonUrls = new Set<string>();
    const safeItems = list.flatMap((entry) => {
      if (!entry || typeof entry !== "object") return [];
      const item = entry as Record<string, unknown>;
      const itemUrl = String(item.url ?? item.source_url ?? "").trim();
      const parsedItemUrl = allowedGithubUrl(itemUrl);
      if (!parsedItemUrl) return [];
      const normalizedUrl = parsedItemUrl.toString().toLowerCase();
      if (seenAddonUrls.has(normalizedUrl)) return [];
      seenAddonUrls.add(normalizedUrl);
      return [{
        name: String(item.name ?? item.internalName ?? "").slice(0, 120),
        internalName: String(item.internalName ?? item.name ?? "").slice(0, 120),
        url: itemUrl,
        iconUrl: String(item.iconUrl ?? "").slice(0, 2048),
        description: String(item.description ?? "").slice(0, 2000),
        version: String(item.version ?? ""),
        apiVersion: String(item.apiVersion ?? ""),
        fileHash: String(item.fileHash ?? ""),
        fileSize: String(item.fileSize ?? ""),
        language: String(item.language ?? ""),
        authors: Array.isArray(item.authors) ? item.authors.slice(0, 20) : [],
        tvTypes: Array.isArray(item.tvTypes) ? item.tvTypes.slice(0, 30) : [],
        repositoryUrl: String(item.repositoryUrl ?? "").slice(0, 2048),
      }];
    });
    // Import every safe, unique entry in the repository index. Newly discovered
    // records remain unapproved and disabled until an administrator explicitly
    // approves them in the Admin Room.
    const selectedItems = safeItems;
    if (selectedItems.length === 0) {
      return response(400, { ok: false, error: "no_supported_addons_found" });
    }

    // The database RPC caps each transaction at 200 records.
    // Split larger repository indexes into bounded, idempotent upsert batches.
    let saved = 0;
    let skipped = 0;
    let batches = 0;
    for (let offset = 0; offset < selectedItems.length; offset += 200) {
      const batch = selectedItems.slice(offset, offset + 200);
      const { data: batchResult, error: syncError } = await admin.rpc("sync_repository_addons", {
        p_actor_id: userData.user.id, p_repository_id: repositoryId, p_addons: batch,
      });
      if (syncError) {
        return response(400, {
          ok: false,
          error: "repository_sync_batch_rejected",
          partial_result: { saved, skipped, processed: offset, total: selectedItems.length },
        });
      }
      const counts = (batchResult ?? {}) as Record<string, unknown>;
      saved += Number(counts.saved ?? 0);
      skipped += Number(counts.skipped ?? 0);
      batches += 1;
    }
    const result = { saved, skipped, batches };
    return response(200, { ok: true, repository_id: repositoryId, selected_count: selectedItems.length, filtered_out_count: 0, result });  } catch (error) {
    const reason = error instanceof Error ? error.message : "internal_error";
    const safeError = [
      "repository_url_not_allowed", "repository_redirect_rejected",
      "repository_fetch_failed", "repository_too_large",
    ].includes(reason) ? reason : "internal_error";
    return response(500, { ok: false, error: safeError });
  }
});

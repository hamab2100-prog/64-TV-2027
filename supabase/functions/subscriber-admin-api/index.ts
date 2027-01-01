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
  throw new Error("server_configuration_unavailable");
}
const normalizeUsername = (value: unknown) => String(value ?? "").trim().toLowerCase();
const usernamePattern = /^[a-z0-9][a-z0-9._-]{2,31}$/;
const plans = new Set(["month_1", "months_3", "months_6", "year_1", "lifetime"]);
const PASSWORD_ITERATIONS = 310000;
function randomHex(bytes: number) {
  return Array.from(crypto.getRandomValues(new Uint8Array(bytes)))
    .map((value) => value.toString(16).padStart(2, "0")).join("");
}
function fromHex(value: string) {
  const out = new Uint8Array(value.length / 2);
  for (let i = 0; i < out.length; i++) out[i] = parseInt(value.slice(i * 2, i * 2 + 2), 16);
  return out;
}
async function derivePasswordHash(password: string, saltHex: string, iterations = PASSWORD_ITERATIONS) {
  const material = await crypto.subtle.importKey(
    "raw", new TextEncoder().encode(password), "PBKDF2", false, ["deriveBits"],
  );
  const bits = await crypto.subtle.deriveBits(
    { name: "PBKDF2", salt: fromHex(saltHex), iterations, hash: "SHA-256" },
    material, 256,
  );
  return Array.from(new Uint8Array(bits)).map((value) => value.toString(16).padStart(2, "0")).join("");
}
function expiryFor(plan: string): string | null {
  if (plan === "lifetime") return null;
  const months: Record<string, number> = {
    month_1: 1, months_3: 3, months_6: 6, year_1: 12,
  };
  const amount = months[plan];
  if (!amount) throw new Error("invalid_subscription_plan");
  const now = new Date();
  const day = now.getUTCDate();
  const targetMonth = now.getUTCMonth() + amount;
  const targetYear = now.getUTCFullYear() + Math.floor(targetMonth / 12);
  const normalizedMonth = targetMonth % 12;
  const lastDay = new Date(Date.UTC(targetYear, normalizedMonth + 1, 0)).getUTCDate();
  return new Date(Date.UTC(
    targetYear, normalizedMonth, Math.min(day, lastDay),
    now.getUTCHours(), now.getUTCMinutes(), now.getUTCSeconds(),
  )).toISOString();
}
function stringArray(value: unknown, max = 2000): string[] {
  if (!Array.isArray(value) || value.length > max) throw new Error("invalid_content_selection");
  const values = value.map((x) => String(x ?? "").trim());
  if (values.some((x) => !/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(x))) {
    throw new Error("invalid_content_selection");
  }
  return [...new Set(values)];
}
function safeAccount(row: Record<string, unknown>) {
  return {
    user_id: row.user_id,
    username: row.username,
    subscription_plan: row.subscription_plan,
    status: row.status,
    starts_at: row.starts_at,
    expires_at: row.expires_at,
    created_at: row.created_at,
    updated_at: row.updated_at,
    last_login_at: row.last_login_at,
  };
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return reply(405, { ok: false, error: "method_not_allowed" });
  const bearer = req.headers.get("authorization")?.match(/^Bearer\s+(.+)$/i)?.[1];
  if (!bearer) return reply(401, { ok: false, error: "admin_session_required" });

  let body: Record<string, unknown>;
  try {
    const raw = await req.text();
    if (raw.length > 32768) return reply(413, { ok: false, error: "request_too_large" });
    body = JSON.parse(raw);
  } catch { return reply(400, { ok: false, error: "invalid_json" }); }
  const action = String(body.action ?? "");
  const payload = body.payload && typeof body.payload === "object" && !Array.isArray(body.payload)
    ? body.payload as Record<string, unknown> : {};

  try {
    const base = Deno.env.get("SUPABASE_URL");
    if (!base) throw new Error("server_configuration_unavailable");
    const publishable = key("SUPABASE_PUBLISHABLE_KEYS", "SUPABASE_ANON_KEY");
    const secret = key("SUPABASE_SECRET_KEYS", "SUPABASE_SERVICE_ROLE_KEY");
    if (req.headers.get("apikey") !== publishable) return reply(401, { ok: false, error: "invalid_api_key" });

    const auth = createClient(base, publishable, {
      auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
    });
    const { data: userData, error: userError } = await auth.auth.getUser(bearer);
    if (userError || !userData.user) return reply(401, { ok: false, error: "invalid_session" });

    const db = createClient(base, secret, {
      auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
    });
    const { data: role, error: roleError } = await db.rpc("check_64tv_admin", {
      p_user_id: userData.user.id,
    });
    if (roleError || !["owner", "admin"].includes(String(role ?? ""))) {
      return reply(403, { ok: false, error: "admin_required" });
    }
    const { data: allowed, error: rateError } = await db.rpc("consume_64tv_admin_limit", {
      p_actor_id: userData.user.id,
      p_action: "subscriber." + action.slice(0, 50),
      p_limit: 40,
      p_window_seconds: 60,
    });
    if (rateError || allowed !== true) return reply(429, { ok: false, error: "rate_limit_exceeded" });

    if (action === "catalog") {
      const [live, media] = await Promise.all([
        db.from("live_channels")
          .select("id,title,logo_url,category_id,display_order")
          .eq("is_active", true).eq("is_published", true)
          .order("display_order", { ascending: true }).order("title", { ascending: true }).limit(1000),
        db.from("content_items")
          .select("id,content_type,title,poster_url,year,genres,display_order")
          .eq("is_published", true)
          .in("content_type", ["movie", "series"])
          .order("display_order", { ascending: true }).order("title", { ascending: true }).limit(1000),
      ]);
      if (live.error || media.error) return reply(503, { ok: false, error: "content_catalog_unavailable" });
      return reply(200, {
        ok: true,
        live_channels: live.data ?? [],
        media_items: media.data ?? [],
        counts: { live: live.data?.length ?? 0, media: media.data?.length ?? 0 },
      });
    }

    if (action === "live.presentation.save") {
      const groups = payload.groups;
      if (!Array.isArray(groups) || groups.length > 100) {
        return reply(400, { ok: false, error: "invalid_live_presentation" });
      }
      let total = 0;
      const normalized = groups.map((rawGroup) => {
        if (!rawGroup || typeof rawGroup !== "object" || Array.isArray(rawGroup)) {
          throw new Error("invalid_live_presentation");
        }
        const group = rawGroup as Record<string, unknown>;
        const name = String(group.name ?? "").trim().slice(0, 100);
        if (!name || !Array.isArray(group.channels) || group.channels.length > 1000) {
          throw new Error("invalid_live_presentation");
        }
        const channels = group.channels.map((rawChannel) => {
          if (!rawChannel || typeof rawChannel !== "object" || Array.isArray(rawChannel)) {
            throw new Error("invalid_live_presentation");
          }
          const channel = rawChannel as Record<string, unknown>;
          const id = String(channel.id ?? "").trim();
          const title = String(channel.title ?? "").trim().slice(0, 200);
          const display_order = Number(channel.display_order ?? 0);
          if (!/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(id) ||
              !title || !Number.isInteger(display_order) || display_order < 0) {
            throw new Error("invalid_live_presentation");
          }
          total += 1;
          return { id, title, display_order };
        });
        return { name, channels };
      });
      if (total > 2000) return reply(400, { ok: false, error: "too_many_live_channels" });
      const { data, error } = await db.rpc("replace_live_channel_presentation", {
        p_groups: normalized,
      });
      if (error) return reply(400, { ok: false, error: "live_presentation_save_failed" });
      return reply(200, { ok: true, result: data });
    }

    if (action === "accounts.list") {
      const { data, error } = await db.from("subscriber_accounts")
        .select("user_id,username,subscription_plan,status,starts_at,expires_at,created_at,updated_at,last_login_at")
        .order("created_at", { ascending: false }).limit(500);
      if (error) return reply(503, { ok: false, error: "accounts_unavailable" });
      return reply(200, { ok: true, accounts: (data ?? []).map((row) => safeAccount(row)) });
    }

    if (action === "accounts.get") {
      const userId = String(payload.user_id ?? "");
      const { data: account, error } = await db.from("subscriber_accounts")
        .select("user_id,username,subscription_plan,status,starts_at,expires_at,created_at,updated_at,last_login_at")
        .eq("user_id", userId).maybeSingle();
      if (error || !account) return reply(404, { ok: false, error: "account_not_found" });
      const [live, media] = await Promise.all([
        db.from("subscriber_live_access").select("live_channel_id").eq("user_id", userId),
        db.from("subscriber_media_access").select("content_item_id").eq("user_id", userId),
      ]);
      if (live.error || media.error) return reply(503, { ok: false, error: "account_content_unavailable" });
      return reply(200, {
        ok: true, account: safeAccount(account),
        live_channel_ids: (live.data ?? []).map((x) => x.live_channel_id),
        media_content_ids: (media.data ?? []).map((x) => x.content_item_id),
      });
    }

    if (action === "accounts.create") {
      const username = normalizeUsername(payload.username);
      const password = String(payload.password ?? "");
      const plan = String(payload.subscription_plan ?? "");
      if (!usernamePattern.test(username)) return reply(400, { ok: false, error: "invalid_username" });
      if (password.length < 8 || password.length > 128) return reply(400, { ok: false, error: "invalid_password" });
      if (!plans.has(plan)) return reply(400, { ok: false, error: "invalid_subscription_plan" });
      const liveIds = stringArray(payload.live_channel_ids ?? []);
      const mediaIds = stringArray(payload.media_content_ids ?? []);
      const { data: existing } = await db.from("subscriber_accounts").select("user_id").eq("username", username).maybeSingle();
      if (existing) return reply(409, { ok: false, error: "username_already_exists" });

      const userId = crypto.randomUUID();
      const passwordSalt = randomHex(16);
      const passwordIterations = PASSWORD_ITERATIONS;
      const passwordHash = await derivePasswordHash(password, passwordSalt, passwordIterations);
      const { data: account, error: accountError } = await db.from("subscriber_accounts").insert({
        user_id: userId,
        username,
        password_hash: passwordHash,
        password_salt: passwordSalt,
        password_iterations: passwordIterations,
        subscription_plan: plan,
        status: "active",
        expires_at: expiryFor(plan),
        created_by: userData.user.id,
      }).select("user_id,username,subscription_plan,status,starts_at,expires_at,created_at,updated_at,last_login_at").single();

      if (accountError || !account) {
        return reply(409, { ok: false, error: "account_creation_failed" });
      }
      const { data: entitlements, error: entitlementError } = await db.rpc("replace_subscriber_entitlements", {
        p_user_id: userId,
        p_live_channel_ids: liveIds,
        p_media_content_ids: mediaIds,
      });
      if (entitlementError) {
        await db.from("subscriber_accounts").delete().eq("user_id", userId);
        return reply(400, { ok: false, error: "invalid_content_selection" });
      }
      await db.rpc("log_64tv_security_event", {
        p_actor_id: userData.user.id, p_action: "subscriber.account.create",
        p_reason: "username=" + username + "; plan=" + plan, p_role: role,
      });
      return reply(200, { ok: true, account: safeAccount(account), entitlements });
    }

    if (action === "accounts.update") {
      const userId = String(payload.user_id ?? "");
      const { data: current, error: currentError } = await db.from("subscriber_accounts")
        .select("subscription_plan").eq("user_id", userId).maybeSingle();
      if (currentError || !current) return reply(404, { ok: false, error: "account_not_found" });
      const update: Record<string, unknown> = { updated_at: new Date().toISOString() };
      if (payload.status !== undefined) {
        const status = String(payload.status);
        if (!["active", "suspended"].includes(status)) return reply(400, { ok: false, error: "invalid_status" });
        update.status = status;
      }
      if (payload.subscription_plan !== undefined) {
        const plan = String(payload.subscription_plan);
        if (!plans.has(plan)) return reply(400, { ok: false, error: "invalid_subscription_plan" });
        // Changing status or saving unchanged settings must never extend a subscription.
        if (plan !== current.subscription_plan) {
          update.subscription_plan = plan;
          update.expires_at = expiryFor(plan);
          update.starts_at = new Date().toISOString();
        }
      }
      const { data, error } = await db.from("subscriber_accounts").update(update).eq("user_id", userId)
        .select("user_id,username,subscription_plan,status,starts_at,expires_at,created_at,updated_at,last_login_at").maybeSingle();
      if (error || !data) return reply(404, { ok: false, error: "account_update_failed" });
      if (update.status === "suspended" || update.subscription_plan !== undefined) {
        await db.from("subscriber_sessions").update({ revoked_at: new Date().toISOString() })
          .eq("user_id", userId).is("revoked_at", null);
      }
      return reply(200, { ok: true, account: safeAccount(data) });
    }

    if (action === "accounts.delete") {
      const userId = String(payload.user_id ?? "").trim();
      if (!userId) return reply(400, { ok: false, error: "account_not_found" });
      const { data: account, error: lookupError } = await db.from("subscriber_accounts")
        .select("username").eq("user_id", userId).maybeSingle();
      if (lookupError || !account) return reply(404, { ok: false, error: "account_not_found" });

      // Subscriber identities are app-managed records, not Supabase Auth users.
      // Deleting the account cascades to its sessions and content entitlements.
      const { error: deleteError } = await db.from("subscriber_accounts")
        .delete().eq("user_id", userId);
      if (deleteError) return reply(503, { ok: false, error: "account_delete_failed" });

      await db.rpc("log_64tv_security_event", {
        p_actor_id: userData.user.id,
        p_action: "subscriber.account.delete",
        p_reason: "username=" + String(account.username),
        p_role: role,
      });
      return reply(200, { ok: true });
    }

    if (action === "accounts.set_content") {
      const userId = String(payload.user_id ?? "");
      const liveIds = stringArray(payload.live_channel_ids ?? []);
      const mediaIds = stringArray(payload.media_content_ids ?? []);
      const { data, error } = await db.rpc("replace_subscriber_entitlements", {
        p_user_id: userId, p_live_channel_ids: liveIds, p_media_content_ids: mediaIds,
      });
      if (error) return reply(400, { ok: false, error: "invalid_content_selection" });
      return reply(200, { ok: true, entitlements: data });
    }

    if (action === "accounts.reset_password") {
      const userId = String(payload.user_id ?? "");
      const password = String(payload.password ?? "");
      if (password.length < 8 || password.length > 128) return reply(400, { ok: false, error: "invalid_password" });
      const passwordSalt = randomHex(16);
      const passwordIterations = PASSWORD_ITERATIONS;
      const passwordHash = await derivePasswordHash(password, passwordSalt, passwordIterations);
      const { error } = await db.from("subscriber_accounts").update({
        password_hash: passwordHash,
        password_salt: passwordSalt,
        password_iterations: passwordIterations,
        updated_at: new Date().toISOString(),
      }).eq("user_id", userId);
      if (error) return reply(400, { ok: false, error: "password_update_failed" });
      await db.from("subscriber_sessions").update({ revoked_at: new Date().toISOString() })
        .eq("user_id", userId).is("revoked_at", null);
      return reply(200, { ok: true });
    }

    return reply(400, { ok: false, error: "unsupported_action" });
  } catch {
    return reply(500, { ok: false, error: "internal_error" });
  }
});

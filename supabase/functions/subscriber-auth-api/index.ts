import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "jsr:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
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
const usernamePattern = /^[a-z0-9][a-z0-9._-]{2,31}$/;
const syntheticEmail = (username: string) => username + "@subscriber.64tv.invalid";
async function sha(value: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
  return Array.from(new Uint8Array(digest)).map((b) => b.toString(16).padStart(2, "0")).join("");
}
function ipOf(req: Request) {
  return req.headers.get("cf-connecting-ip") ??
    req.headers.get("x-real-ip") ??
    req.headers.get("x-forwarded-for")?.split(",")[0]?.trim() ??
    "unknown-client";
}
function active(account: Record<string, unknown> | null) {
  if (!account || account.status !== "active") return false;
  const expiry = account.expires_at;
  return expiry == null || new Date(String(expiry)).getTime() > Date.now();
}
Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return out(405, { ok: false, error: "method_not_allowed" });
  try {
    const raw = await req.text();
    if (raw.length > 8192) return out(413, { ok: false, error: "request_too_large" });
    let body: Record<string, unknown>;
    try { body = JSON.parse(raw); } catch { return out(400, { ok: false, error: "invalid_json" }); }
    const base = Deno.env.get("SUPABASE_URL");
    if (!base) throw new Error("configuration_unavailable");
    const publishable = key("SUPABASE_PUBLISHABLE_KEYS", "SUPABASE_ANON_KEY");
    if (req.headers.get("apikey") !== publishable) return out(401, { ok: false, error: "invalid_api_key" });
    const admin = createClient(base, key("SUPABASE_SECRET_KEYS", "SUPABASE_SERVICE_ROLE_KEY"), {
      auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
    });
    const auth = createClient(base, publishable, {
      auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
    });
    const action = String(body.action ?? "login");
    let session: Record<string, unknown> | null = null;
    let userId = "";

    if (action === "login") {
      const username = String(body.username ?? "").trim().toLowerCase();
      const password = String(body.password ?? "");
      if (!usernamePattern.test(username) || password.length < 1 || password.length > 128) {
        return out(401, { ok: false, error: "invalid_credentials" });
      }
      const rateHash = await sha("64tv-subscriber-login:" + ipOf(req));
      const { data: allowed, error: rateError } = await admin.rpc("consume_live_playback_limit", {
        p_key_hash: rateHash, p_limit: 10, p_window_seconds: 60,
      });
      if (rateError || allowed !== true) return out(429, { ok: false, error: "rate_limit_exceeded" });

      const { data: account } = await admin.from("subscriber_accounts")
        .select("user_id,username,subscription_plan,status,expires_at")
        .eq("username", username).maybeSingle();
      if (!active(account)) return out(403, { ok: false, error: "subscription_inactive" });

      const { data, error } = await auth.auth.signInWithPassword({
        email: syntheticEmail(username),
        password,
      });
      if (error || !data.session || !data.user) return out(401, { ok: false, error: "invalid_credentials" });
      userId = data.user.id;
      if (userId !== account.user_id) {
        await auth.auth.signOut();
        return out(401, { ok: false, error: "invalid_credentials" });
      }
      session = data.session as unknown as Record<string, unknown>;
      await admin.from("subscriber_accounts").update({ last_login_at: new Date().toISOString() }).eq("user_id", userId);
      return out(200, {
        ok: true,
        session: {
          access_token: session.access_token,
          refresh_token: session.refresh_token,
          expires_in: session.expires_in,
          token_type: session.token_type,
        },
        subscriber: {
          user_id: account.user_id,
          username: account.username,
          subscription_plan: account.subscription_plan,
          expires_at: account.expires_at,
        },
      });
    }

    if (action === "refresh") {
      const refreshToken = String(body.refresh_token ?? "");
      if (!refreshToken || refreshToken.length > 4096) return out(401, { ok: false, error: "invalid_session" });
      const { data, error } = await auth.auth.refreshSession({ refresh_token: refreshToken });
      if (error || !data.session || !data.user) return out(401, { ok: false, error: "invalid_session" });
      userId = data.user.id;
      const { data: account } = await admin.from("subscriber_accounts")
        .select("user_id,username,subscription_plan,status,expires_at")
        .eq("user_id", userId).maybeSingle();
      if (!active(account)) {
        await admin.auth.admin.signOut(userId, "global");
        return out(403, { ok: false, error: "subscription_inactive" });
      }
      session = data.session as unknown as Record<string, unknown>;
      return out(200, {
        ok: true,
        session: {
          access_token: session.access_token,
          refresh_token: session.refresh_token,
          expires_in: session.expires_in,
          token_type: session.token_type,
        },
        subscriber: {
          user_id: account.user_id,
          username: account.username,
          subscription_plan: account.subscription_plan,
          expires_at: account.expires_at,
        },
      });
    }

    return out(400, { ok: false, error: "unsupported_action" });
  } catch {
    return out(500, { ok: false, error: "internal_error" });
  }
});

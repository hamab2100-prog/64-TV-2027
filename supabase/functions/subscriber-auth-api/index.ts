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
const USERNAME_PATTERN = /^[a-z0-9][a-z0-9._-]{2,31}$/;
const SESSION_TTL_SECONDS = 30 * 24 * 60 * 60;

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
function hex(bytes: Uint8Array) {
  return Array.from(bytes).map((b) => b.toString(16).padStart(2, "0")).join("");
}
function fromHex(value: string) {
  const out = new Uint8Array(value.length / 2);
  for (let i = 0; i < out.length; i++) out[i] = parseInt(value.slice(i * 2, i * 2 + 2), 16);
  return out;
}
async function sha(value: string) {
  return hex(new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value))));
}
async function derivePasswordHash(password: string, saltHex: string, iterations: number) {
  const material = await crypto.subtle.importKey(
    "raw", new TextEncoder().encode(password), "PBKDF2", false, ["deriveBits"],
  );
  const bits = await crypto.subtle.deriveBits(
    { name: "PBKDF2", salt: fromHex(saltHex), iterations, hash: "SHA-256" },
    material, 256,
  );
  return hex(new Uint8Array(bits));
}
function constantTimeEqual(left: string, right: string) {
  if (left.length !== right.length) return false;
  let difference = 0;
  for (let i = 0; i < left.length; i++) difference |= left.charCodeAt(i) ^ right.charCodeAt(i);
  return difference === 0;
}
function newSessionToken() {
  const bytes = crypto.getRandomValues(new Uint8Array(32));
  let binary = "";
  for (const value of bytes) binary += String.fromCharCode(value);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}
function ipOf(req: Request) {
  return req.headers.get("cf-connecting-ip") ??
    req.headers.get("x-real-ip") ??
    req.headers.get("x-forwarded-for")?.split(",")[0]?.trim() ??
    "unknown-client";
}
function active(account: Record<string, unknown> | null) {
  if (!account || account.status !== "active") return false;
  return account.expires_at == null || new Date(String(account.expires_at)).getTime() > Date.now();
}
function sessionResponse(token: string, account: Record<string, unknown>) {
  return {
    ok: true,
    session: {
      access_token: token,
      expires_in: SESSION_TTL_SECONDS,
      token_type: "bearer",
    },
    subscriber: {
      user_id: account.user_id,
      username: account.username,
      subscription_plan: account.subscription_plan,
      expires_at: account.expires_at,
    },
  };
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
    const db = createClient(base, key("SUPABASE_SECRET_KEYS", "SUPABASE_SERVICE_ROLE_KEY"), {
      auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
    });
    const action = String(body.action ?? "login");

    if (action === "login") {
      const username = String(body.username ?? "").trim().toLowerCase();
      const password = String(body.password ?? "");
      if (!USERNAME_PATTERN.test(username) || password.length < 1 || password.length > 128) {
        return out(401, { ok: false, error: "invalid_credentials" });
      }
      const rateHash = await sha("64tv-subscriber-login:" + ipOf(req));
      const { data: allowed, error: rateError } = await db.rpc("consume_live_playback_limit", {
        p_key_hash: rateHash, p_limit: 10, p_window_seconds: 60,
      });
      if (rateError || allowed !== true) return out(429, { ok: false, error: "rate_limit_exceeded" });

      const { data: account, error: accountError } = await db.from("subscriber_accounts")
        .select("user_id,username,password_hash,password_salt,password_iterations,subscription_plan,status,expires_at")
        .eq("username", username).maybeSingle();
      if (accountError || !account) return out(401, { ok: false, error: "invalid_credentials" });

      const calculated = await derivePasswordHash(
        password, String(account.password_salt), Number(account.password_iterations),
      );
      if (!constantTimeEqual(calculated, String(account.password_hash))) {
        return out(401, { ok: false, error: "invalid_credentials" });
      }
      if (!active(account)) return out(403, { ok: false, error: "subscription_inactive" });

      const token = newSessionToken();
      const expiresAt = new Date(Date.now() + SESSION_TTL_SECONDS * 1000).toISOString();
      const { error: sessionError } = await db.from("subscriber_sessions").insert({
        user_id: account.user_id,
        token_hash: await sha(token),
        expires_at: expiresAt,
      });
      if (sessionError) return out(503, { ok: false, error: "session_creation_failed" });
      await db.from("subscriber_accounts").update({ last_login_at: new Date().toISOString() })
        .eq("user_id", account.user_id);
      return out(200, sessionResponse(token, account));
    }

    if (action === "refresh") {
      const oldToken = String(body.session_token ?? "");
      if (!/^[A-Za-z0-9_-]{40,60}$/.test(oldToken)) return out(401, { ok: false, error: "invalid_session" });
      const oldHash = await sha(oldToken);
      const { data: session, error: sessionError } = await db.from("subscriber_sessions")
        .select("id,user_id,expires_at,revoked_at")
        .eq("token_hash", oldHash).maybeSingle();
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
      const token = newSessionToken();
      const expiresAt = new Date(Date.now() + SESSION_TTL_SECONDS * 1000).toISOString();
      const { error } = await db.from("subscriber_sessions").update({
        token_hash: await sha(token),
        last_used_at: new Date().toISOString(),
        expires_at: expiresAt,
      }).eq("id", session.id).is("revoked_at", null);
      if (error) return out(503, { ok: false, error: "session_refresh_failed" });
      return out(200, sessionResponse(token, account));
    }

    if (action === "logout") {
      const token = String(body.session_token ?? "");
      if (!/^[A-Za-z0-9_-]{40,60}$/.test(token)) return out(200, { ok: true });
      await db.from("subscriber_sessions").update({ revoked_at: new Date().toISOString() })
        .eq("token_hash", await sha(token)).is("revoked_at", null);
      return out(200, { ok: true });
    }

    return out(400, { ok: false, error: "unsupported_action" });
  } catch {
    return out(500, { ok: false, error: "internal_error" });
  }
});

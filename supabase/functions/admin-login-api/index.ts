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

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return reply(405, { ok: false, error: "method_not_allowed" });

  let body: Record<string, unknown>;
  try {
    const raw = await req.text();
    if (raw.length > 8192) return reply(413, { ok: false, error: "request_too_large" });
    body = JSON.parse(raw);
  } catch {
    return reply(400, { ok: false, error: "invalid_json" });
  }

  const username = String(body.username ?? "").trim().toLowerCase();
  const password = String(body.password ?? "");
  if (!/^[a-z0-9][a-z0-9._-]{2,31}$/.test(username) || password.length < 1 || password.length > 256) {
    return reply(401, { ok: false, error: "invalid_credentials" });
  }

  try {
    const base = Deno.env.get("SUPABASE_URL");
    if (!base) throw new Error("server_configuration_unavailable");
    const publishable = key("SUPABASE_PUBLISHABLE_KEYS", "SUPABASE_ANON_KEY");
    const secret = key("SUPABASE_SECRET_KEYS", "SUPABASE_SERVICE_ROLE_KEY");
    if (req.headers.get("apikey") !== publishable) {
      return reply(401, { ok: false, error: "invalid_credentials" });
    }

    const admin = createClient(base, secret, {
      auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
    });
    const { data: userId, error: lookupError } = await admin.rpc(
      "resolve_64tv_admin_login",
      { p_username: username },
    );
    if (lookupError || typeof userId !== "string") {
      return reply(401, { ok: false, error: "invalid_credentials" });
    }

    const { data: userResult, error: userError } = await admin.auth.admin.getUserById(userId);
    const email = userResult.user?.email;
    if (userError || !email) {
      return reply(401, { ok: false, error: "invalid_credentials" });
    }

    const client = createClient(base, publishable, {
      auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
    });
    const { data, error } = await client.auth.signInWithPassword({ email, password });
    if (error || !data.session || !data.user) {
      return reply(401, { ok: false, error: "invalid_credentials" });
    }

    return reply(200, {
      ok: true,
      access_token: data.session.access_token,
      refresh_token: data.session.refresh_token,
      user: { id: data.user.id, email: data.user.email },
    });
  } catch {
    return reply(503, { ok: false, error: "authentication_service_unavailable" });
  }
});

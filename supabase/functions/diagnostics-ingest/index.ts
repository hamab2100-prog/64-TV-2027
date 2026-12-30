import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "jsr:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json",
};

function readKey(envName: string, legacyName: string): string {
  const raw = Deno.env.get(envName);
  if (raw) {
    try {
      const parsed = JSON.parse(raw);
      if (typeof parsed.default === "string") return parsed.default;
      const first = Object.values(parsed).find((value) => typeof value === "string");
      if (typeof first === "string") return first;
    } catch {
      return raw;
    }
  }
  const legacy = Deno.env.get(legacyName);
  if (legacy) return legacy;
  throw new Error("server_configuration_unavailable");
}

function respond(status: number, body: Record<string, unknown>) {
  return new Response(JSON.stringify(body), { status, headers: cors });
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return respond(405, { ok: false, error: "method_not_allowed" });

  try {
    const url = Deno.env.get("SUPABASE_URL");
    if (!url) return respond(503, { ok: false, error: "service_unavailable" });

    const publishableKey = readKey("SUPABASE_PUBLISHABLE_KEYS", "SUPABASE_ANON_KEY");
    const providedKey = req.headers.get("apikey") ?? "";
    if (!providedKey || providedKey !== publishableKey) {
      return respond(401, { ok: false, error: "invalid_api_key" });
    }

    const raw = await req.text();
    if (raw.length > 16000) return respond(413, { ok: false, error: "payload_too_large" });

    let payload: unknown;
    try {
      payload = JSON.parse(raw);
    } catch {
      return respond(400, { ok: false, error: "invalid_json" });
    }
    if (!payload || typeof payload !== "object" || Array.isArray(payload)) {
      return respond(400, { ok: false, error: "invalid_payload" });
    }

    const secretKey = readKey("SUPABASE_SECRET_KEYS", "SUPABASE_SERVICE_ROLE_KEY");
    const admin = createClient(url, secretKey, {
      auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
    });
    const { data, error } = await admin.rpc("ingest_64tv_diagnostic", {
      p_payload: payload,
    });
    if (error) {
      return respond(400, { ok: false, error: "diagnostic_rejected" });
    }
    if (data?.accepted !== true) {
      return respond(429, { ok: false, error: data?.reason ?? "rate_limited" });
    }
    return respond(202, { ok: true, accepted: true });
  } catch {
    return respond(500, { ok: false, error: "internal_error" });
  }
});

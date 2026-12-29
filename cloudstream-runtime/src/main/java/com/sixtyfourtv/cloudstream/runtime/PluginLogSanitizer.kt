package com.sixtyfourtv.cloudstream.runtime

/**
 * Redacts cookies, authorization tokens, bearer credentials, API keys, and query secrets
 * from plugin diagnostic logs before storing or printing to Logcat.
 */
object PluginLogSanitizer {
    private val googleApiKeyRegex = Regex("AIza[0-9A-Za-z_\\-]{20,}")
    private val bearerRegex = Regex("(?i)(Bearer\\s+)[A-Za-z0-9._\\-]{8,}")
    private val headerSecretRegex = Regex(
        "(?i)((?:x-goog-api-key|x-goog-firebase-installations-auth|authorization|cookie|set-cookie|apikey|api_key|x-api-key|x-auth-token)\\s*[:=]\\s*)(?!\\[REDACTED)([^\\s,;\"'&|]+)"
    )
    private val pipeHeaderSecretRegex = Regex(
        "(?i)((?:cookie|authorization|token|apikey|api_key)=)([^&|\\s]+)"
    )
    private val queryTokenRegex = Regex(
        "(?i)([?&](?:token|access_token|key|apiKey|apikey|sig|signature|auth|password|pass|session|phpsessid)=)([^&\\s\"'|]+)"
    )

    fun redact(raw: String): String {
        var out = raw
        out = googleApiKeyRegex.replace(out, "[REDACTED_API_KEY]")
        out = bearerRegex.replace(out) { "${it.groupValues[1]}[REDACTED_TOKEN]" }
        out = headerSecretRegex.replace(out) { "${it.groupValues[1]}[REDACTED]" }
        out = pipeHeaderSecretRegex.replace(out) { "${it.groupValues[1]}[REDACTED]" }
        out = queryTokenRegex.replace(out) { "${it.groupValues[1]}[REDACTED]" }
        return out
    }

    fun redactHeaders(headers: Map<String, String>): Map<String, String> {
        return headers.mapValues { (k, v) ->
            val keyLower = k.trim().lowercase()
            if (keyLower in SENSITIVE_HEADER_KEYS) "[REDACTED]" else redact(v)
        }
    }

    private val SENSITIVE_HEADER_KEYS = setOf(
        "cookie",
        "set-cookie",
        "authorization",
        "proxy-authorization",
        "x-api-key",
        "x-auth-token",
        "x-goog-api-key"
    )
}

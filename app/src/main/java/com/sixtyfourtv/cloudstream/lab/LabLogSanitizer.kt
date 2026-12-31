package com.sixtyfourtv.cloudstream.lab

/**
 * Redacts potential API keys, bearer tokens, auth headers, and query credentials
 * from lab diagnostic logs before displaying or writing to Logcat.
 */
object LabLogSanitizer {
    private val googleApiKeyRegex = Regex("AIza[0-9A-Za-z_\\-]{20,}")
    private val bearerRegex = Regex("(?i)(Bearer\\s+)[A-Za-z0-9._\\-]{12,}")
    private val headerSecretRegex = Regex("(?i)((?:x-goog-api-key|x-goog-firebase-installations-auth|authorization|cookie|set-cookie|apikey|api_key)\\s*[:=]\\s*)(?!\\[REDACTED)([^\\s,;\"'&]+)")
    private val queryTokenRegex = Regex("(?i)([?&](?:token|key|apiKey|apikey|sig|signature|auth)=)([^&\\s\"']+)")

    fun redact(raw: String): String {
        var out = raw
        out = googleApiKeyRegex.replace(out, "[REDACTED_API_KEY]")
        out = bearerRegex.replace(out) { "${it.groupValues[1]}[REDACTED_TOKEN]" }
        out = headerSecretRegex.replace(out) { "${it.groupValues[1]}[REDACTED]" }
        out = queryTokenRegex.replace(out) { "${it.groupValues[1]}[REDACTED]" }
        return out
    }
}

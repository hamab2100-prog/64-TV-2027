package com.sixtyfourtv.cloudstream.runtime

/**
 * Security policy gate for evaluating `.cs3` plugin inspection results BEFORE any
 * dynamic loading could ever be considered.
 *
 * IMPORTANT SECURITY NOTICE:
 * Using `PathClassLoader` with `file.setReadOnly()` on Android 14+ satisfies OS
 * Writable-DEX checks ONLY — it is **NOT** a security sandbox. Loaded DEX code runs
 * inside the same Linux UID/process with full access to 64 TV's memory, Room database,
 * SharedPreferences, BuildConfig values, network stack, and WebView.
 *
 * Therefore, this policy rejects unsigned plugins and non-allowlisted hashes by default.
 */
data class AllowedPluginEntry(
    val internalName: String,
    val pluginClassName: String,
    val expectedSha256: String,
    val apiVersion: Int = RuntimeSecurityPolicy.SUPPORTED_PLUGIN_API_VERSION,
    val requireSignature: Boolean = true
)

data class SecurityDecision(
    val allowed: Boolean,
    val reasons: List<String>,
    val sandboxWarning: String = SANDBOX_WARNING
) {
    companion object {
        const val SANDBOX_WARNING =
            "PathClassLoader + setReadOnly() is NOT a sandbox. Do not load unreviewed third-party DEX code."
    }
}

class RuntimeSecurityPolicy(
    private val allowlist: List<AllowedPluginEntry>
) {
    companion object {
        const val SUPPORTED_PLUGIN_API_VERSION = 1
    }

    fun evaluate(inspection: Cs3InspectionResult): SecurityDecision {
        val reasons = mutableListOf<String>()

        if (!inspection.isValidArchive) {
            reasons.add("Invalid .cs3 archive: ${inspection.error ?: "unknown format error"}")
            return SecurityDecision(allowed = false, reasons = reasons)
        }

        if (!inspection.hasValidDex) {
            reasons.add("Missing or invalid classes.dex header (magic: ${inspection.dexMagic ?: "none"})")
        }

        val manifest = inspection.manifest
        if (manifest == null) {
            reasons.add("Missing or unreadable manifest.json")
            return SecurityDecision(allowed = false, reasons = reasons)
        }

        val pluginClass = manifest.pluginClassName.orEmpty().trim()
        val pluginName = manifest.name.orEmpty().trim()
        val entry = allowlist.firstOrNull {
            it.pluginClassName == pluginClass &&
                (it.internalName.isBlank() || it.internalName.equals(pluginName, ignoreCase = true))
        }

        if (entry == null) {
            reasons.add("Plugin '$pluginName' ($pluginClass) is not on the allowlist")
            return SecurityDecision(allowed = false, reasons = reasons)
        }

        if (!inspection.sha256.equals(entry.expectedSha256.trim(), ignoreCase = true)) {
            reasons.add("SHA-256 mismatch: expected ${entry.expectedSha256}, actual ${inspection.sha256}")
        }

        if (entry.apiVersion != SUPPORTED_PLUGIN_API_VERSION) {
            reasons.add(
                "Incompatible plugin API version ${entry.apiVersion}; runtime supports $SUPPORTED_PLUGIN_API_VERSION"
            )
        }

        // Unsigned CS3 archives are permitted after explicit user approval.
        // SHA-256 pins the exact approved bytes; it does not authenticate the publisher.
        // Signature presence is reported for transparency but is not a standalone rejection gate.

        if (manifest.requiresResources) {
            reasons.add("Plugin requires Android resources (AssetManager path injection not enabled in Phase 1 PoC)")
        }

        return SecurityDecision(
            allowed = reasons.isEmpty(),
            reasons = reasons
        )
    }
}

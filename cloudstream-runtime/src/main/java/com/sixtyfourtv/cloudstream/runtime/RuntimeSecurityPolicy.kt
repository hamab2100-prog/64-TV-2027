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
 * Signature-shaped ZIP entries are not cryptographic verification. Unsigned or unverified
 * plugins may be accepted only after explicit approval of the exact SHA-256 fingerprint.
 * This policy is a compatibility/trust gate, not an execution sandbox.
 */
data class AllowedPluginEntry(
    val internalName: String,
    val pluginClassName: String,
    val expectedSha256: String,
    val apiVersion: Int = RuntimeSecurityPolicy.SUPPORTED_PLUGIN_API_VERSION,
    val requireSignature: Boolean = false
)

data class SecurityDecision(
    val allowed: Boolean,
    val reasons: List<String>,
    val sandboxWarning: String = SANDBOX_WARNING
) {
    companion object {
        const val SANDBOX_WARNING =
            "CS3 code runs inside the app process, not a sandbox. Signature-file presence is not cryptographic verification. SHA-256 confirms file integrity, not publisher identity; review the plugin and approve its exact fingerprint before enabling it."
    }
}

class RuntimeSecurityPolicy(
    private val allowlist: List<AllowedPluginEntry>
) {
    companion object {
        const val SUPPORTED_PLUGIN_API_VERSION = 1
    }

    fun evaluate(
        inspection: Cs3InspectionResult,
        userApprovedSha256: String? = null
    ): SecurityDecision {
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

        if (entry != null) {
            if (!inspection.sha256.equals(entry.expectedSha256.trim(), ignoreCase = true)) {
                reasons.add("SHA-256 mismatch against the allowlist entry")
            }
            if (entry.apiVersion != SUPPORTED_PLUGIN_API_VERSION) {
                reasons.add(
                    "Incompatible plugin API version ${entry.apiVersion}; runtime supports $SUPPORTED_PLUGIN_API_VERSION"
                )
            }
            if (entry.requireSignature && !inspection.hasSignature) {
                reasons.add("This allowlist entry requires a cryptographically verified signature.")
            }
        }

        // No cryptographic signature verifier is currently enabled, so a matching explicit
        // approval hash is required even when META-INF signature-shaped files are present.
        if (!inspection.hasSignature &&
            (userApprovedSha256.isNullOrBlank() ||
                !userApprovedSha256.equals(inspection.sha256, ignoreCase = true))
        ) {
            reasons.add("Explicit approval of this exact SHA-256 fingerprint is required.")
        }

        if (manifest.requiresResources) {
            reasons.add("Plugin requires Android resources (AssetManager path injection not enabled in Phase 1 PoC)")
        }

        return SecurityDecision(
            allowed = reasons.isEmpty(),
            reasons = reasons
        )
    }
}

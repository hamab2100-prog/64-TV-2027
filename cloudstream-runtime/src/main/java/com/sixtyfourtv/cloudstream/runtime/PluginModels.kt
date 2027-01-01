package com.sixtyfourtv.cloudstream.runtime

import com.lagradost.cloudstream3.TvType

/**
 * Canonical 64 TV content sections classified strictly from CloudStream [TvType] metadata.
 * No channel/title name guessing is performed here.
 */
enum class PluginSectionKey(val wireValue: String) {
    LIVE("LIVE"),
    MOVIE("MOVIE"),
    SERIES("SERIES");

    companion object {
        fun fromTvType(tvType: TvType?, fallback: PluginSectionKey = SERIES): PluginSectionKey {
            return when (tvType) {
                TvType.Live -> LIVE
                TvType.Movie,
                TvType.AnimeMovie,
                TvType.Documentary -> MOVIE
                TvType.TvSeries,
                TvType.Anime,
                TvType.Cartoon,
                TvType.AsianDrama,
                TvType.OVA -> SERIES
                else -> fallback
            }
        }

        fun fromRaw(raw: String?): PluginSectionKey? {
            return when (raw?.trim()?.uppercase()) {
                "LIVE", "LIVE_TV", "LIVETV", "TVCHANNEL", "CHANNEL" -> LIVE
                "MOVIE", "MOVIES", "ANIMEMOVIE", "DOCUMENTARY", "FILM" -> MOVIE
                "SERIES", "TVSERIES", "TV", "ANIME", "CARTOON", "ASIANDRAMA", "OVA", "SHOW" -> SERIES
                else -> null
            }
        }

        fun detectFromTvTypes(tvTypes: List<String>): Set<PluginSectionKey> {
            val detected = linkedSetOf<PluginSectionKey>()
            for (raw in tvTypes) {
                fromRaw(raw)?.let { detected.add(it) }
            }
            return detected
        }

        fun fromStrictTvType(tvType: TvType?): PluginSectionKey? {
            return when (tvType) {
                TvType.Live -> LIVE
                TvType.Movie,
                TvType.AnimeMovie,
                TvType.Documentary -> MOVIE
                TvType.TvSeries,
                TvType.Anime,
                TvType.Cartoon,
                TvType.AsianDrama,
                TvType.OVA -> SERIES
                else -> null
            }
        }
    }
}

/**
 * Generic, user-editable initial section routing rule keyed by normalized plugin identifier/name.
 * Keeps engine logic completely free of hardcoded plugin names.
 */
data class PluginRoutingProfile(
    val matchKey: String,
    val targetSections: Set<PluginSectionKey>
)

object PluginRoutingResolver {
    fun normalizeMatchKey(raw: String): String {
        return raw.lowercase().filter { it.isLetterOrDigit() }
    }

    fun hasMatchingProfile(
        displayName: String,
        internalName: String = "",
        profiles: List<PluginRoutingProfile>
    ): Boolean {
        val candidateKeys = listOf(displayName, internalName)
            .map(::normalizeMatchKey)
            .filter { it.isNotEmpty() }
            .toSet()
        return profiles.any { profile ->
            val key = normalizeMatchKey(profile.matchKey)
            key.isNotEmpty() && key in candidateKeys
        }
    }

    /**
     * Resolves `(detectedSections, assignedSections)` for a plugin without mutating manual overrides.
     * - `detectedSections` always reflects declared `tvTypes` truthfully.
     * - `assignedSections` uses a matching [PluginRoutingProfile] if present, otherwise all `detectedSections`.
     */
    fun resolveInitialRouting(
        displayName: String,
        internalName: String = "",
        tvTypes: List<String>,
        profiles: List<PluginRoutingProfile>
    ): Pair<Set<PluginSectionKey>, Set<PluginSectionKey>> {
        val detected = PluginSectionKey.detectFromTvTypes(tvTypes)
        val candidateKeys = listOf(displayName, internalName)
            .map(::normalizeMatchKey)
            .filter { it.isNotEmpty() }
            .toSet()
        val matchedProfile = profiles.firstOrNull { profile ->
            val key = normalizeMatchKey(profile.matchKey)
            key.isNotEmpty() && key in candidateKeys
        }
        val assigned = matchedProfile?.targetSections ?: detected
        return detected to assigned
    }
}

enum class PluginSourceType {
    LOCAL_CS3,
    REMOTE_CS3,
    REPOSITORY_ITEM
}

enum class PluginLoadStage {
    IDLE,
    INSPECTING,
    CACHED,
    LOADING_PAGE_1,
    PAGE_1_READY,
    SYNCING_REMAINING,
    READY,
    PENDING_TRUST,
    ERROR,
    DISABLED
}

enum class PluginCompatibilityStatus {
    UNKNOWN,
    COMPATIBLE_READY,
    PENDING_APPROVAL,
    NEEDS_DEPENDENCIES,
    LOAD_FAILED,
    INCOMPATIBLE
}

/**
 * Durable catalog entry representing a plugin registered in 64 TV's local registry.
 */
data class RegisteredPluginRecord(
    val pluginId: String,
    val displayName: String,
    val description: String = "",
    val version: Int = 1,
    val versionName: String = "",
    val sourceType: PluginSourceType,
    val sourceUrl: String = "",
    val repoUrl: String = "",
    val localFilePath: String = "",
    val iconUrl: String = "",
    val sha256: String = "",
    val pluginClassName: String = "",
    val apiVersion: Int = 1,
    // Cryptographically verified signature only; signature-shaped ZIP entries are tracked separately.
    val hasSignature: Boolean = false,
    val hasSignatureEntries: Boolean = false,
    val hasValidDex: Boolean = false,
    val dexMagic: String = "",
    val sizeBytes: Long = 0L,
    val tvTypes: List<String> = emptyList(),
    val detectedSections: Set<PluginSectionKey> = emptySet(),
    val assignedSections: Set<PluginSectionKey> = emptySet(),
    val isManualRouting: Boolean = false,
    // Profile routing is a preset restriction, distinct from a user-edited manual override.
    val isProfileRouting: Boolean = false,
    val compatibilityStatus: PluginCompatibilityStatus = PluginCompatibilityStatus.UNKNOWN,
    val missingDependencies: List<String> = emptyList(),
    val optionalMissingDependencies: List<String> = emptyList(),
    val usesWebViewChallenge: Boolean = false,
    val compatibilityNote: String = "",
    val enabled: Boolean = true,
    val userApprovedUnsigned: Boolean = false,
    val approvedSha256: String = "",
    val addedAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    val lastError: String = ""
) {
    /**
     * Effective target sections used when routing catalog items into 64 TV's UI sections.
     * - If `isManualRouting` is true, strictly honors [assignedSections] (even if empty).
     * - Otherwise falls back from [assignedSections] to [detectedSections].
     */
    fun effectiveSections(): Set<PluginSectionKey> {
        return when {
            isManualRouting -> assignedSections
            assignedSections.isNotEmpty() -> assignedSections
            detectedSections.isNotEmpty() -> detectedSections
            else -> PluginSectionKey.detectFromTvTypes(tvTypes)
        }
    }

    /**
     * Returns true if this plugin is permitted to surface items inside [section].
     * When neither manual routing nor any detected section exists yet, allows fallback display
     * once actual items are fetched so unknown plugins are never silently hidden.
     */
    fun allowsSection(section: PluginSectionKey): Boolean {
        val effective = effectiveSections()
        return if (isManualRouting || isProfileRouting || effective.isNotEmpty()) {
            section in effective
        } else {
            true
        }
    }
}

data class PluginRepositoryRecord(
    val repoUrl: String,
    val title: String = "",
    val description: String = "",
    val lastSyncedAtMs: Long = 0L,
    val discoveredPluginCount: Int = 0,
    val lastError: String = ""
)

data class PluginRegistrySnapshot(
    val schemaVersion: Int = 1,
    val repositories: List<PluginRepositoryRecord> = emptyList(),
    val plugins: List<RegisteredPluginRecord> = emptyList(),
    val defaultRoutingProfiles: List<PluginRoutingProfile> = emptyList()
)

/**
 * Static/catalog metadata item returned by a plugin.
 * Intentionally excludes ephemeral playback URLs, cookies, headers, and tokens.
 */
data class PluginCatalogItem(
    val pluginId: String,
    val pluginName: String,
    val section: PluginSectionKey,
    val categoryName: String,
    val title: String,
    val itemUrl: String,
    val posterUrl: String = "",
    val year: Int? = null,
    val rating: Float? = null,
    val tvTypeName: String = "",
    val isAnime: Boolean = false,
    val episodeCount: Int? = null,
    val sourceOrder: Int = 0,
    val apiName: String = ""
)

data class PluginCacheEnvelope(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val pluginId: String,
    val sha256: String,
    val section: PluginSectionKey,
    val updatedAtMs: Long,
    val syncComplete: Boolean,
    val pagesFetched: Int,
    val items: List<PluginCatalogItem>
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

data class PluginEpisode(
    val dataUrl: String,
    val title: String,
    val season: Int,
    val episodeNumber: Int,
    val posterUrl: String = "",
    val description: String = "",
    val rating: Float? = null,
    val runtimeMinutes: Int? = null
)

data class PluginSeriesDetail(
    val pluginId: String,
    val itemUrl: String,
    val title: String,
    val plot: String,
    val posterUrl: String,
    val backgroundUrl: String,
    val year: Int?,
    val rating: Float?,
    val tags: List<String>,
    val isAnime: Boolean,
    val seasons: Map<Int, List<PluginEpisode>>
)

data class PluginPlaybackServer(
    val url: String,
    val quality: Int,
    val qualityLabel: String,
    val source: String,
    val headers: Map<String, String>,
    val isM3u8: Boolean,
    val isDash: Boolean
)

data class PluginPlaybackResult(
    val pluginId: String,
    val title: String,
    val combinedStreamUrl: String,
    val primaryUrl: String,
    val headers: Map<String, String>,
    val isM3u8: Boolean,
    val isDash: Boolean,
    val serverCount: Int,
    val subtitles: List<Pair<String, String>> = emptyList(),
    val servers: List<PluginPlaybackServer> = emptyList()
)

data class PluginTelemetryMetrics(
    val pluginId: String,
    val pluginName: String,
    val loadDurationMs: Long = 0L,
    val timeToFirstResultMs: Long = 0L,
    val page1CompleteMs: Long = 0L,
    val fullSyncDurationMs: Long = 0L,
    val pagesFetched: Int = 0,
    val uniqueItemsCount: Int = 0,
    val duplicatesDropped: Int = 0,
    val servedFromCache: Boolean = false,
    val partialErrors: Int = 0,
    val stopReason: String = ""
)

data class PluginSectionSnapshot(
    val pluginId: String,
    val pluginName: String,
    val section: PluginSectionKey,
    val items: List<PluginCatalogItem> = emptyList(),
    val stage: PluginLoadStage = PluginLoadStage.IDLE,
    val fromCache: Boolean = false,
    val syncComplete: Boolean = false,
    val pagesFetched: Int = 0,
    val error: String? = null
)

data class PluginRuntimeState(
    val pluginId: String,
    val pluginName: String,
    val stage: PluginLoadStage = PluginLoadStage.IDLE,
    val iconUrl: String = "",
    val sections: Map<PluginSectionKey, PluginSectionSnapshot> = emptyMap(),
    val detectedSections: Set<PluginSectionKey> = emptySet(),
    val telemetry: PluginTelemetryMetrics = PluginTelemetryMetrics(pluginId = pluginId, pluginName = pluginName),
    val errorMessage: String? = null,
    val warningMessage: String? = null,
    val lastUpdatedAtMs: Long = 0L
)

data class DiscoveredRepositoryPlugin(
    val internalName: String,
    val displayName: String,
    val description: String,
    val url: String,
    val version: Int = 1,
    val iconUrl: String = "",
    val tvTypes: List<String> = emptyList(),
    val authors: List<String> = emptyList(),
    val status: Int = 1
)

sealed class ParsedRepositoryResult {
    data class DirectCs3(val url: String, val inferredName: String) : ParsedRepositoryResult()
    data class Catalog(
        val title: String,
        val description: String,
        val plugins: List<DiscoveredRepositoryPlugin>
    ) : ParsedRepositoryResult()
    data class PluginLists(
        val title: String,
        val description: String,
        val listUrls: List<String>
    ) : ParsedRepositoryResult()
    data class Invalid(val reason: String) : ParsedRepositoryResult()
}

data class PluginStaticReport(
    val isValidArchive: Boolean,
    val sha256: String,
    val sizeBytes: Long,
    val hasValidDex: Boolean,
    val dexMagic: String,
    val hasSignature: Boolean,
    val signatureEntries: List<String>,
    val pluginClassName: String,
    val manifestName: String,
    val manifestVersion: Int,
    val requiresResources: Boolean,
    val error: String? = null,
    val hasSignatureEntries: Boolean = false
) {
    // Resource-bearing CS3 packages are supported by AndroidCs3ProviderLoader; requiresResources
    // alone must not disqualify a structurally valid archive from user approval.
    val canLoadWithUserApproval: Boolean
        get() = isValidArchive && hasValidDex && pluginClassName.isNotBlank()
}

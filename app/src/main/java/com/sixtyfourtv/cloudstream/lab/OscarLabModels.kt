package com.sixtyfourtv.cloudstream.lab

enum class LabLogLevel {
    INFO,
    SUCCESS,
    WARN,
    ERROR
}

data class LabLogEntry(
    val timestamp: String,
    val level: LabLogLevel,
    val message: String
)

enum class PluginLoadPhase {
    NO_FILE,
    FILE_INSPECTED,
    LOADING,
    LOADED,
    FAILED
}

data class LabPluginInfo(
    val fileName: String,
    val fileSizeBytes: Long,
    val name: String?,
    val internalClassName: String?,
    val version: Int?,
    val requiresResources: Boolean?,
    val sha256: String,
    val matchesKnownHash: Boolean,
    val hasSignature: Boolean,
    val hasValidDex: Boolean,
    val coreAbiReady: Boolean,
    val oscarAbiReady: Boolean,
    val missingAbiSymbols: List<String>,
    val settingsUiMissingSymbols: List<String>,
    val registeredApiName: String? = null,
    val supportedTypes: Set<String> = emptySet(),
    val mainPageCount: Int = 0
)

data class LabChannelItem(
    val id: String,
    val categoryName: String,
    val name: String,
    val url: String,
    val typeName: String,
    val posterUrl: String?,
    val apiName: String
)

data class LabCategory(
    val name: String,
    val items: List<LabChannelItem>
)

data class LabEpisodeItem(
    val id: String,
    val name: String,
    val dataUrl: String,
    val season: Int?,
    val episode: Int?
)

enum class StreamFormat {
    HLS,
    DASH,
    VIDEO
}

data class LabStreamLink(
    val id: String,
    val label: String,
    val source: String,
    val url: String,
    val quality: Int,
    val qualityLabel: String,
    val format: StreamFormat,
    val referer: String,
    val headers: Map<String, String>
)

enum class PlaybackPhase {
    IDLE,
    EXTRACTING,
    BUFFERING,
    PLAYING,
    ENDED,
    ERROR
}

data class PlayerState(
    val phase: PlaybackPhase = PlaybackPhase.IDLE,
    val activeChannelName: String? = null,
    val activeLink: LabStreamLink? = null,
    val errorMessage: String? = null,
    val httpProbeSummary: String? = null
)

const val DEFAULT_VISIBLE_ITEMS_LIMIT = 50

data class OscarLabUiState(
    val phase: PluginLoadPhase = PluginLoadPhase.NO_FILE,
    val statusMessage: String = "اختر ملف OscarTv.cs3 من الهاتف لبدء الفحص.",
    val pluginInfo: LabPluginInfo? = null,
    val hasPendingBytes: Boolean = false,
    val showUnsignedConfirmDialog: Boolean = false,
    val isExtractingCategories: Boolean = false,
    val categories: List<LabCategory> = emptyList(),
    val selectedCategoryIndex: Int = 0,
    val visibleItemsLimit: Int = DEFAULT_VISIBLE_ITEMS_LIMIT,
    val selectedChannel: LabChannelItem? = null,
    val availableEpisodes: List<LabEpisodeItem> = emptyList(),
    val selectedEpisode: LabEpisodeItem? = null,
    val extractedLinks: List<LabStreamLink> = emptyList(),
    val isExtractingLinks: Boolean = false,
    val playerState: PlayerState = PlayerState(),
    val logs: List<LabLogEntry> = emptyList()
) {
    val selectedCategory: LabCategory?
        get() = categories.getOrNull(selectedCategoryIndex)

    val totalChannelsCount: Int
        get() = categories.sumOf { it.items.size }
}

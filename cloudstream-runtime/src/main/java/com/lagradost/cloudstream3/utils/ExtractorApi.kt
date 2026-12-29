package com.lagradost.cloudstream3.utils

import com.fasterxml.jackson.annotation.JsonIgnore
import com.lagradost.cloudstream3.SubtitleFile

/**
 * Aligned with official CloudStream v4.9.1:
 * library/src/commonMain/kotlin/com/lagradost/cloudstream3/utils/ExtractorApi.kt
 *
 * Top-level `newExtractorLink` compiles into `com.lagradost.cloudstream3.utils.ExtractorApiKt`
 * generating `newExtractorLink$default(String, String, String, ExtractorLinkType, Function2, Continuation, int, Object)`.
 * `ExtractorLink` uses mutable `open var` properties for `referer`, `quality`, `type`, `headers`,
 * and `extractorData` so `setReferer(String)`, `setQuality(int)`, and `setHeaders(Map)` match v4.9.1 ABI.
 */
val INFER_TYPE: ExtractorLinkType? = null

fun inferExtractorLinkType(url: String): ExtractorLinkType {
    val clean = url.substringBefore('?').substringBefore('#').lowercase()
    return when {
        clean.endsWith(".m3u8") -> ExtractorLinkType.M3U8
        clean.endsWith(".mpd") -> ExtractorLinkType.DASH
        clean.endsWith(".torrent") -> ExtractorLinkType.TORRENT
        clean.startsWith("magnet:") -> ExtractorLinkType.MAGNET
        else -> ExtractorLinkType.VIDEO
    }
}

suspend fun newExtractorLink(
    source: String,
    name: String,
    url: String,
    type: ExtractorLinkType? = null,
    initializer: suspend ExtractorLink.() -> Unit = { }
): ExtractorLink {
    val resolvedType = type ?: inferExtractorLinkType(url)
    val builder = ExtractorLink(
        source = source,
        name = name,
        url = url,
        referer = "",
        quality = Qualities.Unknown.value,
        type = resolvedType,
        headers = mapOf(),
        extractorData = null
    )
    builder.initializer()
    return builder
}

enum class ExtractorLinkType {
    VIDEO,
    M3U8,
    DASH,
    TORRENT,
    MAGNET;

    @JsonIgnore
    fun getMimeType(): String {
        return when (this) {
            VIDEO -> "video/mp4"
            M3U8 -> "application/x-mpegURL"
            DASH -> "application/dash+xml"
            TORRENT -> "application/x-bittorrent"
            MAGNET -> "application/x-bittorrent"
        }
    }
}

enum class Qualities(val value: Int) {
    Unknown(400),
    P144(144),
    P240(240),
    P360(360),
    P480(480),
    P720(720),
    P1080(1080),
    P1440(1440),
    P2160(2160);

    companion object {
        fun getStringByInt(quality: Int?): String {
            return when (quality) {
                0, null -> ""
                Unknown.value -> "Auto"
                P144.value -> "144p"
                P240.value -> "240p"
                P360.value -> "360p"
                P480.value -> "480p"
                P720.value -> "720p"
                P1080.value -> "1080p"
                P1440.value -> "1440p"
                P2160.value -> "4K"
                else -> "${quality}p"
            }
        }
    }
}

open class ExtractorLink(
    open val source: String,
    open val name: String,
    open val url: String,
    open var referer: String,
    open var quality: Int,
    open var type: ExtractorLinkType = ExtractorLinkType.VIDEO,
    open var headers: Map<String, String> = mapOf(),
    open var extractorData: String? = null
) {
    @get:JsonIgnore
    val isM3u8: Boolean
        get() = type == ExtractorLinkType.M3U8 || url.contains(".m3u8", ignoreCase = true)

    @get:JsonIgnore
    val isDash: Boolean
        get() = type == ExtractorLinkType.DASH || url.contains(".mpd", ignoreCase = true)

    /**
     * Merges explicit [headers] with [referer] (if not already present) using
     * case-insensitive de-duplication matching CloudStream v4.9.1.
     */
    @JsonIgnore
    fun getAllHeaders(): Map<String, String> {
        val merged = linkedMapOf<String, String>()
        headers.forEach { (k, v) ->
            val ck = k.trim()
            val cv = v.trim()
            if (ck.isNotEmpty() && cv.isNotEmpty()) {
                merged[ck] = cv
            }
        }
        val hasReferer = merged.keys.any { it.equals("referer", ignoreCase = true) }
        if (!hasReferer && referer.isNotBlank()) {
            merged["Referer"] = referer.trim()
        }
        return merged
    }
}

abstract class ExtractorApi {
    abstract val name: String
    abstract val mainUrl: String
    abstract val requiresReferer: Boolean
    var sourcePlugin: String? = null

    open suspend fun getUrl(
        url: String,
        referer: String? = null,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ) {
    }
}

val extractorApis: MutableList<ExtractorApi> = mutableListOf()

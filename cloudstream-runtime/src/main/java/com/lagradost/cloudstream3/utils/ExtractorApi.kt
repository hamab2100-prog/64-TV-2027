package com.lagradost.cloudstream3.utils

import com.fasterxml.jackson.annotation.JsonIgnore
import com.lagradost.cloudstream3.AudioFile
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.SubtitleFile
import kotlinx.coroutines.CancellationException

/**
 * CloudStream v4.9.1 extractor compatibility surface.
 * Keep constructor parameter order and overload descriptors aligned with upstream.
 * SPDX-License-Identifier: GPL-3.0-only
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
    val builder = ExtractorLink(
        source = source,
        name = name,
        url = url,
        referer = "",
        quality = Qualities.Unknown.value,
        headers = emptyMap(),
        extractorData = null,
        type = type ?: inferExtractorLinkType(url)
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
    fun getMimeType(): String = when (this) {
        VIDEO -> "video/mp4"
        M3U8 -> "application/x-mpegURL"
        DASH -> "application/dash+xml"
        TORRENT, MAGNET -> "application/x-bittorrent"
    }
}

enum class Qualities(var value: Int, val defaultPriority: Int) {
    Unknown(400, 4),
    P144(144, 0),
    P240(240, 2),
    P360(360, 3),
    P480(480, 4),
    P720(720, 5),
    P1080(1080, 6),
    P1440(1440, 7),
    P2160(2160, 8);

    companion object {
        fun getStringByInt(quality: Int?): String = when (quality) {
            0 -> "Auto"
            Unknown.value -> ""
            P2160.value -> "4K"
            null -> ""
            else -> "${quality}p"
        }

        fun getStringByIntFull(quality: Int): String = when (quality) {
            0 -> "Auto"
            Unknown.value -> "Unknown"
            P2160.value -> "4K"
            else -> "${quality}p"
        }
    }
}

fun getQualityFromName(qualityName: String?): Int {
    if (qualityName == null) return Qualities.Unknown.value
    val match = qualityName.lowercase().replace("p", "").trim()
    return when (match) {
        "4k" -> Qualities.P2160.value
        else -> match.toIntOrNull() ?: Qualities.Unknown.value
    }
}

/**
 * Constructor ordering follows CloudStream v4.9.1:
 * source, name, url, referer, quality, headers, extractorData, type, audioTracks.
 */
open class ExtractorLink(
    open val source: String,
    open val name: String,
    override val url: String,
    override var referer: String,
    open var quality: Int,
    override var headers: Map<String, String> = emptyMap(),
    open var extractorData: String? = null,
    open var type: ExtractorLinkType = inferExtractorLinkType(url),
    open var audioTracks: List<AudioFile> = emptyList()
) : com.lagradost.cloudstream3.IDownloadableMinimum {
    @get:JsonIgnore
    val isM3u8: Boolean get() = type == ExtractorLinkType.M3U8

    @get:JsonIgnore
    val isDash: Boolean get() = type == ExtractorLinkType.DASH

    @Transient
    private var cachedVideoSize: Long? = null

    suspend fun getVideoSize(timeoutSeconds: Long = 3L): Long? {
        if (type != ExtractorLinkType.VIDEO) return null
        cachedVideoSize = cachedVideoSize ?: runCatching {
            val response = app.head(
                url = url,
                headers = headers,
                referer = referer,
                timeout = timeoutSeconds
            )
            response.headers["Content-Length"]?.toLongOrNull()
        }.getOrNull()
        return cachedVideoSize
    }

    @JsonIgnore
    fun getAllHeaders(): Map<String, String> {
        val merged = linkedMapOf<String, String>()
        headers.forEach { (key, value) ->
            if (key.isNotBlank() && value.isNotBlank()) merged[key] = value
        }
        if (referer.isNotBlank() && merged.keys.none { it.equals("referer", true) }) {
            merged["Referer"] = referer
        }
        return merged
    }
}

abstract class ExtractorApi {
    abstract val name: String
    abstract val mainUrl: String
    abstract val requiresReferer: Boolean
    var sourcePlugin: String? = null

    /** New callback-based API used by current extensions. */
    @Throws
    open suspend fun getUrl(
        url: String,
        referer: String? = null,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ) {
        getUrl(url, referer)?.forEach(callback)
    }

    /** Legacy list-based overload retained for v4.9.1 binary compatibility. */
    @Throws
    open suspend fun getUrl(url: String, referer: String? = null): List<ExtractorLink>? = emptyList()

    suspend fun getSafeUrl(
        url: String,
        referer: String? = null,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ) {
        try {
            getUrl(url, referer, subtitleCallback, callback)
        } catch (error: Exception) {
            if (error is CancellationException) throw error
        }
    }

    open fun getExtractorUrl(id: String): String = id
}

val extractorApis: AtomicMutableList<ExtractorApi> = atomicListOf()

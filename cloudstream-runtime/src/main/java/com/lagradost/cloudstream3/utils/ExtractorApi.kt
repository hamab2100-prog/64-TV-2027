package com.lagradost.cloudstream3.utils

import com.fasterxml.jackson.annotation.JsonIgnore
import com.lagradost.cloudstream3.AudioFile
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

enum class Qualities(val value: Int) {
    Unknown(400), P144(144), P240(240), P360(360), P480(480),
    P720(720), P1080(1080), P1440(1440), P2160(2160);

    companion object {
        fun getStringByInt(quality: Int?): String = when (quality) {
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

/**
 * Constructor ordering follows CloudStream v4.9.1:
 * source, name, url, referer, quality, headers, extractorData, type, audioTracks.
 */
open class ExtractorLink(
    open val source: String,
    open val name: String,
    open val url: String,
    open var referer: String,
    open var quality: Int,
    open var headers: Map<String, String> = emptyMap(),
    open var extractorData: String? = null,
    open var type: ExtractorLinkType = inferExtractorLinkType(url),
    open var audioTracks: List<AudioFile> = emptyList()
) {
    @get:JsonIgnore
    val isM3u8: Boolean get() = type == ExtractorLinkType.M3U8

    @get:JsonIgnore
    val isDash: Boolean get() = type == ExtractorLinkType.DASH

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

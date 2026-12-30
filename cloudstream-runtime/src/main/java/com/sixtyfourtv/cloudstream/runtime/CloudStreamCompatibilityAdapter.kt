package com.sixtyfourtv.cloudstream.runtime

import com.lagradost.cloudstream3.LiveStreamLoadResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MovieLoadResponse
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.Qualities
import java.net.URLEncoder
import java.net.URLDecoder

/**
 * Adapts CloudStream v4.9.1 responses and [ExtractorLink] items into 64 TV's
 * existing playback URL format without importing or modifying any `:app` class.
 *
 * Header format matches `AddonsRepository.attachHeadersIfMissing()` and
 * `StreamPlaybackUtils.parseStreamCandidates()`:
 *   `https://stream.example/master.m3u8|Referer=https%3A%2F%2Fhost%2F&User-Agent=MyAgent`
 * Multiple quality/backup servers are joined with `|` in descending quality order.
 */
data class AdaptedStreamItem(
    val id: String,
    val title: String,
    val url: String,
    val logoUrl: String,
    val category: String,
    val groupName: String,
    val qualityLabel: String,
    val headers: Map<String, String>,
    val isM3u8: Boolean,
    val isDash: Boolean,
    val serverCount: Int
)

object CloudStreamCompatibilityAdapter {

    fun formatHeadersFor64TvPlayer(url: String, headers: Map<String, String>): String {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) return cleanUrl

        // Some providers put inline Kodi-style headers in ExtractorLink.url while
        // also returning response/link headers separately. Previously the presence
        // of "|" caused us to return early and silently discard the separate headers.
        val parts = cleanUrl.split("|")
        val streamUrl = parts.first().trim()
        if (streamUrl.isEmpty()) return cleanUrl

        val merged = linkedMapOf<String, String>()
        parts.drop(1).forEach { segment ->
            segment.split("&").forEach { pair ->
                val separator = pair.indexOf('=')
                if (separator <= 0 || separator >= pair.lastIndex) return@forEach
                val key = decodeHeaderPart(pair.substring(0, separator).trim())
                val value = decodeHeaderPart(pair.substring(separator + 1).trim())
                if (key.isNotBlank() && value.isNotBlank() &&
                    merged.keys.none { it.equals(key, ignoreCase = true) }
                ) {
                    merged[key] = value
                }
            }
        }

        // Explicit CloudStream headers take precedence over inline URL values,
        // while header names remain case-insensitively unique.
        headers.forEach { (rawKey, rawValue) ->
            val key = rawKey.trim()
            val value = rawValue.trim()
            if (key.isNotEmpty() && value.isNotEmpty()) {
                val existingKey = merged.keys.firstOrNull { it.equals(key, ignoreCase = true) }
                if (existingKey == null) merged[key] = value else merged[existingKey] = value
            }
        }

        val pairs = merged.entries.map { (key, value) ->
            "${encodeHeaderPart(key)}=${encodeHeaderPart(value)}"
        }
        return if (pairs.isNotEmpty()) "$streamUrl|${pairs.joinToString("&")}" else streamUrl
    }

    private fun decodeHeaderPart(raw: String): String {
        return try {
            URLDecoder.decode(raw, "UTF-8")
        } catch (_: IllegalArgumentException) {
            raw
        }
    }

    /**
     * Sorts candidate [ExtractorLink] items from highest quality to lowest
     * (e.g., 2160p -> 1080p -> 720p -> 360p) and combines them into a single
     * pipe-delimited URL string understood by 64 TV's `parseStreamCandidates()`.
     */
    fun combineServersFor64TvPlayer(links: List<ExtractorLink>): String {
        val sorted = sortLinksByQuality(links)
        if (sorted.isEmpty()) return ""
        return sorted.joinToString("|") { link ->
            formatHeadersFor64TvPlayer(link.url, link.getAllHeaders())
        }
    }

    fun adaptHomePageItem(
        item: SearchResponse,
        groupName: String,
        links: List<ExtractorLink>
    ): AdaptedStreamItem {
        val sorted = sortLinksByQuality(links)
        val primary = sorted.firstOrNull()
        val combinedUrl = combineServersFor64TvPlayer(sorted)
        val qualityLabel = primary?.let { Qualities.getStringByInt(it.quality) }.orEmpty()
        return AdaptedStreamItem(
            id = "${item.apiName}:${item.id ?: item.url.hashCode()}",
            title = item.name,
            url = combinedUrl,
            logoUrl = item.posterUrl.orEmpty(),
            category = mapCategory(item.type),
            groupName = groupName.ifBlank { item.apiName },
            qualityLabel = qualityLabel,
            headers = primary?.getAllHeaders().orEmpty(),
            isM3u8 = primary?.isM3u8 == true,
            isDash = primary?.isDash == true,
            serverCount = sorted.size
        )
    }

    /**
     * Converts either [LiveStreamLoadResponse] or [MovieLoadResponse] (note that
     * `Yacintv.cs3` uses [MovieLoadResponse] even for live channels) into [AdaptedStreamItem].
     */
    fun adaptLoadResponse(
        response: LoadResponse,
        groupName: String,
        links: List<ExtractorLink>
    ): AdaptedStreamItem {
        val sorted = sortLinksByQuality(links)
        val primary = sorted.firstOrNull()
        val fallbackDataUrl = when (response) {
            is LiveStreamLoadResponse -> response.dataUrl
            is MovieLoadResponse -> response.dataUrl
            else -> response.url
        }
        val combinedUrl = if (sorted.isNotEmpty()) {
            combineServersFor64TvPlayer(sorted)
        } else {
            formatHeadersFor64TvPlayer(fallbackDataUrl, response.headers.orEmpty())
        }
        val effectiveHeaders = primary?.getAllHeaders() ?: response.headers.orEmpty()
        val qualityLabel = primary?.let { Qualities.getStringByInt(it.quality) }.orEmpty()

        return AdaptedStreamItem(
            id = "${response.apiName}:${response.url.hashCode()}",
            title = response.name,
            url = combinedUrl,
            logoUrl = response.posterUrl.orEmpty(),
            category = mapCategory(response.type),
            groupName = groupName.ifBlank { response.apiName },
            qualityLabel = qualityLabel,
            headers = effectiveHeaders,
            isM3u8 = primary?.isM3u8 ?: combinedUrl.contains(".m3u8", ignoreCase = true),
            isDash = primary?.isDash ?: combinedUrl.contains(".mpd", ignoreCase = true),
            serverCount = if (sorted.isNotEmpty()) sorted.size else if (combinedUrl.isNotBlank()) 1 else 0
        )
    }

    private fun sortLinksByQuality(links: List<ExtractorLink>): List<ExtractorLink> {
        return links
            .filter { it.url.isNotBlank() }
            .sortedByDescending { it.quality }
    }

    private fun mapCategory(type: TvType?): String {
        return when (type) {
            TvType.Live -> "LIVE"
            TvType.Movie, TvType.AnimeMovie, TvType.Documentary -> "MOVIE"
            TvType.TvSeries, TvType.Anime, TvType.Cartoon, TvType.AsianDrama, TvType.OVA -> "SERIES"
            else -> "LIVE"
        }
    }

    private fun encodeHeaderPart(raw: String): String {
        return URLEncoder.encode(raw, "UTF-8").replace("+", "%20")
    }
}

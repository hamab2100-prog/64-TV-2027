package com.example.ui.components

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy

private val TERMINAL_HTTP_CODES = setOf(401, 403, 404, 406, 410, 451)
private val RATE_LIMIT_HTTP_CODES = setOf(429, 509)

/**
 * Custom Media3 load error policy that avoids hammering terminal HTTP errors
 * (401/403/404/410/451) while giving rate-limited responses (509/429) a calm
 * backoff so already-buffered live video continues playing uninterrupted.
 */
@OptIn(UnstableApi::class)
class LiveStreamLoadErrorHandlingPolicy(
    minLoadableRetryCount: Int = 5
) : DefaultLoadErrorHandlingPolicy(minLoadableRetryCount) {

    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        val httpCode = findHttpStatusCode(loadErrorInfo.exception)
        if (httpCode != null) {
            if (httpCode in TERMINAL_HTTP_CODES) {
                return C.TIME_UNSET
            }
            if (httpCode in RATE_LIMIT_HTTP_CODES) {
                return when (loadErrorInfo.errorCount) {
                    1 -> 2_000L
                    2 -> 3_500L
                    3 -> 5_000L
                    4 -> 6_500L
                    5 -> 8_000L
                    else -> C.TIME_UNSET
                }
            }
        }
        return super.getRetryDelayMsFor(loadErrorInfo)
    }
}

@OptIn(UnstableApi::class)
fun createLiveLoadControl(): DefaultLoadControl {
    return DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            45_000,  // Keep a deep rolling queue ahead so segment boundaries stay gapless
            120_000, // Allow up to 2 minutes buffered ahead when the server window provides it
            3_500,   // Start cleanly with a small anti-stutter cushion
            6_000    // Rebuild a smooth cushion after any brief network dip
        )
        .setTargetBufferBytes(C.LENGTH_UNSET)
        // Retain 5s behind playback for smooth keyframe handoff while discarding older segments automatically
        .setBackBuffer(5_000, false)
        .setPrioritizeTimeOverSizeThresholds(true)
        .build()
}

fun isHlsStreamUrl(rawUrl: String): Boolean {
    return try {
        val uri = Uri.parse(rawUrl)
        val pathLower = uri.path?.lowercase().orEmpty()
        val urlLower = rawUrl.lowercase()
        if (pathLower.endsWith(".m3u8") || urlLower.contains(".m3u8")) return true
        if (pathLower.contains("/functions/v1/stream-proxy")) {
            val innerUrl = uri.getQueryParameter("url").orEmpty()
            if (innerUrl.isNotBlank()) {
                val innerLower = innerUrl.lowercase()
                if (innerLower.contains(".mpd") || innerLower.contains("engine=dash")) return false
                if (innerLower.contains(".mp4") || innerLower.contains(".mkv")) return false
                if (innerLower.endsWith(".ts") || innerLower.contains(".ts?")) return false
                return true
            }
            return true
        }
        val engine = uri.getQueryParameter("engine")?.lowercase().orEmpty()
        val format = uri.getQueryParameter("format")?.lowercase().orEmpty()
        val type = uri.getQueryParameter("type")?.lowercase().orEmpty()
        val output = uri.getQueryParameter("output")?.lowercase().orEmpty()
        if (engine == "hls" || format == "hls" || format == "m3u8" ||
            type == "hls" || type == "m3u8" || output == "hls" || output == "m3u8"
        ) {
            return true
        }
        pathLower.contains("/api/stream-bridge/") && engine != "dash" && engine != "ts" && format != "mpd"
    } catch (_: Exception) {
        val lower = rawUrl.lowercase()
        lower.contains(".m3u8") || lower.contains("engine=hls") || lower.contains("format=hls") ||
            lower.contains("output=m3u8") || lower.contains("/api/stream-bridge/") ||
            lower.contains("/functions/v1/stream-proxy")
    }
}

fun isDashStreamUrl(rawUrl: String): Boolean {
    return try {
        val uri = Uri.parse(rawUrl)
        val pathLower = uri.path?.lowercase().orEmpty()
        val urlLower = rawUrl.lowercase()
        if (pathLower.endsWith(".mpd") || urlLower.contains(".mpd")) return true
        if (pathLower.contains("/functions/v1/stream-proxy")) {
            val innerUrl = uri.getQueryParameter("url").orEmpty().lowercase()
            if (innerUrl.contains(".mpd") || innerUrl.contains("engine=dash")) return true
        }
        val engine = uri.getQueryParameter("engine")?.lowercase().orEmpty()
        val format = uri.getQueryParameter("format")?.lowercase().orEmpty()
        val type = uri.getQueryParameter("type")?.lowercase().orEmpty()
        val output = uri.getQueryParameter("output")?.lowercase().orEmpty()
        engine == "dash" || format == "dash" || format == "mpd" ||
            type == "dash" || type == "mpd" || output == "dash" || output == "mpd"
    } catch (_: Exception) {
        val lower = rawUrl.lowercase()
        lower.contains(".mpd") || lower.contains("engine=dash") || lower.contains("format=mpd")
    }
}

fun streamFormatLabel(url: String): String {
    val lower = url.lowercase()
    return when {
        isHlsStreamUrl(url) -> "HLS"
        isDashStreamUrl(url) -> "DASH"
        lower.contains(".ts") || lower.contains("engine=ts") -> "TS"
        lower.startsWith("rtmp://") -> "RTMP"
        lower.startsWith("rtsp://") -> "RTSP"
        else -> "LIVE"
    }
}

fun streamHostLabel(url: String): String {
    return try {
        Uri.parse(url).host.orEmpty().removePrefix("www.")
    } catch (_: Exception) {
        ""
    }
}

@OptIn(UnstableApi::class)
fun createLiveRenderersFactory(context: Context): DefaultRenderersFactory {
    return DefaultRenderersFactory(context)
        .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        .setEnableDecoderFallback(true)
}

@OptIn(UnstableApi::class)
fun createLiveTrackSelector(context: Context): DefaultTrackSelector {
    return DefaultTrackSelector(context).apply {
        setParameters(
            buildUponParameters()
                .setAllowVideoMixedMimeTypeAdaptiveness(true)
                .setAllowAudioMixedMimeTypeAdaptiveness(true)
                .setAllowAudioMixedSampleRateAdaptiveness(true)
                .setAllowVideoNonSeamlessAdaptiveness(true)
        )
    }
}

@OptIn(UnstableApi::class)
fun buildStreamMediaSource(
    rawUrl: String,
    dataSourceFactory: DataSource.Factory,
    errorPolicy: LoadErrorHandlingPolicy = LiveStreamLoadErrorHandlingPolicy(2),
    isLive: Boolean = true
): MediaSource {
    val uri = Uri.parse(rawUrl)
    val isHls = isHlsStreamUrl(rawUrl)
    val isDash = isDashStreamUrl(rawUrl)

    val mediaItemBuilder = MediaItem.Builder()
        .setUri(uri)

    if (isLive) {
        mediaItemBuilder.setLiveConfiguration(
            MediaItem.LiveConfiguration.Builder()
                // Stay safely behind the live edge (auto-clamped by Media3 to playlist window)
                // so upcoming segments are already buffered before the current one ends
                .setTargetOffsetMs(18_000L)
                // Lock playback speed at 1.0x to prevent frame drops / audio pitch wobble
                .setMinPlaybackSpeed(1.0f)
                .setMaxPlaybackSpeed(1.0f)
                .build()
        )
    }

    when {
        isHls -> mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
        isDash -> mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_MPD)
    }

    val mediaItem = mediaItemBuilder.build()
    return if (isHls) {
        HlsMediaSource.Factory(dataSourceFactory)
            .setAllowChunklessPreparation(true)
            .setLoadErrorHandlingPolicy(errorPolicy)
            .createMediaSource(mediaItem)
    } else {
        DefaultMediaSourceFactory(dataSourceFactory)
            .setLoadErrorHandlingPolicy(errorPolicy)
            .createMediaSource(mediaItem)
    }
}

@OptIn(UnstableApi::class)
fun findHttpStatusCode(throwable: Throwable?): Int? {
    var current = throwable
    var depth = 0
    while (current != null && depth < 10) {
        if (current is HttpDataSource.InvalidResponseCodeException) {
            return current.responseCode
        }
        current = current.cause
        depth++
    }
    return null
}

fun isTerminalStreamError(error: PlaybackException): Boolean {
    val code = findHttpStatusCode(error)
    return code != null && code in TERMINAL_HTTP_CODES
}

fun isRateLimitStreamError(error: PlaybackException): Boolean {
    val code = findHttpStatusCode(error)
    return code != null && code in RATE_LIMIT_HTTP_CODES
}

fun isNonRetryableStreamError(error: PlaybackException): Boolean {
    return isTerminalStreamError(error) || isRateLimitStreamError(error)
}

const val CHROME_STREAM_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
const val VLC_STREAM_USER_AGENT = "VLC/3.0.20 LibVLC/3.0.20"

fun resolveStreamUserAgent(
    rawUrl: String,
    headers: Map<String, String>,
    useFallback: Boolean
): String {
    val customUa = headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
    if (!customUa.isNullOrBlank()) return customUa

    val lower = rawUrl.lowercase()
    val preferVlc = !isHlsStreamUrl(rawUrl) && !isDashStreamUrl(rawUrl) &&
        (lower.contains(".ts") || lower.startsWith("http://"))

    val primary = if (preferVlc) VLC_STREAM_USER_AGENT else CHROME_STREAM_USER_AGENT
    val secondary = if (preferVlc) CHROME_STREAM_USER_AGENT else VLC_STREAM_USER_AGENT
    return if (useFallback) secondary else primary
}

fun buildStreamRequestHeaders(headers: Map<String, String>): Map<String, String> {
    // Pass only playlist-specified headers (excluding User-Agent which is set separately).
    // Avoid injecting Accept: */* which triggers HTTP 406 on strict ModSecurity/IPTV panels.
    return headers.filterKeys { !it.equals("User-Agent", ignoreCase = true) }
}

fun friendlyStreamErrorMessage(error: PlaybackException, rawUrl: String = ""): String {
    val code = findHttpStatusCode(error)
    val detailLower = buildString {
        append(error.message.orEmpty())
        var cause = error.cause
        var depth = 0
        while (cause != null && depth < 6) {
            append(' ')
            append(cause.message.orEmpty())
            cause = cause.cause
            depth++
        }
    }.lowercase()
    val isProxyUrl = rawUrl.contains("/functions/v1/stream-proxy", ignoreCase = true)
    val isTsSegment = detailLower.contains(".ts") || rawUrl.lowercase().contains(".ts")
    val isCorsHint = detailLower.contains("cors") || detailLower.contains("access-control")

    return when (code) {
        509 -> "تجاوز السيرفر حد الاتصال أو البيانات (509).\nجرب سيرفراً آخر أو انتظر قليلاً"
        429 -> "طلبات كثيرة على السيرفر (429).\nانتظر قليلاً ثم أعد المحاولة"
        403 -> if (isTsSegment) {
            "فشل تحميل مقاطع (.ts) بسبب رفض السيرفر (403/CORS).\nفعّل stream-proxy مع headers_json أو أعد المحاولة"
        } else {
            "رفض السيرفر الاتصال (403/CORS).\nقد يتطلب الرابط ترويسات خاصة عبر stream-proxy أو جرب سيرفراً آخر"
        }
        401, 406 -> "رفض السيرفر الاتصال ($code).\nقد يكون الرابط محمياً أو منتهياً، جرب سيرفراً آخر"
        404, 410 -> when {
            isProxyUrl -> "دالة stream-proxy غير متاحة حالياً ($code).\nتأكد من نشرها على Supabase أو اختر السيرفر 2 للتشغيل المباشر"
            isTsSegment -> "فشل تحميل مقاطع الفيديو (.ts) من السيرفر ($code).\nأعد المحاولة أو جرب سيرفراً آخر"
            else -> "رابط البث غير متوفر حالياً ($code)"
        }
        else -> when {
            isCorsHint -> "تعذر تحميل البث بسبب سياسة CORS.\nتأكد من تمرير القناة عبر stream-proxy مع headers_json"
            isTsSegment -> "فشل تحميل مقاطع الفيديو (.ts) من السيرفر.\nتأكد من استقرار الاتصال أو أعد المحاولة"
            else -> "تعذر تشغيل هذا البث المباشر"
        }
    }
}

data class StreamCandidate(
    val url: String,
    val headers: Map<String, String> = emptyMap()
)

private fun isStreamUrl(token: String): Boolean {
    return token.startsWith("http://", ignoreCase = true) ||
        token.startsWith("https://", ignoreCase = true) ||
        token.startsWith("rtmp://", ignoreCase = true) ||
        token.startsWith("rtsp://", ignoreCase = true)
}

private fun optDecodeHeader(raw: String): String {
    return if (raw.contains('%')) {
        try {
            Uri.decode(raw) ?: raw
        } catch (_: Exception) {
            raw
        }
    } else {
        raw
    }
}

/**
 * Splits pipe-delimited playlist URLs while distinguishing backup server URLs
 * from inline IPTV/Kodi HTTP header specs (e.g. `url|User-Agent=...&Referer=...`).
 */
fun parseStreamCandidates(raw: String): List<StreamCandidate> {
    if (raw.isBlank()) return emptyList()
    val tokens = raw.split("|").map { it.trim() }.filter { it.isNotBlank() }
    if (tokens.isEmpty()) return emptyList()

    val candidates = mutableListOf<StreamCandidate>()
    var pendingUrl: String? = null
    val pendingHeaders = mutableMapOf<String, String>()

    fun flush() {
        val u = pendingUrl ?: return
        candidates.add(StreamCandidate(url = u, headers = pendingHeaders.toMap()))
        pendingUrl = null
        pendingHeaders.clear()
    }

    for (token in tokens) {
        if (isStreamUrl(token)) {
            flush()
            pendingUrl = token
        } else if (pendingUrl != null && token.contains("=")) {
            token.split("&").forEach { pair ->
                val idx = pair.indexOf('=')
                if (idx > 0 && idx < pair.length - 1) {
                    val key = optDecodeHeader(pair.substring(0, idx).trim())
                    val value = optDecodeHeader(pair.substring(idx + 1).trim()).trim('"', '\'')
                    if (key.isNotEmpty() && value.isNotEmpty()) {
                        pendingHeaders[key] = value
                    }
                }
            }
        } else if (pendingUrl == null) {
            pendingUrl = token
        }
    }
    flush()
    return candidates
}

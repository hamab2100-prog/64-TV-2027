package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import java.net.URLDecoder
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.PlaylistItem
import com.sixtyfourtv.cloudstream.lab.LabStreamLink
import com.sixtyfourtv.cloudstream.lab.OscarVideoPlayer
import com.sixtyfourtv.cloudstream.lab.PlaybackPhase
import com.sixtyfourtv.cloudstream.lab.StreamFormat

/**
 * Shared 64 TV playback surface. The player engine is OscarVideoPlayer/Media3;
 * callers supply the original URL, headers and protocol metadata when available.
 */
@Composable
fun CloudStreamNativePlayer(
    item: PlaylistItem,
    playlist: List<PlaylistItem>,
    onClose: () -> Unit,
    onChannelSelected: ((PlaylistItem) -> Unit)? = null,
    streamLink: LabStreamLink? = null,
    onPlaybackError: (String?) -> Unit = {},
    requestFocusKey: Boolean = false,
    modifier: Modifier = Modifier
) {
    val resolvedLink = streamLink ?: LabStreamLink(
        id = item.id.toString(),
        label = item.title,
        source = "64 TV",
        url = item.url,
        quality = 0,
        qualityLabel = "Auto",
        format = when {
            item.url.substringBefore('?').endsWith(".m3u8", true) -> StreamFormat.HLS
            item.url.substringBefore('?').endsWith(".mpd", true) -> StreamFormat.DASH
            else -> StreamFormat.VIDEO
        },
        referer = "",
        headers = emptyMap()
    )
    val currentIndex = playlist.indexOfFirst { it.id == item.id }
    var availableHeights by remember(item.id, resolvedLink.url) { mutableStateOf(emptyList<Int>()) }
    var selectedHeight by remember(item.id, resolvedLink.url) { mutableStateOf<Int?>(null) }
    val qualityLinks = remember(resolvedLink) { parseQualityVariants(resolvedLink) }
    var activeLink by remember(item.id, resolvedLink.url) { mutableStateOf(qualityLinks.firstOrNull() ?: resolvedLink) }
    var selectedQualityIndex by remember(item.id, resolvedLink.url) { mutableStateOf(0) }
    var showQualityMenu by remember(item.id, resolvedLink.url) { mutableStateOf(false) }
    val playerFocusRequester = remember { FocusRequester() }
    LaunchedEffect(item.id, requestFocusKey) {
        if (requestFocusKey) {
            delay(140)
            runCatching { playerFocusRequester.requestFocus() }
        }
    }
    var resizeMode by remember(item.id) { mutableStateOf(androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL) }
    val aspectLabel = when (resizeMode) {
        androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL -> "ملء"
        androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT -> "ملاءمة"
        else -> "تكبير"
    }
    val qualityControlLabel = when {
        selectedHeight != null -> "${normalizeQualityHeight(selectedHeight!!) ?: selectedHeight}p"
        qualityLinks.size > 1 || activeLink.quality > 0 -> qualityLabel(activeLink, selectedQualityIndex)
        availableHeights.isNotEmpty() -> "تلقائي"
        else -> "تلقائي"
    }
    Box(modifier.fillMaxSize().background(Color.Black)) {
        OscarVideoPlayer(
            link = activeLink,
            retryNonce = 0,
            onStateChanged = { phase: PlaybackPhase, message: String? ->
                onPlaybackError(if (phase == PlaybackPhase.ERROR) message ?: "تعذر تشغيل رابط القناة." else null)
            },
            modifier = Modifier.fillMaxSize().focusRequester(playerFocusRequester),
            selectedVideoHeight = selectedHeight,
            resizeMode = resizeMode,
            onAvailableVideoHeights = { availableHeights = it },
            controllerQualityLabel = qualityControlLabel,
            controllerAspectLabel = aspectLabel,
            onQualityControlClick = { showQualityMenu = true },
            onAspectControlClick = {
                resizeMode = when (resizeMode) {
                    androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL ->
                        androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                    androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT ->
                        androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    else -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL
                }
            }
        )
        DropdownMenu(
            expanded = showQualityMenu,
            onDismissRequest = { showQualityMenu = false }
        ) {
            if (qualityLinks.size > 1) {
                qualityLinks.forEachIndexed { index, link ->
                    DropdownMenuItem(
                        text = { Text(link.label.ifBlank { qualityLabel(link, index) }) },
                        onClick = {
                            activeLink = link
                            selectedQualityIndex = index
                            selectedHeight = null
                            showQualityMenu = false
                        }
                    )
                }
            } else {
                DropdownMenuItem(
                    text = { Text("تلقائي") },
                    onClick = {
                        selectedHeight = null
                        showQualityMenu = false
                    }
                )
                availableHeights.distinct().sortedDescending().forEach { height ->
                    DropdownMenuItem(
                        text = { Text("${normalizeQualityHeight(height) ?: height}p") },
                        onClick = {
                            selectedHeight = height
                            showQualityMenu = false
                        }
                    )
                }
            }
        }
    }
}


private val standardQualityHeights = listOf(240, 480, 576, 720, 1080)

private fun normalizeQualityHeight(raw: Int): Int? {
    if (raw <= 0) return null
    val nearest = standardQualityHeights.minByOrNull { kotlin.math.abs(it - raw) } ?: return null
    return nearest.takeIf { kotlin.math.abs(it - raw) <= 12 }
}

private fun qualityLabel(link: LabStreamLink, index: Int): String {
    val declared = normalizeQualityHeight(link.quality)
    val match = Regex("(?i)(\\d{3,4})\\s*p?").find(link.qualityLabel + " " + link.label + " " + link.url)
    val fromText = match?.groupValues?.getOrNull(1)?.toIntOrNull()?.let(::normalizeQualityHeight)
    return (declared ?: fromText)?.let { "${it}p" } ?: "جودة " + (index + 1)
}

private fun parseQualityVariants(link: LabStreamLink): List<LabStreamLink> {
    val segments = link.url.split(Regex("\\|(?=https?://)"))
        .map { it.trim() }
        .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
    if (segments.isEmpty()) return listOf(link)
    return segments.mapIndexed { index, segment ->
        val url = segment.substringBefore('|').trim()
        val headerText = segment.substringAfter('|', "")
        var candidateQuality = link.quality
        val headers = linkedMapOf<String, String>().apply {
            putAll(link.headers)
            headerText.split('&').forEach { pair ->
                val separator = pair.indexOf('=')
                if (separator > 0) {
                    val key = runCatching { URLDecoder.decode(pair.substring(0, separator), "UTF-8") }.getOrDefault(pair.substring(0, separator))
                    val value = runCatching { URLDecoder.decode(pair.substring(separator + 1), "UTF-8") }.getOrDefault(pair.substring(separator + 1))
                    if (key.equals("64TV-Quality", ignoreCase = true)) {
                        candidateQuality = value.toIntOrNull() ?: candidateQuality
                    } else if (key.isNotBlank() && value.isNotBlank()) {
                        put(key, value)
                    }
                }
            }
        }
        val candidate = link.copy(url = url, quality = candidateQuality)
        link.copy(
            id = link.id + ":quality:" + (index + 1),
            label = qualityLabel(candidate, index),
            quality = candidateQuality,
            url = url,
            headers = headers,
            referer = headers.entries.firstOrNull { it.key.equals("referer", true) }?.value ?: link.referer
        )
    }.distinctBy { it.url }
}

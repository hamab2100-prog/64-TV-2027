package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Settings
import java.net.URLDecoder
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.PlaylistItem
import com.sixtyfourtv.cloudstream.lab.LabStreamLink
import com.sixtyfourtv.cloudstream.lab.OscarVideoPlayer
import com.sixtyfourtv.cloudstream.lab.PlaybackPhase
import com.sixtyfourtv.cloudstream.lab.PlayerAudioTrack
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
    var qualityMenuExpanded by remember { mutableStateOf(false) }
    var settingsMenuExpanded by remember { mutableStateOf(false) }
    var aspectMenuExpanded by remember { mutableStateOf(false) }
    val qualityLinks = remember(resolvedLink) { parsePlayerServers(resolvedLink) }
    var activeLink by remember(item.id, resolvedLink.url) { mutableStateOf(qualityLinks.firstOrNull() ?: resolvedLink) }
    var selectedQualityIndex by remember(item.id, resolvedLink.url) { mutableStateOf(0) }
    var resizeMode by remember(item.id) { mutableStateOf(androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL) }
    var controlsVisible by remember(item.id) { mutableStateOf(true) }
    var availableAudioTracks by remember(item.id, resolvedLink.url) { mutableStateOf(emptyList<PlayerAudioTrack>()) }
    var selectedAudioTrack by remember(item.id, resolvedLink.url) { mutableStateOf<PlayerAudioTrack?>(null) }
    BoxWithConstraints(modifier.fillMaxSize().background(Color.Black)) {
        val density = LocalDensity.current
        val screenWidthPx = with(density) { maxWidth.roundToPx() }
        val screenHeightPx = with(density) { maxHeight.roundToPx() }
        // A clean, edge-to-edge video surface: no persistent title/control strip.
        // PlayerView keeps its FIT resize mode so the video adapts to the available
        // phone/TV viewport without stretching or cropping the source aspect ratio.
        Box(Modifier.fillMaxSize()) {
            OscarVideoPlayer(
                link = activeLink,
                retryNonce = 0,
                onStateChanged = { _: PlaybackPhase, _: String? -> },
                modifier = Modifier.fillMaxSize(),
                selectedVideoHeight = selectedHeight,
                resizeMode = resizeMode,
                onAvailableVideoHeights = { availableHeights = it },
                onControllerVisibilityChanged = { controlsVisible = it },
                selectedAudioTrack = selectedAudioTrack,
                onAvailableAudioTracks = { availableAudioTracks = it }
            )
            if (controlsVisible) {
                Row(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp, vertical = 58.dp)
                        .background(Color.Black.copy(alpha = 0.72f), androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box {
                        TextButton(onClick = { qualityMenuExpanded = true }) {
                            Icon(Icons.Default.HighQuality, contentDescription = null, tint = Color.White)
                            Spacer(Modifier.width(6.dp))
                            Text(if (selectedHeight != null) "${selectedHeight}p" else qualityLabel(activeLink, selectedQualityIndex), color = Color.White)
                        }
                        DropdownMenu(expanded = qualityMenuExpanded, onDismissRequest = { qualityMenuExpanded = false }) {
                            DropdownMenuItem(text = { Text("تلقائي") }, onClick = {
                                selectedHeight = null
                                activeLink = qualityLinks.firstOrNull() ?: resolvedLink
                                selectedQualityIndex = 0
                                qualityMenuExpanded = false
                            })
                            qualityLinks.forEachIndexed { index, quality ->
                                val label = qualityLabel(quality, index)
                                DropdownMenuItem(text = { Text(label + if (index == selectedQualityIndex) " ✓" else "") }, onClick = {
                                    activeLink = quality
                                    selectedQualityIndex = index
                                    selectedHeight = null
                                    qualityMenuExpanded = false
                                })
                            }
                            availableHeights.forEach { height ->
                                DropdownMenuItem(text = { Text("${normalizeQualityHeight(height) ?: height}p · مسار الفيديو") }, onClick = {
                                    selectedHeight = height
                                    qualityMenuExpanded = false
                                })
                            }
                        }
                    }
                    Box {
                        IconButton(onClick = { aspectMenuExpanded = true }) {
                            Icon(Icons.Default.AspectRatio, contentDescription = "أبعاد العرض", tint = Color.White)
                        }
                        DropdownMenu(expanded = aspectMenuExpanded, onDismissRequest = { aspectMenuExpanded = false }) {
                            DropdownMenuItem(text = { Text("ملء الإطار · افتراضي") }, onClick = {
                                resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL
                                aspectMenuExpanded = false
                            })
                            DropdownMenuItem(text = { Text("ملاءمة كاملة") }, onClick = {
                                resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                                aspectMenuExpanded = false
                            })
                            DropdownMenuItem(text = { Text("تكبير مع قص") }, onClick = {
                                resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                aspectMenuExpanded = false
                            })
                            DropdownMenuItem(enabled = false, text = { Text("أبعاد الإطار: ${screenWidthPx} × ${screenHeightPx} px") }, onClick = {})
                        }
                    }
                    Box {
                        IconButton(onClick = { settingsMenuExpanded = true }) {
                            Icon(Icons.Default.Settings, contentDescription = "إعدادات المشغل", tint = Color.White)
                        }
                        DropdownMenu(expanded = settingsMenuExpanded, onDismissRequest = { settingsMenuExpanded = false }) {
                            DropdownMenuItem(enabled = false, text = { Text("مسار الصوت") }, onClick = {})
                            if (availableAudioTracks.isEmpty()) {
                                DropdownMenuItem(enabled = false, text = { Text("الصوت التلقائي") }, onClick = {})
                            } else {
                                availableAudioTracks.forEach { audio ->
                                    DropdownMenuItem(
                                        text = { Text(audio.label + if (selectedAudioTrack == audio) " ✓" else "") },
                                        onClick = {
                                            selectedAudioTrack = audio
                                            settingsMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


private val standardQualityHeights = listOf(240, 360, 480, 576, 720, 1080, 1440, 2160)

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

private fun parsePlayerServers(link: LabStreamLink): List<LabStreamLink> {
    val segments = link.url.split(Regex("\\|(?=https?://)"))
        .map { it.trim() }
        .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
    if (segments.isEmpty()) return listOf(link)
    return segments.mapIndexed { index, segment ->
        val url = segment.substringBefore('|').trim()
        val headerText = segment.substringAfter('|', "")
        val headers = linkedMapOf<String, String>().apply {
            putAll(link.headers)
            headerText.split('&').forEach { pair ->
                val separator = pair.indexOf('=')
                if (separator > 0) {
                    val key = runCatching { URLDecoder.decode(pair.substring(0, separator), "UTF-8") }.getOrDefault(pair.substring(0, separator))
                    val value = runCatching { URLDecoder.decode(pair.substring(separator + 1), "UTF-8") }.getOrDefault(pair.substring(separator + 1))
                    if (key.isNotBlank() && value.isNotBlank()) put(key, value)
                }
            }
        }
        link.copy(id = link.id + ":quality:" + (index + 1), label = qualityLabel(link.copy(url = url), index), url = url, headers = headers,
            referer = headers.entries.firstOrNull { it.key.equals("referer", true) }?.value ?: link.referer)
    }.distinctBy { it.url }
}

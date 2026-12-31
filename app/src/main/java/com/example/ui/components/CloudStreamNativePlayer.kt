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
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.AspectRatio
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
    var serverMenuExpanded by remember { mutableStateOf(false) }
    var aspectMenuExpanded by remember { mutableStateOf(false) }
    val serverLinks = remember(resolvedLink) { parsePlayerServers(resolvedLink) }
    var activeLink by remember(item.id, resolvedLink.url) { mutableStateOf(serverLinks.firstOrNull() ?: resolvedLink) }
    var selectedServer by remember(item.id, resolvedLink.url) { mutableStateOf(0) }
    var resizeMode by remember(item.id) { mutableStateOf(androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT) }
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
                onAvailableVideoHeights = { availableHeights = it }
            )
            Row(
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
                    .background(Color.Black.copy(alpha = 0.58f), androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box {
                    IconButton(onClick = { qualityMenuExpanded = true }, enabled = availableHeights.isNotEmpty()) {
                        Icon(Icons.Default.HighQuality, contentDescription = "تغيير الجودة", tint = if (availableHeights.isNotEmpty()) Color.White else Color.Gray)
                    }
                    DropdownMenu(expanded = qualityMenuExpanded, onDismissRequest = { qualityMenuExpanded = false }) {
                        DropdownMenuItem(text = { Text("تلقائي") }, onClick = { selectedHeight = null; qualityMenuExpanded = false })
                        availableHeights.forEach { height ->
                            DropdownMenuItem(text = { Text("${height}p") }, onClick = { selectedHeight = height; qualityMenuExpanded = false })
                        }
                    }
                }
                Box {
                    IconButton(onClick = { serverMenuExpanded = true }) {
                        Icon(Icons.Default.Dns, contentDescription = "تغيير السيرفر", tint = Color.White)
                    }
                    DropdownMenu(expanded = serverMenuExpanded, onDismissRequest = { serverMenuExpanded = false }) {
                        if (serverLinks.size <= 1) {
                            DropdownMenuItem(enabled = false, text = { Text("لا توجد سيرفرات بديلة") }, onClick = {})
                        }
                        serverLinks.forEachIndexed { index, server ->
                            DropdownMenuItem(text = { Text("السيرفر ${index + 1}" + if (index == selectedServer) " ✓" else "") }, onClick = {
                                selectedServer = index
                                activeLink = server
                                serverMenuExpanded = false
                            })
                        }
                    }
                }
                Box {
                    IconButton(onClick = { aspectMenuExpanded = true }) {
                        Icon(Icons.Default.AspectRatio, contentDescription = "أبعاد العرض", tint = Color.White)
                    }
                    DropdownMenu(expanded = aspectMenuExpanded, onDismissRequest = { aspectMenuExpanded = false }) {
                        DropdownMenuItem(text = { Text("ملاءمة تلقائية") }, onClick = { resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT; aspectMenuExpanded = false })
                        DropdownMenuItem(text = { Text("ملء الإطار") }, onClick = { resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL; aspectMenuExpanded = false })
                        DropdownMenuItem(text = { Text("تكبير مع قص") }, onClick = { resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM; aspectMenuExpanded = false })
                        DropdownMenuItem(enabled = false, text = { Text("أبعاد الشاشة: ${screenWidthPx} × ${screenHeightPx} px") }, onClick = {})
                    }
                }
            }
        }
    }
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
        link.copy(id = link.id + ":server:" + (index + 1), url = url, headers = headers,
            referer = headers.entries.firstOrNull { it.key.equals("referer", true) }?.value ?: link.referer)
    }.distinctBy { it.url }
}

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
    var activeLink by remember(item.id, resolvedLink.url) { mutableStateOf(resolvedLink) }
    var selectedServer by remember(item.id, resolvedLink.url) { mutableStateOf(0) }
    var resizeMode by remember(item.id) { mutableStateOf(androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    val serverUrls = remember(resolvedLink.url) { resolvedLink.url.split(Regex("\\\\|(?=https?://)")).map { it.trim() }.filter { it.startsWith("http://", true) || it.startsWith("https://", true) }.distinct() }
    BoxWithConstraints(modifier.fillMaxSize().background(Color.Black)) {
        val density = LocalDensity.current
        val screenWidthPx = with(density) { maxWidth.roundToPx() }
        val screenHeightPx = with(density) { maxHeight.roundToPx() }
        // A clean, edge-to-edge video surface: no persistent title/control strip.
        // PlayerView keeps its FIT resize mode so the video adapts to the available
        // phone/TV viewport without stretching or cropping the source aspect ratio.
        Box(Modifier.weight(1f).fillMaxWidth()) {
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
                    IconButton(onClick = { serverMenuExpanded = true }, enabled = serverUrls.size > 1) {
                        Icon(Icons.Default.Dns, contentDescription = "تغيير السيرفر", tint = if (serverUrls.size > 1) Color.White else Color.Gray)
                    }
                    DropdownMenu(expanded = serverMenuExpanded, onDismissRequest = { serverMenuExpanded = false }) {
                        serverUrls.forEachIndexed { index, url ->
                            DropdownMenuItem(text = { Text("السيرفر ${index + 1}" + if (index == selectedServer) " ✓" else "") }, onClick = {
                                selectedServer = index
                                activeLink = resolvedLink.copy(url = url)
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

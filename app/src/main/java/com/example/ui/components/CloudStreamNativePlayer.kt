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
    Column(modifier.fillMaxSize().background(Color.Black)) {
        // A clean, edge-to-edge video surface: no persistent title/control strip.
        // PlayerView keeps its FIT resize mode so the video adapts to the available
        // phone/TV viewport without stretching or cropping the source aspect ratio.
        Box(Modifier.weight(1f).fillMaxWidth()) {
            OscarVideoPlayer(
                link = resolvedLink,
                retryNonce = 0,
                onStateChanged = { _: PlaybackPhase, _: String? -> },
                modifier = Modifier.fillMaxSize(),
                selectedVideoHeight = selectedHeight,
                onAvailableVideoHeights = { availableHeights = it }
            )
            if (availableHeights.isNotEmpty()) {
                Box(Modifier.align(Alignment.TopEnd).padding(14.dp)) {
                    TextButton(onClick = { qualityMenuExpanded = true }) {
                        Text(if (selectedHeight == null) "الجودة: تلقائي" else "الجودة: ${selectedHeight}p", color = Color.White, fontSize = 13.sp)
                    }
                    DropdownMenu(expanded = qualityMenuExpanded, onDismissRequest = { qualityMenuExpanded = false }) {
                        DropdownMenuItem(text = { Text("تلقائي") }, onClick = { selectedHeight = null; qualityMenuExpanded = false })
                        availableHeights.forEach { height ->
                            DropdownMenuItem(text = { Text("${height}p") }, onClick = { selectedHeight = height; qualityMenuExpanded = false })
                        }
                    }
                }
            }
        }
    }
}

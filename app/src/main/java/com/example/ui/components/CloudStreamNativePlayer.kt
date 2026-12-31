package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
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
    Column(modifier.fillMaxSize().background(Color.Black)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            OscarVideoPlayer(
                link = resolvedLink,
                retryNonce = 0,
                onStateChanged = { _: PlaybackPhase, _: String? -> },
                modifier = Modifier.fillMaxSize()
            )
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .zIndex(20f)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "إغلاق المشغل", tint = Color.White)
                }
                Text(
                    text = item.title,
                    color = Color.White,
                    fontSize = 15.sp,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                if (onChannelSelected != null && currentIndex > 0) {
                    IconButton(onClick = { onChannelSelected(playlist[currentIndex - 1]) }) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "السابق", tint = Color.White)
                    }
                }
                if (onChannelSelected != null && currentIndex >= 0 && currentIndex < playlist.lastIndex) {
                    IconButton(onClick = { onChannelSelected(playlist[currentIndex + 1]) }) {
                        Icon(Icons.Default.SkipNext, contentDescription = "التالي", tint = Color.White)
                    }
                }
            }
        }
    }
}

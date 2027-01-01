package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.ui.AspectRatioFrameLayout
import com.example.data.PlaylistItem
import com.sixtyfourtv.cloudstream.lab.LabStreamLink
import com.sixtyfourtv.cloudstream.lab.OscarVideoPlayer
import com.sixtyfourtv.cloudstream.lab.PlaybackPhase
import com.sixtyfourtv.cloudstream.lab.StreamFormat

@Composable
fun CloudStreamNativePlayer(
    item: PlaylistItem,
    playlist: List<PlaylistItem>,
    onClose: () -> Unit,
    onChannelSelected: ((PlaylistItem) -> Unit)? = null,
    streamLink: LabStreamLink? = null,
    streamLinks: List<LabStreamLink> = emptyList(),
    onExpand: (() -> Unit)? = null
) {
    val fallbackLink = streamLink ?: LabStreamLink(
        id = item.id.toString(), label = item.title, source = "64 TV", url = item.url,
        quality = 0, qualityLabel = "Auto",
        format = when {
            item.url.substringBefore('?').endsWith(".m3u8", true) -> StreamFormat.HLS
            item.url.substringBefore('?').endsWith(".mpd", true) -> StreamFormat.DASH
            else -> StreamFormat.VIDEO
        },
        referer = "", headers = emptyMap()
    )
    val availableLinks = remember(streamLinks, streamLink, item.id) {
        (streamLinks.ifEmpty { listOfNotNull(streamLink) }).ifEmpty { listOf(fallbackLink) }
    }
    var selectedQualityIndex by remember(item.id, availableLinks) { mutableIntStateOf(0) }
    val activeLink = availableLinks.getOrNull(selectedQualityIndex) ?: fallbackLink
    val currentIndex = playlist.indexOfFirst { it.id == item.id }
    var controlsVisible by remember { mutableStateOf(true) }
    var qualityMenuExpanded by remember { mutableStateOf(false) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_ZOOM) }
    val resizeModes = remember { intArrayOf(
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
        AspectRatioFrameLayout.RESIZE_MODE_FIT,
        AspectRatioFrameLayout.RESIZE_MODE_FILL
    ) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        OscarVideoPlayer(
            link = activeLink,
            retryNonce = selectedQualityIndex,
            onStateChanged = { _: PlaybackPhase, _: String? -> },
            modifier = Modifier.fillMaxSize(),
            resizeMode = resizeMode,
            onControllerVisibilityChanged = { controlsVisible = it }
        )
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 8.dp)
        ) {
            Row(
                modifier = Modifier.background(Color.Black.copy(alpha = 0.76f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    IconButton(onClick = { qualityMenuExpanded = true }) {
                        Icon(Icons.Default.HighQuality, contentDescription = "اختيار جودة البث", tint = Color.White)
                    }
                    DropdownMenu(expanded = qualityMenuExpanded, onDismissRequest = { qualityMenuExpanded = false }) {
                        availableLinks.forEachIndexed { index, candidate ->
                            val qualityName = candidate.qualityLabel.ifBlank {
                                if (candidate.quality > 0) "${candidate.quality}p" else "السيرفر ${index + 1}"
                            }
                            DropdownMenuItem(
                                text = { Text(if (candidate.source.isNotBlank()) "$qualityName · ${candidate.source}" else qualityName, fontSize = 13.sp) },
                                onClick = { selectedQualityIndex = index; qualityMenuExpanded = false }
                            )
                        }
                    }
                }
                IconButton(onClick = {
                    val current = resizeModes.indexOf(resizeMode).let { if (it < 0) 0 else it }
                    resizeMode = resizeModes[(current + 1) % resizeModes.size]
                }) {
                    Icon(Icons.Default.AspectRatio, contentDescription = "تغيير أبعاد الصورة", tint = Color.White)
                }
                if (onChannelSelected != null && currentIndex > 0) {
                    IconButton(onClick = { onChannelSelected(playlist[currentIndex - 1]) }) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "القناة السابقة", tint = Color.White)
                    }
                }
                if (onChannelSelected != null && currentIndex >= 0 && currentIndex < playlist.lastIndex) {
                    IconButton(onClick = { onChannelSelected(playlist[currentIndex + 1]) }) {
                        Icon(Icons.Default.SkipNext, contentDescription = "القناة التالية", tint = Color.White)
                    }
                }
                if (onExpand != null) {
                    IconButton(onClick = onExpand) {
                        Icon(Icons.Default.Fullscreen, contentDescription = "توسيع المشغل", tint = Color.White)
                    }
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "إغلاق المشغل", tint = Color.White)
                }
            }
        }
    }
}

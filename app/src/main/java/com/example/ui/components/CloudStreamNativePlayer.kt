package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
    onExpand: (() -> Unit)? = null,
    isResolving: Boolean = false,
    viewerCount: Int? = null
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
    // Native Media3 controls own quality and screen-fit menus; no detached Compose toolbar.
    var resizeMode by remember(item.id) { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FILL) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (!isResolving) {
            OscarVideoPlayer(
                link = activeLink,
                retryNonce = selectedQualityIndex,
                onStateChanged = { _: PlaybackPhase, _: String? -> },
                modifier = Modifier.fillMaxSize(),
                resizeMode = resizeMode,
                qualityOptions = availableLinks,
                selectedQualityIndex = selectedQualityIndex,
                onQualitySelected = { selectedQualityIndex = it },
                onResizeModeSelected = { resizeMode = it },
                onPrevious = if (onChannelSelected != null && currentIndex > 0) {
                    { onChannelSelected(playlist[currentIndex - 1]) }
                } else null,
                onNext = if (onChannelSelected != null && currentIndex >= 0 && currentIndex < playlist.lastIndex) {
                    { onChannelSelected(playlist[currentIndex + 1]) }
                } else null,
                onExpand = onExpand,
                onClose = onClose,
                viewerCount = viewerCount
            )
        }
    }
}

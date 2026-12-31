package com.example.ui.components

import android.content.Context
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.data.PlaylistItem
import com.example.ui.theme.tvFocus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayer(
    item: PlaylistItem,
    sidebarPlaylist: List<PlaylistItem> = emptyList(),
    isPlayingActive: Boolean = true,
    onChannelSelected: (PlaylistItem) -> Unit = {},
    onClose: () -> Unit = {}
) {
    val context = LocalContext.current

    // Candidate URLs for the channel (support multiple servers joined by | and inline headers)
    val candidates = remember(item.url) {
        parseStreamCandidates(item.url)
    }
    val candidateUrls = remember(candidates) { candidates.map { it.url } }

    var currentServerIndex by remember { mutableIntStateOf(0) }
    var altUaUrlKey by remember { mutableStateOf("") }
    LaunchedEffect(item.id, item.url) {
        currentServerIndex = 0
        altUaUrlKey = ""
    }
    val activeCandidate = remember(candidates, currentServerIndex) {
        if (candidates.isNotEmpty()) {
            candidates[currentServerIndex.coerceIn(0, candidates.size - 1)]
        } else null
    }
    val activeUrl = activeCandidate?.url.orEmpty()
    val activeHeaders = activeCandidate?.headers ?: emptyMap()

    val sectionChannels = remember(sidebarPlaylist, item.groupName, item.category) {
        val sameCategory = sidebarPlaylist.filter { it.category.equals(item.category, ignoreCase = true) }
        if (item.groupName.isNotBlank()) {
            sameCategory.filter { it.groupName.equals(item.groupName, ignoreCase = true) }
                .ifEmpty { sameCategory }
        } else {
            sameCategory
        }
    }

    val isEmbedUrl = remember(activeUrl) {
        activeUrl.contains("flixer") || activeUrl.contains("vidsrc") || activeUrl.contains("embed") ||
                activeUrl.contains("multiembed") || activeUrl.contains("2embed") || activeUrl.contains("moviesapi") ||
                activeUrl.contains("vidlink") || activeUrl.contains("videasy") || activeUrl.contains("smashystream")
    }

    var exoPlayer by remember { mutableStateOf<ExoPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(true) }
    var isLoading by remember { mutableStateOf(true) }
    var hasRenderedFirstFrame by remember { mutableStateOf(false) }
    var lastLoadedUrl by remember { mutableStateOf("") }
    var statusNotice by remember { mutableStateOf<String?>(null) }
    var retryCount by remember { mutableIntStateOf(0) }
    var liveReconnectCount by remember { mutableIntStateOf(0) }

    val coroutineScope = rememberCoroutineScope()
    val bufferingJobRef = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    val reconnectJobRef = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    val latestIsPlayingActive by rememberUpdatedState(isPlayingActive)
    val latestCandidateUrls by rememberUpdatedState(candidateUrls)
    val latestServerIndex by rememberUpdatedState(currentServerIndex)
    val latestHasFirstFrame by rememberUpdatedState(hasRenderedFirstFrame)
    val latestLiveReconnectCount by rememberUpdatedState(liveReconnectCount)
    val latestActiveUrl by rememberUpdatedState(activeUrl)
    val latestActiveHeaders by rememberUpdatedState(activeHeaders)
    val latestAltUaUrlKey by rememberUpdatedState(altUaUrlKey)
    val isLiveStream = remember(item.category) { item.category.equals("LIVE", ignoreCase = true) }
    val latestIsLiveStream by rememberUpdatedState(isLiveStream)

    var showControls by remember { mutableStateOf(true) }
    var showAspectPopupMenu by remember { mutableStateOf(false) }
    var resizeModeState by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FILL) }
    var showChannelsDrawer by remember { mutableStateOf(false) }
    var showServerPicker by remember { mutableStateOf(false) }
    var playerPanel by remember { mutableStateOf<String?>(null) }
    var drawerSearchQuery by remember { mutableStateOf("") }

    var playerPositionMs by remember { mutableLongStateOf(0L) }
    var playerDurationMs by remember { mutableLongStateOf(0L) }

    BackHandler(enabled = true) {
        if (showServerPicker) {
            showServerPicker = false
        } else if (showAspectPopupMenu) {
            showAspectPopupMenu = false
        } else if (showChannelsDrawer) {
            showChannelsDrawer = false
        } else if (playerPanel != null) {
            playerPanel = null
        } else {
            onClose()
        }
    }

    // Auto-hide controls timer (5s)
    LaunchedEffect(showControls, isPlaying, showAspectPopupMenu, showChannelsDrawer, showServerPicker, playerPanel) {
        if (showControls && isPlaying && !showAspectPopupMenu && !showChannelsDrawer && !showServerPicker && playerPanel == null) {
            delay(4200)
            showControls = false
        }
    }

    // Ticker for playback position and safety-net spinner clear
    LaunchedEffect(exoPlayer) {
        while (true) {
            exoPlayer?.let { p ->
                playerPositionMs = p.currentPosition.coerceAtLeast(0L)
                val dur = p.duration
                playerDurationMs = if (dur > 0 && dur != C.TIME_UNSET) dur else 0L
                isPlaying = p.isPlaying
                if (isLoading && (p.isPlaying || p.playbackState == Player.STATE_READY || p.playbackState == Player.STATE_ENDED || statusNotice != null || !latestIsPlayingActive)) {
                    bufferingJobRef[0]?.cancel()
                    bufferingJobRef[0] = null
                    isLoading = false
                }
            }
            delay(400)
        }
    }

    val httpDataSourceFactory = remember {
        DefaultHttpDataSource.Factory()
            .setUserAgent(CHROME_STREAM_USER_AGENT)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
            .setAllowCrossProtocolRedirects(true)
    }
    val dataSourceFactory = remember(httpDataSourceFactory) {
        DefaultDataSource.Factory(context, httpDataSourceFactory)
    }
    val loadErrorPolicy = remember { LiveStreamLoadErrorHandlingPolicy(5) }
    // Seamless Timeline Extender (1s check):
    // 1) Automatically prunes finished segments from the playlist timeline.
    // 2) When <= 5 seconds remain in the active segment, appends the next segment seamlessly.
    // 3) Quietly recovers only if the stream truly stalls with zero buffered frames left.
    LaunchedEffect(exoPlayer, activeUrl, isPlayingActive, isEmbedUrl) {
        val player = exoPlayer ?: return@LaunchedEffect
        if (!isPlayingActive || isEmbedUrl || activeUrl.isBlank()) return@LaunchedEffect
        var lastPositionMs = -1L
        var stalledChecks = 0
        while (true) {
            delay(1_000)
            if (!latestIsPlayingActive || statusNotice != null) {
                stalledChecks = 0
                continue
            }

            while (player.currentMediaItemIndex > 0) {
                player.removeMediaItem(0)
            }

            val pos = player.currentPosition.coerceAtLeast(0L)
            val dur = player.duration
            val aheadMs = (player.bufferedPosition - pos).coerceAtLeast(0L)
            val queuedAhead = (player.mediaItemCount - 1 - player.currentMediaItemIndex).coerceAtLeast(0)

            // Pre-append the next segment strictly for LIVE streams so VOD movies/episodes finish cleanly
            if (isLiveStream && dur > 1_000L && dur != C.TIME_UNSET) {
                val remainingMs = dur - pos
                val leadThresholdMs = minOf(10_000L, dur / 2)
                if (remainingMs in 0..leadThresholdMs && queuedAhead == 0 && reconnectJobRef[0]?.isActive != true) {
                    val nextSource = buildStreamMediaSource(activeUrl, dataSourceFactory, loadErrorPolicy, isLive = true)
                    player.addMediaSource(nextSource)
                }
            }

            if (reconnectJobRef[0]?.isActive == true) {
                stalledChecks = 0
                lastPositionMs = pos
                continue
            }

            when (player.playbackState) {
                Player.STATE_ENDED -> {
                    stalledChecks = 0
                    if (isLiveStream) {
                        if (queuedAhead > 0) {
                            player.seekToNextMediaItem()
                            player.play()
                        } else {
                            delay(120)
                            if (latestIsPlayingActive && statusNotice == null && latestActiveUrl == activeUrl) {
                                retryCount++
                            }
                        }
                    } else {
                        isPlaying = false
                    }
                }
                Player.STATE_READY -> {
                    if (pos == lastPositionMs && aheadMs < 500L && !player.isPlaying) {
                        stalledChecks++
                        if (stalledChecks >= 10) {
                            stalledChecks = 0
                            player.stop()
                            delay(600)
                            if (latestIsPlayingActive && statusNotice == null && latestActiveUrl == activeUrl) {
                                retryCount++
                            }
                        }
                    } else {
                        stalledChecks = 0
                    }
                }
                Player.STATE_BUFFERING -> {
                    if (pos == lastPositionMs && aheadMs < 300L) {
                        stalledChecks++
                        if (stalledChecks >= 15) {
                            stalledChecks = 0
                            player.stop()
                            delay(600)
                            if (latestIsPlayingActive && statusNotice == null && latestActiveUrl == activeUrl) {
                                retryCount++
                            }
                        }
                    } else {
                        stalledChecks = 0
                    }
                }
                Player.STATE_IDLE -> {
                    stalledChecks = 0
                }
            }
            lastPositionMs = pos
        }
    }

    // Create ONE reusable ExoPlayer instance for fast, gapless switching
    DisposableEffect(Unit) {
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val player = ExoPlayer.Builder(context, createLiveRenderersFactory(context))
            .setTrackSelector(createLiveTrackSelector(context))
            .setLoadControl(createLiveLoadControl())
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                bufferingJobRef[0]?.cancel()
                bufferingJobRef[0] = null
                hasRenderedFirstFrame = true
                isLoading = false
                statusNotice = null
                liveReconnectCount = 0
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        if (!latestIsPlayingActive || statusNotice != null || latestHasFirstFrame) {
                            isLoading = false
                            return
                        }
                        isLoading = true
                    }
                    Player.STATE_READY -> {
                        bufferingJobRef[0]?.cancel()
                        bufferingJobRef[0] = null
                        isLoading = false
                        statusNotice = null
                        liveReconnectCount = 0
                        if (latestIsPlayingActive && !player.isPlaying && player.playWhenReady) {
                            player.play()
                        }
                    }
                    Player.STATE_ENDED -> {
                        bufferingJobRef[0]?.cancel()
                        bufferingJobRef[0] = null
                        isLoading = false
                        // Seamlessly advance/extend strictly on LIVE channels; VOD ends cleanly
                        if (latestIsLiveStream && latestIsPlayingActive && latestActiveUrl.isNotBlank()) {
                            val aheadQueued = (player.mediaItemCount - 1 - player.currentMediaItemIndex).coerceAtLeast(0)
                            if (aheadQueued > 0) {
                                player.seekToNextMediaItem()
                                player.play()
                            } else {
                                reconnectJobRef[0]?.cancel()
                                reconnectJobRef[0] = coroutineScope.launch {
                                    delay(120)
                                    if (latestIsLiveStream && latestIsPlayingActive && statusNotice == null && latestActiveUrl.isNotBlank()) {
                                        retryCount++
                                    }
                                }
                            }
                        } else if (!latestIsLiveStream) {
                            isPlaying = false
                        }
                    }
                    Player.STATE_IDLE -> {
                        bufferingJobRef[0]?.cancel()
                        bufferingJobRef[0] = null
                        isLoading = false
                    }
                }
            }

            override fun onPlayerError(playbackError: PlaybackException) {
                bufferingJobRef[0]?.cancel()
                bufferingJobRef[0] = null
                if (playbackError.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    player.seekToDefaultPosition()
                    player.prepare()
                    player.play()
                    isLoading = !latestHasFirstFrame
                    statusNotice = null
                    return
                }
                val httpCode = findHttpStatusCode(playbackError)
                val hasCustomUa = latestActiveHeaders.keys.any { it.equals("User-Agent", ignoreCase = true) }
                if ((httpCode == 403 || httpCode == 406) && !hasCustomUa && latestActiveUrl.isNotBlank() && latestAltUaUrlKey != latestActiveUrl) {
                    altUaUrlKey = latestActiveUrl
                    isLoading = !latestHasFirstFrame
                    statusNotice = null
                    retryCount++
                    return
                }

                if (isTerminalStreamError(playbackError)) {
                    isLoading = false
                    statusNotice = friendlyStreamErrorMessage(playbackError, latestActiveUrl)
                    return
                }

                // Silent recovery (ZERO popups/frames over active video):
                // Keep buffered frames playing before reconnecting to the SAME server.
                val pos = player.currentPosition.coerceAtLeast(0L)
                val aheadMs = (player.bufferedPosition - pos).coerceAtLeast(0L)
                val nextAttempt = latestLiveReconnectCount + 1
                liveReconnectCount = nextAttempt
                isLoading = !latestHasFirstFrame
                statusNotice = null

                val cooldownMs = if (isRateLimitStreamError(playbackError)) {
                    (3_000L + (nextAttempt - 1).coerceAtMost(3) * 1_500L)
                } else {
                    3_000L
                }

                if (aheadMs <= 500L) {
                    player.stop()
                }
                reconnectJobRef[0]?.cancel()
                reconnectJobRef[0] = coroutineScope.launch {
                    if (aheadMs > 500L) {
                        delay((aheadMs - 500L).coerceAtLeast(1_000L))
                    } else {
                        delay(cooldownMs)
                    }
                    if (latestIsPlayingActive && statusNotice == null && latestActiveUrl.isNotBlank()) {
                        retryCount++
                    }
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (playing) {
                    bufferingJobRef[0]?.cancel()
                    bufferingJobRef[0] = null
                    isLoading = false
                    statusNotice = null
                }
            }
        }

        player.addListener(listener)
        exoPlayer = player

        onDispose {
            bufferingJobRef[0]?.cancel()
            bufferingJobRef[0] = null
            reconnectJobRef[0]?.cancel()
            reconnectJobRef[0] = null
            player.removeListener(listener)
            player.stop()
            player.release()
            exoPlayer = null
        }
    }

    // Load / switch stream cleanly without rebuilding ExoPlayer
    LaunchedEffect(exoPlayer, activeUrl, activeHeaders, retryCount, isEmbedUrl) {
        bufferingJobRef[0]?.cancel()
        bufferingJobRef[0] = null
        reconnectJobRef[0]?.cancel()
        reconnectJobRef[0] = null
        val player = exoPlayer ?: return@LaunchedEffect
        if (isEmbedUrl || activeUrl.isBlank()) {
            player.stop()
            player.clearMediaItems()
            lastLoadedUrl = ""
            hasRenderedFirstFrame = false
            isLoading = false
            return@LaunchedEffect
        }

        val isNewUrl = lastLoadedUrl != activeUrl
        lastLoadedUrl = activeUrl
        if (isNewUrl) {
            hasRenderedFirstFrame = false
            liveReconnectCount = 0
            isLoading = isPlayingActive
        } else {
            isLoading = !hasRenderedFirstFrame && isPlayingActive
        }
        statusNotice = null

        val effectiveUa = resolveStreamUserAgent(
            rawUrl = activeUrl,
            headers = activeHeaders,
            useFallback = altUaUrlKey == activeUrl
        )
        httpDataSourceFactory.setUserAgent(effectiveUa)
        httpDataSourceFactory.setDefaultRequestProperties(buildStreamRequestHeaders(activeHeaders))

        val mediaSource = buildStreamMediaSource(activeUrl, dataSourceFactory, loadErrorPolicy, isLive = isLiveStream)
        if (isNewUrl) {
            player.stop()
            player.clearMediaItems()
        }
        player.setMediaSource(mediaSource)
        player.playWhenReady = isPlayingActive
        if (isPlayingActive) {
            player.prepare()
            player.play()
        } else {
            isLoading = false
        }
    }

    // Pause/stop cleanly when fullscreen overlay hides
    LaunchedEffect(isPlayingActive, exoPlayer) {
        val player = exoPlayer ?: return@LaunchedEffect
        if (!isPlayingActive) {
            bufferingJobRef[0]?.cancel()
            bufferingJobRef[0] = null
            reconnectJobRef[0]?.cancel()
            reconnectJobRef[0] = null
            player.pause()
            player.stop()
            isLoading = false
        } else if (player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0 && !isEmbedUrl) {
            isLoading = !hasRenderedFirstFrame
            player.prepare()
            player.play()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                showControls = !showControls
                if (!showControls) {
                    showAspectPopupMenu = false
                    showChannelsDrawer = false
                }
            }
    ) {
        // Video Render Surface (ExoPlayer or EmbedPlayer)
        if (isEmbedUrl) {
            EmbedPlayer(
                url = activeUrl,
                isPlaying = isPlaying,
                seekForwardTrigger = 0,
                seekBackwardTrigger = 0,
                subtitleLanguage = "Off",
                subtitleTrigger = 0,
                toggleCcMenuTrigger = 0,
                seekToSecondsValue = 0.0,
                seekToSecondsTrigger = 0,
                onVideoStateChanged = { playing, _, _ ->
                    if (playing) isLoading = false
                },
                onToggleControls = { showControls = !showControls },
                onClose = onClose,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = exoPlayer
                        useController = false
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                        setKeepContentOnPlayerReset(true)
                        resizeMode = resizeModeState
                        keepScreenOn = true
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { playerView ->
                    if (playerView.player != exoPlayer) {
                        playerView.player = exoPlayer
                    }
                    playerView.resizeMode = resizeModeState
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Show buffering indicator ONLY before the very first frame arrives
        if (isLoading && !hasRenderedFirstFrame && statusNotice == null && !isEmbedUrl) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(30.dp)
                )
            }
        }

        // Status Toast / Notice at top (Clean, non-intrusive)
        if (statusNotice != null) {
            Surface(
                color = Color(0xCC1A1A1A),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 70.dp)
                    .clickable {
                        statusNotice = null
                        retryCount++
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Retry",
                        tint = Color(0xFFB8B1D0),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = statusNotice ?: "",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // UI Controls Overlay
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(tween(durationMillis = 220)),
            exit = fadeOut(tween(durationMillis = 180)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFF0E0728).copy(alpha = 0.78f),
                                Color.Transparent,
                                Color(0xFF0E0728).copy(alpha = 0.92f)
                            )
                        )
                    )
            ) {
                // Top Bar with Back button & Title & Multi-server switcher
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .tvFocus(CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
                    ) {
                        Text(
                            text = item.title,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (candidateUrls.size > 1) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF29204D).copy(alpha = 0.85f))
                                    .border(1.dp, Color(0xFF8065D8).copy(alpha = 0.85f), RoundedCornerShape(14.dp))
                                    .tvFocus(RoundedCornerShape(14.dp))
                                    .clickable { showServerPicker = true }
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Dns,
                                    contentDescription = "تغيير السيرفر",
                                    tint = Color(0xFF8065D8),
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "السيرفر ${currentServerIndex + 1} من ${candidateUrls.size}",
                                    color = Color(0xFF8065D8),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = { playerPanel = if (playerPanel == "INFO") null else "INFO" },
                            modifier = Modifier.size(42.dp).clip(CircleShape).tvFocus(CircleShape)
                        ) {
                            Icon(Icons.Default.Info, contentDescription = "معلومات", tint = if (playerPanel == "INFO") Color(0xFF75D5F2) else Color.White)
                        }
                        if (!isLiveStream) {
                            IconButton(
                                onClick = { playerPanel = if (playerPanel == "CHAPTERS") null else "CHAPTERS" },
                                modifier = Modifier.size(42.dp).clip(CircleShape).tvFocus(CircleShape)
                            ) {
                                Icon(Icons.Default.List, contentDescription = "الفصول", tint = if (playerPanel == "CHAPTERS") Color(0xFF75D5F2) else Color.White)
                            }
                            IconButton(
                                onClick = { playerPanel = if (playerPanel == "CAST") null else "CAST" },
                                modifier = Modifier.size(42.dp).clip(CircleShape).tvFocus(CircleShape)
                            ) {
                                Icon(Icons.Default.People, contentDescription = "طاقم العمل", tint = if (playerPanel == "CAST") Color(0xFF75D5F2) else Color.White)
                            }
                        }
                        if (candidateUrls.size > 1) {
                            IconButton(
                                onClick = { showServerPicker = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .tvFocus(CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Dns,
                                    contentDescription = "السيرفرات",
                                    tint = Color(0xFF8065D8)
                                )
                            }
                        }

                        // Refresh / Reload Button
                        IconButton(
                            onClick = {
                                retryCount++
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .tvFocus(CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Reload",
                                tint = Color.White
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = playerPanel != null,
                    enter = fadeIn(tween(180)) + slideInHorizontally(initialOffsetX = { -it / 5 }, animationSpec = tween(220)),
                    exit = fadeOut(tween(140)) + slideOutHorizontally(targetOffsetX = { -it / 6 }, animationSpec = tween(160)),
                    modifier = Modifier.align(Alignment.TopStart).padding(start = 22.dp, top = 78.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(min = 240.dp, max = 360.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xF2171033))
                            .border(1.dp, Color(0xFF514477), RoundedCornerShape(16.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = when (playerPanel) {
                                "CHAPTERS" -> "الفصول"
                                "CAST" -> "طاقم العمل"
                                else -> "معلومات المحتوى"
                            },
                            color = Color(0xFF75D5F2),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        when (playerPanel) {
                            "CHAPTERS" -> Text(
                                text = "لا تتوفر بيانات فصول مرتبطة بهذا المصدر.",
                                color = Color(0xFFB8B1D0),
                                fontSize = 12.sp
                            )
                            "CAST" -> Text(
                                text = "لا تتوفر بيانات طاقم العمل لهذا المصدر.",
                                color = Color(0xFFB8B1D0),
                                fontSize = 12.sp
                            )
                            else -> {
                                Text(item.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = listOf(item.category, item.groupName).filter { it.isNotBlank() }.joinToString(" • "),
                                    color = Color(0xFFB8B1D0),
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = if (candidateUrls.size > 1) "مصادر التشغيل: ${candidateUrls.size}" else "مصدر التشغيل الحالي",
                                    color = Color(0xFFB8B1D0),
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                // Center Playback Controls: [ Replay 10 ] [ (II) White Circle ] [ Forward 10 ]
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {},
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Replay 10s
                    IconButton(
                        onClick = {
                            exoPlayer?.let { p ->
                                val target = (p.currentPosition - 10000L).coerceAtLeast(0L)
                                p.seekTo(target)
                            }
                        },
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .tvFocus(CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Replay10,
                            contentDescription = "Replay 10s",
                            tint = Color.White,
                            modifier = Modifier.size(38.dp)
                        )
                    }

                    // Main White Play/Pause Button
                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF29204D).copy(alpha = 0.92f))
                            .tvFocus(CircleShape, focusedBorderColor = Color(0xFF75D5F2))
                            .clickable {
                                exoPlayer?.let { p ->
                                    if (p.isPlaying) p.pause() else p.play()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color(0xFFF5F2FF),
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    // Forward 10s
                    IconButton(
                        onClick = {
                            exoPlayer?.let { p ->
                                val target = p.currentPosition + 10000L
                                p.seekTo(target)
                            }
                        },
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .tvFocus(CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Forward10,
                            contentDescription = "Forward 10s",
                            tint = Color.White,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }

                // Bottom Bar: Progress Bar + Timestamps + Right Action Icons
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {},
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Slim White Slider
                    val maxVal = if (playerDurationMs > 0) playerDurationMs.toFloat() else 100f
                    val currentVal = playerPositionMs.coerceIn(0L, maxVal.toLong()).toFloat()

                    Slider(
                        value = currentVal,
                        onValueChange = { newPos ->
                            playerPositionMs = newPos.toLong()
                        },
                        onValueChangeFinished = {
                            exoPlayer?.seekTo(playerPositionMs)
                        },
                        valueRange = 0f..maxVal,
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFF75D5F2),
                            activeTrackColor = Color(0xFF75D5F2),
                            inactiveTrackColor = Color(0xFFB8B1D0).copy(alpha = 0.30f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Row: [ 02:11  10:58 ]  ...  [ Channels Drawer ] [ CC ] [ Settings ] [ Fullscreen ]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left: Timestamps
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = formatMs(playerPositionMs),
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (playerDurationMs > 0) formatMs(playerDurationMs) else "LIVE",
                                color = if (playerDurationMs > 0) Color.White.copy(alpha = 0.7f) else Color(0xFF4CAF50),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // Right: Action Icons
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Channels Drawer Toggle (shows only channels in the same section)
                            if (sectionChannels.isNotEmpty()) {
                                IconButton(
                                    onClick = { showChannelsDrawer = !showChannelsDrawer },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .tvFocus(CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FormatListBulleted,
                                        contentDescription = "تغيير القنوات",
                                        tint = if (showChannelsDrawer) Color(0xFFB8B1D0) else Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }

                            // CC icon (Subtitles)
                            IconButton(
                                onClick = { /* CC Toggle */ },
                                modifier = Modifier
                                    .size(38.dp)
                                    .tvFocus(CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ClosedCaption,
                                    contentDescription = "Subtitles",
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }

                            // Settings Gear Icon (Aspect Ratio Popup)
                            IconButton(
                                onClick = { showAspectPopupMenu = !showAspectPopupMenu },
                                modifier = Modifier
                                    .size(38.dp)
                                    .tvFocus(CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = "Settings",
                                    tint = if (showAspectPopupMenu) Color(0xFFB8B1D0) else Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }

                            // Fullscreen / Zoom Toggle
                            IconButton(
                                onClick = {
                                    resizeModeState = when (resizeModeState) {
                                        AspectRatioFrameLayout.RESIZE_MODE_FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                        else -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                    }
                                },
                                modifier = Modifier
                                    .size(38.dp)
                                    .tvFocus(CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Fullscreen,
                                    contentDescription = "Fullscreen",
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }
                }

                // Floating Aspect Ratio Menu
                if (showAspectPopupMenu) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(bottom = 65.dp, end = 24.dp)
                            .width(220.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xF212141A))
                            .padding(vertical = 8.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {}
                    ) {
                        Column {
                            val aspectOptions = listOf(
                                AspectRatioFrameLayout.RESIZE_MODE_FIT to "Fit",
                                AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH to "Fit fixed width",
                                AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT to "Fit fixed height",
                                AspectRatioFrameLayout.RESIZE_MODE_FILL to "Fill",
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "Zoom"
                            )

                            aspectOptions.forEach { (mode, label) ->
                                val isSelected = resizeModeState == mode
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            resizeModeState = mode
                                            showAspectPopupMenu = false
                                        }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Start
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Selected",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                    } else {
                                        Spacer(modifier = Modifier.width(28.dp))
                                    }
                                    Text(
                                        text = label,
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Side Channels Quick-Switch Drawer
        AnimatedVisibility(
            visible = showChannelsDrawer,
            enter = slideInHorizontally(initialOffsetX = { it }),
            exit = slideOutHorizontally(targetOffsetX = { it }),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(300.dp)
        ) {
            Surface(
                color = Color(0xF20D1117),
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.groupName.ifBlank { "قنوات القسم" } + " (${sectionChannels.size})",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { showChannelsDrawer = false }) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }

                    OutlinedTextField(
                        value = drawerSearchQuery,
                        onValueChange = { drawerSearchQuery = it },
                        placeholder = { Text("بحث في نفس القسم...", fontSize = 13.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFFB8B1D0),
                            unfocusedBorderColor = Color.Gray
                        )
                    )

                    val filteredChannels = remember(sectionChannels, drawerSearchQuery) {
                        if (drawerSearchQuery.isBlank()) sectionChannels
                        else sectionChannels.filter { it.title.contains(drawerSearchQuery, ignoreCase = true) }
                    }

                    LazyColumn(
                        state = rememberLazyListState(),
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filteredChannels, key = { it.id }) { ch ->
                            val isCurrent = ch.id == item.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isCurrent) Color(0xFF35265F) else Color.Transparent)
                                    .clickable {
                                        showChannelsDrawer = false
                                        onChannelSelected(ch)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isCurrent) Icons.Default.PlayArrow else Icons.Default.Tv,
                                    contentDescription = null,
                                    tint = if (isCurrent) Color(0xFF65C8E8) else Color.Gray,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = ch.title,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Manual Server Switcher Overlay (strictly isolated per channel)
        if (candidateUrls.size > 1) {
            ServerPickerOverlay(
                visible = showServerPicker,
                channelTitle = item.title,
                candidateUrls = candidateUrls,
                candidateHasHeaders = candidates.map { it.headers.isNotEmpty() },
                selectedIndex = currentServerIndex.coerceIn(0, (candidateUrls.size - 1).coerceAtLeast(0)),
                onSelectServer = { idx ->
                    if (idx != currentServerIndex) {
                        statusNotice = null
                        isLoading = true
                        hasRenderedFirstFrame = false
                        liveReconnectCount = 0
                        altUaUrlKey = ""
                        currentServerIndex = idx
                    } else {
                        statusNotice = null
                        isLoading = true
                        retryCount++
                    }
                },
                onDismiss = { showServerPicker = false }
            )
        }
    }
}

private fun formatMs(ms: Long): String {
    val totalSecs = ms / 1000
    val minutes = totalSecs / 60
    val seconds = totalSecs % 60
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}

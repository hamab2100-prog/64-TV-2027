package com.example.ui.components

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.PlaylistItem
import com.example.util.AppDiagnostics
import com.example.ui.theme.tvFocus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(UnstableApi::class)
@Composable
fun LiveMiniPlayer(
    item: PlaylistItem?,
    onExpandFullscreen: () -> Unit,
    isFullscreen: Boolean = false,
    onCloseFullscreen: () -> Unit = {},
    onNextChannel: (() -> Unit)? = null,
    onPreviousChannel: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
    isFavorite: Boolean = false,
    isPlaying: Boolean = true,
    sectionChannels: List<PlaylistItem> = emptyList(),
    sectionTitle: String = "",
    onSelectChannel: ((PlaylistItem) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    var isAppResumed by remember { mutableStateOf(true) }

    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE,
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> {
                    isAppResumed = false
                }
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                    isAppResumed = true
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val effectiveIsPlaying = isPlaying && isAppResumed

    var isLoading by remember { mutableStateOf(true) }
    var hasRenderedFirstFrame by remember { mutableStateOf(false) }
    var isError by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("تعذر تشغيل هذا البث المباشر") }
    var lastLoadedUrl by remember { mutableStateOf("") }

    // Resize modes: 0 = RESIZE_MODE_FILL, 1 = RESIZE_MODE_FIT, 2 = RESIZE_MODE_ZOOM
    var resizeModeIndex by remember { mutableIntStateOf(0) }
    val currentResizeMode = remember(resizeModeIndex) {
        when (resizeModeIndex) {
            0 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            1 -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            2 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            else -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        }
    }

    // Fullscreen Controls Overlay Visibility & Timer
    var areControlsVisible by remember { mutableStateOf(true) }
    var showSectionChannelsDrawer by remember { mutableStateOf(false) }
    var showServerPicker by remember { mutableStateOf(false) }
    var userInteractionTrigger by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(isFullscreen) {
        if (!isFullscreen) {
            showSectionChannelsDrawer = false
            showServerPicker = false
        }
    }

    LaunchedEffect(userInteractionTrigger, isFullscreen, areControlsVisible, showSectionChannelsDrawer, showServerPicker) {
        if (isFullscreen && areControlsVisible && !showSectionChannelsDrawer && !showServerPicker) {
            delay(4000)
            areControlsVisible = false
        }
    }

    // Clock string for fullscreen
    var currentTimeString by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
            currentTimeString = sdf.format(Date())
            delay(15000)
        }
    }

    // Handle Back Button in Fullscreen
    BackHandler(enabled = isFullscreen) {
        when {
            showServerPicker -> showServerPicker = false
            showSectionChannelsDrawer -> showSectionChannelsDrawer = false
            else -> onCloseFullscreen()
        }
    }

    val candidates = remember(item?.url) {
        parseStreamCandidates(item?.url.orEmpty())
    }
    val candidateUrls = remember(candidates) { candidates.map { it.url } }

    var currentServerIndex by remember { mutableIntStateOf(0) }
    var autoRetryCount by remember { mutableIntStateOf(0) }
    var retryTrigger by remember { mutableIntStateOf(0) }
    var altUaUrlKey by remember { mutableStateOf("") }
    var lastReportedPlayerErrorKey by remember { mutableStateOf("") }

    LaunchedEffect(item?.url) {
        currentServerIndex = 0
        autoRetryCount = 0
        altUaUrlKey = ""
        lastReportedPlayerErrorKey = ""
        isError = false
        errorMessage = "تعذر تشغيل هذا البث المباشر"
    }

    val activeCandidate = remember(candidates, currentServerIndex) {
        if (candidates.isNotEmpty()) {
            candidates[currentServerIndex.coerceIn(0, candidates.size - 1)]
        } else null
    }

    val rawUrl = activeCandidate?.url.orEmpty()
    val activeHeaders = activeCandidate?.headers ?: emptyMap()

    val isEmbed = remember(rawUrl) {
        rawUrl.contains("flixer") || rawUrl.contains("vidsrc") || rawUrl.contains("embed") || rawUrl.contains("multiembed") ||
                rawUrl.contains("2embed") || rawUrl.contains("moviesapi") || rawUrl.contains("vidlink") ||
                rawUrl.contains("videasy") || rawUrl.contains("nontongo") || rawUrl.contains("smashystream") ||
                rawUrl.contains("vidapi")
    }

    val latestCandidateUrls by rememberUpdatedState(candidateUrls)
    val latestServerIndex by rememberUpdatedState(currentServerIndex)
    val latestAutoRetryCount by rememberUpdatedState(autoRetryCount)
    val latestEffectiveIsPlaying by rememberUpdatedState(effectiveIsPlaying)
    val latestRawUrl by rememberUpdatedState(rawUrl)
    val latestActiveHeaders by rememberUpdatedState(activeHeaders)
    val latestAltUaUrlKey by rememberUpdatedState(altUaUrlKey)
    val coroutineScope = rememberCoroutineScope()
    val retryJobRef = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    val bufferingJobRef = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }

    Box(
        modifier = modifier
            .clip(if (isFullscreen) RoundedCornerShape(0.dp) else RoundedCornerShape(14.dp))
            .background(Color.Black)
            .then(
                if (!isFullscreen) Modifier.border(1.dp, Color(0xFF1C2D5F), RoundedCornerShape(14.dp))
                else Modifier
            )
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) {
                if (isFullscreen) {
                    areControlsVisible = !areControlsVisible
                    userInteractionTrigger = System.currentTimeMillis()
                } else {
                    onExpandFullscreen()
                }
            }
    ) {
        if (item == null || rawUrl.isBlank()) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Tv,
                    contentDescription = null,
                    tint = Color.Gray,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "حدد قناة للبدء بالمعاينة المباشرة",
                    color = Color.Gray,
                    fontSize = 13.sp
                )
            }
        } else if (isEmbed) {
            EmbedPlayer(
                url = rawUrl,
                isPlaying = effectiveIsPlaying,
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
                onToggleControls = {
                    if (isFullscreen) {
                        areControlsVisible = !areControlsVisible
                        userInteractionTrigger = System.currentTimeMillis()
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            var exoPlayer by remember { mutableStateOf<ExoPlayer?>(null) }
            val httpDataSourceFactory = remember {
                DefaultHttpDataSource.Factory()
                    .setAllowCrossProtocolRedirects(true)
                    .setUserAgent(CHROME_STREAM_USER_AGENT)
                    .setConnectTimeoutMs(15_000)
                    .setReadTimeoutMs(20_000)
            }
            val dataSourceFactory = remember(httpDataSourceFactory) {
                DefaultDataSource.Factory(context, httpDataSourceFactory)
            }
            val loadErrorPolicy = remember { LiveStreamLoadErrorHandlingPolicy(5) }
            val latestHasFirstFrame by rememberUpdatedState(hasRenderedFirstFrame)
            val isLiveStream = remember(item?.category) { item?.category?.equals("LIVE", ignoreCase = true) ?: true }
            val latestIsLiveStream by rememberUpdatedState(isLiveStream)

            // Create ONE reusable ExoPlayer instance for fast, gapless channel switching
            DisposableEffect(Unit) {
                val loadControl = createLiveLoadControl()
                val renderersFactory = createLiveRenderersFactory(context)
                val trackSelector = createLiveTrackSelector(context)

                val audioAttributes = androidx.media3.common.AudioAttributes.Builder()
                    .setUsage(androidx.media3.common.C.USAGE_MEDIA)
                    .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build()

                val player = ExoPlayer.Builder(context, renderersFactory)
                    .setTrackSelector(trackSelector)
                    .setAudioAttributes(audioAttributes, true)
                    .setHandleAudioBecomingNoisy(true)
                    .setLoadControl(loadControl)
                    .build()

                val listener = object : Player.Listener {
                    override fun onRenderedFirstFrame() {
                        bufferingJobRef[0]?.cancel()
                        bufferingJobRef[0] = null
                        hasRenderedFirstFrame = true
                        isLoading = false
                        isError = false
                        autoRetryCount = 0
                    }

                    override fun onIsPlayingChanged(playing: Boolean) {
                        if (playing) {
                            bufferingJobRef[0]?.cancel()
                            bufferingJobRef[0] = null
                            isLoading = false
                            isError = false
                        }
                    }

                    override fun onPlaybackStateChanged(state: Int) {
                        when (state) {
                            Player.STATE_READY -> {
                                bufferingJobRef[0]?.cancel()
                                bufferingJobRef[0] = null
                                isLoading = false
                                isError = false
                                autoRetryCount = 0
                            }
                            Player.STATE_BUFFERING -> {
                                if (!latestEffectiveIsPlaying || isError || latestHasFirstFrame) {
                                    isLoading = false
                                    return
                                }
                                isLoading = true
                            }
                            Player.STATE_ENDED -> {
                                bufferingJobRef[0]?.cancel()
                                bufferingJobRef[0] = null
                                isLoading = false
                                // Extend timeline seamlessly strictly for LIVE streams
                                if (latestIsLiveStream && latestEffectiveIsPlaying && latestRawUrl.isNotBlank()) {
                                    val aheadQueued = (player.mediaItemCount - 1 - player.currentMediaItemIndex).coerceAtLeast(0)
                                    if (aheadQueued > 0) {
                                        player.seekToNextMediaItem()
                                        player.play()
                                    } else {
                                        retryJobRef[0]?.cancel()
                                        retryJobRef[0] = coroutineScope.launch {
                                            delay(120)
                                            if (latestIsLiveStream && latestEffectiveIsPlaying && !isError && latestRawUrl.isNotBlank()) {
                                                retryTrigger++
                                            }
                                        }
                                    }
                                }
                            }
                            Player.STATE_IDLE -> {
                                bufferingJobRef[0]?.cancel()
                                bufferingJobRef[0] = null
                                isLoading = false
                            }
                        }
                    }

                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        bufferingJobRef[0]?.cancel()
                        bufferingJobRef[0] = null
                        if (error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                            isLoading = !latestHasFirstFrame
                            isError = false
                            player.seekToDefaultPosition()
                            player.prepare()
                            player.playWhenReady = latestEffectiveIsPlaying
                            return
                        }

                        val httpCode = findHttpStatusCode(error)
                        val diagnosticKey = "${latestRawUrl.hashCode()}:${error.errorCode}:${httpCode ?: 0}"
                        if (diagnosticKey != lastReportedPlayerErrorKey) {
                            lastReportedPlayerErrorKey = diagnosticKey
                            AppDiagnostics.report(
                                eventType = "network_error",
                                severity = if (isTerminalStreamError(error)) "error" else "warning",
                                screen = "LivePlayer",
                                message = "Playback failure code=${error.errorCode} name=${error.errorCodeName} http=${httpCode ?: 0} format=${streamFormatLabel(latestRawUrl)} candidate=${latestServerIndex + 1}/${latestCandidateUrls.size} headerNames=${latestActiveHeaders.keys.joinToString(",").take(240)} urlLength=${latestRawUrl.length}",
                                throwable = error
                            )
                        }
                        val hasCustomUa = latestActiveHeaders.keys.any { it.equals("User-Agent", ignoreCase = true) }
                        if ((httpCode == 403 || httpCode == 406) && !hasCustomUa && latestRawUrl.isNotBlank() && latestAltUaUrlKey != latestRawUrl) {
                            altUaUrlKey = latestRawUrl
                            isLoading = !latestHasFirstFrame
                            isError = false
                            retryTrigger++
                            return
                        }

                        if (isTerminalStreamError(error)) {
                            errorMessage = friendlyStreamErrorMessage(error, latestRawUrl)
                            isLoading = false
                            isError = true
                            return
                        }

                        // Silent recovery (ZERO popups/frames over the video):
                        // If buffered frames remain, let them keep playing seamlessly before reconnecting.
                        val pos = player.currentPosition.coerceAtLeast(0L)
                        val aheadMs = (player.bufferedPosition - pos).coerceAtLeast(0L)
                        val nextAttempt = latestAutoRetryCount + 1
                        autoRetryCount = nextAttempt
                        isError = false
                        isLoading = !latestHasFirstFrame

                        val cooldownMs = if (isRateLimitStreamError(error)) {
                            (3_000L + (nextAttempt - 1).coerceAtMost(3) * 1_500L)
                        } else {
                            3_000L
                        }

                        if (aheadMs <= 500L) {
                            player.stop()
                        }
                        retryJobRef[0]?.cancel()
                        retryJobRef[0] = coroutineScope.launch {
                            if (aheadMs > 500L) {
                                delay((aheadMs - 500L).coerceAtLeast(1_000L))
                            } else {
                                delay(cooldownMs)
                            }
                            if (latestEffectiveIsPlaying && !isError && latestRawUrl.isNotBlank()) {
                                retryTrigger++
                            }
                        }
                    }
                }

                player.addListener(listener)
                exoPlayer = player

                onDispose {
                    bufferingJobRef[0]?.cancel()
                    bufferingJobRef[0] = null
                    retryJobRef[0]?.cancel()
                    retryJobRef[0] = null
                    player.removeListener(listener)
                    player.stop()
                    player.release()
                    exoPlayer = null
                }
            }

            // Safety net: ensure spinner can never remain stuck over a playing/ready stream
            LaunchedEffect(exoPlayer) {
                val player = exoPlayer ?: return@LaunchedEffect
                while (true) {
                    if (isLoading && (player.isPlaying || player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_ENDED || isError || !latestEffectiveIsPlaying)) {
                        bufferingJobRef[0]?.cancel()
                        bufferingJobRef[0] = null
                        isLoading = false
                    }
                    delay(450)
                }
            }

            // Seamless Timeline Extender (1s check):
            // 1) Automatically removes finished segments so only fresh media stays queued.
            // 2) When <= 5 seconds remain in the active segment, appends the next segment to extend the timeline seamlessly.
            // 3) Quietly recovers only if the stream truly stalls with zero buffered video left.
            LaunchedEffect(exoPlayer, rawUrl, effectiveIsPlaying) {
                val player = exoPlayer ?: return@LaunchedEffect
                if (!effectiveIsPlaying || rawUrl.isBlank()) return@LaunchedEffect
                var lastPositionMs = -1L
                var stalledChecks = 0
                while (true) {
                    delay(1_000)
                    if (!latestEffectiveIsPlaying || isError) {
                        stalledChecks = 0
                        continue
                    }

                    // Discard already-finished items automatically
                    while (player.currentMediaItemIndex > 0) {
                        player.removeMediaItem(0)
                    }

                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val dur = player.duration
                    val aheadMs = (player.bufferedPosition - pos).coerceAtLeast(0L)
                    val queuedAhead = (player.mediaItemCount - 1 - player.currentMediaItemIndex).coerceAtLeast(0)

                    // Pre-append the next segment strictly for LIVE streams
                    if (isLiveStream && dur > 1_000L && dur != androidx.media3.common.C.TIME_UNSET) {
                        val remainingMs = dur - pos
                        val leadThresholdMs = minOf(10_000L, dur / 2)
                        if (remainingMs in 0..leadThresholdMs && queuedAhead == 0 && retryJobRef[0]?.isActive != true) {
                            val nextSource = buildStreamMediaSource(rawUrl, dataSourceFactory, loadErrorPolicy, isLive = true)
                            player.addMediaSource(nextSource)
                        }
                    }

                    if (retryJobRef[0]?.isActive == true) {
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
                                    if (latestEffectiveIsPlaying && !isError && latestRawUrl == rawUrl) {
                                        retryTrigger++
                                    }
                                }
                            }
                        }
                        Player.STATE_READY -> {
                            if (pos == lastPositionMs && aheadMs < 500L && !player.isPlaying) {
                                stalledChecks++
                                if (stalledChecks >= 10) {
                                    stalledChecks = 0
                                    player.stop()
                                    delay(600)
                                    if (latestEffectiveIsPlaying && !isError && latestRawUrl == rawUrl) {
                                        retryTrigger++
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
                                    if (latestEffectiveIsPlaying && !isError && latestRawUrl == rawUrl) {
                                        retryTrigger++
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

            // Switch stream cleanly whenever channel URL or retry changes
            LaunchedEffect(exoPlayer, rawUrl, retryTrigger) {
                bufferingJobRef[0]?.cancel()
                bufferingJobRef[0] = null
                retryJobRef[0]?.cancel()
                retryJobRef[0] = null
                val player = exoPlayer ?: return@LaunchedEffect
                if (rawUrl.isBlank()) {
                    player.stop()
                    player.clearMediaItems()
                    lastLoadedUrl = ""
                    hasRenderedFirstFrame = false
                    isLoading = false
                    isError = false
                    return@LaunchedEffect
                }
                val isNewUrl = lastLoadedUrl != rawUrl
                lastLoadedUrl = rawUrl
                if (isNewUrl) {
                    hasRenderedFirstFrame = false
                    isLoading = effectiveIsPlaying
                } else {
                    // Silent same-server reconnect: never flash a spinner or black screen over video
                    isLoading = !hasRenderedFirstFrame && effectiveIsPlaying
                }
                isError = false

                val effectiveUa = resolveStreamUserAgent(
                    rawUrl = rawUrl,
                    headers = activeHeaders,
                    useFallback = altUaUrlKey == rawUrl
                )
                httpDataSourceFactory.setUserAgent(effectiveUa)
                httpDataSourceFactory.setDefaultRequestProperties(buildStreamRequestHeaders(activeHeaders))

                val mediaSource = buildStreamMediaSource(rawUrl, dataSourceFactory, loadErrorPolicy, isLive = isLiveStream)
                if (isNewUrl) {
                    player.stop()
                    player.clearMediaItems()
                }
                player.setMediaSource(mediaSource)
                player.playWhenReady = effectiveIsPlaying
                player.volume = if (effectiveIsPlaying) 1f else 0f
                if (effectiveIsPlaying) {
                    player.prepare()
                } else {
                    isLoading = false
                }
            }

            // React immediately to play/pause state changes and release connection when inactive
            LaunchedEffect(effectiveIsPlaying, exoPlayer) {
                exoPlayer?.let { player ->
                    player.playWhenReady = effectiveIsPlaying
                    player.volume = if (effectiveIsPlaying) 1f else 0f
                    if (effectiveIsPlaying) {
                        if (player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0) {
                            isLoading = !hasRenderedFirstFrame
                            player.prepare()
                        }
                        player.play()
                    } else {
                        bufferingJobRef[0]?.cancel()
                        bufferingJobRef[0] = null
                        retryJobRef[0]?.cancel()
                        retryJobRef[0] = null
                        player.pause()
                        player.stop()
                        isLoading = false
                    }
                }
            }

            if (exoPlayer != null) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            keepScreenOn = true
                            setShutterBackgroundColor(android.graphics.Color.BLACK)
                            setKeepContentOnPlayerReset(true)
                            resizeMode = currentResizeMode
                            player = exoPlayer
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    update = { playerView ->
                        if (playerView.player != exoPlayer) {
                            playerView.player = exoPlayer
                        }
                        playerView.resizeMode = currentResizeMode
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Show spinner ONLY before the very first frame arrives (never interrupt active video)
        if (isLoading && !hasRenderedFirstFrame && !isError && item != null && rawUrl.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.48f))
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = Color(0xFFFFD700),
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.8.dp
                    )
                }
            }
        }

        // Error overlay (shown only for terminal errors like 401/403/404)
        if (isError && item != null && rawUrl.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "خطأ في البث",
                        tint = Color(0xFFFF4444),
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = errorMessage,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.Button(
                            onClick = {
                                isError = false
                                isLoading = true
                                autoRetryCount = 0
                                retryTrigger++
                            },
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF2563EB)
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "إعادة المحاولة",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "إعادة المحاولة",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (candidateUrls.size > 1) {
                            androidx.compose.material3.Button(
                                onClick = {
                                    userInteractionTrigger = System.currentTimeMillis()
                                    showServerPicker = true
                                },
                                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF1E2D42)
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .border(1.dp, Color(0xFFFFD700), RoundedCornerShape(10.dp))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Dns,
                                    contentDescription = "تغيير السيرفر",
                                    tint = Color(0xFFFFD700),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "تغيير السيرفر (${candidateUrls.size})",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // ==========================================
        // MINI PLAYER OVERLAY (When NOT Fullscreen)
        // ==========================================
        if (!isFullscreen) {
            // Live badge on top left
            Box(
                modifier = Modifier
                    .padding(8.dp)
                    .align(Alignment.TopStart)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFFDC2626))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "🔴 LIVE",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Expand to Fullscreen button on top right
            Box(
                modifier = Modifier
                    .padding(8.dp)
                    .align(Alignment.TopEnd)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.75f))
                    .border(1.dp, Color(0xFFFFD700).copy(alpha = 0.8f), RoundedCornerShape(50))
                    .tvFocus(shape = RoundedCornerShape(50), scaleFactor = 1.15f)
                    .clickable { onExpandFullscreen() }
                    .padding(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Fullscreen,
                    contentDescription = "تكبير ملء الشاشة",
                    tint = Color(0xFFFFD700),
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // ==========================================
        // MODERN FULLSCREEN CINEMATIC CONTROLS OVERLAY
        // ==========================================
        if (isFullscreen) {
            AnimatedVisibility(
                visible = areControlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.75f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.85f)
                                )
                            )
                        )
                ) {
                    // TOP BAR
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .align(Alignment.TopCenter),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Left: Back button + Channel info
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            IconButton(
                                onClick = { onCloseFullscreen() },
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.6f))
                                    .border(1.5.dp, Color(0xFFFFD700), CircleShape)
                                    .tvFocus(shape = CircleShape, scaleFactor = 1.15f)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "تصغير والرجوع",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            if (item != null) {
                                if (item.logoUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(item.logoUrl)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = item.title,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(6.dp)),
                                        contentScale = ContentScale.Fit
                                    )
                                }

                                Column {
                                    Text(
                                        text = item.title,
                                        color = Color.White,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.groupName.ifBlank { "Live TV Stream" },
                                        color = Color(0xFFFFD700),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }

                        // Right: Live badge + Time
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFFDC2626))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "🔴 LIVE HD",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Text(
                                text = currentTimeString,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // BOTTOM BAR CONTROLS
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 16.dp)
                            .align(Alignment.BottomCenter),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Channel Switchers (Previous / Next)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (onPreviousChannel != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(Color(0xFF1E2D42).copy(alpha = 0.85f))
                                        .border(1.dp, Color(0xFF3B82F6), RoundedCornerShape(20.dp))
                                        .tvFocus(shape = RoundedCornerShape(20.dp), scaleFactor = 1.12f)
                                        .clickable {
                                            userInteractionTrigger = System.currentTimeMillis()
                                            onPreviousChannel()
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Icon(Icons.Default.SkipPrevious, contentDescription = "السابق", tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("السابقة", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            if (onNextChannel != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(Color(0xFF1E2D42).copy(alpha = 0.85f))
                                        .border(1.dp, Color(0xFF3B82F6), RoundedCornerShape(20.dp))
                                        .tvFocus(shape = RoundedCornerShape(20.dp), scaleFactor = 1.12f)
                                        .clickable {
                                            userInteractionTrigger = System.currentTimeMillis()
                                            onNextChannel()
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text("التالية", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(Icons.Default.SkipNext, contentDescription = "التالي", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }

                            if (onSelectChannel != null && sectionChannels.isNotEmpty()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(
                                            if (showSectionChannelsDrawer) Color(0xFF2563EB)
                                            else Color(0xFF1E2D42).copy(alpha = 0.9f)
                                        )
                                        .border(
                                            1.dp,
                                            if (showSectionChannelsDrawer) Color(0xFFFFD700) else Color(0xFF60A5FA),
                                            RoundedCornerShape(20.dp)
                                        )
                                        .tvFocus(shape = RoundedCornerShape(20.dp), scaleFactor = 1.12f)
                                        .clickable {
                                            userInteractionTrigger = System.currentTimeMillis()
                                            showSectionChannelsDrawer = !showSectionChannelsDrawer
                                        }
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FormatListBulleted,
                                        contentDescription = "تغيير القنوات",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "القنوات (${sectionChannels.size})",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            if (candidateUrls.size > 1) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(
                                            if (showServerPicker) Color(0xFF854D0E)
                                            else Color(0xFF1E2D42).copy(alpha = 0.9f)
                                        )
                                        .border(
                                            1.dp,
                                            Color(0xFFFFD700),
                                            RoundedCornerShape(20.dp)
                                        )
                                        .tvFocus(shape = RoundedCornerShape(20.dp), scaleFactor = 1.12f)
                                        .clickable {
                                            userInteractionTrigger = System.currentTimeMillis()
                                            showServerPicker = true
                                        }
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Dns,
                                        contentDescription = "تغيير السيرفر",
                                        tint = Color(0xFFFFD700),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "سيرفر ${currentServerIndex + 1}/${candidateUrls.size}",
                                        color = Color(0xFFFFD700),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        // Right: Aspect ratio & Favorite & Minimize button
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Aspect Ratio switcher
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color(0xFF1E2D42).copy(alpha = 0.85f))
                                    .border(1.dp, Color(0xFFFFD700).copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                                    .tvFocus(shape = RoundedCornerShape(18.dp), scaleFactor = 1.10f)
                                    .clickable {
                                        userInteractionTrigger = System.currentTimeMillis()
                                        resizeModeIndex = (resizeModeIndex + 1) % 3
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                val ratioLabel = when (resizeModeIndex) {
                                    0 -> "ملء كامل"
                                    1 -> "تناسب"
                                    2 -> "تكبير"
                                    else -> "تلقائي"
                                }
                                Text(ratioLabel, color = Color(0xFFFFD700), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }

                            // Favorite button
                            if (onToggleFavorite != null) {
                                IconButton(
                                    onClick = {
                                        userInteractionTrigger = System.currentTimeMillis()
                                        onToggleFavorite()
                                    },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF1E2D42).copy(alpha = 0.85f))
                                        .tvFocus(shape = CircleShape, scaleFactor = 1.15f)
                                ) {
                                    Icon(
                                        imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        contentDescription = "المفضلة",
                                        tint = if (isFavorite) Color(0xFFFF2A4B) else Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            // Minimize button
                            IconButton(
                                onClick = { onCloseFullscreen() },
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF1E2D42).copy(alpha = 0.85f))
                                    .border(1.dp, Color(0xFFFFD700), CircleShape)
                                    .tvFocus(shape = CircleShape, scaleFactor = 1.15f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FullscreenExit,
                                    contentDescription = "تصغير",
                                    tint = Color(0xFFFFD700),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Dismiss backdrop when section channels drawer is open
            if (showSectionChannelsDrawer) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.35f))
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() }
                        ) {
                            showSectionChannelsDrawer = false
                        }
                )
            }

            // Slide-in drawer showing ONLY channels in the same section
            AnimatedVisibility(
                visible = showSectionChannelsDrawer,
                enter = slideInHorizontally(initialOffsetX = { it }),
                exit = slideOutHorizontally(targetOffsetX = { it }),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .widthIn(min = 260.dp, max = 330.dp)
            ) {
                val listState = rememberLazyListState()
                val activeIndex = remember(sectionChannels, item?.id) {
                    sectionChannels.indexOfFirst { it.id == item?.id }
                }

                LaunchedEffect(showSectionChannelsDrawer, activeIndex) {
                    if (showSectionChannelsDrawer && activeIndex >= 0) {
                        listState.scrollToItem(activeIndex.coerceAtLeast(0))
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xF50B1324))
                        .border(1.dp, Color(0xFF1E3A5F))
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() }
                        ) {}
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = sectionTitle.ifBlank { item?.groupName.orEmpty().ifBlank { "قنوات القسم" } },
                                color = Color(0xFFFFD700),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${sectionChannels.size} قناة في نفس القسم",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp
                            )
                        }
                        IconButton(
                            onClick = { showSectionChannelsDrawer = false },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .tvFocus(shape = CircleShape, scaleFactor = 1.1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "إغلاق قائمة القنوات",
                                tint = Color.White
                            )
                        }
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(sectionChannels, key = { idx, ch -> "${ch.id}_$idx" }) { idx, ch ->
                            val isCurrent = ch.id == item?.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isCurrent) Color(0xFF1E3A8A) else Color(0xFF132036))
                                    .border(
                                        width = if (isCurrent) 1.5.dp else 1.dp,
                                        color = if (isCurrent) Color(0xFFFFD700) else Color(0xFF1F304D),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .tvFocus(shape = RoundedCornerShape(10.dp), scaleFactor = 1.03f)
                                    .clickable {
                                        userInteractionTrigger = System.currentTimeMillis()
                                        onSelectChannel?.invoke(ch)
                                        showSectionChannelsDrawer = false
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    color = if (isCurrent) Color(0xFFFFD700) else Color(0xFF64748B),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(24.dp)
                                )
                                if (ch.logoUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(ch.logoUrl)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = ch.title,
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(6.dp)),
                                        contentScale = ContentScale.Fit
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (isCurrent) Icons.Default.PlayArrow else Icons.Default.Tv,
                                        contentDescription = null,
                                        tint = if (isCurrent) Color(0xFFFFD700) else Color(0xFF94A3B8),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Text(
                                    text = ch.title,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isCurrent) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "يعمل الآن",
                                        tint = Color(0xFFFFD700),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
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
                channelTitle = item?.title.orEmpty(),
                candidateUrls = candidateUrls,
                candidateHasHeaders = candidates.map { it.headers.isNotEmpty() },
                selectedIndex = currentServerIndex.coerceIn(0, (candidateUrls.size - 1).coerceAtLeast(0)),
                onSelectServer = { idx ->
                    if (idx != currentServerIndex) {
                        isError = false
                        isLoading = true
                        hasRenderedFirstFrame = false
                        autoRetryCount = 0
                        altUaUrlKey = ""
                        currentServerIndex = idx
                    } else {
                        isError = false
                        isLoading = true
                        retryTrigger++
                    }
                },
                onDismiss = { showServerPicker = false }
            )
        }
    }
}

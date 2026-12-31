package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.data.PlaylistItem
import kotlinx.coroutines.delay

private val CinematicAccent = Color(0xFFB9A6FF)
private val CinematicPanel = Color(0xE8171530)

@OptIn(UnstableApi::class)
@Composable
fun CloudStreamNativePlayer(
    item: PlaylistItem,
    playlist: List<PlaylistItem> = listOf(item),
    onChannelSelected: (PlaylistItem) -> Unit = {},
    compact: Boolean = false,
    previewOnly: Boolean = false,
    onExpand: () -> Unit = {},
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val playerFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { playerFocusRequester.requestFocus() } }
    val lifecycleOwner = LocalLifecycleOwner.current
    val candidates = remember(item.url) { parseStreamCandidates(item.url) }
    var candidateIndex by remember(item.url) { mutableStateOf(0) }
    val candidate = candidates.getOrNull(candidateIndex)
    var playing by remember(item.url) { mutableStateOf(false) }
    var buffering by remember(item.url) { mutableStateOf(true) }
    var controlsVisible by remember(item.url) { mutableStateOf(true) }
    var infoVisible by remember(item.url) { mutableStateOf(false) }
    var errorText by remember(item.url, candidateIndex) { mutableStateOf<String?>(null) }
    var duration by remember(item.url) { mutableLongStateOf(0L) }
    var position by remember(item.url) { mutableLongStateOf(0L) }

    val player = remember(item.url, candidateIndex) {
        candidate?.let { source ->
            val userAgent = resolveStreamUserAgent(source.url, source.headers, false)
            val requestHeaders = buildStreamRequestHeaders(source.headers)
            val httpFactory = DefaultHttpDataSource.Factory()
                .setUserAgent(userAgent)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(12_000)
                .setReadTimeoutMs(15_000)
                .setDefaultRequestProperties(requestHeaders)
            val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)
            ExoPlayer.Builder(context, createLiveRenderersFactory(context))
                .setTrackSelector(createLiveTrackSelector(context))
                .setLoadControl(createLiveLoadControl())
                .setMediaSourceFactory(
                    DefaultMediaSourceFactory(dataSourceFactory)
                        .setLoadErrorHandlingPolicy(LiveStreamLoadErrorHandlingPolicy(2))
                )
                .build()
                .apply {
                    val mediaSource = buildStreamMediaSource(
                        rawUrl = source.url,
                        dataSourceFactory = dataSourceFactory,
                        errorPolicy = LiveStreamLoadErrorHandlingPolicy(2),
                        isLive = true
                    )
                    setMediaSource(mediaSource)
                    prepare()
                    playWhenReady = true
                }
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onPlaybackStateChanged(state: Int) { buffering = state == Player.STATE_BUFFERING }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                buffering = false
                controlsVisible = true
                errorText = friendlyStreamErrorMessage(error, candidate?.url.orEmpty())
            }
        }
        player?.addListener(listener)
        onDispose {
            player?.removeListener(listener)
            player?.release()
        }
    }

    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> player?.pause()
                Lifecycle.Event.ON_RESUME -> if (playing) player?.play()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(player) {
        while (player != null) {
            position = player.currentPosition.coerceAtLeast(0L)
            duration = player.duration.takeIf { it > 0L } ?: 0L
            delay(500)
        }
    }

    LaunchedEffect(controlsVisible, playing, infoVisible) {
        if (controlsVisible && playing && !infoVisible) {
            delay(4_000)
            controlsVisible = false
        }
    }

    BackHandler(enabled = !previewOnly) {
        if (infoVisible) infoVisible = false
        else if (!controlsVisible) controlsVisible = true
        else onClose()
    }

    val keyModifier = if (previewOnly) Modifier else Modifier.focusRequester(playerFocusRequester).focusable().onPreviewKeyEvent { event ->
        if (event.type == KeyEventType.KeyDown) {
            when (event.key) {
                Key.DirectionCenter, Key.Enter -> {
                    if (!controlsVisible) controlsVisible = true
                    else if (playing) player?.pause() else player?.play()
                    true
                }
                Key.DirectionLeft -> { controlsVisible = true; player?.seekBack(); true }
                Key.DirectionRight -> {
                    controlsVisible = true
                    if (errorText != null && candidateIndex < candidates.lastIndex) {
                        candidateIndex++
                        errorText = null
                    } else player?.seekForward()
                    true
                }
                Key.DirectionUp, Key.DirectionDown -> { controlsVisible = true; true }
                Key.Back, Key.Escape -> { onClose(); true }
                else -> false
            }
        } else false
    }

    Box(
        modifier = keyModifier.fillMaxSize().background(Color(0xFF080713))
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = { it.player = player }
        )

        if (!previewOnly) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.62f),
                        0.24f to Color.Transparent,
                        0.70f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.82f)
                    )
                )
            )
        }

        AnimatedVisibility(
            visible = !previewOnly && controlsVisible,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(220)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.align(Alignment.TopStart).fillMaxWidth().padding(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (compact) {
                        IconButton(onClick = onExpand, modifier = Modifier.clip(CircleShape).background(CinematicPanel)) {
                            Icon(Icons.Default.Fullscreen, contentDescription = "ملء الشاشة", tint = Color.White)
                        }
                    } else {
                        IconButton(onClick = onClose, modifier = Modifier.clip(CircleShape).background(CinematicPanel)) {
                            Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = Color.White)
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(item.title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text(item.groupName, color = Color(0xFFBDB7D1), fontSize = 12.sp)
                    }
                    Surface(color = CinematicPanel, shape = RoundedCornerShape(50)) {
                        Text(
                            text = candidate?.let { streamFormatLabel(it.url) } ?: "NO SOURCE",
                            color = CinematicAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                    IconButton(onClick = { infoVisible = !infoVisible }) {
                        Icon(Icons.Default.Info, contentDescription = "معلومات المصدر", tint = Color.White)
                    }
                }

                if (buffering) {
                    CircularProgressIndicator(
                        color = CinematicAccent,
                        modifier = Modifier.align(Alignment.Center).size(42.dp),
                        strokeWidth = 3.dp
                    )
                }

                errorText?.let { message ->
                    Surface(
                        color = Color(0xE8171530),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.align(Alignment.Center).padding(28.dp)
                    ) {
                        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("تعذر تشغيل المصدر", color = Color.White, fontWeight = FontWeight.Bold)
                            Text(message, color = Color(0xFFD8D2E8), fontSize = 13.sp)
                            if (candidateIndex < candidates.lastIndex) {
                                Text(
                                    "اضغط يمين للانتقال إلى المصدر التالي",
                                    color = CinematicAccent,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = infoVisible,
                    enter = fadeIn(tween(160)),
                    exit = fadeOut(tween(140)),
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 88.dp, end = 24.dp)
                ) {
                    Surface(color = CinematicPanel, shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text("بيانات التشغيل", color = CinematicAccent, fontWeight = FontWeight.Bold)
                            Text("المصدر: ${candidate?.let { streamHostLabel(it.url) }.orEmpty()}", color = Color.White, fontSize = 12.sp)
                            Text("التنسيق: ${candidate?.let { streamFormatLabel(it.url) }.orEmpty()}", color = Color.White, fontSize = 12.sp)
                            Text("الترويسات: ${candidate?.headers?.keys?.joinToString().orEmpty().ifBlank { "لا توجد" }}", color = Color.White, fontSize = 12.sp)
                            Text("المصادر البديلة: ${candidates.size}", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }

                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(30.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            val previous = playlist.indexOfFirst { it.id == item.id } - 1
                            if (previous >= 0) onChannelSelected(playlist[previous])
                        },
                        modifier = Modifier.size(58.dp).clip(CircleShape).background(CinematicPanel)
                    ) { Icon(Icons.Default.SkipPrevious, contentDescription = "السابق", tint = Color.White) }

                    IconButton(
                        onClick = { if (playing) player?.pause() else player?.play() },
                        modifier = Modifier.size(82.dp).clip(CircleShape).background(CinematicAccent)
                    ) {
                        Icon(
                            if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (playing) "إيقاف مؤقت" else "تشغيل",
                            tint = Color(0xFF17132A),
                            modifier = Modifier.size(42.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            val next = playlist.indexOfFirst { it.id == item.id } + 1
                            if (next in playlist.indices) onChannelSelected(playlist[next])
                            else if (candidateIndex < candidates.lastIndex) {
                                candidateIndex++
                                errorText = null
                            }
                        },
                        modifier = Modifier.size(58.dp).clip(CircleShape).background(CinematicPanel)
                    ) { Icon(Icons.Default.SkipNext, contentDescription = "التالي", tint = Color.White) }
                }

                Column(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 28.dp, vertical = 22.dp)
                ) {
                    if (duration > 0L) {
                        Slider(
                            value = position.coerceIn(0L, duration).toFloat(),
                            onValueChange = { player?.seekTo(it.toLong()) },
                            valueRange = 0f..duration.toFloat()
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (duration > 0L) "${position / 60_000}:${(position / 1_000 % 60).toString().padStart(2, '0')}" else "LIVE",
                            color = Color.White,
                            fontSize = 12.sp
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = if (candidateIndex + 1 < candidates.size) "المصدر ${candidateIndex + 1} / ${candidates.size}" else "64 TV",
                            color = Color(0xFFBDB7D1),
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

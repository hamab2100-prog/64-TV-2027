package com.sixtyfourtv.cloudstream.lab

import android.net.Uri
import android.util.Log
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.TrackSelectionDialogBuilder
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView

private const val PLAYER_TAG = "OscarVideoPlayer"

/**
 * In-app Media3 ExoPlayer surface supporting HLS, DASH, and progressive streams with
 * explicit per-stream HTTP Headers, Referer, and User-Agent forwarding.
 */
@OptIn(UnstableApi::class)
@Composable
fun OscarVideoPlayer(
    link: LabStreamLink,
    retryNonce: Int,
    onStateChanged: (PlaybackPhase, String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val trackSelector = remember { DefaultTrackSelector(context) }
    val exoPlayer = remember {
        ExoPlayer.Builder(context).setTrackSelector(trackSelector).build().apply {
            playWhenReady = true
        }
    }
    var resizeModeIndex by remember { mutableIntStateOf(0) }
    val resizeModes = remember { intArrayOf(AspectRatioFrameLayout.RESIZE_MODE_FIT, AspectRatioFrameLayout.RESIZE_MODE_ZOOM, AspectRatioFrameLayout.RESIZE_MODE_FILL) }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> onStateChanged(PlaybackPhase.BUFFERING, null)
                    Player.STATE_READY -> onStateChanged(PlaybackPhase.PLAYING, null)
                    Player.STATE_ENDED -> onStateChanged(PlaybackPhase.ENDED, null)
                    Player.STATE_IDLE -> Unit
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val detail = formatPlaybackError(error)
                Log.e(PLAYER_TAG, detail, error)
                onStateChanged(PlaybackPhase.ERROR, detail)
            }
        }
        exoPlayer.addListener(listener)

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(link.url, link.headers, link.referer, retryNonce) {
        onStateChanged(PlaybackPhase.BUFFERING, null)

        val trimmedUrl = link.url.trim()
        val parsedUri = runCatching { Uri.parse(trimmedUrl) }.getOrNull()
        val scheme = parsedUri?.scheme?.lowercase()
        if (parsedUri == null || (scheme != "http" && scheme != "https") || parsedUri.host.isNullOrBlank()) {
            val err = "رابط بث غير صالح للتشغيل في ExoPlayer (scheme=${scheme ?: "none"}, host=${if (parsedUri?.host.isNullOrBlank()) "missing" else "present"})."
            Log.e(PLAYER_TAG, err)
            onStateChanged(PlaybackPhase.ERROR, err)
            return@LaunchedEffect
        }

        val requestHeaders = linkedMapOf<String, String>()
        var userAgent: String? = null
        link.headers.forEach { (k, v) ->
            if (k.isBlank() || v.isBlank()) return@forEach
            if (k.equals("user-agent", ignoreCase = true)) {
                userAgent = v
            } else {
                requestHeaders[k] = v
            }
        }
        if (link.referer.isNotBlank() && requestHeaders.keys.none { it.equals("referer", ignoreCase = true) }) {
            requestHeaders["Referer"] = link.referer
        }

        val mimeType = when (link.format) {
            StreamFormat.HLS -> MimeTypes.APPLICATION_M3U8
            StreamFormat.DASH -> MimeTypes.APPLICATION_MPD
            StreamFormat.VIDEO -> null
        }

        val safeKeys = requestHeaders.keys.toList() + if (!userAgent.isNullOrBlank()) listOf("User-Agent") else emptyList()
        Log.i(
            PLAYER_TAG,
            "Preparing ${link.format.name} (mime=${mimeType ?: "auto"}) scheme=$scheme host=${parsedUri.host} headerKeys=$safeKeys"
        )

        try {
            val httpFactory = DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(12_000)
                .setReadTimeoutMs(15_000)
                .setDefaultRequestProperties(requestHeaders)
            if (!userAgent.isNullOrBlank()) {
                httpFactory.setUserAgent(userAgent)
            }

            val mediaItemBuilder = MediaItem.Builder().setUri(parsedUri)
            if (mimeType != null) {
                mediaItemBuilder.setMimeType(mimeType)
            }

            val mediaSource = DefaultMediaSourceFactory(httpFactory)
                .createMediaSource(mediaItemBuilder.build())

            exoPlayer.stop()
            exoPlayer.setMediaSource(mediaSource)
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        } catch (t: Throwable) {
            val err = LabLogSanitizer.redact(
                "فشل إنشاء MediaSource أو تحضير المشغل (${link.format.name}): ${formatThrowableChain(t)}"
            )
            Log.e(PLAYER_TAG, err, t)
            onStateChanged(PlaybackPhase.ERROR, err)
        }
    }

    var playerView: PlayerView? by remember { androidx.compose.runtime.mutableStateOf(null) }
    Box(modifier = modifier) {
      AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                player = exoPlayer
                useController = true
                keepScreenOn = true
                resizeMode = resizeModes[resizeModeIndex]
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
        },
        update = { view ->
            if (view.player !== exoPlayer) view.player = exoPlayer
            view.resizeMode = resizeModes[resizeModeIndex]
            playerView = view
        },
        modifier = Modifier.fillMaxSize()
      )
      Row(
        modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        IconButton(onClick = {
            runCatching {
                TrackSelectionDialogBuilder(context, "جودة الفيديو", exoPlayer, C.TRACK_TYPE_VIDEO).build().show()
            }
        }) { Icon(Icons.Default.HighQuality, contentDescription = "اختيار جودة الفيديو", tint = androidx.compose.ui.graphics.Color.White) }
        IconButton(onClick = { resizeModeIndex = (resizeModeIndex + 1) % resizeModes.size }) {
            Icon(Icons.Default.AspectRatio, contentDescription = "تغيير أبعاد الصورة", tint = androidx.compose.ui.graphics.Color.White)
        }
      }
    }
}

@OptIn(UnstableApi::class)
private fun formatPlaybackError(error: PlaybackException): String {
    val httpError = findInCauseChain<HttpDataSource.InvalidResponseCodeException>(error)
    val detail = when {
        httpError != null ->
            "${error.errorCodeName}: HTTP ${httpError.responseCode} (${httpError.responseMessage?.ifBlank { null } ?: "رفض الخادم"}) | ${formatThrowableChain(error)}"
        else ->
            "${error.errorCodeName}: ${formatThrowableChain(error)}"
    }
    return LabLogSanitizer.redact(detail)
}

private inline fun <reified T : Throwable> findInCauseChain(root: Throwable, maxDepth: Int = 5): T? {
    var current: Throwable? = root
    var depth = 0
    while (current != null && depth < maxDepth) {
        if (current is T) return current
        current = if (current.cause === current) null else current.cause
        depth++
    }
    return null
}

private fun formatThrowableChain(root: Throwable, maxDepth: Int = 5): String {
    val parts = mutableListOf<String>()
    var current: Throwable? = root
    var depth = 0
    while (current != null && depth < maxDepth) {
        val msg = current.message?.take(180)?.ifBlank { null }
        parts.add(if (msg != null) "${current::class.java.simpleName}: $msg" else current::class.java.simpleName)
        current = if (current.cause === current) null else current.cause
        depth++
    }
    return parts.joinToString(" <- ")
}

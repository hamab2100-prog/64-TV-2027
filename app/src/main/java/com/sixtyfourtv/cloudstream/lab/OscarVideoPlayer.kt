package com.sixtyfourtv.cloudstream.lab

import android.net.Uri
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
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
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

private const val PLAYER_TAG = "OscarVideoPlayer"

@OptIn(UnstableApi::class)
@Composable
fun OscarVideoPlayer(
    link: LabStreamLink,
    retryNonce: Int,
    onStateChanged: (PlaybackPhase, String?) -> Unit,
    modifier: Modifier = Modifier,
    resizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_FILL,
    qualityOptions: List<LabStreamLink> = listOf(link),
    selectedQualityIndex: Int = 0,
    onQualitySelected: (Int) -> Unit = {},
    onResizeModeSelected: (Int) -> Unit = {},
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    onExpand: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val trackSelector = remember { DefaultTrackSelector(context) }
    val exoPlayer = remember {
        ExoPlayer.Builder(context).setTrackSelector(trackSelector).build().apply { playWhenReady = true }
    }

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
            if (event == Lifecycle.Event.ON_STOP) exoPlayer.pause()
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(link.url, link.headers, link.referer, link.format, retryNonce) {
        onStateChanged(PlaybackPhase.BUFFERING, null)
        val trimmedUrl = link.url.trim()
        val parsedUri = runCatching { Uri.parse(trimmedUrl) }.getOrNull()
        val scheme = parsedUri?.scheme?.lowercase()
        if (parsedUri == null || (scheme != "http" && scheme != "https") || parsedUri.host.isNullOrBlank()) {
            val error = "رابط بث غير صالح للتشغيل في ExoPlayer (scheme=${scheme ?: "none"}, host=${if (parsedUri?.host.isNullOrBlank()) "missing" else "present"})."
            Log.e(PLAYER_TAG, error)
            onStateChanged(PlaybackPhase.ERROR, error)
            return@LaunchedEffect
        }
        val resumePosition = if (exoPlayer.mediaItemCount > 0) exoPlayer.currentPosition else C.TIME_UNSET
        val requestHeaders = linkedMapOf<String, String>()
        var userAgent: String? = null
        link.headers.forEach { (key, value) ->
            if (key.isBlank() || value.isBlank()) return@forEach
            if (key.equals("user-agent", ignoreCase = true)) userAgent = value else requestHeaders[key] = value
        }
        if (link.referer.isNotBlank() && requestHeaders.keys.none { it.equals("referer", true) }) {
            requestHeaders["Referer"] = link.referer
        }
        val mimeType = when (link.format) {
            StreamFormat.HLS -> MimeTypes.APPLICATION_M3U8
            StreamFormat.DASH -> MimeTypes.APPLICATION_MPD
            StreamFormat.VIDEO -> null
        }
        val safeKeys = requestHeaders.keys.toList() + if (!userAgent.isNullOrBlank()) listOf("User-Agent") else emptyList()
        Log.i(PLAYER_TAG, "Preparing ${link.format.name} (mime=${mimeType ?: "auto"}) scheme=$scheme host=${parsedUri.host} headerKeys=$safeKeys")
        try {
            val httpFactory = DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(12_000)
                .setReadTimeoutMs(15_000)
                .setDefaultRequestProperties(requestHeaders)
            if (!userAgent.isNullOrBlank()) httpFactory.setUserAgent(userAgent)
            val mediaBuilder = MediaItem.Builder().setUri(parsedUri)
            if (mimeType != null) mediaBuilder.setMimeType(mimeType)
            val mediaSource = DefaultMediaSourceFactory(httpFactory).createMediaSource(mediaBuilder.build())
            exoPlayer.stop()
            exoPlayer.setMediaSource(mediaSource)
            exoPlayer.prepare()
            if (resumePosition != C.TIME_UNSET && resumePosition > 0L) exoPlayer.seekTo(resumePosition)
            exoPlayer.playWhenReady = true
        } catch (error: Throwable) {
            val detail = LabLogSanitizer.redact(
                "فشل إنشاء MediaSource أو تحضير المشغل (${link.format.name}): ${formatThrowableChain(error)}"
            )
            Log.e(PLAYER_TAG, detail, error)
            onStateChanged(PlaybackPhase.ERROR, detail)
        }
    }

    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                player = exoPlayer
                useController = true
                keepScreenOn = true
                this.resizeMode = resizeMode
                layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                install64TvControls(qualityOptions, selectedQualityIndex, resizeMode, onQualitySelected, onResizeModeSelected, onPrevious, onNext, onExpand, onClose)
                post { showController() }
            }
        },
        update = { view ->
            if (view.player !== exoPlayer) view.player = exoPlayer
            // FILL always measures against the actual PlayerView bounds on each device.
            view.resizeMode = resizeMode
            view.install64TvControls(qualityOptions, selectedQualityIndex, resizeMode, onQualitySelected, onResizeModeSelected, onPrevious, onNext, onExpand, onClose)
        },
        modifier = modifier
    )
}


private const val QUALITY_CONTROL_TAG = "64tv_native_quality"
private const val ASPECT_CONTROL_TAG = "64tv_native_aspect"

/** Adds 64 TV options directly to Media3's bottom controller row. */
@OptIn(UnstableApi::class)
private fun PlayerView.install64TvControls(
    qualityOptions: List<LabStreamLink>,
    selectedQualityIndex: Int,
    resizeMode: Int,
    onQualitySelected: (Int) -> Unit,
    onResizeModeSelected: (Int) -> Unit,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
    onExpand: (() -> Unit)?,
    onClose: (() -> Unit)?
) {
    // Media3 UI resources belong to the androidx.media3.ui package, not the app package.
    // Looking the id up under context.packageName silently returned 0 and placed every
    // custom control at the same FrameLayout gravity (the overlap visible in the screenshot).
    val bottomBarId = resources.getIdentifier("exo_bottom_bar", "id", "androidx.media3.ui")
    val bottomBar = if (bottomBarId != 0) findViewById<ViewGroup>(bottomBarId) else null
    val host: ViewGroup = (bottomBar as? LinearLayout) ?: run {
        // Safe fallback: create one horizontal row inside the controller overlay.
        val controllerId = resources.getIdentifier("exo_controller", "id", "androidx.media3.ui")
        val controller = if (controllerId != 0) findViewById<ViewGroup>(controllerId) else this
        val existing = controller.findViewWithTag<LinearLayout>("64tv_native_controls_row")
        existing ?: LinearLayout(context).apply {
            tag = "64tv_native_controls_row"
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = false
            val params = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                (48 * resources.displayMetrics.density).toInt(),
                Gravity.BOTTOM or Gravity.END
            ).apply {
                marginEnd = (72 * resources.displayMetrics.density).toInt()
                bottomMargin = (4 * resources.displayMetrics.density).toInt()
            }
            controller.addView(this, params)
        }
    }

    fun addOrUpdate(tagValue: String, label: String, description: String, onClick: (TextView) -> Unit) {
        val control = host.findViewWithTag<TextView>(tagValue) ?: TextView(context).also {
            it.tag = tagValue
            it.isFocusable = true
            it.isClickable = true
            it.gravity = Gravity.CENTER
            it.setTextColor(android.graphics.Color.WHITE)
            it.textSize = 13f
            val horizontalPadding = (12 * resources.displayMetrics.density).toInt()
            it.setPadding(horizontalPadding, 0, horizontalPadding, 0)
            it.background = android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x33FFFFFF),
                android.graphics.drawable.ColorDrawable(0x22000000),
                null
            )
            val params = if (host is LinearLayout) {
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT)
            } else {
                // A non-linear host is never used for individual controls: keep one row.
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (44 * resources.displayMetrics.density).toInt())
            }
            host.addView(it, params)
        }
        control.text = label
        control.contentDescription = description
        control.setOnClickListener { onClick(control) }
    }

    val selected = qualityOptions.getOrNull(selectedQualityIndex)
    val selectedLabel = selected?.qualityLabel?.takeIf { it.isNotBlank() }
        ?: selected?.quality?.takeIf { it > 0 }?.let { "${it}p" }
        ?: "Auto"
    addOrUpdate(QUALITY_CONTROL_TAG, selectedLabel, "اختيار جودة البث") { anchor ->
        PopupMenu(context, anchor).apply {
            menu.setGroupCheckable(0, true, true)
            qualityOptions.forEachIndexed { index, option ->
                val label = option.qualityLabel.ifBlank {
                    if (option.quality > 0) "${option.quality}p" else "السيرفر ${index + 1}"
                }
                menu.add(0, index, index, if (option.source.isNotBlank()) "$label · ${option.source}" else label)
                    .isChecked = index == selectedQualityIndex
            }
            setOnMenuItemClickListener { item ->
                onQualitySelected(item.itemId)
                true
            }
        }.show()
    }


    fun addAction(tag: String, label: String, description: String, action: (() -> Unit)?) {
        if (action == null) {
            host.findViewWithTag<View>(tag)?.let(host::removeView)
            return
        }
        addOrUpdate(tag, label, description) { action() }
    }
    addAction("64tv_previous", "‹", "السابق", onPrevious)
    addAction("64tv_next", "›", "التالي", onNext)
    addAction("64tv_expand", "⛶", "ملء الشاشة", onExpand)
    addAction("64tv_close", "×", "إغلاق المشغل", onClose)

    val aspectLabel = when (resizeMode) {
        AspectRatioFrameLayout.RESIZE_MODE_FIT -> "FIT"
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "CROP"
        else -> "FULL"
    }
    addOrUpdate(ASPECT_CONTROL_TAG, aspectLabel, "ملاءمة أبعاد الصورة للشاشة") { anchor ->
        PopupMenu(context, anchor).apply {
            menu.add(0, AspectRatioFrameLayout.RESIZE_MODE_FILL, 0, "ملء الشاشة تلقائياً")
            menu.add(0, AspectRatioFrameLayout.RESIZE_MODE_FIT, 1, "إظهار الصورة كاملة")
            menu.add(0, AspectRatioFrameLayout.RESIZE_MODE_ZOOM, 2, "ملء مع قص الأطراف")
            setOnMenuItemClickListener { item ->
                onResizeModeSelected(item.itemId)
                true
            }
        }.show()
    }
}

@OptIn(UnstableApi::class)
private fun formatPlaybackError(error: PlaybackException): String {
    val httpError = findInCauseChain<HttpDataSource.InvalidResponseCodeException>(error)
    val detail = if (httpError != null) {
        "${error.errorCodeName}: HTTP ${httpError.responseCode} (${httpError.responseMessage?.ifBlank { null } ?: "رفض الخادم"}) | ${formatThrowableChain(error)}"
    } else "${error.errorCodeName}: ${formatThrowableChain(error)}"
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
        val message = current.message?.take(180)?.ifBlank { null }
        parts.add(if (message != null) "${current::class.java.simpleName}: $message" else current::class.java.simpleName)
        current = if (current.cause === current) null else current.cause
        depth++
    }
    return parts.joinToString(" <- ")
}

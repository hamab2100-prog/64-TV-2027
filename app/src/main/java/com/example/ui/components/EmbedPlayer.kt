package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.util.Log
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

fun simulateWebViewClick(webView: WebView) {
    webView.post {
        val width = webView.width
        val height = webView.height
        if (width > 0 && height > 0) {
            val x = width / 2f
            val y = height / 2f
            val downTime = android.os.SystemClock.uptimeMillis()
            val eventTime = android.os.SystemClock.uptimeMillis()
            val downEvent = MotionEvent.obtain(downTime, eventTime, MotionEvent.ACTION_DOWN, x, y, 0)
            val upEvent = MotionEvent.obtain(downTime, eventTime + 100, MotionEvent.ACTION_UP, x, y, 0)
            
            webView.dispatchTouchEvent(downEvent)
            webView.dispatchTouchEvent(upEvent)
            
            downEvent.recycle()
            upEvent.recycle()
            Log.d("EmbedPlayer", "Simulated touch event at ($x, $y) to start playback")
        }
    }
}

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun EmbedPlayer(
    url: String,
    isPlaying: Boolean,
    seekForwardTrigger: Int,
    seekBackwardTrigger: Int,
    subtitleLanguage: String,
    subtitleTrigger: Int,
    toggleCcMenuTrigger: Int,
    seekToSecondsValue: Double,
    seekToSecondsTrigger: Int,
    onVideoStateChanged: (isPlaying: Boolean, currentTime: Double, duration: Double) -> Unit,
    onAssistantHealthReport: (status: String, isHealthy: Boolean) -> Unit = { _, _ -> },
    onDirectStreamExtracted: (directUrl: String) -> Unit = {},
    onToggleControls: () -> Unit,
    onClose: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var isLoading by remember { mutableStateOf(true) }
    var webViewInstance by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(url) {
        isLoading = true
        kotlinx.coroutines.delay(4000)
        isLoading = false
    }

    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE ||
                event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                try {
                    webViewInstance?.onPause()
                    webViewInstance?.pauseTimers()
                    webViewInstance?.evaluateJavascript(
                        "(function() { var vs = document.getElementsByTagName('video'); for(var i=0; i<vs.length; i++) { vs[i].pause(); } })();",
                        null
                    )
                } catch (e: Exception) {
                    Log.e("EmbedPlayer", "Error pausing webview on lifecycle event", e)
                }
            } else if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                try {
                    if (isPlaying) {
                        webViewInstance?.onResume()
                        webViewInstance?.resumeTimers()
                    }
                } catch (e: Exception) {
                    Log.e("EmbedPlayer", "Error resuming webview on lifecycle event", e)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(url) {
        onDispose {
            try {
                webViewInstance?.apply {
                    stopLoading()
                    loadUrl("about:blank")
                    clearHistory()
                    removeAllViews()
                    destroy()
                }
            } catch (e: Exception) {
                Log.e("EmbedPlayer", "Error destroying webView", e)
            }
            webViewInstance = null
        }
    }

    // Control video playback state (Play/Pause)
    LaunchedEffect(isPlaying, webViewInstance) {
        val webView = webViewInstance ?: return@LaunchedEffect
        val action = if (isPlaying) "play" else "pause"
        val js = """
            (function() {
                var action = '$action';
                function findAndControl(win) {
                    var found = false;
                    try {
                        var videos = win.document.getElementsByTagName('video');
                        for (var i = 0; i < videos.length; i++) {
                            var v = videos[i];
                            found = true;
                            if (action === 'play') {
                                v.muted = false;
                                v.play().catch(function(e) {});
                            } else {
                                v.pause();
                            }
                        }
                    } catch (e) {}
                    
                    // Trigger click on player play/pause overlays
                    if (action === 'play') {
                        try {
                            var selectors = [
                                '.plyr__control--overlaid', '.jw-display-icon-container', '.vjs-big-play-button',
                                '.play-button', '.play-btn', '#play-btn', '.art-layer-play', '.dplayer-mobile-play',
                                '.dplayer-play-icon', '[aria-label*="Play"]', '[aria-label*="play"]', '[aria-label*="تشغيل"]',
                                '[class*="play-btn"]', '[class*="playButton"]', '[class*="play_btn"]', 'button.play',
                                '.vjs-play-control', '.jw-icon-play', '.plyr__control[data-plyr="play"]'
                            ];
                            selectors.forEach(function(sel) {
                                var btns = win.document.querySelectorAll(sel);
                                btns.forEach(function(btn) {
                                    btn.click();
                                    found = true;
                                });
                            });
                        } catch (e) {}
                    }
                    
                    try {
                        for (var j = 0; j < win.frames.length; j++) {
                            if (findAndControl(win.frames[j])) {
                                found = true;
                            }
                        }
                    } catch (e) {}
                    return found;
                }
                findAndControl(window);
            })();
        """.trimIndent()
        webView.evaluateJavascript(js) { result ->
            if (isPlaying && (result == null || result == "false" || result == "null")) {
                simulateWebViewClick(webView)
            }
        }
    }

    LaunchedEffect(seekForwardTrigger) {
        if (seekForwardTrigger > 0) {
            val webView = webViewInstance ?: return@LaunchedEffect
            val js = """
                (function() {
                    function findAndSeek(win) {
                        try {
                            var videos = win.document.getElementsByTagName('video');
                            for (var i = 0; i < videos.length; i++) {
                                var v = videos[i];
                                if (v && !isNaN(v.duration)) {
                                    v.currentTime = Math.min(v.duration, v.currentTime + 10);
                                }
                            }
                        } catch(e) {}
                        try {
                            for (var j = 0; j < win.frames.length; j++) {
                                findAndSeek(win.frames[j]);
                            }
                        } catch(e) {}
                    }
                    findAndSeek(window);
                })();
            """.trimIndent()
            webView.evaluateJavascript(js, null)
        }
    }

    LaunchedEffect(seekBackwardTrigger) {
        if (seekBackwardTrigger > 0) {
            val webView = webViewInstance ?: return@LaunchedEffect
            val js = """
                (function() {
                    function findAndSeek(win) {
                        try {
                            var videos = win.document.getElementsByTagName('video');
                            for (var i = 0; i < videos.length; i++) {
                                var v = videos[i];
                                if (v) {
                                    v.currentTime = Math.max(0, v.currentTime - 10);
                                }
                            }
                        } catch(e) {}
                        try {
                            for (var j = 0; j < win.frames.length; j++) {
                                findAndSeek(win.frames[j]);
                            }
                        } catch(e) {}
                    }
                    findAndSeek(window);
                })();
            """.trimIndent()
            webView.evaluateJavascript(js, null)
        }
    }

    LaunchedEffect(seekToSecondsTrigger) {
        if (seekToSecondsTrigger > 0) {
            val webView = webViewInstance ?: return@LaunchedEffect
            val target = seekToSecondsValue
            val js = """
                (function() {
                    var target = $target;
                    function findAndSeek(win) {
                        try {
                            var videos = win.document.getElementsByTagName('video');
                            for (var i = 0; i < videos.length; i++) {
                                var v = videos[i];
                                if (v && !isNaN(v.duration)) {
                                    v.currentTime = target;
                                }
                            }
                        } catch(e) {}
                        try {
                            for (var j = 0; j < win.frames.length; j++) {
                                findAndSeek(win.frames[j]);
                            }
                        } catch(e) {}
                    }
                    findAndSeek(window);
                })();
            """.trimIndent()
            webView.evaluateJavascript(js, null)
        }
    }

    LaunchedEffect(toggleCcMenuTrigger) {
        if (toggleCcMenuTrigger > 0) {
            val webView = webViewInstance ?: return@LaunchedEffect
            val js = """
                (function() {
                    function toggleSubtitles(win) {
                        var toggled = false;
                        try {
                            if (!win || !win.document) return false;
                            
                            // Direct HTML5 Video Subtitle Track Toggle
                            var videos = win.document.getElementsByTagName('video');
                            for (var i = 0; i < videos.length; i++) {
                                var v = videos[i];
                                if (v && v.textTracks && v.textTracks.length > 0) {
                                    var anyShowing = false;
                                    for (var t = 0; t < v.textTracks.length; t++) {
                                        if (v.textTracks[t].mode === 'showing') {
                                            anyShowing = true;
                                            v.textTracks[t].mode = 'disabled';
                                        }
                                    }
                                    if (!anyShowing) {
                                        // Turn on Arabic or first available track
                                        var arIndex = 0;
                                        for (var k = 0; k < v.textTracks.length; k++) {
                                            var lang = (v.textTracks[k].language || '').toLowerCase();
                                            var label = (v.textTracks[k].label || '').toLowerCase();
                                            if (lang.indexOf('ar') !== -1 || label.indexOf('ar') !== -1 || label.indexOf('عرب') !== -1) {
                                                arIndex = k;
                                                break;
                                            }
                                        }
                                        v.textTracks[arIndex].mode = 'showing';
                                    }
                                    toggled = true;
                                }
                            }
                            
                            // Web Player Subtitle Menu Trigger
                            var ccSelectors = [
                                '.plyr__control--captions',
                                '.jw-icon-cc',
                                '.vjs-subs-caps-button',
                                '.vjs-captions-button',
                                '[aria-label*="subtitles"]',
                                '[aria-label*="captions"]',
                                '[aria-label*="cc"]',
                                '[aria-label*="ترجمة"]',
                                '.cc-button',
                                '.subtitles-button'
                            ];
                            for (var s = 0; s < ccSelectors.length; s++) {
                                var btns = win.document.querySelectorAll(ccSelectors[s]);
                                btns.forEach(function(btn) {
                                    try { btn.click(); toggled = true; } catch(e){}
                                });
                            }
                        } catch(e) {}
                        
                        try {
                            for (var j = 0; j < win.frames.length; j++) {
                                if (toggleSubtitles(win.frames[j])) {
                                    toggled = true;
                                }
                            }
                        } catch(e) {}
                        return toggled;
                    }
                    toggleSubtitles(window);
                })();
            """.trimIndent()
            webView.evaluateJavascript(js, null)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { context ->
                object : WebView(context) {
                    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
                        // Delegate to super class so touch clicks work cleanly on website video player
                        return super.dispatchTouchEvent(ev)
                    }

                    override fun dispatchKeyEvent(event: android.view.KeyEvent?): Boolean {
                        if (event?.keyCode == android.view.KeyEvent.KEYCODE_BACK) {
                            if (event.action == android.view.KeyEvent.ACTION_UP) {
                                onClose()
                            }
                            return true
                        }
                        // Delegate to super class so keys work properly on webpage elements
                        return super.dispatchKeyEvent(event)
                    }
                }.apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    
                    isFocusable = true
                    isFocusableInTouchMode = true
                    
                    // Force GPU hardware acceleration for smooth video rendering
                    setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
                    
                    // Enable third-party cookies for embedded web players
                    val cookieManager = android.webkit.CookieManager.getInstance()
                    cookieManager.setAcceptCookie(true)
                    cookieManager.setAcceptThirdPartyCookies(this, true)
                    
                    settings.apply {
                        userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        databaseEnabled = true
                        allowFileAccess = true
                        allowContentAccess = true
                        mediaPlaybackRequiresUserGesture = false
                        mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        loadsImagesAutomatically = true
                        useWideViewPort = false
                        loadWithOverviewMode = false
                        setSupportMultipleWindows(false)
                        javaScriptCanOpenWindowsAutomatically = false
                    }

                    addJavascriptInterface(WebAppInterface(
                        onVideoState = { playing, currentTime, duration ->
                            post {
                                onVideoStateChanged(playing, currentTime, duration)
                            }
                        },
                        onAssistantHealthReport = { status, isHealthy ->
                            post {
                                onAssistantHealthReport(status, isHealthy)
                            }
                        },
                        onDirectStreamExtracted = { directUrl ->
                            post {
                                onDirectStreamExtracted(directUrl)
                            }
                        }
                    ), "AndroidPlayerBridge")

                    webChromeClient = object : WebChromeClient() {
                        override fun onCreateWindow(
                            view: WebView?,
                            isDialog: Boolean,
                            isUserGesture: Boolean,
                            resultMsg: android.os.Message?
                        ): Boolean {
                            Log.d("EmbedPlayer", "Blocked popup window attempt")
                            return false
                        }

                        override fun onJsAlert(
                            view: WebView?,
                            url: String?,
                            message: String?,
                            result: android.webkit.JsResult?
                        ): Boolean {
                            result?.confirm()
                            return true
                        }

                        override fun onJsConfirm(
                            view: WebView?,
                            url: String?,
                            message: String?,
                            result: android.webkit.JsResult?
                        ): Boolean {
                            result?.confirm()
                            return true
                        }

                        override fun onJsPrompt(
                            view: WebView?,
                            url: String?,
                            message: String?,
                            defaultValue: String?,
                            result: android.webkit.JsPromptResult?
                        ): Boolean {
                            result?.confirm()
                            return true
                        }
                    }

                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): android.webkit.WebResourceResponse? {
                            val reqUrl = request?.url?.toString() ?: return null
                            val lowerUrl = reqUrl.lowercase()

                            // Check if this request is a direct media stream
                            if ((lowerUrl.contains(".m3u8") || lowerUrl.contains(".mp4") || lowerUrl.contains(".mkv")) &&
                                !lowerUrl.contains("analytics") && !lowerUrl.contains("beacon") && !lowerUrl.contains("pixel") && !lowerUrl.contains("ad")) {
                                view?.post {
                                    onDirectStreamExtracted(reqUrl)
                                }
                            }

                            val adPatterns = listOf(
                                "popunder", "adsterra", "exoclick", "propellerads", "onclickads",
                                "juicyads", "clickadu", "histats", "google-analytics", "doubleclick",
                                "adserver", "adservice", "popads", "popmyads", "ad-delivery", "smartadserver",
                                "/ads/", "captchator", "coinhive", "miner"
                            )
                            if (adPatterns.any { lowerUrl.contains(it) }) {
                                Log.d("EmbedPlayer", "Blocked ad resource request: $reqUrl")
                                return android.webkit.WebResourceResponse(
                                    "text/plain",
                                    "UTF-8",
                                    java.io.ByteArrayInputStream(ByteArray(0))
                                )
                            }

                            return super.shouldInterceptRequest(view, request)
                        }

                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            super.onPageStarted(view, url, favicon)
                            isLoading = true
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            isLoading = false
                            
                            val pollerJs = """
                                (function() {
                                    if (window.androidStatePollerActive) return;
                                    window.androidStatePollerActive = true;
                                    
                                    // Clean custom CSS that removes page clutter & ads without hiding video controls or play buttons
                                    var customCss = ' header, footer, nav, .header, .footer, .nav, .navigation, .sidebar, .comments, .related-videos, .popunder, .popup, .ad-box, div[id*="popunder"], div[class*="popunder"], div[id*="adsterra"], iframe[src*="doubleclick"], iframe[src*="adsterra"] { display: none !important; } html, body { background: #000000 !important; width: 100% !important; height: 100% !important; margin: 0 !important; padding: 0 !important; overflow: hidden !important; display: flex !important; justify-content: center !important; align-items: center !important; } iframe, video, .video-js, embed, object, #player, .player-container, #vidsrc-player, .jwplayer, .plyr, div[class*="player"], div[id*="player"] { width: 100vw !important; height: 100vh !important; max-width: 100vw !important; max-height: 100vh !important; min-width: 100vw !important; min-height: 100vh !important; object-fit: cover !important; position: absolute !important; top: 0 !important; left: 0 !important; right: 0 !important; bottom: 0 !important; border: none !important; margin: 0 !important; padding: 0 !important; transform: scale(1.03) !important; } ';
                                    
                                    function injectStyleToWin(win) {
                                        try {
                                            if (!win || !win.document) return;
                                            var styleId = 'android-custom-clean-style';
                                            if (win.document.getElementById(styleId)) return;
                                            var style = win.document.createElement('style');
                                            style.id = styleId;
                                            style.type = 'text/css';
                                            style.appendChild(win.document.createTextNode(customCss));
                                            (win.document.head || win.document.body || win.document.documentElement).appendChild(style);
                                        } catch(e) {}
                                    }
                                    
                                    function cleanWindowSafely(win) {
                                        try {
                                            if (!win || !win.document) return;
                                            injectStyleToWin(win);
                                            
                                            // Ensure video element fits full width/height and auto-plays if paused
                                            var videos = win.document.getElementsByTagName('video');
                                            for (var i = 0; i < videos.length; i++) {
                                                var v = videos[i];
                                                if (v) {
                                                    v.style.setProperty('width', '100%', 'important');
                                                    v.style.setProperty('height', '100%', 'important');
                                                    v.style.setProperty('object-fit', 'contain', 'important');
                                                    v.style.setProperty('background', '#000000', 'important');
                                                    if (v.paused) {
                                                        try { v.play(); } catch(e) {}
                                                    }

                                                    if (v.src && (v.src.indexOf('.m3u8') !== -1 || v.src.indexOf('.mp4') !== -1 || v.src.indexOf('.mkv') !== -1)) {
                                                        if (window.AndroidPlayerBridge && window.AndroidPlayerBridge.onDirectStreamExtracted) {
                                                            window.AndroidPlayerBridge.onDirectStreamExtracted(v.src);
                                                        }
                                                    }
                                                }
                                            }
                                            
                                            // Maximize iframe if no direct video is found yet
                                            if (videos.length === 0) {
                                                var iframes = win.document.getElementsByTagName('iframe');
                                                var mainIframe = null;
                                                var maxArea = 0;
                                                for (var i = 0; i < iframes.length; i++) {
                                                    var f = iframes[i];
                                                    var src = (f.src || '').toLowerCase();
                                                    if (src.indexOf('ads') !== -1 || src.indexOf('pop') !== -1 || src.indexOf('doubleclick') !== -1 || src.indexOf('google') !== -1 || src.indexOf('banner') !== -1) {
                                                        continue;
                                                    }
                                                    var rect = f.getBoundingClientRect();
                                                    var area = rect.width * rect.height;
                                                    if (area > maxArea) {
                                                        maxArea = area;
                                                        mainIframe = f;
                                                    }
                                                }
                                                if (mainIframe && mainIframe.style.position !== 'fixed') {
                                                    mainIframe.style.setProperty('position', 'fixed', 'important');
                                                    mainIframe.style.setProperty('top', '0', 'important');
                                                    mainIframe.style.setProperty('left', '0', 'important');
                                                    mainIframe.style.setProperty('width', '100%', 'important');
                                                    mainIframe.style.setProperty('height', '100%', 'important');
                                                    mainIframe.style.setProperty('z-index', '2147483647', 'important');
                                                    mainIframe.style.setProperty('background', '#000000', 'important');
                                                    mainIframe.style.setProperty('border', 'none', 'important');
                                                    mainIframe.style.setProperty('display', 'block', 'important');
                                                }
                                            }
                                            
                                            // Remove ad overlays
                                            var ads = win.document.querySelectorAll('iframe[src*="ads"], div[class*="ads"], div[id*="ads"], .popunder, .popup, a[href*="ads"]');
                                            for (var idx = 0; idx < ads.length; idx++) {
                                                ads[idx].remove();
                                            }

                                            // Initial play trigger if video hasn't started yet
                                            var playBtns = win.document.querySelectorAll('.vjs-big-play-button, .plyr__control--overlaid, .jw-display-icon-container, .art-layer-play, .dplayer-mobile-play, .play-button, .play-btn, #play-btn');
                                            playBtns.forEach(function(b) {
                                                try { b.click(); } catch(e){}
                                            });
                                        } catch(e) {}
                                    }

                                    function ensureFocusable(win) {
                                        try {
                                            if (!win || !win.document) return;
                                            var selectors = [
                                                'button', 'a', '[role="button"]', '[role="menuitem"]', '[role="option"]',
                                                '.plyr__control', '.plyr__controls__item', '.jw-icon', '.jw-button', '.vjs-button', '.vjs-control',
                                                '.cc-button', '.subtitles-button', '.settings-button', '.play-button', '.play-btn', '#play-btn',
                                                '[aria-label]', '[class*="control"]', '[class*="button"]', '[class*="menuitem"]', '[class*="option"]'
                                            ];
                                            selectors.forEach(function(sel) {
                                                try {
                                                    var elms = win.document.querySelectorAll(sel);
                                                    for (var i = 0; i < elms.length; i++) {
                                                        var el = elms[i];
                                                        if (el && !el.hasAttribute('tabindex')) {
                                                            el.setAttribute('tabindex', '0');
                                                        }
                                                    }
                                                } catch(e) {}
                                            });
                                        } catch(e) {}
                                    }
                                    
                                    // Run cleaning and video isolation smoothly (every 2000ms)
                                    setInterval(function() {
                                        cleanWindowSafely(window);
                                        try {
                                            for (var j = 0; j < window.frames.length; j++) {
                                                cleanWindowSafely(window.frames[j]);
                                            }
                                        } catch(e) {}
                                    }, 2000);
                                    
                                    // Assistant Monitor & State Reporter (Runs every 2 sec)
                                    function runAssistantMonitorAndState() {
                                        try {
                                            var state = null;
                                            var hasVideo = false;
                                            
                                            var inspectWin = function(win) {
                                                try {
                                                    if (!win || !win.document) return null;
                                                    var videos = win.document.getElementsByTagName('video');
                                                    if (videos.length > 0) hasVideo = true;
                                                    
                                                    for (var i = 0; i < videos.length; i++) {
                                                        var v = videos[i];
                                                        if (v) {
                                                            if (!isNaN(v.duration) && v.duration > 0) {
                                                                return {
                                                                    playing: !v.paused,
                                                                    currentTime: v.currentTime,
                                                                    duration: v.duration
                                                                };
                                                            }
                                                        }
                                                    }
                                                } catch(e) {}
                                                return null;
                                            };
                                            
                                            state = inspectWin(window);
                                            if (!state) {
                                                for (var j = 0; j < window.frames.length; j++) {
                                                    state = inspectWin(window.frames[j]);
                                                    if (state) break;
                                                }
                                            }
                                            
                                            if (state && window.AndroidPlayerBridge) {
                                                window.AndroidPlayerBridge.onVideoState(state.playing, state.currentTime, state.duration);
                                            }

                                            // Report Assistant Monitor Status to App
                                            if (window.AndroidPlayerBridge && window.AndroidPlayerBridge.onHealthReport) {
                                                if (hasVideo && state) {
                                                    window.AndroidPlayerBridge.onHealthReport("المراقب المساعد: فيديو متصل ومستقر 🟢", true);
                                                } else if (hasVideo) {
                                                    window.AndroidPlayerBridge.onHealthReport("المراقب المساعد: جاري تجهيز البث والترجمة ⚡", true);
                                                } else {
                                                    window.AndroidPlayerBridge.onHealthReport("المراقب المساعد: جاري البحث عن مصدر البث 🔍", false);
                                                }
                                            }
                                        } catch(e) {}
                                    }
                                    
                                    setInterval(runAssistantMonitorAndState, 2000);
                                    runAssistantMonitorAndState();
                                    
                                    // Subtitles click helper: runs once every 3 seconds to save CPU
                                    function tryClickArabicSubtitles(win) {
                                        try {
                                            if (!win || !win.document) return;
                                            
                                            var videos = win.document.getElementsByTagName('video');
                                            for (var i = 0; i < videos.length; i++) {
                                                var v = videos[i];
                                                if (v && v.textTracks) {
                                                    for (var k = 0; k < v.textTracks.length; k++) {
                                                        var t = v.textTracks[k];
                                                        var trackLang = (t.language || '').toLowerCase();
                                                        var trackLabel = (t.label || '').toLowerCase();
                                                        if (trackLang.indexOf('ar') !== -1 || trackLabel.indexOf('ar') !== -1 || trackLabel.indexOf('عرب') !== -1) {
                                                            if (t.mode !== 'showing') {
                                                                t.mode = 'showing';
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            
                                            // Click subtitle option trigger
                                            var ccButtons = win.document.querySelectorAll('.plyr__control--captions, .jw-icon-cc, .vjs-subs-caps-button, .vjs-captions-button, [aria-label*="subtitles"], [aria-label*="captions"], [aria-label*="cc"]');
                                            for (var i = 0; i < ccButtons.length; i++) {
                                                var btn = ccButtons[i];
                                                if (btn && !btn.dataset.autoClickedArabic) {
                                                    btn.dataset.autoClickedArabic = "true";
                                                    btn.click();
                                                }
                                            }
                                        } catch(e) {}
                                    }
                                    
                                    setInterval(function() {
                                        tryClickArabicSubtitles(window);
                                        try {
                                            for (var j = 0; j < window.frames.length; j++) {
                                                tryClickArabicSubtitles(window.frames[j]);
                                            }
                                        } catch(e) {}
                                    }, 3000);
                                })();
                            """.trimIndent()
                            view?.evaluateJavascript(pollerJs, null)
                            view?.requestFocus()
                            if (view != null) {
                                view.postDelayed({ simulateWebViewClick(view) }, 500)
                                view.postDelayed({ simulateWebViewClick(view) }, 1500)
                            }
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val destUrl = request?.url?.toString() ?: return false
                            val lowerUrl = destUrl.lowercase()
                            
                            // Block non-HTTP schemes (intent://, market://, tg://, whatsapp://)
                            if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) {
                                Log.d("EmbedPlayer", "Blocked non-http scheme: $destUrl")
                                return true
                            }
                            
                            val adPatterns = listOf(
                                "popunder", "adsterra", "exoclick", "propellerads", "onclickads",
                                "juicyads", "clickadu", "histats", "doubleclick", "adserver",
                                "adservice", "popads", "popmyads", "ad-delivery", "smartadserver",
                                "bet365", "1xbet", "casino", "poker", "redirect.ad"
                            )
                            if (adPatterns.any { lowerUrl.contains(it) }) {
                                Log.d("EmbedPlayer", "Blocked ad redirect: $destUrl")
                                return true
                            }
                            val currentHost = try { android.net.Uri.parse(url).host } catch (e: Exception) { null }
                            val newHost = request?.url?.host
                            if (request?.isForMainFrame == true) {
                                if (currentHost != null && newHost != null && !newHost.equals(currentHost, ignoreCase = true)) {
                                    Log.d("EmbedPlayer", "Blocked main frame redirect to external domain: $destUrl")
                                    return true
                                }
                            }
                            return false
                        }

                        @Deprecated("Deprecated in Java")
                        override fun shouldOverrideUrlLoading(view: WebView?, urlStr: String?): Boolean {
                            val destUrl = urlStr ?: return false
                            val lowerUrl = destUrl.lowercase()
                            if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) {
                                return true
                            }
                            val adPatterns = listOf(
                                "popunder", "adsterra", "exoclick", "propellerads", "onclickads",
                                "juicyads", "clickadu", "histats", "doubleclick", "adserver",
                                "adservice", "popads", "popmyads", "ad-delivery", "smartadserver",
                                "bet365", "1xbet", "casino", "poker", "redirect.ad"
                            )
                            if (adPatterns.any { lowerUrl.contains(it) }) {
                                return true
                            }
                            return false
                        }
                    }

                    loadUrl(url)
                }
            },
            update = { webView ->
                webViewInstance = webView
                if (webView.url != url) {
                    webView.loadUrl(url)
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isLoading) {
            CircularProgressIndicator(
                color = Color(0xFFE50914),
                modifier = Modifier.size(50.dp)
            )
        }
    }
}

class WebAppInterface(
    private val onVideoState: (playing: Boolean, currentTime: Double, duration: Double) -> Unit,
    private val onAssistantHealthReport: (status: String, isHealthy: Boolean) -> Unit,
    private val onDirectStreamExtracted: (url: String) -> Unit
) {
    @android.webkit.JavascriptInterface
    fun onVideoState(playing: Boolean, currentTime: Double, duration: Double) {
        onVideoState(playing, currentTime, duration)
    }

    @android.webkit.JavascriptInterface
    fun onHealthReport(status: String, isHealthy: Boolean) {
        onAssistantHealthReport(status, isHealthy)
    }

    @android.webkit.JavascriptInterface
    fun onDirectStreamExtracted(url: String) {
        onDirectStreamExtracted(url)
    }
}

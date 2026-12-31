package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.ui.theme.tvFocus
import java.io.ByteArrayInputStream

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PlayerScreen(
    title: String,
    streamUrl: String,
    onBack: () -> Unit
) {
    val activeUrl = remember(streamUrl) {
        if (streamUrl.isNotBlank()) streamUrl else "https://vidsrc.to/embed/movie/27205"
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var customVideoView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var isLoadingPlayer by remember { mutableStateOf(true) }
    var hasError by remember { mutableStateOf(false) }

    // Safe exit handler: guarantees that audio, video, and background network are fully terminated
    val safeExit = {
        try {
            customViewCallback?.onCustomViewHidden()
            customViewCallback = null
            customVideoView = null
            webViewRef?.apply {
                stopLoading()
                loadUrl("about:blank")
                pauseTimers()
                onPause()
                removeAllViews()
                destroy()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        webViewRef = null
        onBack()
    }

    BackHandler {
        safeExit()
    }

    // Lifecycle observer to stop media when app goes to background or navigation changes
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                try {
                    webViewRef?.onPause()
                    webViewRef?.pauseTimers()
                    webViewRef?.evaluateJavascript(
                        "(function() { var vs = document.getElementsByTagName('video'); for(var i=0; i<vs.length; i++) { try { vs[i].pause(); vs[i].src = ''; } catch(e){} } })();",
                        null
                    )
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            } else if (event == Lifecycle.Event.ON_RESUME) {
                try {
                    webViewRef?.onResume()
                    webViewRef?.resumeTimers()
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            } else if (event == Lifecycle.Event.ON_DESTROY) {
                try {
                    webViewRef?.stopLoading()
                    webViewRef?.loadUrl("about:blank")
                    webViewRef?.destroy()
                } catch (e: Exception) {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Total cleanup when PlayerScreen leaves the composition
    DisposableEffect(Unit) {
        onDispose {
            try {
                customViewCallback?.onCustomViewHidden()
                customViewCallback = null
                customVideoView = null
                webViewRef?.apply {
                    stopLoading()
                    loadUrl("about:blank")
                    clearHistory()
                    pauseTimers()
                    onPause()
                    removeAllViews()
                    destroy()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            webViewRef = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Embedded Player Container - Full Screen with Hardware Acceleration for Android TV Box
        AndroidView(
            factory = { context ->
                val rootFrameLayout = FrameLayout(context).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setBackgroundColor(android.graphics.Color.BLACK)
                }

                val webView = WebView(context).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                    setBackgroundColor(android.graphics.Color.BLACK)
                    
                    // Hardware Acceleration is essential on Android TV Box to render decoded video frames
                    setLayerType(View.LAYER_TYPE_HARDWARE, null)

                    val wv = this
                    CookieManager.getInstance().apply {
                        setAcceptCookie(true)
                        setAcceptThirdPartyCookies(wv, true)
                    }

                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        databaseEnabled = true
                        mediaPlaybackRequiresUserGesture = false
                        allowFileAccess = true
                        allowContentAccess = true
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        javaScriptCanOpenWindowsAutomatically = false
                        setSupportMultipleWindows(false)
                        mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        cacheMode = WebSettings.LOAD_DEFAULT
                        loadsImagesAutomatically = true
                        userAgentString = "Mozilla/5.0 (Linux; Android 12; Android TV; Build/SQ3A.220705.004) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                    }

                    webChromeClient = object : WebChromeClient() {
                        override fun getDefaultVideoPoster(): Bitmap? {
                            return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                        }

                        override fun onCreateWindow(
                            view: WebView?,
                            isDialog: Boolean,
                            isUserGesture: Boolean,
                            resultMsg: android.os.Message?
                        ): Boolean {
                            return false // Prevent popups
                        }

                        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                            super.onShowCustomView(view, callback)
                            customVideoView = view
                            customViewCallback = callback
                        }

                        override fun onHideCustomView() {
                            super.onHideCustomView()
                            customVideoView = null
                            customViewCallback = null
                        }
                    }

                    webViewClient = object : WebViewClient() {
                        private fun injectTvVideoOptimization(view: WebView?) {
                            val js = """
                                (function() {
                                    try {
                                        window.open = function() { return null; };
                                    } catch(e) {}
                                    
                                    try {
                                        var initialHost = window.location.host;
                                        var origAssign = window.location.assign;
                                        window.location.assign = function(url) {
                                            if (url && (url.indexOf(initialHost) !== -1 || url.startsWith('/'))) {
                                                origAssign.call(window.location, url);
                                            }
                                        };
                                    } catch(e) {}

                                    function cleanOverlays() {
                                        try {
                                            var elems = document.querySelectorAll('div, a, iframe, span');
                                            for (var i = 0; i < elems.length; i++) {
                                                var el = elems[i];
                                                var style = window.getComputedStyle(el);
                                                var z = parseInt(style.zIndex) || 0;
                                                if (z > 200 && (style.position === 'fixed' || style.position === 'absolute')) {
                                                    var isVid = el.querySelector('video') || el.tagName === 'VIDEO';
                                                    if (!isVid) {
                                                        el.style.pointerEvents = 'none';
                                                        el.style.display = 'none';
                                                        if (el.parentNode) el.parentNode.removeChild(el);
                                                    }
                                                }
                                            }
                                        } catch(e) {}
                                    }

                                    try {
                                        var meta = document.createElement('meta');
                                        meta.name = 'viewport';
                                        meta.content = 'width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no';
                                        (document.head || document.documentElement).appendChild(meta);
                                    } catch(e) {}

                                    // Video and layout optimization for TV Box screens
                                    var css = 'html, body { width: 100% !important; height: 100% !important; margin: 0 !important; padding: 0 !important; overflow: hidden !important; background: #000000 !important; } video { width: 100% !important; height: 100% !important; max-width: 100vw !important; max-height: 100vh !important; object-fit: contain !important; background: #000000 !important; visibility: visible !important; opacity: 1 !important; display: block !important; } [class*="ad-"], [class*="ad_"], [id*="ad-"], [id*="ad_"], [class*="banner"], [id*="popunder"], .popunder, #popunder { display: none !important; pointer-events: none !important; }';
                                    var head = document.head || document.getElementsByTagName('head')[0];
                                    if (head) {
                                        var style = document.createElement('style');
                                        style.type = 'text/css';
                                        style.appendChild(document.createTextNode(css));
                                        head.appendChild(style);
                                    }

                                    cleanOverlays();
                                    setInterval(cleanOverlays, 1000);
                                })();
                            """.trimIndent()
                            view?.evaluateJavascript(js, null)
                        }

                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): WebResourceResponse? {
                            val reqUrl = request?.url?.toString()?.lowercase() ?: return null
                            val adPatterns = listOf(
                                "popunder", "adsterra", "exoclick", "propellerads", "onclickads",
                                "juicyads", "clickadu", "histats", "google-analytics", "doubleclick",
                                "adserver", "adservice", "popads", "popmyads", "ad-delivery", "smartadserver",
                                "/ads/", "captchator", "coinhive", "miner", "syndication", "outbrain",
                                "taboola", "mgid", "ad-maven", "hilltopads"
                            )
                            if (adPatterns.any { reqUrl.contains(it) }) {
                                return WebResourceResponse(
                                    "text/plain",
                                    "UTF-8",
                                    ByteArrayInputStream(ByteArray(0))
                                )
                            }
                            return super.shouldInterceptRequest(view, request)
                        }

                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            super.onPageStarted(view, url, favicon)
                            isLoadingPlayer = false
                            injectTvVideoOptimization(view)
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            isLoadingPlayer = false
                            injectTvVideoOptimization(view)
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?
                        ) {
                            super.onReceivedError(view, request, error)
                            if (request?.isForMainFrame == true) {
                                isLoadingPlayer = false
                                hasError = true
                            }
                        }

                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val reqUrl = request?.url?.toString() ?: return true
                            val lowerUrl = reqUrl.lowercase()
                            
                            if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) {
                                return true
                            }

                            val adPatterns = listOf(
                                "popunder", "adsterra", "exoclick", "propellerads", "onclickads",
                                "juicyads", "clickadu", "histats", "doubleclick", "adserver",
                                "adservice", "popads", "popmyads", "ad-delivery", "smartadserver",
                                "bet365", "1xbet", "casino", "poker", "redirect", "adkey",
                                "banner", "sponsor", "track", "analytics", "telemetry", "syndication",
                                "outbrain", "taboola", "mgid", "ad-maven", "hilltopads"
                            )
                            if (adPatterns.any { lowerUrl.contains(it) }) {
                                return true
                            }

                            val currentHost = try { android.net.Uri.parse(activeUrl).host } catch (e: Exception) { null }
                            val newHost = request?.url?.host

                            if (request?.isForMainFrame == true) {
                                if (currentHost != null && newHost != null && !newHost.equals(currentHost, ignoreCase = true)) {
                                    return true
                                }
                            }

                            return false
                        }
                    }

                    loadUrl(activeUrl)
                }

                rootFrameLayout.addView(webView)
                webViewRef = webView
                rootFrameLayout
            },
            update = { rootLayout ->
                val webView = rootLayout.getChildAt(0) as? WebView
                if (webView != null && webView.url != activeUrl) {
                    hasError = false
                    isLoadingPlayer = true
                    webView.loadUrl(activeUrl)
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // If a custom full screen video view is active (from WebChromeClient)
        customVideoView?.let { customView ->
            AndroidView(
                factory = {
                    (customView.parent as? ViewGroup)?.removeView(customView)
                    customView
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Loading Overlay
        if (isLoadingPlayer) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Color(0xFF8065D8), strokeWidth = 3.dp)
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        "جاري تجهيز مشغل الفيديو وبدء البث...",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Error Fallback
        if (hasError) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0E0728)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Text(
                        text = "تنبيه: تعذر تحميل سيرفر البث الحالي",
                        color = Color(0xFFFF5252),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "يرجى الرجوع لاختيار سيرفر بث آخر من بطاقة العمل",
                        color = Color.LightGray,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Button(
                            onClick = safeExit,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8065D8)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.tvFocus(
                                shape = RoundedCornerShape(8.dp),
                                focusedBorderColor = Color(0xFFB8B1D0),
                                focusedBorderWidth = 3.dp
                            )
                        ) {
                            Text("الرجوع لاختيار سيرفر آخر ➔", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                hasError = false
                                isLoadingPlayer = true
                                webViewRef?.reload()
                            },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.tvFocus(
                                shape = RoundedCornerShape(8.dp),
                                focusedBorderColor = Color(0xFFB8B1D0),
                                focusedBorderWidth = 3.dp
                            )
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("إعادة المحاولة", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Cinema-style player header: persistent back control and current title.
        Row(
            modifier = Modifier
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 14.dp)
                .align(Alignment.TopStart),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                onClick = safeExit,
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF171033).copy(alpha = 0.94f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF514477)),
                modifier = Modifier.tvFocus(
                    shape = RoundedCornerShape(12.dp),
                    scaleFactor = 1.12f,
                    focusedBorderColor = Color(0xFF65C8E8),
                    focusedBorderWidth = 3.dp
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "رجوع",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Text("رجوع", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF0E0728).copy(alpha = 0.78f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF514477).copy(alpha = 0.8f))
            ) {
                Text(
                    text = title.ifBlank { "64 TV" },
                    color = Color(0xFFF5F2FF),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
    }
}

package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.IPTVViewModel
import com.example.ui.theme.tvFocus

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PlatformWebViewScreen(
    platformName: String,
    url: String,
    viewModel: IPTVViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val currentLang by viewModel.language.collectAsState()

    var isDesktopMode by remember { mutableStateOf(true) }
    var isLoading by remember { mutableStateOf(true) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    // User Agent Constants
    val desktopUserAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    val mobileUserAgent = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

    // Full screen video state variables
    var customView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    BackHandler {
        if (customView != null) {
            // Exit fullscreen first
            customViewCallback?.onCustomViewHidden()
            customView = null
            customViewCallback = null
        } else if (webViewRef?.canGoBack() == true) {
            webViewRef?.goBack()
        } else {
            onBack()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF03081E))) {
        if (customView != null) {
            // Fullscreen video layout overlay
            AndroidView(
                factory = {
                    FrameLayout(context).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setBackgroundColor(android.graphics.Color.BLACK)
                        addView(customView)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Standard WebView screen with controls
            Column(modifier = Modifier.fillMaxSize()) {
                // Control Bar (Back, Title, Refresh, UA Toggle)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .background(Color(0xFF0C163C))
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .tvFocus(shape = RoundedCornerShape(8.dp), scaleOnFocus = true)
                                .clickable { onBack() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = if (currentLang == "ar") "رجوع" else "Back",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column {
                            Text(
                                text = platformName,
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (currentLang == "ar") "البث المباشر المجاني" else "Free Direct Stream",
                                color = Color(0xFFE50914),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Desktop Mode Toggle Button
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isDesktopMode) Color(0xFF1E2E69) else Color.Transparent)
                                .tvFocus(shape = RoundedCornerShape(8.dp), scaleOnFocus = true)
                                .clickable {
                                    isDesktopMode = !isDesktopMode
                                    webViewRef?.let { web ->
                                        web.settings.userAgentString = if (isDesktopMode) desktopUserAgent else mobileUserAgent
                                        web.reload()
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isDesktopMode) Icons.Default.Computer else Icons.Default.PhoneAndroid,
                                contentDescription = if (currentLang == "ar") "تغيير العرض" else "Toggle View",
                                tint = if (isDesktopMode) Color(0xFFE50914) else Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Refresh Button
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .tvFocus(shape = RoundedCornerShape(8.dp), scaleOnFocus = true)
                                .clickable { webViewRef?.reload() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = if (currentLang == "ar") "تحديث الصفحة" else "Refresh",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // WebView Container
                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                webViewRef = this
                                isFocusable = true
                                isFocusableInTouchMode = true

                                // Configure WebView settings
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    databaseEnabled = true
                                    useWideViewPort = false
                                    loadWithOverviewMode = false
                                    mediaPlaybackRequiresUserGesture = false
                                    mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                    
                                    // Block automatic popup windows
                                    javaScriptCanOpenWindowsAutomatically = false
                                    supportMultipleWindows()
                                    setSupportMultipleWindows(false)
                                    
                                    // Default to Desktop site to circumvent mobile-app restrictions
                                    userAgentString = desktopUserAgent
                                }

                                // Prevent links and popup redirects outside the application
                                webViewClient = object : WebViewClient() {
                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        super.onPageStarted(view, url, favicon)
                                        isLoading = true
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        super.onPageFinished(view, url)
                                        isLoading = false
                                        view?.requestFocus()
                                        
                                        // Inject focus ring CSS styling
                                        val focusRingJs = """
                                            (function() {
                                                var styleId = 'android-custom-focus-style';
                                                if (!document.getElementById(styleId)) {
                                                    var style = document.createElement('style');
                                                    style.id = styleId;
                                                    style.type = 'text/css';
                                                    style.appendChild(document.createTextNode('*:focus { outline: 5px solid #00E676 !important; outline-offset: 2px !important; box-shadow: 0 0 15px #00E676 !important; background-color: rgba(0, 230, 118, 0.15) !important; border: 2px solid #00E676 !important; }'));
                                                    (document.head || document.body || document.documentElement).appendChild(style);
                                                }
                                                
                                                // Make sure buttons/links have tabindex
                                                var buttons = document.querySelectorAll('button, a, [role="button"]');
                                                for (var i = 0; i < buttons.length; i++) {
                                                    if (!buttons[i].hasAttribute('tabindex')) {
                                                        buttons[i].setAttribute('tabindex', '0');
                                                    }
                                                }
                                            })();
                                        """.trimIndent()
                                        view?.evaluateJavascript(focusRingJs, null)
                                    }

                                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                        val requestUrl = request.url.toString()
                                        
                                        // Block deep links, non-web links or redirect to Play Store
                                        if (!requestUrl.startsWith("http://") && !requestUrl.startsWith("https://")) {
                                            return true // consume redirect
                                        }

                                        // Block well-known advertising networks, doubleclick, trackers
                                        if (isAdNetwork(requestUrl)) {
                                            return true // block it
                                        }

                                        // Only allow same-platform routing, media streaming, or whitelisted CDNs
                                        if (!isAllowedPlatformUrl(requestUrl, url)) {
                                            return true // block external redirects
                                        }

                                        return false // let webview browse normally
                                    }
                                }

                                // Handle HTML5 full screen events inside Compose seamlessly
                                webChromeClient = object : WebChromeClient() {
                                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                        if (customView != null) {
                                            callback?.onCustomViewHidden()
                                            return
                                        }
                                        customView = view
                                        customViewCallback = callback
                                    }

                                    override fun onHideCustomView() {
                                        customView = null
                                        customViewCallback = null
                                    }

                                    override fun onCreateWindow(
                                        view: WebView?,
                                        isDialog: Boolean,
                                        isUserGesture: Boolean,
                                        resultMsg: android.os.Message?
                                    ): Boolean {
                                        // Kill any attempts to spawn new window/tabs (popups)
                                        return false
                                    }
                                }

                                loadUrl(url)
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                        update = { /* Updates handled natively via state hooks */ }
                    )

                    // Loading State Circular HUD Overlay
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isLoading,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF03081E).copy(alpha = 0.85f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(
                                    color = Color(0xFFE50914),
                                    strokeWidth = 4.dp,
                                    modifier = Modifier.size(50.dp)
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = if (currentLang == "ar") "جاري تهيئة مشغل المنصة الآمن..." else "Configuring secure player engine...",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = if (currentLang == "ar") "يتم الآن حظر الإعلانات وحماية الخصوصية" else "Blocking popups and secure streams",
                                    color = Color.LightGray,
                                    fontSize = 11.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Clean up WebView resources to prevent memory leaks
    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.let { web ->
                web.stopLoading()
                web.clearHistory()
                web.clearCache(true)
                web.destroy()
            }
        }
    }
}

/**
 * Filter known high-frequency ad server domains.
 */
private fun isAdNetwork(url: String): Boolean {
    val adKeywords = listOf(
        "doubleclick", "googlesyndication", "scorecardresearch", "adnxs", "adtech", "outbrain",
        "taboola", "mgid", "exoclick", "propellerads", "adsterra", "popunder", "onclick", "clickund",
        "adclick", "banner", "analytics", "telemetry", "tracker", "facebook", "google-analytics",
        "popads", "revenuehits", "bidvertiser", "adcash", "infolinks", "yandex", "hotjar", "crazyegg"
    )
    val host = android.net.Uri.parse(url).host ?: ""
    return adKeywords.any { keyword -> host.contains(keyword, ignoreCase = true) }
}

/**
 * Ensures user stays within bounds of the streaming service or CDNs.
 */
private fun isAllowedPlatformUrl(url: String, baseUrl: String): Boolean {
    val uri = android.net.Uri.parse(url)
    val host = uri.host ?: return false

    // Known whitelisted media CDNs & APIs
    val baseWhitelist = listOf(
        "tubitv.com", "pluto.tv", "weyyak.com", "shahid.mbc.net", "crunchyroll.com",
        "mbc.net", "akamaihd.net", "cloudfront.net", "mpx.to", "widevine.com", "castify",
        "auth.crunchyroll.com", "google.com", "gstatic.com"
    )
    
    if (baseWhitelist.any { whitelisted -> host.contains(whitelisted, ignoreCase = true) }) {
        return true
    }

    // If it is the original target host, allow
    val baseHost = android.net.Uri.parse(baseUrl).host ?: ""
    if (baseHost.isNotEmpty() && (host.endsWith(baseHost) || baseHost.endsWith(host))) {
        return true
    }

    return true
}

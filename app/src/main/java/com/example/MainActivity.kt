package com.example

import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.data.PlaylistItem
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.onKeyEvent
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.ui.IPTVViewModel
import com.example.ui.screens.CategoryListScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.MediaHomeScreen
import com.example.ui.screens.PlatformWebViewScreen
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.AdError

sealed class AppScreen {
    object Dashboard : AppScreen()
    data class MediaHome(val category: String = "ALL") : AppScreen()
    data class MediaDetails(val media: com.example.data.MediaModel) : AppScreen()
    data class CategoryList(val category: String) : AppScreen()
    object Settings : AppScreen()
    object Login : AppScreen()
    object AdminPanel : AppScreen()
    data class PlatformWebView(val platformName: String, val url: String) : AppScreen()
    data class Player(
        val title: String,
        val streamUrl: String
    ) : AppScreen()
}

class MainActivity : com.lagradost.cloudstream3.MainActivity() {
    
    // Instantiate our shared IPTV Business Logic ViewModel
    private val viewModel: IPTVViewModel by viewModels()

    private var mInterstitialAd: InterstitialAd? = null
    private var isLiveSectionAdShown = false

    private fun loadInterstitialAd() {
        try {
            val adRequest = AdRequest.Builder().build()
            InterstitialAd.load(
                this,
                "ca-app-pub-9689141397248665/6148703422",
                adRequest,
                object : InterstitialAdLoadCallback() {
                    override fun onAdFailedToLoad(adError: LoadAdError) {
                        // Fallback to Google AdMob Test Interstitial ID to ensure ads are visible in emulator/test devices
                        val testAdRequest = AdRequest.Builder().build()
                        InterstitialAd.load(
                            this@MainActivity,
                            "ca-app-pub-3940256099942544/1033173712",
                            testAdRequest,
                            object : InterstitialAdLoadCallback() {
                                override fun onAdFailedToLoad(err: LoadAdError) {
                                    mInterstitialAd = null
                                }
                                override fun onAdLoaded(interstitialAd: InterstitialAd) {
                                    mInterstitialAd = interstitialAd
                                }
                            }
                        )
                    }

                    override fun onAdLoaded(interstitialAd: InterstitialAd) {
                        mInterstitialAd = interstitialAd
                    }
                }
            )
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun showInterstitialAd(
        onLoadingState: (Boolean) -> Unit,
        onAdDismissed: () -> Unit
    ) {
        if (isLiveSectionAdShown) {
            onAdDismissed()
            return
        }

        val ad = mInterstitialAd
        if (ad != null) {
            var adStartTime = System.currentTimeMillis()
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    mInterstitialAd = null
                    val durationPlayed = System.currentTimeMillis() - adStartTime
                    if (durationPlayed < 6000) {
                        // User pressed Back to dismiss AdMob ad prematurely! Block entry & demand full ad completion!
                        android.widget.Toast.makeText(
                            this@MainActivity,
                            if (viewModel.language.value == "ar") "عذراً، يجب مشاهدة الإعلان كاملاً للدخول!" else "Sorry, you must watch the full ad to enter!",
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                        loadInterstitialAd()
                    } else {
                        isLiveSectionAdShown = true
                        loadInterstitialAd()
                        onAdDismissed()
                    }
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    mInterstitialAd = null
                    loadInterstitialAd()
                    isLiveSectionAdShown = true
                    onAdDismissed()
                }
            }
            adStartTime = System.currentTimeMillis()
            ad.show(this)
        } else {
            // Ad is not loaded yet! Show loading state and load it on-the-fly.
            onLoadingState(true)
            
            var jobCompleted = false
            val handler = android.os.Handler(android.os.Looper.getMainLooper())
            val timeoutRunnable = Runnable {
                if (!jobCompleted) {
                    jobCompleted = true
                    onLoadingState(false)
                    isLiveSectionAdShown = true
                    onAdDismissed()
                }
            }
            handler.postDelayed(timeoutRunnable, 6000)

            val adRequest = AdRequest.Builder().build()
            InterstitialAd.load(
                this,
                "ca-app-pub-9689141397248665/6148703422",
                adRequest,
                object : InterstitialAdLoadCallback() {
                    override fun onAdFailedToLoad(adError: LoadAdError) {
                        val testAdRequest = AdRequest.Builder().build()
                        InterstitialAd.load(
                            this@MainActivity,
                            "ca-app-pub-3940256099942544/1033173712",
                            testAdRequest,
                            object : InterstitialAdLoadCallback() {
                                override fun onAdFailedToLoad(err: LoadAdError) {
                                    handler.removeCallbacks(timeoutRunnable)
                                    if (!jobCompleted) {
                                        jobCompleted = true
                                        mInterstitialAd = null
                                        onLoadingState(false)
                                        isLiveSectionAdShown = true
                                        onAdDismissed()
                                    }
                                }

                                override fun onAdLoaded(interstitialAd: InterstitialAd) {
                                    handler.removeCallbacks(timeoutRunnable)
                                    if (!jobCompleted) {
                                        jobCompleted = true
                                        mInterstitialAd = interstitialAd
                                        onLoadingState(false)
                                        showInterstitialAd(onLoadingState, onAdDismissed)
                                    }
                                }
                            }
                        )
                    }

                    override fun onAdLoaded(interstitialAd: InterstitialAd) {
                        handler.removeCallbacks(timeoutRunnable)
                        if (!jobCompleted) {
                            jobCompleted = true
                            mInterstitialAd = interstitialAd
                            onLoadingState(false)
                            showInterstitialAd(onLoadingState, onAdDismissed)
                        }
                    }
                }
            )
        }
    }

    override fun onResume() {
        super.onResume()
    }

    // Triggering a fresh build and redeployment to unfreeze and restart the emulator container.
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.lagradost.cloudstream3.MainActivity.activity = this
        
        // Force the application to launch and lock in horizontal landscape layout as requested
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        
        // Prevent screen from turning off or dimming while using this IPTV app (Keep Screen On)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        
        enableEdgeToEdge()

        // System bars and immersive mode are dynamically controlled inside the Compose content view
        // to prevent keyboard (IME) conflicts and UI freezes when inputting text.
        
        // Initialize Mobile Ads SDK and load interstitial ad deferred to background to prevent main thread blocking
        lifecycleScope.launch(Dispatchers.Default) {
            try {
                delay(1500) // Let the splash screen render instantly first
                MobileAds.initialize(this@MainActivity) {
                    runOnUiThread {
                        loadInterstitialAd()
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("MainActivity", "MobileAds init skipped: ${com.sixtyfourtv.cloudstream.runtime.PluginLogSanitizer.redact(e.message.orEmpty())}")
            }
        }
        
        setContent {
            MyApplicationTheme {
                val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
                val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
                val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()

                val context = androidx.compose.ui.platform.LocalContext.current
                val securityThreatDetected by viewModel.isSecurityThreatActive.collectAsState()

                var isOffline by remember { mutableStateOf(false) }
                var isCheckingConnectivity by remember { mutableStateOf(false) }

                androidx.compose.runtime.DisposableEffect(context) {
                    com.example.util.NetworkUtils.startMonitoring(context)
                    onDispose {
                        com.example.util.NetworkUtils.stopMonitoring(context)
                    }
                }

                val systemNetworkAvailable by com.example.util.NetworkUtils.isNetworkAvailable.collectAsState()

                // Continuous background network validation
                androidx.compose.runtime.LaunchedEffect(systemNetworkAvailable) {
                    if (!systemNetworkAvailable) {
                        isOffline = true
                    } else {
                        isCheckingConnectivity = true
                        val hasRealNet = com.example.util.NetworkUtils.checkRealInternetAccess()
                        isOffline = !hasRealNet
                        isCheckingConnectivity = false
                    }
                }

                // Background periodic re-check loop when offline
                androidx.compose.runtime.LaunchedEffect(isOffline) {
                    if (isOffline) {
                        while (isOffline) {
                            kotlinx.coroutines.delay(4000)
                            if (com.example.util.NetworkUtils.isConnected(context)) {
                                val hasRealNet = com.example.util.NetworkUtils.checkRealInternetAccess()
                                if (hasRealNet) {
                                    isOffline = false
                                }
                            }
                        }
                    }
                }

                val handleRetryConnection: () -> Unit = {
                    coroutineScope.launch {
                        isCheckingConnectivity = true
                        delay(600)
                        val hasNet = com.example.util.NetworkUtils.isConnected(context)
                        if (hasNet) {
                            val hasRealNet = com.example.util.NetworkUtils.checkRealInternetAccess()
                            isOffline = !hasRealNet
                        } else {
                            isOffline = true
                        }
                        isCheckingConnectivity = false
                    }
                }

                var showSplash by remember { mutableStateOf(true) }
                var isAdLoading by remember { mutableStateOf(false) }
                var pendingCategoryToNavigate by remember { mutableStateOf<String?>(null) }
                val isUserLoggedIn by viewModel.isLoggedIn.collectAsState()
                val isAdminAuthenticated by viewModel.isAdminAuthenticated.collectAsState()

                // In-memory navigation backstack manager using atomic state transitions
                val activeUsername by viewModel.username.collectAsState()

                var navigationStack by remember {
                    mutableStateOf<List<AppScreen>>(
                        if (isUserLoggedIn) {
                            if (isAdminAuthenticated) {
                                listOf(AppScreen.Dashboard, AppScreen.AdminPanel)
                            } else {
                                listOf(AppScreen.Dashboard)
                            }
                        } else {
                            listOf(AppScreen.Login)
                        }
                    )
                }

                // Load enabled CS3 plugins once at app startup so Movies/Series are not
                // dependent on visiting Admin Room or manually refreshing a shelf.
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    viewModel.loadSelectedContentOnce(forceRefresh = false).join()
                }

                // Admin sessions also publish the freshly loaded CS3 movie/series metadata
                // through the dedicated runtime-sync endpoint (the legacy JSON sync skips CS3).
                androidx.compose.runtime.LaunchedEffect(isAdminAuthenticated) {
                    if (isAdminAuthenticated) {
                        viewModel.loadSelectedContentOnce(forceRefresh = false).join()
                        viewModel.syncInstalledMediaPluginsToSupabase()
                    }
                }

                // Automatically synchronize navigation flow with login status securely
                androidx.compose.runtime.LaunchedEffect(isUserLoggedIn, isAdminAuthenticated, activeUsername) {
                    if (isUserLoggedIn) {
                        if (isAdminAuthenticated) {
                            if (!navigationStack.contains(AppScreen.AdminPanel)) {
                                navigationStack = listOf(AppScreen.Dashboard, AppScreen.AdminPanel)
                            }
                        } else {
                            if (navigationStack.size == 1 && navigationStack.first() is AppScreen.Login) {
                                navigationStack = listOf(AppScreen.Dashboard)
                            }
                        }
                    } else {
                        navigationStack = listOf(AppScreen.Login)
                    }
                }

                val currentScreen = navigationStack.lastOrNull() ?: if (isUserLoggedIn) AppScreen.Dashboard else AppScreen.Login

                // Automatically synchronize context-aware category with the current active screen
                androidx.compose.runtime.LaunchedEffect(currentScreen) {
                    com.example.util.AppDiagnostics.setCurrentScreen(currentScreen::class.simpleName ?: "Unknown")
                    if (currentScreen is AppScreen.Dashboard) {
                        viewModel.selectCategory("DASHBOARD")
                    } else if (currentScreen is AppScreen.CategoryList) {
                        viewModel.selectCategory(currentScreen.category)
                    }
                }

                val nowPlaying by viewModel.nowPlaying.collectAsState()
                val nowPlayingStreamLink by viewModel.nowPlayingStreamLink.collectAsState()
                val nowPlayingStreamLinks by viewModel.nowPlayingStreamLinks.collectAsState()
                val supabaseLiveChannels by viewModel.supabaseLiveChannels.collectAsState()
                var liveViewerCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
                var viewerCountsAvailable by remember { mutableStateOf(false) }

                // Viewer counts are fetched only in the manager app and shown only in its live player.
                androidx.compose.runtime.LaunchedEffect(isAdminAuthenticated) {
                    if (!isAdminAuthenticated) {
                        liveViewerCounts = emptyMap()
                        viewerCountsAvailable = false
                        return@LaunchedEffect
                    }
                    val viewerRepository = com.example.data.SupabaseViewerCountsRepository()
                    while (true) {
                        viewerRepository.fetchCounts(viewModel.adminAccessToken().orEmpty())
                            .onSuccess {
                                liveViewerCounts = it
                                viewerCountsAvailable = true
                            }
                            .onFailure { viewerCountsAvailable = false }
                        delay(20_000)
                    }
                }

                // Dynamically manage immersive mode and system bars visibility
                // Always force hiding the status/navigation system bars for full immersive cinematic display.
                androidx.compose.runtime.LaunchedEffect(nowPlaying, currentScreen) {
                    val windowInsetsController = WindowCompat.getInsetsController(window, window.decorView)
                    windowInsetsController.hide(WindowInsetsCompat.Type.systemBars())
                    windowInsetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
                var lastActiveChannel by remember { mutableStateOf<PlaylistItem?>(null) }
                if (nowPlaying != null) {
                    lastActiveChannel = nowPlaying
                }
                val activeViewerChannelId = remember(lastActiveChannel?.id, supabaseLiveChannels) {
                    val catalogChannel = lastActiveChannel?.let { active ->
                        supabaseLiveChannels.firstOrNull { it.id == active.id }
                    }
                    catalogChannel?.url
                        ?.takeIf { it.startsWith("64tv://channel/") }
                        ?.removePrefix("64tv://channel/")
                        ?.substringBefore('?')
                        ?.takeIf { it.matches(Regex("[0-9a-fA-F-]{36}")) }
                }
                val activeViewerCount = if (isAdminAuthenticated && viewerCountsAvailable && activeViewerChannelId != null) {
                    liveViewerCounts[activeViewerChannelId] ?: 0
                } else null
                val completeList by viewModel.pagedAndFilteredItems.collectAsState()

                val isUpdateRequired by viewModel.isUpdateRequired.collectAsState()
                val updateMessage by viewModel.updateMessage.collectAsState()
                val updateDownloadUrl by viewModel.updateDownloadUrl.collectAsState()
                val isDownloadingUpdate by viewModel.isDownloadingUpdate.collectAsState()
                val downloadProgress by viewModel.downloadProgress.collectAsState()
                val downloadStatusText by viewModel.downloadStatusText.collectAsState()
                val downloadedBytesText by viewModel.downloadedBytesText.collectAsState()
                val downloadError by viewModel.downloadError.collectAsState()

                var lastNavTime by remember { mutableStateOf(0L) }

                val performBackNavigation: () -> Unit = {
                    val currentTime = System.currentTimeMillis()
                    if (currentTime - lastNavTime >= 300L) {
                        lastNavTime = currentTime
                        focusManager.clearFocus()
                        keyboardController?.hide()

                        if (nowPlaying != null) {
                            viewModel.setNowPlaying(null)
                        } else if (navigationStack.size > 1) {
                            val currentTop = navigationStack.lastOrNull()
                            val previousScreen = navigationStack.getOrNull(navigationStack.size - 2)
                            if (previousScreen is AppScreen.Login && isUserLoggedIn) {
                                navigationStack = listOf(AppScreen.Dashboard)
                            } else {
                                navigationStack = navigationStack.dropLast(1)
                            }
                            if (currentTop is AppScreen.AdminPanel) {
                                viewModel.refreshAllActiveAddons()
                            }
                        }
                    }
                }

                // Intercept back button triggers (Physical key, navigation gesture, or system back)
                // If video is playing, back closes it. If deep in screens, back navigates up.
                BackHandler(enabled = nowPlaying != null || navigationStack.size > 1) {
                    performBackNavigation()
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    if (isUpdateRequired) {
                        BackHandler(enabled = true) { /* Mandatory update cannot be dismissed */ }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF030718))
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .widthIn(max = 500.dp)
                                    .background(Color(0xFF0C163C).copy(alpha = 0.98f), RoundedCornerShape(18.dp))
                                    .border(1.5.dp, Color(0xFFFFD700).copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                                    .padding(28.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFFFD700).copy(alpha = 0.14f))
                                        .border(1.5.dp, Color(0xFFFFD700), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Download,
                                        contentDescription = null,
                                        tint = Color(0xFFFFD700),
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(18.dp))
                                Text(
                                    text = if (viewModel.language.value == "ar") "تحديث إجباري جديد متاح" else "New Mandatory Update Available",
                                    color = Color.White,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = updateMessage.ifEmpty {
                                        if (viewModel.language.value == "ar")
                                            "يتوفر إصدار جديد من التطبيق. اضغط على تحديث الآن للتحميل والتثبيت المباشر من داخل التطبيق."
                                        else
                                            "Please upgrade the application to the latest version to continue."
                                    },
                                    color = Color(0xFFCBD5E1),
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(24.dp))

                                if (isDownloadingUpdate) {
                                    val percent = (downloadProgress * 100).toInt().coerceIn(0, 100)
                                    Text(
                                        text = if (downloadStatusText.isNotBlank()) {
                                            if (percent > 0) "$downloadStatusText ($percent%)" else downloadStatusText
                                        } else {
                                            if (viewModel.language.value == "ar") "جاري تحميل التحديث... $percent%" else "Downloading update... $percent%"
                                        },
                                        color = Color(0xFFFFD700),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                    if (downloadedBytesText.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = downloadedBytesText,
                                            color = Color(0xFF94A3B8),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                    LinearProgressIndicator(
                                        progress = { downloadProgress.coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(10.dp)
                                            .clip(RoundedCornerShape(6.dp)),
                                        color = Color(0xFFFFD700),
                                        trackColor = Color(0xFF1E2E69)
                                    )
                                } else {
                                    Button(
                                        onClick = {
                                            viewModel.downloadAndInstallApk(updateDownloadUrl)
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD700)),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Download,
                                            contentDescription = null,
                                            tint = Color(0xFF0A1228),
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = if (viewModel.language.value == "ar") "تحديث الآن" else "Update Now",
                                            color = Color(0xFF0A1228),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp
                                        )
                                    }
                                }

                                downloadError?.let { err ->
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Text(
                                        text = err,
                                        color = Color(0xFFFF5252),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Button(
                                        onClick = {
                                            try {
                                                val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(updateDownloadUrl))
                                                startActivity(intent)
                                            } catch (_: Exception) {
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE2E8F0)),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                    ) {
                                        Text(
                                            text = if (viewModel.language.value == "ar") "تنزيل يدوي عبر المتصفح" else "Download Manually via Browser",
                                            color = Color(0xFF0A1228),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // 1. Core Screen Workspace Routing
                        val isPlayingActive = nowPlaying != null
                        AnimatedContent(
                            targetState = currentScreen,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (isPlayingActive) {
                                        Modifier
                                            .focusProperties { canFocus = false }
                                            .onKeyEvent { true } // Consume all events to prevent them from bubbling up to background elements
                                    } else {
                                        Modifier
                                    }
                                ),
                            transitionSpec = {
                                // Cinematic page motion: directional horizontal travel, soft fade,
                                // and a restrained depth change rather than an abrupt screen swap.
                                (slideInHorizontally(
                                    animationSpec = tween(durationMillis = 260)
                                ) { fullWidth -> fullWidth / 3 } +
                                    fadeIn(animationSpec = tween(durationMillis = 220)) +
                                    scaleIn(initialScale = 0.975f, animationSpec = tween(durationMillis = 260)))
                                    .togetherWith(
                                        slideOutHorizontally(
                                            animationSpec = tween(durationMillis = 230)
                                        ) { fullWidth -> -fullWidth / 4 } +
                                            fadeOut(animationSpec = tween(durationMillis = 190)) +
                                            scaleOut(targetScale = 1.015f, animationSpec = tween(durationMillis = 230))
                                    )
                            },
                            label = "64tv_screen_transition"
                        ) { screen ->
                            when (screen) {
                                is AppScreen.Dashboard -> {
                                    DashboardScreen(
                                        viewModel = viewModel,
                                        onNavigateToCategory = { category ->
                                            if (category == "MEDIA_HOME" || category == "MOVIE" || category == "SERIES" || category == "ANIME") {
                                                navigationStack = navigationStack + AppScreen.MediaHome(category)
                                            } else if (category == "LIVE" || category == "FAVORITES") {
                                                viewModel.selectCategory(category)
                                                navigationStack = navigationStack + AppScreen.CategoryList(category)
                                            }
                                        },
                                        onNavigateToSettings = {
                                            navigationStack = navigationStack + AppScreen.Settings
                                        },
                                        onNavigateToLogin = {
                                            navigationStack = navigationStack + AppScreen.Login
                                        },
                                        onOpenMediaDetails = { media ->
                                            navigationStack = navigationStack + AppScreen.MediaDetails(media)
                                        },
                                         isAdminAuthenticated = isAdminAuthenticated,
                                         onNavigateToAdmin = {
                                             if (isAdminAuthenticated) {
                                                 navigationStack = navigationStack + AppScreen.AdminPanel
                                             }
                                         }
                                    )
                                }
                                is AppScreen.MediaHome -> {
                                    val isSeriesRoute = screen.category.equals("SERIES", ignoreCase = true) ||
                                        screen.category.equals("TV", ignoreCase = true)
                                    val isMovieRoute = screen.category.equals("MOVIE", ignoreCase = true) ||
                                        screen.category.equals("MOVIES", ignoreCase = true)
                                    val addonSectionKey = if (isSeriesRoute) "series" else "movies"
                                    val movieAddons by viewModel.movieAddonSections.collectAsState()
                                    val seriesAddons by viewModel.seriesAddonSections.collectAsState()
                                    val pluginMovies by viewModel.pluginMovies.collectAsState()
                                    val pluginSeries by viewModel.pluginSeries.collectAsState()
                                    val sectionAddons = when {
                                        isSeriesRoute -> seriesAddons
                                        isMovieRoute -> movieAddons
                                        else -> (movieAddons + seriesAddons).distinctBy { it.addon.id }
                                    }
                                    val sectionPluginItems = when {
                                        isSeriesRoute -> pluginSeries
                                        isMovieRoute -> pluginMovies
                                        else -> (pluginMovies + pluginSeries).distinctBy { it.id }
                                    }
                                    LaunchedEffect(screen.category) {
                                        if (isSeriesRoute || !isMovieRoute) {
                                            viewModel.loadAddonsForSection("series", forceRefresh = false)
                                        }
                                        if (isMovieRoute || !isSeriesRoute) {
                                            viewModel.loadAddonsForSection("movies", forceRefresh = false)
                                        }
                                    }
                                    MediaHomeScreen(
                                        initialCategory = screen.category,
                                        onMediaClick = { media ->
                                            navigationStack = navigationStack + AppScreen.MediaDetails(media)
                                        },
                                        onPlayMedia = { media ->
                                            viewModel.playPluginItem(
                                                com.example.data.PlaylistItem(
                                                    id = media.id.hashCode(),
                                                    title = media.title,
                                                    url = media.streamVideoUrl,
                                                    logoUrl = media.posterUrl,
                                                    category = if (media.type == "series") "SERIES" else "MOVIE"
                                                )
                                            )
                                        },
                                        onSearchClick = {
                                            viewModel.setSearchActive(true)
                                        },
                                        onProfileClick = {
                                            navigationStack = navigationStack + AppScreen.Login
                                        },
                                        onBackClick = performBackNavigation,
                                        addonSections = sectionAddons,
                                        pluginItems = sectionPluginItems,
                                        onRefreshAddons = {
                                            viewModel.loadSelectedContentOnce(forceRefresh = true)
                                        },
                                        onRetryAddon = { addonId ->
                                            viewModel.retryAddonForSection(addonSectionKey, addonId)
                                        },
                                        onPlayAddonItem = { item ->
                                            if (item.category.equals("SERIES", ignoreCase = true) &&
                                                com.example.plugins.PluginHostController.isPluginRef(item.url)
                                            ) {
                                                navigationStack = navigationStack + AppScreen.MediaDetails(
                                                    com.example.data.MediaModel(
                                                        id = "cs3:${item.id}",
                                                        title = item.title,
                                                        posterUrl = item.logoUrl,
                                                        backdropUrl = item.logoUrl,
                                                        overview = item.groupName,
                                                        streamVideoUrl = item.url,
                                                        type = "series",
                                                        rating = 0.0,
                                                        releaseDate = "",
                                                        tmdbId = 0
                                                    )
                                                )
                                            } else {
                                                viewModel.playPluginItem(item)
                                            }
                                        }
                                    )
                                }
                                is AppScreen.MediaDetails -> {
                                    com.example.ui.screens.MediaDetailsScreen(
                                        media = screen.media,
                                        onWatchNow = { media, streamUrl, title ->
                                            val selectedUrl = if (streamUrl.isNotBlank()) streamUrl else media.streamVideoUrl
                                            if (selectedUrl.startsWith("64tv://content/")) {
                                                viewModel.playPluginItem(
                                                    PlaylistItem(
                                                        id = media.id.hashCode(),
                                                        title = if (title.isNotBlank()) title else media.title,
                                                        url = selectedUrl,
                                                        logoUrl = media.posterUrl,
                                                        category = if (media.type.equals("series", true)) "SERIES" else "MOVIE"
                                                    )
                                                )
                                            } else {
                                                viewModel.setNowPlaying(null)
                                                navigationStack = navigationStack + AppScreen.Player(
                                                    title = if (title.isNotBlank()) title else media.title,
                                                    streamUrl = selectedUrl
                                                )
                                            }
                                        },
                                        onBack = performBackNavigation,
                                        loadPluginSeriesDetails = { refUrl ->
                                            viewModel.loadPluginSeriesDetails(refUrl)
                                        },
                                        onPlayPluginItem = { item ->
                                            viewModel.playPluginItem(item)
                                        }
                                    )
                                }
                                is AppScreen.CategoryList -> {
                                    CategoryListScreen(
                                        viewModel = viewModel,
                                        categoryName = screen.category,
                                        onBack = performBackNavigation
                                    )
                                }
                                is AppScreen.Settings -> {
                                    SettingsScreen(
                                        viewModel = viewModel,
                                        onBack = performBackNavigation
                                    )
                                }
                                is AppScreen.Login -> {
                                    LoginScreen(
                                        viewModel = viewModel,
                                        onBack = performBackNavigation,
                                        onAdminLogin = {
                                            navigationStack = navigationStack + AppScreen.AdminPanel
                                        }
                                    )
                                }
                                is AppScreen.AdminPanel -> {
                                    AdminPanelScreen(
                                        viewModel = viewModel,
                                        onBack = performBackNavigation
                                    )
                                }

                                is AppScreen.PlatformWebView -> {
                                    PlatformWebViewScreen(
                                        platformName = screen.platformName,
                                        url = screen.url,
                                        viewModel = viewModel,
                                        onBack = performBackNavigation
                                    )
                                }

                                 is AppScreen.Player -> {
                                    com.example.ui.components.CloudStreamNativePlayer(
                                        item = PlaylistItem(
                                            id = screen.streamUrl.hashCode(),
                                            title = screen.title,
                                            url = screen.streamUrl,
                                            category = "MOVIE"
                                        ),
                                        playlist = emptyList(),
                                        onClose = performBackNavigation
                                    )
                                }
                            }
                        }

                        // 2. Full-Screen Cinematic Video Player Overlay (Active Stream Player)
                        // Seamlessly slides onto the screen whenever 'nowPlaying' has active media item
                        AnimatedVisibility(
                            visible = nowPlaying != null,
                            enter = fadeIn(animationSpec = tween(durationMillis = 220)) +
                                slideInVertically(
                                    animationSpec = tween(durationMillis = 220)
                                ) { fullHeight -> fullHeight / 10 } +
                                scaleIn(
                                    initialScale = 0.86f,
                                    animationSpec = tween(durationMillis = 220)
                                ),
                            exit = fadeOut(animationSpec = tween(durationMillis = 180)) +
                                slideOutVertically(
                                    animationSpec = tween(durationMillis = 180)
                                ) { fullHeight -> fullHeight / 10 } +
                                scaleOut(
                                    targetScale = 0.94f,
                                    animationSpec = tween(durationMillis = 180)
                                ),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            lastActiveChannel?.let { activeChannel ->
                                com.example.ui.components.CloudStreamNativePlayer(
                                    item = activeChannel,
                                    playlist = completeList,
                                    streamLink = nowPlayingStreamLink,
                                    streamLinks = nowPlayingStreamLinks,
                                    viewerCount = activeViewerCount,
                                    isResolving = nowPlayingStreamLinks.isEmpty() &&
                                        (com.example.plugins.PluginHostController.decodeRef(activeChannel.url) != null ||
                                            activeChannel.url.startsWith("64tv://content/")),
                                    onChannelSelected = { nextChannel ->
                                        viewModel.playPluginItem(nextChannel)
                                    },
                                    onClose = {
                                        viewModel.setNowPlaying(null)
                                    }
                                )
                            }
                        }

                        // Link extraction stays silent; the player surface remains unobstructed.
                        val pluginPlaybackError by viewModel.pluginPlaybackError.collectAsState()
                        if (!pluginPlaybackError.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                androidx.compose.material3.Surface(
                                    color = Color(0xFF2B1215),
                                    shape = RoundedCornerShape(14.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFF5A5F))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = pluginPlaybackError.orEmpty(),
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        androidx.compose.material3.TextButton(onClick = { viewModel.clearPluginPlaybackError() }) {
                                            Text("إغلاق", color = Color(0xFFFFD700), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Welcome & Splash Screen Overlay with Circular Logo Emblem
                    AnimatedVisibility(
                        visible = showSplash,
                        enter = fadeIn(),
                        exit = fadeOut(animationSpec = androidx.compose.animation.core.tween(750)),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        SplashScreen(
                            onDismiss = { showSplash = false }
                        )
                    }

                    // Offline Network Connection Guard Overlay
                    if (isOffline) {
                        OfflineScreen(
                            isChecking = isCheckingConnectivity,
                            onRetry = { handleRetryConnection() }
                        )
                    }

                    // 3. Security Breach / Traffic Interception Lock Screen Overlay
                    if (securityThreatDetected) {
                        BackHandler(enabled = true) {
                            // Intercept physical Back button and refuse to dismiss
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color(0xFF1C0707), // Dark red hue
                                            Color(0xFF030718), // Dark midnight blue
                                            Color(0xFF150505)  // Dark deep red
                                        )
                                    )
                                )
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .widthIn(max = 520.dp)
                                    .background(Color(0xFF0F091A).copy(alpha = 0.98f), RoundedCornerShape(16.dp))
                                    .border(2.dp, Color(0xFF1E2E69), RoundedCornerShape(16.dp))
                                    .padding(32.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .background(Color(0xFF1E2E69).copy(alpha = 0.15f), CircleShape)
                                        .border(2.dp, Color(0xFF1E2E69), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = "Security Alert",
                                        tint = Color(0xFF1E2E69),
                                        modifier = Modifier.size(36.dp)
                                    )
                                }
                                
                                Spacer(modifier = Modifier.height(24.dp))
                                
                                Text(
                                    text = if (viewModel.language.value == "ar") "تم رصد برامج تتبع نشطة! ️" else "Traffic Interception Detected! ️",
                                    color = Color.White,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Black,
                                    textAlign = TextAlign.Center
                                )
                                
                                Spacer(modifier = Modifier.height(14.dp))
                                
                                Text(
                                    text = if (viewModel.language.value == "ar")
                                        "لحماية سيرفرات البث ومحتوى القنوات، تم حظر استخدام التطبيق مؤقتاً بسبب رصد نظام تتبع أو فحص بيانات (مثل Reqable أو HttpCanary) أو بروكسي/VPN نشط.\n\nيرجى إيقاف برامج تتبع الشبكة أو إلغاء تفعيل الـ VPN/البروكسي والمحاولة مجدداً."
                                    else
                                        "To safeguard the stream servers and content, the app has been locked because active packet sniffing, traffic proxying, or a VPN tunnel (such as Reqable) was detected.\n\nPlease disable these network tools or turn off VPN/Proxy to restore access.",
                                    color = Color.LightGray.copy(alpha = 0.9f),
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    textAlign = TextAlign.Center
                                )
                                
                                Spacer(modifier = Modifier.height(30.dp))
                                
                                androidx.compose.foundation.layout.Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            viewModel.checkSecurityThreatNow()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1B5E20)),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .weight(1.1f)
                                            .height(50.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = "Refresh",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = if (viewModel.language.value == "ar") "إعادة الفحص" else "Re-scan",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp
                                        )
                                    }
                                    
                                    Button(
                                        onClick = {
                                            (context as? android.app.Activity)?.finishAffinity()
                                            java.lang.System.exit(0)
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E2E69)),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(50.dp)
                                    ) {
                                        Text(
                                            text = if (viewModel.language.value == "ar") "إغلاق" else "Exit",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (isAdLoading) {
                        BackHandler(enabled = true) {
                            // Block back button completely during ad loading
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF030718).copy(alpha = 0.98f))
                                .clickable(enabled = false) { /* Block touches */ },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .padding(32.dp)
                                    .background(Color(0xFF0C163C).copy(alpha = 0.9f), RoundedCornerShape(16.dp))
                                    .border(1.dp, Color(0xFFE50914), RoundedCornerShape(16.dp))
                                    .padding(24.dp)
                            ) {
                                androidx.compose.material3.CircularProgressIndicator(
                                    color = Color(0xFFE50914),
                                    strokeWidth = 4.dp,
                                    modifier = Modifier.size(56.dp)
                                )
                                Spacer(modifier = Modifier.height(24.dp))
                                Text(
                                    text = if (viewModel.language.value == "ar") "جاري تحميل الإعلان..." else "Loading Ad...",
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = if (viewModel.language.value == "ar") {
                                        val section = when (pendingCategoryToNavigate) {
                                            "MOVIE" -> "الأفلام"
                                            "SERIES" -> "المسلسلات"
                                            else -> "البث المباشر"
                                        }
                                        "يرجى الانتظار للحظات لمشاهدة الإعلان والدخول لـ $section"
                                    } else {
                                        val section = when (pendingCategoryToNavigate) {
                                            "MOVIE" -> "Movies"
                                            "SERIES" -> "Series"
                                            else -> "Live TV"
                                        }
                                        "Please wait a moment to watch the ad and access $section"
                                    },
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Silences any background musical player or sound source, ensuring total audio immersion on launch.
     */
    private fun requestAppAudioFocus() {
        val audioManager = getSystemService(android.content.Context.AUDIO_SERVICE) as? android.media.AudioManager
        if (audioManager != null) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                val focusRequest = android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(
                        android.media.AudioAttributes.Builder()
                            .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MOVIE)
                            .build()
                    )
                    .setOnAudioFocusChangeListener { }
                    .build()
                audioManager.requestAudioFocus(focusRequest)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    { },
                    android.media.AudioManager.STREAM_MUSIC,
                    android.media.AudioManager.AUDIOFOCUS_GAIN
                )
            }
        }
    }

    override fun onDestroy() {
        if (com.lagradost.cloudstream3.MainActivity.activity === this) {
            com.lagradost.cloudstream3.MainActivity.activity = null
        }
        super.onDestroy()
    }
}

@Composable
fun SplashScreen(onDismiss: () -> Unit) {
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(1200) // 1.2 seconds of immersive welcome delay (optimized for rapid launch)
        onDismiss()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF211B32),
                        Color(0xFF110F1B),
                        Color(0xFF07070B)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(24.dp)
        ) {
            // Unified circular app logo emblem
            Box(
                modifier = Modifier
                    .size(160.dp)
                    .clip(CircleShape)
                    .border(2.5.dp, Brush.sweepGradient(listOf(Color(0xFFA78BFA), Color(0xFFC4B5FD), Color(0xFFA78BFA))), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = com.example.R.drawable.img_app_icon_clean_1781088825402),
                    contentDescription = "App Logo",
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            }
            
            Spacer(modifier = Modifier.height(24.dp))
            
            // Professional welcoming message structured to prevent Arabic/Latin direction scrambling
            Text(
                text = "تطبيق المشغل الذكي",
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "عالم البث التلفزيوني يرحب بك",
                color = Color.White.copy(alpha = 0.95f),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            
            Spacer(modifier = Modifier.height(20.dp))
            
            // Premium loader indicator
            androidx.compose.material3.CircularProgressIndicator(
                color = Color(0xFFA78BFA),
                strokeWidth = 3.dp,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
fun OfflineScreen(
    isChecking: Boolean,
    onRetry: () -> Unit
) {
    BackHandler(enabled = true) {
        // Intercept back button and refuse to dismiss when offline
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF211B32),
                        Color(0xFF030718),
                        Color(0xFF07070B)
                    )
                )
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .widthIn(max = 500.dp)
                .background(Color(0xFF181522).copy(alpha = 0.96f), RoundedCornerShape(20.dp))
                .border(2.dp, Color(0xFFA78BFA), RoundedCornerShape(20.dp))
                .padding(28.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFA78BFA).copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = Color(0xFFA78BFA),
                    modifier = Modifier.size(42.dp)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "لا يوجد اتصال بالإنترنت!",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "يتطلب التطبيق وجود اتصال فعّال بالإنترنت ليعمل بشكل صحيح ويجلب القنوات والبيانات.\nيرجى الاتصال بالشبكة ثم الضغط على زر إعادة المحاولة.",
                color = Color.LightGray,
                fontSize = 14.sp,
                lineHeight = 22.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(28.dp))

            Button(
                onClick = onRetry,
                enabled = !isChecking,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFA78BFA),
                    disabledContainerColor = Color(0xFF34234D)
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                if (isChecking) {
                    androidx.compose.material3.CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "جاري فحص الاتصال...",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Retry",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "إعادة المحاولة والاتصال",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

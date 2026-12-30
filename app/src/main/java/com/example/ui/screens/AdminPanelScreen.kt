package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.data.AddonChannelLoadState
import com.example.data.SupabaseAdminAuthRepository
import com.example.ui.IPTVViewModel
import com.sixtyfourtv.cloudstream.runtime.PluginCompatibilityStatus
import com.sixtyfourtv.cloudstream.runtime.PluginLoadStage
import com.sixtyfourtv.cloudstream.runtime.PluginSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminPanelScreen(
    viewModel: IPTVViewModel,
    onBack: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val isUserAdmin by viewModel.isAdminAuthenticated.collectAsState()
    val isSyncingLiveCatalog by viewModel.isSyncingLiveCatalog.collectAsState()
    val liveCatalogSyncMessage by viewModel.liveCatalogSyncMessage.collectAsState()
    val isSupabaseLiveLoading by viewModel.isSupabaseLiveLoading.collectAsState()
    val supabaseLiveError by viewModel.supabaseLiveError.collectAsState()
    val supabaseLiveChannels by viewModel.supabaseLiveChannels.collectAsState()

    val liveAddonSections by viewModel.liveAddonSections.collectAsState()
    val movieAddonSections by viewModel.movieAddonSections.collectAsState()
    val seriesAddonSections by viewModel.seriesAddonSections.collectAsState()
    val pluginMovies by viewModel.pluginMovies.collectAsState()
    val pluginSeries by viewModel.pluginSeries.collectAsState()

    val isUpdateRequired by viewModel.isUpdateRequired.collectAsState()
    val updateDownloadUrl by viewModel.updateDownloadUrl.collectAsState()
    val isDownloadingUpdate by viewModel.isDownloadingUpdate.collectAsState()
    val downloadProgress by viewModel.downloadProgress.collectAsState()
    val downloadStatusText by viewModel.downloadStatusText.collectAsState()
    val downloadError by viewModel.downloadError.collectAsState()

    var adminUsernameInput by remember { mutableStateOf("") }
    var adminPasswordInput by remember { mutableStateOf("") }
    var adminLoginMessage by remember { mutableStateOf("") }

    val savedAdminToken by viewModel.supabaseAdminToken.collectAsState()
    var adminTokenInput by remember { mutableStateOf("") }
    var versionCodeInput by remember { mutableStateOf("") }
    var availableVersionCode by remember { mutableStateOf<Long?>(null) }
    var apkUrlInput by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }

    var activeTab by remember { mutableStateOf(AdminSectionTab.OVERVIEW) }
    var showAddonsScreen by remember { mutableStateOf(false) }
    var isAddonsLeaving by remember { mutableStateOf(false) }

    val pluginRegistry by viewModel.pluginRegistry.collectAsState()
    val pluginRuntimeStates by viewModel.pluginRuntimeStates.collectAsState()
    val pluginBusy by viewModel.pluginBusy.collectAsState()
    val pluginStatusMessage by viewModel.pluginStatusMessage.collectAsState()

    val classpathReport = remember(isUserAdmin) {
        if (isUserAdmin) viewModel.pluginHost.runtimeClasspathReport() else emptyMap()
    }

    // Live system clock & date for Top Bar
    var currentTimeText by remember { mutableStateOf("") }
    var currentDateText by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val timeFmt = SimpleDateFormat("HH:mm", Locale.US)
        val dateFmt = SimpleDateFormat("yyyy/MM/dd", Locale.US)
        while (true) {
            val now = Date()
            currentTimeText = timeFmt.format(now)
            currentDateText = dateFmt.format(now)
            delay(15_000L)
        }
    }

    val cs3PickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importLocalCs3Plugin(uri)
        }
    }

    LaunchedEffect(savedAdminToken) {
        if (adminTokenInput.isEmpty()) {
            adminTokenInput = savedAdminToken
        }
    }

    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(AdminPalette.Background, Color(0xFF0E0907), AdminPalette.Background)
    )

    // Pre-fill existing app update data from Supabase
    LaunchedEffect(isUserAdmin) {
        if (!isUserAdmin) return@LaunchedEffect
        viewModel.loadSupabaseLiveCatalog(forceRefresh = false)
        statusMessage = "جاري جلب بيانات التحديث الحالية..."
        val url = SupabaseAdminAuthRepository.PROJECT_URL
        val key = SupabaseAdminAuthRepository.PUBLISHABLE_KEY
        if (url.isNotEmpty() && key.isNotEmpty()) {
            val restUrl = if (url.contains("/rest/v1")) url.removeSuffix("/") else "${url.removeSuffix("/")}/rest/v1"
            val client = OkHttpClient.Builder()
                .addInterceptor(com.example.util.SecurityInterceptor())
                .build()
            val requestBuilder = Request.Builder()
                .url("$restUrl/app_updates?select=*&order=id.desc&limit=1")
                .get()
                .header("apikey", key)
            if (key.startsWith("eyJ") && key.count { it == '.' } == 2) {
                requestBuilder.header("Authorization", "Bearer $key")
            }
            val request = requestBuilder.build()

            withContext(Dispatchers.IO) {
                try {
                    client.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            val body = response.body?.string() ?: "[]"
                            val array = JSONArray(body)
                            if (array.length() > 0) {
                                val obj = array.getJSONObject(0)
                                val code = obj.optLong("latest_version_code", 1L)
                                val downloadUrl = obj.optString("update_url", "")
                                availableVersionCode = code
                                versionCodeInput = code.toString()
                                apkUrlInput = downloadUrl
                                statusMessage = "تم تحميل بيانات التحديث الحالية بنجاح"
                            } else {
                                versionCodeInput = (BuildConfig.VERSION_CODE + 1).toString()
                                statusMessage = "لم يتم العثور على سجل تحديث مسبق."
                            }
                        } else if (response.code == 401 || response.code == 403) {
                            statusMessage = "تنبيه: رفض الخادم قراءة app_updates (HTTP ${response.code}). تحقق من صلاحيات RLS أو أدخل توكن مدير صالح."
                        } else {
                            statusMessage = "تنبيه: فشل جلب البيانات (رمز ${response.code})."
                        }
                    }
                } catch (_: Exception) {
                    statusMessage = "تنبيه: فشل الاتصال بقاعدة البيانات لتهيئة القيم."
                }
            }
        } else {
            statusMessage = "تنبيه: إعدادات Supabase غير مهيأة في التطبيق."
        }
    }

    BackHandler(enabled = !showAddonsScreen) {
        if (isUserAdmin && activeTab != AdminSectionTab.OVERVIEW) {
            activeTab = AdminSectionTab.OVERVIEW
        } else {
            onBack()
        }
    }

    if (!isUserAdmin) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(backgroundBrush)
                    .safeDrawingPadding()
                    .testTag("admin_lock_root"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(AdminPalette.AccentCopper.copy(alpha = 0.22f), Color.Transparent),
                                radius = 900f
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .widthIn(max = 460.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(AdminPalette.SurfaceElevated)
                            .border(1.dp, AdminPalette.AccentCopper.copy(alpha = 0.55f), RoundedCornerShape(20.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = "مغلق",
                            tint = AdminPalette.AccentCopper,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("غرفة المدير المغلقة", color = AdminPalette.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "يرجى تسجيل الدخول بحساب Supabase المعتمد لإدارة التحديثات وإضافات CS3.",
                        color = AdminPalette.TextMuted,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(22.dp))
                    AdminDashboardCard(
                        containerBrush = Brush.verticalGradient(
                            colors = listOf(AdminPalette.SurfaceElevated, AdminPalette.Surface)
                        ),
                        borderColor = AdminPalette.AccentCopper.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(20.dp),
                        contentPadding = PaddingValues(22.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            OutlinedTextField(
                                value = adminUsernameInput,
                                onValueChange = { adminUsernameInput = it },
                                label = { Text("البريد الإلكتروني للمدير") },
                                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = AdminPalette.AccentCopper) },
                                modifier = Modifier.fillMaxWidth().testTag("admin_lock_username"),
                                singleLine = true,
                                colors = adminTextFieldColors()
                            )
                            OutlinedTextField(
                                value = adminPasswordInput,
                                onValueChange = { adminPasswordInput = it },
                                label = { Text("كلمة المرور") },
                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = AdminPalette.AccentCopper) },
                                modifier = Modifier.fillMaxWidth().testTag("admin_lock_password"),
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                colors = adminTextFieldColors()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onBack,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, AdminPalette.Border),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                                ) {
                                    Text("رجوع", color = AdminPalette.TextPrimary, fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = {
                                        adminLoginMessage = "سجّل الدخول أولاً ببريد Supabase المعتمد من شاشة الدخول الرئيسية."
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AdminPalette.AccentRed,
                                        contentColor = AdminPalette.TextPrimary
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1.4f)
                                        .heightIn(min = 48.dp)
                                        .tvDashboardFocus(shape = RoundedCornerShape(10.dp), focusedBorderColor = AdminPalette.AccentRed)
                                ) {
                                    Text("دخول", fontWeight = FontWeight.Bold)
                                }
                            }
                            if (adminLoginMessage.isNotEmpty()) {
                                StatusBanner(adminLoginMessage)
                            }
                        }
                    }
                }
            }
        }
        return
    }

    if (showAddonsScreen) {
        AnimatedVisibility(
            visible = !isAddonsLeaving,
            enter = fadeIn(animationSpec = tween(durationMillis = 260)) +
                slideInVertically(animationSpec = tween(durationMillis = 260)) { height -> height / 14 } +
                scaleIn(initialScale = 0.98f, animationSpec = tween(durationMillis = 260)),
            exit = fadeOut(animationSpec = tween(durationMillis = 220)) +
                slideOutVertically(animationSpec = tween(durationMillis = 220)) { height -> height / 14 } +
                scaleOut(targetScale = 1.01f, animationSpec = tween(durationMillis = 220)),
            modifier = Modifier.fillMaxSize()
        ) {
            AdminAddonsScreen(
                supabaseUrl = SupabaseAdminAuthRepository.PROJECT_URL,
                supabaseAnonKey = SupabaseAdminAuthRepository.PUBLISHABLE_KEY,
                adminAccessToken = viewModel.adminAccessToken(),
                isLiveCatalogSyncing = isSyncingLiveCatalog,
                liveCatalogSyncMessage = liveCatalogSyncMessage,
                onSyncInstalledLivePlugins = { viewModel.syncInstalledLivePluginsToSupabase() },
                onInstallAddon = { url ->
                    val existing = viewModel.pluginHost.registry.value.plugins.firstOrNull {
                        it.sourceUrl.equals(url, ignoreCase = true)
                    }
                    if (existing != null) {
                        Result.success("الإضافة موجودة بالفعل على هذا الجهاز: ${existing.displayName}")
                    } else {
                        viewModel.pluginHost.connectAndAddUrl(url)
                    }
                },
                onBack = {
                    if (!isAddonsLeaving) {
                        isAddonsLeaving = true
                        coroutineScope.launch {
                            delay(220)
                            showAddonsScreen = false
                            isAddonsLeaving = false
                        }
                    }
                }
            )
        }
        return
    }

    val localPlugins = remember(pluginRegistry) {
        pluginRegistry.plugins.filter { it.sourceType == PluginSourceType.LOCAL_CS3 }
    }
    val remotePlugins = remember(pluginRegistry) {
        pluginRegistry.plugins.filter { it.sourceType != PluginSourceType.LOCAL_CS3 }
    }
    val errorPluginCount = remember(pluginRegistry, pluginRuntimeStates) {
        pluginRegistry.plugins.count { p ->
            val st = pluginRuntimeStates[p.pluginId]?.stage
            st == PluginLoadStage.ERROR ||
                p.compatibilityStatus == PluginCompatibilityStatus.INCOMPATIBLE ||
                p.compatibilityStatus == PluginCompatibilityStatus.LOAD_FAILED
        }
    }
    val liveAddonItemsCount = remember(liveAddonSections) {
        liveAddonSections.sumOf { (it.state as? AddonChannelLoadState.Loaded)?.items?.size ?: 0 }
    }
    val supabaseConfigured = SupabaseAdminAuthRepository.PROJECT_URL.isNotBlank() &&
        SupabaseAdminAuthRepository.PUBLISHABLE_KEY.isNotBlank()
    val systemOnlineLabel = when {
        !supabaseConfigured -> "غير مهيأ"
        isSupabaseLiveLoading || isSyncingLiveCatalog -> "مزامنة..."
        !supabaseLiveError.isNullOrBlank() -> "خطأ اتصال"
        else -> "متصل"
    }
    val systemOnlineTint = when {
        !supabaseConfigured -> AdminPalette.TextMuted
        isSupabaseLiveLoading || isSyncingLiveCatalog -> AdminPalette.AccentCopper
        !supabaseLiveError.isNullOrBlank() -> AdminPalette.AccentRed
        else -> AdminPalette.Sage
    }

    val refreshAllAction: () -> Unit = {
        viewModel.refreshAllActiveAddons()
        viewModel.loadSupabaseLiveCatalog(forceRefresh = true)
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundBrush)
                .safeDrawingPadding()
                .testTag("admin_panel_root")
        ) {
            // Subtle atmospheric warm copper cinema glow
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                AdminPalette.AccentCopper.copy(alpha = 0.20f),
                                AdminPalette.SurfaceWarm.copy(alpha = 0.08f),
                                Color.Transparent
                            ),
                            radius = 1200f
                        )
                    )
            )

            Column(modifier = Modifier.fillMaxSize()) {
                // A. Premium Top Command Bar
                AdminDashboardTopBar(
                    systemStatusLabel = systemOnlineLabel,
                    systemStatusTint = systemOnlineTint,
                    currentTime = currentTimeText,
                    currentDate = currentDateText,
                    isRefreshing = isSyncingLiveCatalog || isSupabaseLiveLoading,
                    onBack = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        if (activeTab != AdminSectionTab.OVERVIEW) {
                            activeTab = AdminSectionTab.OVERVIEW
                        } else {
                            onBack()
                        }
                    },
                    onRefresh = refreshAllAction,
                    onOpenSettings = { activeTab = AdminSectionTab.SETTINGS }
                )

                HorizontalDivider(color = AdminPalette.BorderSubtle, thickness = 1.dp)

                // B. Adaptive Dashboard Body (Sidebar + Main Area on Landscape/Tablet, Rail + Content on Compact)
                BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    val useSidebar = maxWidth >= 600.dp

                    val contentBlock: @Composable (Modifier) -> Unit = { mod ->
                        Column(
                            modifier = mod
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = if (useSidebar) 20.dp else 14.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            AnimatedContent(
                                targetState = activeTab,
                                transitionSpec = {
                                    (fadeIn(tween(240)) +
                                        slideInVertically(tween(240)) { it / 18 })
                                        .togetherWith(
                                            fadeOut(tween(180)) +
                                                slideOutVertically(tween(180)) { -it / 18 }
                                        )
                                },
                                label = "admin_dashboard_section_transition"
                            ) { selectedTab ->
                                when (selectedTab) {
                                    AdminSectionTab.OVERVIEW -> {
                                        AdminOverviewSection(
                                            pluginRegistry = pluginRegistry,
                                            runtimeStates = pluginRuntimeStates,
                                            supabaseLiveChannels = supabaseLiveChannels,
                                            liveAddonSections = liveAddonSections,
                                            movieAddonSections = movieAddonSections,
                                            seriesAddonSections = seriesAddonSections,
                                            supabaseLiveError = supabaseLiveError,
                                            isSupabaseLiveLoading = isSupabaseLiveLoading,
                                            isSyncingLiveCatalog = isSyncingLiveCatalog,
                                            isUpdateRequired = isUpdateRequired,
                                            availableVersionCode = availableVersionCode,
                                            classpathReport = classpathReport,
                                            onNavigateTab = { target ->
                                                activeTab = target
                                                viewModel.clearPluginMessages()
                                            },
                                            onRefreshAll = refreshAllAction,
                                            onOpenSupabaseAddons = {
                                                isAddonsLeaving = false
                                                showAddonsScreen = true
                                            }
                                        )
                                    }

                                    AdminSectionTab.UPDATES -> {
                                        AdminUpdatesSection(
                                            availableVersionCode = availableVersionCode,
                                            isUpdateRequired = isUpdateRequired,
                                            updateDownloadUrl = updateDownloadUrl,
                                            isDownloadingUpdate = isDownloadingUpdate,
                                            downloadProgress = downloadProgress,
                                            downloadStatusText = downloadStatusText,
                                            downloadError = downloadError,
                                            versionCodeInput = versionCodeInput,
                                            apkUrlInput = apkUrlInput,
                                            adminTokenInput = adminTokenInput,
                                            statusMessage = statusMessage,
                                            isSaving = isSaving,
                                            onVersionCodeChange = { versionCodeInput = it },
                                            onApkUrlChange = { apkUrlInput = it },
                                            onAdminTokenChange = { adminTokenInput = it },
                                            onCheckUpdates = {
                                                viewModel.checkForUpdates()
                                                statusMessage = "تم بدء فحص التحديثات المتاحة..."
                                            },
                                            onDownloadUpdate = { url ->
                                                viewModel.downloadAndInstallApk(url)
                                            },
                                            onPublishUpdate = {
                                                val parsedCode = versionCodeInput.trim().toLongOrNull()
                                                val codeLong = if (parsedCode != null && parsedCode > 0) {
                                                    parsedCode
                                                } else {
                                                    (BuildConfig.VERSION_CODE + 1).toLong()
                                                }
                                                val cleanUrl = apkUrlInput.trim()
                                                if (cleanUrl.isEmpty() || !cleanUrl.startsWith("https://", ignoreCase = true)) {
                                                    statusMessage = "خطأ: يجب أن يبدأ رابط تحديث APK بـ HTTPS."
                                                    return@AdminUpdatesSection
                                                }
                                                focusManager.clearFocus()
                                                keyboardController?.hide()
                                                isSaving = true
                                                versionCodeInput = codeLong.toString()
                                                statusMessage = "جاري حفظ وإرسال التحديث..."
                                                viewModel.saveSupabaseAdminToken(adminTokenInput.trim())
                                                viewModel.saveAppUpdateToSupabase(
                                                    versionCode = codeLong,
                                                    url = cleanUrl,
                                                    adminToken = adminTokenInput.trim()
                                                ) { success, msg ->
                                                    isSaving = false
                                                    statusMessage = msg
                                                    if (success) {
                                                        availableVersionCode = codeLong
                                                        viewModel.publishForcedUpdate(codeLong, cleanUrl)
                                                    }
                                                }
                                            }
                                        )
                                    }

                                    AdminSectionTab.UPLOAD_CS3 -> {
                                        AdminUploadCs3Section(
                                            localPlugins = localPlugins,
                                            runtimeStates = pluginRuntimeStates,
                                            isBusy = pluginBusy,
                                            statusMessage = pluginStatusMessage,
                                            onPickCs3File = { cs3PickerLauncher.launch(arrayOf("*/*")) },
                                            onToggleEnable = { id, enabled -> viewModel.setPluginEnabled(id, enabled) },
                                            onApproveUnsigned = { id, approved -> viewModel.approveUnsignedPlugin(id, approved) },
                                            onUpdateRouting = { id, sections, manual -> viewModel.updatePluginRouting(id, sections, manual) },
                                            onRetryPlugin = { id -> viewModel.pluginHost.retryPlugin(id) },
                                            onDeletePlugin = { id -> viewModel.deletePlugin(id) }
                                        )
                                    }

                                    AdminSectionTab.PLUGIN_LINKS -> {
                                        AdminPluginLinksSection(
                                            repositories = pluginRegistry.repositories,
                                            remotePlugins = remotePlugins,
                                            runtimeStates = pluginRuntimeStates,
                                            isBusy = pluginBusy,
                                            statusMessage = pluginStatusMessage,
                                            onConnectUrl = { url -> viewModel.connectPluginUrl(url) },
                                            onRefreshRepo = { repoUrl -> viewModel.refreshPluginRepository(repoUrl) },
                                            onDeleteRepo = { repoUrl -> viewModel.deletePluginRepository(repoUrl) },
                                            onToggleEnable = { id, enabled -> viewModel.setPluginEnabled(id, enabled) },
                                            onApproveUnsigned = { id, approved -> viewModel.approveUnsignedPlugin(id, approved) },
                                            onUpdateRouting = { id, sections, manual -> viewModel.updatePluginRouting(id, sections, manual) },
                                            onRetryPlugin = { id -> viewModel.pluginHost.retryPlugin(id) },
                                            onDeletePlugin = { id -> viewModel.deletePlugin(id) },
                                            onOpenSupabaseAddons = {
                                                isAddonsLeaving = false
                                                showAddonsScreen = true
                                            }
                                        )
                                    }

                                    AdminSectionTab.LIVE_CHANNELS -> {
                                        AdminLiveChannelsSection(
                                            supabaseLiveChannels = supabaseLiveChannels,
                                            liveAddonSections = liveAddonSections,
                                            isSupabaseLoading = isSupabaseLiveLoading,
                                            isSyncingLiveCatalog = isSyncingLiveCatalog,
                                            syncMessage = liveCatalogSyncMessage,
                                            supabaseError = supabaseLiveError,
                                            onRefreshSupabaseCatalog = { viewModel.loadSupabaseLiveCatalog(forceRefresh = true) },
                                            onSyncPluginsToSupabase = { viewModel.syncInstalledLivePluginsToSupabase() },
                                            onNavigatePlugins = { activeTab = AdminSectionTab.PLUGIN_LINKS }
                                        )
                                    }

                                    AdminSectionTab.MEDIA_CATALOG -> {
                                        AdminMediaCatalogSection(
                                            movieAddonSections = movieAddonSections,
                                            seriesAddonSections = seriesAddonSections,
                                            pluginMovies = pluginMovies,
                                            pluginSeries = pluginSeries,
                                            pluginRegistry = pluginRegistry,
                                            isBusy = pluginBusy,
                                            onRetrySectionAddon = { section, addonId ->
                                                viewModel.retryAddonForSection(section, addonId)
                                            },
                                            onRefreshAll = refreshAllAction,
                                            onUpdatePluginRouting = { id, sections, manual ->
                                                viewModel.updatePluginRouting(id, sections, manual)
                                            },
                                            onNavigatePlugins = { activeTab = AdminSectionTab.PLUGIN_LINKS }
                                        )
                                    }

                                    AdminSectionTab.SETTINGS -> {
                                        AdminSystemSettingsSection(
                                            classpathReport = classpathReport,
                                            isSyncingLiveCatalog = isSyncingLiveCatalog,
                                            isSupabaseLoading = isSupabaseLiveLoading,
                                            onRefreshAllAddons = { viewModel.refreshAllActiveAddons() },
                                            onRefreshLiveCatalog = { viewModel.loadSupabaseLiveCatalog(forceRefresh = true) },
                                            onCheckUpdates = {
                                                viewModel.checkForUpdates()
                                                activeTab = AdminSectionTab.UPDATES
                                                statusMessage = "تم بدء فحص التحديثات المتاحة..."
                                            },
                                            onLogoutAdmin = {
                                                viewModel.logout()
                                                onBack()
                                            }
                                        )
                                    }

                                    AdminSectionTab.SECURITY_LOG -> {
                                        AdminSecurityLogSection(
                                            pluginRegistry = pluginRegistry,
                                            runtimeStates = pluginRuntimeStates
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                        }
                    }

                    if (useSidebar) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            AdminSidebar(
                                activeTab = activeTab,
                                pluginCount = pluginRegistry.plugins.size,
                                channelCount = supabaseLiveChannels.size + liveAddonItemsCount,
                                errorCount = errorPluginCount,
                                onSelectTab = { tab ->
                                    activeTab = tab
                                    viewModel.clearPluginMessages()
                                },
                                modifier = Modifier
                                    .width(232.dp)
                                    .fillMaxHeight()
                            )
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .background(AdminPalette.BorderSubtle)
                            )
                            contentBlock(Modifier.weight(1f))
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            AdminCompactTabBar(
                                activeTab = activeTab,
                                onSelectTab = { tab ->
                                    activeTab = tab
                                    viewModel.clearPluginMessages()
                                }
                            )
                            HorizontalDivider(color = AdminPalette.BorderSubtle)
                            contentBlock(Modifier.fillMaxWidth().weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminDashboardTopBar(
    systemStatusLabel: String,
    systemStatusTint: Color,
    currentTime: String,
    currentDate: String,
    isRefreshing: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.horizontalGradient(
                    colors = listOf(AdminPalette.SidebarBg, AdminPalette.Surface.copy(alpha = 0.85f), AdminPalette.SidebarBg)
                )
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(12.dp))
                .background(AdminPalette.SurfaceElevated)
                .border(1.dp, AdminPalette.BorderSubtle, RoundedCornerShape(12.dp))
                .tvDashboardFocus(shape = RoundedCornerShape(12.dp))
                .testTag("admin_back_btn")
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = AdminPalette.AccentCopper)
        }

        // 64 TV Brand Logo
        Image(
            painter = painterResource(id = R.drawable.img_app_icon_clean_1781088825402),
            contentDescription = "شعار 64 TV",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .border(1.dp, AdminPalette.AccentCopper.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
        )

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "غرفة المدير",
                    color = AdminPalette.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "• Admin Room",
                    color = AdminPalette.AccentCopper,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
            Text(
                text = "64 TV • v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                color = AdminPalette.TextMuted,
                fontSize = 10.sp,
                maxLines = 1
            )
        }

        AdminStatusPill(text = systemStatusLabel, tint = systemStatusTint)

        if (currentTime.isNotBlank()) {
            Surface(
                color = AdminPalette.Background.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, AdminPalette.BorderSubtle),
                shape = RoundedCornerShape(10.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(currentTime, color = AdminPalette.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(currentDate, color = AdminPalette.TextMuted, fontSize = 9.sp)
                }
            }
        }

        IconButton(
            onClick = onRefresh,
            enabled = !isRefreshing,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(12.dp))
                .background(AdminPalette.SurfaceElevated)
                .border(1.dp, AdminPalette.BorderSubtle, RoundedCornerShape(12.dp))
                .tvDashboardFocus(shape = RoundedCornerShape(12.dp))
                .testTag("admin_topbar_refresh_btn")
        ) {
            if (isRefreshing) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = AdminPalette.AccentCopper)
            } else {
                Icon(Icons.Default.Refresh, contentDescription = "تحديث البيانات", tint = AdminPalette.AccentCopper)
            }
        }

        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(12.dp))
                .background(AdminPalette.SurfaceElevated)
                .border(1.dp, AdminPalette.BorderSubtle, RoundedCornerShape(12.dp))
                .tvDashboardFocus(shape = RoundedCornerShape(12.dp))
                .testTag("admin_topbar_settings_btn")
        ) {
            Icon(Icons.Default.Settings, contentDescription = "إعدادات النظام", tint = AdminPalette.TextPrimary)
        }
    }
}

@Composable
private fun AdminSidebar(
    activeTab: AdminSectionTab,
    pluginCount: Int,
    channelCount: Int,
    errorCount: Int,
    onSelectTab: (AdminSectionTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(AdminPalette.SidebarBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "أقسام التحكم",
            color = AdminPalette.TextMuted,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
        AdminSectionTab.entries.forEach { tab ->
            val selected = activeTab == tab
            val badgeText = when (tab) {
                AdminSectionTab.UPLOAD_CS3, AdminSectionTab.PLUGIN_LINKS -> if (pluginCount > 0) "$pluginCount" else null
                AdminSectionTab.LIVE_CHANNELS -> if (channelCount > 0) "$channelCount" else null
                AdminSectionTab.SECURITY_LOG -> if (errorCount > 0) "$errorCount" else null
                else -> null
            }
            val badgeColor = if (tab == AdminSectionTab.SECURITY_LOG && errorCount > 0) AdminPalette.AccentRed else AdminPalette.AccentCopper

            val shape = RoundedCornerShape(12.dp)
            Surface(
                color = if (selected) Color.Transparent else Color.Transparent,
                shape = shape,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) AdminPalette.AccentCopper.copy(alpha = 0.65f) else Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .tvDashboardFocus(shape = shape, scaleFactor = 1.025f)
                    .clip(shape)
                    .background(
                        if (selected) {
                            Brush.horizontalGradient(
                                colors = listOf(AdminPalette.SurfaceWarm.copy(alpha = 0.72f), AdminPalette.Surface)
                            )
                        } else {
                            Brush.horizontalGradient(colors = listOf(Color.Transparent, Color.Transparent))
                        }
                    )
                    .clickable { onSelectTab(tab) }
                    .testTag(tab.testTag)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Active copper accent indicator pill
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(24.dp)
                            .clip(CircleShape)
                            .background(if (selected) AdminPalette.AccentCopper else Color.Transparent)
                    )
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) AdminPalette.AccentCopperSoft else AdminPalette.Surface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.title,
                            tint = if (selected) AdminPalette.AccentCopper else AdminPalette.TextMuted,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tab.title,
                            color = if (selected) AdminPalette.TextPrimary else AdminPalette.TextMuted,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = tab.subtitle,
                            color = AdminPalette.TextMuted.copy(alpha = 0.75f),
                            fontSize = 9.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (badgeText != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(badgeColor.copy(alpha = 0.2f))
                                .border(1.dp, badgeColor.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(badgeText, color = badgeColor, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminCompactTabBar(
    activeTab: AdminSectionTab,
    onSelectTab: (AdminSectionTab) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(AdminPalette.SidebarBg)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AdminSectionTab.entries.forEach { tab ->
            val selected = activeTab == tab
            val shape = RoundedCornerShape(10.dp)
            Surface(
                color = if (selected) AdminPalette.SurfaceWarm else AdminPalette.Surface,
                border = BorderStroke(1.dp, if (selected) AdminPalette.AccentCopper else AdminPalette.BorderSubtle),
                shape = shape,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .tvDashboardFocus(shape = shape, scaleFactor = 1.02f)
                    .clip(shape)
                    .clickable { onSelectTab(tab) }
                    .testTag(tab.testTag)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.title,
                        tint = if (selected) AdminPalette.AccentCopper else AdminPalette.TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = tab.title,
                        color = if (selected) AdminPalette.TextPrimary else AdminPalette.TextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminUpdatesSection(
    availableVersionCode: Long?,
    isUpdateRequired: Boolean,
    updateDownloadUrl: String,
    isDownloadingUpdate: Boolean,
    downloadProgress: Float,
    downloadStatusText: String,
    downloadError: String?,
    versionCodeInput: String,
    apkUrlInput: String,
    adminTokenInput: String,
    statusMessage: String,
    isSaving: Boolean,
    onVersionCodeChange: (String) -> Unit,
    onApkUrlChange: (String) -> Unit,
    onAdminTokenChange: (String) -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: (String) -> Unit,
    onPublishUpdate: () -> Unit
) {
    val updateStatusLabel = when {
        isUpdateRequired -> "يتوفر تحديث جديد"
        availableVersionCode != null && availableVersionCode > BuildConfig.VERSION_CODE -> "يتوفر تحديث جديد"
        availableVersionCode != null -> "الإصدار محدّث"
        else -> "غير مفحوص بعد"
    }
    val updateStatusColor = when {
        updateStatusLabel == "يتوفر تحديث جديد" -> AdminPalette.AccentRed
        updateStatusLabel == "الإصدار محدّث" -> AdminPalette.Sage
        else -> AdminPalette.AccentCopper
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        AdminSectionHeader(
            title = "إدارة تحديث تطبيق 64 TV",
            subtitle = "فحص الإصدارات المتاحة ونشر تحديث APK إجباري عبر Supabase",
            icon = Icons.Default.SystemUpdate,
            trailing = { AdminStatusPill(text = updateStatusLabel, tint = updateStatusColor) }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AdminKpiCard(
                label = "الإصدار المثبت",
                value = "v${BuildConfig.VERSION_NAME}",
                helper = "Version Code: ${BuildConfig.VERSION_CODE}",
                icon = Icons.Default.Verified,
                accentColor = AdminPalette.Sage,
                modifier = Modifier.weight(1f)
            )
            AdminKpiCard(
                label = "الإصدار المتاح على الخادم",
                value = if (availableVersionCode != null) "Code $availableVersionCode" else "غير متاح",
                helper = updateStatusLabel,
                icon = Icons.Default.NewReleases,
                accentColor = updateStatusColor,
                modifier = Modifier.weight(1f)
            )
        }

        AdminDashboardCard(
            containerBrush = Brush.verticalGradient(
                colors = listOf(AdminPalette.SurfaceElevated, AdminPalette.Surface)
            ),
            borderColor = AdminPalette.BorderSubtle
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = versionCodeInput,
                    onValueChange = onVersionCodeChange,
                    label = { Text("رقم الإصدار الجديد (Version Code)") },
                    leadingIcon = { Icon(Icons.Default.NewReleases, contentDescription = null, tint = AdminPalette.AccentCopper) },
                    modifier = Modifier.fillMaxWidth().testTag("admin_version_input"),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next
                    ),
                    colors = adminTextFieldColors()
                )

                OutlinedTextField(
                    value = apkUrlInput,
                    onValueChange = onApkUrlChange,
                    label = { Text("رابط التحديث (APK مباشر / HTTPS)") },
                    placeholder = { Text("https://.../64tv.apk", color = AdminPalette.TextMuted, fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Default.Link, contentDescription = null, tint = AdminPalette.AccentCopper) },
                    modifier = Modifier.fillMaxWidth().testTag("admin_apk_url_input"),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Next
                    ),
                    colors = adminTextFieldColors()
                )

                OutlinedTextField(
                    value = adminTokenInput,
                    onValueChange = onAdminTokenChange,
                    label = { Text("JWT جلسة المدير (Authorization)") },
                    leadingIcon = { Icon(Icons.Default.VpnKey, contentDescription = null, tint = AdminPalette.TextMuted) },
                    modifier = Modifier.fillMaxWidth().testTag("admin_token_input"),
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    colors = adminTextFieldColors()
                )

                Text(
                    text = "تنبيه أمني: استخدم JWT لجلسة مدير مصادق عليها فقط. لا تضع service_role أو Secret Key داخل التطبيق.",
                    color = AdminPalette.AccentCopper,
                    fontSize = 11.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onCheckUpdates,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, AdminPalette.AccentCopper.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                            .testTag("admin_check_update_btn")
                    ) {
                        Text("فحص التحديث", color = AdminPalette.AccentCopper, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    Button(
                        onClick = onPublishUpdate,
                        enabled = !isSaving,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AdminPalette.AccentRed,
                            contentColor = AdminPalette.TextPrimary
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1.4f)
                            .heightIn(min = 48.dp)
                            .tvDashboardFocus(shape = RoundedCornerShape(10.dp), focusedBorderColor = AdminPalette.AccentRed)
                            .testTag("admin_save_btn")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = AdminPalette.TextPrimary, strokeWidth = 2.dp)
                        } else {
                            Text("حفظ ونشر التحديث", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }

                // Real download/install button shown ONLY when an update is actually available with a valid HTTPS URL
                if (isUpdateRequired && updateDownloadUrl.startsWith("https://", ignoreCase = true)) {
                    Button(
                        onClick = { onDownloadUpdate(updateDownloadUrl) },
                        enabled = !isDownloadingUpdate,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AdminPalette.AccentCopper,
                            contentColor = AdminPalette.Background
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                            .testTag("admin_download_update_btn")
                    ) {
                        if (isDownloadingUpdate) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = AdminPalette.Background, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(downloadStatusText.ifBlank { "جاري التحميل..." }, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("تحميل وتثبيت التحديث المتاح", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (isDownloadingUpdate && downloadProgress > 0f) {
                        LinearProgressIndicator(
                            progress = { downloadProgress },
                            color = AdminPalette.AccentCopper,
                            trackColor = AdminPalette.Background,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(999.dp))
                        )
                    }
                    if (!downloadError.isNullOrBlank()) {
                        StatusBanner("خطأ: $downloadError")
                    }
                }

                if (statusMessage.isNotEmpty()) {
                    StatusBanner(statusMessage)
                }
            }
        }
    }
}

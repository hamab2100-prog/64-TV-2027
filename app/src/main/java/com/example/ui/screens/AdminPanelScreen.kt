package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.IPTVViewModel
import com.example.ui.theme.tvFocus
import com.sixtyfourtv.cloudstream.runtime.PluginSourceType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AdminPanelScreen(
    viewModel: IPTVViewModel,
    onBack: () -> Unit
) {
    SideEffect { com.example.util.AppDiagnostics.setCurrentScreen("AdminPanel") }
    val adminGold = AdminPalette.AccentRed
    val adminBgBlack = AdminPalette.Background
    val adminSurfaceDark = AdminPalette.Surface
    val adminSurfaceElevated = AdminPalette.SurfaceElevated
    val adminBorderDark = AdminPalette.BorderSubtle
    val adminTextMuted = AdminPalette.TextMuted

    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val isUserAdmin by viewModel.isAdminAuthenticated.collectAsState()
    val isSyncingLiveCatalog by viewModel.isSyncingLiveCatalog.collectAsState()
    val liveCatalogSyncMessage by viewModel.liveCatalogSyncMessage.collectAsState()
    val isSavingLivePresentation by viewModel.isSavingLivePresentation.collectAsState()
    val livePresentationMessage by viewModel.livePresentationMessage.collectAsState()
    var liveViewerCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var viewerCountsAvailable by remember { mutableStateOf(false) }

    val savedAdminToken by viewModel.supabaseAdminToken.collectAsState()
    var adminTokenInput by remember { mutableStateOf("") }
    var versionCodeInput by remember { mutableStateOf("") }
    var apkUrlInput by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }

    var activeTab by remember { mutableStateOf<AdminSectionTab?>(null) }
    var showAddonsScreen by remember { mutableStateOf(false) }
    var isAddonsLeaving by remember { mutableStateOf(false) }

    val pluginRegistry by viewModel.pluginRegistry.collectAsState()
    val pluginRuntimeStates by viewModel.pluginRuntimeStates.collectAsState()
    val pluginBusy by viewModel.pluginBusy.collectAsState()
    val pluginMovies by viewModel.pluginMovies.collectAsState()
    val pluginSeries by viewModel.pluginSeries.collectAsState()
    val localContext = LocalContext.current
    val pluginStatusMessage by viewModel.pluginStatusMessage.collectAsState()
    val supabaseLiveChannels by viewModel.supabaseLiveChannels.collectAsState()
    val liveAddonSections by viewModel.liveAddonSections.collectAsState()
    val managedLiveChannels by produceState(
        initialValue = emptyList<com.example.data.PlaylistItem>(),
        supabaseLiveChannels,
        liveAddonSections
    ) {
        // Large channel lists are flattened and deduplicated off the UI thread.
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val loadedAddonChannels = liveAddonSections.flatMap { section ->
                (section.state as? com.example.data.AddonChannelLoadState.Loaded)?.items.orEmpty()
            }
            (supabaseLiveChannels + loadedAddonChannels)
                .asSequence()
                .filter { it.url.isNotBlank() }
                .distinctBy { "${it.url.trim()}|${it.title.trim().lowercase()}" }
                .toList()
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
        colors = listOf(AdminPalette.Background, AdminPalette.Surface, AdminPalette.Background)
    )

    LaunchedEffect(isUserAdmin) {
        if (!isUserAdmin) {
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

    // Pre-fill existing app update data from Supabase
    LaunchedEffect(isUserAdmin) {
        if (!isUserAdmin) return@LaunchedEffect
        viewModel.loadSupabaseLiveCatalog(forceRefresh = false)
        statusMessage = "جاري جلب بيانات التحديث الحالية..."
        val url = com.example.data.SupabaseAdminAuthRepository.PROJECT_URL
        val key = com.example.data.SupabaseAdminAuthRepository.PUBLISHABLE_KEY
        if (url.isNotEmpty() && key.isNotEmpty()) {
            val restUrl = if (url.contains("/rest/v1")) url.removeSuffix("/") else "${url.removeSuffix("/")}/rest/v1"
            val client = okhttp3.OkHttpClient.Builder()
                .addInterceptor(com.example.util.SecurityInterceptor())
                .build()
            val requestBuilder = okhttp3.Request.Builder()
                .url("$restUrl/app_updates?select=*&order=id.desc&limit=1")
                .get()
                .header("apikey", key)
            if (key.startsWith("eyJ") && key.count { it == '.' } == 2) {
                requestBuilder.header("Authorization", "Bearer $key")
            }
            val request = requestBuilder.build()

            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                try {
                    client.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            val body = response.body?.string() ?: "[]"
                            val array = org.json.JSONArray(body)
                            if (array.length() > 0) {
                                val obj = array.getJSONObject(0)
                                val code = obj.optLong("latest_version_code", 1L)
                                val downloadUrl = obj.optString("update_url", "")
                                versionCodeInput = code.toString()
                                apkUrlInput = downloadUrl
                                statusMessage = "تم تحميل بيانات التحديث الحالية بنجاح"
                            } else {
                                versionCodeInput = (com.example.BuildConfig.VERSION_CODE + 1).toString()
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
        if (activeTab != null) activeTab = null else onBack()
    }

    if (!isUserAdmin) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundBrush)
                .padding(24.dp)
                .testTag("admin_lock_root"),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = adminSurfaceDark),
                border = BorderStroke(1.dp, adminGold.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(20.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = null,
                        tint = adminGold,
                        modifier = Modifier.size(52.dp)
                    )
                    Text(
                        "الجلسة الإدارية غير متاحة",
                        color = Color.White,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "انتهت صلاحية جلسة المدير أو لم يتم تسجيل الدخول بحساب إداري. ارجع إلى شاشة تسجيل الدخول ثم افتح غرفة المدير مجدداً.",
                        color = adminTextMuted,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = onBack,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = adminGold,
                            contentColor = Color.Black
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .tvDashboardFocus(shape = RoundedCornerShape(12.dp))
                            .testTag("admin_return_to_login")
                    ) {
                        Text("العودة إلى تسجيل الدخول", fontWeight = FontWeight.Bold)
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
                slideInVertically(animationSpec = tween(durationMillis = 260)) { height -> height / 8 } +
                scaleIn(initialScale = 0.97f, animationSpec = tween(durationMillis = 260)),
            exit = fadeOut(animationSpec = tween(durationMillis = 260)) +
                slideOutVertically(animationSpec = tween(durationMillis = 260)) { height -> height / 8 } +
                scaleOut(targetScale = 1.02f, animationSpec = tween(durationMillis = 260)),
            modifier = Modifier.fillMaxSize()
        ) {
            AdminAddonsScreen(
                supabaseUrl = com.example.data.SupabaseAdminAuthRepository.PROJECT_URL,
                supabaseAnonKey = com.example.data.SupabaseAdminAuthRepository.PUBLISHABLE_KEY,
                adminAccessToken = viewModel.adminAccessToken(),
                isLiveCatalogSyncing = isSyncingLiveCatalog,
                liveCatalogSyncMessage = liveCatalogSyncMessage,
                onSyncInstalledLivePlugins = { viewModel.syncInstalledLivePluginsToSupabase() },
                onSyncInstalledMediaPlugins = { viewModel.syncInstalledMediaPluginsToSupabase() },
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
                            delay(260)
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush)
            .safeDrawingPadding()
            .testTag("admin_panel_root")
    ) {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(
            colors = listOf(AdminPalette.AccentRedSoft, AdminPalette.SurfaceElevated.copy(alpha = 0.09f), Color.Transparent),
            radius = 1050f
        )))
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 1200.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IconButton(
                    onClick = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        if (activeTab != null) activeTab = null else onBack()
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .background(adminSurfaceElevated)
                        .tvDashboardFocus(shape = RoundedCornerShape(12.dp))
                        .testTag("admin_back_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = adminGold)
                }
                Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = adminGold, modifier = Modifier.size(30.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeTab?.title ?: "غرفة المدير",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "الإصدار الحالي: ${com.example.BuildConfig.VERSION_NAME} (${com.example.BuildConfig.VERSION_CODE})",
                        color = adminTextMuted,
                        fontSize = 11.sp
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Executive metrics belong to the landing dashboard, not the section pages.
            if (activeTab == null) Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val metrics = listOf(
                    Triple("مستودعات الجهاز", pluginRegistry.repositories.size.toString(), Icons.Default.Storage),
                    Triple("إضافات الجهاز", (localPlugins.size + remotePlugins.size).toString(), Icons.Default.Extension),
                    Triple("القنوات الظاهرة", managedLiveChannels.count { com.example.data.ChannelVisibilityStore.isVisible(localContext, it.title) }.toString(), Icons.Default.LiveTv),
                    Triple("الأفلام", pluginMovies.size.toString(), Icons.Default.Movie),
                    Triple("المسلسلات", pluginSeries.size.toString(), Icons.Default.Tv),
                    Triple("الإضافات النشطة", pluginRegistry.plugins.count { it.enabled }.toString(), Icons.Default.CloudDone)
                )
                metrics.forEach { (label, value, icon) ->
                    Card(
                        modifier = Modifier.adminSectionMotion().weight(1f),
                        colors = CardDefaults.cardColors(containerColor = AdminPalette.Surface.copy(alpha = 0.60f)),
                        border = BorderStroke(1.dp, adminGold.copy(alpha = 0.18f)),
                        shape = RoundedCornerShape(16.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 5.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(icon, contentDescription = null, tint = adminGold, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(label, color = adminTextMuted, fontSize = 10.sp, maxLines = 1)
                            }
                            Text(value, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Main workspace: content on the left, compact vertical navigation on the right.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = {
                        (fadeIn(animationSpec = tween(durationMillis = 260)) +
                            slideInVertically(animationSpec = tween(durationMillis = 260)) { height -> height / 10 })
                            .togetherWith(
                                fadeOut(animationSpec = tween(durationMillis = 260)) +
                                    slideOutVertically(animationSpec = tween(durationMillis = 260)) { height -> -height / 10 }
                            )
                    },
                    label = "admin_section_cinematic_transition"
                ) { selectedTab ->
                    when (selectedTab) {
                    null, AdminSectionTab.OVERVIEW -> {
                        Card(
                            modifier = Modifier.adminSectionMotion().fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = adminSurfaceDark),
                            border = BorderStroke(1.dp, adminBorderDark),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("نظرة عامة على المحتوى", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Text("هذه الأرقام تعكس المحتوى المحمّل حالياً وحالة الإضافات.", color = adminTextMuted, fontSize = 12.sp)
                                val visibleChannels = managedLiveChannels.count { com.example.data.ChannelVisibilityStore.isVisible(localContext, it.title) }
                                val enabledPlugins = pluginRegistry.plugins.count { it.enabled }
                                val statusRows = listOf(
                                    Triple("البث المباشر", visibleChannels, if (enabledPlugins == 0) "لا توجد إضافات مفعّلة" else if (visibleChannels > 0) "مفعّل وظاهر" else "مفعّل لكن لا توجد قنوات ظاهرة"),
                                    Triple("الأفلام", pluginMovies.size, if (enabledPlugins == 0) "لا توجد إضافات مفعّلة" else if (pluginMovies.isNotEmpty()) "مفعّل وظاهر" else "مفعّل لكن لا توجد أفلام ظاهرة"),
                                    Triple("المسلسلات", pluginSeries.size, if (enabledPlugins == 0) "لا توجد إضافات مفعّلة" else if (pluginSeries.isNotEmpty()) "مفعّل وظاهر" else "مفعّل لكن لا توجد مسلسلات ظاهرة")
                                )
                                statusRows.forEach { (label, count, stateLabel) ->
                                    val isVisible = count > 0
                                    Row(
                                        Modifier.fillMaxWidth().background(adminSurfaceElevated, RoundedCornerShape(12.dp)).padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                            Text("$count عنصر ظاهر في التطبيق", color = adminTextMuted, fontSize = 11.sp)
                                        }
                                        Surface(color = if (isVisible) Color(0xFF173B2B) else Color(0xFF40251F), shape = RoundedCornerShape(20.dp)) {
                                            Text(stateLabel, color = if (isVisible) Color(0xFF8BE0AC) else Color(0xFFFFB18C), fontSize = 10.sp, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
                                        }
                                    }
                                }
                                Text("اختر قسماً من القائمة الجانبية لفتحه في نافذته المستقلة.", color = adminGold, fontSize = 11.sp)
                            }
                        }
                    }
                    AdminSectionTab.SECTION_VISIBILITY -> {
                        AdminSectionVisibilityScreen(plugins = pluginRegistry.plugins)
                    }

                    AdminSectionTab.MEDIA_CATALOG,
                    AdminSectionTab.SETTINGS,
                    AdminSectionTab.SECURITY_LOG -> {
                        AdminDashboardCard(
                            modifier = Modifier.adminSectionMotion().fillMaxWidth(),
                            contentPadding = PaddingValues(20.dp)
                        ) {
                            AdminSectionHeader(
                                title = selectedTab.title,
                                subtitle = selectedTab.subtitle,
                                icon = selectedTab.icon
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = when (selectedTab) {
                                    AdminSectionTab.MEDIA_CATALOG -> "إدارة مصادر الأفلام والمسلسلات وتوجيه محتوى الإضافات."
                                    AdminSectionTab.SETTINGS -> "إعدادات النظام والمزامنة والاتصال."
                                    else -> "سجل الأمان والتشخيص والتحقق من الإضافات."
                                },
                                color = adminTextMuted,
                                fontSize = 12.sp
                            )
                        }
                    }

                    AdminSectionTab.UPDATES -> {
                        Card(
                            modifier = Modifier.adminSectionMotion().fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = adminSurfaceDark),
                            border = BorderStroke(1.dp, adminBorderDark),
                            shape = RoundedCornerShape(18.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = adminGold)
                                    Text(
                                        text = "إدارة تحديث تطبيق 64 TV",
                                        color = Color.White,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Surface(
                                    color = adminSurfaceElevated,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, adminBorderDark),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "الإصدار المثبت: v${com.example.BuildConfig.VERSION_NAME}",
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "Code: ${com.example.BuildConfig.VERSION_CODE}",
                                            color = adminGold,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = versionCodeInput,
                                    onValueChange = { versionCodeInput = it },
                                    label = { Text("رقم الإصدار الجديد (Version Code)") },
                                    leadingIcon = { Icon(Icons.Default.NewReleases, contentDescription = null, tint = adminGold) },
                                    modifier = Modifier.fillMaxWidth().testTag("admin_version_input"),
                                    singleLine = true,
                                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                        keyboardType = KeyboardType.Number,
                                        imeAction = ImeAction.Next
                                    ),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = adminGold,
                                        unfocusedBorderColor = adminBorderDark
                                    )
                                )

                                OutlinedTextField(
                                    value = apkUrlInput,
                                    onValueChange = { apkUrlInput = it },
                                    label = { Text("رابط التحديث (APK مباشر / MediaFire / Drive)") },
                                    placeholder = { Text("https://.../64tv.apk", color = Color.Gray, fontSize = 12.sp) },
                                    leadingIcon = { Icon(Icons.Default.Link, contentDescription = null, tint = adminGold) },
                                    modifier = Modifier.fillMaxWidth().testTag("admin_apk_url_input"),
                                    singleLine = true,
                                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                        keyboardType = KeyboardType.Uri,
                                        imeAction = ImeAction.Next
                                    ),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = adminGold,
                                        unfocusedBorderColor = adminBorderDark
                                    )
                                )

                                OutlinedTextField(
                                    value = adminTokenInput,
                                    onValueChange = { adminTokenInput = it },
                                    label = { Text("JWT جلسة المدير (Authorization)") },
                                    leadingIcon = { Icon(Icons.Default.VpnKey, contentDescription = null, tint = adminTextMuted) },
                                    modifier = Modifier.fillMaxWidth().testTag("admin_token_input"),
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        imeAction = ImeAction.Done
                                    ),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = adminGold,
                                        unfocusedBorderColor = adminBorderDark
                                    )
                                )
                                Text(
                                    "تنبيه أمني: استخدم JWT لجلسة مدير مصادق عليها فقط. لا تضع service_role أو Secret Key داخل التطبيق.",
                                    color = Color(0xFFFFB36B),
                                    fontSize = 11.sp
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.checkForUpdates()
                                            statusMessage = "تم بدء فحص التحديثات المتاحة..."
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, adminGold.copy(alpha = 0.6f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                                            .testTag("admin_check_update_btn")
                                    ) {
                                        Text("فحص التحديث", color = adminGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }

                                    Button(
                                        onClick = {
                                            val parsedCode = versionCodeInput.trim().toLongOrNull()
                                            val codeLong = if (parsedCode != null && parsedCode > 0) {
                                                parsedCode
                                            } else {
                                                (com.example.BuildConfig.VERSION_CODE + 1).toLong()
                                            }
                                            val cleanUrl = apkUrlInput.trim()
                                            if (cleanUrl.isEmpty() || !cleanUrl.startsWith("https://", ignoreCase = true)) {
                                                statusMessage = "خطأ: يجب أن يبدأ رابط تحديث APK بـ HTTPS.";
                                                return@Button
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
                                                    viewModel.publishForcedUpdate(codeLong, cleanUrl)
                                                }
                                            }
                                        },
                                        enabled = !isSaving,
                                        colors = ButtonDefaults.buttonColors(containerColor = adminGold, contentColor = Color.White),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1.4f)
                                            .heightIn(min = 48.dp)
                                            .tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                                            .testTag("admin_save_btn")
                                    ) {
                                        if (isSaving) {
                                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                                        } else {
                                            Text("حفظ ونشر التحديث", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }
                                }

                                if (statusMessage.isNotEmpty()) {
                                    StatusBanner(statusMessage)
                                }
                            }
                        }
                    }

                    AdminSectionTab.SUBSCRIBERS -> {
                        AdminSubscribersScreen(
                            adminAccessToken = viewModel.adminAccessToken(),
                            onSyncCatalog = { viewModel.syncAllSubscriberCatalogsToSupabase() }
                        )
                    }

                    AdminSectionTab.UPLOAD_CS3 -> {
                        AdminUploadCs3Section(
                            localPlugins = localPlugins,
                            runtimeStates = pluginRuntimeStates,
                            isBusy = pluginBusy,
                            statusMessage = pluginStatusMessage,
                            onPickCs3File = {
                                cs3PickerLauncher.launch(arrayOf("*/*"))
                            },
                            onToggleEnable = { id, enabled -> viewModel.setPluginEnabled(id, enabled) },
                            onApproveUnsigned = { id, approved -> viewModel.approveUnsignedPlugin(id, approved) },
                            onUpdateRouting = { id, sections, manual -> viewModel.updatePluginRouting(id, sections, manual) },
                            onRetryPlugin = { id -> viewModel.pluginHost.retryPlugin(id) },
                            onDeletePlugin = { id -> viewModel.deletePlugin(id) }
                        )
                    }

                    AdminSectionTab.LIVE_CHANNELS -> {
                        AdminLiveChannelsSection(
                            channels = managedLiveChannels,
                            isBusy = pluginBusy || isSyncingLiveCatalog,
                            isSaving = isSavingLivePresentation,
                            saveMessage = livePresentationMessage,
                            syncMessage = liveCatalogSyncMessage,
                            onRefresh = { viewModel.loadSupabaseLiveCatalog(forceRefresh = true) },
                            onSync = { viewModel.syncInstalledLivePluginsToSupabase() },
                            onSave = { groups -> viewModel.saveLiveChannelPresentation(groups) },
                            viewerCounts = liveViewerCounts,
                            viewerCountsAvailable = viewerCountsAvailable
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
                            onOpenSupabaseAddons = { isAddonsLeaving = false; showAddonsScreen = true }
                        )
                    }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            if (activeTab == null) Column(
                modifier = Modifier
                    .widthIn(min = 126.dp, max = 154.dp)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .background(
                        color = AdminPalette.Surface.copy(alpha = 0.40f),
                        shape = RoundedCornerShape(16.dp)
                    )
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                AdminSectionTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    Surface(
                        color = if (selected) AdminPalette.AccentRedSoft else Color.Transparent,
                        shape = RoundedCornerShape(11.dp),
                        border = BorderStroke(
                            if (selected) 1.3.dp else 1.dp,
                            if (selected) adminGold.copy(alpha = 0.9f) else AdminPalette.BorderSubtle.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 46.dp)
                            .tvDashboardFocus(shape = RoundedCornerShape(11.dp))
                            .clickable {
                                activeTab = tab
                                viewModel.clearPluginMessages()
                            }
                            .testTag(tab.testTag)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 7.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.title,
                                tint = if (selected) adminGold else AdminPalette.TextMuted,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = tab.title,
                                color = if (selected) Color.White else adminTextMuted,
                                fontSize = 10.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 2,
                                lineHeight = 12.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
}

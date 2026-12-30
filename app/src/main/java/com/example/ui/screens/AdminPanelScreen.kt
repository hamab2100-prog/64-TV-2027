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
import com.example.data.PlaylistItem
import com.example.ui.theme.tvFocus
import com.sixtyfourtv.cloudstream.runtime.PluginSourceType
import com.sixtyfourtv.cloudstream.runtime.PluginSectionKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class AdminSectionTab(val label: String, val icon: ImageVector, val testTag: String) {
    UPDATES("تحديث التطبيق", Icons.Default.SystemUpdate, "admin_tab_updates"),
    UPLOAD_CS3("إدارة CS3", Icons.Default.UploadFile, "admin_tab_upload_cs3"),
    PLUGIN_LINKS("روابط الإضافات", Icons.Default.Hub, "admin_tab_plugin_links"),
    LIVE_CHANNELS("إدارة القنوات", Icons.Default.LiveTv, "admin_tab_live_channels")
}

@Composable
fun AdminPanelScreen(
    viewModel: IPTVViewModel,
    onBack: () -> Unit
) {
    val adminGold = Color(0xFFD6B25E)
    val adminBgBlack = Color(0xFF050607)
    val adminSurfaceDark = Color(0xFF11151B)
    val adminSurfaceElevated = Color(0xFF1B2028)
    val adminBorderDark = Color(0xFF343B45)
    val adminTextMuted = Color(0xFFAAB2BE)

    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val isUserAdmin by viewModel.isAdminAuthenticated.collectAsState()
    val isSyncingLiveCatalog by viewModel.isSyncingLiveCatalog.collectAsState()
    val liveCatalogSyncMessage by viewModel.liveCatalogSyncMessage.collectAsState()

    var adminUsernameInput by remember { mutableStateOf("") }
    var adminPasswordInput by remember { mutableStateOf("") }
    var adminLoginMessage by remember { mutableStateOf("") }

    val savedAdminToken by viewModel.supabaseAdminToken.collectAsState()
    var adminTokenInput by remember { mutableStateOf("") }
    var versionCodeInput by remember { mutableStateOf("") }
    var apkUrlInput by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }

    var activeTab by remember { mutableStateOf(AdminSectionTab.UPDATES) }
    var showAddonsScreen by remember { mutableStateOf(false) }
    var isAddonsLeaving by remember { mutableStateOf(false) }

    val pluginRegistry by viewModel.pluginRegistry.collectAsState()
    val pluginRuntimeStates by viewModel.pluginRuntimeStates.collectAsState()
    val pluginBusy by viewModel.pluginBusy.collectAsState()
    val pluginStatusMessage by viewModel.pluginStatusMessage.collectAsState()
    val supabaseLiveChannels by viewModel.supabaseLiveChannels.collectAsState()
    val liveAddonSections by viewModel.liveAddonSections.collectAsState()
    val managedLiveChannels = remember(supabaseLiveChannels, pluginRuntimeStates, liveAddonSections) {
        val runtimeChannels = pluginRuntimeStates.values
            .flatMap { state -> state.sections[PluginSectionKey.LIVE]?.items.orEmpty() }
            .map { item ->
                PlaylistItem(
                    id = item.itemUrl.hashCode(),
                    title = item.title,
                    url = item.itemUrl,
                    logoUrl = item.posterUrl,
                    category = "LIVE",
                    groupName = item.categoryName.ifBlank { "قنوات مباشرة" }
                )
            }
        val loadedAddonChannels = liveAddonSections.flatMap { section ->
            (section.state as? com.example.data.AddonChannelLoadState.Loaded)?.items.orEmpty()
        }
        (supabaseLiveChannels + runtimeChannels + loadedAddonChannels)
            .filter { it.url.isNotBlank() }
            .distinctBy { it.url.trim() }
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
        colors = listOf(Color(0xFF050607), Color(0xFF11151B), Color(0xFF050607))
    )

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
        onBack()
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
            Column(
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Default.Lock, contentDescription = "مغلق", tint = adminGold, modifier = Modifier.size(64.dp))
                Spacer(Modifier.height(14.dp))
                Text("غرفة المدير المغلقة", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "يرجى التحقق من هويتك لإدارة التحديثات وإضافات CS3.",
                    color = adminTextMuted,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(22.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = adminSurfaceDark),
                    border = BorderStroke(1.dp, adminGold.copy(alpha = 0.35f)),
                    shape = RoundedCornerShape(18.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        OutlinedTextField(
                            value = adminUsernameInput,
                            onValueChange = { adminUsernameInput = it },
                            label = { Text("اسم المستخدم") },
                            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = adminGold) },
                            modifier = Modifier.fillMaxWidth().testTag("admin_lock_username"),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = adminGold,
                                unfocusedBorderColor = adminBorderDark
                            )
                        )
                        OutlinedTextField(
                            value = adminPasswordInput,
                            onValueChange = { adminPasswordInput = it },
                            label = { Text("كلمة المرور") },
                            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = adminGold) },
                            modifier = Modifier.fillMaxWidth().testTag("admin_lock_password"),
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = adminGold,
                                unfocusedBorderColor = adminBorderDark
                            )
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onBack,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, adminBorderDark),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .tvFocus(shape = RoundedCornerShape(10.dp))
                            ) {
                                Text("رجوع", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = {
                                    adminLoginMessage = "سجّل الدخول أولاً ببريد Supabase المعتمد من شاشة الدخول الرئيسية."
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = adminGold, contentColor = Color.White),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1.4f)
                                    .heightIn(min = 48.dp)
                                    .tvFocus(shape = RoundedCornerShape(10.dp))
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
            colors = listOf(Color(0x44D6B25E), Color(0x181B2028), Color.Transparent),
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
                        onBack()
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .background(adminSurfaceElevated)
                        .tvFocus(shape = RoundedCornerShape(12.dp))
                        .testTag("admin_back_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = adminGold)
                }
                Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = adminGold, modifier = Modifier.size(30.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "غرفة المدير",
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

            // Live executive overview: values are sourced from the current app state.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val metrics = listOf(
                    Triple("مستودعات الجهاز", pluginRegistry.repositories.size.toString(), Icons.Default.Storage),
                    Triple("إضافات الجهاز", (localPlugins.size + remotePlugins.size).toString(), Icons.Default.Extension),
                    Triple("القنوات", managedLiveChannels.size.toString(), Icons.Default.LiveTv),
                    Triple("المزامنة", if (isSyncingLiveCatalog) "جارية" else "جاهز", Icons.Default.CloudSync)
                )
                metrics.forEach { (label, value, icon) ->
                    Card(
                        modifier = Modifier.weight(1f),
                        colors = CardDefaults.cardColors(containerColor = Color(0x9911161D)),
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

            // 3 Independent Admin Sections
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AdminSectionTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    val tabScale by animateFloatAsState(
                        targetValue = if (selected) 1.035f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
                        label = "admin_tab_scale"
                    )
                    Surface(
                        color = if (selected) Color(0x332D2412) else Color(0x6611161D),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            if (selected) 1.5.dp else 1.dp,
                            if (selected) adminGold.copy(alpha = 0.95f) else Color(0x557D8794)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 58.dp)
                            .graphicsLayer { scaleX = tabScale; scaleY = tabScale }
                            .shadow(if (selected) 16.dp else 4.dp, RoundedCornerShape(16.dp))
                            .tvFocus(shape = RoundedCornerShape(16.dp))
                            .clickable {
                                activeTab = tab
                                viewModel.clearPluginMessages()
                            }
                            .testTag(tab.testTag)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = if (selected) adminGold else Color(0xFFB8C0CA),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = tab.label,
                                color = if (selected) Color.White else adminTextMuted,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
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
                    AdminSectionTab.UPDATES -> {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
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
                                            .tvFocus(shape = RoundedCornerShape(10.dp))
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
                                            .tvFocus(shape = RoundedCornerShape(10.dp))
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
                            isBusy = pluginBusy || isSyncingLiveCatalog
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
        }
    }
}

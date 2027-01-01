package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Extension
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import com.example.ui.theme.tvFocus
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val ADMIN_API_BASE = "https://xsgvvzdryvtbwxwyepdt.supabase.co"

private data class ManagedRepository(
    val id: String, val name: String, val url: String, val type: String, val enabled: Boolean,
    val lastSyncedAt: String
)
private data class ManagedAddon(
    val id: String, val repositoryId: String, val repositoryName: String,
    val name: String, val version: String, val section: String,
    val sourceType: String, val approved: Boolean, val enabled: Boolean,
    val sourceUrl: String, val iconUrl: String
)
private data class ManagedLiveCategory(val id: String, val name: String)
private data class ManagedLiveChannel(
    val id: String, val title: String, val categoryId: String,
    val categoryName: String, val servers: Int, val confidence: Double,
    val isManual: Boolean, val visible: Boolean = true
)

private class SupabaseAdminCatalogClient(
    private val apiKey: String, private val accessToken: String
) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(25, TimeUnit.SECONDS).build()

    suspend fun adminAction(action: String, payload: JSONObject = JSONObject()): JSONObject =
        withContext(Dispatchers.IO) {
            val body = JSONObject().put("action", action).put("payload", payload)
            val request = Request.Builder().url("$ADMIN_API_BASE/functions/v1/admin-api")
                .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("apikey", apiKey).header("Authorization", "Bearer $accessToken")
                .header("Content-Type", "application/json").build()
            http.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IllegalStateException("فشل طلب الإدارة (HTTP ${response.code}).")
                JSONObject(text).also {
                    if (!it.optBoolean("ok")) throw IllegalStateException("رفضت خدمة الإدارة الطلب.")
                }
            }
        }

    suspend fun syncRepository(repositoryId: String): JSONObject = withContext(Dispatchers.IO) {
        val body = JSONObject().put("repository_id", repositoryId)
        val repositoryHttp = http.newBuilder().readTimeout(180, TimeUnit.SECONDS).build()
        val request = Request.Builder().url("$ADMIN_API_BASE/functions/v1/repository-sync")
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("apikey", apiKey).header("Authorization", "Bearer $accessToken")
            .header("Content-Type", "application/json").build()
        repositoryHttp.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IllegalStateException("فشلت مزامنة المستودع (HTTP ${response.code}).")
            JSONObject(text).also {
                if (!it.optBoolean("ok")) throw IllegalStateException("لم تكتمل مزامنة المستودع.")
            }
        }
    }
}

@Composable
fun AdminAddonsScreen(
    supabaseUrl: String,
    supabaseAnonKey: String,
    adminAccessToken: String?,
    isLiveCatalogSyncing: Boolean,
    liveCatalogSyncMessage: String?,
    onSyncInstalledLivePlugins: () -> Unit,
    onSyncInstalledMediaPlugins: suspend () -> Result<String>,
    onInstallAddon: suspend (String) -> Result<String>,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val gold = AdminPalette.AccentRed
    val client = remember(adminAccessToken, supabaseAnonKey) {
        adminAccessToken?.takeIf { it.isNotBlank() }?.let { SupabaseAdminCatalogClient(supabaseAnonKey, it) }
    }

    var repositories by remember { mutableStateOf<List<ManagedRepository>>(emptyList()) }
    var addons by remember { mutableStateOf<List<ManagedAddon>>(emptyList()) }
    var selectedAddonIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var liveChannels by remember { mutableStateOf<List<ManagedLiveChannel>>(emptyList()) }
    var liveCategories by remember { mutableStateOf<List<ManagedLiveCategory>>(emptyList()) }
    var activePage by remember { mutableStateOf("repositories") }
    var hasDiscoveredRepositories by remember(client) { mutableStateOf(false) }
    var repositoryName by remember { mutableStateOf("") }
    var repositoryUrl by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var busyId by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var skippedMediaItems by remember { mutableStateOf<List<String>>(emptyList()) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var diagnosticsEnabled by remember { mutableStateOf(com.example.util.AppDiagnostics.isEnabled()) }
    // Keep per-channel visibility changes separate from the large catalog list.
    var channelVisibilityOverrides by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }

    suspend fun reload() {
        val api = client ?: throw IllegalStateException("انتهت جلسة المدير. أعد تسجيل الدخول.")
        val reposJson = api.adminAction("repositories.list").optJSONArray("data") ?: JSONArray()
        val addonJson = api.adminAction("addons.list").optJSONArray("data") ?: JSONArray()
        val channelJson = api.adminAction("live_channels.list").optJSONArray("data") ?: JSONArray()
        val categoryJson = api.adminAction("categories.list").optJSONArray("data") ?: JSONArray()
        repositories = buildList {
            for (i in 0 until reposJson.length()) {
                val x = reposJson.optJSONObject(i) ?: continue
                add(ManagedRepository(x.optString("id"), x.optString("name"),
                    x.optString("repository_url"), x.optString("repository_type"), x.optBoolean("is_enabled"),
                    x.optString("last_synced_at")))
            }
        }
        val loadedAddons = buildList {
            for (i in 0 until addonJson.length()) {
                val x = addonJson.optJSONObject(i) ?: continue
                val repositoryId = x.optString("repository_id")
                val repositoryName = repositories.firstOrNull { it.id == repositoryId }?.name.orEmpty()
                add(ManagedAddon(
                    x.optString("id"), repositoryId, repositoryName, x.optString("name"), x.optString("version"),
                    x.optString("target_section"), x.optString("source_type"),
                    x.optBoolean("is_approved"), x.optBoolean("is_enabled"),
                    x.optString("source_url"), x.optString("icon_url")
                ))
            }
        }.distinctBy { it.id }
        addons = loadedAddons
        selectedAddonIds = loadedAddons.filter { it.approved && it.enabled }.map { it.id }.toSet()
        liveChannels = buildList {
            for (i in 0 until channelJson.length()) {
                val x = channelJson.optJSONObject(i) ?: continue
                add(ManagedLiveChannel(
                    id = x.optString("id"),
                    title = x.optString("title"),
                    categoryId = x.optString("category_id"),
                    categoryName = x.optString("category_name"),
                    servers = x.optInt("available_servers"),
                    confidence = x.optDouble("classification_confidence"),
                    isManual = x.optBoolean("is_manual_category"),
                    visible = com.example.data.ChannelVisibilityStore.isVisible(context, x.optString("title"))
                ))
            }
        }
        liveCategories = buildList {
            for (i in 0 until categoryJson.length()) {
                val x = categoryJson.optJSONObject(i) ?: continue
                if (x.optString("content_type") == "live_tv" && x.optBoolean("is_active")) {
                    add(ManagedLiveCategory(x.optString("id"), x.optString("name")))
                }
            }
        }
    }

    LaunchedEffect(client, refreshKey) {
        isLoading = true
        error = null
        try {
            reload()
            // Discover every configured repository on first entry, including disabled repositories.
            // Discovery stores metadata only; approval and activation remain explicit admin actions.
            val api = client ?: throw IllegalStateException("انتهت جلسة المدير. أعد تسجيل الدخول.")
            if (!hasDiscoveredRepositories) {
                val allRepositories = repositories
                var discovered = 0
                for (repository in allRepositories) {
                    try {
                        val result = api.syncRepository(repository.id)
                        discovered += result.optJSONObject("result")?.optInt("saved") ?: 0
                    } catch (syncError: Exception) {
                        com.example.util.AppDiagnostics.report(
                            eventType = "repository_sync_failed",
                            severity = "error",
                            screen = "AdminAddons",
                            message = "Initial repository sync failed for ${repository.name}: ${syncError.message.orEmpty()}",
                            throwable = syncError
                        )
                        if (error == null) error = "تعذرت مزامنة ${repository.name}: ${syncError.message.orEmpty()}"
                    }
                }
                hasDiscoveredRepositories = true
                if (allRepositories.isNotEmpty()) reload()
                if (discovered > 0) status = "تم فحص ${allRepositories.size} مستودعاً واكتشاف أو تحديث $discovered إضافة. راجع الاعتماد والتفعيل."
            }
        } catch (e: Exception) {
            error = e.message ?: "تعذر تحميل بيانات Supabase"
            com.example.util.AppDiagnostics.report(
                eventType = "admin_addons_load_failed",
                severity = "error",
                screen = "AdminAddons",
                message = error.orEmpty(),
                throwable = e
            )
        }
        isLoading = false
    }

    Column(Modifier.fillMaxSize().background(AdminPalette.Background).verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onBack, modifier = Modifier.tvDashboardFocus(shape = RoundedCornerShape(10.dp))) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = gold)
            }
            Column(Modifier.weight(1f)) {
                Text("إدارة إضافات Supabase", color = gold, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text("المستودعات والإضافات المعتمدة", color = Color.LightGray, fontSize = 11.sp)
            }
            IconButton(onClick = { refreshKey++ }, modifier = Modifier.tvDashboardFocus(shape = RoundedCornerShape(10.dp))) {
                Icon(Icons.Default.Refresh, contentDescription = "تحديث", tint = gold)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            listOf(
                "repositories" to "إضافة مستودع",
                "cs3" to "مزامنة قنوات CS3",
                "channels" to "القنوات المباشرة",
                "diagnostics" to "التشخيص"
            ).forEach { (page, label) ->
                val selected = activePage == page
                Button(
                    onClick = { activePage = page },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selected) gold else AdminPalette.SurfaceWarm,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                ) { Text(label, fontSize = 11.sp) }
            }
        }

        if (activePage == "diagnostics") {
        Card(
            colors = CardDefaults.cardColors(containerColor = AdminPalette.Surface),
            border = BorderStroke(1.dp, gold.copy(alpha = 0.28f)),
            modifier = Modifier.adminSectionMotion().fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text("تشخيص التطبيق", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text("إرسال الأعطال وتوقف الواجهة إلى Supabase دون كلمات مرور أو رموز دخول", color = Color.LightGray, fontSize = 9.sp)
                }
                TextButton(onClick = {
                    com.example.util.AppDiagnostics.report(
                        eventType = "manual_test",
                        severity = "warning",
                        screen = "AdminAddons",
                        message = "Manual diagnostics connectivity test."
                    )
                    status = "تم وضع تقرير اختبار التشخيص في قائمة الإرسال."
                }, enabled = diagnosticsEnabled) {
                    Text("اختبار", color = gold)
                }
                Switch(
                    checked = diagnosticsEnabled,
                    onCheckedChange = {
                        diagnosticsEnabled = it
                        com.example.util.AppDiagnostics.setEnabled(it)
                    }
                )
            }
        }

        }

        if (activePage == "cs3") {
        Card(
            colors = CardDefaults.cardColors(containerColor = AdminPalette.SurfaceElevated),
            border = BorderStroke(1.dp, gold.copy(alpha = 0.35f)),
            modifier = Modifier.adminSectionMotion().fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text("فهرسة الأفلام والمسلسلات", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("استخراج محتوى الإضافات المعتمدة وحفظ مصادر التشغيل بشكل خاص", color = Color.LightGray, fontSize = 10.sp)
                }
                Button(
                    enabled = client != null && busyId != "sync_media_catalog",
                    onClick = {
                        scope.launch {
                            busyId = "sync_media_catalog"
                            error = null
                            status = null
                            skippedMediaItems = emptyList()
                            try {
                                // CS3 sources are indexed from the installed runtime. The legacy
                                // endpoint below only imports JSON sources and skips source_type=cs3.
                                val runtimeResult = onSyncInstalledMediaPlugins()
                                var totalSaved = 0
                                var totalSources = 0
                                var totalSkipped = 0
                                val skippedReport = mutableListOf<String>()
                                val token = adminAccessToken?.takeIf { it.isNotBlank() }
                                    ?: throw IllegalStateException("انتهت جلسة المدير. أعد تسجيل الدخول.")
                                for (section in listOf("movies", "series")) {
                                    val payload = JSONObject().put("section", section)
                                    val request = Request.Builder()
                                        .url("$ADMIN_API_BASE/functions/v1/media-catalog-sync")
                                        .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                                        .header("apikey", supabaseAnonKey)
                                        .header("Authorization", "Bearer $token")
                                        .header("Content-Type", "application/json")
                                        .build()
                                    val result = withContext(Dispatchers.IO) {
                                        OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS)
                                            .readTimeout(180, TimeUnit.SECONDS).build().newCall(request).execute().use { response ->
                                                val raw = response.body?.string().orEmpty()
                                                val json = JSONObject(raw)
                                                if (!response.isSuccessful || !json.optBoolean("ok")) {
                                                    throw IllegalStateException("فشلت فهرسة مصادر JSON لقسم $section (HTTP ${response.code}).")
                                                }
                                                json
                                            }
                                    }
                                    totalSaved += result.optInt("saved")
                                    totalSources += result.optInt("sources")
                                    totalSkipped += result.optInt("skipped")
                                    val details = result.optJSONArray("skipped_items") ?: JSONArray()
                                    for (i in 0 until details.length()) {
                                        val item = details.optJSONObject(i) ?: continue
                                        val addon = item.optString("addon").ifBlank { "إضافة غير معروفة" }
                                        val title = item.optString("title").ifBlank { "عنصر بلا عنوان" }
                                        val reason = item.optString("reason").ifBlank { "سبب غير محدد" }
                                        skippedReport += "$addon — $title: $reason"
                                    }
                                }
                                skippedMediaItems = skippedReport.take(250)
                                val runtimeRaw = runtimeResult.fold(
                                    onSuccess = { it },
                                    onFailure = { it.message.orEmpty() }
                                )
                                val runtimeDetails = runtimeRaw.substringAfter("\\nSKIPPED_ITEMS:\\n", "")
                                    .lines().map { it.trim() }.filter { it.isNotBlank() }
                                skippedReport += runtimeDetails
                                skippedMediaItems = skippedReport.distinct().take(250)
                                val runtimeMessage = runtimeRaw.substringBefore("\\nSKIPPED_ITEMS:\\n").trim()
                                val jsonMessage = "مصادر JSON: $totalSaved عنصر، $totalSources مصدر تشغيل، $totalSkipped متجاوز."
                                status = listOf(runtimeMessage, jsonMessage).filter { it.isNotBlank() }.joinToString(" ")
                                if (runtimeResult.isFailure && totalSaved == 0 && totalSources == 0) {
                                    error = runtimeMessage.ifBlank { "لا يوجد محتوى CS3 صالح للمزامنة." }
                                }
                            } catch (e: Exception) {
                                error = e.message ?: "تعذرت فهرسة المحتوى."
                            } finally {
                                busyId = null
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = gold, contentColor = Color.White),
                    modifier = Modifier.tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                ) {
                    if (busyId == "sync_media_catalog") {
                        CircularProgressIndicator(Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.CloudSync, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("فهرسة المحتوى")
                    }
                }
            }
        }
            if (skippedMediaItems.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = AdminPalette.SurfaceElevated),
                    border = BorderStroke(1.dp, Color(0xFFFFB36B).copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("العناصر التي لم تُستورد (${skippedMediaItems.size})", color = Color(0xFFFFB36B), fontWeight = FontWeight.Bold)
                        Text("هذه العناصر لم تُخفَ بصمت؛ يظهر هنا اسم الإضافة والعنصر وسبب عدم إدخاله. بعض العناصر تحتاج رابط تشغيل صالحاً أو تصحيح بيانات المصدر.", color = Color.LightGray, fontSize = 10.sp)
                        LazyColumn(Modifier.heightIn(max = 280.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            items(skippedMediaItems) { item ->
                                Text("• $item", color = Color.White, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }
        if (activePage == "repositories") {
        Card(colors = CardDefaults.cardColors(containerColor = AdminPalette.SurfaceElevated),
            shape = RoundedCornerShape(18.dp), elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("إضافة مستودع JSON", color = gold, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = repositoryName, onValueChange = { repositoryName = it },
                    label = { Text("اسم المستودع") }, singleLine = true, modifier = Modifier.fillMaxWidth().tvDashboardFocus(shape = RoundedCornerShape(10.dp)))
                OutlinedTextField(value = repositoryUrl, onValueChange = { repositoryUrl = it },
                    label = { Text("رابط فهرس JSON على raw.githubusercontent.com") },
                    singleLine = true, modifier = Modifier.fillMaxWidth().tvDashboardFocus(shape = RoundedCornerShape(10.dp)))
                Button(onClick = {
                    scope.launch {
                        busyId = "add_repository"; error = null; status = null
                        try {
                            val api = client ?: throw IllegalStateException("جلسة المدير غير متاحة")
                            val savedRepository = api.adminAction("repositories.upsert", JSONObject()
                                .put("name", repositoryName.trim())
                                .put("repository_url", repositoryUrl.trim().removeSuffix("/"))
                                .put("repository_type", "json_index"))
                                .optJSONObject("data")
                                ?: throw IllegalStateException("حُفظ الطلب دون إرجاع معرّف المستودع.")
                            val repositoryId = savedRepository.optString("id").trim()
                            if (repositoryId.isBlank()) {
                                throw IllegalStateException("لم يُرجع Supabase معرّف المستودع.")
                            }

                            // New repositories default to disabled. Enable before syncing so
                            // saving a repository cannot silently leave its add-on count at zero.
                            api.adminAction("repositories.set_enabled", JSONObject()
                                .put("id", repositoryId)
                                .put("is_enabled", true))

                            val syncResponse = api.syncRepository(repositoryId)
                            val syncResult = syncResponse.optJSONObject("result") ?: JSONObject()
                            val saved = syncResult.optInt("saved")
                            val skipped = syncResult.optInt("skipped")

                            repositoryName = ""
                            repositoryUrl = ""
                            status = "تم حفظ المستودع وتفعيله ومزامنته: $saved إضافة محفوظة أو محدّثة، $skipped متجاوزة. إعادة مزامنة الرابط نفسه تحدّث السجلات الموجودة دون إنشاء مستودع مكرر."
                            refreshKey++
                        } catch (e: Exception) { error = e.message }
                        busyId = null
                    }
                }, enabled = client != null && repositoryName.isNotBlank() && repositoryUrl.startsWith("https://"),
                    colors = ButtonDefaults.buttonColors(containerColor = gold, contentColor = Color.White),
                modifier = Modifier.tvDashboardFocus(shape = RoundedCornerShape(10.dp))) { Text("حفظ المستودع") }
            }
        }

        if (isLoading) CircularProgressIndicator(color = gold, modifier = Modifier.align(Alignment.CenterHorizontally))
        error?.let { Text(it, color = Color(0xFFFF7777), fontSize = 12.sp) }
        status?.let { Text(it, color = Color(0xFF8FE3A1), fontSize = 12.sp) }



        }
        if (activePage == "channels") {
            Text("القنوات المصنفة في Supabase (${liveChannels.size})", color = gold, fontWeight = FontWeight.Bold)
            LazyColumn(
                Modifier.heightIn(max = 260.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                items(liveChannels, key = { it.id }) { channel ->
                    var categoryMenu by remember(channel.id) { mutableStateOf(false) }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = AdminPalette.SurfaceWarm),
                        border = BorderStroke(1.dp, AdminPalette.Border.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(14.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 7.dp)
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(channel.title, color = Color.White, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f))
                                Text("${channel.servers} سيرفر", color = gold, fontSize = 11.sp)
                                Switch(
                                    checked = channelVisibilityOverrides[channel.id] ?: channel.visible,
                                    onCheckedChange = { visible ->
                                        // O(1) override update: do not copy/rebuild thousands of catalog rows per toggle.
                                        channelVisibilityOverrides = channelVisibilityOverrides + (channel.id to visible)
                                        com.example.data.ChannelVisibilityStore.setVisible(context, channel.title, visible)
                                        status = if (visible) "تم إظهار ${channel.title} في قائمة القنوات على هذا الجهاز." else "تم إخفاء ${channel.title} من قائمة القنوات على هذا الجهاز."
                                    },
                                    modifier = Modifier.tvDashboardFocus(shape = RoundedCornerShape(10.dp)),
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = gold)
                                )
                            }
                            Text(
                                "${channel.categoryName.ifBlank { "غير مصنف" }} · ${if (channel.isManual) "يدوي" else "تلقائي"} · ثقة ${(channel.confidence * 100).toInt()}%",
                                color = Color.LightGray, fontSize = 11.sp
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Button(
                                    onClick = { categoryMenu = true },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AdminPalette.SurfaceWarm, contentColor = gold
                                    ),
                                modifier = Modifier.tvDashboardFocus(shape = RoundedCornerShape(10.dp))) { Text("تغيير التصنيف") }
                                DropdownMenu(
                                    expanded = categoryMenu,
                                    onDismissRequest = { categoryMenu = false }
                                ) {
                                    liveCategories.forEach { category ->
                                        DropdownMenuItem(
                                            text = { Text(category.name) },
                                            onClick = {
                                                categoryMenu = false
                                                scope.launch {
                                                    try {
                                                        client?.adminAction(
                                                            "live_channels.set_category",
                                                            JSONObject()
                                                                .put("channel_id", channel.id)
                                                                .put("category_id", category.id)
                                                        )
                                                        status = "تم تغيير تصنيف ${channel.title}."
                                                        // Update only the affected row; avoid reloading every repository, add-on and channel.
                                                        liveChannels = liveChannels.map { row ->
                                                            if (row.id == channel.id) row.copy(categoryId = category.id, categoryName = category.name, isManual = true)
                                                            else row
                                                        }
                                                    } catch (e: Exception) {
                                                        error = e.message
                                                    }
                                                }
                                            }
                                        )
                                    }
                                }
                                if (channel.isManual) {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                try {
                                                    client?.adminAction(
                                                        "live_channels.reclassify",
                                                        JSONObject().put("channel_id", channel.id)
                                                    )
                                                    status = "تمت إعادة التصنيف التلقائي للقناة."
                                                    refreshKey++
                                                } catch (e: Exception) {
                                                    error = e.message
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = AdminPalette.SurfaceWarm, contentColor = Color.LightGray
                                        ),
                                    modifier = Modifier.tvDashboardFocus(shape = RoundedCornerShape(10.dp))) { Text("إعادة تلقائي") }
                                }
                            }
                        }
                    }
                }
            }
        } else if (activePage == "repositories") {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("المستودعات (${repositories.size})", color = gold, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Button(
                onClick = {
                    scope.launch {
                        busyId = "sync_all_repositories"
                        error = null
                        status = null
                        try {
                            val api = client ?: throw IllegalStateException("جلسة المدير غير متاحة")
                            val allRepos = repositories
                            if (allRepos.isEmpty()) throw IllegalStateException("لا توجد مستودعات محفوظة.")
                            var savedTotal = 0
                            var synced = 0
                            allRepos.forEach { repository ->
                                val result = api.syncRepository(repository.id)
                                savedTotal += result.optJSONObject("result")?.optInt("saved") ?: 0
                                synced++
                            }
                            status = "اكتملت مزامنة جميع المستودعات: $synced مستودع، $savedTotal إضافة مكتشفة."
                            refreshKey++
                        } catch (e: Exception) {
                            error = e.message ?: "تعذرت مزامنة المستودعات."
                        } finally {
                            busyId = null
                        }
                    }
                },
                enabled = client != null && repositories.isNotEmpty() && busyId != "sync_all_repositories",
                colors = ButtonDefaults.buttonColors(containerColor = gold, contentColor = Color.White),
                modifier = Modifier.tvDashboardFocus(shape = RoundedCornerShape(10.dp))
            ) {
                if (busyId == "sync_all_repositories") CircularProgressIndicator(Modifier.size(15.dp), color = Color.White, strokeWidth = 2.dp)
                else Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                Text("مزامنة الكل", modifier = Modifier.padding(start = 5.dp), fontSize = 11.sp)
            }
        }
        LazyColumn(Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            items(repositories, key = { it.id }) { repository ->
                Card(
                        colors = CardDefaults.cardColors(containerColor = AdminPalette.SurfaceWarm),
                        border = BorderStroke(1.dp, AdminPalette.Border.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(14.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 7.dp)
                    ) {
                    Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Storage, contentDescription = null, tint = gold)
                            Text(repository.name, color = Color.White, fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f))
                            Switch(checked = repository.enabled, onCheckedChange = { enabled ->
                                scope.launch {
                                    busyId = repository.id
                                    try {
                                        client?.adminAction("repositories.set_enabled",
                                            JSONObject().put("id", repository.id).put("is_enabled", enabled))
                                        if (enabled) hasDiscoveredRepositories = false
                                        refreshKey++
                                    } catch (e: Exception) { error = e.message }
                                    busyId = null
                                }
                            }, modifier = Modifier.tvDashboardFocus(shape = RoundedCornerShape(10.dp)))
                        }
                        Text(repository.url, color = Color.Gray, fontSize = 10.sp,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Button(onClick = {
                            scope.launch {
                                busyId = repository.id; error = null; status = null
                                try {
                                    val result = client?.syncRepository(repository.id)
                                        ?: throw IllegalStateException("جلسة المدير غير متاحة")
                                    val saved = result.optJSONObject("result")?.optInt("saved") ?: 0
                                    status = "اكتملت المزامنة: تم تسجيل $saved إضافة للمراجعة والاعتماد."
                                    refreshKey++
                                } catch (e: Exception) {
                                    error = e.message
                                    com.example.util.AppDiagnostics.report(
                                        eventType = "repository_sync_failed",
                                        severity = "error",
                                        screen = "AdminAddons",
                                        message = "Repository sync failed for ${repository.name}: ${e.message.orEmpty()}",
                                        throwable = e
                                    )
                                }
                                busyId = null
                            }
                        }, enabled = busyId != repository.id,
                            colors = ButtonDefaults.buttonColors(containerColor = AdminPalette.SurfaceWarm, contentColor = gold), modifier = Modifier.tvDashboardFocus(shape = RoundedCornerShape(10.dp))) {
                            Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("مزامنة من المستودع", modifier = Modifier.padding(start = 6.dp))
                        }
                    }
                }
            }
        }

        } else if (activePage == "cs3") {
        Card(
            colors = CardDefaults.cardColors(containerColor = AdminPalette.SurfaceElevated),
            border = BorderStroke(1.dp, AdminPalette.Border.copy(alpha = 0.55f)),
            shape = RoundedCornerShape(18.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text("مزامنة قنوات CS3 المثبتة", color = gold, fontWeight = FontWeight.Bold)
                Text(
                    "بعد اعتماد الإضافة وتفعيلها وتحميل قنواتها على هذا الجهاز، أرسل بيانات القنوات إلى Supabase لتصنيفها ودمج المتكرر منها كسيرفرات احتياطية.",
                    color = Color.LightGray, fontSize = 11.sp
                )
                Button(
                    onClick = onSyncInstalledLivePlugins,
                    enabled = client != null && !isLiveCatalogSyncing,
                    colors = ButtonDefaults.buttonColors(containerColor = gold, contentColor = Color.White),
                modifier = Modifier.tvDashboardFocus(shape = RoundedCornerShape(10.dp))) {
                    if (isLiveCatalogSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.Black
                        )
                        Text("جاري المزامنة...", modifier = Modifier.padding(start = 7.dp))
                    } else {
                        Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("مزامنة القنوات المثبتة", modifier = Modifier.padding(start = 7.dp))
                    }
                }
                liveCatalogSyncMessage?.let {
                    Text(it, color = if (it.startsWith("تمت")) Color(0xFF8FE3A1) else Color(0xFFFFB36B), fontSize = 11.sp)
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = AdminPalette.SurfaceElevated),
            border = BorderStroke(1.dp, gold.copy(alpha = 0.42f)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Extension, contentDescription = null, tint = gold)
                    Column(Modifier.weight(1f).padding(start = 8.dp)) {
                        Text("مكتبة إضافات CS3", color = Color.White, fontWeight = FontWeight.Bold)
                        Text("الإضافات المكتشفة من المستودعات، بما فيها الإضافات التي لم تعتمد بعد. اختر الإضافات المعتمدة لتفعيلها.", color = Color.LightGray, fontSize = 10.sp)
                    }
                    Text("${selectedAddonIds.size}/${addons.count { it.approved }}", color = gold, fontWeight = FontWeight.Bold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { selectedAddonIds = addons.filter { it.approved }.map { it.id }.toSet() },
                        enabled = addons.any { it.approved },
                        modifier = Modifier.weight(1f).tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                    ) { Text("اختيار المعتمدة", color = gold, fontSize = 11.sp) }
                    OutlinedButton(
                        onClick = { selectedAddonIds = emptySet() },
                        enabled = selectedAddonIds.isNotEmpty(),
                        modifier = Modifier.weight(1f).tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                    ) { Text("إلغاء الكل", color = gold, fontSize = 11.sp) }
                    Button(
                        onClick = {
                            scope.launch {
                                busyId = "save_addon_selection"
                                error = null
                                try {
                                    val api = client ?: throw IllegalStateException("جلسة المدير غير متاحة")
                                    addons.filter { it.approved }.forEach { addon ->
                                        val checked = addon.id in selectedAddonIds
                                        api.adminAction("addons.set_status", JSONObject()
                                            .put("id", addon.id)
                                            .put("is_approved", true)
                                            .put("is_enabled", checked))
                                    }
                                    status = "تم حفظ اختيار ${selectedAddonIds.size} إضافة معتمدة."
                                    refreshKey++
                                } catch (e: Exception) {
                                    error = e.message ?: "تعذر حفظ اختيار الإضافات."
                                } finally {
                                    busyId = null
                                }
                            }
                        },
                        enabled = client != null && busyId != "save_addon_selection",
                        colors = ButtonDefaults.buttonColors(containerColor = gold, contentColor = Color.White),
                        modifier = Modifier.tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                    ) {
                        if (busyId == "save_addon_selection") CircularProgressIndicator(Modifier.size(15.dp), color = Color.White, strokeWidth = 2.dp)
                        else Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("حفظ", modifier = Modifier.padding(start = 5.dp), fontSize = 11.sp)
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("إضافات المستودعات (${addons.size})", color = gold, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Button(
                onClick = {
                    scope.launch {
                        busyId = "discover_repository_addons"
                        error = null
                        status = null
                        try {
                            val api = client ?: throw IllegalStateException("جلسة المدير غير متاحة")
                            val allRepos = repositories
                            if (allRepos.isEmpty()) throw IllegalStateException("لا توجد مستودعات محفوظة.")
                            var discovered = 0
                            allRepos.forEach { repository ->
                                val result = api.syncRepository(repository.id)
                                discovered += result.optJSONObject("result")?.optInt("saved") ?: 0
                            }
                            reload()
                            hasDiscoveredRepositories = true
                            status = "اكتمل فحص ${allRepos.size} مستودعاً. تم اكتشاف أو تحديث $discovered إضافة. تظهر الإضافات غير المعتمدة أيضاً للمراجعة."
                        } catch (e: Exception) {
                            error = e.message ?: "تعذر اكتشاف إضافات المستودعات."
                        } finally {
                            busyId = null
                        }
                    }
                },
                enabled = client != null && repositories.isNotEmpty() && busyId != "discover_repository_addons",
                colors = ButtonDefaults.buttonColors(containerColor = gold, contentColor = Color.White),
                modifier = Modifier.tvDashboardFocus(shape = RoundedCornerShape(10.dp))
            ) {
                if (busyId == "discover_repository_addons") CircularProgressIndicator(Modifier.size(15.dp), color = Color.White, strokeWidth = 2.dp)
                else Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                Text("اكتشاف الكل", modifier = Modifier.padding(start = 5.dp), fontSize = 11.sp)
            }
        }
        error?.let { Text(it, color = Color(0xFFFF7777), fontSize = 12.sp) }
        status?.let { Text(it, color = Color(0xFF8FE3A1), fontSize = 12.sp) }
        LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            items(addons, key = { it.id }) { addon ->
                var sectionMenu by remember(addon.id) { mutableStateOf(false) }
                Card(
                        colors = CardDefaults.cardColors(containerColor = AdminPalette.SurfaceWarm),
                        border = BorderStroke(1.dp, AdminPalette.Border.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(14.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 7.dp)
                    ) {
                    Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (addon.iconUrl.startsWith("https://")) {
                                AsyncImage(
                                    model = addon.iconUrl,
                                    contentDescription = "أيقونة ${addon.name}",
                                    modifier = Modifier.size(42.dp),
                                    contentScale = ContentScale.Fit
                                )
                            } else {
                                Surface(color = AdminPalette.Surface, shape = RoundedCornerShape(10.dp), modifier = Modifier.size(42.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Extension, contentDescription = null, tint = gold, modifier = Modifier.size(24.dp))
                                    }
                                }
                            }
                            Column(Modifier.weight(1f)) {
                                Text(addon.name, color = Color.White, fontWeight = FontWeight.Bold)
                                Text("${addon.repositoryName.ifBlank { "مستودع غير معروف" }} · ${addon.sourceType.uppercase()} · ${addon.version.ifBlank { "بدون إصدار" }}", color = Color.LightGray, fontSize = 10.sp)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Checkbox(
                                    checked = addon.id in selectedAddonIds,
                                    onCheckedChange = { checked ->
                                        selectedAddonIds = if (checked) selectedAddonIds + addon.id else selectedAddonIds - addon.id
                                    },
                                    enabled = addon.approved && busyId != "save_addon_selection",
                                    colors = CheckboxDefaults.colors(checkedColor = gold, uncheckedColor = Color.LightGray)
                                )
                                Text("اختيار", color = Color.LightGray, fontSize = 9.sp)
                            }
                        }

                        if (addon.sourceUrl.startsWith("https://")) {
                            Button(
                                onClick = {
                                    scope.launch {
                                        busyId = "install_${addon.id}"
                                        error = null
                                        try {
                                            val result = onInstallAddon(addon.sourceUrl)
                                            result.fold(
                                                onSuccess = { status = "$it. راجع قائمة الإضافات لاعتماد SHA-256 وتفعيلها." },
                                                onFailure = { error = it.message ?: "تعذر تحميل الإضافة" }
                                            )
                                        } finally {
                                            busyId = null
                                        }
                                    }
                                },
                                enabled = busyId != "install_${addon.id}",
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AdminPalette.SurfaceWarm, contentColor = gold
                                ),
                            modifier = Modifier.tvDashboardFocus(shape = RoundedCornerShape(10.dp))) {
                                Text(if (busyId == "install_${addon.id}") "جاري التحميل..." else "تحميل الإضافة على هذا الجهاز")
                            }
                        }
                        Text("${addon.sourceType.uppercase()} · ${addon.version.ifBlank { "بدون رقم إصدار" }} · ${addon.section}",
                            color = Color.LightGray, fontSize = 11.sp)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(if (addon.approved) "معتمدة" else "بانتظار الاعتماد",
                                color = if (addon.approved) Color(0xFF8FE3A1) else Color(0xFFFFB36B),
                                fontSize = 11.sp, modifier = Modifier.weight(1f))
                            Button(onClick = { sectionMenu = true },
                                colors = ButtonDefaults.buttonColors(containerColor = AdminPalette.SurfaceWarm, contentColor = gold),
                            modifier = Modifier.tvDashboardFocus(shape = RoundedCornerShape(10.dp))) { Text("تغيير القسم") }
                            DropdownMenu(expanded = sectionMenu, onDismissRequest = { sectionMenu = false }) {
                                listOf("live_tv", "movies", "series", "mixed").forEach { section ->
                                    DropdownMenuItem(text = { Text(section) }, onClick = {
                                        sectionMenu = false
                                        scope.launch {
                                            try {
                                                client?.adminAction("addons.set_section",
                                                    JSONObject().put("id", addon.id).put("target_section", section))
                                                status = "تم تحديث قسم الإضافة."
                                                refreshKey++
                                            } catch (e: Exception) { error = e.message }
                                        }
                                    })
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (addon.enabled) "مفعّلة" else "متوقفة", color = Color.Gray,
                                fontSize = 11.sp, modifier = Modifier.weight(1f))
                            Button(onClick = {
                                scope.launch {
                                    busyId = "status_${addon.id}"
                                    error = null
                                    try {
                                        client?.adminAction("addons.set_status", JSONObject()
                                            .put("id", addon.id).put("is_approved", true)
                                            .put("is_enabled", !addon.enabled))
                                        if (!addon.enabled && addon.section in listOf("movies", "series", "mixed")) {
                                            var saved = 0
                                            var sources = 0
                                            val targets = if (addon.section == "mixed") listOf("movies", "series") else listOf(addon.section)
                                            for (target in targets) {
                                                val request = Request.Builder()
                                                    .url("$ADMIN_API_BASE/functions/v1/media-catalog-sync")
                                                    .post(JSONObject().put("section", target).toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                                                    .header("apikey", supabaseAnonKey)
                                                    .header("Authorization", "Bearer ${adminAccessToken.orEmpty()}")
                                                    .header("Content-Type", "application/json")
                                                    .build()
                                                val result = withContext(Dispatchers.IO) {
                                                    OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS)
                                                        .readTimeout(180, TimeUnit.SECONDS).build().newCall(request).execute().use { response ->
                                                            val json = JSONObject(response.body?.string().orEmpty())
                                                            if (!response.isSuccessful || !json.optBoolean("ok")) {
                                                                throw IllegalStateException("تعذر استخراج محتوى $target (HTTP ${response.code}).")
                                                            }
                                                            json
                                                        }
                                                }
                                                saved += result.optInt("saved")
                                                sources += result.optInt("sources")
                                            }
                                            status = "تم اعتماد الإضافة وفهرسة $saved عمل مع $sources مصدر تشغيل."
                                        } else {
                                            status = if (addon.enabled) "تم إيقاف الإضافة." else "تم اعتماد الإضافة وتفعيلها."
                                        }
                                        refreshKey++
                                    } catch (e: Exception) {
                                        error = e.message ?: "تعذر تحديث حالة الإضافة."
                                    } finally {
                                        busyId = null
                                    }
                                }
                            }, enabled = busyId != "status_${addon.id}", colors = ButtonDefaults.buttonColors(
                                containerColor = if (addon.enabled) AdminPalette.SurfaceWarm else gold,
                                contentColor = if (addon.enabled) Color.White else Color.Black
                            ), modifier = Modifier.tvDashboardFocus(shape = RoundedCornerShape(10.dp))) { Text(if (addon.enabled) "إيقاف" else "اعتماد وتفعيل") }
                        }
                    }
                }
            }
        }
        }
    }
}

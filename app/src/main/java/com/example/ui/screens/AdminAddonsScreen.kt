package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ui.theme.tvFocus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val PLUGINS_JSON_URL =
    "https://raw.githubusercontent.com/Abodabodd/re-3arabi/refs/heads/builds/plugins.json"

private val SECTION_OPTIONS = listOf(
    "live_tv" to "live_tv",
    "movies" to "movies",
    "series" to "series"
)

data class RemoteAddonItem(
    val id: String,
    val name: String,
    val internalName: String,
    val url: String,
    val iconUrl: String,
    val description: String,
    val version: Int,
    val status: Int,
    val language: String,
    val apiVersion: Int,
    val fileHash: String,
    val fileSize: Long,
    val repositoryUrl: String,
    val authors: List<String>,
    val tvTypes: List<String>,
    val isSelected: Boolean = false,
    val section: String = "movies"
)

private fun guessDefaultSection(tvTypes: List<String>): String {
    val normalized = tvTypes.map { it.trim().lowercase() }
    return when {
        normalized.any { it == "live" || it == "tvchannel" } -> "live_tv"
        normalized.any { it == "movie" } && normalized.none { it == "tvseries" } -> "movies"
        normalized.any { it == "tvseries" || it == "drama" || it == "asiandrama" } -> "series"
        else -> "movies"
    }
}

private suspend fun fetchPluginsCatalog(): Result<List<RemoteAddonItem>> = withContext(Dispatchers.IO) {
    try {
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
        val request = Request.Builder()
            .url(PLUGINS_JSON_URL)
            .get()
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                return@withContext Result.failure(Exception("فشل جلب قائمة الإضافات (HTTP ${response.code})"))
            }
            val rawBody = response.body?.string().orEmpty()
            val array = JSONArray(rawBody)
            val parsed = mutableListOf<RemoteAddonItem>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val name = obj.optString("name", "").trim()
                val url = obj.optString("url", "").trim()
                if (name.isEmpty() || url.isEmpty()) continue
                val internalName = obj.optString("internalName", name).trim().ifEmpty { name }
                val tvTypesArr = obj.optJSONArray("tvTypes")
                val tvTypes = buildList {
                    if (tvTypesArr != null) {
                        for (j in 0 until tvTypesArr.length()) {
                            val t = tvTypesArr.optString(j, "").trim()
                            if (t.isNotEmpty()) add(t)
                        }
                    }
                }
                val authorsArr = obj.optJSONArray("authors")
                val authors = buildList {
                    if (authorsArr != null) {
                        for (j in 0 until authorsArr.length()) {
                            val a = authorsArr.optString(j, "").trim()
                            if (a.isNotEmpty()) add(a)
                        }
                    }
                }
                val uniqueId = "$internalName|$url"
                parsed.add(
                    RemoteAddonItem(
                        id = uniqueId,
                        name = name,
                        internalName = internalName,
                        url = url,
                        iconUrl = obj.optString("iconUrl", "").trim(),
                        description = obj.optString("description", "").trim(),
                        version = obj.optInt("version", 1),
                        status = obj.optInt("status", 1),
                        language = obj.optString("language", "ar").trim(),
                        apiVersion = obj.optInt("apiVersion", 1),
                        fileHash = obj.optString("fileHash", "").trim(),
                        fileSize = obj.optLong("fileSize", 0L),
                        repositoryUrl = obj.optString("repositoryUrl", "").trim(),
                        authors = authors,
                        tvTypes = tvTypes,
                        isSelected = false,
                        section = guessDefaultSection(tvTypes)
                    )
                )
            }
            Result.success(parsed)
        }
    } catch (e: Exception) {
        Result.failure(Exception("تعذر الاتصال برابط الإضافات: ${e.message ?: "خطأ غير معروف"}"))
    }
}

private suspend fun syncSelectedAddonsToSupabase(
    supabaseUrl: String,
    supabaseAnonKey: String,
    adminSecret: String,
    selectedAddons: List<RemoteAddonItem>
): Result<String> = withContext(Dispatchers.IO) {
    try {
        val baseUrl = supabaseUrl.trim().removeSuffix("/").replace("/rest/v1", "").removeSuffix("/")
        if (baseUrl.isBlank()) {
            return@withContext Result.failure(Exception("عنوان Supabase غير مضبوط في التطبيق."))
        }
        val endpoint = "$baseUrl/functions/v1/admin-sync-addons"

        val addonsArray = JSONArray()
        for (addon in selectedAddons) {
            val tvArr = JSONArray().apply { addon.tvTypes.forEach { put(it) } }
            val authorsArr = JSONArray().apply { addon.authors.forEach { put(it) } }
            addonsArray.put(
                JSONObject().apply {
                    put("name", addon.name)
                    put("internalName", addon.internalName)
                    put("url", addon.url)
                    put("iconUrl", addon.iconUrl)
                    put("description", addon.description)
                    put("version", addon.version)
                    put("status", addon.status)
                    put("language", addon.language)
                    put("apiVersion", addon.apiVersion)
                    put("fileHash", addon.fileHash)
                    put("fileSize", addon.fileSize)
                    put("repositoryUrl", addon.repositoryUrl)
                    put("authors", authorsArr)
                    put("tvTypes", tvArr)
                    put("section", addon.section)
                }
            )
        }

        val payload = JSONObject().apply {
            put("source_url", PLUGINS_JSON_URL)
            put("addons", addonsArray)
        }

        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()

        val reqBuilder = Request.Builder()
            .url(endpoint)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("Content-Type", "application/json; charset=utf-8")
            .header("x-admin-secret", adminSecret.trim())

        if (supabaseAnonKey.isNotBlank()) {
            reqBuilder.header("apikey", supabaseAnonKey.trim())
            if (supabaseAnonKey.trim().startsWith("eyJ")) {
                reqBuilder.header("Authorization", "Bearer ${supabaseAnonKey.trim()}")
            }
        }

        client.newCall(reqBuilder.build()).execute().use { response ->
            val rawResp = response.body?.string().orEmpty()
            val parsedMsg = try {
                val obj = JSONObject(rawResp)
                obj.optString("message")
                    .ifBlank { obj.optString("error") }
                    .ifBlank { obj.optString("details") }
            } catch (_: Exception) {
                rawResp.take(180).trim()
            }

            if (response.isSuccessful) {
                val successText = if (parsedMsg.isNotBlank()) {
                    "تم تطبيق ${selectedAddons.size} إضافة بنجاح: $parsedMsg"
                } else {
                    "تم تطبيق ${selectedAddons.size} إضافة بنجاح."
                }
                Result.success(successText)
            } else {
                val errDetail = if (parsedMsg.isNotBlank()) " — $parsedMsg" else ""
                Result.failure(Exception("فشل الحفظ (HTTP ${response.code})$errDetail"))
            }
        }
    } catch (e: Exception) {
        Result.failure(Exception("خطأ أثناء الإرسال إلى admin-sync-addons: ${e.message ?: "خطأ غير معروف"}"))
    }
}

@Composable
fun AdminAddonsScreen(
    supabaseUrl: String,
    supabaseAnonKey: String,
    adminSecret: String,
    onAdminSecretChange: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(enabled = true) { onBack() }

    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var addons by remember { mutableStateOf<List<RemoteAddonItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var showSecret by remember { mutableStateOf(false) }

    var isSyncing by remember { mutableStateOf(false) }
    var syncStatusMessage by remember { mutableStateOf<String?>(null) }
    var syncIsSuccess by remember { mutableStateOf(false) }

    fun reloadCatalog() {
        coroutineScope.launch {
            isLoading = true
            loadError = null
            val result = fetchPluginsCatalog()
            result.onSuccess { list ->
                addons = list
                loadError = null
            }.onFailure { err ->
                loadError = err.message ?: "تعذر تحميل قائمة الإضافات"
            }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        reloadCatalog()
    }

    val selectedAddons by remember(addons) {
        derivedStateOf { addons.filter { it.isSelected } }
    }
    val allSelected by remember(addons) {
        derivedStateOf { addons.isNotEmpty() && addons.all { it.isSelected } }
    }

    val backgroundBrush = Brush.linearGradient(
        colors = listOf(Color(0xFF02081C), Color(0xFF0F205C), Color(0xFF02081C))
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("admin_addons_root"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Single compact top bar: Back + Title/Count + Compact Admin Secret + Select All + Refresh
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xFF0C163C))
                    .tvFocus(shape = CircleShape)
                    .testTag("admin_addons_back_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "رجوع إلى غرفة المدير",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.padding(end = 4.dp)) {
                Text(
                    text = "إضافات",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Text(
                    text = "${selectedAddons.size}/${addons.size}",
                    color = Color(0xFFFFD700),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }

            // Ultra-compact inline x-admin-secret input (no search bar!)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0C163C))
                    .border(1.dp, Color(0xFF2E4A7D), RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.VpnKey,
                    contentDescription = null,
                    tint = Color(0xFFFFD700),
                    modifier = Modifier.size(16.dp)
                )
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (adminSecret.isEmpty()) {
                        Text(
                            text = "x-admin-secret",
                            color = Color.Gray,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = adminSecret,
                        onValueChange = onAdminSecretChange,
                        singleLine = true,
                        visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                        textStyle = TextStyle(color = Color.White, fontSize = 12.sp),
                        cursorBrush = SolidColor(Color(0xFFFFD700)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_addons_secret_input")
                    )
                }
                IconButton(
                    onClick = { showSecret = !showSecret },
                    modifier = Modifier.testTag("admin_addons_toggle_secret_btn")
                ) {
                    Icon(
                        imageVector = if (showSecret) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = if (showSecret) "إخفاء السر" else "إظهار السر",
                        tint = Color.Gray,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            TextButton(
                onClick = {
                    val target = !allSelected
                    addons = addons.map { it.copy(isSelected = target) }
                },
                enabled = addons.isNotEmpty(),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0C163C))
                    .testTag("admin_addons_select_all_btn")
            ) {
                Text(
                    text = if (allSelected) "إلغاء الكل" else "تحديد الكل",
                    color = Color(0xFFFFD700),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }

            IconButton(
                onClick = { reloadCatalog() },
                enabled = !isLoading && !isSyncing,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xFF0C163C))
                    .tvFocus(shape = CircleShape)
                    .testTag("admin_addons_refresh_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "تحديث قائمة الإضافات",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Plugins list — gets almost the entire screen height!
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when {
                isLoading -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(color = Color(0xFFFFD700), modifier = Modifier.size(28.dp))
                        Text(text = "جاري جلب الإضافات...", color = Color.LightGray, fontSize = 12.sp)
                    }
                }

                loadError != null -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudOff,
                            contentDescription = null,
                            tint = Color(0xFFFF5252),
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = loadError.orEmpty(),
                            color = Color(0xFFFFB4AB),
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = { reloadCatalog() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD700)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("admin_addons_retry_load_btn")
                        ) {
                            Text("إعادة المحاولة", color = Color(0xFF0A1228), fontWeight = FontWeight.Bold)
                        }
                    }
                }

                addons.isEmpty() -> {
                    Text(
                        text = "لا توجد إضافات حالياً.",
                        color = Color.Gray,
                        fontSize = 13.sp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        items(addons, key = { it.id }) { addon ->
                            CompactAddonRow(
                                addon = addon,
                                onToggleSelected = {
                                    addons = addons.map {
                                        if (it.id == addon.id) it.copy(isSelected = !it.isSelected) else it
                                    }
                                },
                                onSelectSection = { newSection ->
                                    addons = addons.map {
                                        if (it.id == addon.id) it.copy(section = newSection) else it
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        // Compact bottom row: optional status message + Apply button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!syncStatusMessage.isNullOrBlank()) {
                val bgColor = if (syncIsSuccess) Color(0xFF0F3D2E) else Color(0xFF4A151B)
                val borderColor = if (syncIsSuccess) Color(0xFF22C55E) else Color(0xFFFF5252)
                val textColor = if (syncIsSuccess) Color(0xFF86EFAC) else Color(0xFFFFB4AB)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(bgColor)
                        .border(1.dp, borderColor, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("admin_addons_status_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (syncIsSuccess) Icons.Default.CheckCircle else Icons.Default.Error,
                        contentDescription = null,
                        tint = textColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = syncStatusMessage.orEmpty(),
                        color = textColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Button(
                onClick = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    val cleanSecret = adminSecret.trim()
                    if (selectedAddons.isEmpty()) {
                        syncIsSuccess = false
                        syncStatusMessage = "خطأ: اختر إضافة واحدة على الأقل."
                        return@Button
                    }
                    if (cleanSecret.isEmpty()) {
                        syncIsSuccess = false
                        syncStatusMessage = "خطأ: أدخل x-admin-secret أولاً."
                        return@Button
                    }
                    coroutineScope.launch {
                        isSyncing = true
                        syncStatusMessage = null
                        val result = syncSelectedAddonsToSupabase(
                            supabaseUrl = supabaseUrl,
                            supabaseAnonKey = supabaseAnonKey,
                            adminSecret = cleanSecret,
                            selectedAddons = selectedAddons
                        )
                        isSyncing = false
                        result.onSuccess { msg ->
                            syncIsSuccess = true
                            syncStatusMessage = msg
                        }.onFailure { err ->
                            syncIsSuccess = false
                            syncStatusMessage = err.message ?: "فشل حفظ الإضافات."
                        }
                    }
                },
                enabled = !isSyncing && !isLoading,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD700)),
                shape = RoundedCornerShape(9.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                modifier = Modifier
                    .then(if (syncStatusMessage.isNullOrBlank()) Modifier.fillMaxWidth() else Modifier.widthIn(min = 180.dp))
                    .height(48.dp)
                    .tvFocus(shape = RoundedCornerShape(9.dp))
                    .testTag("admin_addons_apply_btn")
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = Color(0xFF0A1228),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("جاري التطبيق...", color = Color(0xFF0A1228), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                } else {
                    Icon(
                        imageVector = Icons.Default.CloudUpload,
                        contentDescription = null,
                        tint = Color(0xFF0A1228),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (selectedAddons.isNotEmpty()) {
                            "تطبيق على التطبيق (${selectedAddons.size})"
                        } else {
                            "تطبيق على التطبيق"
                        },
                        color = Color(0xFF0A1228),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactAddonRow(
    addon: RemoteAddonItem,
    onToggleSelected: () -> Unit,
    onSelectSection: (String) -> Unit
) {
    val borderColor = if (addon.isSelected) Color(0xFFFFD700) else Color(0xFF1E2E69)
    val bgColor = if (addon.isSelected) Color(0xFF13224A) else Color(0xFF0C163C).copy(alpha = 0.92f)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("addon_item_${addon.internalName}"),
        color = bgColor,
        border = BorderStroke(if (addon.isSelected) 1.2.dp else 0.8.dp, borderColor),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { onToggleSelected() }
                .padding(start = 2.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Checkbox(
                checked = addon.isSelected,
                onCheckedChange = { onToggleSelected() },
                colors = CheckboxDefaults.colors(
                    checkedColor = Color(0xFFFFD700),
                    uncheckedColor = Color.Gray,
                    checkmarkColor = Color(0xFF0A1228)
                ),
                modifier = Modifier.testTag("addon_checkbox_${addon.internalName}")
            )

            if (addon.iconUrl.isNotBlank()) {
                AsyncImage(
                    model = addon.iconUrl,
                    contentDescription = addon.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF1E2D42))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF1E2D42)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Extension,
                        contentDescription = addon.name,
                        tint = Color(0xFFFFD700),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Name + version on one tight line
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = addon.name,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text(
                    text = "v${addon.version}",
                    color = Color(0xFF93C5FD),
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }

            // Inline compact section chips: live_tv / movies / series
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SECTION_OPTIONS.forEach { (key, label) ->
                    val active = addon.section == key
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (active) Color(0xFFFFD700) else Color(0xFF162447))
                            .border(
                                1.dp,
                                if (active) Color(0xFFFFD700) else Color(0xFF2E4A7D),
                                RoundedCornerShape(6.dp)
                            )
                            .tvFocus(shape = RoundedCornerShape(6.dp))
                            .clickable { onSelectSection(key) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("addon_section_${addon.internalName}_$key"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (active) Color(0xFF0A1228) else Color.White,
                            fontSize = 10.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AddonChannelLoadState
import com.example.ui.IPTVViewModel
import kotlinx.coroutines.launch

private val AdminBg = Color(0xFF080706)
private val AdminCard = Color(0xFF17110D)
private val AdminRaised = Color(0xFF241B15)
private val AdminAccent = Color(0xFFA66131)
private val AdminTextMuted = Color(0xFFA6A3A4)
private val AdminBorder = Color(0xFF493629)

@Composable
fun AdminPanelScreen(
    viewModel: IPTVViewModel,
    onBack: () -> Unit
) {
    SideEffect { com.example.util.AppDiagnostics.setCurrentScreen("AdminPanel") }
    BackHandler { onBack() }

    val isAdmin by viewModel.isAdminAuthenticated.collectAsState()
    val pluginRegistry by viewModel.pluginRegistry.collectAsState()
    val pluginMovies by viewModel.pluginMovies.collectAsState()
    val pluginSeries by viewModel.pluginSeries.collectAsState()
    val liveSections by viewModel.liveAddonSections.collectAsState()

    val liveCount = remember(liveSections) {
        liveSections.sumOf { section ->
            (section.state as? AddonChannelLoadState.Loaded)?.items?.size ?: 0
        }
    }
    val enabledPluginCount = remember(pluginRegistry) {
        pluginRegistry.plugins.count { it.enabled }
    }

    val scope = rememberCoroutineScope()
    var addonUrl by remember { mutableStateOf("") }
    var isConnecting by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var isApproving by remember { mutableStateOf(false) }
    var pendingApprovalId by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf("") }
    var adminSection by remember { mutableStateOf("home") }

    val pendingPlugin = pluginRegistry.plugins.firstOrNull { it.pluginId == pendingApprovalId }

    if (!isAdmin) {
        Column(
            modifier = Modifier.fillMaxSize().background(AdminBg).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("جلسة المدير غير متاحة", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Text("سجّل الدخول بحساب المدير ثم افتح غرفة المدير.", color = AdminTextMuted)
            Spacer(Modifier.height(18.dp))
            Button(onClick = onBack) { Text("رجوع") }
        }
        return
    }

    if (adminSection == "subscribers") {
        SubscriberAccountsScreen(viewModel = viewModel, onBack = { adminSection = "home" })
        return
    }
    if (adminSection == "home") {
        Column(Modifier.fillMaxSize().background(AdminBg).padding(24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = AdminAccent) }
                Column {
                    Text("غرفة المدير", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text("اختر القسم الذي تريد إدارته", color = AdminTextMuted, fontSize = 12.sp)
                }
            }
            AdminSectionCard("ربط الإضافات", "إضافة رابط جديد والاتصال به وفحصه", Icons.Default.Link) { adminSection = "addons" }
            AdminSectionCard("حسابات المشتركين", "إنشاء الاشتراكات وتعديل المدة والحالة", Icons.Default.Tv) { adminSection = "subscribers" }
            AdminSectionCard("المحتوى وSupabase", "عرض المحتوى المكتشف وحفظه في قاعدة البيانات", Icons.Default.Save) { adminSection = "catalog" }
        }
        return
    }

    Column(
        modifier = Modifier.fillMaxSize().background(AdminBg).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = AdminAccent)
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("غرفة المدير", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text("ربط الإضافات وإدارة المشتركين", color = AdminTextMuted, fontSize = 12.sp)
            }
            Button(onClick = { adminSection = "home" }, colors = ButtonDefaults.buttonColors(containerColor = AdminRaised), shape = RoundedCornerShape(10.dp)) {
                Text("الأقسام", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (adminSection != "catalog") {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = AdminCard),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Link, contentDescription = null, tint = AdminAccent)
                    Spacer(Modifier.width(9.dp))
                    Text("ربط الإضافة", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedTextField(
                    value = addonUrl,
                    onValueChange = { addonUrl = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("رابط الإضافة") },
                    placeholder = { Text("https://...") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AdminAccent,
                        unfocusedBorderColor = AdminBorder,
                        focusedLabelColor = AdminAccent,
                        cursorColor = AdminAccent,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    )
                )
                Button(
                    onClick = {
                        val url = addonUrl.trim()
                        if (url.isBlank() || isConnecting) return@Button
                        scope.launch {
                            isConnecting = true
                            statusMessage = "جارٍ الاتصال وفحص رابط الإضافة..."
                            pendingApprovalId = null
                            try {
                                val result = viewModel.pluginHost.connectAndAddUrl(url)
                                result.onSuccess { message ->
                                    val candidate = viewModel.pluginHost.registry.value.plugins.firstOrNull {
                                        it.sourceUrl.equals(url, ignoreCase = true)
                                    }
                                    if (candidate != null && !candidate.hasSignature &&
                                        (!candidate.userApprovedUnsigned || !candidate.approvedSha256.equals(candidate.sha256, true))
                                    ) {
                                        pendingApprovalId = candidate.pluginId
                                        statusMessage = "تم فحص الإضافة. يلزم اعتمادها صراحة قبل تشغيلها."
                                    } else {
                                        viewModel.pluginHost.syncEnabledPluginsAndAwait()
                                        viewModel.loadSelectedContentOnce(forceRefresh = true).join()
                                        statusMessage = message
                                    }
                                }.onFailure { error ->
                                    statusMessage = error.message ?: "تعذر الاتصال برابط الإضافة."
                                }
                            } catch (error: Exception) {
                                statusMessage = error.message ?: "تعذر الاتصال أو تحميل محتوى الإضافة."
                            } finally {
                                isConnecting = false
                            }
                        }
                    },
                    enabled = addonUrl.isNotBlank() && !isConnecting,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = AdminAccent, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (isConnecting) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("جارٍ الاتصال...")
                    } else {
                        Text("اتصال بالإضافة", fontWeight = FontWeight.Bold)
                    }
                }
                if (pendingPlugin != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = AdminRaised,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("اعتماد الإضافة", color = Color.White, fontWeight = FontWeight.Bold)
                            Text(
                                "هذه الإضافة لا تحمل توقيعاً موثوقاً. راجع بصمة SHA-256 قبل السماح بتشغيلها.",
                                color = AdminTextMuted,
                                fontSize = 12.sp
                            )
                            Text(pendingPlugin.sha256, color = AdminAccent, fontSize = 10.sp)
                            Button(
                                onClick = {
                                    scope.launch {
                                        isApproving = true
                                        try {
                                            val approved = viewModel.pluginHost.approveUnsignedPlugin(pendingPlugin.pluginId, true)
                                            approved.onSuccess {
                                                viewModel.pluginHost.syncEnabledPluginsAndAwait()
                                                viewModel.loadSelectedContentOnce(forceRefresh = true).join()
                                                pendingApprovalId = null
                                                statusMessage = "تم اعتماد الإضافة وبدء تحميل محتواها."
                                            }.onFailure { error ->
                                                statusMessage = error.message ?: "تعذر اعتماد الإضافة."
                                            }
                                        } catch (error: Exception) {
                                            statusMessage = error.message ?: "تعذر اعتماد الإضافة."
                                        } finally {
                                            isApproving = false
                                        }
                                    }
                                },
                                enabled = !isApproving,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = AdminAccent, contentColor = Color.White)
                            ) {
                                if (isApproving) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White)
                                else Text("اعتماد الإضافة بعد الفحص")
                            }
                        }
                    }
                }
                if (statusMessage.isNotBlank()) {
                    Text(statusMessage, color = AdminTextMuted, fontSize = 12.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (enabledPluginCount > 0) Icons.Default.CloudDone else Icons.Default.Link,
                        contentDescription = null,
                        tint = if (enabledPluginCount > 0) Color(0xFF7C877A) else AdminTextMuted
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (enabledPluginCount > 0) "حالة الاتصال: متصل" else "حالة الاتصال: غير متصل",
                        color = if (enabledPluginCount > 0) Color(0xFF7C877A) else AdminTextMuted,
                        fontSize = 12.sp
                    )
                }
            }
        }

        }
        if (adminSection != "addons") {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = AdminCard),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("إحصاء المحتوى المكتشف", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ContentCountCard("القنوات", liveCount, Icons.Default.LiveTv, Modifier.weight(1f))
                    ContentCountCard("الأفلام", pluginMovies.size, Icons.Default.Movie, Modifier.weight(1f))
                    ContentCountCard("المسلسلات", pluginSeries.size, Icons.Default.Tv, Modifier.weight(1f))
                }
                Button(
                    onClick = {
                        if (isSaving) return@Button
                        scope.launch {
                            isSaving = true
                            statusMessage = "جارٍ حفظ المحتوى المكتشف في Supabase..."
                            try {
                                val result = viewModel.syncAllSubscriberCatalogsToSupabase()
                                statusMessage = result.fold(
                                    onSuccess = { "تم حفظ المحتوى في Supabase: $it" },
                                    onFailure = { "فشل حفظ المحتوى: ${it.message ?: "خطأ غير معروف"}" }
                                )
                            } catch (error: Exception) {
                                statusMessage = "فشل حفظ المحتوى: ${error.message ?: "خطأ غير معروف"}"
                            } finally {
                                isSaving = false
                            }
                        }
                    },
                    enabled = !isSaving && (liveCount + pluginMovies.size + pluginSeries.size) > 0,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = AdminAccent, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("جارٍ الحفظ...")
                    } else {
                        Icon(Icons.Default.Save, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("حفظ المحتوى في Supabase", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        }
        }
    }
}

@Composable
private fun AdminSectionCard(title: String, description: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = AdminCard), shape = RoundedCornerShape(18.dp)) {
        Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(icon, contentDescription = null, tint = AdminAccent, modifier = Modifier.size(30.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(description, color = AdminTextMuted, fontSize = 12.sp)
            }
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = AdminTextMuted)
        }
    }
}

@Composable
private fun ContentCountCard(
    label: String,
    count: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = AdminRaised),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(icon, contentDescription = null, tint = AdminAccent, modifier = Modifier.size(22.dp))
            Text(label, color = AdminTextMuted, fontSize = 11.sp)
            Text(count.toString(), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
    }
}

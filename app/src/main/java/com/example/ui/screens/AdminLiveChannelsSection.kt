package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AdminManagedLiveChannel
import com.example.data.SupabaseLiveCatalogRepository
import kotlinx.coroutines.launch

@Composable
internal fun AdminLiveChannelsSection(
    adminAccessToken: String?,
    isSyncingLiveCatalog: Boolean,
    syncMessage: String?,
    onSyncPluginsToSupabase: () -> Unit,
    onNavigatePlugins: () -> Unit
) {
    val repository = remember { SupabaseLiveCatalogRepository() }
    val scope = rememberCoroutineScope()
    var channels by remember { mutableStateOf<List<AdminManagedLiveChannel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var savingId by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var showHidden by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    fun reload() {
        val token = adminAccessToken.orEmpty()
        if (token.isBlank()) {
            error = "جلسة المدير غير متاحة. أعد تسجيل الدخول."
            return
        }
        scope.launch {
            isLoading = true
            error = null
            repository.fetchAdminChannels(token).onSuccess {
                channels = it
                notice = "تم تحميل ${it.size} قناة من Supabase."
            }.onFailure {
                error = it.message ?: "تعذر تحميل القنوات."
            }
            isLoading = false
        }
    }

    LaunchedEffect(adminAccessToken) { reload() }

    val filtered = remember(channels, query, showHidden) {
        channels.filter { channel ->
            (showHidden || (channel.isActive && channel.isPublished)) &&
                (query.isBlank() || channel.title.contains(query.trim(), ignoreCase = true) ||
                    channel.categoryName.contains(query.trim(), ignoreCase = true))
        }
    }
    val visibleCount = channels.count { it.isActive && it.isPublished }
    val hiddenCount = channels.size - visibleCount

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("admin_live_channels_lazy_list"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.LiveTv, contentDescription = null, tint = AdminPalette.AccentCopper, modifier = Modifier.size(28.dp))
                    Column(Modifier.weight(1f)) {
                        Text("إدارة القنوات المباشرة", color = AdminPalette.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("التحكم في نشر القنوات مركزياً عبر Supabase", color = AdminPalette.TextMuted, fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = { reload() },
                        enabled = !isLoading && savingId == null,
                        modifier = Modifier.tvDashboardFocus(shape = RoundedCornerShape(10.dp)),
                        border = BorderStroke(1.dp, AdminPalette.AccentCopper.copy(alpha = 0.55f))
                    ) {
                        if (isLoading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(Modifier.width(5.dp))
                        Text("تحديث")
                    }
                    Button(
                        onClick = onSyncPluginsToSupabase,
                        enabled = !isSyncingLiveCatalog && savingId == null,
                        modifier = Modifier.tvDashboardFocus(shape = RoundedCornerShape(10.dp)),
                        colors = ButtonDefaults.buttonColors(containerColor = AdminPalette.AccentCopper, contentColor = AdminPalette.Background)
                    ) {
                        if (isSyncingLiveCatalog) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = AdminPalette.Background)
                        else Icon(Icons.Default.CloudUpload, contentDescription = null)
                        Spacer(Modifier.width(5.dp))
                        Text("مزامنة الإضافات")
                    }
                }

                if (!syncMessage.isNullOrBlank()) StatusBanner(syncMessage)
                if (!notice.isNullOrBlank()) StatusBanner(notice.orEmpty())
                if (!error.isNullOrBlank()) StatusBanner("خطأ: ${error}")

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    AdminMetricCard("إجمالي القنوات", channels.size.toString(), Modifier.weight(1f))
                    AdminMetricCard("المنشورة", visibleCount.toString(), Modifier.weight(1f))
                    AdminMetricCard("المخفية", hiddenCount.toString(), Modifier.weight(1f))
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("ابحث عن قناة أو تصنيف") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    colors = adminTextFieldColors()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("إظهار القنوات المخفية في القائمة", color = AdminPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    Switch(checked = showHidden, onCheckedChange = { showHidden = it })
                }
                if (channels.isEmpty() && !isLoading) {
                    AdminEmptyStateCard(
                        title = "لا توجد قنوات في كتالوج Supabase",
                        subtitle = "زامن إضافات البث المعتمدة أولاً، ثم ستظهر القنوات هنا للتحكم في نشرها.",
                        icon = Icons.Default.LiveTv,
                        actionLabel = "إدارة الإضافات",
                        onAction = onNavigatePlugins
                    )
                }
            }
        }

        items(filtered, key = { it.id }) { channel ->
            val visible = channel.isActive && channel.isPublished
            Surface(
                color = AdminPalette.Surface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (visible) AdminPalette.BorderSubtle else AdminPalette.AccentRed.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(channel.title, color = AdminPalette.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(channel.categoryName, color = AdminPalette.TextMuted, fontSize = 10.sp, maxLines = 1)
                    }
                    Text(if (visible) "منشورة" else "مخفية", color = if (visible) AdminPalette.Sage else AdminPalette.AccentRed, fontSize = 10.sp)
                    if (savingId == channel.id) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Switch(
                        checked = visible,
                        enabled = savingId == null,
                        onCheckedChange = { next ->
                            val token = adminAccessToken.orEmpty()
                            scope.launch {
                                savingId = channel.id
                                error = null
                                repository.setAdminChannelVisibility(channel.id, next, token)
                                    .onSuccess {
                                        channels = channels.map { item ->
                                            if (item.id == channel.id) item.copy(isActive = next, isPublished = next) else item
                                        }
                                        notice = if (next) "تم نشر القناة في Supabase." else "تم إخفاء القناة من كتالوج المستخدمين."
                                    }
                                    .onFailure { error = it.message ?: "تعذر حفظ حالة القناة." }
                                savingId = null
                            }
                        }
                    )
                }
            }
        }

        if (filtered.isEmpty() && channels.isNotEmpty()) {
            item {
                Text("لا توجد نتائج مطابقة.", color = AdminPalette.TextMuted, modifier = Modifier.padding(16.dp))
            }
        }
    }
}

@Composable
private fun AdminMetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = AdminPalette.Surface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, AdminPalette.BorderSubtle)
    ) {
        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, color = AdminPalette.AccentCopper, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(label, color = AdminPalette.TextMuted, fontSize = 10.sp)
        }
    }
}

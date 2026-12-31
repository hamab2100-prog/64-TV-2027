package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.tvFocus
import com.example.data.PlaylistItem
import com.example.data.ChannelVisibilityStore
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.sixtyfourtv.cloudstream.runtime.PluginCompatibilityStatus
import com.sixtyfourtv.cloudstream.runtime.PluginLoadStage
import com.sixtyfourtv.cloudstream.runtime.PluginRepositoryRecord
import com.sixtyfourtv.cloudstream.runtime.PluginRuntimeState
import com.sixtyfourtv.cloudstream.runtime.PluginSectionKey
import com.sixtyfourtv.cloudstream.runtime.PluginSourceType
import com.sixtyfourtv.cloudstream.runtime.RegisteredPluginRecord
import com.sixtyfourtv.cloudstream.runtime.SecurityDecision
import java.util.Locale

internal val AdminBgBlack = AdminPalette.Background
internal val AdminSurfaceDark = AdminPalette.Surface
internal val AdminSurfaceElevated = AdminPalette.SurfaceElevated
internal val AdminBorderDark = AdminPalette.BorderSubtle
internal val AdminGold = AdminPalette.AccentRed
internal val AdminGoldSoft = AdminPalette.AccentRedSoft
internal val AdminTextMuted = AdminPalette.TextMuted
internal val AdminSuccessGreen = Color(0xFF2DD47E)
internal val AdminDangerRed = Color(0xFFFF5A5F)
internal val AdminWarningAmber = Color(0xFFFFB020)

@Composable
internal fun AdminUploadCs3Section(
    localPlugins: List<RegisteredPluginRecord>,
    runtimeStates: Map<String, PluginRuntimeState>,
    isBusy: Boolean,
    statusMessage: String,
    onPickCs3File: () -> Unit,
    onToggleEnable: (String, Boolean) -> Unit,
    onApproveUnsigned: (String, Boolean) -> Unit,
    onUpdateRouting: (String, Set<PluginSectionKey>, Boolean) -> Unit,
    onRetryPlugin: (String) -> Unit,
    onDeletePlugin: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(
            modifier = Modifier.adminSectionMotion().fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = AdminSurfaceDark),
            border = BorderStroke(1.dp, AdminBorderDark),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.UploadFile, contentDescription = null, tint = AdminGold)
                    Text(
                        text = "رفع وفحص إضافة CS3 من الجهاز",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "يتم فحص سلامة الأرشيف، manifest.json، وclasses.dex، وبصمة SHA-256، وحالة التوقيع الرقمي قبل أي تحميل. لا يحتاج التطبيق إلى صلاحيات تخزين واسعة.",
                    color = AdminTextMuted,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
                Button(
                    onClick = onPickCs3File,
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = AdminGold, contentColor = Color.Black),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .tvDashboardFocus(shape = RoundedCornerShape(12.dp))
                        .testTag("admin_pick_cs3_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.Black)
                    } else {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("اختيار ملف .cs3 من الجهاز", fontWeight = FontWeight.Bold)
                    }
                }
                // Honest Android 14 W^X vs sandbox note
                Surface(
                    color = AdminWarningAmber.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AdminWarningAmber.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = AdminWarningAmber, modifier = Modifier.size(18.dp))
                        Text(
                            text = "تنبيه أمني: ${SecurityDecision.SANDBOX_WARNING}",
                            color = AdminWarningAmber,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
                if (statusMessage.isNotBlank()) {
                    StatusBanner(statusMessage)
                }
            }
        }

        Text(
            text = "الإضافات المرفوعة محلياً (${localPlugins.size})",
            color = AdminGold,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )

        if (localPlugins.isEmpty()) {
            EmptyPluginsCard(
                title = "لا توجد إضافات CS3 مرفوعة بعد",
                subtitle = "اختر ملف .cs3 من جهازك لفحصه وإضافته بأمان إلى 64 TV."
            )
        } else {
            localPlugins.forEach { plugin ->
                PluginManagementCard(
                    plugin = plugin,
                    runtimeState = runtimeStates[plugin.pluginId],
                    isBusy = isBusy,
                    onToggleEnable = onToggleEnable,
                    onApproveUnsigned = onApproveUnsigned,
                    onUpdateRouting = onUpdateRouting,
                    onRetryPlugin = onRetryPlugin,
                    onDeletePlugin = onDeletePlugin
                )
            }
        }
    }
}

@Composable
internal fun AdminPluginLinksSection(
    repositories: List<PluginRepositoryRecord>,
    remotePlugins: List<RegisteredPluginRecord>,
    runtimeStates: Map<String, PluginRuntimeState>,
    isBusy: Boolean,
    statusMessage: String,
    onConnectUrl: (String) -> Unit,
    onRefreshRepo: (String) -> Unit,
    onDeleteRepo: (String) -> Unit,
    onToggleEnable: (String, Boolean) -> Unit,
    onApproveUnsigned: (String, Boolean) -> Unit,
    onUpdateRouting: (String, Set<PluginSectionKey>, Boolean) -> Unit,
    onRetryPlugin: (String) -> Unit,
    onDeletePlugin: (String) -> Unit,
    onOpenSupabaseAddons: () -> Unit
) {
    var urlInput by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(
            modifier = Modifier.adminSectionMotion().fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = AdminSurfaceDark),
            border = BorderStroke(1.dp, AdminBorderDark),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Hub, contentDescription = null, tint = AdminGold)
                    Text(
                        text = "إضافة رابط مستودع أو ملف CS3 مباشر",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "يدعم رابط ملف .cs3 مباشر أو رابط فهرس JSON (مثل plugins.json) لاكتشاف جميع الإضافات تلقائياً وحفظها محلياً.",
                    color = AdminTextMuted,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("رابط المستودع JSON أو ملف .cs3") },
                    placeholder = { Text("https://example.com/plugins.json", color = Color.Gray, fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Default.Link, contentDescription = null, tint = AdminGold) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_plugin_url_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = AdminGold,
                        unfocusedBorderColor = AdminBorderDark,
                        cursorColor = AdminGold
                    )
                )
                Button(
                    onClick = {
                        val trimmed = urlInput.trim()
                        if (trimmed.isNotEmpty()) {
                            onConnectUrl(trimmed)
                        }
                    },
                    enabled = !isBusy && urlInput.trim().isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = AdminGold, contentColor = Color.Black),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .tvDashboardFocus(shape = RoundedCornerShape(12.dp))
                        .testTag("admin_connect_plugin_url_btn")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.Black)
                    } else {
                        Icon(Icons.Default.AddLink, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("اتصال وإضافة", fontWeight = FontWeight.Bold)
                    }
                }
                if (statusMessage.isNotBlank()) {
                    StatusBanner(statusMessage)
                }
            }
        }

        if (repositories.isNotEmpty()) {
            Text(
                text = "المستودعات المتصلة (${repositories.size})",
                color = AdminGold,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            repositories.forEach { repo ->
                Card(
                    modifier = Modifier.adminSectionMotion().fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = AdminSurfaceElevated),
                    border = BorderStroke(1.dp, AdminBorderDark),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = repo.title.ifBlank { "مستودع إضافات" },
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = repo.repoUrl,
                                    color = AdminTextMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "الإضافات المكتشفة: ${repo.discoveredPluginCount}",
                                    color = AdminGold,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            IconButton(
                                onClick = { onRefreshRepo(repo.repoUrl) },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                                    .testTag("admin_refresh_repo_${repo.repoUrl.hashCode()}")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "تحديث المستودع", tint = AdminGold)
                            }
                            IconButton(
                                onClick = { onDeleteRepo(repo.repoUrl) },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                                    .testTag("admin_delete_repo_${repo.repoUrl.hashCode()}")
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "حذف المستودع", tint = AdminDangerRed)
                            }
                        }
                    }
                }
            }
        }

        Text(
            text = "الإضافات المكتشفة والمضافة بالرابط (${remotePlugins.size})",
            color = AdminGold,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )

        if (remotePlugins.isEmpty()) {
            EmptyPluginsCard(
                title = "لا توجد إضافات من روابط بعد",
                subtitle = "أضف رابط مستودع JSON أو رابط ملف .cs3 مباشر لعرض الإضافات المتاحة."
            )
        } else {
            remotePlugins.forEach { plugin ->
                PluginManagementCard(
                    plugin = plugin,
                    runtimeState = runtimeStates[plugin.pluginId],
                    isBusy = isBusy,
                    onToggleEnable = onToggleEnable,
                    onApproveUnsigned = onApproveUnsigned,
                    onUpdateRouting = onUpdateRouting,
                    onRetryPlugin = onRetryPlugin,
                    onDeletePlugin = onDeletePlugin
                )
            }
        }

        // Preserve access to the existing Supabase global addons manager
        OutlinedCard(
            onClick = onOpenSupabaseAddons,
            colors = CardDefaults.outlinedCardColors(containerColor = AdminSurfaceDark),
            border = BorderStroke(1.dp, AdminGold.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .tvDashboardFocus(shape = RoundedCornerShape(14.dp))
                .testTag("admin_addons_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Default.CloudSync, contentDescription = null, tint = AdminGold)
                Column(modifier = Modifier.weight(1f)) {
                    Text("مزامنة إضافات Supabase العامة", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text("إدارة فهرس الإضافات السحابي الحالي", color = AdminTextMuted, fontSize = 11.sp)
                }
                Icon(Icons.Default.ChevronLeft, contentDescription = null, tint = AdminGold)
            }
        }
    }
}

@Composable
private fun PluginManagementCard(
    plugin: RegisteredPluginRecord,
    runtimeState: PluginRuntimeState?,
    isBusy: Boolean,
    onToggleEnable: (String, Boolean) -> Unit,
    onApproveUnsigned: (String, Boolean) -> Unit,
    onUpdateRouting: (String, Set<PluginSectionKey>, Boolean) -> Unit,
    onRetryPlugin: (String) -> Unit,
    onDeletePlugin: (String) -> Unit
) {
    val stage = runtimeState?.stage ?: if (plugin.enabled) PluginLoadStage.IDLE else PluginLoadStage.DISABLED
    val needsUnsignedApproval = plugin.localFilePath.isNotBlank() &&
        !plugin.hasSignature &&
        (!plugin.userApprovedUnsigned || !plugin.approvedSha256.equals(plugin.sha256, ignoreCase = true))

    val detectedSections = (
        plugin.detectedSections +
            runtimeState?.detectedSections.orEmpty() +
            PluginSectionKey.detectFromTvTypes(plugin.tvTypes)
        )
    val effectiveSections = plugin.effectiveSections()

    val liveCount = runtimeState?.sections?.get(PluginSectionKey.LIVE)?.items?.size ?: 0
    val movieCount = runtimeState?.sections?.get(PluginSectionKey.MOVIE)?.items?.size ?: 0
    val seriesCount = runtimeState?.sections?.get(PluginSectionKey.SERIES)?.items?.size ?: 0

    val statusText = when {
        plugin.compatibilityStatus == PluginCompatibilityStatus.INCOMPATIBLE -> "غير متوافقة"
        plugin.compatibilityStatus == PluginCompatibilityStatus.NEEDS_DEPENDENCIES || plugin.missingDependencies.isNotEmpty() -> "تحتاج اعتماديات"
        stage == PluginLoadStage.ERROR || plugin.compatibilityStatus == PluginCompatibilityStatus.LOAD_FAILED -> "فشل التحميل"
        needsUnsignedApproval || stage == PluginLoadStage.PENDING_TRUST -> "تنتظر موافقة المستخدم"
        !plugin.enabled -> "معطّلة"
        stage == PluginLoadStage.LOADING_PAGE_1 || stage == PluginLoadStage.SYNCING_REMAINING -> "جاري المزامنة..."
        stage == PluginLoadStage.READY || stage == PluginLoadStage.CACHED -> "متوافقة وجاهزة"
        plugin.compatibilityStatus == PluginCompatibilityStatus.COMPATIBLE_READY -> "متوافقة (فحص ساكن)"
        else -> "تنتظر الفحص / التحميل"
    }
    val statusColor = when {
        plugin.compatibilityStatus == PluginCompatibilityStatus.INCOMPATIBLE -> AdminDangerRed
        stage == PluginLoadStage.ERROR || plugin.compatibilityStatus == PluginCompatibilityStatus.LOAD_FAILED -> AdminDangerRed
        plugin.compatibilityStatus == PluginCompatibilityStatus.NEEDS_DEPENDENCIES || plugin.missingDependencies.isNotEmpty() -> AdminWarningAmber
        needsUnsignedApproval || stage == PluginLoadStage.PENDING_TRUST -> AdminWarningAmber
        !plugin.enabled -> AdminTextMuted
        stage == PluginLoadStage.READY || stage == PluginLoadStage.CACHED -> AdminSuccessGreen
        plugin.compatibilityStatus == PluginCompatibilityStatus.COMPATIBLE_READY -> AdminGold
        else -> AdminGold
    }

    Card(
        modifier = Modifier.adminSectionMotion().fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = AdminSurfaceElevated),
        border = BorderStroke(1.dp, if (plugin.enabled) AdminGold.copy(alpha = 0.35f) else AdminBorderDark),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(AdminGoldSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when (plugin.sourceType) {
                            PluginSourceType.LOCAL_CS3 -> Icons.Default.Extension
                            else -> Icons.Default.CloudDownload
                        },
                        contentDescription = null,
                        tint = AdminGold,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = plugin.displayName,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${plugin.versionName.ifBlank { "v${plugin.version}" }} • ${when {
                            plugin.hasSignature -> "توقيع موثّق"
                            plugin.hasSignatureEntries -> "توقيع غير متحقق"
                            plugin.localFilePath.isBlank() -> "غير محمّلة بعد"
                            else -> "غير موقّعة"
                        }}",
                        color = AdminTextMuted,
                        fontSize = 11.sp
                    )
                }
                Surface(
                    color = statusColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = statusText,
                        color = statusColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (plugin.description.isNotBlank()) {
                Text(
                    text = plugin.description,
                    color = AdminTextMuted,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (plugin.sha256.isNotBlank()) {
                Text(
                    text = "SHA-256: ${plugin.sha256.take(16)}…  •  DEX: ${plugin.dexMagic.ifBlank { "n/a" }}",
                    color = Color(0xFF8C94AA),
                    fontSize = 10.sp
                )
            }

            if (plugin.tvTypes.isNotEmpty() || detectedSections.isNotEmpty()) {
                val typeLabel = if (plugin.tvTypes.isNotEmpty()) {
                    plugin.tvTypes.joinToString(" • ")
                } else {
                    detectedSections.joinToString(" • ") { sectionLabelAr(it) }
                }
                Text(
                    text = "الأنواع المدعومة: $typeLabel",
                    color = AdminGold.copy(alpha = 0.9f),
                    fontSize = 11.sp
                )
            }

            if (liveCount > 0 || movieCount > 0 || seriesCount > 0) {
                Text(
                    text = "مباشر: $liveCount  •  أفلام: $movieCount  •  مسلسلات/أنمي: $seriesCount",
                    color = AdminSuccessGreen,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            } else if (plugin.localFilePath.isNotBlank() && stage != PluginLoadStage.READY && stage != PluginLoadStage.CACHED) {
                Text(
                    text = "تم فحص الملف فقط — لم يُؤكّد جلب المحتوى الفعلي من الإضافة بعد.",
                    color = AdminWarningAmber.copy(alpha = 0.92f),
                    fontSize = 10.sp
                )
            }

            // Smart Section Routing editor (manual override persists across restarts)
            Surface(
                color = AdminSurfaceDark,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, AdminBorderDark),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "الأقسام المرتبطة",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            color = if (plugin.isManualRouting) AdminGoldSoft else AdminSuccessGreen.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = if (plugin.isManualRouting) "توزيع يدوي" else "توزيع تلقائي",
                                color = if (plugin.isManualRouting) AdminGold else AdminSuccessGreen,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PluginSectionKey.entries.forEach { section ->
                            val isSelected = if (plugin.isManualRouting || effectiveSections.isNotEmpty()) {
                                section in effectiveSections
                            } else {
                                false
                            }
                            val label = sectionLabelAr(section)
                            Surface(
                                onClick = {
                                    val base = if (plugin.isManualRouting) plugin.assignedSections else effectiveSections
                                    val next = if (section in base) base - section else base + section
                                    onUpdateRouting(plugin.pluginId, next, true)
                                },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) AdminGold else AdminSurfaceElevated,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isSelected) AdminGold else AdminBorderDark
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                                    .semantics {
                                        contentDescription = "$label: ${if (isSelected) "مرتبط" else "غير مرتبط"}"
                                    }
                                    .testTag("admin_route_${plugin.pluginId}_${section.wireValue}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = label,
                                        color = if (isSelected) Color.Black else Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    if (plugin.isManualRouting) {
                        TextButton(
                            onClick = { onUpdateRouting(plugin.pluginId, emptySet(), false) },
                            enabled = !isBusy,
                            modifier = Modifier
                                .align(Alignment.End)
                                .heightIn(min = 48.dp)
                                .tvDashboardFocus(shape = RoundedCornerShape(8.dp))
                                .testTag("admin_route_reset_${plugin.pluginId}")
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, tint = AdminGold, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إعادة للتوزيع التلقائي", color = AdminGold, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            if (plugin.missingDependencies.isNotEmpty()) {
                Text(
                    text = "اعتماديات أساسية ناقصة: ${plugin.missingDependencies.joinToString(" • ")}",
                    color = AdminWarningAmber,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            if (plugin.optionalMissingDependencies.isNotEmpty()) {
                Text(
                    text = "اعتماديات اختيارية للإعدادات غير متوفرة: ${plugin.optionalMissingDependencies.joinToString(" • ")}",
                    color = AdminTextMuted,
                    fontSize = 10.sp
                )
            }
            if (plugin.usesWebViewChallenge) {
                Text(
                    text = "تنبيه توافق: تتضمن الإضافة مسار WebView/Cloudflare غير مدعوم — لا يتجاوز التطبيق أنظمة الحماية.",
                    color = AdminWarningAmber,
                    fontSize = 10.sp
                )
            }
            if (plugin.compatibilityNote.isNotBlank() && plugin.missingDependencies.isEmpty() && !plugin.usesWebViewChallenge) {
                Text(
                    text = plugin.compatibilityNote,
                    color = AdminTextMuted,
                    fontSize = 10.sp
                )
            }

            val errMsg = runtimeState?.errorMessage ?: plugin.lastError.ifBlank { null }
            val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
            if (!errMsg.isNullOrBlank()) {
                val safeDiag = com.sixtyfourtv.cloudstream.runtime.PluginLogSanitizer.redact(
                    "plugin=${plugin.displayName} | version=${plugin.versionName} | sha256=${plugin.sha256.take(16)} | stage=$stage | error=$errMsg"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "سبب الفشل: ${com.sixtyfourtv.cloudstream.runtime.PluginLogSanitizer.redact(errMsg)}",
                        color = AdminDangerRed,
                        fontSize = 11.sp,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(safeDiag)) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                            .testTag("admin_copy_diag_${plugin.pluginId}")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "نسخ التشخيص الآمن", tint = AdminGold)
                    }
                }
            }

            if (needsUnsignedApproval) {
                Surface(
                    color = AdminWarningAmber.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, AdminWarningAmber.copy(alpha = 0.35f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "تنبيه أمني: لم يتم التحقق تشفيرياً من توقيع ناشر هذه الإضافة. بصمة SHA-256 تتحقق من سلامة الملف فقط ولا تثبت هوية الناشر، وكود CS3 يعمل داخل عملية التطبيق وليس في بيئة عزل.",
                        color = AdminWarningAmber,
                        fontSize = 10.sp,
                        lineHeight = 15.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Button(
                    onClick = { onApproveUnsigned(plugin.pluginId, true) },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = AdminWarningAmber, contentColor = Color.Black),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                        .testTag("admin_approve_plugin_${plugin.pluginId}")
                ) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("أوافق على الإضافة وأعتمد بصمة SHA-256 لتفعيلها", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (plugin.enabled) "مفعّلة" else "معطّلة",
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                var switchFocused by remember { mutableStateOf(false) }
                Switch(
                    checked = plugin.enabled,
                    onCheckedChange = { checked -> onToggleEnable(plugin.pluginId, checked) },
                    enabled = !isBusy,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .onFocusChanged { switchFocused = it.isFocused }
                        .then(
                            if (switchFocused) {
                                Modifier.border(2.5.dp, AdminGold, RoundedCornerShape(999.dp))
                            } else {
                                Modifier
                            }
                        )
                        .testTag("admin_toggle_plugin_${plugin.pluginId}"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Black,
                        checkedTrackColor = AdminGold,
                        uncheckedTrackColor = AdminSurfaceDark
                    )
                )
                if (plugin.enabled && plugin.localFilePath.isNotBlank()) {
                    IconButton(
                        onClick = { onRetryPlugin(plugin.pluginId) },
                        enabled = !isBusy,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "إعادة المزامنة", tint = AdminGold)
                    }
                }
                IconButton(
                    onClick = { onDeletePlugin(plugin.pluginId) },
                    enabled = !isBusy,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                        .testTag("admin_delete_plugin_${plugin.pluginId}")
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "حذف الإضافة", tint = AdminDangerRed)
                }
            }
        }
    }
}

@Composable
internal fun StatusBanner(message: String) {
    val isError = message.contains("خطأ") || message.contains("فشل") || message.contains("تعذر")
    val isWarn = message.contains("تنبيه") || message.contains("غير موقّعة")
    val tint = when {
        isError -> AdminDangerRed
        isWarn -> AdminWarningAmber
        else -> AdminSuccessGreen
    }
    Surface(
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.4f)),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            color = tint,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        )
    }
}

@Composable
private fun EmptyPluginsCard(title: String, subtitle: String) {
    Card(
        modifier = Modifier.adminSectionMotion().fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = AdminSurfaceDark),
        border = BorderStroke(1.dp, AdminBorderDark),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.ExtensionOff, contentDescription = null, tint = AdminGold.copy(alpha = 0.7f), modifier = Modifier.size(36.dp))
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(subtitle, color = AdminTextMuted, fontSize = 12.sp)
        }
    }
}

private fun channelVisibilityKey(title: String): String =
    title.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

private fun sectionLabelAr(section: PluginSectionKey): String = when (section) {
    PluginSectionKey.LIVE -> "بث مباشر"
    PluginSectionKey.MOVIE -> "أفلام"
    PluginSectionKey.SERIES -> "مسلسلات"
}


@Composable
internal fun AdminLiveChannelsSection(
    channels: List<PlaylistItem>,
    isBusy: Boolean
) {
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var selectedGroup by remember { mutableStateOf("الكل") }
    val visibilityByTitle = remember(channels) {
        mutableStateMapOf<String, Boolean>().apply {
            putAll(ChannelVisibilityStore.visibilitySnapshot(context, channels.map { it.title }).mapKeys { channelVisibilityKey(it.key) })
        }
    }
    val channelCountByTitle = remember(channels) { channels.groupingBy { channelVisibilityKey(it.title) }.eachCount() }
    var visibleCount by remember(channels) {
        mutableIntStateOf(channels.count { visibilityByTitle[channelVisibilityKey(it.title)] ?: true })
    }
    val availableGroups = remember(channels) {
        listOf("الكل") + channels.map { it.groupName.ifBlank { "غير مصنف" } }.distinct().sorted()
    }
    val filtered = remember(channels, search, selectedGroup) {
        channels.filter { channel ->
            val group = channel.groupName.ifBlank { "غير مصنف" }
            (selectedGroup == "الكل" || group == selectedGroup) &&
                (search.isBlank() || channel.title.contains(search, ignoreCase = true) ||
                    group.contains(search, ignoreCase = true))
        }
    }
    val channelListState = androidx.compose.foundation.lazy.rememberLazyListState()
    val filteredTitleCounts = remember(filtered) {
        filtered.groupingBy { channelVisibilityKey(it.title) }.eachCount()
    }
    fun applyFilteredVisibility(visible: Boolean) {
        var delta = 0
        filteredTitleCounts.forEach { (key, count) ->
            val wasVisible = visibilityByTitle[key] ?: true
            if (wasVisible != visible) {
                delta += if (visible) count else -count
                visibilityByTitle[key] = visible
            }
        }
        ChannelVisibilityStore.setAllVisible(context, filtered.map { it.title }, visible)
        visibleCount = (visibleCount + delta).coerceIn(0, channels.size)
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            modifier = Modifier.adminSectionMotion().fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = AdminSurfaceDark),
            border = BorderStroke(1.dp, AdminGold.copy(alpha = 0.4f)),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.LiveTv, contentDescription = null, tint = AdminGold, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("إدارة ظهور القنوات", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("اختر القنوات التي تظهر للمشاهد في قسم البث المباشر", color = AdminTextMuted, fontSize = 11.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdminMetricPill("كل القنوات", channels.size.toString(), Modifier.weight(1f))
                    AdminMetricPill("ظاهرة", visibleCount.toString(), Modifier.weight(1f))
                    AdminMetricPill("مخفية", (channels.size - visibleCount).toString(), Modifier.weight(1f))
                }
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.fillMaxWidth().testTag("admin_live_channel_search"),
                    singleLine = true,
                    label = { Text("ابحث عن قناة أو تصنيف") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AdminGold) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                        focusedBorderColor = AdminGold, unfocusedBorderColor = AdminBorderDark,
                        cursorColor = AdminGold
                    )
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    items(availableGroups) { group ->
                        FilterChip(
                            selected = selectedGroup == group,
                            onClick = { selectedGroup = group },
                            label = { Text(group, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AdminGold,
                                selectedLabelColor = Color.Black,
                                labelColor = AdminTextMuted
                            ),
                            modifier = Modifier.tvDashboardFocus(shape = RoundedCornerShape(999.dp))
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { applyFilteredVisibility(true) },
                        enabled = !isBusy && filtered.isNotEmpty(),
                        modifier = Modifier.weight(1f).tvDashboardFocus(shape = RoundedCornerShape(10.dp)),
                        border = BorderStroke(1.dp, AdminGold.copy(alpha = 0.7f))
                    ) { Text("إظهار المعروض", color = AdminGold, fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = { applyFilteredVisibility(false) },
                        enabled = !isBusy && filtered.isNotEmpty(),
                        modifier = Modifier.weight(1f).tvDashboardFocus(shape = RoundedCornerShape(10.dp)),
                        border = BorderStroke(1.dp, AdminDangerRed.copy(alpha = 0.7f))
                    ) { Text("إخفاء المعروض", color = AdminDangerRed, fontWeight = FontWeight.Bold) }
                }
            }
        }
        if (channels.isEmpty()) {
            EmptyPluginsCard(
                title = "لا توجد قنوات محمّلة حالياً",
                subtitle = "حمّل إضافة قنوات ثم حدّث قائمة البث المباشر لتتمكن من التحكم في ظهور كل قناة."
            )
        } else {
            Text("قائمة القنوات (${filtered.size})", color = AdminGold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            LazyColumn(
                state = channelListState,
                modifier = Modifier.fillMaxWidth().heightIn(max = 620.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                items(filtered, key = { "${it.id}|${it.url.trim()}|${channelVisibilityKey(it.title)}" }) { channel ->
                    val visibilityKey = channelVisibilityKey(channel.title)
                    val visible = visibilityByTitle[visibilityKey] ?: true
                    Card(
                        modifier = Modifier.adminSectionMotion().fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = AdminSurfaceElevated),
                        border = BorderStroke(1.dp, if (visible) AdminGold.copy(alpha = 0.28f) else AdminBorderDark),
                        shape = RoundedCornerShape(13.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(if (visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = null, tint = if (visible) AdminGold else AdminTextMuted)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(channel.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(channel.groupName, color = AdminTextMuted, fontSize = 10.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(if (visible) "ظاهرة" else "مخفية",
                                color = if (visible) AdminSuccessGreen else AdminTextMuted, fontSize = 10.sp)
                            Switch(
                                checked = visible,
                                onCheckedChange = {
                                    val wasVisible = visibilityByTitle[visibilityKey] ?: true
                                    if (wasVisible != it) {
                                        val affectedCount = channelCountByTitle[visibilityKey] ?: 1
                                        visibleCount += if (it) affectedCount else -affectedCount
                                    }
                                    ChannelVisibilityStore.setVisible(context, channel.title, it)
                                    visibilityByTitle[visibilityKey] = it
                                },
                                enabled = !isBusy,
                                modifier = Modifier.tvDashboardFocus(shape = RoundedCornerShape(999.dp)).testTag("admin_channel_visibility_${channel.id}")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminMetricPill(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, color = AdminBgBlack, shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, AdminBorderDark)) {
        Column(Modifier.padding(horizontal = 9.dp, vertical = 8.dp)) {
            Text(label, color = AdminTextMuted, fontSize = 10.sp)
            Text(value, color = AdminGold, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
    }
}

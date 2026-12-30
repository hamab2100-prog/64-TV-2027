package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sixtyfourtv.cloudstream.runtime.PluginCompatibilityStatus
import com.sixtyfourtv.cloudstream.runtime.PluginLoadStage
import com.sixtyfourtv.cloudstream.runtime.PluginLogSanitizer
import com.sixtyfourtv.cloudstream.runtime.PluginRepositoryRecord
import com.sixtyfourtv.cloudstream.runtime.PluginRuntimeState
import com.sixtyfourtv.cloudstream.runtime.PluginSectionKey
import com.sixtyfourtv.cloudstream.runtime.PluginSourceType
import com.sixtyfourtv.cloudstream.runtime.RegisteredPluginRecord
import com.sixtyfourtv.cloudstream.runtime.SecurityDecision

// Strict aliases to the approved 64 TV Cinema palette (no purple, no neon, no legacy blue/yellow)
internal val AdminBgBlack = AdminPalette.Background
internal val AdminSurfaceDark = AdminPalette.Surface
internal val AdminSurfaceElevated = AdminPalette.SurfaceElevated
internal val AdminBorderDark = AdminPalette.Border
internal val AdminGold = AdminPalette.AccentCopper
internal val AdminGoldSoft = AdminPalette.AccentCopperSoft
internal val AdminTextMuted = AdminPalette.TextMuted
internal val AdminSuccessGreen = AdminPalette.Sage
internal val AdminDangerRed = AdminPalette.AccentRed
internal val AdminWarningAmber = AdminPalette.AccentCopper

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
        AdminSectionHeader(
            title = "إدارة ورفع إضافات CS3",
            subtitle = "فحص ساكن كامل للأرشيف وmanifest.json وclasses.dex وبصمة SHA-256 وحالة التوقيع قبل أي تحميل",
            icon = Icons.Default.UploadFile,
            trailing = {
                AdminStatusPill(
                    text = "${localPlugins.size} محلية",
                    tint = if (localPlugins.isEmpty()) AdminPalette.TextMuted else AdminPalette.AccentCopper
                )
            }
        )

        // Cinematic CS3 Upload Dropzone Card
        AdminDashboardCard(
            containerBrush = Brush.verticalGradient(
                colors = listOf(AdminPalette.SurfaceElevated, AdminPalette.Surface)
            ),
            borderColor = AdminPalette.BorderSubtle,
            contentPadding = PaddingValues(18.dp)
        ) {
            val dropShape = RoundedCornerShape(16.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 148.dp)
                    .tvDashboardFocus(shape = dropShape, scaleFactor = 1.015f)
                    .clip(dropShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                AdminPalette.SurfaceWarm.copy(alpha = 0.42f),
                                AdminPalette.Background.copy(alpha = 0.72f)
                            )
                        )
                    )
                    .clickable(enabled = !isBusy, onClick = onPickCs3File)
                    .testTag("admin_pick_cs3_button")
                    .padding(22.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val stroke = Stroke(
                        width = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                    )
                    drawRoundRect(
                        color = AdminPalette.AccentCopper.copy(alpha = 0.65f),
                        style = stroke,
                        cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(AdminPalette.AccentCopperSoft)
                            .border(1.dp, AdminPalette.AccentCopper.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.5.dp,
                                color = AdminPalette.AccentCopper
                            )
                        } else {
                            Icon(
                                Icons.Default.UploadFile,
                                contentDescription = "اختيار ملف CS3",
                                tint = AdminPalette.AccentCopper,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Text(
                        text = if (isBusy) "جاري فحص ملف CS3..." else "اضغط لاختيار ملف إضافة .cs3 من الجهاز",
                        color = AdminPalette.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "يدعم الإضافات الموقّعة وغير الموقّعة (مع تأكيد صريح قبل التفعيل) • بدون صلاحيات تخزين واسعة",
                        color = AdminPalette.TextMuted,
                        fontSize = 11.sp
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Honest Android 14 W^X vs sandbox note
            Surface(
                color = AdminPalette.AccentCopperSoft,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, AdminPalette.AccentCopper.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Default.Shield, contentDescription = null, tint = AdminPalette.AccentCopper, modifier = Modifier.size(18.dp))
                    Text(
                        text = "تنبيه أمني: ${SecurityDecision.SANDBOX_WARNING}",
                        color = AdminPalette.TextPrimary,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                }
            }

            if (statusMessage.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                StatusBanner(statusMessage)
            }
        }

        Text(
            text = "الإضافات المرفوعة محلياً (${localPlugins.size})",
            color = AdminPalette.AccentCopper,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )

        if (localPlugins.isEmpty()) {
            AdminEmptyStateCard(
                title = "لا توجد إضافات CS3 مرفوعة بعد",
                subtitle = "اختر ملف .cs3 من جهازك لفحصه وعرض بصمة SHA-256 وإدارته بأمان.",
                icon = Icons.Default.ExtensionOff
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
        AdminSectionHeader(
            title = "إدارة روابط ومستودعات الإضافات",
            subtitle = "ربط فهارس JSON أو روابط CS3 مباشرة، ومراقبة حالة كل إضافة ومصدرها",
            icon = Icons.Default.Hub,
            trailing = {
                AdminStatusPill(
                    text = "${repositories.size} مستودع",
                    tint = if (repositories.isEmpty()) AdminPalette.TextMuted else AdminPalette.Sage
                )
            }
        )

        AdminDashboardCard(
            containerBrush = Brush.verticalGradient(
                colors = listOf(AdminPalette.SurfaceElevated, AdminPalette.Surface)
            ),
            borderColor = AdminPalette.BorderSubtle
        ) {
            Text(
                text = "إضافة رابط مستودع أو ملف CS3 مباشر",
                color = AdminPalette.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "يدعم رابط ملف .cs3 مباشر أو رابط فهرس JSON (مثل plugins.json) لاكتشاف جميع الإضافات تلقائياً وحفظها محلياً.",
                color = AdminPalette.TextMuted,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                label = { Text("رابط المستودع JSON أو ملف .cs3") },
                placeholder = { Text("https://example.com/plugins.json", color = AdminPalette.TextMuted, fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Link, contentDescription = null, tint = AdminPalette.AccentCopper) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_plugin_url_input"),
                colors = adminTextFieldColors()
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    val trimmed = urlInput.trim()
                    if (trimmed.isNotEmpty()) {
                        onConnectUrl(trimmed)
                    }
                },
                enabled = !isBusy && urlInput.trim().isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AdminPalette.AccentCopper,
                    contentColor = AdminPalette.Background
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .tvDashboardFocus(shape = RoundedCornerShape(12.dp))
                    .testTag("admin_connect_plugin_url_btn")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = AdminPalette.Background)
                } else {
                    Icon(Icons.Default.AddLink, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("اتصال وجلب الإضافات", fontWeight = FontWeight.Bold)
                }
            }
            if (statusMessage.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                StatusBanner(statusMessage)
            }
        }

        // Direct link to existing Supabase global addons manager
        Surface(
            color = AdminPalette.Surface,
            border = BorderStroke(1.dp, AdminPalette.AccentCopper.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .tvDashboardFocus(shape = RoundedCornerShape(14.dp))
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onOpenSupabaseAddons)
                .testTag("admin_addons_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(AdminPalette.SurfaceWarm.copy(alpha = 0.35f), Color.Transparent)
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(AdminPalette.AccentCopperSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.CloudSync, contentDescription = null, tint = AdminPalette.AccentCopper, modifier = Modifier.size(20.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("مزامنة إضافات Supabase العامة", color = AdminPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text("فتح شاشة إدارة فهرس الإضافات السحابي الحالي", color = AdminPalette.TextMuted, fontSize = 11.sp)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null, tint = AdminPalette.AccentCopper)
            }
        }

        if (repositories.isNotEmpty()) {
            Text(
                text = "المستودعات المتصلة (${repositories.size})",
                color = AdminPalette.AccentCopper,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            repositories.forEach { repo ->
                Surface(
                    color = AdminPalette.SurfaceElevated,
                    border = BorderStroke(1.dp, AdminPalette.BorderSubtle),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = repo.title.ifBlank { "مستودع إضافات" },
                                color = AdminPalette.TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = repo.repoUrl,
                                color = AdminPalette.TextMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "الإضافات المكتشفة: ${repo.discoveredPluginCount}  •  آخر تحديث: ${formatTimestampAr(repo.lastSyncedAtMs)}",
                                color = AdminPalette.AccentCopper,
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
                            Icon(Icons.Default.Refresh, contentDescription = "تحديث المستودع", tint = AdminPalette.AccentCopper)
                        }
                        IconButton(
                            onClick = { onDeleteRepo(repo.repoUrl) },
                            enabled = !isBusy,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .tvDashboardFocus(shape = RoundedCornerShape(10.dp), focusedBorderColor = AdminPalette.AccentRed)
                                .testTag("admin_delete_repo_${repo.repoUrl.hashCode()}")
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "حذف المستودع", tint = AdminPalette.AccentRed)
                        }
                    }
                }
            }
        }

        Text(
            text = "الإضافات المكتشفة والمضافة بالرابط (${remotePlugins.size})",
            color = AdminPalette.AccentCopper,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )

        if (remotePlugins.isEmpty()) {
            AdminEmptyStateCard(
                title = "لا توجد إضافات من روابط بعد",
                subtitle = "أضف رابط مستودع JSON أو رابط ملف .cs3 مباشر لعرض الإضافات المتاحة.",
                icon = Icons.Default.Hub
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
        plugin.compatibilityStatus == PluginCompatibilityStatus.INCOMPATIBLE -> AdminPalette.AccentRed
        stage == PluginLoadStage.ERROR || plugin.compatibilityStatus == PluginCompatibilityStatus.LOAD_FAILED -> AdminPalette.AccentRed
        plugin.compatibilityStatus == PluginCompatibilityStatus.NEEDS_DEPENDENCIES || plugin.missingDependencies.isNotEmpty() -> AdminPalette.AccentCopper
        needsUnsignedApproval || stage == PluginLoadStage.PENDING_TRUST -> AdminPalette.AccentCopper
        !plugin.enabled -> AdminPalette.TextMuted
        stage == PluginLoadStage.READY || stage == PluginLoadStage.CACHED -> AdminPalette.Sage
        else -> AdminPalette.AccentCopper
    }

    AdminDashboardCard(
        containerColor = AdminPalette.SurfaceElevated,
        borderColor = if (plugin.enabled) AdminPalette.AccentCopper.copy(alpha = 0.35f) else AdminPalette.BorderSubtle,
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(AdminPalette.AccentCopperSoft)
                        .border(1.dp, AdminPalette.AccentCopper.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (plugin.sourceType == PluginSourceType.LOCAL_CS3) Icons.Default.Extension else Icons.Default.CloudDownload,
                        contentDescription = null,
                        tint = AdminPalette.AccentCopper,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = plugin.displayName,
                        color = AdminPalette.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val sigText = when {
                        plugin.hasSignature -> "توقيع موثّق"
                        plugin.hasSignatureEntries -> "توقيع غير متحقق"
                        plugin.localFilePath.isBlank() -> "غير محمّلة بعد"
                        else -> "غير موقّعة"
                    }
                    Text(
                        text = "${plugin.versionName.ifBlank { "v${plugin.version}" }} • $sigText • ${formatFileSizeBytes(plugin.sizeBytes)}",
                        color = AdminPalette.TextMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                AdminStatusPill(text = statusText, tint = statusColor)
            }

            if (plugin.description.isNotBlank()) {
                Text(
                    text = plugin.description,
                    color = AdminPalette.TextMuted,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (plugin.sha256.isNotBlank()) {
                Text(
                    text = "SHA-256: ${plugin.sha256.take(20)}…  •  DEX: ${plugin.dexMagic.ifBlank { "n/a" }}",
                    color = AdminPalette.TextMuted.copy(alpha = 0.85f),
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
                    color = AdminPalette.AccentCopper,
                    fontSize = 11.sp
                )
            }

            if (liveCount > 0 || movieCount > 0 || seriesCount > 0) {
                Text(
                    text = "مباشر: $liveCount  •  أفلام: $movieCount  •  مسلسلات/أنمي: $seriesCount",
                    color = AdminPalette.Sage,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            } else if (plugin.localFilePath.isNotBlank() && stage != PluginLoadStage.READY && stage != PluginLoadStage.CACHED) {
                Text(
                    text = "تم فحص الملف فقط — لم يُؤكّد جلب المحتوى الفعلي من الإضافة بعد.",
                    color = AdminPalette.AccentCopper.copy(alpha = 0.92f),
                    fontSize = 10.sp
                )
            }

            // Smart Section Routing editor (manual override persists across restarts)
            Surface(
                color = AdminPalette.Background.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, AdminPalette.BorderSubtle),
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
                            text = "توزيع الأقسام المرتبطة",
                            color = AdminPalette.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        AdminStatusPill(
                            text = if (plugin.isManualRouting) "توزيع يدوي" else "توزيع تلقائي",
                            tint = if (plugin.isManualRouting) AdminPalette.AccentCopper else AdminPalette.Sage,
                            showDot = false
                        )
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
                                color = if (isSelected) AdminPalette.AccentCopper else AdminPalette.Surface,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isSelected) AdminPalette.AccentCopper else AdminPalette.Border
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .tvDashboardFocus(shape = RoundedCornerShape(10.dp), scaleFactor = 1.02f)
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
                                        color = if (isSelected) AdminPalette.Background else AdminPalette.TextPrimary,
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
                            Icon(Icons.Default.RestartAlt, contentDescription = null, tint = AdminPalette.AccentCopper, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إعادة للتوزيع التلقائي", color = AdminPalette.AccentCopper, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            if (plugin.missingDependencies.isNotEmpty()) {
                Text(
                    text = "اعتماديات أساسية ناقصة: ${plugin.missingDependencies.joinToString(" • ")}",
                    color = AdminPalette.AccentCopper,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            if (plugin.optionalMissingDependencies.isNotEmpty()) {
                Text(
                    text = "اعتماديات اختيارية للإعدادات غير متوفرة: ${plugin.optionalMissingDependencies.joinToString(" • ")}",
                    color = AdminPalette.TextMuted,
                    fontSize = 10.sp
                )
            }
            if (plugin.usesWebViewChallenge) {
                Text(
                    text = "تنبيه توافق: تتضمن الإضافة مسار WebView/Cloudflare غير مدعوم — لا يتجاوز التطبيق أنظمة الحماية.",
                    color = AdminPalette.AccentCopper,
                    fontSize = 10.sp
                )
            }
            if (plugin.compatibilityNote.isNotBlank() && plugin.missingDependencies.isEmpty() && !plugin.usesWebViewChallenge) {
                Text(
                    text = plugin.compatibilityNote,
                    color = AdminPalette.TextMuted,
                    fontSize = 10.sp
                )
            }

            val errMsg = runtimeState?.errorMessage ?: plugin.lastError.ifBlank { null }
            val clipboard = LocalClipboardManager.current
            if (!errMsg.isNullOrBlank()) {
                val safeDiag = PluginLogSanitizer.redact(
                    "plugin=${plugin.displayName} | version=${plugin.versionName} | sha256=${plugin.sha256.take(16)} | stage=$stage | error=$errMsg"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "سبب الفشل: ${PluginLogSanitizer.redact(errMsg)}",
                        color = AdminPalette.AccentRed,
                        fontSize = 11.sp,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { clipboard.setText(AnnotatedString(safeDiag)) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                            .testTag("admin_copy_diag_${plugin.pluginId}")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "نسخ التشخيص الآمن", tint = AdminPalette.AccentCopper)
                    }
                }
            }

            if (needsUnsignedApproval) {
                Surface(
                    color = AdminPalette.AccentCopperSoft,
                    border = BorderStroke(1.dp, AdminPalette.AccentCopper.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "تنبيه أمني: لم يتم التحقق تشفيرياً من توقيع ناشر هذه الإضافة. بصمة SHA-256 تتحقق من سلامة الملف فقط ولا تثبت هوية الناشر، وكود CS3 يعمل داخل عملية التطبيق وليس في بيئة عزل.",
                        color = AdminPalette.TextPrimary,
                        fontSize = 10.sp,
                        lineHeight = 15.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Button(
                    onClick = { onApproveUnsigned(plugin.pluginId, true) },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AdminPalette.AccentCopper,
                        contentColor = AdminPalette.Background
                    ),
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
                    color = if (plugin.enabled) AdminPalette.Sage else AdminPalette.TextMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = plugin.enabled,
                    onCheckedChange = { checked -> onToggleEnable(plugin.pluginId, checked) },
                    enabled = !isBusy,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .tvDashboardFocus(shape = RoundedCornerShape(999.dp), scaleFactor = 1.04f)
                        .testTag("admin_toggle_plugin_${plugin.pluginId}"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = AdminPalette.Background,
                        checkedTrackColor = AdminPalette.AccentCopper,
                        uncheckedThumbColor = AdminPalette.TextPrimary,
                        uncheckedTrackColor = AdminPalette.Surface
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
                        Icon(Icons.Default.Refresh, contentDescription = "إعادة المزامنة", tint = AdminPalette.AccentCopper)
                    }
                }
                IconButton(
                    onClick = { onDeletePlugin(plugin.pluginId) },
                    enabled = !isBusy,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .tvDashboardFocus(shape = RoundedCornerShape(10.dp), focusedBorderColor = AdminPalette.AccentRed)
                        .testTag("admin_delete_plugin_${plugin.pluginId}")
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "حذف الإضافة", tint = AdminPalette.AccentRed)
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
        isError -> AdminPalette.AccentRed
        isWarn -> AdminPalette.AccentCopper
        else -> AdminPalette.Sage
    }
    Surface(
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.42f)),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            color = if (isError) AdminPalette.TextPrimary else tint,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        )
    }
}

private fun sectionLabelAr(section: PluginSectionKey): String = when (section) {
    PluginSectionKey.LIVE -> "بث مباشر"
    PluginSectionKey.MOVIE -> "أفلام"
    PluginSectionKey.SERIES -> "مسلسلات"
}

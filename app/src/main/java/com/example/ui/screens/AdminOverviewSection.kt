package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.data.AddonChannelLoadState
import com.example.data.LiveAddonSection
import com.example.data.PlaylistItem
import com.example.data.SupabaseAdminAuthRepository
import com.sixtyfourtv.cloudstream.runtime.PluginCompatibilityStatus
import com.sixtyfourtv.cloudstream.runtime.PluginLoadStage
import com.sixtyfourtv.cloudstream.runtime.PluginRegistrySnapshot
import com.sixtyfourtv.cloudstream.runtime.PluginRuntimeState
import com.sixtyfourtv.cloudstream.runtime.PluginSectionKey

@Composable
internal fun AdminOverviewSection(
    pluginRegistry: PluginRegistrySnapshot,
    runtimeStates: Map<String, PluginRuntimeState>,
    supabaseLiveChannels: List<PlaylistItem>,
    liveAddonSections: List<LiveAddonSection>,
    movieAddonSections: List<LiveAddonSection>,
    seriesAddonSections: List<LiveAddonSection>,
    supabaseLiveError: String?,
    isSupabaseLiveLoading: Boolean,
    isSyncingLiveCatalog: Boolean,
    isUpdateRequired: Boolean,
    availableVersionCode: Long?,
    classpathReport: Map<String, Boolean>,
    onNavigateTab: (AdminSectionTab) -> Unit,
    onRefreshAll: () -> Unit,
    onOpenSupabaseAddons: () -> Unit
) {
    // Staggered entrance animation flag for a smooth cinematic dashboard reveal
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { revealed = true }

    val totalPlugins = pluginRegistry.plugins.size
    val enabledPlugins = pluginRegistry.plugins.count { it.enabled }
    val pendingTrustCount = pluginRegistry.plugins.count {
        it.localFilePath.isNotBlank() &&
            !it.hasSignature &&
            (!it.userApprovedUnsigned || !it.approvedSha256.equals(it.sha256, ignoreCase = true))
    }
    val errorPluginsCount = pluginRegistry.plugins.count { p ->
        val st = runtimeStates[p.pluginId]?.stage
        st == PluginLoadStage.ERROR ||
            p.compatibilityStatus == PluginCompatibilityStatus.INCOMPATIBLE ||
            p.compatibilityStatus == PluginCompatibilityStatus.LOAD_FAILED
    }
    val readyPluginsCount = pluginRegistry.plugins.count { p ->
        val st = runtimeStates[p.pluginId]?.stage
        st == PluginLoadStage.READY || st == PluginLoadStage.CACHED
    }

    val addonLiveCount = remember(liveAddonSections) {
        liveAddonSections.sumOf { (it.state as? AddonChannelLoadState.Loaded)?.items?.size ?: 0 }
    }
    val totalLiveChannels = remember(supabaseLiveChannels, addonLiveCount) {
        supabaseLiveChannels.size + addonLiveCount
    }
    val totalContentSources = remember(liveAddonSections, movieAddonSections, seriesAddonSections) {
        (liveAddonSections.map { it.addon.id } +
            movieAddonSections.map { it.addon.id } +
            seriesAddonSections.map { it.addon.id }).distinct().size
    }

    val supabaseConfigured = SupabaseAdminAuthRepository.PROJECT_URL.isNotBlank() &&
        SupabaseAdminAuthRepository.PUBLISHABLE_KEY.isNotBlank()
    val supabaseStatusLabel = when {
        !supabaseConfigured -> "غير مهيأ"
        isSupabaseLiveLoading -> "جاري الفحص"
        !supabaseLiveError.isNullOrBlank() -> "خطأ اتصال"
        else -> "متصل"
    }
    val supabaseStatusColor = when {
        !supabaseConfigured -> AdminPalette.TextMuted
        isSupabaseLiveLoading -> AdminPalette.AccentCopper
        !supabaseLiveError.isNullOrBlank() -> AdminPalette.AccentRed
        else -> AdminPalette.Sage
    }

    val updateLabel = when {
        isUpdateRequired -> "تحديث متاح"
        availableVersionCode != null && availableVersionCode > BuildConfig.VERSION_CODE -> "تحديث متاح"
        availableVersionCode != null -> "محدّث"
        else -> "غير متاح"
    }
    val updateColor = when {
        updateLabel == "تحديث متاح" -> AdminPalette.AccentRed
        updateLabel == "محدّث" -> AdminPalette.Sage
        else -> AdminPalette.AccentCopper
    }

    val passedClasspath = classpathReport.values.count { it }
    val totalClasspath = classpathReport.size

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        AdminSectionHeader(
            title = "لوحة المعلومات الرئيسية",
            subtitle = "ملخص تشغيلي مباشر من حالة التطبيق وإضافات CS3 وخادم Supabase",
            icon = Icons.Default.Dashboard,
            trailing = {
                OutlinedButton(
                    onClick = onRefreshAll,
                    enabled = !isSyncingLiveCatalog && !isSupabaseLiveLoading,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AdminPalette.AccentCopper.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                        .testTag("admin_overview_refresh_btn")
                ) {
                    if (isSyncingLiveCatalog || isSupabaseLiveLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = AdminPalette.AccentCopper
                        )
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = AdminPalette.AccentCopper, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("مزامنة الكل", color = AdminPalette.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        )

        // 5 Real KPI Stat Cards (adaptive wrap for landscape / narrow screens)
        AnimatedVisibility(
            visible = revealed,
            enter = fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 6 }
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val wide = maxWidth >= 680.dp
                if (wide) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AdminKpiCard(
                                label = "إضافات CS3",
                                value = if (totalPlugins == 0) "لم تتم الإضافة" else totalPlugins.toString(),
                                helper = if (totalPlugins == 0) "اضغط لرفع أو ربط إضافة" else "مفعّلة: $enabledPlugins • جاهزة: $readyPluginsCount",
                                icon = Icons.Default.Extension,
                                accentColor = AdminPalette.AccentCopper,
                                modifier = Modifier.weight(1f).testTag("admin_kpi_plugins"),
                                onClick = { onNavigateTab(AdminSectionTab.UPLOAD_CS3) }
                            )
                            AdminKpiCard(
                                label = "القنوات المباشرة",
                                value = if (totalLiveChannels == 0) "لم تتم الإضافة" else totalLiveChannels.toString(),
                                helper = "Supabase: ${supabaseLiveChannels.size} • إضافات: $addonLiveCount",
                                icon = Icons.Default.LiveTv,
                                accentColor = AdminPalette.Sage,
                                modifier = Modifier.weight(1f).testTag("admin_kpi_channels"),
                                onClick = { onNavigateTab(AdminSectionTab.LIVE_CHANNELS) }
                            )
                            AdminKpiCard(
                                label = "مصادر المحتوى",
                                value = if (totalContentSources == 0) "غير متاح" else totalContentSources.toString(),
                                helper = "مستودعات متصلة: ${pluginRegistry.repositories.size}",
                                icon = Icons.Default.MovieFilter,
                                accentColor = AdminPalette.AccentCopper,
                                modifier = Modifier.weight(1f).testTag("admin_kpi_sources"),
                                onClick = { onNavigateTab(AdminSectionTab.MEDIA_CATALOG) }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AdminKpiCard(
                                label = "حالة Supabase",
                                value = supabaseStatusLabel,
                                helper = extractSafeHost(SupabaseAdminAuthRepository.PROJECT_URL),
                                icon = Icons.Default.CloudDone,
                                accentColor = supabaseStatusColor,
                                modifier = Modifier.weight(1f).testTag("admin_kpi_supabase"),
                                onClick = onOpenSupabaseAddons
                            )
                            AdminKpiCard(
                                label = "الإصدار والتحديث",
                                value = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                helper = if (availableVersionCode != null) "المتاح: Code $availableVersionCode • $updateLabel" else updateLabel,
                                icon = Icons.Default.SystemUpdate,
                                accentColor = updateColor,
                                modifier = Modifier.weight(1f).testTag("admin_kpi_version"),
                                onClick = { onNavigateTab(AdminSectionTab.UPDATES) }
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AdminKpiCard(
                                label = "إضافات CS3",
                                value = if (totalPlugins == 0) "لم تتم الإضافة" else totalPlugins.toString(),
                                helper = "مفعّلة: $enabledPlugins",
                                icon = Icons.Default.Extension,
                                accentColor = AdminPalette.AccentCopper,
                                modifier = Modifier.weight(1f).testTag("admin_kpi_plugins"),
                                onClick = { onNavigateTab(AdminSectionTab.UPLOAD_CS3) }
                            )
                            AdminKpiCard(
                                label = "القنوات المباشرة",
                                value = if (totalLiveChannels == 0) "لم تتم الإضافة" else totalLiveChannels.toString(),
                                helper = "Supabase: ${supabaseLiveChannels.size}",
                                icon = Icons.Default.LiveTv,
                                accentColor = AdminPalette.Sage,
                                modifier = Modifier.weight(1f).testTag("admin_kpi_channels"),
                                onClick = { onNavigateTab(AdminSectionTab.LIVE_CHANNELS) }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AdminKpiCard(
                                label = "مصادر المحتوى",
                                value = if (totalContentSources == 0) "غير متاح" else totalContentSources.toString(),
                                helper = "مستودعات: ${pluginRegistry.repositories.size}",
                                icon = Icons.Default.MovieFilter,
                                accentColor = AdminPalette.AccentCopper,
                                modifier = Modifier.weight(1f).testTag("admin_kpi_sources"),
                                onClick = { onNavigateTab(AdminSectionTab.MEDIA_CATALOG) }
                            )
                            AdminKpiCard(
                                label = "حالة Supabase",
                                value = supabaseStatusLabel,
                                helper = extractSafeHost(SupabaseAdminAuthRepository.PROJECT_URL),
                                icon = Icons.Default.CloudDone,
                                accentColor = supabaseStatusColor,
                                modifier = Modifier.weight(1f).testTag("admin_kpi_supabase"),
                                onClick = onOpenSupabaseAddons
                            )
                        }
                        AdminKpiCard(
                            label = "الإصدار والتحديث",
                            value = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                            helper = updateLabel,
                            icon = Icons.Default.SystemUpdate,
                            accentColor = updateColor,
                            modifier = Modifier.fillMaxWidth().testTag("admin_kpi_version"),
                            onClick = { onNavigateTab(AdminSectionTab.UPDATES) }
                        )
                    }
                }
            }
        }

        // System Health & Quick Actions 2-column executive row
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val sideBySide = maxWidth >= 680.dp
            val healthCard: @Composable (Modifier) -> Unit = { mod ->
                AdminDashboardCard(
                    modifier = mod,
                    containerBrush = Brush.linearGradient(
                        colors = listOf(AdminPalette.SurfaceElevated, AdminPalette.Surface)
                    ),
                    borderColor = AdminPalette.BorderSubtle
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.MonitorHeart, contentDescription = null, tint = AdminPalette.AccentCopper, modifier = Modifier.size(18.dp))
                            Text("حالة النظام والتوافق", color = AdminPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        AdminStatusPill(
                            text = if (errorPluginsCount > 0) "تحتاج مراجعة" else "مستقر",
                            tint = if (errorPluginsCount > 0) AdminPalette.AccentRed else AdminPalette.Sage
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    HealthStatRow("الإضافات الجاهزة للتشغيل", if (totalPlugins == 0) "غير متاح" else "$readyPluginsCount / $totalPlugins", AdminPalette.Sage)
                    HorizontalDivider(color = AdminPalette.BorderSubtle, modifier = Modifier.padding(vertical = 8.dp))
                    HealthStatRow("بانتظار موافقة أمنية", "$pendingTrustCount", if (pendingTrustCount > 0) AdminPalette.AccentCopper else AdminPalette.TextMuted)
                    HorizontalDivider(color = AdminPalette.BorderSubtle, modifier = Modifier.padding(vertical = 8.dp))
                    HealthStatRow("إضافات بها أخطاء أو عدم توافق", "$errorPluginsCount", if (errorPluginsCount > 0) AdminPalette.AccentRed else AdminPalette.Sage)
                    HorizontalDivider(color = AdminPalette.BorderSubtle, modifier = Modifier.padding(vertical = 8.dp))
                    HealthStatRow(
                        "اعتماديات بيئة التشغيل (Classpath)",
                        if (totalClasspath == 0) "غير متاح" else "$passedClasspath / $totalClasspath",
                        if (passedClasspath == totalClasspath && totalClasspath > 0) AdminPalette.Sage else AdminPalette.AccentCopper
                    )
                }
            }

            val quickActionsCard: @Composable (Modifier) -> Unit = { mod ->
                AdminDashboardCard(
                    modifier = mod,
                    containerBrush = Brush.linearGradient(
                        colors = listOf(AdminPalette.SurfaceWarm.copy(alpha = 0.28f), AdminPalette.Surface)
                    ),
                    borderColor = AdminPalette.AccentCopper.copy(alpha = 0.35f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Bolt, contentDescription = null, tint = AdminPalette.AccentCopper, modifier = Modifier.size(18.dp))
                        Text("إجراءات إدارية سريعة", color = AdminPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(10.dp))
                    QuickActionTile("رفع ملف إضافة CS3", "فحص SHA-256 وحالة التوقيع", Icons.Default.UploadFile) {
                        onNavigateTab(AdminSectionTab.UPLOAD_CS3)
                    }
                    Spacer(Modifier.height(8.dp))
                    QuickActionTile("إضافة رابط مستودع", "فهرس JSON أو رابط CS3 مباشر", Icons.Default.AddLink) {
                        onNavigateTab(AdminSectionTab.PLUGIN_LINKS)
                    }
                    Spacer(Modifier.height(8.dp))
                    QuickActionTile("إضافات Supabase العامة", "مزامنة الفهرس السحابي", Icons.Default.CloudSync, onClick = onOpenSupabaseAddons)
                    Spacer(Modifier.height(8.dp))
                    QuickActionTile("السجل والحالة الأمنية", "تشخيص الأخطاء والتوافق", Icons.Default.Security) {
                        onNavigateTab(AdminSectionTab.SECURITY_LOG)
                    }
                }
            }

            if (sideBySide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    healthCard(Modifier.weight(1f))
                    quickActionsCard(Modifier.weight(1f))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    healthCard(Modifier.fillMaxWidth())
                    quickActionsCard(Modifier.fillMaxWidth())
                }
            }
        }

        // Recent Plugins Summary
        AdminDashboardCard(
            borderColor = AdminPalette.BorderSubtle
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "آخر الإضافات المسجلة على الجهاز",
                    color = AdminPalette.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                if (pluginRegistry.plugins.isNotEmpty()) {
                    TextButton(
                        onClick = { onNavigateTab(AdminSectionTab.PLUGIN_LINKS) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .tvDashboardFocus(shape = RoundedCornerShape(8.dp))
                    ) {
                        Text("عرض الكل", color = AdminPalette.AccentCopper, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (pluginRegistry.plugins.isEmpty()) {
                AdminEmptyStateCard(
                    title = "لم تتم إضافة أي إضافات CS3 بعد",
                    subtitle = "ابدأ برفع ملف .cs3 من جهازك أو ربط مستودع إضافات JSON.",
                    icon = Icons.Default.Extension,
                    actionLabel = "إضافة CS3 الآن",
                    onAction = { onNavigateTab(AdminSectionTab.UPLOAD_CS3) }
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    pluginRegistry.plugins.take(4).forEach { plugin ->
                        val rt = runtimeStates[plugin.pluginId]
                        val stage = rt?.stage ?: if (plugin.enabled) PluginLoadStage.IDLE else PluginLoadStage.DISABLED
                        val liveCnt = rt?.sections?.get(PluginSectionKey.LIVE)?.items?.size ?: 0
                        val movCnt = rt?.sections?.get(PluginSectionKey.MOVIE)?.items?.size ?: 0
                        val serCnt = rt?.sections?.get(PluginSectionKey.SERIES)?.items?.size ?: 0
                        val totalItems = liveCnt + movCnt + serCnt
                        val (pillText, pillTint) = when {
                            plugin.compatibilityStatus == PluginCompatibilityStatus.INCOMPATIBLE ||
                                stage == PluginLoadStage.ERROR -> "خطأ" to AdminPalette.AccentRed
                            stage == PluginLoadStage.PENDING_TRUST -> "تحتاج موافقة" to AdminPalette.AccentCopper
                            !plugin.enabled -> "معطّلة" to AdminPalette.TextMuted
                            stage == PluginLoadStage.READY || stage == PluginLoadStage.CACHED -> "جاهزة" to AdminPalette.Sage
                            stage == PluginLoadStage.LOADING_PAGE_1 || stage == PluginLoadStage.SYNCING_REMAINING -> "مزامنة" to AdminPalette.AccentCopper
                            else -> "بانتظار الفحص" to AdminPalette.TextMuted
                        }
                        Surface(
                            color = AdminPalette.Background.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, AdminPalette.BorderSubtle),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.Extension, contentDescription = null, tint = AdminPalette.AccentCopper, modifier = Modifier.size(18.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = plugin.displayName,
                                        color = AdminPalette.TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (totalItems > 0) "عناصر محمّلة: $totalItems (بث: $liveCnt • أفلام: $movCnt • مسلسلات: $serCnt)" else "لم يُؤكّد جلب عناصر بعد",
                                        color = AdminPalette.TextMuted,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                AdminStatusPill(text = pillText, tint = pillTint)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthStatRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = AdminPalette.TextMuted, fontSize = 12.sp)
        Text(value, color = valueColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Surface(
        color = AdminPalette.Background.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, AdminPalette.BorderSubtle),
        shape = shape,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .tvDashboardFocus(shape = shape, scaleFactor = 1.02f)
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(AdminPalette.AccentCopperSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = AdminPalette.AccentCopper, modifier = Modifier.size(17.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = AdminPalette.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, color = AdminPalette.TextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = null,
                tint = AdminPalette.TextMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

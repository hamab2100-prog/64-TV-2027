package com.example.ui.screens

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.data.AddonChannelLoadState
import com.example.data.LiveAddonSection
import com.example.data.MediaModel
import com.example.data.SupabaseAdminAuthRepository
import com.sixtyfourtv.cloudstream.runtime.PluginCompatibilityStatus
import com.sixtyfourtv.cloudstream.runtime.PluginLoadStage
import com.sixtyfourtv.cloudstream.runtime.PluginLogSanitizer
import com.sixtyfourtv.cloudstream.runtime.PluginRegistrySnapshot
import com.sixtyfourtv.cloudstream.runtime.PluginRuntimeState
import com.sixtyfourtv.cloudstream.runtime.PluginSectionKey
import com.sixtyfourtv.cloudstream.runtime.SecurityDecision

@Composable
internal fun AdminMediaCatalogSection(
    movieAddonSections: List<LiveAddonSection>,
    seriesAddonSections: List<LiveAddonSection>,
    pluginMovies: List<MediaModel>,
    pluginSeries: List<MediaModel>,
    pluginRegistry: PluginRegistrySnapshot,
    isBusy: Boolean,
    onRetrySectionAddon: (section: String, addonId: String) -> Unit,
    onRefreshAll: () -> Unit,
    onUpdatePluginRouting: (String, Set<PluginSectionKey>, Boolean) -> Unit,
    onNavigatePlugins: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        AdminSectionHeader(
            title = "إدارة الأفلام والمسلسلات",
            subtitle = "مراقبة مصادر المحتوى وتحديثها مع الحفاظ على نظام التوجيه الذكي للأقسام",
            icon = Icons.Default.MovieFilter,
            trailing = {
                OutlinedButton(
                    onClick = onRefreshAll,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AdminPalette.AccentCopper.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                        .testTag("admin_media_refresh_btn")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = AdminPalette.AccentCopper, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("تحديث المصادر", color = AdminPalette.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AdminKpiCard(
                label = "الأفلام (Movies)",
                value = if (pluginMovies.isEmpty() && movieAddonSections.isEmpty()) "لم تتم الإضافة" else "${pluginMovies.size}",
                helper = "مصادر نشطة: ${movieAddonSections.size}",
                icon = Icons.Default.Movie,
                accentColor = AdminPalette.AccentCopper,
                modifier = Modifier.weight(1f)
            )
            AdminKpiCard(
                label = "المسلسلات (Series)",
                value = if (pluginSeries.isEmpty() && seriesAddonSections.isEmpty()) "لم تتم الإضافة" else "${pluginSeries.size}",
                helper = "مصادر نشطة: ${seriesAddonSections.size}",
                icon = Icons.Default.Tv,
                accentColor = AdminPalette.Sage,
                modifier = Modifier.weight(1f)
            )
        }

        // Movies sources list
        MediaSourcesCard(
            title = "مصادر قسم الأفلام",
            sectionKey = "movies",
            sections = movieAddonSections,
            pluginRegistry = pluginRegistry,
            isBusy = isBusy,
            onRetry = { addonId -> onRetrySectionAddon("movies", addonId) },
            onUpdatePluginRouting = onUpdatePluginRouting,
            onNavigatePlugins = onNavigatePlugins
        )

        // Series sources list
        MediaSourcesCard(
            title = "مصادر قسم المسلسلات والأنمي",
            sectionKey = "series",
            sections = seriesAddonSections,
            pluginRegistry = pluginRegistry,
            isBusy = isBusy,
            onRetry = { addonId -> onRetrySectionAddon("series", addonId) },
            onUpdatePluginRouting = onUpdatePluginRouting,
            onNavigatePlugins = onNavigatePlugins
        )
    }
}

@Composable
private fun MediaSourcesCard(
    title: String,
    sectionKey: String,
    sections: List<LiveAddonSection>,
    pluginRegistry: PluginRegistrySnapshot,
    isBusy: Boolean,
    onRetry: (String) -> Unit,
    onUpdatePluginRouting: (String, Set<PluginSectionKey>, Boolean) -> Unit,
    onNavigatePlugins: () -> Unit
) {
    AdminDashboardCard(borderColor = AdminPalette.BorderSubtle) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, color = AdminPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            AdminStatusPill(
                text = "${sections.size} مصدر",
                tint = if (sections.isEmpty()) AdminPalette.TextMuted else AdminPalette.AccentCopper
            )
        }
        Spacer(Modifier.height(10.dp))
        if (sections.isEmpty()) {
            AdminEmptyStateCard(
                title = "لا توجد مصادر مربوطة بهذا القسم",
                subtitle = "يمكنك توجيه أي إضافة CS3 إلى هذا القسم من إدارة الإضافات.",
                icon = Icons.Default.MovieFilter,
                actionLabel = "إدارة الإضافات",
                onAction = onNavigatePlugins
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                sections.forEach { sec ->
                    val (statusText, statusColor) = when (val st = sec.state) {
                        is AddonChannelLoadState.Loaded -> "جاهز (${st.items.size} عنصر)" to AdminPalette.Sage
                        is AddonChannelLoadState.Loading -> "جاري الجلب..." to AdminPalette.AccentCopper
                        is AddonChannelLoadState.PendingSource -> "مصدر معلّق" to AdminPalette.AccentCopper
                        is AddonChannelLoadState.Error -> "تعذر الجلب" to AdminPalette.AccentRed
                    }
                    val matchingPlugin = pluginRegistry.plugins.firstOrNull { it.pluginId == sec.addon.id }

                    Surface(
                        color = AdminPalette.Background.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, AdminPalette.BorderSubtle),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = sec.displayTitle.ifBlank { sec.addon.name },
                                        color = AdminPalette.TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val origin = if (sec.addon.sourceType.equals("cs3", ignoreCase = true)) "إضافة CS3 محلية/مربوطة" else "مصدر Supabase معتمد"
                                    Text(origin, color = AdminPalette.TextMuted, fontSize = 10.sp)
                                }
                                AdminStatusPill(text = statusText, tint = statusColor)
                                IconButton(
                                    onClick = { onRetry(sec.addon.id) },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                                        .testTag("admin_media_retry_${sectionKey}_${sec.addon.id}")
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = "إعادة جلب المصدر", tint = AdminPalette.AccentCopper)
                                }
                            }
                            if (sec.state is AddonChannelLoadState.Error) {
                                Text(
                                    text = PluginLogSanitizer.redact((sec.state as AddonChannelLoadState.Error).message),
                                    color = AdminPalette.AccentRed,
                                    fontSize = 10.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else if (sec.state is AddonChannelLoadState.PendingSource) {
                                Text(
                                    text = (sec.state as AddonChannelLoadState.PendingSource).message,
                                    color = AdminPalette.TextMuted,
                                    fontSize = 10.sp,
                                    maxLines = 2
                                )
                            }
                            if (matchingPlugin != null) {
                                Text(
                                    text = if (matchingPlugin.isManualRouting) {
                                        "التوجيه: يدوي (${matchingPlugin.effectiveSections().joinToString(" • ") { routingLabel(it) }})"
                                    } else {
                                        "التوجيه: تلقائي ذكي (${matchingPlugin.effectiveSections().joinToString(" • ") { routingLabel(it) }})"
                                    },
                                    color = AdminPalette.AccentCopper.copy(alpha = 0.9f),
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AdminSystemSettingsSection(
    classpathReport: Map<String, Boolean>,
    isSyncingLiveCatalog: Boolean,
    isSupabaseLoading: Boolean,
    onRefreshAllAddons: () -> Unit,
    onRefreshLiveCatalog: () -> Unit,
    onCheckUpdates: () -> Unit,
    onLogoutAdmin: () -> Unit
) {
    val host = remember { extractSafeHost(SupabaseAdminAuthRepository.PROJECT_URL) }
    val abis = remember { Build.SUPPORTED_ABIS.joinToString(", ").ifBlank { "غير متاح" } }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        AdminSectionHeader(
            title = "إعدادات النظام وبيئة التشغيل",
            subtitle = "بيانات التطبيق الحقيقية، حالة الاتصال الآمنة، وفحص توافق بيئة الإضافات",
            icon = Icons.Default.Tune
        )

        AdminDashboardCard(borderColor = AdminPalette.BorderSubtle) {
            Text("معلومات التطبيق والنظام", color = AdminPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            SettingsInfoRow("اسم التطبيق", "64 TV")
            HorizontalDivider(color = AdminPalette.BorderSubtle, modifier = Modifier.padding(vertical = 8.dp))
            SettingsInfoRow("الإصدار الحالي", "v${BuildConfig.VERSION_NAME} (Code ${BuildConfig.VERSION_CODE})")
            HorizontalDivider(color = AdminPalette.BorderSubtle, modifier = Modifier.padding(vertical = 8.dp))
            SettingsInfoRow("معرّف الحزمة", BuildConfig.APPLICATION_ID)
            HorizontalDivider(color = AdminPalette.BorderSubtle, modifier = Modifier.padding(vertical = 8.dp))
            SettingsInfoRow("إصدار Android", "API ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE ?: "n/a"})")
            HorizontalDivider(color = AdminPalette.BorderSubtle, modifier = Modifier.padding(vertical = 8.dp))
            SettingsInfoRow("معماريات المعالج (ABIs)", abis)
            HorizontalDivider(color = AdminPalette.BorderSubtle, modifier = Modifier.padding(vertical = 8.dp))
            SettingsInfoRow("خادم Supabase", host)
        }

        AdminDashboardCard(borderColor = AdminPalette.BorderSubtle) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("فحص Classpath لبيئة CS3", color = AdminPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                val ok = classpathReport.values.count { it }
                AdminStatusPill(
                    text = if (classpathReport.isEmpty()) "غير متاح" else "$ok / ${classpathReport.size}",
                    tint = if (ok == classpathReport.size && classpathReport.isNotEmpty()) AdminPalette.Sage else AdminPalette.AccentCopper
                )
            }
            Spacer(Modifier.height(10.dp))
            if (classpathReport.isEmpty()) {
                Text("لا توجد بيانات فحص متاحة حالياً.", color = AdminPalette.TextMuted, fontSize = 12.sp)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    classpathReport.entries.sortedBy { it.key }.forEach { (className, available) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(AdminPalette.Background.copy(alpha = 0.45f))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = className.substringAfterLast('.'),
                                color = AdminPalette.TextPrimary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            AdminStatusPill(
                                text = if (available) "متوفر" else "ناقص",
                                tint = if (available) AdminPalette.Sage else AdminPalette.AccentRed,
                                showDot = false
                            )
                        }
                    }
                }
            }
        }

        AdminDashboardCard(
            containerBrush = Brush.verticalGradient(
                colors = listOf(AdminPalette.SurfaceElevated, AdminPalette.Surface)
            ),
            borderColor = AdminPalette.AccentCopper.copy(alpha = 0.35f)
        ) {
            Text("أدوات الصيانة والمزامنة", color = AdminPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onRefreshAllAddons,
                    enabled = !isSyncingLiveCatalog,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AdminPalette.AccentCopper.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                        .testTag("admin_settings_sync_all_btn")
                ) {
                    Text("مزامنة جميع الإضافات", color = AdminPalette.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onRefreshLiveCatalog,
                    enabled = !isSupabaseLoading,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AdminPalette.Sage.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                        .testTag("admin_settings_refresh_live_btn")
                ) {
                    Text("تحديث كتالوج البث", color = AdminPalette.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onCheckUpdates,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AdminPalette.Border),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                        .testTag("admin_settings_check_updates_btn")
                ) {
                    Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = AdminPalette.AccentCopper, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("فحص تحديث التطبيق", color = AdminPalette.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onLogoutAdmin,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AdminPalette.AccentRed,
                        contentColor = AdminPalette.TextPrimary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .tvDashboardFocus(shape = RoundedCornerShape(10.dp), focusedBorderColor = AdminPalette.AccentRed)
                        .testTag("admin_settings_logout_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("تسجيل الخروج وقفل الغرفة", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
internal fun AdminSecurityLogSection(
    pluginRegistry: PluginRegistrySnapshot,
    runtimeStates: Map<String, PluginRuntimeState>
) {
    val clipboard = LocalClipboardManager.current
    var copiedNotice by remember { mutableStateOf(false) }

    val verifiedCount = pluginRegistry.plugins.count { it.hasSignature }
    val unverifiedEntriesCount = pluginRegistry.plugins.count { !it.hasSignature && it.hasSignatureEntries }
    val unsignedPendingCount = pluginRegistry.plugins.count {
        it.localFilePath.isNotBlank() &&
            !it.hasSignature &&
            (!it.userApprovedUnsigned || !it.approvedSha256.equals(it.sha256, ignoreCase = true))
    }
    val webViewFlaggedCount = pluginRegistry.plugins.count { it.usesWebViewChallenge }
    val errorCount = pluginRegistry.plugins.count { p ->
        val st = runtimeStates[p.pluginId]?.stage
        st == PluginLoadStage.ERROR ||
            p.compatibilityStatus == PluginCompatibilityStatus.INCOMPATIBLE ||
            p.compatibilityStatus == PluginCompatibilityStatus.LOAD_FAILED ||
            p.lastError.isNotBlank()
    }

    val safeDiagnosticReport = remember(pluginRegistry, runtimeStates) {
        buildString {
            appendLine("64 TV Safe Admin Diagnostics | v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("API=${Build.VERSION.SDK_INT} | ABIs=${Build.SUPPORTED_ABIS.joinToString(",")}")
            appendLine("Plugins=${pluginRegistry.plugins.size} | Repos=${pluginRegistry.repositories.size}")
            pluginRegistry.plugins.forEach { p ->
                val rt = runtimeStates[p.pluginId]
                val stage = rt?.stage ?: PluginLoadStage.IDLE
                val err = rt?.errorMessage ?: p.lastError
                appendLine(
                    PluginLogSanitizer.redact(
                        "- ${p.displayName} | enabled=${p.enabled} | sig=${p.hasSignature} | sigEntries=${p.hasSignatureEntries} | sha256=${p.sha256.take(12)} | compat=${p.compatibilityStatus} | stage=$stage | err=${err.take(160)}"
                    )
                )
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        AdminSectionHeader(
            title = "سجل العمليات والحالة الأمنية",
            subtitle = "فحص التوقيع الرقمي وبصمات SHA-256 وأخطاء التشغيل بعد إخفاء أي بيانات حساسة",
            icon = Icons.Default.Security,
            trailing = {
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(safeDiagnosticReport))
                        copiedNotice = true
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AdminPalette.AccentCopper.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                        .testTag("admin_security_copy_report_btn")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, tint = AdminPalette.AccentCopper, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("نسخ التقرير الآمن", color = AdminPalette.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        )

        if (copiedNotice) {
            StatusBanner("تم نسخ التقرير التشخيصي الآمن (بدون مفاتيح أو روابط سرية) إلى الحافظة.")
        }

        // Honest sandbox / W^X security posture notice
        Surface(
            color = AdminPalette.AccentCopperSoft,
            border = BorderStroke(1.dp, AdminPalette.AccentCopper.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(Icons.Default.Shield, contentDescription = null, tint = AdminPalette.AccentCopper, modifier = Modifier.size(20.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "تنبيه أمني صريح حول تشغيل CS3",
                        color = AdminPalette.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = SecurityDecision.SANDBOX_WARNING,
                        color = AdminPalette.TextMuted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                    Text(
                        text = "بصمة SHA-256 تتحقق من سلامة الملف وعدم تعديله فقط، ولا تُثبت هوية الناشر التشفيرية. يتم تنقية السجلات عبر PluginLogSanitizer قبل العرض.",
                        color = AdminPalette.AccentCopper,
                        fontSize = 10.sp,
                        lineHeight = 15.sp
                    )
                }
            }
        }

        // Security audit KPI row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AdminKpiCard("توقيع موثّق", "$verifiedCount", "تم التحقق", Icons.Default.VerifiedUser, AdminPalette.Sage, Modifier.weight(1f))
            AdminKpiCard("بانتظار موافقة", "$unsignedPendingCount", "غير موقّعة", Icons.Default.WarningAmber, AdminPalette.AccentCopper, Modifier.weight(1f))
            AdminKpiCard("توقيع غير متحقق", "$unverifiedEntriesCount", "مدخلات أرشيف", Icons.Default.FactCheck, AdminPalette.AccentCopper, Modifier.weight(1f))
            AdminKpiCard("أخطاء تشغيل", "$errorCount", "تحدي WebView: $webViewFlaggedCount", Icons.Default.ErrorOutline, if (errorCount > 0) AdminPalette.AccentRed else AdminPalette.Sage, Modifier.weight(1f))
        }

        // Real operational events built from repositories and plugins
        AdminDashboardCard(borderColor = AdminPalette.BorderSubtle) {
            Text("سجل الإضافات والمستودعات الفعلي", color = AdminPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))

            if (pluginRegistry.plugins.isEmpty() && pluginRegistry.repositories.isEmpty()) {
                AdminEmptyStateCard(
                    title = "لا توجد أحداث تشغيل أو أخطاء مسجّلة",
                    subtitle = "عند رفع إضافات CS3 أو ربط مستودعات ستظهر هنا حالة كل عملية والتحقق الأمني.",
                    icon = Icons.Default.Security
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    pluginRegistry.repositories.forEach { repo ->
                        val hasErr = repo.lastError.isNotBlank()
                        Surface(
                            color = AdminPalette.Background.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, if (hasErr) AdminPalette.AccentRed.copy(alpha = 0.45f) else AdminPalette.BorderSubtle),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "مستودع: ${repo.title.ifBlank { extractSafeHost(repo.repoUrl) }}",
                                        color = AdminPalette.TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    AdminStatusPill(
                                        text = if (hasErr) "خطأ مزامنة" else "${repo.discoveredPluginCount} إضافة",
                                        tint = if (hasErr) AdminPalette.AccentRed else AdminPalette.Sage
                                    )
                                }
                                Text(
                                    text = "آخر مزامنة: ${formatTimestampAr(repo.lastSyncedAtMs)}",
                                    color = AdminPalette.TextMuted,
                                    fontSize = 10.sp
                                )
                                if (hasErr) {
                                    Text(
                                        text = PluginLogSanitizer.redact(repo.lastError),
                                        color = AdminPalette.AccentRed,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }
                    }

                    pluginRegistry.plugins.forEach { plugin ->
                        val rt = runtimeStates[plugin.pluginId]
                        val stage = rt?.stage ?: if (plugin.enabled) PluginLoadStage.IDLE else PluginLoadStage.DISABLED
                        val err = rt?.errorMessage ?: plugin.lastError.ifBlank { null }
                        val warn = rt?.warningMessage
                        val hasErr = !err.isNullOrBlank() ||
                            stage == PluginLoadStage.ERROR ||
                            plugin.compatibilityStatus == PluginCompatibilityStatus.INCOMPATIBLE
                        val sigLabel = when {
                            plugin.hasSignature -> "توقيع موثّق"
                            plugin.hasSignatureEntries -> "توقيع غير متحقق"
                            plugin.localFilePath.isBlank() -> "لم يُحمّل الملف"
                            plugin.userApprovedUnsigned -> "غير موقّعة (موافقة المستخدم)"
                            else -> "غير موقّعة (تنتظر موافقة)"
                        }

                        Surface(
                            color = AdminPalette.Background.copy(alpha = 0.55f),
                            border = BorderStroke(
                                1.dp,
                                when {
                                    hasErr -> AdminPalette.AccentRed.copy(alpha = 0.45f)
                                    plugin.missingDependencies.isNotEmpty() || plugin.usesWebViewChallenge -> AdminPalette.AccentCopper.copy(alpha = 0.45f)
                                    else -> AdminPalette.BorderSubtle
                                }
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = plugin.displayName,
                                        color = AdminPalette.TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    AdminStatusPill(
                                        text = if (hasErr) "خطأ" else stage.name,
                                        tint = when {
                                            hasErr -> AdminPalette.AccentRed
                                            stage == PluginLoadStage.READY || stage == PluginLoadStage.CACHED -> AdminPalette.Sage
                                            else -> AdminPalette.AccentCopper
                                        },
                                        showDot = false
                                    )
                                }
                                Text(
                                    text = "$sigLabel  •  SHA-256: ${plugin.sha256.take(16).ifBlank { "غير متاح" }}  •  الحجم: ${formatFileSizeBytes(plugin.sizeBytes)}",
                                    color = AdminPalette.TextMuted,
                                    fontSize = 10.sp
                                )
                                if (plugin.missingDependencies.isNotEmpty()) {
                                    Text(
                                        text = "اعتماديات ناقصة: ${plugin.missingDependencies.joinToString(" • ")}",
                                        color = AdminPalette.AccentCopper,
                                        fontSize = 10.sp
                                    )
                                }
                                if (plugin.usesWebViewChallenge) {
                                    Text(
                                        text = "تتضمن مسار WebView/Cloudflare غير مدعوم.",
                                        color = AdminPalette.AccentCopper,
                                        fontSize = 10.sp
                                    )
                                }
                                if (!warn.isNullOrBlank()) {
                                    Text(
                                        text = "تنبيه: ${PluginLogSanitizer.redact(warn)}",
                                        color = AdminPalette.AccentCopper,
                                        fontSize = 10.sp
                                    )
                                }
                                if (!err.isNullOrBlank()) {
                                    Text(
                                        text = "خطأ: ${PluginLogSanitizer.redact(err)}",
                                        color = AdminPalette.AccentRed,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = AdminPalette.TextMuted, fontSize = 12.sp)
        Text(
            text = value,
            color = AdminPalette.TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun routingLabel(section: PluginSectionKey): String = when (section) {
    PluginSectionKey.LIVE -> "مباشر"
    PluginSectionKey.MOVIE -> "أفلام"
    PluginSectionKey.SERIES -> "مسلسلات"
}

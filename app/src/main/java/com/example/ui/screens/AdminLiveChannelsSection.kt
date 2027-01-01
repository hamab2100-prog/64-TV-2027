package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AddonChannelLoadState
import com.example.data.ChannelAutoClassifier
import com.example.data.ChannelVisibilityStore
import com.example.data.LiveAddonSection
import com.example.data.PlaylistItem
import java.util.Locale

private enum class ChannelVisibilityFilter(val label: String) {
    ALL("الكل"),
    VISIBLE("الظاهرة"),
    HIDDEN("المخفية")
}

private data class ManagedChannelRow(
    val title: String,
    val group: String,
    val sourceLabel: String,
    val isVisible: Boolean,
    val channelId: String?
)

@Composable
internal fun AdminLiveChannelsSection(
    supabaseLiveChannels: List<PlaylistItem>,
    liveAddonSections: List<LiveAddonSection>,
    isSupabaseLoading: Boolean,
    isSyncingLiveCatalog: Boolean,
    syncMessage: String?,
    supabaseError: String?,
    onRefreshSupabaseCatalog: () -> Unit,
    onSyncPluginsToSupabase: () -> Unit,
    onNavigatePlugins: () -> Unit,
    viewerCounts: Map<String, Int> = emptyMap(),
    viewerCountsAvailable: Boolean = false
) {
    val context = LocalContext.current
    val visibilityRevision = ChannelVisibilityStore.revision

    var query by remember { mutableStateOf("") }
    var selectedGroup by remember { mutableStateOf("الكل") }
    var visibilityFilter by remember { mutableStateOf(ChannelVisibilityFilter.ALL) }

    val allChannels = remember(supabaseLiveChannels, liveAddonSections, visibilityRevision) {
        val seen = linkedSetOf<String>()
        val collected = mutableListOf<ManagedChannelRow>()

        supabaseLiveChannels.forEach { item ->
            val key = item.title.trim().lowercase(Locale.ROOT)
            if (key.isNotBlank() && seen.add(key)) {
                val group = ChannelAutoClassifier.classifyGroup(item.title, item.groupName)
                collected.add(
                    ManagedChannelRow(
                        title = item.title,
                        group = group,
                        sourceLabel = "Supabase",
                        isVisible = ChannelVisibilityStore.isVisible(context, item.title),
                        channelId = item.url.takeIf { it.startsWith("64tv://channel/") }
                            ?.removePrefix("64tv://channel/")?.substringBefore('?')
                    )
                )
            }
        }
        liveAddonSections.forEach { section ->
            val loaded = section.state as? AddonChannelLoadState.Loaded ?: return@forEach
            loaded.items.forEach { item ->
                val key = item.title.trim().lowercase(Locale.ROOT)
                if (key.isNotBlank() && seen.add(key)) {
                    val group = ChannelAutoClassifier.classifyGroup(item.title, item.groupName)
                    collected.add(
                        ManagedChannelRow(
                            title = item.title,
                            group = group,
                            sourceLabel = section.displayTitle.ifBlank { "إضافة CS3" },
                            isVisible = ChannelVisibilityStore.isVisible(context, item.title),
                            channelId = item.url.takeIf { it.startsWith("64tv://channel/") }
                                ?.removePrefix("64tv://channel/")?.substringBefore('?')
                        )
                    )
                }
            }
        }
        collected
    }

    val sortedGroups = remember(allChannels) {
        listOf("الكل") + ChannelAutoClassifier.sortGroups(allChannels.map { it.group })
    }

    val filteredChannels = remember(allChannels, query, selectedGroup, visibilityFilter) {
        val needle = query.trim().lowercase(Locale.ROOT)
        allChannels.filter { row ->
            val groupMatch = selectedGroup == "الكل" || row.group == selectedGroup
            val visMatch = when (visibilityFilter) {
                ChannelVisibilityFilter.ALL -> true
                ChannelVisibilityFilter.VISIBLE -> row.isVisible
                ChannelVisibilityFilter.HIDDEN -> !row.isVisible
            }
            val queryMatch = needle.isBlank() ||
                row.title.lowercase(Locale.ROOT).contains(needle) ||
                row.group.lowercase(Locale.ROOT).contains(needle) ||
                row.sourceLabel.lowercase(Locale.ROOT).contains(needle)
            groupMatch && visMatch && queryMatch
        }
    }

    val visibleCount = remember(allChannels) { allChannels.count { it.isVisible } }
    val hiddenCount = allChannels.size - visibleCount
    val displayCap = 120

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        AdminSectionHeader(
            title = "إدارة القنوات المباشرة",
            subtitle = "تصفية القنوات المستوردة حسب التصنيف، وإظهار أو إخفاء أي قناة محلياً",
            icon = Icons.Default.LiveTv,
            trailing = {
                AdminStatusPill(
                    text = "${allChannels.size} قناة",
                    tint = if (allChannels.isEmpty()) AdminPalette.TextMuted else AdminPalette.Sage
                )
            }
        )

        // Controls card
        AdminDashboardCard(
            containerBrush = Brush.verticalGradient(
                colors = listOf(AdminPalette.SurfaceElevated, AdminPalette.Surface)
            ),
            borderColor = AdminPalette.BorderSubtle
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onRefreshSupabaseCatalog,
                    enabled = !isSupabaseLoading,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AdminPalette.AccentCopper.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                        .testTag("admin_live_refresh_btn")
                ) {
                    if (isSupabaseLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AdminPalette.AccentCopper)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = AdminPalette.AccentCopper, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("تحديث الكتالوج", color = AdminPalette.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = onSyncPluginsToSupabase,
                    enabled = !isSyncingLiveCatalog,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AdminPalette.AccentCopper,
                        contentColor = AdminPalette.Background
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1.2f)
                        .heightIn(min = 48.dp)
                        .tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                        .testTag("admin_live_sync_supabase_btn")
                ) {
                    if (isSyncingLiveCatalog) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AdminPalette.Background)
                    } else {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("مزامنة القنوات إلى Supabase", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (!syncMessage.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                StatusBanner(syncMessage)
            }
            if (!supabaseError.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                StatusBanner("تنبيه: $supabaseError")
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SmallMetricChip("إجمالي القنوات", "${allChannels.size}", AdminPalette.TextPrimary, Modifier.weight(1f))
                SmallMetricChip("الظاهرة", "$visibleCount", AdminPalette.Sage, Modifier.weight(1f))
                SmallMetricChip("المخفية", "$hiddenCount", AdminPalette.AccentRed, Modifier.weight(1f))
                SmallMetricChip("التصنيفات", "${(sortedGroups.size - 1).coerceAtLeast(0)}", AdminPalette.AccentCopper, Modifier.weight(1f))
            }

            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("بحث في القنوات أو التصنيف أو المصدر") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AdminPalette.AccentCopper) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { query = "" },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "مسح البحث", tint = AdminPalette.TextMuted)
                        }
                    }
                },
                singleLine = true,
                colors = adminTextFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_live_search_input")
            )

            Spacer(Modifier.height(10.dp))
            // Visibility filter pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChannelVisibilityFilter.entries.forEach { filter ->
                    val selected = visibilityFilter == filter
                    Surface(
                        color = if (selected) AdminPalette.AccentCopper else AdminPalette.Background.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, if (selected) AdminPalette.AccentCopper else AdminPalette.BorderSubtle),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .tvDashboardFocus(shape = RoundedCornerShape(10.dp), scaleFactor = 1.02f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { visibilityFilter = filter }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                            Text(
                                text = filter.label,
                                color = if (selected) AdminPalette.Background else AdminPalette.TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Category pills
            if (sortedGroups.size > 1) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    sortedGroups.forEach { grp ->
                        val selected = selectedGroup == grp
                        Surface(
                            color = if (selected) AdminPalette.SurfaceWarm else AdminPalette.Background.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, if (selected) AdminPalette.AccentCopper else AdminPalette.BorderSubtle),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .tvDashboardFocus(shape = RoundedCornerShape(999.dp), scaleFactor = 1.02f)
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { selectedGroup = grp }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                                Text(
                                    text = grp,
                                    color = if (selected) AdminPalette.TextPrimary else AdminPalette.TextMuted,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        if (allChannels.isEmpty()) {
            AdminEmptyStateCard(
                title = "لا توجد قنوات مستوردة بعد",
                subtitle = "أضف إضافة بث مباشر معتمدة أو حدّث كتالوج Supabase لعرض القنوات وتنظيمها هنا.",
                icon = Icons.Default.LiveTv,
                actionLabel = "الانتقال لإدارة الإضافات",
                onAction = onNavigatePlugins
            )
        } else if (filteredChannels.isEmpty()) {
            AdminEmptyStateCard(
                title = "لا توجد قنوات مطابقة للفلتر",
                subtitle = "جرّب مسح البحث أو اختيار تصنيف آخر.",
                icon = Icons.Default.SearchOff
            )
        } else {
            Text(
                text = if (filteredChannels.size > displayCap) {
                    "عرض أول $displayCap من ${filteredChannels.size} قناة مطابقة (استخدم البحث لتضييق القائمة)"
                } else {
                    "القنوات المطابقة (${filteredChannels.size})"
                },
                color = AdminPalette.AccentCopper,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                filteredChannels.take(displayCap).forEach { row ->
                    Surface(
                        color = if (row.isVisible) AdminPalette.Surface else AdminPalette.Background.copy(alpha = 0.7f),
                        border = BorderStroke(
                            1.dp,
                            if (row.isVisible) AdminPalette.BorderSubtle else AdminPalette.AccentRed.copy(alpha = 0.35f)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (row.isVisible) AdminPalette.SageSoft else AdminPalette.AccentRedSoft)
                                    .border(
                                        1.dp,
                                        if (row.isVisible) AdminPalette.Sage.copy(alpha = 0.35f) else AdminPalette.AccentRed.copy(alpha = 0.35f),
                                        RoundedCornerShape(10.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (row.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = if (row.isVisible) "ظاهرة" else "مخفية",
                                    tint = if (row.isVisible) AdminPalette.Sage else AdminPalette.AccentRed,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = row.title,
                                    color = if (row.isVisible) AdminPalette.TextPrimary else AdminPalette.TextMuted,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${row.group}  •  ${row.sourceLabel}",
                                    color = AdminPalette.TextMuted,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Default.Visibility, contentDescription = "المشاهدون الآن", tint = AdminPalette.Sage, modifier = Modifier.size(13.dp))
                                    val count = row.channelId?.let { viewerCounts[it] }
                                    Text(
                                        text = when {
                                            !viewerCountsAvailable -> "بانتظار بيانات المشاهدة"
                                            row.channelId == null -> "غير مرتبطة بكتالوج المشتركين"
                                            else -> "${count ?: 0} يشاهدون الآن"
                                        },
                                        color = if (viewerCountsAvailable && row.channelId != null) AdminPalette.Sage else AdminPalette.TextMuted,
                                        fontSize = 10.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                            Switch(
                                checked = row.isVisible,
                                onCheckedChange = { next ->
                                    ChannelVisibilityStore.setVisible(context, row.title, next)
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .tvDashboardFocus(shape = RoundedCornerShape(999.dp), scaleFactor = 1.04f)
                                    .testTag("admin_channel_vis_${row.title.hashCode()}"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = AdminPalette.Background,
                                    checkedTrackColor = AdminPalette.Sage,
                                    uncheckedThumbColor = AdminPalette.TextPrimary,
                                    uncheckedTrackColor = AdminPalette.AccentRed.copy(alpha = 0.45f)
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallMetricChip(
    label: String,
    value: String,
    tint: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = AdminPalette.Background.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, AdminPalette.BorderSubtle),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, color = tint, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(label, color = AdminPalette.TextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

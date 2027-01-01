package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LivePresentationChannel
import com.example.data.LivePresentationGroup
import com.example.data.PlaylistItem

private class EditableLiveChannel(
    val id: String,
    titleState: androidx.compose.runtime.MutableState<String>,
    groupState: androidx.compose.runtime.MutableState<String>
) {
    var title by titleState
    var group by groupState
}

@Composable
internal fun AdminLiveChannelsSection(
    channels: List<PlaylistItem>,
    isBusy: Boolean,
    isSaving: Boolean,
    saveMessage: String?,
    syncMessage: String?,
    onRefresh: () -> Unit,
    onSync: () -> Unit,
    onSave: (List<LivePresentationGroup>) -> Unit,
    viewerCounts: Map<String, Int> = emptyMap(),
    viewerCountsAvailable: Boolean = false
) {
    val unassignedGroup = "قنوات غير مصنفة"
    var search by remember { mutableStateOf("") }
    var newGroup by remember { mutableStateOf("") }
    var activeGroup by remember { mutableStateOf("") }
    val createdGroups = remember { mutableStateListOf<String>() }
    val rows = remember { mutableStateListOf<EditableLiveChannel>() }
    var lastFingerprint by remember { mutableStateOf("") }

    // Catalog entries have stable opaque 64tv IDs. Raw plugin entries are synced first
    // by the explicit sync action; after refresh they appear here without exposing URLs.
    val catalogRows = remember(channels) {
        channels.mapNotNull { item ->
            if (!item.url.startsWith("64tv://channel/")) return@mapNotNull null
            val id = item.url.removePrefix("64tv://channel/").substringBefore('?')
            if (!id.matches(Regex("[0-9a-fA-F-]{36}"))) return@mapNotNull null
            Triple(id, item.title, item.groupName.trim().ifBlank { unassignedGroup })
        }.distinctBy { it.first }
    }
    val fingerprint = remember(catalogRows) {
        catalogRows.joinToString("|") { "${it.first}:${it.second}:${it.third}" }
    }
    LaunchedEffect(fingerprint) {
        if (fingerprint != lastFingerprint) {
            val editsById = rows.associateBy { it.id }
            rows.clear()
            createdGroups.clear()
            catalogRows.map { it.third }.filter { it != unassignedGroup }.distinct().forEach(createdGroups::add)
            catalogRows.forEach { (id, title, group) ->
                val previous = editsById[id]
                rows.add(
                    EditableLiveChannel(
                        id,
                        mutableStateOf(previous?.title ?: title),
                        mutableStateOf(previous?.group ?: group)
                    )
                )
            }
            if (activeGroup.isBlank() || activeGroup !in createdGroups) activeGroup = createdGroups.firstOrNull().orEmpty()
            lastFingerprint = fingerprint
        }
    }

    // Only groups explicitly created by the manager are presentation groups.
    val groupNames = remember(createdGroups.toList()) {
        createdGroups.map { it.trim() }.filter { it.isNotBlank() }.distinct()
    }
    LaunchedEffect(groupNames) {
        if (activeGroup !in groupNames) activeGroup = groupNames.firstOrNull().orEmpty()
    }
    val assigned = rows.filter { it.group == activeGroup }
    val available = rows.filter { it.group != activeGroup }.filter {
        search.isBlank() || it.title.contains(search, true)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AdminSectionHeader(
            title = "تنظيم القنوات المباشرة",
            subtitle = "أنشئ أقسامك بنفسك، ثم اختر القنوات التي تريد وضعها داخل كل قسم واحفظ التنظيم.",
            icon = Icons.Default.LiveTv,
            trailing = { AdminStatusPill(text = "${rows.size} قناة", tint = AdminPalette.Sage) }
        )
        AdminDashboardCard(
            containerBrush = Brush.verticalGradient(listOf(AdminPalette.SurfaceElevated, AdminPalette.Surface)),
            borderColor = AdminPalette.BorderSubtle
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onRefresh, enabled = !isBusy, modifier = Modifier.weight(1f)) {
                    Text("تحديث القنوات")
                }
                Button(
                    onClick = onSync,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = AdminPalette.AccentCopper)
                ) { Text("مزامنة الإضافات") }
            }
            if (!syncMessage.isNullOrBlank()) {
                Text(syncMessage, color = AdminPalette.Sage, fontSize = 11.sp)
            }
            Spacer(Modifier.height(5.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newGroup,
                    onValueChange = { newGroup = it },
                    label = { Text("اسم القسم الجديد") },
                    singleLine = true,
                    colors = adminTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val name = newGroup.trim()
                        if (name.isNotEmpty() && groupNames.none { it.equals(name, true) }) {
                            createdGroups.add(name)
                            activeGroup = name
                            newGroup = ""
                        }
                    },
                    enabled = newGroup.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = AdminPalette.AccentCopper)
                ) {
                    Icon(Icons.Default.Add, null)
                    Text("إنشاء")
                }
            }
            Text("الأقسام التي أنشأتها", color = AdminPalette.TextMuted, fontSize = 12.sp)
            if (groupNames.isEmpty()) {
                Text("لم تنشئ أي قسم بعد. اكتب اسماً واضغط «إنشاء» لتبدأ تنظيم القنوات.", color = AdminPalette.TextMuted, fontSize = 12.sp)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    groupNames.forEach { group ->
                        FilterChip(
                            selected = activeGroup == group,
                            onClick = { activeGroup = group; search = "" },
                            label = { Text(group, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("بحث في القنوات المتاحة") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                singleLine = true,
                colors = adminTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            if (isBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(
                "القنوات الموجودة في هذا القسم: ${assigned.size}",
                color = AdminPalette.AccentCopper,
                fontWeight = FontWeight.Bold
            )
            if (rows.isEmpty()) {
                Text(
                    "لا توجد قنوات في الكتالوج بعد. اضغط «مزامنة الإضافات» لاستخراج قنوات الإضافات المثبتة، ثم «تحديث القنوات».",
                    color = AdminPalette.TextMuted,
                    fontSize = 12.sp
                )
            }
        }

        // Assigned channels are shown separately so the manager can inspect and remove
        // any item from this group. Removing returns it to the unassigned picker.
        AdminDashboardCard(
            containerBrush = Brush.verticalGradient(listOf(AdminPalette.Surface, AdminPalette.Background)),
            borderColor = AdminPalette.BorderSubtle
        ) {
            Text("محتويات قسم «$activeGroup»", color = AdminPalette.TextPrimary, fontWeight = FontWeight.Bold)
            if (assigned.isEmpty()) {
                Text("لا توجد قنوات في هذا القسم. اختر قنوات من القائمة التالية.", color = AdminPalette.TextMuted, fontSize = 12.sp)
            } else {
                assigned.forEach { row ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = row.title,
                            onValueChange = { row.title = it },
                            label = { Text("اسم القناة") },
                            singleLine = true,
                            colors = adminTextFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (viewerCountsAvailable) "${viewerCounts[row.id] ?: 0} مشاهد" else "—",
                            color = if (viewerCountsAvailable) AdminPalette.Sage else AdminPalette.TextMuted,
                            fontSize = 10.sp,
                            maxLines = 1
                        )
                        IconButton(onClick = { row.group = unassignedGroup }) {
                            Icon(Icons.Default.RemoveCircleOutline, contentDescription = "إزالة من القسم", tint = AdminPalette.AccentCopper)
                        }
                    }
                }
            }
        }

        AdminDashboardCard(
            containerBrush = Brush.verticalGradient(listOf(AdminPalette.Surface, AdminPalette.Background)),
            borderColor = AdminPalette.BorderSubtle
        ) {
            Text(if (activeGroup.isBlank()) "أنشئ قسماً أولاً لاختيار قنواته" else "اختر القنوات لإضافتها إلى «$activeGroup»", color = AdminPalette.TextPrimary, fontWeight = FontWeight.Bold)
            Text("عند تحديد القناة ستختفي من هذه القائمة وتظهر في محتويات القسم أعلاه.", color = AdminPalette.TextMuted, fontSize = 11.sp)
            if (available.isEmpty()) {
                Text("لا توجد قنوات أخرى متاحة لهذا القسم.", color = AdminPalette.TextMuted, fontSize = 12.sp)
            } else {
                available.forEach { row ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = false,
                            enabled = activeGroup.isNotBlank(),
                            onCheckedChange = { checked -> if (checked && activeGroup.isNotBlank()) row.group = activeGroup }
                        )
                        OutlinedTextField(
                            value = row.title,
                            onValueChange = { row.title = it },
                            label = { Text("اسم القناة") },
                            singleLine = true,
                            colors = adminTextFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (viewerCountsAvailable) "${viewerCounts[row.id] ?: 0}" else "—",
                            color = if (viewerCountsAvailable) AdminPalette.Sage else AdminPalette.TextMuted,
                            fontSize = 10.sp,
                            maxLines = 1
                        )
                        Text(row.group, color = AdminPalette.TextMuted, fontSize = 10.sp, maxLines = 1)
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            if (!saveMessage.isNullOrBlank()) {
                Text(saveMessage, color = AdminPalette.Sage, fontSize = 11.sp, modifier = Modifier.weight(1f))
            }
            Button(
                onClick = {
                    val payload = groupNames.map { name ->
                        val entries = rows.filter { it.group == name && it.title.isNotBlank() }
                        LivePresentationGroup(name, entries.mapIndexed { index, item ->
                            LivePresentationChannel(item.id, item.title.trim(), index)
                        })
                    }
                    onSave(payload)
                },
                enabled = !isSaving && groupNames.isNotEmpty() && rows.all { it.title.isNotBlank() },
                colors = ButtonDefaults.buttonColors(containerColor = AdminPalette.AccentCopper)
            ) {
                if (isSaving) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                else Icon(Icons.Default.Save, null)
                Spacer(Modifier.width(6.dp))
                Text(if (isSaving) "جارٍ الحفظ..." else "حفظ التنظيم")
            }
        }
    }
}

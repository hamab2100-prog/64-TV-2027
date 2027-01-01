package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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
import java.util.Locale

private class EditableLiveChannel(
    val id: String,
    val originalTitle: String,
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
    onSave: (List<LivePresentationGroup>) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var newGroup by remember { mutableStateOf("") }
    val createdGroups = remember { mutableStateListOf<String>() }
    var selectedFilter by remember { mutableStateOf("الكل") }
    val rows = remember { mutableStateListOf<EditableLiveChannel>() }
    var lastSource by remember { mutableStateOf("") }

    val managed = remember(channels) {
        channels.mapNotNull { item ->
            val id = item.url.removePrefix("64tv://channel/").substringBefore('?')
            if (!item.url.startsWith("64tv://channel/") ||
                !id.matches(Regex("[0-9a-fA-F-]{36}"))) null
            else EditableLiveChannel(id, item.title, mutableStateOf(item.title), mutableStateOf(item.groupName.ifBlank { "قنوات أخرى" }))
        }.distinctBy { it.id }
    }
    val fingerprint = remember(managed) { managed.joinToString("|") { it.id + ":" + it.title + ":" + it.group } }
    LaunchedEffect(fingerprint) {
        if (lastSource != fingerprint) {
            rows.clear()
            rows.addAll(managed)
            lastSource = fingerprint
        }
    }

    val groups = remember(rows.toList(), createdGroups.toList()) { (rows.map { it.group } + createdGroups).filter { it.isNotBlank() }.distinct().sorted() }
    val filtered = rows.filter {
        (selectedFilter == "الكل" || it.group == selectedFilter) &&
            (search.isBlank() || it.title.contains(search, true) || it.group.contains(search, true))
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AdminSectionHeader(
            title = "تنظيم القنوات المباشرة",
            subtitle = "أنشئ الأقسام، غيّر أسماء القنوات، ثم احفظ الترتيب ليظهر في تطبيق المستخدمين.",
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
                Button(onClick = onSync, enabled = !isBusy, modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = AdminPalette.AccentCopper)) {
                    Text("مزامنة الإضافات")
                }
            }
            if (!syncMessage.isNullOrBlank()) {
                Text(syncMessage, color = AdminPalette.Sage, fontSize = 11.sp)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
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
                        if (name.isNotEmpty() && groups.none { it.equals(name, true) }) {
                            createdGroups.add(name)
                            newGroup = ""
                            selectedFilter = name
                        }
                    },
                    enabled = newGroup.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = AdminPalette.AccentCopper),
                    modifier = Modifier.height(54.dp)
                ) {
                    Icon(Icons.Default.Add, null)
                    Text("إنشاء")
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("بحث عن قناة") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                singleLine = true,
                colors = adminTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf("الكل") .plus(groups).forEach { group ->
                    FilterChip(
                        selected = selectedFilter == group,
                        onClick = { selectedFilter = group },
                        label = { Text(group, maxLines = 1) }
                    )
                }
            }
            if (isBusy) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            if (rows.isEmpty()) {
                Text(
                    "لا توجد قنوات معتمدة في كتالوج Supabase. حدّث الكتالوج أو نفّذ مزامنة الإضافات أولاً.",
                    color = AdminPalette.TextMuted,
                    fontSize = 12.sp
                )
            } else {
                Text("القنوات التي ستظهر في تطبيق المستخدمين", color = AdminPalette.AccentCopper, fontWeight = FontWeight.Bold)
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            items(filtered, key = { it.id }) { row ->
                AdminDashboardCard(
                    containerBrush = Brush.verticalGradient(listOf(AdminPalette.Surface, AdminPalette.Background)),
                    borderColor = AdminPalette.BorderSubtle
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        OutlinedTextField(
                            value = row.title,
                            onValueChange = { value -> row.title = value },
                            label = { Text("اسم القناة") },
                            singleLine = true,
                            colors = adminTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        var expanded by remember(row.id) { mutableStateOf(false) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("القسم", color = AdminPalette.TextMuted, fontSize = 12.sp)
                            Spacer(Modifier.width(10.dp))
                            Box {
                                OutlinedButton(onClick = { expanded = true }) {
                                    Text(row.group.ifBlank { "اختر قسماً" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                    groups.forEach { group ->
                                        DropdownMenuItem(text = { Text(group) }, onClick = {
                                            row.group = group
                                            expanded = false
                                        })
                                    }
                                    DropdownMenuItem(text = { Text("قنوات أخرى") }, onClick = {
                                        row.group = "قنوات أخرى"
                                        expanded = false
                                    })
                                }
                            }
                        }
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
                    val names = (groups + rows.filter { it.group.isBlank() }.map { "قنوات أخرى" }).distinct()
                    val result = names.map { name ->
                        val entries = rows.filter { (it.group.ifBlank { "قنوات أخرى" }) == name && it.title.isNotBlank() }
                        LivePresentationGroup(name, entries.mapIndexed { index, item ->
                            LivePresentationChannel(item.id, item.title.trim(), index)
                        })
                    }
                    onSave(result)
                },
                enabled = !isSaving && rows.isNotEmpty() && rows.all { it.title.isNotBlank() },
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

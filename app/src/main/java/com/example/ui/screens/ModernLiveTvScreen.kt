package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.AddonChannelLoadState
import com.example.data.PlaylistItem
import com.example.ui.IPTVViewModel
import com.example.ui.components.CloudStreamNativePlayer
import com.example.ui.components.cinematicParallaxFocus
import com.example.ui.theme.tvFocus

private val LiveBg = Color(0xFF090B0D)
private val LivePanel = Color(0xFF151719)
private val LivePanelSoft = Color(0xFF1D2022)
private val LiveGold = Color(0xFFC18A4A)
private val LiveText = Color(0xFFF1F0ED)
private val LiveMuted = Color(0xFF9B9B97)

@Composable
fun ModernLiveTvScreen(viewModel: IPTVViewModel, onBack: () -> Unit) {
    val items by viewModel.pagedAndFilteredItems.collectAsState()
    val groups by viewModel.availableGroups.collectAsState()
    val activeGroup by viewModel.currentGroup.collectAsState()
    val addonSections by viewModel.liveAddonSections.collectAsState()
    val language by viewModel.language.collectAsState()
    val fullScreenPlaying by viewModel.nowPlaying.collectAsState()
    val livePreview by viewModel.livePreviewPlayback.collectAsState()
    val isResolvingPreview by viewModel.isResolvingLivePreview.collectAsState()
    val previewError by viewModel.livePreviewError.collectAsState()
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<PlaylistItem?>(null) }
    val isArabic = language == "ar"

    val addonItems = remember(addonSections) {
        addonSections.flatMap { section ->
            (section.state as? AddonChannelLoadState.Loaded)?.items.orEmpty()
        }
    }
    val catalog = remember(items, addonItems) {
        (items.filter { it.category.equals("LIVE", true) } + addonItems)
            .distinctBy { it.url.ifBlank { it.title.trim().lowercase() } }
    }
    val channelGroups = remember(catalog, groups) {
        (groups + catalog.map { it.groupName.trim() })
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
    }
    val groupedCatalog = remember(catalog, activeGroup) {
        if (activeGroup.isNullOrBlank()) emptyList()
        else catalog.filter { it.groupName.equals(activeGroup, ignoreCase = true) }
    }
    val filtered = remember(groupedCatalog, query) {
        if (query.isBlank()) groupedCatalog else groupedCatalog.filter {
            it.title.contains(query.trim(), true) || it.groupName.contains(query.trim(), true)
        }
    }
    LaunchedEffect(filtered) {
        if (selected != null && filtered.none { it.id == selected?.id && it.url == selected?.url }) {
            selected = null
        }
    }

    LaunchedEffect(selected?.id, selected?.url) {
        selected?.let(viewModel::resolveLivePreview)
    }

    Box(
        modifier = Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF17191A), LiveBg, Color(0xFF050606))))
            .testTag("live_modern_root")
    ) {
        Row(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.width(62.dp).fillMaxHeight()
                    .padding(start = 5.dp, top = 22.dp, bottom = 18.dp)
                    .background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(20.dp))
                    .focusGroup(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.tvFocus(shape = RoundedCornerShape(14.dp))) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = LiveText)
                }
                Icon(Icons.Default.LiveTv, null, tint = LiveGold, modifier = Modifier.size(25.dp))
                Text("LIVE", color = LiveGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }

            Column(Modifier.fillMaxSize().padding(start = 18.dp, end = 22.dp, top = 18.dp, bottom = 14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (isArabic) "البث المباشر" else "LIVE TELEVISION", color = LiveText, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
                        Text(if (isArabic) "اكتشف قنواتك ومحتواك المباشر" else "Explore your live channels", color = LiveMuted, fontSize = 12.sp)
                    }
                    Row(
                        modifier = Modifier.width(245.dp).clip(RoundedCornerShape(14.dp))
                            .background(LivePanel).border(1.dp, Color.White.copy(alpha = .08f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Search, null, tint = LiveMuted, modifier = Modifier.size(18.dp))
                        TextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            placeholder = { Text(if (isArabic) "ابحث عن قناة..." else "Search channels...", color = LiveMuted, fontSize = 12.sp) },
                            modifier = Modifier.weight(1f),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedTextColor = LiveText,
                                unfocusedTextColor = LiveText,
                                cursorColor = LiveGold,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            )
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (activeGroup != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = { viewModel.selectGroup(null) },
                            color = LivePanelSoft,
                            shape = RoundedCornerShape(11.dp),
                            modifier = Modifier.tvFocus(shape = RoundedCornerShape(11.dp))
                        ) {
                            Row(Modifier.padding(horizontal = 13.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = LiveGold, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isArabic) "الأقسام" else "Categories", color = LiveText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(activeGroup.orEmpty(), color = LiveGold, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Text("${filtered.size} ${if (isArabic) "قناة" else "channels"}", color = LiveMuted, fontSize = 11.sp)
                    }
                } else {
                    Text(if (isArabic) "أقسام القنوات" else "CHANNEL CATEGORIES", color = LiveText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                }

                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        if (activeGroup == null) {
                            if (channelGroups.isEmpty()) {
                                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(LivePanel), contentAlignment = Alignment.Center) {
                                    Text(if (isArabic) "لا توجد أقسام قنوات متاحة" else "No channel categories available", color = LiveMuted, fontSize = 14.sp)
                                }
                            } else {
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize().testTag("live_category_list")) {
                                    items(channelGroups.chunked(3), key = { it.first() }) { rowGroups ->
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                            rowGroups.forEach { group ->
                                                LiveGroupCard(
                                                    title = group,
                                                    count = catalog.count { it.groupName.equals(group, true) },
                                                    onClick = { viewModel.selectGroup(group) },
                                                    modifier = Modifier.weight(1f),
                                                    isArabic = isArabic
                                                )
                                            }
                                            repeat((3 - rowGroups.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
                                        }
                                    }
                                }
                            }
                        } else if (filtered.isEmpty()) {
                            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(LivePanel), contentAlignment = Alignment.Center) {
                                Text(if (isArabic) "لا توجد قنوات في هذا القسم حالياً" else "No channels in this category yet", color = LiveMuted, fontSize = 14.sp)
                            }
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize().testTag("live_channel_grid")) {
                                items(filtered.chunked(3), key = { row -> row.firstOrNull()?.id ?: row.hashCode() }) { rowItems ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                        rowItems.forEach { channel ->
                                            LiveChannelCard(
                                                channel,
                                                selected?.url == channel.url,
                                                { selected = channel },
                                                { viewModel.playPluginItem(channel) },
                                                Modifier.weight(1f)
                                            )
                                        }
                                        repeat((3 - rowItems.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.width(310.dp).fillMaxHeight().clip(RoundedCornerShape(20.dp))
                            .background(LivePanel.copy(alpha = .96f))
                            .border(1.dp, Color.White.copy(alpha = .09f), RoundedCornerShape(20.dp)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Text(if (isArabic) "المشاهدة الآن" else "NOW PLAYING", color = LiveGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(selected?.title ?: if (isArabic) "اختر قناة للمعاينة" else "Select a channel", color = LiveText, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Box(Modifier.fillMaxWidth().height(174.dp).clip(RoundedCornerShape(13.dp)).background(Color.Black).testTag("live_mini_player")) {
                            if (fullScreenPlaying == null) {
                                selected?.let { item ->
                                    val resolved = livePreview?.takeIf { it.item.id == item.id && it.sourceUrl == item.url }
                                    if (resolved != null) {
                                        CloudStreamNativePlayer(
                                            item = resolved.item,
                                            playlist = filtered,
                                            onClose = { selected = null },
                                            onChannelSelected = { selected = it },
                                            streamLink = resolved.streamLink
                                        )
                                    } else {
                                        Box(Modifier.fillMaxSize().padding(10.dp), contentAlignment = Alignment.Center) {
                                            Text(
                                                when {
                                                    isResolvingPreview -> if (isArabic) "جارٍ تجهيز رابط القناة..." else "Preparing channel stream..."
                                                    !previewError.isNullOrBlank() -> previewError.orEmpty()
                                                    else -> if (isArabic) "جارٍ انتظار رابط التشغيل..." else "Waiting for playable stream..."
                                                },
                                                color = LiveMuted,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                } ?: Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Tv, null, tint = LiveMuted, modifier = Modifier.size(42.dp))
                                }
                            } else {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(if (isArabic) "المشغّل الكامل نشط" else "Full player is active", color = LiveMuted, fontSize = 11.sp)
                                }
                            }
                        }
                        Text(selected?.groupName?.ifBlank { if (isArabic) "بث مباشر" else "Live channel" } ?: "", color = LiveMuted, fontSize = 11.sp, maxLines = 1)
                        Spacer(Modifier.weight(1f))
                        Surface(
                            onClick = { selected?.let { viewModel.playPluginItem(it) } },
                            enabled = selected != null,
                            shape = RoundedCornerShape(13.dp),
                            color = LiveGold,
                            modifier = Modifier.fillMaxWidth().height(44.dp).tvFocus(shape = RoundedCornerShape(13.dp))
                        ) {
                            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.PlayArrow, null, tint = Color(0xFF17110D))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isArabic) "فتح المشغّل الكامل" else "Open full player", color = Color(0xFF17110D), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveGroupChip(title: String, active: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (active) LiveGold else LivePanelSoft,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (active) LiveGold else Color.White.copy(alpha = .08f)),
        modifier = Modifier.tvFocus(shape = RoundedCornerShape(12.dp), scaleFactor = 1.04f)
    ) {
        Text(title, color = if (active) Color(0xFF17110D) else LiveText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp))
    }
}

@Composable
private fun LiveGroupCard(title: String, count: Int, onClick: () -> Unit, modifier: Modifier = Modifier, isArabic: Boolean) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = LivePanelSoft,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = .08f)),
        modifier = modifier.height(104.dp).tvFocus(shape = RoundedCornerShape(16.dp), scaleFactor = 1.045f, focusedBorderColor = LiveGold, focusedBorderWidth = 2.dp)
    ) {
        Row(Modifier.fillMaxSize().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(54.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF29231D)), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.LiveTv, null, tint = LiveGold, modifier = Modifier.size(27.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(title, color = LiveText, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("$count ${if (isArabic) "قناة" else "channels"}", color = LiveMuted, fontSize = 10.sp)
            }
            Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = LiveGold, modifier = Modifier.size(17.dp))
        }
    }
}

@Composable
private fun LiveChannelCard(item: PlaylistItem, selected: Boolean, onClick: () -> Unit, onDoubleClick: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember(item.id) { mutableStateOf(false) }
    var lastTapAt by remember(item.id) { mutableLongStateOf(0L) }
    Surface(
        onClick = {
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastTapAt in 1L..420L) {
                lastTapAt = 0L
                onDoubleClick()
            } else {
                lastTapAt = now
                onClick()
            }
        },
        shape = RoundedCornerShape(15.dp),
        color = if (selected) Color(0xFF29231D) else LivePanelSoft,
        border = androidx.compose.foundation.BorderStroke(if (selected || focused) 1.8.dp else 1.dp, if (selected || focused) LiveGold else Color.White.copy(alpha = .07f)),
        modifier = modifier.height(104.dp).onFocusChanged { focused = it.isFocused }
            .cinematicParallaxFocus(focused, scale = 1.045f, liftDp = 3f)
            .tvFocus(shape = RoundedCornerShape(15.dp), scaleFactor = 1.04f, focusedBorderColor = LiveGold, focusedBorderWidth = 2.dp)
            .testTag("live_channel_" + item.id)
    ) {
        Row(Modifier.fillMaxSize().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(66.dp).clip(RoundedCornerShape(11.dp)).background(Color(0xFF101214)), contentAlignment = Alignment.Center) {
                if (item.logoUrl.isNotBlank()) AsyncImage(item.logoUrl, contentDescription = item.title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(5.dp))
                else Icon(Icons.Default.Tv, null, tint = LiveMuted, modifier = Modifier.size(26.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(item.title, color = LiveText, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(item.groupName.ifBlank { "LIVE" }, color = LiveMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.AddonChannelLoadState
import com.example.data.ChannelAutoClassifier
import com.example.data.ChannelVisibilityStore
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
    val items by viewModel.allPlaylistItems.collectAsState()
    val activeGroup by viewModel.currentGroup.collectAsState()
    val addonSections by viewModel.liveAddonSections.collectAsState()
    val language by viewModel.language.collectAsState()
    val fullScreenPlaying by viewModel.nowPlaying.collectAsState()
    val previewPlaying by viewModel.previewPlaying.collectAsState()
    val previewStreamLinks by viewModel.previewStreamLinks.collectAsState()
    val context = LocalContext.current
    val visibilityRevision = ChannelVisibilityStore.revision
    var query by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<PlaylistItem?>(null) }
    val isArabic = language == "ar"

    val addonItems = remember(addonSections) {
        addonSections.flatMap { section ->
            (section.state as? AddonChannelLoadState.Loaded)?.items.orEmpty()
        }
    }
    // Match Admin Room grouping and visibility. CS3 items are not stored in Room,
    // so repository.availableGroups alone omits plugin-provided channel groups.
    val catalog = remember(items, addonItems, visibilityRevision, context) {
        (items.filter { it.category.equals("LIVE", true) } + addonItems)
            .distinctBy { it.url.ifBlank { it.title.trim().lowercase() } }
            .filter { ChannelVisibilityStore.isVisible(context, it.title) }
            .map(ChannelAutoClassifier::classify)
    }
    val groups = remember(catalog) {
        ChannelAutoClassifier.sortGroups(catalog.map { it.groupName })
    }
    val groupedCatalog = remember(catalog, activeGroup) {
        if (activeGroup.isNullOrBlank()) catalog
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

    Box(
        modifier = Modifier.fillMaxSize()
            .background(Brush.horizontalGradient(listOf(Color(0xFF073B5B), Color(0xFF101C4A), Color(0xFF171044))))
            .testTag("live_modern_root")
    ) {
        Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // Country/category rail: uses the existing catalog group values and selection callback.
            Column(
                Modifier.width(190.dp).fillMaxHeight()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF071D3A).copy(alpha = .92f))
                    .padding(horizontal = 10.dp, vertical = 12.dp)
                    .focusGroup()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.tvFocus(shape = RoundedCornerShape(12.dp))) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White)
                    }
                    Text(if (isArabic) "الدول" else "COUNTRIES", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { showSearch = !showSearch; if (!showSearch) query = "" }) {
                        Icon(Icons.Default.Search, contentDescription = if (isArabic) "بحث" else "Search", tint = Color.White)
                    }
                    Text(if (isArabic) "الدول والقنوات" else "COUNTRIES & CHANNELS", color = Color(0xFFB9CDE0), fontSize = 10.sp)
                }
                if (showSearch) {
                    TextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        placeholder = { Text(if (isArabic) "ابحث عن قناة..." else "Search channels...", color = Color(0xFFB9CDE0), fontSize = 11.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.White.copy(alpha = .08f), unfocusedContainerColor = Color.White.copy(alpha = .08f),
                            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                            cursorColor = Color(0xFF55C8E8), focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        )
                    )
                }
                Spacer(Modifier.height(10.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
                    item {
                        LiveCountryItem(if (isArabic) "كل القنوات" else "All channels", "🌐", activeGroup == null) {
                            viewModel.selectGroup(null)
                        }
                    }
                    items(groups, key = { it }) { group ->
                        LiveCountryItem(group, liveGroupFlag(group), activeGroup == group) {
                            viewModel.selectGroup(group)
                        }
                    }
                }
            }

            // Channel list: same filtered PlaylistItem objects and original playback callbacks.
            Column(
                Modifier.weight(1.12f).fillMaxHeight()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF0A2850).copy(alpha = .82f))
                    .padding(12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (isArabic) "القنوات" else "CHANNELS", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    Text(filtered.size.toString(), color = Color(0xFF64D7F2), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(10.dp))
                if (filtered.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(if (isArabic) "لا توجد قنوات في هذا القسم" else "No channels in this category", color = Color(0xFFB9CDE0))
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                        modifier = Modifier.fillMaxSize().testTag("live_channel_grid")
                    ) {
                        items(filtered, key = { "${it.id}:${it.url}" }) { channel ->
                            LiveChannelCard(
                                channel,
                                selected?.url == channel.url,
                                {
                                    val alreadySelected = selected?.id == channel.id && selected?.url == channel.url
                                    selected = channel
                                    if (alreadySelected) {
                                        viewModel.openPreviewInFullScreen(channel)
                                    } else if (
                                        com.example.plugins.PluginHostController.decodeRef(channel.url) != null ||
                                        channel.url.startsWith("64tv://content/")
                                    ) {
                                        viewModel.previewPluginItem(channel)
                                    }
                                },
                                Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // Detail/preview area. It consumes the same selected channel and existing player flow.
            Column(
                Modifier.weight(1.28f).fillMaxHeight()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF102A59), Color(0xFF171044))))
                    .border(1.dp, Color(0xFF54C8E8).copy(alpha = .35f), RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("LIVE TV", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                        Text(if (isArabic) "البث المباشر" else "Television", color = Color(0xFFB9CDE0), fontSize = 11.sp)
                    }
                }
                Box(
                    Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF06152D)).testTag("live_mini_player"),
                    contentAlignment = Alignment.Center
                ) {
                    if (fullScreenPlaying == null && selected != null) {
                        val item = selected!!
                        when {
                            item.url.startsWith("https://", true) || item.url.startsWith("http://", true) -> {
                                CloudStreamNativePlayer(
                                    item = item, playlist = filtered,
                                    onClose = { selected = null },
                                    onChannelSelected = { next -> selected = next; viewModel.openPreviewInFullScreen(next) },
                                    onExpand = { viewModel.openPreviewInFullScreen(item) }
                                )
                            }
                            previewPlaying?.id == item.id && previewStreamLinks.isNotEmpty() -> {
                                CloudStreamNativePlayer(
                                    item = previewPlaying!!, playlist = filtered,
                                    streamLink = previewStreamLinks.firstOrNull(),
                                    streamLinks = previewStreamLinks,
                                    onClose = { selected = null },
                                    onChannelSelected = { next -> selected = next; viewModel.openPreviewInFullScreen(next) },
                                    onExpand = { viewModel.openPreviewInFullScreen(item) }
                                )
                            }
                            else -> Text(if (isArabic) "جارٍ تجهيز القناة..." else "Preparing channel...", color = Color(0xFFB9CDE0), fontSize = 12.sp)
                        }
                    } else if (fullScreenPlaying != null) {
                        Text(if (isArabic) "المشغّل الكامل نشط" else "Full player is active", color = Color.White, fontSize = 12.sp)
                    } else {
                        Icon(Icons.Default.Tv, null, tint = Color(0xFF6E91B7), modifier = Modifier.size(58.dp))
                    }
                }
                Text(selected?.title ?: if (isArabic) "اختر قناة للمشاهدة" else "Select a channel", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(selected?.groupName?.ifBlank { if (isArabic) "بث مباشر" else "Live channel" } ?: if (isArabic) "قنوات البث المباشر" else "Live channels", color = Color(0xFFB9CDE0), fontSize = 12.sp, maxLines = 1)
                Surface(
                    onClick = { selected?.let { viewModel.openPreviewInFullScreen(it) } },
                    enabled = selected != null,
                    shape = RoundedCornerShape(13.dp),
                    color = Color(0xFF56CBEA),
                    modifier = Modifier.fillMaxWidth().height(46.dp).tvFocus(shape = RoundedCornerShape(13.dp))
                ) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.PlayArrow, null, tint = Color(0xFF071D3A))
                        Spacer(Modifier.width(7.dp))
                        Text(if (isArabic) "تشغيل القناة" else "WATCH CHANNEL", color = Color(0xFF071D3A), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}
 
@Composable
private fun LiveCountryItem(title: String, flag: String, active: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(11.dp),
        color = if (active) Color(0xFF164F78) else Color.Transparent,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (active) Color(0xFF5AD4F2) else Color.Transparent),
        modifier = Modifier.fillMaxWidth().tvFocus(shape = RoundedCornerShape(11.dp), scaleFactor = 1.025f)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Text(flag, fontSize = 19.sp)
            Text(title, color = Color.White, fontSize = 11.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun liveGroupFlag(group: String): String {
    val value = group.lowercase()
    return when {
        "alger" in value || "جزائر" in value -> "🇩🇿"
        "fran" in value || "فرنس" in value -> "🇫🇷"
        "span" in value || "إسبان" in value -> "🇪🇸"
        "arab" in value || "عرب" in value -> "🌍"
        "usa" in value || "united states" in value || "أمريك" in value -> "🇺🇸"
        "canad" in value || "كند" in value -> "🇨🇦"
        "german" in value || "ألمان" in value -> "🇩🇪"
        "portug" in value || "برتغال" in value -> "🇵🇹"
        "india" in value || "هند" in value -> "🇮🇳"
        else -> "📺"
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
private fun LiveChannelCard(item: PlaylistItem, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember(item.id) { mutableStateOf(false) }
    Surface(
        onClick = onClick,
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

package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.example.data.AddonChannelLoadState
import com.example.data.PlaylistItem
import com.example.data.ChannelVisibilityStore
import com.example.ui.IPTVViewModel
import com.example.ui.components.CloudStreamNativePlayer
import com.example.ui.theme.tvFocus

// The mini/fullscreen surface is measured once and resized in-place to retain the same player instance.
private val LiveBg = Color(0xFF0E0728)
private val LivePanel = Color(0xFF171033)
private val LivePanelSoft = Color(0xFF29204D)
private val LiveGold = Color(0xFF8065D8)
private val LiveText = Color(0xFFF5F2FF)
private val LiveMuted = Color(0xFFB8B1D0)

@Composable
fun ModernLiveTvScreen(viewModel: IPTVViewModel, onBack: () -> Unit) {
    val items by viewModel.pagedAndFilteredItems.collectAsState()
    val groups by viewModel.availableGroups.collectAsState()
    val activeGroup by viewModel.currentGroup.collectAsState()
    val addonSections by viewModel.liveAddonSections.collectAsState()
    val language by viewModel.language.collectAsState()
    val livePreview by viewModel.livePreviewPlayback.collectAsState()
    val isResolvingPreview by viewModel.isResolvingLivePreview.collectAsState()
    val previewError by viewModel.livePreviewError.collectAsState()
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<PlaylistItem?>(null) }
    // Resolve and start the selected channel on the first activation.
    // A second activation expands an already playing preview to full screen.
    var playRequested by remember { mutableStateOf(false) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var expanded by remember { mutableStateOf(false) }
    var miniBounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    val density = LocalDensity.current
    val isArabic = language == "ar"
    val view = LocalView.current
    val context = LocalContext.current
    val visibilityRevision = ChannelVisibilityStore.revision
    DisposableEffect(expanded, view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (expanded) {
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        } else controller?.show(WindowInsetsCompat.Type.systemBars())
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    val addonItems = remember(addonSections) {
        addonSections.flatMap { section ->
            (section.state as? AddonChannelLoadState.Loaded)?.items.orEmpty()
        }
    }
    val catalog = remember(items, addonItems, visibilityRevision) {
        (items.filter { it.category.equals("LIVE", true) } + addonItems)
            .distinctBy { it.url.ifBlank { it.title.trim().lowercase() } }
            .filter { channel -> ChannelVisibilityStore.isVisible(context, channel.title) }
    }
    val channelGroups = remember(catalog, groups) {
        (groups + catalog.map { it.groupName.trim() })
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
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
    val resolved = livePreview?.takeIf { current ->
        playRequested && selected != null && current.item.id == selected?.id && current.sourceUrl == selected?.url
    }

    LaunchedEffect(selected?.id, selected?.url, playRequested) {
        if (playRequested) selected?.let(viewModel::resolveLivePreview)
    }
    LaunchedEffect(filtered) {
        if (selected != null && filtered.none { it.id == selected?.id && it.url == selected?.url }) {
            selected = null
            playRequested = false
            expanded = false
        }
    }
    BackHandler(enabled = expanded) { expanded = false }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF17191A), LiveBg, Color(0xFF050606))))
            .testTag("live_modern_root")
    ) {
        val compact = maxWidth < 1000.dp
        val sideWidth = if (compact) 126.dp else 164.dp
        val playerPanelWidth = if (compact) 246.dp else 318.dp
        val miniX = with(density) { miniBounds.left.toDp() }
        val miniY = with(density) { miniBounds.top.toDp() }
        val miniWidth = with(density) { miniBounds.width.toDp() }
        val miniHeight = with(density) { miniBounds.height.toDp() }
        // Shorter transitions reduce time spent animating layout on entry-level TV boxes.
        val playerX by animateDpAsState(if (expanded) 0.dp else miniX, tween(220, easing = FastOutSlowInEasing), label = "live_player_x")
        val playerY by animateDpAsState(if (expanded) 0.dp else miniY, tween(220, easing = FastOutSlowInEasing), label = "live_player_y")
        val playerWidth by animateDpAsState(if (expanded) maxWidth else miniWidth, tween(220, easing = FastOutSlowInEasing), label = "live_player_width")
        val playerHeight by animateDpAsState(if (expanded) maxHeight else miniHeight, tween(220, easing = FastOutSlowInEasing), label = "live_player_height")

        Row(Modifier.fillMaxSize()) {
            // Reference layout: a vertical countries/categories rail on the left.
            Column(
                modifier = Modifier.width(sideWidth).fillMaxHeight()
                    .padding(start = 7.dp, top = 12.dp, bottom = 12.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.Black.copy(alpha = .34f))
                    .padding(horizontal = 8.dp, vertical = 12.dp)
                    .focusGroup(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                IconButton(onClick = onBack, modifier = Modifier.tvFocus(shape = RoundedCornerShape(13.dp))) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = LiveText)
                }
                Icon(Icons.Default.LiveTv, null, tint = LiveGold, modifier = Modifier.size(26.dp))
                Text("64 TV", color = LiveGold, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(12.dp))
                Text(if (isArabic) "الأقسام" else "CATEGORIES", color = LiveMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    items(channelGroups, key = { it }) { group ->
                        LiveRailCategory(
                            title = group,
                            count = catalog.count { it.groupName.equals(group, true) },
                            active = activeGroup == group,
                            compact = compact,
                            onClick = { viewModel.selectGroup(if (activeGroup == group) null else group) }
                        )
                    }
                }
            }

            // Center channel catalogue and search.
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight()
                    .padding(start = 14.dp, end = 14.dp, top = 15.dp, bottom = 12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (isArabic) "البث المباشر" else "LIVE TELEVISION", color = LiveText, fontSize = if (compact) 20.sp else 25.sp, fontWeight = FontWeight.ExtraBold)
                        Text(activeGroup ?: if (isArabic) "اختر قسماً من القائمة" else "Choose a category", color = LiveGold, fontSize = 11.sp)
                    }
                    Row(
                        modifier = Modifier.width(if (compact) 170.dp else 230.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(LivePanel)
                            .border(1.dp, Color.White.copy(alpha = .08f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 8.dp, vertical = 0.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Search, null, tint = LiveMuted, modifier = Modifier.size(17.dp))
                        TextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            placeholder = { Text(if (isArabic) "بحث عن قناة" else "Search channel", color = LiveMuted, fontSize = 11.sp) },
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
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isArabic) "القنوات" else "CHANNELS", color = LiveText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    Text(filtered.size.toString(), color = LiveGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    if (activeGroup != null) {
                        Surface(onClick = { viewModel.selectGroup(null) }, color = LivePanelSoft, shape = RoundedCornerShape(9.dp), modifier = Modifier.tvFocus(shape = RoundedCornerShape(9.dp))) {
                            Text(if (isArabic) "كل الأقسام" else "All categories", color = LiveText, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                }
                Spacer(Modifier.height(9.dp))
                if (filtered.isEmpty()) {
                    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(LivePanel), contentAlignment = Alignment.Center) {
                        Text(
                            if (catalog.isEmpty()) {
                                if (isArabic) "لا توجد قنوات متاحة حالياً" else "No channels available"
                            } else {
                                if (isArabic) "لا توجد قنوات في هذا القسم" else "No channels in this category"
                            },
                            color = LiveMuted, fontSize = 13.sp
                        )
                    }
                } else {
                    val columns = if (compact) 2 else 3
                    val channelRows = remember(filtered, columns) { filtered.chunked(columns) }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxSize().testTag("live_channel_grid")) {
                        items(channelRows, key = { row -> row.firstOrNull()?.url?.takeIf { it.isNotBlank() } ?: "empty-row-${row.hashCode()}" }) { rowItems ->
                            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                                rowItems.forEach { channel ->
                                    LiveChannelCard(
                                        item = channel,
                                        selected = selected?.url == channel.url,
                                        compact = compact,
                                        onClick = {
                                            if (selected?.url == channel.url) {
                                                if (resolved != null) expanded = true
                                                else if (!playRequested) playRequested = true
                                            } else {
                                                selected = channel
                                                playRequested = true
                                                playerError = null
                                                expanded = false
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat((columns - rowItems.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }

            // Right-side featured panel from the supplied IPTV dashboard reference.
            Column(
                modifier = Modifier.width(playerPanelWidth).fillMaxHeight()
                    .padding(end = 12.dp, top = 12.dp, bottom = 12.dp)
                    .clip(RoundedCornerShape(19.dp))
                    .background(LivePanel.copy(alpha = .97f))
                    .border(1.dp, Color.White.copy(alpha = .09f), RoundedCornerShape(19.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(if (isArabic) "المشاهدة الآن" else "NOW PLAYING", color = LiveGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Box(
                    Modifier.fillMaxWidth().height(if (compact) 68.dp else 112.dp)
                        .clip(RoundedCornerShape(12.dp)).background(Color(0xFF0D0F10))
                ) {
                    val logo = selected?.logoUrl.orEmpty()
                    if (logo.isNotBlank()) AsyncImage(logo, selected?.title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(12.dp))
                    else Icon(Icons.Default.Tv, null, tint = LiveMuted, modifier = Modifier.align(Alignment.Center).size(38.dp))
                }
                Text(selected?.title ?: if (isArabic) "لم يتم اختيار قناة" else "No channel selected", color = LiveText, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    selected?.groupName?.ifBlank { if (isArabic) "بث مباشر" else "Live channel" } ?: if (isArabic) "اختر قناة من الوسط لبدء المعاينة" else "Choose a channel to preview",
                    color = LiveMuted, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Box(
                    Modifier.fillMaxWidth().height(if (compact) 126.dp else 174.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(Color.Black)
                        .border(1.dp, LiveGold.copy(alpha = .3f), RoundedCornerShape(13.dp))
                        .onGloballyPositioned { coordinates ->
                            val p = coordinates.positionInRoot()
                            miniBounds = androidx.compose.ui.geometry.Rect(
                                p.x, p.y,
                                p.x + coordinates.size.width,
                                p.y + coordinates.size.height
                            )
                        }
                        .testTag("live_mini_player_anchor"),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected == null) {
                        Text(if (isArabic) "المعاينة المصغّرة" else "MINI PLAYER", color = LiveMuted, fontSize = 11.sp)
                    } else if (resolved == null) {
                        Text(
                            when {
                                !playRequested -> if (isArabic) "اضغط القناة مرة أخرى لبدء التشغيل" else "Select this channel again to play"
                                isResolvingPreview -> if (isArabic) "جارٍ تجهيز رابط القناة..." else "Preparing channel stream..."
                                !previewError.isNullOrBlank() -> previewError.orEmpty()
                                else -> if (isArabic) "جارٍ انتظار رابط التشغيل..." else "Waiting for playable stream..."
                            },
                            color = LiveMuted, fontSize = 10.sp
                        )
                    } else if (!playerError.isNullOrBlank()) {
                        Text(
                            playerError.orEmpty(),
                            color = Color(0xFFFFB4A9),
                            fontSize = 10.sp,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(if (isArabic) "جارٍ تشغيل المعاينة..." else "Starting preview...", color = LiveMuted, fontSize = 10.sp)
                    }
                }
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PlayArrow, null, tint = LiveGold, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        if (resolved != null) {
                            if (isArabic) "اضغط القناة مرة أخرى لملء الشاشة" else "Select the playing channel to expand"
                        } else {
                            if (isArabic) "اضغط القناة مرة أخرى لبدء التشغيل" else "Select the channel again to start playback"
                        },
                        color = LiveMuted, fontSize = 9.sp, maxLines = 2
                    )
                }
            }
        }

        // One player instance moves from its mini-player bounds to the full screen.
        // The video engine is not recreated when the player expands or collapses.
        if (resolved != null && miniBounds.width > 0f && miniBounds.height > 0f) {
            Box(
                Modifier.offset(x = playerX, y = playerY)
                    .size(playerWidth, playerHeight)
                    .clip(RoundedCornerShape(if (expanded) 0.dp else 13.dp))
                    .border(if (expanded) 0.dp else 1.dp, LiveGold.copy(alpha = if (expanded) 0f else .55f), RoundedCornerShape(if (expanded) 0.dp else 13.dp))
                    .zIndex(10f)
                    .testTag(if (expanded) "live_fullscreen_player" else "live_mini_player")
            ) {
                CloudStreamNativePlayer(
                    item = resolved.item,
                    playlist = filtered,
                    streamLink = resolved.streamLink,
                    requestFocusKey = expanded,
                    onPlaybackError = { message -> playerError = message },
                    onChannelSelected = { next ->
                        selected = next
                        playRequested = true
                        playerError = null
                        expanded = true
                    },
                    onClose = {
                        if (expanded) expanded = false else selected = null
                    },
                    modifier = Modifier.fillMaxSize()
                )
                if (!expanded) {
                    Surface(
                        onClick = { expanded = true },
                        color = Color.Black.copy(alpha = .58f),
                        shape = RoundedCornerShape(7.dp),
                        modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).tvFocus(shape = RoundedCornerShape(7.dp))
                    ) {
                        Text(if (isArabic) "تكبير" else "Expand", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveRailCategory(title: String, count: Int, active: Boolean, compact: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(11.dp),
        color = if (active) LiveGold.copy(alpha = .18f) else Color.Transparent,
        border = BorderStroke(if (active) 1.4.dp else 1.dp, if (active) LiveGold else Color.White.copy(alpha = .06f)),
        modifier = Modifier.fillMaxWidth().height(if (compact) 48.dp else 56.dp)
            .tvFocus(shape = RoundedCornerShape(11.dp), scaleFactor = 1.035f, focusedBorderColor = LiveGold, focusedBorderWidth = 1.5.dp)
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(if (compact) 26.dp else 32.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF29231D)), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.LiveTv, null, tint = LiveGold, modifier = Modifier.size(17.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = if (active) LiveGold else LiveText, fontSize = if (compact) 9.sp else 10.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(count.toString(), color = LiveMuted, fontSize = 8.sp)
            }
        }
    }
}

@Composable
private fun LiveChannelCard(
    item: PlaylistItem,
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember(item.id) { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(13.dp),
        color = if (selected) Color(0xFF29231D) else LivePanelSoft,
        border = BorderStroke(if (selected || focused) 1.8.dp else 1.dp, if (selected || focused) LiveGold else Color.White.copy(alpha = .07f)),
        modifier = modifier.height(if (compact) 78.dp else 92.dp)
            .onFocusChanged { focused = it.isFocused }
            .tvFocus(shape = RoundedCornerShape(13.dp), scaleFactor = 1.045f, focusedBorderColor = LiveGold, focusedBorderWidth = 2.dp)
            .testTag("live_channel_" + item.id)
    ) {
        Row(Modifier.fillMaxSize().padding(if (compact) 7.dp else 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(if (compact) 48.dp else 58.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFF101214)), contentAlignment = Alignment.Center) {
                if (item.logoUrl.isNotBlank()) AsyncImage(item.logoUrl, contentDescription = item.title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(4.dp))
                else Icon(Icons.Default.Tv, null, tint = LiveMuted, modifier = Modifier.size(24.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(item.title, color = LiveText, fontSize = if (compact) 10.sp else 12.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(item.groupName.ifBlank { "LIVE" }, color = LiveMuted, fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

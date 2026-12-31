package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.AddonChannelLoadState
import com.example.data.ChannelAutoClassifier
import com.example.data.LiveAddonSection
import com.example.data.PlaylistItem
import com.example.ui.theme.tvFocus
import com.example.ui.theme.CinemaAccentWarm
import com.example.ui.theme.CinemaBackground
import com.example.ui.theme.CinemaBorder
import com.example.ui.theme.CinemaText
import com.example.ui.theme.CinemaSurfaceWarm
import com.example.ui.theme.CinemaSurface
import com.example.ui.theme.CinemaTextMuted
import com.example.ui.components.cinematicParallaxFocus
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.*

@Composable
fun LiveTvThreeColumnView(
    allItems: List<PlaylistItem>,
    groupsList: List<String>,
    activeGroup: String?,
    favorites: List<PlaylistItem>,
    onSelectGroup: (String?) -> Unit,
    onPlayChannel: (PlaylistItem) -> Unit,
    onToggleFav: (PlaylistItem) -> Unit,
    onOpenSearch: () -> Unit,
    onBack: (() -> Unit)? = null,
    isPortrait: Boolean = false,
    isFullPlayerActive: Boolean = false,
    isLoading: Boolean = false,
    syncStatus: String = "",
    onRetry: (() -> Unit)? = null,
    addonSections: List<LiveAddonSection> = emptyList(),
    onRetryAddon: ((String) -> Unit)? = null,
    onResolvePluginStream: (suspend (PlaylistItem) -> Result<PlaylistItem>)? = null,
    modifier: Modifier = Modifier
) {
    var liveItems by remember { mutableStateOf<List<PlaylistItem>>(emptyList()) }
    LaunchedEffect(allItems) {
        liveItems = withContext(Dispatchers.Default) {
            ChannelAutoClassifier.classifyAll(
                allItems.filter { it.category.equals("LIVE", ignoreCase = true) }
            )
        }
    }

    var topChannelSearchQuery by remember { mutableStateOf("") }
    var isSearchDropdownExpanded by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(isSearchDropdownExpanded) {
        if (isSearchDropdownExpanded) {
            delay(100)
            searchFocusRequester.requestFocus()
        }
    }

    var selectedSpecialTab by remember { mutableStateOf("NONE") }
    var selectedAddonId by remember { mutableStateOf<String?>(null) }
    var selectedChannelForPreview by remember { mutableStateOf<PlaylistItem?>(null) }
    var resolvedPreviewChannel by remember { mutableStateOf<PlaylistItem?>(null) }
    var isResolvingPreview by remember { mutableStateOf(false) }
    var previewResolveError by remember { mutableStateOf<String?>(null) }
    var previewSelectedTime by remember { mutableLongStateOf(0L) }
    var isFullscreenPlayer by remember { mutableStateOf(false) }
    var clockNow by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            clockNow = System.currentTimeMillis()
        }
    }

    LaunchedEffect(selectedChannelForPreview?.id, selectedChannelForPreview?.url) {
        val current = selectedChannelForPreview
        if (current == null) {
            resolvedPreviewChannel = null
            isResolvingPreview = false
            previewResolveError = null
            return@LaunchedEffect
        }
        val isSupabaseChannel = current.url.startsWith("64tv://channel/")
        if (!com.example.plugins.PluginHostController.isPluginRef(current.url) && !isSupabaseChannel) {
            resolvedPreviewChannel = current
            isResolvingPreview = false
            previewResolveError = null
            return@LaunchedEffect
        }
        val resolver = onResolvePluginStream
        if (resolver == null) {
            resolvedPreviewChannel = null
            isResolvingPreview = false
            previewResolveError = "خدمة تشغيل القنوات غير متصلة"
            return@LaunchedEffect
        }
        isResolvingPreview = true
        previewResolveError = null
        resolvedPreviewChannel = null
        val res = resolver(current)
        if (selectedChannelForPreview?.id == current.id && selectedChannelForPreview?.url == current.url) {
            isResolvingPreview = false
            res.onSuccess { resolvedPreviewChannel = it }
                .onFailure { previewResolveError = it.message ?: "تعذر استخراج رابط البث" }
        }
    }

    var allLoadedAddonItems by remember { mutableStateOf<List<PlaylistItem>>(emptyList()) }
    LaunchedEffect(addonSections) {
        allLoadedAddonItems = withContext(Dispatchers.Default) {
            ChannelAutoClassifier.classifyAll(
                addonSections.flatMap { (it.state as? AddonChannelLoadState.Loaded)?.items.orEmpty() }
                    .distinctBy { if (it.url.isBlank()) "${it.id}_${it.title}" else "${it.url.trim()}|${it.title.trim().lowercase()}" }
            )
        }
    }

    val context = LocalContext.current
    val unifiedLiveItems = remember(liveItems, allLoadedAddonItems, com.example.data.ChannelVisibilityStore.revision) {
        (liveItems + allLoadedAddonItems)
            .distinctBy { if (it.url.isBlank()) "${it.id}_${it.title}" else "${it.url.trim()}|${it.title.trim().lowercase()}" }
            .filter { com.example.data.ChannelVisibilityStore.isVisible(context, it.title) }
    }

    val effectiveGroups = remember(unifiedLiveItems) {
        ChannelAutoClassifier.sortGroups(
            unifiedLiveItems.map { it.groupName.ifBlank { "قنوات أخرى" } }
        )
    }

    val effectiveActiveGroup = remember(activeGroup) {
        activeGroup?.let { ChannelAutoClassifier.classifyGroup("", it) }
    }

    

    val selectedAddonSection = remember(addonSections, selectedAddonId) {
        selectedAddonId?.let { id -> addonSections.firstOrNull { it.addon.id == id } }
    }

    val searchableLiveItems = unifiedLiveItems

    val topSearchResults = remember(searchableLiveItems, topChannelSearchQuery) {
        if (topChannelSearchQuery.isBlank()) emptyList()
        else searchableLiveItems.filter { it.title.contains(topChannelSearchQuery, ignoreCase = true) }.take(12)
    }

    val groupCounts = remember(unifiedLiveItems) {
        unifiedLiveItems.groupBy { it.groupName }.mapValues { it.value.size }
    }

    val recentChannels = remember(searchableLiveItems) {
        searchableLiveItems.take(15)
    }

    LaunchedEffect(selectedAddonId, selectedSpecialTab, effectiveActiveGroup) {
        // Switching a category never carries playback into the newly displayed channel list.
        selectedChannelForPreview = null
        resolvedPreviewChannel = null
        previewResolveError = null
    }

    val currentChannelsList = remember(selectedSpecialTab, selectedAddonSection, effectiveActiveGroup, unifiedLiveItems, favorites, recentChannels) {
        when {
            selectedAddonSection != null -> {
                (selectedAddonSection.state as? AddonChannelLoadState.Loaded)?.items.orEmpty()
                    .filter { com.example.data.ChannelVisibilityStore.isVisible(context, it.title) }
            }
            selectedSpecialTab == "RECENT" -> recentChannels
            selectedSpecialTab == "FAVORITES" -> favorites.filter { it.category == "LIVE" && com.example.data.ChannelVisibilityStore.isVisible(context, it.title) }
            else -> {
                if (effectiveActiveGroup == null) unifiedLiveItems
                else unifiedLiveItems.filter { it.groupName == effectiveActiveGroup }
            }
        }
    }

    val currentChannelIndex = remember(selectedChannelForPreview, currentChannelsList) {
        currentChannelsList.indexOfFirst { it.id == selectedChannelForPreview?.id }
    }
    val channelFocusRequesters = remember(currentChannelsList) {
        currentChannelsList.associate { it.id to FocusRequester() }
    }
    LaunchedEffect(isFullscreenPlayer, selectedChannelForPreview?.id) {
        val selectedId = selectedChannelForPreview?.id
        if (!isFullscreenPlayer && selectedId != null) {
            delay(140)
            runCatching { channelFocusRequesters[selectedId]?.requestFocus() }
        }
    }

    fun playNextChannel() {
        if (currentChannelsList.isNotEmpty()) {
            val nextIdx = if (currentChannelIndex >= 0) (currentChannelIndex + 1) % currentChannelsList.size else 0
            selectedChannelForPreview = currentChannelsList[nextIdx]
        }
    }

    fun playPreviousChannel() {
        if (currentChannelsList.isNotEmpty()) {
            val prevIdx = if (currentChannelIndex > 0) currentChannelIndex - 1 else currentChannelsList.size - 1
            selectedChannelForPreview = currentChannelsList[prevIdx]
        }
    }

    // Category changes only update the visible channel list. Playback starts exclusively
    // after an explicit channel click; never auto-select or auto-play the first item.
    LaunchedEffect(currentChannelsList) {
        val selected = selectedChannelForPreview
        if (selected != null && currentChannelsList.none { it.id == selected.id }) {
            selectedChannelForPreview = null
            resolvedPreviewChannel = null
            previewResolveError = null
        }
    }

    // Back Handler: If in fullscreen, exit fullscreen first. Else navigate back.
    BackHandler(enabled = true) {
        if (isFullscreenPlayer) {
            isFullscreenPlayer = false
        } else if (selectedAddonId != null || activeGroup != null || selectedSpecialTab != "NONE") {
            selectedAddonId = null
            onSelectGroup(null)
            selectedSpecialTab = "NONE"
        } else {
            onBack?.invoke()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(CinemaBackground, CinemaSurface, CinemaBackground)
                )
            )
            .padding(
                horizontal = if (isFullscreenPlayer) 0.dp else 12.dp,
                vertical = if (isFullscreenPlayer) 0.dp else 8.dp
            )
    ) {
        // TOP NAVIGATION BAR (Animated visibility - hides in fullscreen)
        AnimatedVisibility(
            visible = !isFullscreenPlayer,
            enter = fadeIn(tween(260)) + slideInVertically(tween(260)),
            exit = fadeOut(tween(260)) + slideOutVertically(tween(260))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(CinemaSurface)
                            .tvFocus(shape = CircleShape, scaleFactor = 1.15f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "رجوع",
                            tint = Color.White
                        )
                    }
                }

                // Centered Logo & Title
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(id = com.example.R.drawable.img_app_icon_clean_1781088825402),
                        contentDescription = "App Logo",
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .border(
                                1.5.dp,
                                androidx.compose.ui.graphics.Brush.sweepGradient(
                                    listOf(CinemaAccentWarm, CinemaAccentWarm, CinemaAccentWarm)
                                ),
                                CircleShape
                            ),
                        contentScale = ContentScale.Crop
                    )
                    Text(
                        text = "NOW PLAYING  •  البث المباشر",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Top Right Refresh & Search Actions
                Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                    if (!isSearchDropdownExpanded) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (onRetry != null) {
                                IconButton(
                                    onClick = onRetry,
                                    enabled = !isLoading,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .tvFocus(shape = CircleShape, scaleFactor = 1.12f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(CinemaSurface),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isLoading) {
                                            CircularProgressIndicator(
                                                color = CinemaAccentWarm,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.Refresh,
                                                contentDescription = "تحديث القنوات",
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            IconButton(
                                onClick = { isSearchDropdownExpanded = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .tvFocus(shape = CircleShape, scaleFactor = 1.12f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(CinemaSurface),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = "بحث عن قناة",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .width(260.dp)
                                .height(40.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(CinemaSurface)
                                .border(1.dp, CinemaAccentWarm, RoundedCornerShape(20.dp))
                                .padding(horizontal = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = CinemaAccentWarm,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            BasicTextField(
                                value = topChannelSearchQuery,
                                onValueChange = { query ->
                                    topChannelSearchQuery = query
                                },
                                textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                                singleLine = true,
                                cursorBrush = SolidColor(CinemaAccentWarm),
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(searchFocusRequester),
                                decorationBox = { innerTextField ->
                                    if (topChannelSearchQuery.isEmpty()) {
                                        Text(
                                            text = "بحث عن قناة...",
                                            color = Color.Gray,
                                            fontSize = 13.sp
                                        )
                                    }
                                    innerTextField()
                                }
                            )
                            IconButton(
                                onClick = {
                                    if (topChannelSearchQuery.isNotEmpty()) {
                                        topChannelSearchQuery = ""
                                    } else {
                                        isSearchDropdownExpanded = false
                                    }
                                },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "إغلاق",
                                    tint = Color.Gray,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = isSearchDropdownExpanded && topChannelSearchQuery.isNotBlank(),
                            onDismissRequest = { },
                            modifier = Modifier
                                .width(280.dp)
                                .background(CinemaSurface)
                                .border(1.dp, CinemaBorder, RoundedCornerShape(12.dp))
                        ) {
                            if (topSearchResults.isNotEmpty()) {
                                topSearchResults.forEach { channel ->
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                if (channel.logoUrl.isNotBlank()) {
                                                    AsyncImage(
                                                        model = ImageRequest.Builder(LocalContext.current)
                                                            .data(channel.logoUrl)
                                                            .crossfade(true)
                                                            .build(),
                                                        contentDescription = null,
                                                        modifier = Modifier
                                                            .size(28.dp)
                                                            .clip(RoundedCornerShape(6.dp)),
                                                        contentScale = ContentScale.Fit
                                                    )
                                                } else {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(28.dp)
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(CinemaSurface),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Tv,
                                                            contentDescription = null,
                                                            tint = Color.White,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = channel.title,
                                                    color = Color.White,
                                                    fontSize = 13.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        },
                                        onClick = {
                                            selectedChannelForPreview = channel
                                            topChannelSearchQuery = ""
                                            isSearchDropdownExpanded = false
                                        }
                                    )
                                }
                            } else {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "لا توجد نتائج",
                                            color = Color.Gray,
                                            fontSize = 12.sp
                                        )
                                    },
                                    onClick = {}
                                )
                            }
                        }
                    }
                }
            }
        }

        // MAIN 3-COLUMN CONTENT ROW / FULLSCREEN CONTAINER
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(if (isFullscreenPlayer) 0.dp else 14.dp)
        ) {
            // =====================================
            // COLUMN 1: CATEGORIES (Animated Hide)
            // =====================================
            AnimatedVisibility(
                visible = !isFullscreenPlayer,
                enter = fadeIn(tween(260)) + expandHorizontally(tween(260)),
                exit = fadeOut(tween(260)) + shrinkHorizontally(tween(260))
            ) {
                Card(
                    modifier = Modifier
                         .width(if (isPortrait) 180.dp else 238.dp)
                        .fillMaxHeight(),
                    colors = CardDefaults.cardColors(containerColor = CinemaSurface),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, CinemaBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "البلدان والتصنيفات",
                                    color = CinemaText,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${effectiveGroups.size} تصنيف",
                                    color = CinemaTextMuted,
                                    fontSize = 10.sp
                                )
                            }
                            IconButton(
                                onClick = { isSearchDropdownExpanded = true },
                                modifier = Modifier.size(42.dp).tvFocus(shape = CircleShape, scaleFactor = 1.10f)
                            ) {
                                Icon(Icons.Default.Search, contentDescription = "بحث عن قناة", tint = CinemaAccentWarm)
                            }
                        }

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (unifiedLiveItems.isNotEmpty()) {
                                item {
                                    CategoryRowItem(
                                        title = "الكل",
                                        badgeText = "${unifiedLiveItems.size}",
                                        isSelected = selectedAddonId == null && selectedSpecialTab == "NONE" && effectiveActiveGroup == null,
                                        onClick = {
                                            selectedChannelForPreview = null
                                            selectedAddonId = null
                                            selectedSpecialTab = "NONE"
                                            onSelectGroup(null)
                                        }
                                    )
                                }
                            }
                            itemsIndexed(effectiveGroups) { _, groupName ->
                                val isSelected = selectedAddonId == null && selectedSpecialTab == "NONE" && effectiveActiveGroup == groupName
                                val count = groupCounts[groupName] ?: 0
                                CategoryRowItem(
                                    title = groupName,
                                    badgeText = "$count",
                                    isSelected = isSelected,
                                    onClick = {
                                        selectedChannelForPreview = null
                                        selectedAddonId = null
                                        selectedSpecialTab = "NONE"
                                        onSelectGroup(groupName)
                                    }
                                )
                            }

                        }
                    }
                }
            }

            // =====================================
            // COLUMN 3: CHANNELS LIST (Animated Hide)
            // =====================================
            AnimatedVisibility(
                visible = !isFullscreenPlayer,
                enter = fadeIn(tween(260)) + expandHorizontally(tween(260)),
                exit = fadeOut(tween(260)) + shrinkHorizontally(tween(260))
            ) {
                Card(
                    modifier = Modifier
                        .width(if (isPortrait) 180.dp else 360.dp)
                        .fillMaxHeight(),
                    colors = CardDefaults.cardColors(containerColor = CinemaSurface),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, CinemaBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = effectiveActiveGroup ?: "قائمة القنوات",
                                    color = Color.White,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${currentChannelsList.size} قناة متاحة",
                                    color = CinemaTextMuted,
                                    fontSize = 11.sp
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.Tv,
                                contentDescription = null,
                                tint = CinemaAccentWarm,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        if (currentChannelsList.isEmpty()) {
                            val addonState = selectedAddonSection?.state
                            Box(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    when {
                                        selectedAddonSection != null && addonState is AddonChannelLoadState.Loading -> {
                                            CircularProgressIndicator(
                                                color = CinemaAccentWarm,
                                                modifier = Modifier.size(32.dp),
                                                strokeWidth = 3.dp
                                            )
                                            Text(
                                                text = "جاري تجهيز القنوات المباشرة...",
                                                color = CinemaText,
                                                fontSize = 13.sp
                                            )
                                        }

                                        selectedAddonSection != null && addonState is AddonChannelLoadState.PendingSource -> {
                                            Icon(
                                                imageVector = Icons.Default.CloudOff,
                                                contentDescription = null,
                                                tint = CinemaAccentWarm,
                                                modifier = Modifier.size(30.dp)
                                            )
                                            Text(
                                                text = "القنوات قيد التجهيز",
                                                color = Color.White,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (addonState.message.isNotBlank()) {
                                                Text(
                                                    text = "تعذر تجهيز القنوات حالياً. حاول التحديث.",
                                                    color = CinemaTextMuted,
                                                    fontSize = 11.sp,
                                                    maxLines = 4,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (onRetryAddon != null) {
                                                Button(
                                                    onClick = { onRetryAddon(selectedAddonSection.addon.id) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = CinemaAccentWarm),
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Refresh,
                                                        contentDescription = "إعادة تحميل القنوات",
                                                        tint = CinemaSurface,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "إعادة المحاولة",
                                                        color = CinemaBackground,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }

                                        selectedAddonSection != null && addonState is AddonChannelLoadState.Error -> {
                                            Icon(
                                                imageVector = Icons.Default.ErrorOutline,
                                                contentDescription = null,
                                                tint = CinemaAccentWarm,
                                                modifier = Modifier.size(30.dp)
                                            )
                                            Text(
                                                text = "تعذر تحميل القنوات",
                                                color = Color.White,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "تعذر تجهيز القنوات حالياً. حاول التحديث.",
                                                color = CinemaTextMuted,
                                                fontSize = 11.sp,
                                                maxLines = 5,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (onRetryAddon != null) {
                                                Button(
                                                    onClick = { onRetryAddon(selectedAddonSection.addon.id) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = CinemaAccentWarm),
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Refresh,
                                                        contentDescription = "إعادة تحميل القنوات",
                                                        tint = CinemaBackground,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "إعادة المحاولة",
                                                        color = CinemaBackground,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }

                                        isLoading -> {
                                            CircularProgressIndicator(
                                                color = CinemaAccentWarm,
                                                modifier = Modifier.size(32.dp),
                                                strokeWidth = 3.dp
                                            )
                                            Text(
                                                text = "جاري تحميل القنوات...",
                                                color = CinemaText,
                                                fontSize = 13.sp
                                            )
                                        }

                                        else -> {
                                            Text(
                                                text = "لا توجد قنوات متاحة",
                                                color = CinemaText,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (syncStatus.isNotBlank()) {
                                                Text(
                                                    text = syncStatus,
                                                    color = CinemaTextMuted,
                                                    fontSize = 11.sp,
                                                    maxLines = 4,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (onRetry != null) {
                                                Button(
                                                    onClick = onRetry,
                                                    colors = ButtonDefaults.buttonColors(containerColor = CinemaAccentWarm),
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Refresh,
                                                        contentDescription = "إعادة المحاولة",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "إعادة المحاولة",
                                                        color = Color.White,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                itemsIndexed(currentChannelsList, key = { _, item -> item.id }) { index, channel ->
                                    val isSelected = selectedChannelForPreview?.id == channel.id
                                    ChannelRowCard(
                                        index = index,
                                        channel = channel,
                                        isPlayingInPreview = isSelected,
                                        focusRequester = channelFocusRequesters[channel.id],
                                        onClick = {
                                            val now = System.currentTimeMillis()
                                            // Clicked a 2nd time on already playing channel -> Smoothly Expand to Fullscreen!
                                            if (selectedChannelForPreview?.id == channel.id && (now - previewSelectedTime > 250L)) {
                                                isFullscreenPlayer = true
                                            } else {
                                                selectedChannelForPreview = channel
                                                previewSelectedTime = now
                                            }
                                        },
                                        onDoubleClick = {
                                            selectedChannelForPreview = channel
                                            isFullscreenPlayer = true
                                        },
                                        onToggleFav = { onToggleFav(channel) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // =====================================
            // COLUMN 2: CENTRAL PLAYER PREVIEW & FULLSCREEN EXPANSION
            // When isFullscreenPlayer is true, this Card expands to take 100% of screen width & height!
            // =====================================
            Card(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .animateContentSize(animationSpec = tween(230)),
                colors = CardDefaults.cardColors(containerColor = if (isFullscreenPlayer) Color.Black else CinemaSurface),
                shape = if (isFullscreenPlayer) RoundedCornerShape(0.dp) else RoundedCornerShape(16.dp),
                border = if (isFullscreenPlayer) null else BorderStroke(1.dp, CinemaBorder)
            ) {
                if (!isFullscreenPlayer) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = java.text.SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(clockNow)),
                                color = Color.White,
                                fontSize = 27.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = java.text.SimpleDateFormat("EEEE, dd MMM", Locale.getDefault()).format(Date(clockNow)),
                                color = CinemaTextMuted,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
                val previewChannel = selectedChannelForPreview
                if (previewChannel == null) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "اختر قناة من القائمة لعرض البث ومعلوماتها",
                            color = CinemaTextMuted,
                            fontSize = 14.sp
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (!isFullscreenPlayer) {
                                    Modifier
                                        .padding(14.dp)
                                        .verticalScroll(rememberScrollState())
                                } else {
                                    Modifier
                                }
                            ),
                        verticalArrangement = if (isFullscreenPlayer) Arrangement.Top else Arrangement.spacedBy(12.dp)
                    ) {
                        if (!isFullscreenPlayer) {
                            Text(
                                text = "البث المباشر",
                                color = CinemaAccentWarm,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // VIDEO PLAYER CONTAINER (Expands to fillMaxSize() smoothly when isFullscreenPlayer is true)
                        Box(
                            modifier = if (isFullscreenPlayer) {
                                Modifier.fillMaxSize()
                            } else {
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.Black)
                            }
                        ) {
                            val sameSectionTitle = remember(selectedSpecialTab, previewChannel.groupName, activeGroup) {
                                when (selectedSpecialTab) {
                                    "FAVORITES" -> "المفضلة"
                                    "RECENT" -> "المشاهدة مؤخراً"
                                    else -> previewChannel.groupName.ifBlank { activeGroup ?: "القنوات المباشرة" }
                                }
                            }
                            val sameSectionChannels = remember(selectedSpecialTab, previewChannel.groupName, unifiedLiveItems, currentChannelsList) {
                                when (selectedSpecialTab) {
                                    "FAVORITES", "RECENT" -> currentChannelsList
                                    else -> {
                                        if (previewChannel.groupName.isNotBlank()) {
                                            unifiedLiveItems.filter { it.groupName.equals(previewChannel.groupName, ignoreCase = true) }
                                                .ifEmpty { currentChannelsList }
                                        } else {
                                            currentChannelsList
                                        }
                                    }
                                }
                            }

                            val playablePreview = resolvedPreviewChannel ?: if (!com.example.plugins.PluginHostController.isPluginRef(previewChannel.url)) previewChannel else null
                            if (isResolvingPreview) {
                                Box(modifier = Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        CircularProgressIndicator(color = CinemaAccentWarm, strokeWidth = 3.dp)
                                        Text("جاري استخراج رابط البث...", color = Color.White, fontSize = 12.sp)
                                    }
                                }
                            } else if (previewResolveError != null) {
                                Box(modifier = Modifier.fillMaxSize().background(Color.Black).padding(16.dp), contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = Color(0xFFFF5A5F), modifier = Modifier.size(32.dp))
                                        Text(previewResolveError.orEmpty(), color = Color(0xFFFF8A8F), fontSize = 12.sp)
                                    }
                                }
                            } else if (playablePreview != null) {
                                // Both embedded preview and fullscreen now use the same replacement player engine.
                                com.example.ui.components.CloudStreamNativePlayer(
                                    item = playablePreview,
                                    playlist = sameSectionChannels.ifEmpty { listOf(playablePreview) },
                                    onChannelSelected = { selected -> selectedChannelForPreview = selected },
                                    compact = !isFullscreenPlayer,
                                    previewOnly = !isFullscreenPlayer,
                                    onExpand = { isFullscreenPlayer = true },
                                    onClose = { isFullscreenPlayer = false }
                                )
                            }
                        }

                        if (!isFullscreenPlayer) {
                            // Channel Name & Info in preview column
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = previewChannel.title,
                                    color = Color.White,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = previewChannel.groupName.ifBlank { "قناة مباشرة" },
                                    color = CinemaAccentWarm,
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = getEpgSnippet(previewChannel.title),
                                    color = CinemaText,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "اضغط مرتين على القناة لفتح المشغل الكامل",
                                    color = CinemaTextMuted,
                                    fontSize = 10.sp,
                                    lineHeight = 15.sp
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
private fun CategoryRowItem(
    title: String,
    badgeText: String?,
    isSelected: Boolean,
    onFocus: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val active = isFocused || isSelected
    val bg = if (isFocused) {
        CinemaSurfaceWarm
    } else if (isSelected) {
        CinemaSurface
    } else {
        Color.Transparent
    }

    val textColor = if (isSelected) CinemaAccentWarm else if (isFocused) Color.White else CinemaText
    val badgeColor = if (active) CinemaTextMuted else CinemaTextMuted

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(
                if (isFocused) 2.dp else 0.dp,
                if (isFocused) Color.White else Color.Transparent,
                RoundedCornerShape(10.dp)
            )
            .tvFocus(
                shape = RoundedCornerShape(10.dp),
                scaleFactor = 1.06f,
                focusedBorderColor = CinemaAccentWarm,
                focusedBorderWidth = 2.5.dp
            )
            .onFocusChanged { state ->
                isFocused = state.isFocused
                if (state.isFocused) {
                    onFocus?.invoke()
                }
            }
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(CinemaSurface),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = countryFlagForCategory(title),
                fontSize = 17.sp
            )
        }
        Text(
            text = title,
            color = textColor,
            fontSize = 13.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        if (!badgeText.isNullOrBlank()) {
            Text(
                text = badgeText,
                color = badgeColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 6.dp)
            )
        }
    }
}

private fun countryFlagForCategory(title: String): String {
    val value = title.trim().lowercase()
    return when {
        value.contains("france") || value.contains("فرنسا") -> "🇫🇷"
        value.contains("spain") || value.contains("إسبانيا") || value.contains("اسبانيا") -> "🇪🇸"
        value.contains("india") || value.contains("الهند") -> "🇮🇳"
        value.contains("united states") || value.contains("usa") || value.contains("أمريكا") -> "🇺🇸"
        value.contains("canada") || value.contains("كندا") -> "🇨🇦"
        value.contains("australia") || value.contains("أستراليا") -> "🇦🇺"
        value.contains("south africa") || value.contains("جنوب أفريقيا") -> "🇿🇦"
        value.contains("germany") || value.contains("ألمانيا") -> "🇩🇪"
        value.contains("portugal") || value.contains("البرتغال") -> "🇵🇹"
        value.contains("italy") || value.contains("إيطاليا") -> "🇮🇹"
        value.contains("morocco") || value.contains("المغرب") -> "🇲🇦"
        value.contains("algeria") || value.contains("الجزائر") -> "🇩🇿"
        value.contains("tunisia") || value.contains("تونس") -> "🇹🇳"
        value.contains("egypt") || value.contains("مصر") -> "🇪🇬"
        value.contains("saudi") || value.contains("السعودية") -> "🇸🇦"
        value.contains("sports") || value.contains("رياضة") -> "🏆"
        value.contains("news") || value.contains("أخبار") -> "📰"
        value == "الكل" || value == "all" -> "🌐"
        else -> "📺"
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChannelRowCard(
    index: Int,
    channel: PlaylistItem,
    isPlayingInPreview: Boolean,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit,
    focusRequester: FocusRequester? = null,
    onToggleFav: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val activeBg = when {
        isFocused && isPlayingInPreview -> CinemaSurfaceWarm
        isFocused -> CinemaSurfaceWarm
        isPlayingInPreview -> CinemaSurface
        else -> CinemaSurface
    }

    val borderStroke = when {
        isFocused -> BorderStroke(2.5.dp, CinemaAccentWarm)
        isPlayingInPreview -> BorderStroke(1.5.dp, CinemaAccentWarm)
        else -> BorderStroke(1.dp, CinemaBorder)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .tvFocus(
                shape = RoundedCornerShape(14.dp),
                scaleFactor = 1.06f,
                focusedBorderColor = CinemaAccentWarm,
                focusedBorderWidth = 2.5.dp
            )
            .onFocusChanged { state ->
                isFocused = state.isFocused
            }
            .cinematicParallaxFocus(isFocused, scale = 1.045f, liftDp = 3f)
            .combinedClickable(onClick = onClick, onDoubleClick = onDoubleClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = activeBg),
        border = borderStroke
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 48.dp, height = 36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(CinemaBackground)
                    .padding(2.dp),
                contentAlignment = Alignment.Center
            ) {
                if (channel.logoUrl.isNotBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(channel.logoUrl)
                            .crossfade(true)
                            .build(),
                        contentDescription = channel.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Tv,
                        contentDescription = null,
                        tint = if (isPlayingInPreview) CinemaAccentWarm else CinemaTextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {
                val channelNumStr = String.format("%02d", index + 1)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "$channelNumStr  ${channel.title}",
                        color = if (isPlayingInPreview) CinemaAccentWarm else Color.White,
                        fontSize = 13.sp,
                        fontWeight = if (isPlayingInPreview || isFocused) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (isPlayingInPreview) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(CinemaAccentWarm.copy(alpha = 0.2f))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "▶ شغال",
                                color = Color(0xFFFF737A),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                val epgSnippet = remember(channel.title) {
                    getEpgSnippet(channel.title)
                }

                Text(
                    text = epgSnippet,
                    color = if (isPlayingInPreview) Color(0xFFFF9A9F) else CinemaTextMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}

private fun getEpgSnippet(title: String): String {
    val t = title.lowercase()
    return when {
        t.contains("nickelodeon") -> "Wylde Pak"
        t.contains("disney") -> "Waverly Place : les nouveaux sorciers"
        t.contains("boomerang") || t.contains("boing") -> "Mr Bean"
        t.contains("bein") -> "Match en direct"
        else -> "No schedule information"
    }
}

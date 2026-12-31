package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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

    LaunchedEffect(unifiedLiveItems, currentChannelsList) {
        val candidateList = if (currentChannelsList.isNotEmpty()) currentChannelsList else unifiedLiveItems
        if (candidateList.isNotEmpty()) {
            val current = selectedChannelForPreview
            val matchedById = current?.let { c -> candidateList.firstOrNull { it.id == c.id } }
            val matchedByTitle = if (matchedById == null && current != null) {
                candidateList.firstOrNull { it.title == current.title }
            } else null
            selectedChannelForPreview = matchedById ?: matchedByTitle ?: candidateList.first()
        } else if (selectedAddonSection == null) {
            selectedChannelForPreview = null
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
            .background(Color(0xFF0E0728))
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
                            .background(Color(0xFF171033))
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
                                    listOf(Color(0xFF75D5F2), Color(0xFF75D5F2), Color(0xFF75D5F2))
                                ),
                                CircleShape
                            ),
                        contentScale = ContentScale.Crop
                    )
                    Text(
                        text = "البث المباشر",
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
                                            .background(Color(0xFF171033)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isLoading) {
                                            CircularProgressIndicator(
                                                color = Color(0xFF75D5F2),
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
                                        .background(Color(0xFF171033)),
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
                                .background(Color(0xFF171033))
                                .border(1.dp, Color(0xFF75D5F2), RoundedCornerShape(20.dp))
                                .padding(horizontal = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = Color(0xFF75D5F2),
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
                                cursorBrush = SolidColor(Color(0xFF75D5F2)),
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
                                .background(Color(0xFF171033))
                                .border(1.dp, Color(0xFF514477), RoundedCornerShape(12.dp))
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
                                                            .background(Color(0xFF171033)),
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
            horizontalArrangement = Arrangement.spacedBy(if (isFullscreenPlayer) 0.dp else 10.dp)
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
                        .width(if (isPortrait) 180.dp else 240.dp)
                        .fillMaxHeight(),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF171033)),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF514477))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp)
                    ) {
                        Text(
                            text = "الأقسام",
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )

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
            // COLUMN 2: CENTRAL PLAYER PREVIEW & FULLSCREEN EXPANSION
            // When isFullscreenPlayer is true, this Card expands to take 100% of screen width & height!
            // =====================================
            Card(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                colors = CardDefaults.cardColors(containerColor = if (isFullscreenPlayer) Color.Black else Color(0xFF171033)),
                shape = if (isFullscreenPlayer) RoundedCornerShape(0.dp) else RoundedCornerShape(16.dp),
                border = if (isFullscreenPlayer) null else BorderStroke(1.dp, Color(0xFF514477))
            ) {
                val previewChannel = selectedChannelForPreview
                if (previewChannel == null) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "حدد قناة للبدء بالمعاينة المباشرة",
                            color = Color(0xFFB8B1D0),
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
                                color = Color(0xFF75D5F2),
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
                                        CircularProgressIndicator(color = Color(0xFF75D5F2), strokeWidth = 3.dp)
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
                            } else if (isFullscreenPlayer && playablePreview != null) {
                                // Full-screen live playback is routed through the new CloudStream-aware
                                // player. The legacy LiveMiniPlayer is retained only as the embedded preview.
                                com.example.ui.components.CloudStreamNativePlayer(
                                    item = playablePreview,
                                    playlist = sameSectionChannels.ifEmpty { listOf(playablePreview) },
                                    onChannelSelected = { selected -> selectedChannelForPreview = selected },
                                    onClose = { isFullscreenPlayer = false }
                                )
                            } else {
                                LiveMiniPlayer(
                                    item = playablePreview,
                                    onExpandFullscreen = { isFullscreenPlayer = true },
                                    isFullscreen = false,
                                    onCloseFullscreen = { isFullscreenPlayer = false },
                                    onNextChannel = { playNextChannel() },
                                    onPreviousChannel = { playPreviousChannel() },
                                    onToggleFavorite = { onToggleFav(previewChannel) },
                                    isFavorite = favorites.any { it.id == previewChannel.id },
                                    isPlaying = !isFullPlayerActive,
                                    sectionChannels = sameSectionChannels,
                                    sectionTitle = sameSectionTitle,
                                    onSelectChannel = { selected ->
                                        selectedChannelForPreview = selected
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        if (!isFullscreenPlayer) {
                            // Channel Name & Info in preview column
                            Text(
                                text = previewChannel.title,
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )

                            // Quick tip for the user
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF171033))
                                    .clickable { isFullscreenPlayer = true }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Fullscreen,
                                    contentDescription = null,
                                    tint = Color(0xFF75D5F2),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "اضغط على القناة مرة ثانية لتكبير الشاشة",
                                    color = Color(0xFF75D5F2),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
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
                        .width(if (isPortrait) 180.dp else 240.dp)
                        .fillMaxHeight(),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF171033)),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF514477))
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
                                    text = effectiveActiveGroup ?: "القنوات",
                                    color = Color.White,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "عدد القنوات: ${currentChannelsList.size}",
                                    color = Color(0xFFB8B1D0),
                                    fontSize = 11.sp
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.Tv,
                                contentDescription = null,
                                tint = Color(0xFF75D5F2),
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
                                                color = Color(0xFF75D5F2),
                                                modifier = Modifier.size(32.dp),
                                                strokeWidth = 3.dp
                                            )
                                            Text(
                                                text = "جاري تجهيز القنوات المباشرة...",
                                                color = Color(0xFFF5F2FF),
                                                fontSize = 13.sp
                                            )
                                        }

                                        selectedAddonSection != null && addonState is AddonChannelLoadState.PendingSource -> {
                                            Icon(
                                                imageVector = Icons.Default.CloudOff,
                                                contentDescription = null,
                                                tint = Color(0xFF75D5F2),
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
                                                    color = Color(0xFFB8B1D0),
                                                    fontSize = 11.sp,
                                                    maxLines = 4,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (onRetryAddon != null) {
                                                Button(
                                                    onClick = { onRetryAddon(selectedAddonSection.addon.id) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF75D5F2)),
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Refresh,
                                                        contentDescription = "إعادة تحميل القنوات",
                                                        tint = Color(0xFF171033),
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "إعادة المحاولة",
                                                        color = Color(0xFF0E0728),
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
                                                tint = Color(0xFF75D5F2),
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
                                                color = Color(0xFFB8B1D0),
                                                fontSize = 11.sp,
                                                maxLines = 5,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (onRetryAddon != null) {
                                                Button(
                                                    onClick = { onRetryAddon(selectedAddonSection.addon.id) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF75D5F2)),
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Refresh,
                                                        contentDescription = "إعادة تحميل القنوات",
                                                        tint = Color(0xFF0E0728),
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "إعادة المحاولة",
                                                        color = Color(0xFF0E0728),
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }

                                        isLoading -> {
                                            CircularProgressIndicator(
                                                color = Color(0xFF75D5F2),
                                                modifier = Modifier.size(32.dp),
                                                strokeWidth = 3.dp
                                            )
                                            Text(
                                                text = "جاري تحميل القنوات...",
                                                color = Color(0xFFF5F2FF),
                                                fontSize = 13.sp
                                            )
                                        }

                                        else -> {
                                            Text(
                                                text = "لا توجد قنوات متاحة",
                                                color = Color(0xFFF5F2FF),
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (syncStatus.isNotBlank()) {
                                                Text(
                                                    text = syncStatus,
                                                    color = Color(0xFFB8B1D0),
                                                    fontSize = 11.sp,
                                                    maxLines = 4,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (onRetry != null) {
                                                Button(
                                                    onClick = onRetry,
                                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF75D5F2)),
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
        Color(0xFF29204D)
    } else if (isSelected) {
        Color(0xFF171033)
    } else {
        Color.Transparent
    }

    val textColor = if (isSelected) Color(0xFF75D5F2) else if (isFocused) Color.White else Color(0xFFF5F2FF)
    val badgeColor = if (active) Color(0xFFB8B1D0) else Color(0xFFB8B1D0)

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
                focusedBorderColor = Color(0xFF75D5F2),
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

@Composable
private fun ChannelRowCard(
    index: Int,
    channel: PlaylistItem,
    isPlayingInPreview: Boolean,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit,
    onToggleFav: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val activeBg = when {
        isFocused && isPlayingInPreview -> Color(0xFF29204D)
        isFocused -> Color(0xFF29204D)
        isPlayingInPreview -> Color(0xFF171033)
        else -> Color(0xFF171033)
    }

    val borderStroke = when {
        isFocused -> BorderStroke(2.5.dp, Color(0xFF75D5F2))
        isPlayingInPreview -> BorderStroke(1.5.dp, Color(0xFF75D5F2))
        else -> BorderStroke(1.dp, Color(0xFF514477))
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .tvFocus(
                shape = RoundedCornerShape(14.dp),
                scaleFactor = 1.06f,
                focusedBorderColor = Color(0xFF75D5F2),
                focusedBorderWidth = 2.5.dp
            )
            .onFocusChanged { state ->
                isFocused = state.isFocused
            }
            .clickable { onClick() },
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
                    .background(Color(0xFF0E0728))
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
                        tint = if (isPlayingInPreview) Color(0xFF75D5F2) else Color(0xFFB8B1D0),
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
                        color = if (isPlayingInPreview) Color(0xFF75D5F2) else Color.White,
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
                                .background(Color(0xFF75D5F2).copy(alpha = 0.2f))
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
                    color = if (isPlayingInPreview) Color(0xFFFF9A9F) else Color(0xFFB8B1D0),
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

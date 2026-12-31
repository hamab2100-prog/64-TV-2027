package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import com.example.ui.components.LiveTvThreeColumnView
import com.example.ui.components.cinematicParallaxFocus
import com.example.data.RenderMediaItem
import com.example.ui.components.OnScreenVirtualKeyboard
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import com.example.data.PlaylistItem
import com.example.ui.IPTVViewModel
import com.example.ui.theme.tvFocus
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Divider
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

private fun getSortedGroups(groups: List<String>): List<String> {
    return groups
}

private fun getGenreIdsForKey(key: String): List<Int> {
    return when (key) {
        "ACTION" -> listOf(28, 10759)
        "DRAMA" -> listOf(18)
        "WAR" -> listOf(10752, 10768)
        "HORROR" -> listOf(27)
        "COMEDY" -> listOf(35)
        "SCI_FI" -> listOf(878, 10765)
        "CRIME" -> listOf(80)
        "ADVENTURE" -> listOf(12, 10759)
        "ANIMATION" -> listOf(16)
        "ROMANCE" -> listOf(10749)
        "DOCUMENTARY" -> listOf(99)
        "FAMILY" -> listOf(10751, 10762)
        "MYSTERY" -> listOf(9648)
        "THRILLER" -> listOf(53)
        else -> emptyList()
    }
}

@Composable
fun CategoryListScreen(
    viewModel: IPTVViewModel,
    categoryName: String, // LIVE, MOVIE, SERIES, FAVORITES
    onBack: () -> Unit
) {
    val itemsList by viewModel.pagedAndFilteredItems.collectAsState()
    val groupsList by viewModel.availableGroups.collectAsState()
    val activeGroup by viewModel.currentGroup.collectAsState()
    val searchInput by viewModel.searchQuery.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()

    val isSearchActive by viewModel.isSearchActive.collectAsState()
    var searchTempQuery by remember { mutableStateOf("") }
    val currentLang by viewModel.language.collectAsState()
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current

    var movieTab by remember { mutableStateOf("POPULAR") } // POPULAR, TOP_RATED, SEARCH
    var seriesTab by remember { mutableStateOf("POPULAR") } // POPULAR, TOP_RATED, SEARCH
    var tmdbSearchInput by remember { mutableStateOf("") }
    val tmdbSearchFocusRequester = remember { FocusRequester() }

    var selectedYear by remember { mutableStateOf("ALL") }
    var selectedGenre by remember { mutableStateOf("ALL") }
    var isYearMenuExpanded by remember { mutableStateOf(false) }
    var isGenreMenuExpanded by remember { mutableStateOf(false) }

    val yearOptions = remember {
        listOf("ALL") + (2026 downTo 1990).map { it.toString() }
    }

    val genreOptions = remember {
        listOf(
            "ALL" to "الكل (جميع الأنواع)",
            "ACTION" to "️ أكشن",
            "DRAMA" to " دراما",
            "WAR" to " حروب",
            "HORROR" to " رعب",
            "COMEDY" to " كوميديا",
            "SCI_FI" to " خيال علمي",
            "CRIME" to "️ جريمة",
            "ADVENTURE" to " مغامرة",
            "ANIMATION" to " أنيميشن",
            "ROMANCE" to "️ رومانسي",
            "DOCUMENTARY" to "️ وثائقي",
            "FAMILY" to "‍‍‍ عائلي",
            "MYSTERY" to " غموض",
            "THRILLER" to " إثارة"
        )
    }

    val nowPlaying by viewModel.nowPlaying.collectAsState()

    LaunchedEffect(categoryName) {
        viewModel.selectCategory(categoryName)
    }

    val isPortrait = androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT

    val backgroundBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF0E0728),
            Color(0xFF171033),
            Color(0xFF0E0728)
        )
    )

    BackHandler(enabled = true) {
        if (isSearchActive) {
            viewModel.setSearchActive(false)
        } else {
            onBack()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("category_list_root")
    ) {
        if (categoryName == "LIVE" && !isSearchActive) {
            val supabaseLiveChannels by viewModel.supabaseLiveChannels.collectAsState()
            val supabaseLiveGroups by viewModel.supabaseLiveGroups.collectAsState()
            val localLiveSections by viewModel.liveAddonSections.collectAsState()
            val localLiveChannels = remember(localLiveSections) {
                localLiveSections.flatMap { section ->
                    (section.state as? com.example.data.AddonChannelLoadState.Loaded)?.items.orEmpty()
                }
            }
            // Show locally loaded CS3 channels immediately; Supabase publication is optional
            // and must not be a prerequisite for the main Live TV screen.
            val mergedLiveChannels = remember(supabaseLiveChannels, localLiveChannels) {
                (localLiveChannels + supabaseLiveChannels).distinctBy {
                    "${it.title.trim().lowercase()}|${it.groupName.trim().lowercase()}"
                }
            }
            val mergedLiveGroups = remember(supabaseLiveGroups, localLiveChannels) {
                (supabaseLiveGroups + localLiveChannels.map { it.groupName })
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
            }
            val favoritesList by viewModel.favoriteItems.collectAsState()
            val syncStatus by viewModel.syncStatus.collectAsState()
            val catalogLoading by viewModel.isSupabaseLiveLoading.collectAsState()

            LiveTvThreeColumnView(
                allItems = mergedLiveChannels,
                groupsList = mergedLiveGroups,
                activeGroup = activeGroup,
                favorites = favoritesList,
                onSelectGroup = { group -> viewModel.selectGroup(group) },
                onPlayChannel = { /* Handled seamlessly inside LiveTvThreeColumnView */ },
                onToggleFav = { channel -> viewModel.toggleFavorite(channel) },
                onOpenSearch = { viewModel.setSearchActive(true) },
                onBack = onBack,
                isPortrait = isPortrait,
                isFullPlayerActive = (nowPlaying != null),
                isLoading = catalogLoading && mergedLiveChannels.isEmpty(),
                syncStatus = syncStatus,
                onRetry = {
                    viewModel.loadSelectedContentOnce(forceRefresh = true)
                },
                onResolvePluginStream = { channel ->
                    if (channel.url.startsWith("64tv://channel/")) {
                        viewModel.resolveSupabaseLiveChannel(channel)
                    } else {
                        val ref = com.example.plugins.PluginHostController.decodeRef(channel.url)
                        if (ref == null) Result.success(channel)
                        else viewModel.pluginHost.resolvePlayableLinks(
                            pluginId = ref.pluginId,
                            targetUrl = ref.targetUrl,
                            isEpisodeData = ref.isEpisodeData
                        ).map { playback ->
                            channel.copy(
                                url = playback.combinedStreamUrl,
                                title = channel.title.ifBlank { playback.title }
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {

            // Single Top-Header Row containing Title (Left), Movie/Series Filters (Center), Search Info (Right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // 1. LEFT: Back Button + Title
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(end = 8.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(50))
                            .tvFocus(shape = RoundedCornerShape(50))
                            .testTag("back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = when (categoryName) {
                            "LIVE" -> "قنوات البث الحي المباشر"
                            "MOVIE" -> "مكتبة الأفلام المدمجة"
                            "SERIES" -> "مكتبة المسلسلات الحصرية"
                            "FAVORITES" -> "القنوات والوسائط المفضلة"
                            else -> categoryName
                        },
                        color = Color.White,
                        fontSize = if (isPortrait) 15.sp else 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // 2. CENTER: Unified Filters Row (Popular, Top Rated, Genre, Year) right in top-center
                if (categoryName == "MOVIE" || categoryName == "SERIES") {
                    androidx.compose.foundation.lazy.LazyRow(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            val isPopularSelected = if (categoryName == "MOVIE") movieTab == "POPULAR" else seriesTab == "POPULAR"
                            val popularLabel = if (categoryName == "MOVIE") "أفلام شائعة" else "مسلسلات شائعة"
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(if (isPopularSelected) Color(0xFF8065D8) else Color(0xFF171033).copy(alpha = 0.8f))
                                    .border(1.dp, if (isPopularSelected) Color.Transparent else Color(0xFF514477), RoundedCornerShape(20.dp))
                                    .tvFocus(shape = RoundedCornerShape(20.dp))
                                    .clickable {
                                        if (categoryName == "MOVIE") movieTab = "POPULAR" else seriesTab = "POPULAR"
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = popularLabel,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        item {
                            val isTopRatedSelected = if (categoryName == "MOVIE") movieTab == "TOP_RATED" else seriesTab == "TOP_RATED"
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(if (isTopRatedSelected) Color(0xFF8065D8) else Color(0xFF171033).copy(alpha = 0.8f))
                                    .border(1.dp, if (isTopRatedSelected) Color.Transparent else Color(0xFF514477), RoundedCornerShape(20.dp))
                                    .tvFocus(shape = RoundedCornerShape(20.dp))
                                    .clickable {
                                        if (categoryName == "MOVIE") movieTab = "TOP_RATED" else seriesTab = "TOP_RATED"
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "الأعلى تقييماً",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Genre Filter Dropdown
                        item {
                            Box {
                                val selectedGenrePair = genreOptions.find { it.first == selectedGenre }
                                val cleanGenreName = selectedGenrePair?.second?.replace(Regex("[^\\p{L}\\s]"), "")?.trim() ?: ""
                                val selectedGenreText = if (selectedGenre == "ALL") "النوع: الكل" else "النوع: $cleanGenreName"

                                androidx.compose.material3.Surface(
                                    onClick = { isGenreMenuExpanded = !isGenreMenuExpanded },
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (selectedGenre != "ALL") Color(0xFF8065D8).copy(alpha = 0.2f) else Color(0xFF171033),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, if (selectedGenre != "ALL") Color(0xFF8065D8) else Color(0xFF514477)),
                                    modifier = Modifier.tvFocus(shape = RoundedCornerShape(16.dp))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Movie,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = selectedGenreText,
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Icon(
                                            imageVector = Icons.Default.ArrowDropDown,
                                            contentDescription = "السهم",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }

                                androidx.compose.material3.DropdownMenu(
                                    expanded = isGenreMenuExpanded,
                                    onDismissRequest = { isGenreMenuExpanded = false },
                                    modifier = Modifier
                                        .background(Color(0xFF211A40))
                                        .heightIn(max = 280.dp)
                                ) {
                                    genreOptions.forEach { (genreKey, genreName) ->
                                        androidx.compose.material3.DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = genreName,
                                                    color = Color.White,
                                                    fontSize = 13.sp,
                                                    fontWeight = if (selectedGenre == genreKey) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            onClick = {
                                                selectedGenre = genreKey
                                                isGenreMenuExpanded = false
                                            },
                                            trailingIcon = {
                                                if (selectedGenre == genreKey) {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = null,
                                                        tint = Color(0xFF8065D8),
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Year Filter Dropdown
                        item {
                            Box {
                                val selectedYearText = if (selectedYear == "ALL") "السنة: الكل" else "السنة: $selectedYear"
                                androidx.compose.material3.Surface(
                                    onClick = { isYearMenuExpanded = !isYearMenuExpanded },
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (selectedYear != "ALL") Color(0xFF8065D8).copy(alpha = 0.2f) else Color(0xFF171033),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, if (selectedYear != "ALL") Color(0xFF8065D8) else Color(0xFF514477)),
                                    modifier = Modifier.tvFocus(shape = RoundedCornerShape(16.dp))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DateRange,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = selectedYearText,
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Icon(
                                            imageVector = Icons.Default.ArrowDropDown,
                                            contentDescription = "السهم",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }

                                androidx.compose.material3.DropdownMenu(
                                    expanded = isYearMenuExpanded,
                                    onDismissRequest = { isYearMenuExpanded = false },
                                    modifier = Modifier
                                        .background(Color(0xFF211A40))
                                        .heightIn(max = 280.dp)
                                ) {
                                    yearOptions.forEach { yearVal ->
                                        val yearLabelText = if (yearVal == "ALL") "الكل (جميع السنوات)" else "عام $yearVal"
                                        androidx.compose.material3.DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = yearLabelText,
                                                    color = Color.White,
                                                    fontSize = 13.sp,
                                                    fontWeight = if (selectedYear == yearVal) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            onClick = {
                                                selectedYear = yearVal
                                                isYearMenuExpanded = false
                                            },
                                            trailingIcon = {
                                                if (selectedYear == yearVal) {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = null,
                                                        tint = Color(0xFF8065D8),
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Reset Filters Button if active
                        if (selectedYear != "ALL" || selectedGenre != "ALL") {
                            item {
                                androidx.compose.material3.Surface(
                                    onClick = {
                                        selectedYear = "ALL"
                                        selectedGenre = "ALL"
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color(0xFF65C8E8).copy(alpha = 0.25f),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF65C8E8)),
                                    modifier = Modifier.tvFocus(shape = RoundedCornerShape(16.dp))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "إعادة ضبط",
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

                // 3. RIGHT: Search Helper Text (WHITE) + Search Icon Button
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(start = 8.dp)
                ) {
                    if (categoryName == "MOVIE") {
                        Text(
                            text = "زر البحث يتوفر على كل الأفلام",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.End
                        )
                    } else if (categoryName == "SERIES") {
                        Text(
                            text = "زر البحث يتوفر على كل المسلسلات",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.End
                        )
                    }

                    IconButton(
                        onClick = { viewModel.setSearchActive(true) },
                        modifier = Modifier
                            .background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(50))
                            .tvFocus(shape = RoundedCornerShape(50))
                            .testTag("search_btn_top")
                    ) {
                        Icon(Icons.Default.Search, contentDescription = "Search", tint = Color.White)
                    }
                }
            }

            val currentSubTab = if (categoryName == "MOVIE") movieTab else seriesTab
            val isBrowsingTmdb = categoryName == "MOVIE" || categoryName == "SERIES"

            // Modern horizontal scrolling row of groups/categories to give 100% width to content (Only in Portrait mode)
            if (categoryName != "FAVORITES" && !isBrowsingTmdb && isPortrait) {
                val sortedGroups = getSortedGroups(groupsList)
                androidx.compose.foundation.lazy.LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item {
                        val isAllSelected = activeGroup == null
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (isAllSelected) Color(0xFF8065D8) else Color(0xFF171033))
                                .tvFocus(shape = RoundedCornerShape(20.dp), unfocusedBorderColor = if (isAllSelected) Color.Transparent else Color(0xFF514477), unfocusedBorderWidth = 1.dp)
                                .clickable { viewModel.selectGroup(null) }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "الكل (جميع الباقات)",
                                color = if (isAllSelected) Color.White else Color.LightGray,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    items(sortedGroups, key = { it }) { groupName ->
                        val isSelected = activeGroup == groupName
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (isSelected) Color(0xFF8065D8) else Color(0xFF171033))
                                .tvFocus(shape = RoundedCornerShape(20.dp), unfocusedBorderColor = if (isSelected) Color.Transparent else Color(0xFF514477), unfocusedBorderWidth = 1.dp)
                                .clickable { viewModel.selectGroup(groupName) }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = groupName,
                                color = if (isSelected) Color.White else Color.LightGray,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Main Columns layout (Left Sidebar if landscape, otherwise fullscreen)
            CompositionLocalProvider(
                LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                        // Left Sidebar (only when not portrait and we need groups list)
                        if (!isPortrait && categoryName != "FAVORITES") {
                            CompositionLocalProvider(
                                LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(260.dp)
                                        .fillMaxHeight()
                                        .background(Color(0xFF171033).copy(alpha = 0.9f), RoundedCornerShape(16.dp))
                                        .border(1.dp, Color(0xFF514477), RoundedCornerShape(16.dp))
                                        .padding(12.dp)
                                ) {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        Text(
                                            text = "باقات القنوات",
                                            color = Color(0xFF8065D8),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(bottom = 12.dp, start = 8.dp, end = 8.dp)
                                        )

                                        val sortedGroupsList = getSortedGroups(groupsList)

                                        LazyColumn(
                                            modifier = Modifier.fillMaxSize(),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            item {
                                                val isAllSelected = activeGroup == null
                                                var isFocused by remember { mutableStateOf(false) }
                                                val active = isFocused || isAllSelected
                                                val bg = if (isFocused) Color(0xFF65C8E8) else if (isAllSelected) Color(0xFF65C8E8).copy(alpha = 0.35f) else Color.Transparent

                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(bg)
                                                        .border(
                                                            1.dp,
                                                            if (isFocused) Color(0xFF8065D8) else if (isAllSelected) Color(0xFF65C8E8) else Color(0xFF514477),
                                                            RoundedCornerShape(12.dp)
                                                        )
                                                        .onFocusChanged { state ->
                                                            isFocused = state.isFocused
                                                        }
                                                        .cinematicParallaxFocus(isFocused, scale = 1.035f, liftDp = 3f)
                                                        .clickable { viewModel.selectGroup(null) }
                                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "الكل (جميع الباقات)",
                                                        color = if (active) Color.White else Color.LightGray,
                                                        fontSize = 13.sp,
                                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Icon(
                                                        imageVector = Icons.Default.KeyboardArrowLeft,
                                                        contentDescription = null,
                                                        tint = if (active) Color.White else Color.Gray,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }

                                            items(sortedGroupsList, key = { it }) { groupName ->
                                                val isSelected = activeGroup == groupName
                                                var isFocused by remember { mutableStateOf(false) }
                                                val active = isFocused || isSelected
                                                val bg = if (isFocused) Color(0xFF65C8E8) else if (isSelected) Color(0xFF65C8E8).copy(alpha = 0.35f) else Color.Transparent

                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(bg)
                                                        .border(
                                                            1.dp,
                                                            if (isFocused) Color(0xFF8065D8) else if (isSelected) Color(0xFF65C8E8) else Color(0xFF514477),
                                                            RoundedCornerShape(12.dp)
                                                        )
                                                        .onFocusChanged { state ->
                                                            isFocused = state.isFocused
                                                        }
                                                        .cinematicParallaxFocus(isFocused, scale = 1.035f, liftDp = 3f)
                                                        .clickable { viewModel.selectGroup(groupName) }
                                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = groupName,
                                                        color = if (active) Color.White else Color.LightGray,
                                                        fontSize = 13.sp,
                                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Icon(
                                                        imageVector = Icons.Default.KeyboardArrowLeft,
                                                        contentDescription = null,
                                                        tint = if (active) Color.White else Color.Gray,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Channels Grid View (will be on the right in Ltr Row)
                        CompositionLocalProvider(
                            LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        color = Color(0xFF8065D8),
                                        modifier = Modifier.align(Alignment.Center)
                                    )
                                } else if (itemsList.isEmpty()) {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.Center,
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(Icons.Default.Tv, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(64.dp))
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = if (categoryName == "FAVORITES") "لا يوجد قنوات في المفضلة بعد.\nاضغط على رمز النجمة لحفظ قنواتك!" else "لا يوجد قنوات متوفرة في هذه الباقة.",
                                            color = Color.Gray,
                                            fontSize = 14.sp,
                                            textAlign = TextAlign.Center,
                                            lineHeight = 20.sp
                                        )
                                    }
                                } else {
                                    LazyVerticalGrid(
                                        columns = GridCells.Adaptive(if (isPortrait) 100.dp else 170.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(itemsList, key = { it.id }) { streamItem ->
                                            ChannelGridCard(
                                                item = streamItem,
                                                onPlay = { viewModel.setNowPlaying(streamItem) },
                                                onToggleFav = { viewModel.toggleFavorite(streamItem) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } // ends Column
        
        // FULL SCREEN SEARCH OVERLAY
        AnimatedVisibility(
            isSearchActive,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            LaunchedEffect(isSearchActive) {
                if (isSearchActive) {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0E0728).copy(alpha = 0.98f))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .clickable { /* Block exit click */ }
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    val contextHeader = when (categoryName) {
                        "LIVE" -> if (currentLang == "ar") "البحث المباشر" else "Live Search"
                        "FAVORITES" -> if (currentLang == "ar") "بحث المفضلة" else "Favorites Search"
                        else -> if (currentLang == "ar") "البحث الشامل" else "Quick Search"
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = contextHeader,
                            color = Color(0xFFB8B1D0),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(end = 8.dp)
                        )

                        Spacer(modifier = Modifier.weight(1f))

                        IconButton(
                            onClick = {
                                viewModel.setSearchActive(false)
                                searchTempQuery = ""
                            },
                            modifier = Modifier
                                .size(36.dp)
                                .background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(50))
                                .tvFocus(shape = RoundedCornerShape(50))
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }

                    val activeLocalSearchResults = remember(itemsList, categoryName, searchTempQuery) {
                        if (searchTempQuery.isBlank()) emptyList()
                        else itemsList.filter { it.title.contains(searchTempQuery, ignoreCase = true) }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // LEFT SIDE: FIXED ON-SCREEN VIRTUAL KEYBOARD WITH TEXT DISPLAY
                        OnScreenVirtualKeyboard(
                            modifier = Modifier.align(Alignment.Top),
                            queryText = searchTempQuery,
                            onKeyClick = { key ->
                                searchTempQuery += key
                                viewModel.updateSearchQuery(searchTempQuery)
                            },
                            onBackspace = {
                                if (searchTempQuery.isNotEmpty()) {
                                    searchTempQuery = searchTempQuery.dropLast(1)
                                    viewModel.updateSearchQuery(searchTempQuery)
                                }
                            },
                            onClear = {
                                searchTempQuery = ""
                                viewModel.updateSearchQuery("")
                            },
                            onSpace = {
                                searchTempQuery += " "
                                viewModel.updateSearchQuery(searchTempQuery)
                            }
                        )

                        // RIGHT SIDE: SEARCH RESULTS / CLEAN BLANK PAGE
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF0E0728))
                                .border(1.dp, Color(0xFF514477), RoundedCornerShape(12.dp))
                                .padding(8.dp)
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                if (searchTempQuery.isEmpty()) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (currentLang == "ar") "صفحة البحث فارغة\nانقر الأحرف من لوحة مفاتيح الشاشة للبحث المباشر"
                                                   else "Search page is empty\nSelect letters on the on-screen keyboard to search",
                                            color = Color.Gray.copy(alpha = 0.7f),
                                            fontSize = 13.sp,
                                            textAlign = TextAlign.Center,
                                            lineHeight = 22.sp
                                        )
                                    }
                                } else if (activeLocalSearchResults.isEmpty()) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (currentLang == "ar") "لم يعثر على نتائج لـ \"$searchTempQuery\""
                                                   else "No results found for \"$searchTempQuery\"",
                                            color = Color.Red.copy(alpha = 0.8f),
                                            fontSize = 13.sp,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                } else {
                                    LazyVerticalGrid(
                                        columns = GridCells.Adaptive(if (isPortrait) 85.dp else 105.dp),
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(activeLocalSearchResults, key = { "local_${it.id}" }) { streamItem ->
                                            ChannelGridCard(
                                                item = streamItem,
                                                onPlay = { 
                                                    viewModel.setNowPlaying(streamItem)
                                                    viewModel.setSearchActive(false)
                                                },
                                                onToggleFav = { viewModel.toggleFavorite(streamItem) }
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
    }
}

@Composable
fun ChannelGridCard(
    item: PlaylistItem,
    onPlay: () -> Unit,
    onToggleFav: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
            .tvFocus(shape = RoundedCornerShape(8.dp))
            .clip(RoundedCornerShape(8.dp))
            .onFocusChanged { isFocused = it.isFocused }
            .cinematicParallaxFocus(isFocused, scale = 1.065f, liftDp = 5f)
            .clickable(onClick = onPlay),
        colors = CardDefaults.cardColors(
            containerColor = if (isFocused) Color(0xFF65C8E8) else Color(0xFF171033).copy(alpha = 0.8f)
        )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Section (Logo + Favorite)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1.0f)
                    .background(if (isFocused) Color.Transparent else Color(0xFF211A40))
            ) {
                if (item.logoUrl.isNotEmpty() && item.logoUrl.startsWith("http")) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AsyncImage(
                            model = item.logoUrl,
                            contentDescription = "Logo",
                            contentScale = if (item.category == "LIVE") ContentScale.Fit else ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(if (item.category == "LIVE") 10.dp else 0.dp)
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                if (isFocused) {
                                    Brush.verticalGradient(colors = listOf(Color.Transparent, Color.Transparent))
                                } else {
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color(0xFF514477),
                                            Color(0xFF29204D)
                                        )
                                    )
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Icon(
                                imageVector = when (item.category) {
                                    "MOVIE" -> Icons.Default.Movie
                                    "SERIES" -> Icons.Default.PlayArrow
                                    else -> Icons.Default.Tv
                                },
                                contentDescription = null,
                                tint = if (isFocused) Color.White else Color(0xFF8065D8),
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (item.title.isNotEmpty()) item.title.take(1) else "TV",
                                color = Color.White.copy(alpha = 0.5f),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Favorite badge tag button (Removed tvFocus for silky smooth D-pad scrolling)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.6f))
                        .clickable { onToggleFav() }
                        .padding(4.dp)
                ) {
                    Icon(
                        imageVector = if (item.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Fav Status",
                        tint = if (item.isFavorite) Color.Red else Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Bottom Section (Information Name)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (isFocused) Color.Transparent else Color(0xFF171033))
                    .padding(8.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = item.title,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.groupName,
                    color = if (isFocused) Color.LightGray else Color.Gray,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

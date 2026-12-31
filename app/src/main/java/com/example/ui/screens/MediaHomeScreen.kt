@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.example.ui.screens

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Star
import com.example.ui.components.OnScreenVirtualKeyboard
import com.example.ui.theme.tvFocus
import com.example.ui.components.cinematicParallaxFocus
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import com.example.data.AddonChannelLoadState
import com.example.data.LiveAddonSection
import com.example.data.MediaModel
import com.example.data.PlaylistItem

private val DarkBackgroundColor = Color(0xFF0E0728)
private val MediaAccent = Color(0xFF8065D8)

@Composable
fun MediaHomeScreen(
    initialCategory: String = "ALL",
    onMediaClick: (MediaModel) -> Unit = {},
    onPlayMedia: (MediaModel) -> Unit = {},
    onSearchClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onBackClick: (() -> Unit)? = null,
    addonSections: List<LiveAddonSection> = emptyList(),
    pluginItems: List<MediaModel> = emptyList(),
    onRefreshAddons: (() -> Unit)? = null,
    onRetryAddon: ((String) -> Unit)? = null,
    onPlayAddonItem: ((PlaylistItem) -> Unit)? = null
) {
    var isLoading by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var canLoadMore by remember { mutableStateOf(false) }
    var currentPage by remember { mutableIntStateOf(1) }
    var mediaList by remember { mutableStateOf<List<MediaModel>>(emptyList()) }
    var myListIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    // Live plugin-catalog search states
    var isSearchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<MediaModel>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    val completePluginCatalog = remember(pluginItems, addonSections) {
        val extractedItems = addonSections.flatMap { section ->
            (section.state as? AddonChannelLoadState.Loaded)?.items.orEmpty().map { item ->
                MediaModel(
                    id = "cs3:${section.addon.id}:${item.id}",
                    title = item.title,
                    posterUrl = item.logoUrl,
                    backdropUrl = item.logoUrl,
                    overview = item.groupName,
                    streamVideoUrl = item.url,
                    type = if (item.category.equals("SERIES", ignoreCase = true)) "series" else "movie",
                    rating = 0.0,
                    releaseDate = "",
                    tmdbId = 0
                )
            }
        }
        (pluginItems + extractedItems).distinctBy { it.streamVideoUrl.ifBlank { it.title.trim().lowercase() } }
    }

    // Loaded server-approved addon items are part of the complete Movies/Series catalog.
    // Keep only loading/error/pending cards separate so content is not duplicated.
    val pendingAddonSections = remember(addonSections) {
        addonSections.filter { section ->
            val loaded = section.state as? AddonChannelLoadState.Loaded
            loaded == null || loaded.items.isEmpty()
        }
    }

    LaunchedEffect(searchQuery, completePluginCatalog) {
        if (searchQuery.isBlank()) {
            searchResults = emptyList()
            isSearching = false
        } else {
            isSearching = true
            searchResults = completePluginCatalog.filter {
                it.title.contains(searchQuery.trim(), ignoreCase = true) ||
                    it.overview.contains(searchQuery.trim(), ignoreCase = true)
            }
            isSearching = false
        }
    }

    val isMovieCategory = remember(initialCategory) {
        initialCategory.uppercase() == "MOVIE" || initialCategory.uppercase() == "MOVIES"
    }

    val isSeriesCategory = remember(initialCategory) {
        initialCategory.uppercase() == "SERIES" || initialCategory.uppercase() == "TV"
    }

    val listState = rememberLazyListState()

    // Drive Movies & Series from the full approved catalog returned by enabled plugins.
    // This includes server-extracted addon items as well as locally loaded CS3 items.
    LaunchedEffect(initialCategory, completePluginCatalog) {
        mediaList = completePluginCatalog
        isLoading = false
        currentPage = 1
        canLoadMore = false
    }

    suspend fun loadNextPage() {
        // Real pagination is handled inside MultiPluginManager (no fake Part N generator).
        isLoadingMore = false
    }

    // Scroll state trigger
    LaunchedEffect(listState) {
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val totalCount = layoutInfo.totalItemsCount
            val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalCount > 0 && lastVisibleIndex >= totalCount - 4
        }.collect { nearEnd ->
            if (nearEnd) {
                loadNextPage()
            }
        }
    }

    val heroItem = remember(mediaList) {
        mediaList.firstOrNull()
    }

    val headerTitle = remember(isMovieCategory, isSeriesCategory) {
        when {
            isMovieCategory -> "64TV • الأفلام"
            isSeriesCategory -> "64TV • المسلسلات"
            else -> "64TV • أفلام / مسلسلات"
        }
    }

    val topRatedList = remember(mediaList) {
        mediaList.sortedByDescending { it.rating }.take(18)
    }

    val recentList = remember(mediaList) {
        mediaList.sortedByDescending { it.releaseDate }.take(18)
    }

    val gridRows = remember(mediaList) {
        mediaList.chunked(6)
    }

    BackHandler(enabled = isSearchActive || onBackClick != null) {
        if (isSearchActive) {
            isSearchActive = false
        } else {
            onBackClick?.invoke()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackgroundColor)
    ) {
        if (isLoading) {
            MediaHomeShimmerLoading()
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize()
            ) {
                // 1. Hero Banner Widget (~55% height)
                heroItem?.let { hero ->
                    item(key = "hero_banner") {
                        HeroBannerWidget(
                            media = hero,
                            isInMyList = myListIds.contains(hero.id),
                            onPlayClick = { onMediaClick(hero) },
                            onMyListClick = {
                                myListIds = if (myListIds.contains(hero.id)) {
                                    myListIds - hero.id
                                } else {
                                    myListIds + hero.id
                                }
                            }
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }

                // 1b. Keep loading/error/pending addon cards visible; loaded content is in the unified catalog below.


                // 2. Horizontal Carousels per Section
                if (mediaList.isNotEmpty()) {
                    if (isMovieCategory) {
                        item(key = "carousel_movies_popular") {
                            CategoryRowWidget(
                                title = "🎬 أفلام سينمائية شائعة",
                                items = mediaList.take(18),
                                onItemClick = { item -> onMediaClick(item) }
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                        }
                        item(key = "carousel_movies_top") {
                            CategoryRowWidget(
                                title = "⭐ الأعلى تقييماً",
                                items = topRatedList,
                                onItemClick = { item -> onMediaClick(item) }
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                        }
                        item(key = "carousel_movies_recent") {
                            CategoryRowWidget(
                                title = "🍿 أحدث الإصدارات السينمائية",
                                items = recentList,
                                onItemClick = { item -> onMediaClick(item) }
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                        }
                    } else if (isSeriesCategory) {
                        item(key = "carousel_series_popular") {
                            CategoryRowWidget(
                                title = "📺 مسلسلات حصرية ممتازة",
                                items = mediaList.take(18),
                                onItemClick = { item -> onMediaClick(item) }
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                        }
                        item(key = "carousel_series_top") {
                            CategoryRowWidget(
                                title = "⭐ أعلى المسلسلات تقييماً",
                                items = topRatedList,
                                onItemClick = { item -> onMediaClick(item) }
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                        }
                        item(key = "carousel_series_recent") {
                            CategoryRowWidget(
                                title = "🔥 أحدث مواسم المسلسلات",
                                items = recentList,
                                onItemClick = { item -> onMediaClick(item) }
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                        }
                    } else {
                        item(key = "carousel_all_popular") {
                            CategoryRowWidget(
                                title = "🔥 الأكثر رواجاً هذا الأسبوع",
                                items = mediaList.take(18),
                                onItemClick = { item -> onMediaClick(item) }
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                        }
                        item(key = "carousel_all_top") {
                            CategoryRowWidget(
                                title = "⭐ أعلى التقييمات 🌟",
                                items = topRatedList,
                                onItemClick = { item -> onMediaClick(item) }
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                        }
                    }

                    // 3. Complete grid of all approved plugin catalog items
                    item(key = "grid_header_title") {
                        Text(
                            text = if (isMovieCategory) "🎬 جميع الأفلام" else if (isSeriesCategory) "📺 جميع المسلسلات" else "🎥 جميع الأعمال السينمائية",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }

                    // Render grid items lazily in rows of 6
                    itemsIndexed(gridRows, key = { index, _ -> "grid_row_$index" }) { rowIndex, row ->
                        if (rowIndex >= gridRows.size - 3) {
                            LaunchedEffect(rowIndex, gridRows.size, currentPage) {
                                loadNextPage()
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (item in row) {
                                Box(
                                    modifier = Modifier.weight(1f)
                                ) {
                                    MovieCardItem(
                                        media = item,
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = { onMediaClick(item) }
                                    )
                                }
                            }
                            repeat(6 - row.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }

                } else {
                    item(key = "empty_media_notice") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(360.dp)
                                .padding(horizontal = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Extension,
                                    contentDescription = null,
                                    tint = Color(0xFF8065D8),
                                    modifier = Modifier.size(52.dp)
                                )
                                Text(
                                    text = if (isMovieCategory) "لا توجد أفلام متاحة حالياً" else if (isSeriesCategory) "لا توجد مسلسلات أو أنمي متاح حالياً" else "لا يوجد محتوى متاح حالياً",
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "المحتوى سيظهر هنا عند توفره.",
                                    color = Color(0xFFB8B1D0),
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                // Loading indicator or end-of-list trigger for seamless pagination
                if (isLoadingMore) {
                    item(key = "pagination_loading") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = MediaAccent,
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.5.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "جاري تحميل المزيد...",
                                color = Color.LightGray,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                } else {
                    item(key = "end_of_list_trigger") {
                        LaunchedEffect(mediaList.size, currentPage) {
                            loadNextPage()
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(48.dp))
                }
            }
        }

        // Clean Transparent App Bar (No category tab buttons)
        TransparentAppBar(
            title = headerTitle,
            scrollOffset = listState.firstVisibleItemScrollOffset + (listState.firstVisibleItemIndex * 300),
            onSearchClick = { isSearchActive = true },
            onRefreshAddons = onRefreshAddons,
            onProfileClick = onProfileClick,
            onBackClick = onBackClick
        )

        // Live plugin-catalog search overlay
        if (isSearchActive) {
            val categoryFilter = when {
                isMovieCategory -> "MOVIE"
                isSeriesCategory -> "SERIES"
                else -> "ALL"
            }
            TmdbSearchOverlay(
                categoryFilter = categoryFilter,
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                searchResults = searchResults,
                allCatalog = completePluginCatalog,
                isSearching = isSearching,
                onItemClick = { item ->
                    isSearchActive = false
                    searchQuery = ""
                    onMediaClick(item)
                },
                onClose = {
                    isSearchActive = false
                    searchQuery = ""
                }
            )
        }
    }
}

@Composable
fun TmdbSearchOverlay(
    categoryFilter: String = "ALL",
    query: String,
    onQueryChange: (String) -> Unit,
    searchResults: List<MediaModel>,
    allCatalog: List<MediaModel>,
    isSearching: Boolean,
    onItemClick: (MediaModel) -> Unit,
    onClose: () -> Unit
) {
    var isArabicKb by remember { mutableStateOf(false) }

    val overlayTitle = remember(categoryFilter) {
        when (categoryFilter) {
            "MOVIE" -> "64TV • البحث في قسم الأفلام 🎬"
            "SERIES" -> "64TV • البحث في قسم المسلسلات 📺"
            else -> "64TV • البحث في المكتبة 🎥"
        }
    }

    val activeList = remember(query, searchResults, allCatalog, categoryFilter) {
        val baseList = if (query.isNotBlank()) {
            if (searchResults.isNotEmpty()) searchResults else allCatalog.filter {
                it.title.contains(query, ignoreCase = true) || it.overview.contains(query, ignoreCase = true)
            }
        } else {
            allCatalog
        }

        when (categoryFilter) {
            "MOVIE" -> baseList.filter { it.type.equals("movie", ignoreCase = true) }
            "SERIES" -> baseList.filter { !it.type.equals("movie", ignoreCase = true) }
            else -> baseList
        }
    }

    val emptyHintText = remember(categoryFilter, query) {
        when (categoryFilter) {
            "MOVIE" -> if (query.isBlank()) "ابدأ الكتابة للبحث في قسم الأفلام..." else "لم نجد أفلام تطابق \"$query\""
            "SERIES" -> if (query.isBlank()) "ابدأ الكتابة للبحث في قسم المسلسلات..." else "لم نجد مسلسلات تطابق \"$query\""
            else -> if (query.isBlank()) "ابدأ الكتابة للبحث في المكتبة..." else "لم نجد نتائج تطابق \"$query\""
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0A))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(12.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = MediaAccent,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = overlayTitle,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(36.dp)
                        .background(Color(0xFF171033), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "إغلاق",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Main 2-Column Split: Right Panel (Keyboard) + Left Panel (Grid & Filters)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // LEFT PANEL: Poster Grid (Pure Black Background)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0E0728))
                        .padding(12.dp)
                ) {
                    if (activeList.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = emptyHintText,
                                color = Color.Gray,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        val gridRows = remember(activeList) { activeList.chunked(6) }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (row in gridRows) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    for (item in row) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            MovieCardItem(
                                                media = item,
                                                modifier = Modifier.fillMaxWidth(),
                                                onClick = { onItemClick(item) }
                                            )
                                        }
                                    }
                                    repeat(6 - row.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }

                // RIGHT PANEL: TV On-Screen Keyboard (Seamless Pure Background)
                Column(
                    modifier = Modifier
                        .width(320.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0E0728))
                        .padding(10.dp)
                ) {
                    // Realtime Query Display Input Field at Top
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1A1A1A))
                            .border(1.dp, Color(0xFF514477), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (query.isBlank()) "ابحث عن عنوان..." else "$query |",
                                color = if (query.isBlank()) Color.Gray else Color(0xFF75D5F2),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSearching) {
                                CircularProgressIndicator(
                                    color = MediaAccent,
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // TV Grid On-Screen Keyboard
                    TvKeyboardGrid(
                        isArabic = isArabicKb,
                        onKeyClick = { key -> onQueryChange(query + key) },
                        onBackspace = { if (query.isNotEmpty()) onQueryChange(query.dropLast(1)) },
                        onClear = { onQueryChange("") },
                        onSpace = { onQueryChange("$query ") },
                        onToggleLang = { isArabicKb = !isArabicKb },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun TvKeyboardGrid(
    isArabic: Boolean,
    onKeyClick: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onSpace: () -> Unit,
    onToggleLang: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isNumbersMode by remember { mutableStateOf(false) }

    // Arabic Letters (28 letters in 5 rows)
    val arabicRow1 = listOf("أ", "ب", "ت", "ث", "ج", "ح")
    val arabicRow2 = listOf("خ", "د", "ذ", "ر", "ز", "س")
    val arabicRow3 = listOf("ش", "ص", "ض", "ط", "ظ", "ع")
    val arabicRow4 = listOf("غ", "ف", "ق", "ك", "ل", "م")
    val arabicRow5 = listOf("ن", "هـ", "و", "ي", "ة", "ء")

    // English Letters (26 letters in 5 rows)
    val englishRow1 = listOf("A", "B", "C", "D", "E", "F")
    val englishRow2 = listOf("G", "H", "I", "J", "K", "L")
    val englishRow3 = listOf("M", "N", "O", "P", "Q", "R")
    val englishRow4 = listOf("S", "T", "U", "V", "W", "X")
    val englishRow5 = listOf("Y", "Z", ".", "-", "_", "@")

    // Numbers & Symbols Layout
    val numbersRow1 = listOf("1", "2", "3", "4", "5")
    val numbersRow2 = listOf("6", "7", "8", "9", "0")
    val numbersRow3 = listOf("+", "-", "*", "/", "=")
    val numbersRow4 = listOf("#", "$", "%", "&", "!")
    val numbersRow5 = listOf("?", "(", ")", ":", ";")

    val activeRows = remember(isNumbersMode, isArabic) {
        if (isNumbersMode) {
            listOf(numbersRow1, numbersRow2, numbersRow3, numbersRow4, numbersRow5)
        } else if (isArabic) {
            listOf(arabicRow1, arabicRow2, arabicRow3, arabicRow4, arabicRow5)
        } else {
            listOf(englishRow1, englishRow2, englishRow3, englishRow4, englishRow5)
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Keyboard Rows (5 Rows of Keys)
        activeRows.forEach { rowKeys ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                rowKeys.forEach { char ->
                    TvKeyButton(
                        text = char,
                        modifier = Modifier
                            .weight(1f)
                            .height(32.dp),
                        onClick = { onKeyClick(char) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        // Spacebar Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Mode Toggle (123 vs Letters)
            TvKeyButton(
                text = if (isNumbersMode) (if (isArabic) "أ ب ت" else "ABC") else "123",
                modifier = Modifier
                    .weight(0.9f)
                    .height(34.dp),
                onClick = { isNumbersMode = !isNumbersMode },
                bgColor = Color(0xFF171033)
            )

            // Spacebar
            TvKeyButton(
                text = "مسافة  ␣",
                modifier = Modifier
                    .weight(2.1f)
                    .height(34.dp),
                onClick = onSpace,
                bgColor = Color(0xFF171033)
            )
        }

        // Bottom Control Actions: Language Switch | Backspace | Clear
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Language Toggle
            TvKeyButton(
                text = if (isArabic) "English" else "عربي",
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp),
                onClick = {
                    onToggleLang()
                    isNumbersMode = false
                },
                bgColor = MediaAccent
            )

            // Backspace
            TvKeyButton(
                text = "حذف ⌫",
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp),
                onClick = onBackspace,
                bgColor = Color(0xFF171033)
            )

            // Clear All
            TvKeyButton(
                text = "مسح 🗑️",
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp),
                onClick = onClear,
                bgColor = Color(0xFF171033)
            )
        }
    }
}

@Composable
private fun TvKeyButton(
    text: String,
    modifier: Modifier = Modifier,
    bgColor: Color = Color.Transparent,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    val currentBg = if (isFocused) MediaAccent else bgColor
    val currentBorderWidth = if (isFocused) 2.dp else if (bgColor != Color.Transparent) 0.5.dp else 0.dp
    val currentBorderColor = if (isFocused) Color(0xFF75D5F2) else if (bgColor != Color.Transparent) Color(0xFF514477) else Color.Transparent

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(currentBg)
            .border(
                width = currentBorderWidth,
                color = currentBorderColor,
                shape = RoundedCornerShape(6.dp)
            )
            .clickable(interactionSource = interactionSource, indication = null) {
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (isFocused) Color.White else (if (bgColor == Color.Transparent) Color(0xFFF5F2FF) else Color.White),
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun TransparentAppBar(
    title: String,
    scrollOffset: Int,
    onSearchClick: () -> Unit,
    onRefreshAddons: (() -> Unit)? = null,
    onProfileClick: () -> Unit,
    onBackClick: (() -> Unit)? = null
) {
    val alpha = (scrollOffset / 300f).coerceIn(0f, 0.95f)
    val appBarBackground = DarkBackgroundColor.copy(alpha = alpha)

    Surface(
        color = appBarBackground,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { onBackClick?.invoke() },
                modifier = Modifier
                    .size(42.dp)
                    .tvFocus(
                        shape = CircleShape,
                        scaleFactor = 1.12f,
                        focusedBorderColor = Color(0xFF75D5F2),
                        focusedBorderWidth = 2.dp
                    )
            ) {
                Icon(
                    imageVector = Icons.Default.ArrowBack,
                    contentDescription = "رجوع",
                    tint = Color(0xFF75D5F2)
                )
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    color = MediaAccent,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp
                )

            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onRefreshAddons != null) {
                    IconButton(
                        onClick = onRefreshAddons,
                        modifier = Modifier
                            .testTag("media_home_refresh_addons_button")
                            .tvFocus(
                                shape = CircleShape,
                                scaleFactor = 1.15f,
                                focusedBorderColor = Color(0xFF75D5F2),
                                focusedBorderWidth = 2.5.dp
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "تحديث المحتوى",
                            tint = Color.White
                        )
                    }
                }

                IconButton(
                    onClick = onSearchClick,
                    modifier = Modifier.tvFocus(
                        shape = CircleShape,
                        scaleFactor = 1.15f,
                        focusedBorderColor = Color(0xFF75D5F2),
                        focusedBorderWidth = 2.5.dp
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "بحث",
                        tint = Color.White
                    )
                }

                IconButton(
                    onClick = onProfileClick,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.DarkGray)
                        .tvFocus(
                            shape = CircleShape,
                            scaleFactor = 1.15f,
                            focusedBorderColor = Color(0xFF75D5F2),
                            focusedBorderWidth = 2.5.dp
                        )
                ) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = "الملف الشخصي",
                        tint = Color.White
                    )
                }
            }
        }
    }
}

@Composable
fun HeroBannerWidget(
    media: MediaModel,
    isInMyList: Boolean,
    onPlayClick: () -> Unit,
    onMyListClick: () -> Unit
) {
    val configuration = LocalConfiguration.current
    val heroHeight = (configuration.screenHeightDp * 0.55f).dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heroHeight)
    ) {
        SubcomposeAsyncImage(
            model = if (media.backdropUrl.isNotBlank()) media.backdropUrl else media.posterUrl,
            contentDescription = media.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            error = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF171033)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Movie,
                        contentDescription = null,
                        tint = Color.Gray,
                        modifier = Modifier.size(48.dp)
                    )
                }
            }
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.85f),
                            Color.Transparent
                        )
                    )
                )
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Transparent,
                            0.35f to Color.Transparent,
                            0.75f to DarkBackgroundColor.copy(alpha = 0.85f),
                            1.0f to DarkBackgroundColor
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                color = MediaAccent,
                shape = RoundedCornerShape(4.dp)
            ) {
                Text(
                    text = if (media.type == "series") "مسلسل حصري" else "فيلم سينمائي",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }

            Text(
                text = media.title,
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (media.overview.isNotBlank()) {
                Text(
                    text = media.overview,
                    color = Color.LightGray,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onPlayClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                    modifier = Modifier.tvFocus(
                        shape = RoundedCornerShape(8.dp),
                        scaleFactor = 1.10f,
                        focusedBorderColor = Color(0xFF75D5F2),
                        focusedBorderWidth = 3.dp
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "تشغيل",
                        tint = Color.Black,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "تشغيل",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Black
                    )
                }

                OutlinedButton(
                    onClick = onMyListClick,
                    border = BorderStroke(1.5.dp, Color.White),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    modifier = Modifier.tvFocus(
                        shape = RoundedCornerShape(8.dp),
                        scaleFactor = 1.10f,
                        focusedBorderColor = Color(0xFF75D5F2),
                        focusedBorderWidth = 3.dp
                    )
                ) {
                    Icon(
                        imageVector = if (isInMyList) Icons.Default.Check else Icons.Default.Add,
                        contentDescription = "قائمتي",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "قائمتي",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
fun CategoryRowWidget(
    title: String,
    items: List<MediaModel>,
    onItemClick: (MediaModel) -> Unit
) {
    var viewportCenterX by remember { mutableFloatStateOf(0f) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )

        LazyRow(
            modifier = Modifier
                .onGloballyPositioned { viewportCenterX = it.boundsInWindow().center.x }
                .focusGroup(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(items, key = { it.id }) { item ->
                MovieCardItem(media = item, isCarousel = true, carouselCenterX = viewportCenterX, onClick = { onItemClick(item) })
            }
        }
    }
}

@Composable
fun MovieCardItem(
    media: MediaModel,
    modifier: Modifier = Modifier.width(135.dp),
    isCarousel: Boolean = false,
    carouselCenterX: Float = 0f,
    onClick: () -> Unit
) {
    val configuration = LocalConfiguration.current
    val localDensity = androidx.compose.ui.platform.LocalDensity.current
    var carouselProximity by remember(media.id) { mutableFloatStateOf(0f) }
    val interactionSource = remember(media.id) { MutableInteractionSource() }
    val bringIntoViewRequester = remember(media.id) { BringIntoViewRequester() }
    val focusScrollScope = rememberCoroutineScope()
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val cinematicActive = pressed || focused
    val posterScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = (if (isCarousel) 1f + carouselProximity * 0.09f else 1f) + if (cinematicActive) 0.09f else 0f,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 105, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "poster_touch_lift"
    )
    val posterLift by androidx.compose.animation.core.animateFloatAsState(
        targetValue = (if (isCarousel) -7f * carouselProximity else 0f) + if (cinematicActive) -7f else 0f,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 190, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "poster_touch_elevation"
    )
    Column(modifier = modifier) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .onGloballyPositioned { coordinates ->
                    if (isCarousel) {
                        val bounds = coordinates.boundsInWindow()
                        val centerX = bounds.center.x
                        val influenceRadius = (bounds.width * 1.55f).coerceAtLeast(1f)
                        carouselProximity = if (carouselCenterX > 0f) (1f - kotlin.math.abs(centerX - carouselCenterX) / influenceRadius).coerceIn(0f, 1f) else 0f
                    } else {
                        carouselProximity = 0f
                    }
                }
                .graphicsLayer {
                    scaleX = posterScale
                    scaleY = posterScale
                    translationY = posterLift * density
                }
                .zIndex(if (cinematicActive || carouselProximity > 0.05f) 2f else 0f)
                .bringIntoViewRequester(bringIntoViewRequester)
                .onFocusChanged { state ->
                    if (state.isFocused) focusScrollScope.launch { bringIntoViewRequester.bringIntoView() }
                }
                .tvFocus(
                    shape = RoundedCornerShape(10.dp),
                    scaleFactor = 1.045f,
                    focusedBorderColor = Color(0xFF75D5F2),
                    focusedBorderWidth = 2.dp,
                    elevationDp = 6.dp
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true, color = Color.White)
                ) { onClick() },
            shape = RoundedCornerShape(10.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF171033))
        ) {
            Box(Modifier.fillMaxSize().background(Color(0xFF171033))) {
                AsyncImage(
                    model = media.posterUrl,
                    contentDescription = media.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(58.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.94f))))
                )
                Column(
                    Modifier.align(Alignment.BottomStart).padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(media.title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (media.rating > 0.0) Text("★ ${media.rating}", color = Color(0xFF75D5F2), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (media.posterUrl.isNotBlank()) {
            Box(Modifier.fillMaxWidth().height(24.dp).clip(RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp))) {
                AsyncImage(
                    model = media.posterUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().graphicsLayer { scaleY = -1f; alpha = 0.18f }
                )
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF0E0728)))))
            }
        }
    }
}

@Composable
fun MediaHomeShimmerLoading() {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerAnim"
    )

    val shimmerBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF262626),
            Color(0xFF3A3A3A),
            Color(0xFF262626)
        ),
        start = Offset(translateAnim - 200f, translateAnim - 200f),
        end = Offset(translateAnim, translateAnim)
    )

    val configuration = LocalConfiguration.current
    val heroHeight = (configuration.screenHeightDp * 0.55f).dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackgroundColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroHeight)
                .background(shimmerBrush)
        )

        Spacer(modifier = Modifier.height(20.dp))

        ShimmerCategoryRow(shimmerBrush)

        Spacer(modifier = Modifier.height(20.dp))

        ShimmerCategoryRow(shimmerBrush)
    }
}

@Composable
private fun ShimmerCategoryRow(shimmerBrush: Brush) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Box(
            modifier = Modifier
                .width(140.dp)
                .height(20.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(shimmerBrush)
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(4) {
                Box(
                    modifier = Modifier
                        .width(130.dp)
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(shimmerBrush)
                )
            }
        }
    }
}

@Composable
fun AddonMediaSectionRow(
    section: LiveAddonSection,
    onRetryAddon: ((String) -> Unit)?,
    onPlayAddonItem: ((PlaylistItem) -> Unit)?
) {
    val accentGold = Color(0xFF75D5F2)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("addon_section_${section.addon.slug}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Extension,
                contentDescription = null,
                tint = accentGold,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = section.displayTitle,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (section.state is AddonChannelLoadState.Loaded) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = accentGold.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "${section.state.items.size}",
                        color = accentGold,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        when (val state = section.state) {
            is AddonChannelLoadState.Loading -> {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF171033),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        CircularProgressIndicator(
                            color = accentGold,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "جاري تحميل ${section.displayTitle}...",
                            color = Color.LightGray,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            is AddonChannelLoadState.PendingSource -> {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF171033),
                    border = BorderStroke(1.dp, accentGold.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudOff,
                                contentDescription = "بانتظار ربط مصدر الإضافة",
                                tint = accentGold,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "بانتظار ربط مصدر الإضافة",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (state.message.isNotBlank() && state.message != "بانتظار ربط مصدر الإضافة") {
                                    Text(
                                        text = state.message,
                                        color = Color(0xFFB8B1D0),
                                        fontSize = 11.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (onRetryAddon != null) {
                            Spacer(modifier = Modifier.width(12.dp))
                            Button(
                                onClick = { onRetryAddon(section.addon.id) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accentGold,
                                    contentColor = Color(0xFF0E0728)
                                ),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("retry_addon_${section.addon.slug}")
                                    .tvFocus(
                                        shape = RoundedCornerShape(8.dp),
                                        scaleFactor = 1.06f,
                                        focusedBorderColor = Color.White,
                                        focusedBorderWidth = 2.dp
                                    )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "إعادة المحاولة",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            is AddonChannelLoadState.Error -> {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF29204D),
                    border = BorderStroke(1.dp, MediaAccent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = "خطأ",
                                tint = Color(0xFFFCA5A5),
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = state.message.ifBlank { "تعذّر تحميل الإضافة مؤقتاً" },
                                color = Color(0xFFFECACA),
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (onRetryAddon != null) {
                            Spacer(modifier = Modifier.width(12.dp))
                            Button(
                                onClick = { onRetryAddon(section.addon.id) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accentGold,
                                    contentColor = Color(0xFF0E0728)
                                ),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("retry_addon_${section.addon.slug}")
                                    .tvFocus(
                                        shape = RoundedCornerShape(8.dp),
                                        scaleFactor = 1.06f,
                                        focusedBorderColor = Color.White,
                                        focusedBorderWidth = 2.dp
                                    )
                            ) {
                                Text(
                                    text = "إعادة المحاولة",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            is AddonChannelLoadState.Loaded -> {
                if (state.items.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF171033),
                        border = BorderStroke(1.dp, accentGold.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "لا يوجد محتوى متاح في هذا القسم حالياً",
                            color = Color.LightGray,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        )
                    }
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(
                            items = state.items,
                            key = { "${section.addon.id}_${it.id}_${it.url.hashCode()}" }
                        ) { item ->
                            AddonMediaPosterCard(
                                item = item,
                                sectionTitle = section.displayTitle,
                                onClick = { onPlayAddonItem?.invoke(item) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddonMediaPosterCard(
    item: PlaylistItem,
    sectionTitle: String,
    onClick: () -> Unit
) {
    var cardFocused by remember(item.id) { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF171033),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = Modifier
            .width(136.dp)
            .onFocusChanged { cardFocused = it.isFocused }
            .cinematicParallaxFocus(cardFocused, scale = 1.075f, liftDp = 6f)
            .testTag("addon_item_${item.id}")
            .tvFocus(
                shape = RoundedCornerShape(10.dp),
                scaleFactor = 1.06f,
                focusedBorderColor = Color(0xFF75D5F2),
                focusedBorderWidth = 2.5.dp
            )
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .background(Color(0xFF171033)),
                contentAlignment = Alignment.Center
            ) {
                if (item.logoUrl.isNotBlank()) {
                    AsyncImage(
                        model = item.logoUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Movie,
                        contentDescription = item.title,
                        tint = Color.Gray,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = item.title,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.groupName.isNotBlank() && !item.groupName.equals(sectionTitle, true)) {
                    Text(
                        text = item.groupName,
                        color = Color(0xFFB8B1D0),
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}


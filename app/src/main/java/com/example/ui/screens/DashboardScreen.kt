package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.MediaModel
import com.example.data.PlaylistItem
import com.example.ui.AppStrings
import com.example.ui.IPTVViewModel
import com.example.ui.theme.tvFocus
import com.example.ui.theme.CinemaAccent
import com.example.ui.theme.CinemaAccentWarm
import com.example.ui.theme.CinemaBackground
import com.example.ui.theme.CinemaBorder
import com.example.ui.theme.CinemaSurface
import com.example.ui.theme.CinemaText
import com.example.ui.theme.CinemaTextMuted
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val AppBgTop = CinemaSurface
private val AppBgMid = CinemaBackground
private val AppBgDeep = CinemaBackground
private val AppSurface = CinemaSurface
private val AppBorder = CinemaBorder
private val AppTextPrimary = CinemaText
private val AppTextMuted = CinemaTextMuted
private val AppAccentGold = CinemaAccentWarm
private val AppAccentOrange = CinemaAccent

@Composable
fun DashboardScreen(
    viewModel: IPTVViewModel,
    onNavigateToCategory: (String) -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToLogin: () -> Unit,
    onOpenMediaDetails: (MediaModel) -> Unit = {}
) {
    val currentLang by viewModel.language.collectAsState()
    val currentCategory by viewModel.currentCategory.collectAsState()
    val isSearchActive by viewModel.isSearchActive.collectAsState()
    val searchResults by viewModel.pagedAndFilteredItems.collectAsState()
    val allPlaylistItems by viewModel.allPlaylistItems.collectAsState()
    val favoriteItems by viewModel.favoriteItems.collectAsState()
    val liveAddonSections by viewModel.liveAddonSections.collectAsState()
    val pluginSeries by viewModel.pluginSeries.collectAsState()
    val pluginMovies by viewModel.pluginMovies.collectAsState()
    val movieAddonSections by viewModel.movieAddonSections.collectAsState()
    val seriesAddonSections by viewModel.seriesAddonSections.collectAsState()
    val context = LocalContext.current
    val mostWatchedChannels = remember(allPlaylistItems, liveAddonSections, favoriteItems, com.example.data.ChannelVisibilityStore.revision) {
        val cs3Live = liveAddonSections.flatMap { section ->
            (section.state as? com.example.data.AddonChannelLoadState.Loaded)?.items.orEmpty()
        }
        val legacyCs3Room = allPlaylistItems.filter {
            it.category.equals("LIVE", ignoreCase = true) &&
                com.example.plugins.PluginHostController.isPluginRef(it.url)
        }
        val liveOnly = (cs3Live + legacyCs3Room).distinctBy { it.url }
            .filter { com.example.data.ChannelVisibilityStore.isVisible(context, it.title) }
        val favIds = favoriteItems.filter { it.category.equals("LIVE", ignoreCase = true) }.map { it.id }.toSet()
        val withPriority = liveOnly.sortedWith(
            compareByDescending<PlaylistItem> { it.id in favIds }
                .thenByDescending { it.logoUrl.startsWith("http", ignoreCase = true) }
        )
        withPriority.take(20)
    }
    val strings = AppStrings(currentLang)
    val isArabic = currentLang == "ar"
    val isPortrait = LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT

    // Clock & Date state (preserved from existing app)
    var currentTime by remember { mutableStateOf("") }
    var currentDate by remember { mutableStateOf("") }

    LaunchedEffect(currentLang) {
        while (true) {
            val locale = if (isArabic) Locale("ar") else Locale.ENGLISH
            val timeFormat = SimpleDateFormat("hh:mm:ss", Locale.US)
            val amPmFormat = SimpleDateFormat("a", locale)
            val date = Date()
            currentTime = "${timeFormat.format(date)} ${amPmFormat.format(date)}"
            if (isArabic) {
                val cal = Calendar.getInstance()
                cal.time = date
                val dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
                val monthIndex = cal.get(Calendar.MONTH)
                val year = cal.get(Calendar.YEAR)
                val algerianMonths = arrayOf(
                    "جانفي", "فيفري", "مارس", "أفريل", "ماي", "جوان",
                    "جويلية", "أوت", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
                )
                currentDate = "$dayOfMonth ${algerianMonths[monthIndex]} $year"
            } else {
                val dateFormat = SimpleDateFormat("dd MMMM yyyy", locale)
                currentDate = dateFormat.format(date)
            }
            delay(1000)
        }
    }

    // Preload the approved/enabled remote add-on catalogs while Home is visible.
    LaunchedEffect(viewModel) {
        viewModel.loadAddonsForSection("movies", forceRefresh = false)
        viewModel.loadAddonsForSection("series", forceRefresh = false)
    }

    // Merge local CS3 models with extracted Supabase add-on items for the Home hero.
    val addonMovieModels = remember(movieAddonSections) {
        movieAddonSections.flatMap { section ->
            (section.state as? com.example.data.AddonChannelLoadState.Loaded)?.items.orEmpty().map { item ->
                MediaModel(
                    id = "cs3:${section.addon.id}:${item.id}",
                    title = item.title,
                    posterUrl = item.logoUrl,
                    backdropUrl = item.logoUrl,
                    overview = item.groupName,
                    streamVideoUrl = item.url,
                    type = "movie",
                    rating = 0.0,
                    releaseDate = "",
                    tmdbId = 0
                )
            }
        }
    }
    val addonSeriesModels = remember(seriesAddonSections) {
        seriesAddonSections.flatMap { section ->
            (section.state as? com.example.data.AddonChannelLoadState.Loaded)?.items.orEmpty().map { item ->
                MediaModel(
                    id = "cs3:${section.addon.id}:${item.id}",
                    title = item.title,
                    posterUrl = item.logoUrl,
                    backdropUrl = item.logoUrl,
                    overview = item.groupName,
                    streamVideoUrl = item.url,
                    type = "series",
                    rating = 0.0,
                    releaseDate = "",
                    tmdbId = 0
                )
            }
        }
    }
    val displayedMovies = remember(pluginMovies, addonMovieModels) {
        (pluginMovies + addonMovieModels).distinctBy { it.streamVideoUrl.ifBlank { it.title.trim().lowercase() } }
    }
    val displayedSeries = remember(pluginSeries, addonSeriesModels) {
        (pluginSeries + addonSeriesModels).distinctBy { it.streamVideoUrl.ifBlank { it.title.trim().lowercase() } }
    }

    // The home hero rotates through exactly five series; movies are never included.
    val heroItems = remember(displayedSeries) {
        displayedSeries
            .filter { it.backdropUrl.isNotBlank() || it.posterUrl.isNotBlank() }
            .take(5)
            .ifEmpty { displayedSeries.take(5) }
    }
    var heroIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(heroItems) {
        heroIndex = 0
        if (heroItems.size > 1) {
            while (true) {
                delay(6_000)
                heroIndex = (heroIndex + 1) % heroItems.size
            }
        }
    }

    val activeHero = heroItems.getOrNull(heroIndex.coerceIn(0, (heroItems.size - 1).coerceAtLeast(0)))

    var searchTempQuery by remember { mutableStateOf("") }
    var showMenuDrawer by remember { mutableStateOf(false) }
    var showMatchesOverlay by remember { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val homeListState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    BackHandler(enabled = showMenuDrawer) {
        showMenuDrawer = false
    }

    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(AppBgTop, AppBgMid, AppBgDeep)
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush)
            .testTag("dashboard_root")
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            if (!isPortrait) {
                HomeSideNavigationRail(
                    isArabic = isArabic,
                    currentCategory = "HOME",
                    onSearchClick = { viewModel.setSearchActive(true) },
                    onHomeClick = { scope.launch { homeListState.animateScrollToItem(0) } },
                    onLiveClick = { onNavigateToCategory("LIVE") },
                    onMoviesClick = { onNavigateToCategory("MOVIE") },
                    onSeriesClick = { onNavigateToCategory("SERIES") },
                    onFavoritesClick = { onNavigateToCategory("FAVORITES") },
                    onQuranClick = { showMatchesOverlay = true }
                )
            }
            Column(modifier = Modifier.fillMaxSize().weight(1f)) {
            // Scrollable Hero + Horizontal Poster Carousels
            LazyColumn(
                state = homeListState,
                userScrollEnabled = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                // 1. FULL-BLEED HERO BANNER WITH OVERLAY TOP BAR
                item(key = "hero_section") {
                    val heroHeight = if (isPortrait) 440.dp else 500.dp
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(heroHeight)
                    ) {
                        // Backdrop image with crossfade
                        Crossfade(
                            targetState = activeHero,
                            animationSpec = tween(durationMillis = 600),
                            label = "hero_crossfade",
                            modifier = Modifier.fillMaxSize()
                        ) { featured ->
                            val imageUrl = featured?.let {
                                it.backdropUrl.ifBlank { it.posterUrl }
                            }.orEmpty()
                            if (imageUrl.isNotBlank()) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(imageUrl)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = featured?.title ?: "Featured",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.radialGradient(
                                                colors = listOf(AppBgTop, AppBgMid, AppBgDeep),
                                                radius = 1200f
                                            )
                                        )
                                )
                            }
                        }

                        // Subtle top scrim for logo, clock, and icons legibility
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                                .align(Alignment.TopCenter)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            AppBgDeep.copy(alpha = 0.78f),
                                            AppBgDeep.copy(alpha = 0.3f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )

                        // Bottom gradient seamlessly blending hero into app background
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(250.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            AppBgMid.copy(alpha = 0.68f),
                                            AppBgMid.copy(alpha = 0.94f),
                                            AppBgMid
                                        )
                                    )
                                )
                        )

                        // TOP BAR OVERLAY: Logo + Clock (Left), Search + Menu (Right)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Left: App Logo Emblem + Live Clock/Date
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .border(
                                            width = 1.8.dp,
                                            brush = Brush.sweepGradient(
                                                listOf(AppAccentGold, AppAccentOrange, AppAccentGold)
                                            ),
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(
                                        painter = painterResource(id = com.example.R.drawable.img_app_icon_clean_1781088825402),
                                        contentDescription = "App Logo",
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                                Column {
                                    Text(
                                        text = currentTime,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AppTextPrimary
                                    )
                                    Text(
                                        text = currentDate,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = AppTextMuted
                                    )
                                }
                            }

                            // Right: Search + Menu Icons (exact screenshot arrangement)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                IconButton(
                                    onClick = { viewModel.setSearchActive(true) },
                                    modifier = Modifier
                                        .tvFocus(shape = CircleShape, scaleOnFocus = true)
                                        .testTag("search_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = strings.search_btn,
                                        tint = AppTextPrimary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { showMenuDrawer = true },
                                    modifier = Modifier
                                        .tvFocus(shape = CircleShape, scaleOnFocus = true)
                                        .testTag("menu_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Menu,
                                        contentDescription = if (isArabic) "القائمة" else "Menu",
                                        tint = AppTextPrimary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                        }

                        // CINEMATIC HERO DETAILS: left aligned like the approved OTT mockup.
                        Column(
                            modifier = Modifier
                                .widthIn(max = 560.dp)
                                .fillMaxWidth()
                                .align(Alignment.CenterStart)
                                .padding(start = 28.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Text(
                                text = activeHero?.title ?: "64 TV",
                                color = AppTextPrimary,
                                fontSize = if (isPortrait) 26.sp else 28.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(
                                    shadow = Shadow(
                                        color = Color.Black.copy(alpha = 0.7f),
                                        offset = Offset(0f, 2f),
                                        blurRadius = 8f
                                    )
                                )
                            )

                            val yearText = activeHero?.releaseDate?.take(4).orEmpty()
                            val ratingVal = activeHero?.rating ?: 0.0
                            if (yearText.isNotBlank() || ratingVal > 0.0) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (yearText.isNotBlank()) {
                                        Text(
                                            text = yearText,
                                            color = AppTextMuted,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    if (ratingVal > 0.0) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Star,
                                                contentDescription = null,
                                                tint = AppAccentGold,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = String.format(Locale.US, "%.1f", ratingVal),
                                                color = AppAccentGold,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Two side-by-side translucent glass buttons matching screenshot
                            Row(
                                modifier = Modifier
                                    .widthIn(max = 360.dp)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                HeroActionButton(
                                    icon = Icons.Default.PlayArrow,
                                    label = if (isArabic) "مشاهدة الآن" else "Watch Now",
                                    accentBorder = AppAccentGold.copy(alpha = 0.7f),
                                    iconTint = AppAccentGold,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("hero_watch_btn"),
                                    onClick = {
                                        if (activeHero != null) {
                                            onOpenMediaDetails(activeHero)
                                        } else {
                                            onNavigateToCategory("LIVE")
                                        }
                                    }
                                )
                                HeroActionButton(
                                    icon = Icons.Default.Info,
                                    label = if (isArabic) "معلومات" else "Information",
                                    accentBorder = AppBorder.copy(alpha = 0.9f),
                                    iconTint = AppTextPrimary,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("hero_info_btn"),
                                    onClick = {
                                        if (activeHero != null) {
                                            onOpenMediaDetails(activeHero)
                                        } else {
                                            onNavigateToCategory("MOVIE")
                                        }
                                    }
                                )
                            }

                            if (heroItems.size > 1) {
                                Spacer(modifier = Modifier.height(14.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    heroItems.take(5).forEachIndexed { idx, item ->
                                        val poster = item.posterUrl.ifBlank { item.backdropUrl }
                                        if (poster.isNotBlank()) {
                                            AsyncImage(
                                                model = ImageRequest.Builder(context)
                                                    .data(poster)
                                                    .crossfade(true)
                                                    .build(),
                                                contentDescription = item.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .width(58.dp)
                                                    .height(76.dp)
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .border(
                                                        width = if (idx == heroIndex) 1.5.dp else 0.5.dp,
                                                        color = if (idx == heroIndex) Color.White else Color.White.copy(alpha = 0.18f),
                                                        shape = RoundedCornerShape(5.dp)
                                                    )
                                                    .clickable { heroIndex = idx }
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    heroItems.forEachIndexed { idx, _ ->
                                        val isActive = idx == heroIndex
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clickable(
                                                    indication = null,
                                                    interactionSource = remember { MutableInteractionSource() }
                                                ) { heroIndex = idx },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(if (isActive) 22.dp else 6.dp)
                                                    .height(6.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isActive) AppAccentGold
                                                        else AppTextMuted.copy(alpha = 0.45f)
                                                    )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. ROW 1: All approved Movies add-on catalogs.
                if (movieAddonSections.isEmpty()) {
                    item(key = "row_movies_empty_or_local") {
                        Spacer(modifier = Modifier.height(6.dp))
                        HomeCarouselSection(
                            title = if (isArabic) "أحدث الأفلام" else "Latest Movies",
                            seeAllLabel = if (isArabic) "عرض الكل" else "See all",
                            emptyLabel = if (isArabic) "لا توجد أفلام من الإضافات المفعّلة حالياً" else "No movies from enabled plugins yet",
                            emptyHint = if (isArabic) "فعّل إضافة معتمدة من غرفة المدير لعرض محتواها هنا." else "Enable an approved plugin in Admin Room to show its catalog here.",
                            items = displayedMovies,
                            isPortrait = isPortrait,
                            onSeeAll = { onNavigateToCategory("MOVIE") },
                            onItemClick = { onOpenMediaDetails(it) }
                        )
                    }
                } else {
                    itemsIndexed(movieAddonSections, key = { index, section -> "home_movie_addon_${section.addon.id}_$index" }) { _, section ->
                        Spacer(modifier = Modifier.height(6.dp))
                        AddonMediaSectionRow(
                            section = section,
                            onRetryAddon = { addonId -> viewModel.retryAddonForSection("movies", addonId) },
                            onPlayAddonItem = { item ->
                                onOpenMediaDetails(
                                    MediaModel(
                                        id = "cs3:${section.addon.id}:${item.id}",
                                        title = item.title,
                                        posterUrl = item.logoUrl,
                                        backdropUrl = item.logoUrl,
                                        overview = item.groupName,
                                        streamVideoUrl = item.url,
                                        type = "movie",
                                        rating = 0.0,
                                        releaseDate = "",
                                        tmdbId = 0
                                    )
                                )
                            }
                        )
                    }
                }

                // 3. ROW 2: Most Watched Live TV Channels (directly under Movies Collection)
                item(key = "row_most_watched_channels") {
                    Spacer(modifier = Modifier.height(18.dp))
                    MostWatchedChannelsSection(
                        title = if (isArabic) "القنوات الأكثر مشاهدة" else "Most Watched Channels",
                        seeAllLabel = if (isArabic) "عرض الكل" else "See all",
                        emptyLabel = if (isArabic) "اضغط لعرض القنوات المباشرة" else "Tap to browse live channels",
                        channels = mostWatchedChannels,
                        isPortrait = isPortrait,
                        onSeeAll = { onNavigateToCategory("LIVE") },
                        onChannelClick = { channel -> viewModel.setNowPlaying(channel) }
                    )
                }

                // 4. ROW 3: All approved Series add-on catalogs.
                if (seriesAddonSections.isEmpty()) {
                    item(key = "row_series_empty_or_local") {
                        Spacer(modifier = Modifier.height(18.dp))
                        HomeCarouselSection(
                            title = if (isArabic) "أحدث المسلسلات" else "Latest Series",
                            seeAllLabel = if (isArabic) "عرض الكل" else "See all",
                            emptyLabel = if (isArabic) "لا توجد مسلسلات من الإضافات المفعّلة حالياً" else "No series from enabled plugins yet",
                            emptyHint = if (isArabic) "فعّل إضافة معتمدة من غرفة المدير لعرض محتواها هنا." else "Enable an approved plugin in Admin Room to show its catalog here.",
                            items = displayedSeries,
                            isPortrait = isPortrait,
                            onSeeAll = { onNavigateToCategory("SERIES") },
                            onItemClick = { onOpenMediaDetails(it) }
                        )
                    }
                } else {
                    itemsIndexed(seriesAddonSections, key = { index, section -> "home_series_addon_${section.addon.id}_$index" }) { _, section ->
                        Spacer(modifier = Modifier.height(18.dp))
                        AddonMediaSectionRow(
                            section = section,
                            onRetryAddon = { addonId -> viewModel.retryAddonForSection("series", addonId) },
                            onPlayAddonItem = { item ->
                                onOpenMediaDetails(
                                    MediaModel(
                                        id = "cs3:${section.addon.id}:${item.id}",
                                        title = item.title,
                                        posterUrl = item.logoUrl,
                                        backdropUrl = item.logoUrl,
                                        overview = item.groupName,
                                        streamVideoUrl = item.url,
                                        type = "series",
                                        rating = 0.0,
                                        releaseDate = "",
                                        tmdbId = 0
                                    )
                                )
                            }
                        )
                    }
                }
            }

            // Portrait devices retain a compact bottom bar; TV/landscape uses the persistent text rail.
            if (isPortrait) {
                HomeBottomNavigationBar(
                    isArabic = isArabic,
                    onHomeClick = {
                        scope.launch { homeListState.animateScrollToItem(0) }
                    },
                    onSeriesClick = { onNavigateToCategory("SERIES") },
                    onMoviesClick = { onNavigateToCategory("MOVIE") },
                    onChannelsClick = { onNavigateToCategory("LIVE") },
                    onQuranClick = { showMatchesOverlay = true }
                )
            }
            }
        }

        // SLIDE-OVER MENU SHEET (Preserves Refresh, Favorites, Account, Settings, Subscription Validity)
        AnimatedVisibility(
            visible = showMenuDrawer,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) { showMenuDrawer = false }
            )
        }

        AnimatedVisibility(
            visible = showMenuDrawer,
            enter = slideInHorizontally(initialOffsetX = { -it }),
            exit = slideOutHorizontally(targetOffsetX = { -it }),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .widthIn(min = 260.dp, max = 310.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AppBgDeep)
                    .border(1.dp, AppBorder)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) {}
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(id = com.example.R.drawable.img_app_icon_clean_1781088825402),
                            contentDescription = "App Logo",
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, AppAccentGold, CircleShape),
                            contentScale = ContentScale.Crop
                        )
                        Text(
                            text = if (isArabic) "القائمة" else "Menu",
                            color = AppTextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = { showMenuDrawer = false }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = if (isArabic) "إغلاق" else "Close",
                            tint = AppTextPrimary
                        )
                    }
                }

                HorizontalDivider(color = AppBorder.copy(alpha = 0.7f))

                DrawerMenuItem(
                    icon = Icons.Default.Autorenew,
                    label = strings.refresh_btn,
                    tag = "btn_app_refresh",
                    onClick = {
                        viewModel.checkForUpdates()
                        viewModel.refreshLivePlugins(force = true)
                        showMenuDrawer = false
                    }
                )
                DrawerMenuItem(
                    icon = Icons.Default.Favorite,
                    label = if (isArabic) "المفضلة" else "Favorites",
                    tag = "favorites_btn",
                    onClick = {
                        showMenuDrawer = false
                        onNavigateToCategory("FAVORITES")
                    }
                )
                DrawerMenuItem(
                    icon = Icons.Default.MenuBook,
                    label = if (isArabic) "القرآن الكريم" else "Quran",
                    tag = "quran_btn",
                    onClick = {
                        showMenuDrawer = false
                        showMatchesOverlay = true
                    }
                )
                DrawerMenuItem(
                    icon = Icons.Default.People,
                    label = strings.account_info_btn,
                    tag = "profile_btn",
                    onClick = {
                        showMenuDrawer = false
                        onNavigateToLogin()
                    }
                )
                DrawerMenuItem(
                    icon = Icons.Default.Settings,
                    label = strings.settings_btn,
                    tag = "settings_btn",
                    onClick = {
                        showMenuDrawer = false
                        onNavigateToSettings()
                    }
                )

                Spacer(modifier = Modifier.weight(1f))

                HorizontalDivider(color = AppBorder.copy(alpha = 0.7f))

                Text(
                    text = if (isArabic) "صلاحية الباقة : لا منتهي" else "Subscription Validity: Unlimited",
                    color = Color(0xFFA6A3A4),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                )
            }
        }

        // FULL SEARCH OVERLAY WINDOW (Preserved from existing app)
        AnimatedVisibility(
            isSearchActive,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            LaunchedEffect(isSearchActive) {
                if (isSearchActive) {
                    keyboardController?.hide()
                    focusManager.clearFocus()
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF020303).copy(alpha = 0.98f))
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .clickable { /* Block exit click */ }
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    val contextHeader = when (currentCategory) {
                        "LIVE" -> if (isArabic) "البحث المباشر" else "Live Search"
                        "MOVIE" -> if (isArabic) "بحث الأفلام" else "Movie Search"
                        "SERIES" -> if (isArabic) "بحث المسلسلات" else "Series Search"
                        "FAVORITES" -> if (isArabic) "بحث المفضلة" else "Favorites Search"
                        else -> if (isArabic) "البحث الشامل" else "Quick Search"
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
                            color = AppAccentGold,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(end = 8.dp)
                        )

                        Spacer(modifier = Modifier.weight(1f))

                        IconButtonLayout(
                            icon = Icons.Default.Close,
                            label = if (isArabic) "إلغاء" else "Cancel"
                        ) {
                            viewModel.setSearchActive(false)
                            searchTempQuery = ""
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        com.example.ui.components.OnScreenVirtualKeyboard(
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

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF020303))
                                .border(1.dp, Color(0xFF58544B), RoundedCornerShape(12.dp))
                                .padding(8.dp)
                        ) {
                            if (searchTempQuery.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (isArabic) "صفحة البحث فارغة\nانقر الأحرف من لوحة مفاتيح الشاشة للبحث المباشر"
                                        else "Search page is empty\nSelect letters on the on-screen keyboard to search",
                                        color = Color.Gray.copy(alpha = 0.7f),
                                        fontSize = 13.sp,
                                        textAlign = TextAlign.Center,
                                        lineHeight = 22.sp
                                    )
                                }
                            } else if (searchResults.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (isArabic) "لم يعثر على نتائج لـ \"$searchTempQuery\""
                                        else "No results found for \"$searchTempQuery\"",
                                        color = Color.Red.copy(alpha = 0.8f),
                                        fontSize = 13.sp,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            } else {
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(110.dp),
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(searchResults, key = { it.id }) { channel ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color.White.copy(alpha = 0.05f))
                                                .border(0.5.dp, Color(0xFF58544B), RoundedCornerShape(8.dp))
                                                .clickable {
                                                    viewModel.setNowPlaying(channel)
                                                    viewModel.setSearchActive(false)
                                                }
                                                .padding(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (channel.logoUrl.isNotEmpty() && channel.logoUrl.startsWith("http")) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(36.dp)
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(Color.Black.copy(alpha = 0.3f))
                                                        .padding(4.dp)
                                                ) {
                                                    AsyncImage(
                                                        model = channel.logoUrl,
                                                        contentDescription = "Logo",
                                                        contentScale = ContentScale.Fit,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .size(36.dp)
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(Color(0xFF17110D)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.PlayArrow,
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = channel.title,
                                                    color = Color.White,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (channel.groupName.isNotEmpty()) {
                                                    Text(
                                                        text = channel.groupName,
                                                        color = Color.LightGray.copy(alpha = 0.7f),
                                                        fontSize = 9.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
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

        if (showMatchesOverlay) {
            com.example.ui.components.QuranOverlay(
                onClose = { showMatchesOverlay = false }
            )
        }
    }
}

@Composable
private fun HeroActionButton(
    icon: ImageVector,
    label: String,
    accentBorder: Color,
    iconTint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(AppSurface.copy(alpha = 0.76f))
            .border(1.dp, accentBorder, RoundedCornerShape(10.dp))
            .tvFocus(shape = RoundedCornerShape(10.dp), scaleFactor = 1.05f, focusedBorderColor = AppAccentGold)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            color = AppTextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HomeCarouselSection(
    title: String,
    seeAllLabel: String,
    emptyLabel: String,
    emptyHint: String,
    items: List<MediaModel>,
    isPortrait: Boolean,
    onSeeAll: () -> Unit,
    onItemClick: (MediaModel) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = AppTextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .tvFocus(shape = RoundedCornerShape(8.dp), focusedBorderColor = AppAccentGold)
                    .clickable(onClick = onSeeAll)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = seeAllLabel,
                    color = AppAccentGold,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (items.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(AppSurface.copy(alpha = 0.92f))
                    .border(1.dp, AppBorder.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(emptyLabel, color = AppTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(emptyHint, color = AppTextMuted, fontSize = 11.sp)
            }
        } else {
            val cardWidth = if (isPortrait) 114.dp else 138.dp
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(items, key = { idx, item -> "${item.id}_${idx}" }) { _, media ->
                    PosterCardItem(
                        media = media,
                        modifier = Modifier.width(cardWidth),
                        onClick = { onItemClick(media) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PosterCardItem(
    media: MediaModel,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    Box(
        modifier = modifier
            .aspectRatio(2f / 3f)
            .clip(RoundedCornerShape(10.dp))
            .background(AppSurface)
            .border(1.dp, AppBorder.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .tvFocus(
                shape = RoundedCornerShape(10.dp),
                scaleFactor = 1.06f,
                focusedBorderColor = AppAccentGold,
                focusedBorderWidth = 2.dp
            )
            .clickable(onClick = onClick)
    ) {
        if (media.posterUrl.isNotBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(media.posterUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = media.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = media.title,
                    color = AppTextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MostWatchedChannelsSection(
    title: String,
    seeAllLabel: String,
    emptyLabel: String,
    channels: List<PlaylistItem>,
    isPortrait: Boolean,
    onSeeAll: () -> Unit,
    onChannelClick: (PlaylistItem) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = AppTextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .tvFocus(shape = RoundedCornerShape(8.dp), focusedBorderColor = AppAccentGold)
                    .clickable(onClick = onSeeAll)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = seeAllLabel,
                    color = AppAccentGold,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (channels.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .heightIn(min = 72.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(AppSurface.copy(alpha = 0.6f))
                    .border(1.dp, AppBorder.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .clickable(onClick = onSeeAll)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LiveTv,
                        contentDescription = null,
                        tint = AppAccentGold,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = emptyLabel,
                        color = AppTextMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        } else {
            val cardWidth = if (isPortrait) 144.dp else 168.dp
            val cardHeight = if (isPortrait) 104.dp else 116.dp
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(channels, key = { idx, ch -> "${ch.id}_$idx" }) { _, channel ->
                    LiveChannelPreviewCard(
                        channel = channel,
                        modifier = Modifier
                            .width(cardWidth)
                            .height(cardHeight),
                        onClick = { onChannelClick(channel) }
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveChannelPreviewCard(
    channel: PlaylistItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(AppSurface)
            .border(1.dp, AppBorder.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
            .tvFocus(
                shape = RoundedCornerShape(12.dp),
                scaleFactor = 1.05f,
                focusedBorderColor = AppAccentGold,
                focusedBorderWidth = 2.dp
            )
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(AppBgDeep.copy(alpha = 0.65f)),
            contentAlignment = Alignment.Center
        ) {
            if (channel.logoUrl.startsWith("http", ignoreCase = true)) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(channel.logoUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = channel.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Default.LiveTv,
                    contentDescription = channel.title,
                    tint = AppAccentGold,
                    modifier = Modifier.size(30.dp)
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFB30201))
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = channel.title,
            color = AppTextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun HomeSideNavigationRail(
    isArabic: Boolean,
    currentCategory: String,
    onSearchClick: () -> Unit,
    onHomeClick: () -> Unit,
    onLiveClick: () -> Unit,
    onMoviesClick: () -> Unit,
    onSeriesClick: () -> Unit,
    onFavoritesClick: () -> Unit,
    onQuranClick: () -> Unit
) {
    val selected = currentCategory.uppercase(Locale.ROOT)
    Column(
        modifier = Modifier
            .width(154.dp)
            .fillMaxHeight()
            .background(Color(0xFF020303))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SideNavigationItem(Icons.Default.Search, if (isArabic) "بحث" else "Search", false, "side_search", onSearchClick)
        Spacer(modifier = Modifier.height(8.dp))
        SideNavigationItem(Icons.Default.Home, if (isArabic) "الرئيسية" else "Home", selected !in setOf("LIVE", "MOVIE", "SERIES", "FAVORITES"), "side_home", onHomeClick)
        SideNavigationItem(Icons.Default.LiveTv, if (isArabic) "مباشر" else "Live", selected == "LIVE", "side_live", onLiveClick)
        SideNavigationItem(Icons.Default.Movie, if (isArabic) "أفلام" else "Movies", selected == "MOVIE", "side_movies", onMoviesClick)
        SideNavigationItem(Icons.Default.Theaters, if (isArabic) "مسلسلات" else "TV Shows", selected == "SERIES", "side_series", onSeriesClick)
        SideNavigationItem(Icons.Default.Favorite, if (isArabic) "المفضلة" else "Favorites", selected == "FAVORITES", "side_favorites", onFavoritesClick)
        SideNavigationItem(Icons.Default.MenuBook, if (isArabic) "القرآن الكريم" else "Quran", false, "side_quran", onQuranClick)
    }
}

@Composable
private fun SideNavigationItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clip(shape)
            .background(if (selected) Color(0xFF17110D) else Color.Transparent)
            .tvFocus(shape = shape, scaleFactor = 1.025f, focusedBorderColor = Color(0xFFA6A3A4))
            .clickable(onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) Color.White else Color(0xFFA6A3A4),
            modifier = Modifier.size(23.dp)
        )
        Text(
            text = label,
            color = if (selected) Color.White else Color(0xFFA6A3A4),
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HomeBottomNavigationBar(
    isArabic: Boolean,
    onHomeClick: () -> Unit,
    onSeriesClick: () -> Unit,
    onMoviesClick: () -> Unit,
    onChannelsClick: () -> Unit,
    onQuranClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppBgDeep)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(color = AppBorder.copy(alpha = 0.6f), thickness = 0.8.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            BottomNavTabItem(
                icon = Icons.Default.Home,
                label = if (isArabic) "الرئيسية" else "Home",
                isActive = true,
                tag = "nav_home",
                modifier = Modifier.weight(1f),
                onClick = onHomeClick
            )
            BottomNavTabItem(
                icon = Icons.Default.Theaters,
                label = if (isArabic) "المسلسلات" else "Series",
                isActive = false,
                tag = "nav_series",
                modifier = Modifier.weight(1f),
                onClick = onSeriesClick
            )
            BottomNavTabItem(
                icon = Icons.Default.Movie,
                label = if (isArabic) "الأفلام" else "Movies",
                isActive = false,
                tag = "nav_movies",
                modifier = Modifier.weight(1f),
                onClick = onMoviesClick
            )
            BottomNavTabItem(
                icon = Icons.Default.LiveTv,
                label = if (isArabic) "القنوات" else "Channels",
                isActive = false,
                tag = "nav_live",
                modifier = Modifier.weight(1f),
                onClick = onChannelsClick
            )
            BottomNavTabItem(
                icon = Icons.Default.MenuBook,
                label = if (isArabic) "القرآن" else "Quran",
                isActive = false,
                tag = "nav_quran",
                modifier = Modifier.weight(1f),
                onClick = onQuranClick
            )
        }
    }
}

@Composable
private fun BottomNavTabItem(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tint = if (isActive) AppAccentGold else AppTextMuted
    Column(
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(10.dp))
            .tvFocus(shape = RoundedCornerShape(10.dp), scaleFactor = 1.06f, focusedBorderColor = AppAccentGold)
            .clickable(onClick = onClick)
            .testTag(tag)
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            color = tint,
            fontSize = 11.sp,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DrawerMenuItem(
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(AppSurface.copy(alpha = 0.7f))
            .border(1.dp, AppBorder.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .tvFocus(shape = RoundedCornerShape(12.dp), scaleFactor = 1.03f, focusedBorderColor = AppAccentGold)
            .clickable(onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = AppAccentGold,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            color = AppTextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// Preserved public helper composables
@Composable
fun RightActionBlock(
    title: String,
    subText: String,
    tintColor: Color = Color.White,
    indicatorWidget: @Composable () -> Unit = {
        Icon(Icons.Default.Tv, contentDescription = null, tint = Color.LightGray, modifier = Modifier.size(16.dp))
    },
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF020303).copy(alpha = 0.4f))
            .tvFocus(shape = RoundedCornerShape(8.dp), unfocusedBorderColor = Color(0xFF58544B), unfocusedBorderWidth = 1.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = tintColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.sp
            )
            Text(
                text = subText,
                color = Color.LightGray.copy(alpha = 0.7f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        indicatorWidget()
    }
}

@Composable
fun IconButtonLayout(
    icon: ImageVector,
    label: String,
    tag: String = "",
    containerColor: Color = Color.White,
    borderColor: Color = Color(0xFF58544B),
    tint: Color = Color(0xFFE8E8E8),
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(containerColor)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .tvFocus(shape = RoundedCornerShape(12.dp), scaleOnFocus = true)
            .clickable(onClick = onClick)
            .then(if (tag.isNotEmpty()) Modifier.testTag(tag) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
    }
}

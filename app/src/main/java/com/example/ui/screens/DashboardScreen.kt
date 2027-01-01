package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.focusGroup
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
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

private data class DashboardHeroSlide(
    val key: String,
    val kindLabel: String,
    val title: String,
    val imageUrl: String = "",
    val posterUrl: String = "",
    val year: String = "",
    val rating: Double = 0.0,
    val subtitle: String = "",
    val media: MediaModel? = null,
    val channel: PlaylistItem? = null
)

@Composable
fun DashboardScreen(
    viewModel: IPTVViewModel,
    onNavigateToCategory: (String) -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToLogin: () -> Unit,
    onOpenMediaDetails: (MediaModel) -> Unit = {},
    isAdminAuthenticated: Boolean = false,
    onNavigateToAdmin: () -> Unit = {}
) {
    SideEffect { com.example.util.AppDiagnostics.setCurrentScreen("Dashboard") }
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
    val sectionSettingsRevision = com.example.data.AppSectionSettingsStore.revision
    val isLiveSectionVisible = com.example.data.AppSectionSettingsStore.isSectionVisible(context, "LIVE")
    val isMoviesSectionVisible = com.example.data.AppSectionSettingsStore.isSectionVisible(context, "MOVIE")
    val isSeriesSectionVisible = com.example.data.AppSectionSettingsStore.isSectionVisible(context, "SERIES")
    val isAnimeSectionVisible = com.example.data.AppSectionSettingsStore.isSectionVisible(context, "ANIME")
    val isQuranSectionVisible = com.example.data.AppSectionSettingsStore.isSectionVisible(context, "QURAN")
    val todayMatches by viewModel.todayMatches.collectAsState()
    val mostWatchedChannels by produceState(
        initialValue = emptyList<PlaylistItem>(),
        allPlaylistItems,
        liveAddonSections,
        favoriteItems,
        com.example.data.ChannelVisibilityStore.revision
    ) {
        value = withContext(Dispatchers.Default) {
            val cs3Live = liveAddonSections.flatMap { section ->
                (section.state as? com.example.data.AddonChannelLoadState.Loaded)?.items.orEmpty()
            }
            val legacyCs3Room = allPlaylistItems.filter {
                it.category.equals("LIVE", ignoreCase = true) &&
                    com.example.plugins.PluginHostController.isPluginRef(it.url)
            }
            val liveOnly = (cs3Live + legacyCs3Room).distinctBy { it.url }
                .filter { com.example.data.ChannelVisibilityStore.isVisible(context, it.title) }
            val favIds = favoriteItems.asSequence()
                .filter { it.category.equals("LIVE", ignoreCase = true) }
                .map { it.id }
                .toSet()
            val favorites = liveOnly.filter { it.id in favIds }
                .sortedByDescending { it.logoUrl.startsWith("http", ignoreCase = true) }
            val remaining = liveOnly.asSequence()
                .filterNot { it.id in favIds }
                .sortedByDescending { it.logoUrl.startsWith("http", ignoreCase = true) }
                .take((20 - favorites.size.coerceAtMost(20)).coerceAtLeast(0))
                .toList()
            (favorites.take(20) + remaining).take(20)
        }
    }
    val strings = AppStrings(currentLang)
    val isArabic = currentLang == "ar"
    val isPortrait = LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT

    // Clock updates are isolated in a child composable so they do not recompose the full dashboard every second.

    // Content is prepared by IPTVViewModel's central selected-content coordinator.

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
    val displayedMovies = remember(pluginMovies, addonMovieModels, sectionSettingsRevision) {
        (pluginMovies + addonMovieModels)
            .filterNot { it.isAnime || (it.sourcePluginId.isNotBlank() &&
                com.example.data.AppSectionSettingsStore.isPluginRoutedToAnime(context, it.sourcePluginId)) }
            .distinctBy { it.streamVideoUrl.ifBlank { it.title.trim().lowercase() } }
    }
    val displayedSeries = remember(pluginSeries, addonSeriesModels, sectionSettingsRevision) {
        (pluginSeries + addonSeriesModels)
            .filterNot { it.isAnime || (it.sourcePluginId.isNotBlank() &&
                com.example.data.AppSectionSettingsStore.isPluginRoutedToAnime(context, it.sourcePluginId)) }
            .distinctBy { it.streamVideoUrl.ifBlank { it.title.trim().lowercase() } }
    }
    val displayedAnime = remember(pluginMovies, pluginSeries, sectionSettingsRevision) {
        (pluginMovies + pluginSeries)
            .filter { it.isAnime || (it.sourcePluginId.isNotBlank() &&
                com.example.data.AppSectionSettingsStore.isPluginRoutedToAnime(context, it.sourcePluginId)) }
            .distinctBy { it.streamVideoUrl.ifBlank { it.title.trim().lowercase() } }
    }

    // Four curated home spotlights: newest movie, newest series, a featured live channel,
    // and a currently-live match. The spotlight changes every four seconds.
    val heroItems = remember(displayedMovies, displayedSeries, mostWatchedChannels, todayMatches, allPlaylistItems, isArabic, isMoviesSectionVisible, isSeriesSectionVisible, isLiveSectionVisible) {
        buildList {
            if (isMoviesSectionVisible) displayedMovies.maxByOrNull { it.releaseDate }?.let { media ->
                add(DashboardHeroSlide(
                    key = "movie:${media.id}", kindLabel = if (isArabic) "أحدث فيلم" else "LATEST MOVIE",
                    title = media.title, imageUrl = media.backdropUrl, posterUrl = media.posterUrl,
                    year = media.releaseDate.take(4), rating = media.rating, subtitle = media.overview, media = media
                ))
            }
            if (isSeriesSectionVisible) displayedSeries.maxByOrNull { it.releaseDate }?.let { media ->
                add(DashboardHeroSlide(
                    key = "series:${media.id}", kindLabel = if (isArabic) "أحدث مسلسل" else "LATEST SERIES",
                    title = media.title, imageUrl = media.backdropUrl, posterUrl = media.posterUrl,
                    year = media.releaseDate.take(4), rating = media.rating, subtitle = media.overview, media = media
                ))
            }
            if (isLiveSectionVisible) mostWatchedChannels.firstOrNull()?.let { channel ->
                add(DashboardHeroSlide(
                    key = "channel:${channel.id}", kindLabel = if (isArabic) "أفضل قناة" else "FEATURED CHANNEL",
                    title = channel.title, posterUrl = channel.logoUrl, subtitle = channel.groupName, channel = channel
                ))
            }
            if (isLiveSectionVisible) todayMatches.firstOrNull { it.status.uppercase(Locale.ROOT) in setOf("LIVE", "1H", "HT", "2H", "ET", "P", "BT", "INT") }?.let { match ->
                val matchChannel = allPlaylistItems.firstOrNull {
                    it.category.equals("LIVE", true) && match.channel.isNotBlank() &&
                        (it.title.contains(match.channel, true) || match.channel.contains(it.title, true))
                }
                add(DashboardHeroSlide(
                    key = "match:${match.id}", kindLabel = if (isArabic) "مباراة مباشرة" else "LIVE MATCH",
                    title = "${match.homeTeam}  •  ${match.awayTeam}",
                    subtitle = listOf(match.leagueName, match.score, match.matchMinute).filter { it.isNotBlank() }.joinToString("  •  "),
                    channel = matchChannel
                ))
            }
        }
    }
    var heroIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(heroItems.size) { heroIndex = 0 }
    LaunchedEffect(heroItems.size) {
        if (heroItems.size > 1) {
            while (true) {
                delay(4_000)
                heroIndex = (heroIndex + 1) % heroItems.size
            }
        }
    }
    val activeHero = heroItems.getOrNull(heroIndex)

    var searchTempQuery by remember { mutableStateOf("") }
    var showMenuDrawer by remember { mutableStateOf(false) }
    var isNavigationExpanded by remember { mutableStateOf(false) }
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
            // Slim icon-only navigation rail, matching the reference's left edge navigation.
            Column(
                modifier = Modifier
                    .width(58.dp)
                    .fillMaxHeight()
                    .padding(start = 5.dp, top = 66.dp, bottom = 18.dp)
                    .focusGroup(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(15.dp, Alignment.CenterVertically)
            ) {
                HomeRailAction(Icons.Default.Home, "Home", currentCategory.equals("HOME", true)) { scope.launch { homeListState.animateScrollToItem(0) } }
                if (isLiveSectionVisible) HomeRailAction(Icons.Default.LiveTv, if (isArabic) "مباشر" else "Live", currentCategory.equals("LIVE", true)) { onNavigateToCategory("LIVE") }
                if (isMoviesSectionVisible) HomeRailAction(Icons.Default.Movie, if (isArabic) "أفلام" else "Movies", currentCategory.equals("MOVIE", true)) { onNavigateToCategory("MOVIE") }
                if (isSeriesSectionVisible) HomeRailAction(Icons.Default.Theaters, if (isArabic) "مسلسلات" else "Series", currentCategory.equals("SERIES", true)) { onNavigateToCategory("SERIES") }
                if (isAnimeSectionVisible) HomeRailAction(Icons.Default.Star, "ANIME", currentCategory.equals("ANIME", true)) { onNavigateToCategory("ANIME") }
                if (isQuranSectionVisible) HomeRailAction(Icons.Default.MenuBook, if (isArabic) "قرآن" else "Quran", currentCategory.equals("QURAN", true)) { showMatchesOverlay = true }
            }
            Column(modifier = Modifier.fillMaxSize().weight(1f)) {
            // Reference layout: cinematic feature panel followed by independently scrolling content rows.
            LazyColumn(
                state = homeListState,
                userScrollEnabled = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = 18.dp)
            ) {
                // 1. FULL-BLEED HERO BANNER WITH OVERLAY TOP BAR
                item(key = "hero_section") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 270.dp, max = 430.dp)
                    ) {
                        // Backdrop image with crossfade
                        Crossfade(
                            targetState = activeHero,
                            animationSpec = tween(durationMillis = 600),
                            label = "hero_crossfade",
                            modifier = Modifier.fillMaxSize()
                        ) { featured ->
                            val imageUrl = featured?.imageUrl.orEmpty()
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.radialGradient(
                                            colors = listOf(AppBgTop, AppBgMid, AppBgDeep),
                                            radius = 1200f
                                        )
                                    )
                            ) {
                                if (imageUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(imageUrl)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = featured?.title ?: "64 TV spotlight",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else if (!featured?.posterUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(featured?.posterUrl)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = featured?.title ?: "64 TV spotlight",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .fillMaxHeight(0.88f)
                                            .width(250.dp)
                                            .padding(end = 44.dp)
                                    )
                                }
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
                                DashboardClock(language = currentLang)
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
                                    onClick = onNavigateToSettings,
                                    modifier = Modifier
                                        .tvFocus(shape = CircleShape, scaleOnFocus = true)
                                        .testTag("home_settings_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Settings,
                                        contentDescription = strings.settings_btn,
                                        tint = AppTextPrimary,
                                        modifier = Modifier.size(25.dp)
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

                            Text(
                                text = activeHero?.kindLabel ?: if (isArabic) "منصة 64 TV" else "64 TV",
                                color = AppAccentGold,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp
                            )
                            val yearText = activeHero?.year.orEmpty()
                            val ratingVal = activeHero?.rating ?: 0.0
                            val heroSubtitle = activeHero?.subtitle.orEmpty()
                            if (yearText.isNotBlank() || ratingVal > 0.0 || heroSubtitle.isNotBlank()) {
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
                                if (heroSubtitle.isNotBlank()) {
                                    Text(
                                        text = heroSubtitle,
                                        color = AppTextMuted,
                                        fontSize = 12.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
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
                                        when {
                                            activeHero?.media != null -> onOpenMediaDetails(activeHero.media)
                                            activeHero?.channel != null -> {
                                                viewModel.setNowPlaying(activeHero.channel)
                                                onNavigateToCategory("LIVE")
                                            }
                                            else -> onNavigateToCategory("LIVE")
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
                                        when {
                                            activeHero?.media != null -> onOpenMediaDetails(activeHero.media)
                                            activeHero?.channel != null -> onNavigateToCategory("LIVE")
                                            else -> onNavigateToCategory("MOVIE")
                                        }
                                    }
                                )
                            }


                        }
                    }
                }

                item(key = "category_tiles") {
                    CategoryTilesRow(
                        isArabic = isArabic,
                        moviesImage = displayedMovies.firstOrNull()?.backdropUrl.orEmpty().ifBlank { displayedMovies.firstOrNull()?.posterUrl.orEmpty() },
                        seriesImage = displayedSeries.firstOrNull()?.backdropUrl.orEmpty().ifBlank { displayedSeries.firstOrNull()?.posterUrl.orEmpty() },
                        animeImage = displayedAnime.firstOrNull()?.backdropUrl.orEmpty().ifBlank { displayedAnime.firstOrNull()?.posterUrl.orEmpty() },
                        liveImage = mostWatchedChannels.firstOrNull()?.logoUrl.orEmpty(),
                        showMovies = isMoviesSectionVisible,
                        showSeries = isSeriesSectionVisible,
                        showAnime = isAnimeSectionVisible,
                        showLive = isLiveSectionVisible,
                        showQuran = isQuranSectionVisible,
                        onMovies = { onNavigateToCategory("MOVIE") },
                        onSeries = { onNavigateToCategory("SERIES") },
                        onAnime = { onNavigateToCategory("ANIME") },
                        onLive = { onNavigateToCategory("LIVE") },
                        onQuran = { showMatchesOverlay = true }
                    )
                }
                if (isMoviesSectionVisible) item(key = "latest_movies_row") {
                    CinematicMediaCarousel(
                        title = if (isArabic) "أحدث الأفلام" else "Latest Movies",
                        items = displayedMovies.take(24),
                        onItemClick = onOpenMediaDetails
                    )
                }
                if (isSeriesSectionVisible) item(key = "latest_series_row") {
                    CinematicMediaCarousel(
                        title = if (isArabic) "أحدث المسلسلات" else "Latest Series",
                        items = displayedSeries.take(24),
                        onItemClick = onOpenMediaDetails
                    )
                }
                if (isAnimeSectionVisible) item(key = "latest_anime_row") {
                    CinematicMediaCarousel(
                        title = "ANIME",
                        items = displayedAnime.take(24),
                        onItemClick = onOpenMediaDetails
                    )
                }
                if (isLiveSectionVisible) item(key = "popular_live_channels_row") {
                    MostWatchedChannelsSection(
                        title = if (isArabic) "القنوات المميزة" else "Featured Channels",
                        seeAllLabel = if (isArabic) "عرض الكل" else "See All",
                        emptyLabel = if (isArabic) "لا توجد قنوات متاحة حالياً" else "No channels available",
                        channels = mostWatchedChannels,
                        isPortrait = isPortrait,
                        onSeeAll = { onNavigateToCategory("LIVE") },
                        onChannelClick = { channel ->
                            viewModel.setNowPlaying(channel)
                            onNavigateToCategory("LIVE")
                        }
                    )
                }
            }

            // The content catalog scrolls vertically; each shelf retains its own horizontal carousel.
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
                    .verticalScroll(rememberScrollState())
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
                        viewModel.loadSelectedContentOnce(forceRefresh = true)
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
                if (isQuranSectionVisible) DrawerMenuItem(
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

                if (isAdminAuthenticated) {
                    DrawerMenuItem(
                        icon = Icons.Default.Settings,
                        label = if (isArabic) "غرفة المدير" else "Admin Room",
                        tag = "admin_room_btn",
                        onClick = {
                            showMenuDrawer = false
                            onNavigateToAdmin()
                        }
                    )
                }

                HorizontalDivider(color = AppBorder.copy(alpha = 0.7f))

                Text(
                    text = if (isArabic) "صلاحية الباقة : لا منتهي" else "Subscription Validity: Unlimited",
                    color = Color(0xFFB8B1D0),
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
                    .background(Color(0xFF0E0728).copy(alpha = 0.98f))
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
                                .background(Color(0xFF0E0728))
                                .border(1.dp, Color(0xFF514477), RoundedCornerShape(12.dp))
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
                                                .border(0.5.dp, Color(0xFF514477), RoundedCornerShape(8.dp))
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
                                                        .background(Color(0xFF171033)),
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
    onFocused: () -> Unit = {},
    onClick: () -> Unit
) {
    val context = LocalContext.current
    Column(modifier = modifier.widthIn(min = 112.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(9.dp))
                .background(AppSurface)
                .border(1.dp, AppBorder.copy(alpha = 0.42f), RoundedCornerShape(9.dp))
                .onFocusChanged { state -> if (state.isFocused) onFocused() }
                .tvFocus(
                    shape = RoundedCornerShape(9.dp),
                    scaleFactor = 1.085f,
                    focusedBorderColor = Color(0xFF36B9F6),
                    focusedBorderWidth = 1.8.dp,
                    elevationDp = 18.dp
                )
                .clickable(onClick = onClick)
        ) {
            if (media.posterUrl.isNotBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(media.posterUrl).crossfade(true).build(),
                    contentDescription = media.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
                    Text(media.title, color = AppTextPrimary, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 3)
                }
            }
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(54.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.92f))))
            )
            Text(
                text = media.title,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 7.dp, vertical = 6.dp)
            )
        }
        if (media.posterUrl.isNotBlank()) {
            Box(
                Modifier.fillMaxWidth().height(27.dp).clip(RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp))
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(media.posterUrl).build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().graphicsLayer { scaleY = -1f; alpha = 0.20f }
                )
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, AppBgDeep))))
            }
        }
    }
}

@Composable
private fun CinematicMediaCarousel(
    title: String,
    items: List<MediaModel>,
    onItemClick: (MediaModel) -> Unit
) {
    val listState = rememberLazyListState()
    var focusedIndex by remember(items) { mutableIntStateOf(0) }
    val cardWidth = 148.dp

    Column(Modifier.fillMaxWidth()) {
        Text(
            text = title,
            color = AppTextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 8.dp)
        )
        if (items.isEmpty()) {
            Text(
                text = "لا توجد عناصر متاحة حالياً",
                color = AppTextMuted,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
            )
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val edgePadding = ((maxWidth - cardWidth) / 2).coerceAtLeast(18.dp)
                LaunchedEffect(focusedIndex, items.size) {
                    if (focusedIndex in items.indices) {
                        // Let Compose's native D-pad focus traversal choose the next card.
                        // Only move the lazy viewport; never steal focus back to a stale index.
                        listState.animateScrollToItem(
                            index = focusedIndex,
                            scrollOffset = 0
                        )
                    }
                }
                LazyRow(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = edgePadding, vertical = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    itemsIndexed(items, key = { index, media -> "${media.id}_coverflow_$index" }) { index, media ->
                        val distance = (index - focusedIndex).coerceIn(-3, 3)
                        val targetScale = if (distance == 0) 1.10f else (1f - kotlin.math.abs(distance) * 0.075f).coerceAtLeast(0.78f)
                        val scale by animateFloatAsState(targetScale, tween(280), label = "coverflow_scale")
                        val rotation by animateFloatAsState(
                            if (distance == 0) 0f else (if (distance < 0) 1f else -1f) * kotlin.math.min(kotlin.math.abs(distance) * 11f, 28f),
                            tween(280),
                            label = "coverflow_rotation"
                        )
                        val alpha by animateFloatAsState(
                            (1f - kotlin.math.abs(distance) * 0.13f).coerceAtLeast(0.48f),
                            tween(280),
                            label = "coverflow_alpha"
                        )
                        val translation by animateFloatAsState(distance * 5f, tween(280), label = "coverflow_translation")
                        val parallaxDepth by animateFloatAsState(
                            targetValue = if (distance == 0) 0f else (if (distance < 0) 1f else -1f) * kotlin.math.min(kotlin.math.abs(distance) * 8f, 24f),
                            animationSpec = tween(320),
                            label = "catalog_parallax_depth"
                        )
                        Column(
                            modifier = Modifier
                                .width(cardWidth)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    rotationY = rotation
                                    translationX = translation + parallaxDepth
                                    translationY = if (distance == 0) -5f else kotlin.math.abs(distance) * 2.5f
                                    this.alpha = alpha
                                    cameraDistance = 26f * density
                                    shadowElevation = if (distance == 0) 20f else 5f
                                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(
                                        if (distance < 0) 1f else 0f, 0.5f
                                    )
                                }
                        ) {
                            PosterCardItem(
                                media = media,
                                modifier = Modifier.width(cardWidth),
                                onFocused = { focusedIndex = index },
                                onClick = { onItemClick(media) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryTilesRow(
    isArabic: Boolean,
    moviesImage: String,
    seriesImage: String,
    animeImage: String,
    liveImage: String,
    showMovies: Boolean,
    showSeries: Boolean,
    showAnime: Boolean,
    showLive: Boolean,
    showQuran: Boolean,
    onMovies: () -> Unit,
    onSeries: () -> Unit,
    onAnime: () -> Unit,
    onLive: () -> Unit,
    onQuran: () -> Unit
) {
    val tiles = buildList {
        if (showMovies) add(Triple(if (isArabic) "الأفلام" else "MOVIES", moviesImage, Icons.Default.Movie) to onMovies)
        if (showSeries) add(Triple(if (isArabic) "المسلسلات" else "TV SHOWS", seriesImage, Icons.Default.Theaters) to onSeries)
        if (showAnime) add(Triple("ANIME", animeImage, Icons.Default.Star) to onAnime)
        if (showLive) add(Triple(if (isArabic) "البث المباشر" else "LIVE TV", liveImage, Icons.Default.LiveTv) to onLive)
        if (showQuran) add(Triple(if (isArabic) "القرآن الكريم" else "QURAN", "", Icons.Default.MenuBook) to onQuran)
    }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp)) {
        Text(
            text = if (isArabic) "استكشف الأقسام" else "EXPLORE CATEGORIES",
            color = AppTextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp,
            modifier = Modifier.padding(start = 18.dp, bottom = 10.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(tiles) { _, tileEntry ->
                val tile = tileEntry.first
                val action = tileEntry.second
                val shape = RoundedCornerShape(12.dp)
                Column(modifier = Modifier.width(178.dp)) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                            .clip(shape)
                            .background(AppSurface)
                            .border(1.dp, AppBorder.copy(alpha = 0.7f), shape)
                            .tvFocus(shape = shape, scaleFactor = 1.08f, focusedBorderColor = AppAccentGold)
                            .clickable(onClick = action)
                    ) {
                        if (tile.second.isNotBlank()) {
                            AsyncImage(
                                model = tile.second,
                                contentDescription = tile.first,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(AppSurface, AppBgTop, AppAccentGold.copy(alpha = 0.18f)))))
                        }
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.08f), Color.Black.copy(alpha = 0.72f)))))
                        Icon(tile.third, contentDescription = null, tint = Color.White.copy(alpha = 0.88f), modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).size(21.dp))
                        Text(
                            tile.first,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.1.sp,
                            modifier = Modifier.align(Alignment.BottomStart).padding(11.dp)
                        )
                    }
                    if (tile.second.isNotBlank()) {
                        Box(Modifier.fillMaxWidth().height(23.dp).clip(RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp))) {
                            AsyncImage(
                                model = tile.second,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().graphicsLayer { scaleY = -1f; alpha = 0.17f }
                            )
                            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, AppBgDeep))))
                        }
                    }
                }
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
                    .background(Color(0xFF8065D8))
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
private fun HomeRailAction(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val targetScale = if (focused) 1.20f else if (selected) 1.12f else 1f
    val iconScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(durationMillis = 190),
        label = "rail_icon_scale"
    )
    val iconTint by androidx.compose.animation.animateColorAsState(
        targetValue = when {
            selected -> Color(0xFF36B9F6)
            focused -> Color.White
            else -> Color(0xFFB9BBC8)
        },
        animationSpec = tween(160),
        label = "rail_icon_tint"
    )
    val indicatorWidth by animateDpAsState(
        targetValue = if (selected) 25.dp else 0.dp,
        animationSpec = tween(210),
        label = "rail_active_indicator"
    )
    Column(
        modifier = Modifier
            .width(50.dp)
            .height(43.dp)
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(11.dp))
            .tvFocus(
                shape = RoundedCornerShape(11.dp),
                scaleFactor = 1.10f,
                focusedBorderColor = Color(0xFF36B9F6)
            )
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = iconTint,
            modifier = Modifier.graphicsLayer {
                scaleX = iconScale
                scaleY = iconScale
                translationX = if (focused) 1.5f else 0f
            }.size(23.dp)
        )
        Spacer(Modifier.height(3.dp))
        Box(
            Modifier
                .width(indicatorWidth)
                .height(2.dp)
                .clip(CircleShape)
                .background(Color(0xFF36B9F6))
        )
    }
}

@Composable
private fun HomeFloatingNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val tint = if (selected) AppAccentGold else AppTextPrimary.copy(alpha = 0.82f)
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .tvFocus(shape = RoundedCornerShape(12.dp), scaleFactor = 1.08f, focusedBorderColor = AppAccentGold)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(29.dp))
        Spacer(modifier = Modifier.height(3.dp))
        Text(label, color = tint, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun HomeNavAction(
    icon: ImageVector,
    label: String,
    expanded: Boolean,
    selected: Boolean,
    onExpand: () -> Unit,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(13.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clip(shape)
            .background(if (selected) AppAccentGold.copy(alpha = 0.16f) else Color.Transparent)
            .onFocusChanged { if (it.isFocused) onExpand() }
            .clickable {
                // A touch or remote OK must navigate immediately; focus already expands labels.
                onExpand()
                onClick()
            }
            .tvFocus(shape = shape, scaleFactor = 1.035f, focusedBorderColor = AppAccentGold)
            .animateContentSize(animationSpec = tween(durationMillis = 150))
            .padding(horizontal = if (expanded) 12.dp else 0.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = AppAccentGold,
            modifier = Modifier.size(23.dp)
        )
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(90))
        ) {
            Text(
                text = label,
                color = AppTextPrimary,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 10.dp)
            )
        }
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
            .background(Color(0xFF0E0728))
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
            .background(if (selected) Color(0xFF171033) else Color.Transparent)
            .tvFocus(shape = shape, scaleFactor = 1.025f, focusedBorderColor = Color(0xFFB8B1D0))
            .clickable(onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) Color.White else Color(0xFFB8B1D0),
            modifier = Modifier.size(23.dp)
        )
        Text(
            text = label,
            color = if (selected) Color.White else Color(0xFFB8B1D0),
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
            .background(Color(0xFF0E0728).copy(alpha = 0.4f))
            .tvFocus(shape = RoundedCornerShape(8.dp), unfocusedBorderColor = Color(0xFF514477), unfocusedBorderWidth = 1.dp)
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
    borderColor: Color = Color(0xFF514477),
    tint: Color = Color(0xFFF5F2FF),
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


@Composable
private fun DashboardClock(language: String) {
    var currentTime by remember { mutableStateOf("") }
    var currentDate by remember { mutableStateOf("") }

    LaunchedEffect(language) {
        while (true) {
            val isArabic = language == "ar"
            val locale = if (isArabic) java.util.Locale("ar") else java.util.Locale.ENGLISH
            val date = java.util.Date()
            val timeFormat = java.text.SimpleDateFormat("hh:mm:ss", java.util.Locale.US)
            val amPmFormat = java.text.SimpleDateFormat("a", locale)
            currentTime = "${timeFormat.format(date)} ${amPmFormat.format(date)}"
            currentDate = if (isArabic) {
                val cal = java.util.Calendar.getInstance().apply { time = date }
                val months = arrayOf(
                    "جانفي", "فيفري", "مارس", "أفريل", "ماي", "جوان",
                    "جويلية", "أوت", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
                )
                "${cal.get(java.util.Calendar.DAY_OF_MONTH)} ${months[cal.get(java.util.Calendar.MONTH)]} ${cal.get(java.util.Calendar.YEAR)}"
            } else {
                java.text.SimpleDateFormat("dd MMMM yyyy", locale).format(date)
            }
            delay(1000)
        }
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

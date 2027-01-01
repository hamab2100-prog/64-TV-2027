package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Dvr
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.graphicsLayer
import coil.compose.AsyncImage
import com.example.data.FreeMediaRepository
import com.example.data.MediaModel
import com.example.data.TvSeriesDetails

import com.example.ui.theme.tvFocus

private val DarkBackgroundColor = Color(0xFF0E0728)
private val MediaAccent = Color(0xFF8065D8)

data class MediaServer(
    val id: Int,
    val name: String
)

@Composable
fun MediaDetailsScreen(
    media: MediaModel,
    onWatchNow: (media: MediaModel, streamUrl: String, title: String) -> Unit,
    onBack: () -> Unit,
    loadPluginSeriesDetails: (suspend (String) -> Result<com.sixtyfourtv.cloudstream.runtime.PluginSeriesDetail>)? = null,
    onPlayPluginItem: ((com.example.data.PlaylistItem) -> Unit)? = null
) {
    if (com.example.plugins.PluginHostController.isPluginRef(media.streamVideoUrl) &&
        onPlayPluginItem != null
    ) {
        PluginMediaDetailsContent(
            media = media,
            loadPluginSeriesDetails = loadPluginSeriesDetails,
            onPlayPluginItem = onPlayPluginItem,
            onBack = onBack
        )
        return
    }

    val scrollState = rememberScrollState()
    var revealPoster by remember(media.id) { mutableStateOf(false) }
    var revealDetails by remember(media.id) { mutableStateOf(false) }
    LaunchedEffect(media.id) {
        revealPoster = false
        revealDetails = false
        delay(90)
        revealPoster = true
        delay(130)
        revealDetails = true
    }
    val posterAlpha by animateFloatAsState(if (revealPoster) 1f else 0f, tween(420), label = "detail_poster_reveal")
    val detailsAlpha by animateFloatAsState(if (revealDetails) 1f else 0f, tween(480), label = "detail_text_reveal")

    val isSeries = media.type.equals("series", ignoreCase = true)
    val isSupabaseCatalogItem = media.streamVideoUrl.startsWith("64tv://content/")

    val realTmdbIdInt = remember(media) {
        if (media.tmdbId > 0) media.tmdbId
        else {
            val regex = Regex("""\d+""")
            regex.find(media.id)?.value?.toIntOrNull()
                ?: regex.find(media.streamVideoUrl)?.value?.toIntOrNull()
                ?: 27205
        }
    }

    val tmdbId = realTmdbIdInt.toString()

    var tvSeriesDetails by remember { mutableStateOf<TvSeriesDetails?>(null) }
    var isLoadingDetails by remember { mutableStateOf(false) }

    LaunchedEffect(media, isSeries, realTmdbIdInt, isSupabaseCatalogItem) {
        if (isSeries && !isSupabaseCatalogItem) {
            isLoadingDetails = true
            tvSeriesDetails = null
            try {
                tvSeriesDetails = FreeMediaRepository().fetchTvSeriesDetails(realTmdbIdInt)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Keep the details page usable with its built-in season/episode fallback.
                tvSeriesDetails = null
            } finally {
                isLoadingDetails = false
            }
        }
    }

    val totalSeasons = remember(tvSeriesDetails) {
        tvSeriesDetails?.totalSeasons ?: 3
    }

    var selectedServerIndex by remember { mutableIntStateOf(0) }
    var selectedSeason by remember { mutableIntStateOf(1) }
    var selectedEpisode by remember { mutableIntStateOf(1) }

    val episodesForSelectedSeason = remember(tvSeriesDetails, selectedSeason) {
        tvSeriesDetails?.seasonEpisodesMap?.get(selectedSeason) ?: 12
    }

    val servers = remember {
        listOf(
            MediaServer(0, "سيرفر 1 (VidSrc Pro)"),
            MediaServer(1, "سيرفر 2 (AutoEmbed HD)"),
            MediaServer(2, "سيرفر 3 (VidSrc Me)"),
            MediaServer(3, "سيرفر 4 (MultiEmbed)"),
            MediaServer(4, "سيرفر 5 (2Embed)")
        )
    }

    val finalStreamUrl = remember(media, selectedServerIndex, selectedSeason, selectedEpisode, isSeries, tmdbId) {
        when (selectedServerIndex) {
            0 -> if (!isSeries) "https://vidsrc.to/embed/movie/$tmdbId" else "https://vidsrc.to/embed/tv/$tmdbId/$selectedSeason/$selectedEpisode"
            1 -> if (!isSeries) "https://player.autoembed.cc/embed/movie/$tmdbId" else "https://player.autoembed.cc/embed/tv/$tmdbId/$selectedSeason/$selectedEpisode"
            2 -> if (!isSeries) "https://vidsrc.me/embed/movie?tmdb=$tmdbId" else "https://vidsrc.me/embed/tv?tmdb=$tmdbId&season=$selectedSeason&episode=$selectedEpisode"
            3 -> if (!isSeries) "https://multiembed.mov/?video_id=$tmdbId&tmdb=1" else "https://multiembed.mov/?video_id=$tmdbId&tmdb=1&s=$selectedSeason&e=$selectedEpisode"
            4 -> if (!isSeries) "https://www.2embed.cc/embed/$tmdbId" else "https://www.2embed.cc/embedtv/$tmdbId&s=$selectedSeason&e=$selectedEpisode"
            else -> if (media.streamVideoUrl.isNotBlank()) media.streamVideoUrl else "https://vidsrc.to/embed/movie/$tmdbId"
        }
    }

    val displayTitle = remember(media, isSeries, selectedSeason, selectedEpisode) {
        if (!isSeries) media.title else "${media.title} - الموسم $selectedSeason الحلقة $selectedEpisode"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackgroundColor)
    ) {
        AsyncImage(
            model = if (media.backdropUrl.isNotBlank()) media.backdropUrl else media.posterUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().blur(24.dp).graphicsLayer { scaleX = 1.08f; scaleY = 1.08f }
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    listOf(
                        DarkBackgroundColor.copy(alpha = 0.52f),
                        DarkBackgroundColor.copy(alpha = 0.90f),
                        DarkBackgroundColor.copy(alpha = 0.98f)
                    )
                )
            )
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(DarkBackgroundColor.copy(alpha = 0.45f), Color.Transparent, DarkBackgroundColor.copy(alpha = 0.98f))
                )
            )
        )
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            // Portrait artwork stays in a consistent poster frame over the blurred cinematic backdrop.
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.31f)
                    .graphicsLayer { alpha = posterAlpha; translationY = (1f - posterAlpha) * 28f },
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = media.posterUrl.ifBlank { media.backdropUrl },
                    contentDescription = media.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth(0.84f)
                        .fillMaxHeight(0.78f)
                        .clip(RoundedCornerShape(12.dp))
                )

                // Top Bar Action (Back)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.Start
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.Black.copy(alpha = 0.6f))
                            .tvFocus(
                                shape = RoundedCornerShape(20.dp),
                                scaleFactor = 1.15f,
                                focusedBorderColor = Color(0xFF65C8E8),
                                focusedBorderWidth = 3.dp
                            )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "رجوع",
                            tint = Color.White
                        )
                    }
                }
            }

            // Main Content Body
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .graphicsLayer { alpha = detailsAlpha; translationY = (1f - detailsAlpha) * 34f }
                    .verticalScroll(scrollState)
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Type Badge
                    Surface(
                        color = if (media.type == "series") Color(0xFF65C8E8) else MediaAccent,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (media.type == "series") Icons.Default.Tv else Icons.Default.Movie,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (media.type == "series") "مسلسل TV" else "فيلم TMDB",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (media.rating > 0.0) {
                        Surface(
                            color = Color(0xFF65C8E8),
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = "★ ${media.rating} TMDB",
                                color = Color.Black,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (media.releaseDate.isNotBlank()) {
                        Surface(
                            color = Color.DarkGray,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = media.releaseDate.take(4),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // Title
                Text(
                    text = media.title,
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Black,
                    lineHeight = 34.sp
                )

                // Badges Row
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "جودة عالية 1080p",
                        color = Color(0xFF7C877A),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "•",
                        color = Color.Gray
                    )
                    Text(
                        text = "بث مباشر سريع",
                        color = Color.LightGray,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "•",
                        color = Color.Gray
                    )
                    Text(
                        text = "مجاني 100%",
                        color = Color.LightGray,
                        fontSize = 12.sp
                    )
                }

                // Server Selector Section
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF29204D))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Dvr,
                            contentDescription = null,
                            tint = MediaAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "اختر سيرفر البث (Server):",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        servers.forEach { srv ->
                            val isSelected = (srv.id == selectedServerIndex)
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedServerIndex = srv.id },
                                label = {
                                    Text(
                                        text = srv.name,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.White else Color.LightGray
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MediaAccent,
                                    containerColor = Color(0xFF29204D)
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.tvFocus(
                                    shape = RoundedCornerShape(16.dp),
                                    scaleFactor = 1.08f,
                                    focusedBorderColor = Color(0xFFB8B1D0),
                                    focusedBorderWidth = 2.5.dp
                                )
                            )
                        }
                    }
                }

                // If Series: Seasons & Episodes Selection Section
                if (isSeries) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF171033))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Season Header & Chips
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "اختر الموسم (Season):",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (isLoadingDetails) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = MediaAccent,
                                    strokeWidth = 2.dp
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            (1..totalSeasons).forEach { seasonNum ->
                                val isSelected = (seasonNum == selectedSeason)
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        selectedSeason = seasonNum
                                        selectedEpisode = 1
                                    },
                                    label = {
                                        Text(
                                            text = "الموسم $seasonNum",
                                            fontSize = 13.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) Color.White else Color.LightGray
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color(0xFF65C8E8),
                                        containerColor = Color(0xFF29204D)
                                    ),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.tvFocus(
                                        shape = RoundedCornerShape(16.dp),
                                        scaleFactor = 1.08f,
                                        focusedBorderColor = Color(0xFFB8B1D0),
                                        focusedBorderWidth = 2.5.dp
                                    )
                                )
                            }
                        }

                        Divider(color = Color(0xFF514477), thickness = 1.dp)

                        // Episode Header & Horizontal Scroll
                        Text(
                            text = "الحلقات (الموسم $selectedSeason) - اضغط لتحديد الحلقة:",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            (1..episodesForSelectedSeason).forEach { epNum ->
                                val isSelected = (epNum == selectedEpisode)
                                Button(
                                    onClick = {
                                        selectedEpisode = epNum
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isSelected) MediaAccent else Color(0xFF29204D),
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.tvFocus(
                                        shape = RoundedCornerShape(8.dp),
                                        scaleFactor = 1.10f,
                                        focusedBorderColor = Color(0xFFB8B1D0),
                                        focusedBorderWidth = 2.5.dp
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = if (isSelected) Color.White else Color.Gray
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "الحلقة $epNum",
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                }

                // BIG "Watch Now" (شاهد الآن) BUTTON WITH TV FOCUS
                Button(
                    onClick = { onWatchNow(media, finalStreamUrl, displayTitle) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .tvFocus(
                            shape = RoundedCornerShape(12.dp),
                            scaleFactor = 1.06f,
                            focusedBorderColor = Color(0xFFB8B1D0),
                            focusedBorderWidth = 3.5.dp,
                            elevationDp = 20.dp
                        ),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MediaAccent,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "شاهد الآن",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isSeries) "تشغيل $displayTitle" else "شاهد الآن (Watch Now)",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Overview / Story Section
                Text(
                    text = "القصة والتفاصيل",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = if (media.overview.isNotBlank()) media.overview else "لا يوجد وصف متوفر لهذا العمل السينمائي.",
                    color = Color(0xFFCCCCCC),
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    textAlign = TextAlign.Start
                )

                Spacer(modifier = Modifier.height(30.dp))
            }
        }
    }
}

package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.graphicsLayer
import coil.compose.AsyncImage
import com.example.data.MediaModel
import com.example.data.FreeMediaRepository
import com.example.data.PlaylistItem
import com.example.plugins.PluginHostController
import com.example.ui.theme.tvFocus
import com.sixtyfourtv.cloudstream.runtime.PluginEpisode
import com.sixtyfourtv.cloudstream.runtime.PluginSeriesDetail

private val DetailBgBlack = Color(0xFF0E0728)
private val DetailCardDark = Color(0xFF171033)
private val DetailBorderDark = Color(0xFF514477)
private val DetailGold = Color(0xFF75D5F2)
private val DetailTextMuted = Color(0xFFB8B1D0)

@Composable
internal fun PluginMediaDetailsContent(
    media: MediaModel,
    loadPluginSeriesDetails: (suspend (String) -> Result<PluginSeriesDetail>)?,
    onPlayPluginItem: (PlaylistItem) -> Unit,
    onBack: () -> Unit
) {
    val isSeries = media.type.equals("series", ignoreCase = true)
    var detail by remember(media.streamVideoUrl) { mutableStateOf<PluginSeriesDetail?>(null) }
    var tmdbMetadata by remember(media.streamVideoUrl) { mutableStateOf<MediaModel?>(null) }
    var isLoading by remember(media.streamVideoUrl) { mutableStateOf(true) }
    var errorMessage by remember(media.streamVideoUrl) { mutableStateOf<String?>(null) }
    var retryTick by remember { mutableIntStateOf(0) }
    var selectedSeason by remember { mutableIntStateOf(1) }
    var revealHero by remember(media.streamVideoUrl) { mutableStateOf(false) }
    var revealContent by remember(media.streamVideoUrl) { mutableStateOf(false) }
    LaunchedEffect(media.streamVideoUrl) {
        revealHero = false
        revealContent = false
        delay(100)
        revealHero = true
        delay(150)
        revealContent = true
    }
    val heroAlpha by animateFloatAsState(if (revealHero) 1f else 0f, tween(420), label = "plugin_hero_reveal")
    val contentAlpha by animateFloatAsState(if (revealContent) 1f else 0f, tween(480), label = "plugin_content_reveal")

    val decodedRef = remember(media.streamVideoUrl) {
        PluginHostController.decodeRef(media.streamVideoUrl)
    }

    LaunchedEffect(media.streamVideoUrl, media.title, isSeries, retryTick) {
        isLoading = true
        errorMessage = null
        try {
            if (isSeries) {
                if (loadPluginSeriesDetails == null) {
                    errorMessage = "خدمة تفاصيل المسلسل غير متاحة حالياً"
                } else {
                    val result = loadPluginSeriesDetails(media.streamVideoUrl)
                    result.onSuccess { loaded ->
                        detail = loaded
                        selectedSeason = loaded.seasons.keys.firstOrNull() ?: 1
                    }.onFailure { error ->
                        errorMessage = error.message?.takeIf { it.isNotBlank() }
                            ?: "تعذر جلب تفاصيل المسلسل والحلقات"
                    }
                }
            } else {
                // Enrich movie details without changing the add-on playback reference.
                val matches = FreeMediaRepository().searchMediaFromTmdb(media.title)
                tmdbMetadata = matches.firstOrNull {
                    it.type.equals("movie", ignoreCase = true) &&
                        it.title.trim().equals(media.title.trim(), ignoreCase = true)
                } ?: matches.firstOrNull { it.type.equals("movie", ignoreCase = true) }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            errorMessage = if (isSeries) {
                error.message?.takeIf { it.isNotBlank() } ?: "تعذر تحميل تفاصيل المسلسل"
            } else {
                "تعذر جلب معلومات إضافية لهذا الفيلم"
            }
        } finally {
            isLoading = false
        }
    }

    BackHandler(enabled = true) { onBack() }

    val displayTitle = detail?.title?.ifBlank { media.title } ?: tmdbMetadata?.title?.ifBlank { media.title } ?: media.title
    val displayPlot = detail?.plot?.ifBlank { tmdbMetadata?.overview?.ifBlank { media.overview } ?: media.overview }
        ?: tmdbMetadata?.overview?.ifBlank { media.overview } ?: media.overview
    val displayBackdrop = detail?.backgroundUrl?.ifBlank { detail?.posterUrl.orEmpty() }.orEmpty()
        .ifBlank { tmdbMetadata?.backdropUrl?.ifBlank { media.backdropUrl.ifBlank { media.posterUrl } } ?: media.backdropUrl.ifBlank { media.posterUrl } }
    val displayPoster = detail?.posterUrl?.ifBlank { tmdbMetadata?.posterUrl ?: media.posterUrl }
        ?: tmdbMetadata?.posterUrl?.ifBlank { media.posterUrl } ?: media.posterUrl
    val displayYear = detail?.year?.toString()?.takeIf { it.isNotBlank() }
        ?: tmdbMetadata?.releaseDate?.takeIf { it.isNotBlank() } ?: media.releaseDate
    val displayRating: Double = detail?.rating?.toDouble() ?: tmdbMetadata?.rating ?: media.rating

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DetailBgBlack)
            .testTag("plugin_media_details_root")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(270.dp)
                    .graphicsLayer { alpha = heroAlpha; translationY = (1f - heroAlpha) * 24f }
            ) {
                if (displayBackdrop.isNotBlank()) {
                    AsyncImage(
                        model = displayBackdrop,
                        contentDescription = displayTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().blur(24.dp).graphicsLayer { scaleX = 1.08f; scaleY = 1.08f }
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.45f),
                                    Color.Transparent,
                                    DetailBgBlack
                                )
                            )
                        )
                )
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .safeDrawingPadding()
                        .padding(12.dp)
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f))
                        .tvFocus(shape = CircleShape)
                        .testTag("plugin_details_back_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = DetailGold)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 820.dp)
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .graphicsLayer { alpha = contentAlpha; translationY = (1f - contentAlpha) * 30f },
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    if (displayPoster.isNotBlank()) {
                        AsyncImage(
                            model = displayPoster,
                            contentDescription = displayTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(104.dp)
                                .height(154.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(DetailCardDark)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = displayTitle,
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (displayYear.isNotBlank()) {
                                Text(displayYear, color = DetailTextMuted, fontSize = 13.sp)
                            }
                            if (displayRating > 0.0) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Default.Star, contentDescription = null, tint = DetailGold, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = String.format(java.util.Locale.US, "%.1f", displayRating),
                                        color = DetailGold,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            if (detail?.isAnime == true || media.overview.contains("أنمي")) {
                                Surface(
                                    color = DetailGold.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "أنمي",
                                        color = DetailGold,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        if (!isSeries) {
                            Button(
                                onClick = {
                                    onPlayPluginItem(
                                        PlaylistItem(
                                            id = media.id.hashCode(),
                                            title = displayTitle,
                                            url = media.streamVideoUrl,
                                            logoUrl = displayPoster,
                                            category = "MOVIE",
                                            groupName = media.overview
                                        )
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = DetailGold, contentColor = Color.Black),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .tvFocus(shape = RoundedCornerShape(12.dp))
                                    .testTag("plugin_movie_play_btn")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("تشغيل الآن", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                        }
                    }
                }

                if (displayPlot.isNotBlank()) {
                    Text(
                        text = displayPlot,
                        color = Color(0xFFD5DAE8),
                        fontSize = 14.sp,
                        lineHeight = 22.sp
                    )
                }

                if (detail?.tags?.isNotEmpty() == true) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        detail!!.tags.take(8).forEach { tag ->
                            Surface(
                                color = DetailCardDark,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, DetailBorderDark)
                            ) {
                                Text(
                                    text = tag,
                                    color = DetailTextMuted,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                if (isSeries) {
                    HorizontalDivider(color = DetailBorderDark)
                    Text(
                        text = "المواسم والحلقات",
                        color = DetailGold,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )

                    when {
                        isLoading -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(color = DetailGold, modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp)
                                Spacer(Modifier.width(12.dp))
                                Text("جاري تحميل المواسم والحلقات...", color = Color.White, fontSize = 13.sp)
                            }
                        }
                        errorMessage != null -> {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF281214)),
                                border = BorderStroke(1.dp, Color(0xFFFF5A5F)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = Color(0xFFFF5A5F))
                                    Text(
                                        text = errorMessage.orEmpty(),
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { retryTick++ },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = "إعادة المحاولة", tint = DetailGold)
                                    }
                                }
                            }
                        }
                        detail != null && detail!!.seasons.isNotEmpty() -> {
                            val seasons = detail!!.seasons
                            if (seasons.size > 1) {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    seasons.keys.forEach { seasonNum ->
                                        val selected = seasonNum == selectedSeason
                                        Surface(
                                            color = if (selected) DetailGold else DetailCardDark,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, if (selected) DetailGold else DetailBorderDark),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .tvFocus(shape = RoundedCornerShape(10.dp))
                                                .clickable { selectedSeason = seasonNum }
                                        ) {
                                            Box(
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "الموسم $seasonNum",
                                                    color = if (selected) Color.Black else Color.White,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            val episodes: List<PluginEpisode> = seasons[selectedSeason].orEmpty()
                            episodes.forEach { ep ->
                                val pluginId = decodedRef?.pluginId ?: detail!!.pluginId
                                val epRef = PluginHostController.encodeRef(
                                    pluginId = pluginId,
                                    itemUrl = ep.dataUrl,
                                    isEpisode = true
                                )
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = DetailCardDark),
                                    border = BorderStroke(1.dp, DetailBorderDark),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp)
                                        .tvFocus(shape = RoundedCornerShape(12.dp))
                                        .clickable {
                                            onPlayPluginItem(
                                                PlaylistItem(
                                                    id = PluginHostController.deterministicNegativeId(pluginId, "SERIES", ep.dataUrl),
                                                    title = "$displayTitle - م${ep.season} ح${ep.episodeNumber}",
                                                    url = epRef,
                                                    logoUrl = ep.posterUrl.ifBlank { displayPoster },
                                                    category = "SERIES",
                                                    groupName = displayTitle
                                                )
                                            )
                                        }
                                        .testTag("plugin_episode_${ep.season}_${ep.episodeNumber}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(DetailGold.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = DetailGold)
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${ep.episodeNumber}. ${ep.title}",
                                                color = Color.White,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (ep.description.isNotBlank()) {
                                                Text(
                                                    text = ep.description,
                                                    color = DetailTextMuted,
                                                    fontSize = 12.sp,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (ep.runtimeMinutes != null && ep.runtimeMinutes!! > 0) {
                                            Text(
                                                text = "${ep.runtimeMinutes} د",
                                                color = DetailGold,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        else -> {
                            Text(
                                text = "لا توجد حلقات متاحة حالياً من هذه الإضافة.",
                                color = DetailTextMuted,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(vertical = 16.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

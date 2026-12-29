package com.example.data

import java.io.Serializable

data class RenderCaptionItem(
    val id: String = "",
    val language: String = "",
    val url: String = "",
    val format: String = ""
) : Serializable

data class RenderStreamInfo(
    val streamUrl: String = "",
    val quality: String = "",
    val captions: List<RenderCaptionItem> = emptyList()
) : Serializable

data class RenderMediaItem(
    val id: Int = 0,
    val name: String = "",
    val title: String = "",
    val originalTitle: String = "",
    val originalLanguage: String = "en",
    val posterUrl: String = "",
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val slug: String = "",
    val subjectId: String = "",
    val badge: String = "",
    val rating: String = "8.0",
    val voteAverage: Double = 8.0,
    val year: String = "2026",
    val releaseDate: String = "2026-01-01",
    val overview: String = "",
    val backdropUrl: String = "",
    val category: String = "MOVIE",
    val mediaType: String = "movie",
    val genreIds: List<Int> = emptyList()
) : Serializable {
    val formattedPosterUrl: String
        get() {
            var url = posterUrl.trim()
            if (url.isBlank() || url == "null") {
                val path = posterPath ?: backdropPath
                if (!path.isNullOrBlank() && path != "null") {
                    val cleanPath = if (path.startsWith("/")) path else "/$path"
                    url = "https://image.tmdb.org/t/p/w500$cleanPath"
                } else if (backdropUrl.isNotBlank() && backdropUrl != "null") {
                    url = backdropUrl.trim()
                }
            }
            if (url.startsWith("http://")) {
                url = url.replace("http://", "https://")
            }
            if (url.isBlank() || url == "null" || !url.startsWith("http")) {
                url = "https://image.tmdb.org/t/p/w500/1pdfLPoWuVsy24fVnyChmR5fWi5.jpg"
            }
            return url
        }

    private fun String?.isNull_or_blank(): Boolean = this == null || this.trim().isEmpty()

    fun toPlaylistItem(categoryParam: String = "MOVIE"): PlaylistItem {
        val itemTitle = title.ifBlank { name }
        return PlaylistItem(
            title = itemTitle,
            url = slug,
            logoUrl = formattedPosterUrl,
            category = category,
            groupName = if (badge.isNotBlank()) badge else "M3U"
        )
    }
}

data class EmbedSeasonInfo(
    val id: Int = 0,
    val seasonNumber: Int = 1,
    val episodeCount: Int = 10,
    val name: String = "",
    val posterUrl: String = ""
) : Serializable

data class EmbedTvDetails(
    val id: Int = 0,
    val name: String = "",
    val numberOfSeasons: Int = 1,
    val numberOfEpisodes: Int = 10,
    val seasons: List<EmbedSeasonInfo> = emptyList(),
    val overview: String = "",
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val rating: String = "8.0",
    val genres: List<String> = emptyList()
) : Serializable

data class RenderSection(
    val title: String,
    val items: List<RenderMediaItem>
) : Serializable

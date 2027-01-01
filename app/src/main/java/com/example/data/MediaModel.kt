package com.example.data

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class MediaModel(
    @Json(name = "id") val id: String,
    @Json(name = "title") val title: String,
    @Json(name = "poster_url") val posterUrl: String,
    @Json(name = "overview") val overview: String,
    @Json(name = "stream_video_url") val streamVideoUrl: String,
    @Json(name = "type") val type: String = "movie",
    @Json(name = "rating") val rating: Double = 0.0,
    @Json(name = "backdrop_url") val backdropUrl: String = "",
    @Json(name = "release_date") val releaseDate: String = "",
    @Json(name = "tmdb_id") val tmdbId: Int = 0,
    @Json(name = "is_anime") val isAnime: Boolean = false,
    @Json(name = "source_plugin_id") val sourcePluginId: String = ""
)


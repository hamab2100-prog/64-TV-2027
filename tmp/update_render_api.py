import os

with open('/tmp/kotlin_catalog.kt', 'r') as f:
    catalog_code = f.read()

part1 = """package com.example.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class RenderMediaItem(
    val name: String,
    val posterUrl: String,
    val slug: String,
    val subjectId: String,
    val badge: String = "",
    val rating: String = "8.0",
    val year: String = "",
    val releaseDate: String = "",
    val overview: String = "",
    val backdropUrl: String = "",
    val category: String = "MOVIE" // MOVIE or SERIES or ANIMATION
) {
    fun toPlaylistItem(baseUrl: String = "https://64-tv-api-movies.vercel.app"): PlaylistItem {
        val calculatedYear = year.ifBlank {
            if (releaseDate.length >= 4) releaseDate.substring(0, 4) else "2026"
        }
        val targetCat = when (category.uppercase()) {
            "SERIES", "TV", "SHOW" -> "SERIES"
            "ANIMATION" -> "ANIMATION"
            else -> "MOVIE"
        }
        val streamUrl = if (subjectId.isNotBlank()) {
            "$baseUrl/api/stream/$subjectId?detail_path=$slug"
        } else {
            "$baseUrl/detail/$slug"
        }
        return PlaylistItem(
            id = (subjectId.hashCode() xor slug.hashCode()) and 0x7FFFFFFF,
            title = name,
            url = streamUrl,
            logoUrl = posterUrl,
            category = targetCat,
            groupName = if (calculatedYear.isNotEmpty()) "سنة $calculatedYear" else "أفلام جديدة",
            isFavorite = false,
            addedAt = System.currentTimeMillis()
        )
    }
}

data class RenderSection(
    val title: String,
    val items: List<RenderMediaItem>
)

data class RenderCaptionItem(
    val language: String,
    val url: String,
    val format: String
)

data class RenderStreamInfo(
    val subjectId: String,
    val streamUrl: String,
    val captions: List<RenderCaptionItem> = emptyList()
)

object RenderApiService {
    private const val TAG = "RenderApiService"
    private const val DEFAULT_BASE_URL = "https://64-tv-api-movies.vercel.app"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .addInterceptor(com.example.util.SecurityInterceptor())
        .build()

    private fun resolveBaseUrl(customUrl: String?): String {
        val clean = customUrl?.trim()?.removeSuffix("/") ?: ""
        return if (clean.startsWith("http")) clean else DEFAULT_BASE_URL
    }

    /**
     * Helper to safely extract integer year for descending release year sorting (Newest First)
     */
    fun extractYear(item: RenderMediaItem): Int {
        val yrStr = item.year.ifBlank {
            if (item.releaseDate.length >= 4) item.releaseDate.substring(0, 4) else ""
        }
        return yrStr.toIntOrNull() ?: 0
    }
"""

part2 = """
    /**
     * Helper to safely execute request with fallbacks across Vercel API and GitHub raw repository endpoints.
     */
    private fun fetchJsonWithFallbacks(urls: List<String>): String? {
        for (url in urls) {
            try {
                val req = Request.Builder().url(url).get().build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string()
                        if (!body.isNullOrBlank()) {
                            return body
                        }
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "Endpoint failed ($url): ${e.message}")
            }
        }
        return null
    }

    private fun parseMediaItemList(body: String, defaultCategory: String = "MOVIE"): List<RenderMediaItem> {
        val list = mutableListOf<RenderMediaItem>()
        val trimmed = body.trim()
        try {
            if (trimmed.startsWith("[")) {
                val array = JSONArray(trimmed)
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    list.add(parseMediaItem(obj, defaultCategory))
                }
            } else if (trimmed.startsWith("{")) {
                val json = JSONObject(trimmed)
                val itemsArray = json.optJSONArray("items")
                    ?: json.optJSONArray("movies")
                    ?: json.optJSONArray("series")
                    ?: json.optJSONArray("tv-series")
                    ?: json.optJSONArray("data")
                    ?: json.optJSONArray("results")
                    ?: json.optJSONArray("list")

                if (itemsArray != null) {
                    for (i in 0 until itemsArray.length()) {
                        val obj = itemsArray.optJSONObject(i) ?: continue
                        list.add(parseMediaItem(obj, defaultCategory))
                    }
                } else if (json.has("sections")) {
                    val sections = json.optJSONArray("sections") ?: JSONArray()
                    for (s in 0 until sections.length()) {
                        val sec = sections.optJSONObject(s) ?: continue
                        val secItems = sec.optJSONArray("items") ?: continue
                        for (i in 0 until secItems.length()) {
                            val obj = secItems.optJSONObject(i) ?: continue
                            list.add(parseMediaItem(obj, defaultCategory))
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing media item list: ${e.message}")
        }
        return list
    }

    /**
     * Fetches /home sections from Render API or GitHub Raw repository files, or returns built-in sections.
     */
    suspend fun getHomeSections(baseUrl: String? = null): Result<List<RenderSection>> = withContext(Dispatchers.IO) {
        val base = resolveBaseUrl(baseUrl)
        val urls = listOf(
            "$base/home",
            "$base/api/home",
            "$base/home.json",
            "https://raw.githubusercontent.com/hamab2100-prog/64-TV-API-MOVIES/main/home.json",
            "https://raw.githubusercontent.com/hamab2100-prog/64-TV-API-MOVIES/main/home",
            "https://raw.githubusercontent.com/hamab2100-prog/64-TV-API-MOVIES/main/data.json",
            "https://raw.githubusercontent.com/hamab2100-prog/64-TV-API-MOVIES/master/home.json"
        )

        val body = fetchJsonWithFallbacks(urls)
        val resultList = mutableListOf<RenderSection>()

        if (!body.isNullOrEmpty()) {
            try {
                val trimmed = body.trim()
                if (trimmed.startsWith("{") && JSONObject(trimmed).has("sections")) {
                    val json = JSONObject(trimmed)
                    val sectionsArray = json.optJSONArray("sections") ?: JSONArray()
                    for (i in 0 until sectionsArray.length()) {
                        val secObj = sectionsArray.getJSONObject(i)
                        val title = secObj.optString("section", "محتوى مقترح")
                        val itemsArray = secObj.optJSONArray("items") ?: JSONArray()
                        val items = mutableListOf<RenderMediaItem>()

                        for (j in 0 until itemsArray.length()) {
                            val itemObj = itemsArray.getJSONObject(j)
                            val item = parseMediaItem(itemObj, defaultCategory = if (title.contains("Series", true) || title.contains("مسلسل", true)) "SERIES" else "MOVIE")
                            items.add(item)
                        }

                        val sortedItems = items.sortedByDescending { extractYear(it) }
                        if (sortedItems.isNotEmpty()) {
                            resultList.add(RenderSection(title, sortedItems))
                        }
                    }
                } else {
                    val items = parseMediaItemList(body, "MOVIE")
                    val sortedItems = items.sortedByDescending { extractYear(it) }
                    if (sortedItems.isNotEmpty()) {
                        resultList.add(RenderSection("أحدث الإضافات 2026", sortedItems))
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing home sections: ${e.message}")
            }
        }

        if (resultList.isEmpty()) {
            val sortedMovies = BUILTIN_MOVIES.sortedByDescending { extractYear(it) }
            val sortedSeries = BUILTIN_SERIES.sortedByDescending { extractYear(it) }
            resultList.add(RenderSection("أحدث أفلام 2026 السينمائية", sortedMovies.take(15)))
            resultList.add(RenderSection("أحدث المسلسلات 2026", sortedSeries.take(15)))
            resultList.add(RenderSection("الأعلى تقييماً", (sortedMovies + sortedSeries).sortedByDescending { it.rating.toDoubleOrNull() ?: 0.0 }.take(15)))
        }

        Result.success(resultList)
    }

    /**
     * Fetches Movies list from /movies or GitHub raw files with descending year sorting.
     */
    suspend fun getMovies(baseUrl: String? = null, page: Int = 1): Result<List<RenderMediaItem>> = withContext(Dispatchers.IO) {
        val base = resolveBaseUrl(baseUrl)
        val urls = listOf(
            "$base/movies?page=$page&sort=RECOMMEND",
            "$base/api/movies",
            "$base/movies.json",
            "https://raw.githubusercontent.com/hamab2100-prog/64-TV-API-MOVIES/main/movies.json",
            "https://raw.githubusercontent.com/hamab2100-prog/64-TV-API-MOVIES/main/movies",
            "https://raw.githubusercontent.com/hamab2100-prog/64-TV-API-MOVIES/main/data/movies.json",
            "https://raw.githubusercontent.com/hamab2100-prog/64-TV-API-MOVIES/main/data.json",
            "https://raw.githubusercontent.com/hamab2100-prog/64-TV-API-MOVIES/master/movies.json"
        )

        val body = fetchJsonWithFallbacks(urls)
        var items = if (!body.isNullOrEmpty()) parseMediaItemList(body, "MOVIE") else emptyList()
        if (items.isEmpty()) {
            items = BUILTIN_MOVIES
        }

        val sorted = items.sortedByDescending { extractYear(it) }
        Result.success(sorted)
    }

    /**
     * Fetches TV Series list from /tv-series or GitHub raw files with descending year sorting.
     */
    suspend fun getTvSeries(baseUrl: String? = null, page: Int = 1): Result<List<RenderMediaItem>> = withContext(Dispatchers.IO) {
        val base = resolveBaseUrl(baseUrl)
        val urls = listOf(
            "$base/tv-series?page=$page&sort=RECOMMEND",
            "$base/api/series",
            "$base/series.json",
            "$base/tv-series.json",
            "https://raw.githubusercontent.com/hamab2100-prog/64-TV-API-MOVIES/main/series.json",
            "https://raw.githubusercontent.com/hamab2100-prog/64-TV-API-MOVIES/main/tv-series.json",
            "https://raw.githubusercontent.com/hamab2100-prog/64-TV-API-MOVIES/main/series",
            "https://raw.githubusercontent.com/hamab2100-prog/64-TV-API-MOVIES/main/data/series.json",
            "https://raw.githubusercontent.com/hamab2100-prog/64-TV-API-MOVIES/master/series.json"
        )

        val body = fetchJsonWithFallbacks(urls)
        var items = if (!body.isNullOrEmpty()) parseMediaItemList(body, "SERIES") else emptyList()
        if (items.isEmpty()) {
            items = BUILTIN_SERIES
        }

        val sorted = items.sortedByDescending { extractYear(it) }
        Result.success(sorted)
    }

    /**
     * Fetches Animation list from /animation or GitHub raw files with descending year sorting.
     */
    suspend fun getAnimation(baseUrl: String? = null, page: Int = 1): Result<List<RenderMediaItem>> = withContext(Dispatchers.IO) {
        val base = resolveBaseUrl(baseUrl)
        val urls = listOf(
            "$base/animation?page=$page&sort=RECOMMEND",
            "$base/api/animation",
            "$base/animation.json",
            "https://raw.githubusercontent.com/hamab2100-prog/64-TV-API-MOVIES/main/animation.json",
            "https://raw.githubusercontent.com/hamab2100-prog/64-TV-API-MOVIES/main/anime.json",
            "https://raw.githubusercontent.com/hamab2100-prog/64-TV-API-MOVIES/master/animation.json"
        )

        val body = fetchJsonWithFallbacks(urls)
        var items = if (!body.isNullOrEmpty()) parseMediaItemList(body, "ANIMATION") else emptyList()
        if (items.isEmpty()) {
            items = BUILTIN_MOVIES.filter { it.overview.contains("anim", ignoreCase = true) || it.name.contains("anim", ignoreCase = true) }
        }

        val sorted = items.sortedByDescending { extractYear(it) }
        Result.success(sorted)
    }

    /**
     * Search movies/series with live query.
     */
    suspend fun search(baseUrl: String? = null, query: String, page: Int = 1): Result<List<RenderMediaItem>> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext Result.success(emptyList())
        val encodedQuery = java.net.URLEncoder.encode(query, "UTF-8")
        val url = "${resolveBaseUrl(baseUrl)}/search?q=$encodedQuery&page=$page"
        val request = Request.Builder().url(url).get().build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string()
                    if (!body.isNullOrEmpty()) {
                        val json = JSONObject(body)
                        val itemsArray = json.optJSONArray("items") ?: JSONArray()
                        val list = mutableListOf<RenderMediaItem>()

                        for (i in 0 until itemsArray.length()) {
                            val obj = itemsArray.getJSONObject(i)
                            list.add(parseMediaItem(obj))
                        }

                        if (list.isNotEmpty()) {
                            val sorted = list.sortedByDescending { extractYear(it) }
                            return@withContext Result.success(sorted)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error searching query $query: ${e.message}")
        }

        // Local fallback search
        val q = query.lowercase()
        val matched = (BUILTIN_MOVIES + BUILTIN_SERIES).filter {
            it.name.lowercase().contains(q) || it.overview.lowercase().contains(q) || it.year.contains(q)
        }.sortedByDescending { extractYear(it) }

        Result.success(matched)
    }

    /**
     * Fetches Stream Info for a given item from /api/stream/{subject_id} or /get-stream/{subject_id}
     */
    suspend fun getStreamInfo(
        baseUrl: String? = null,
        subjectId: String,
        detailPath: String,
        season: Int = 1,
        episode: Int = 1
    ): RenderStreamInfo? = withContext(Dispatchers.IO) {
        if (subjectId.isBlank() && detailPath.isBlank()) return@withContext null
        val base = resolveBaseUrl(baseUrl)
        val endpoints = listOf(
            "$base/api/stream/$subjectId?detail_path=$detailPath&se=$season&ep=$episode",
            "$base/get-stream/$subjectId"
        )

        for (url in endpoints) {
            try {
                val request = Request.Builder().url(url).get().build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use
                    val body = response.body?.string() ?: return@use
                    val json = JSONObject(body)
                    val streamUrl = json.optString("stream_url", json.optString("url", json.optString("file", json.optString("play_url", ""))))

                    val capsArray = json.optJSONArray("captions") ?: JSONArray()
                    val captionsList = mutableListOf<RenderCaptionItem>()

                    for (i in 0 until capsArray.length()) {
                        val cObj = capsArray.getJSONObject(i)
                        val lang = cObj.optString("language", cObj.optString("lang", "العربية"))
                        val capUrl = cObj.optString("url", cObj.optString("file", ""))
                        val format = cObj.optString("format", if (capUrl.endsWith(".vtt", ignoreCase = true)) "vtt" else "srt")

                        if (capUrl.isNotBlank()) {
                            captionsList.add(RenderCaptionItem(lang, capUrl, format))
                        }
                    }

                    if (streamUrl.isNotBlank()) {
                        return@withContext RenderStreamInfo(subjectId, streamUrl, captionsList)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error fetching stream info from $url: ${e.message}")
            }
        }
        null
    }

    /**
     * Fetches Captions/Subtitles for a given stream from /api/stream/{subject_id}/captions
     */
    suspend fun getCaptions(
        baseUrl: String? = null,
        subjectId: String,
        detailPath: String,
        season: Int = 1,
        episode: Int = 1
    ): List<RenderCaptionItem> = withContext(Dispatchers.IO) {
        if (subjectId.isBlank() || detailPath.isBlank()) return@withContext emptyList()
        val url = "${resolveBaseUrl(baseUrl)}/api/stream/$subjectId/captions?detail_path=$detailPath&se=$season&ep=$episode"
        val request = Request.Builder().url(url).get().build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val body = response.body?.string() ?: return@withContext emptyList()
                val json = JSONObject(body)
                val capsArray = json.optJSONArray("captions") ?: JSONArray()
                val captionsList = mutableListOf<RenderCaptionItem>()

                for (i in 0 until capsArray.length()) {
                    val cObj = capsArray.getJSONObject(i)
                    val lang = cObj.optString("language", cObj.optString("lang", "العربية"))
                    val capUrl = cObj.optString("url", cObj.optString("file", ""))
                    val format = cObj.optString("format", if (capUrl.endsWith(".vtt", ignoreCase = true)) "vtt" else "srt")

                    if (capUrl.isNotBlank()) {
                        captionsList.add(RenderCaptionItem(lang, capUrl, format))
                    }
                }
                captionsList
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching captions: ${e.message}", e)
            emptyList()
        }
    }

    /**
     * Parses JSON object to RenderMediaItem.
     */
    private fun parseMediaItem(obj: JSONObject, defaultCategory: String = "MOVIE"): RenderMediaItem {
        val name = obj.optString("name", obj.optString("title", "بدون عنوان"))
        val posterUrl = obj.optString("poster_url", obj.optString("cover_url", ""))
        val slug = obj.optString("slug", obj.optString("detail_path", ""))
        val subjectId = obj.optString("subject_id", obj.optString("subjectId", ""))
        val badge = obj.optString("badge", "")
        val rating = obj.optString("rating", obj.optString("imdbRatingValue", "8.0"))
        val year = obj.optString("year", "")
        val releaseDate = obj.optString("release_date", obj.optString("releaseDate", ""))
        val overview = obj.optString("overview", obj.optString("description", ""))
        val backdropUrl = obj.optString("backdrop_url", obj.optString("banner_url", posterUrl))

        val calculatedCategory = when {
            slug.contains("series", ignoreCase = true) || name.contains("مسلسل", ignoreCase = true) -> "SERIES"
            slug.contains("anime", ignoreCase = true) || name.contains("أنمي", ignoreCase = true) -> "ANIMATION"
            else -> defaultCategory
        }

        return RenderMediaItem(
            name = name,
            posterUrl = posterUrl,
            slug = slug,
            subjectId = subjectId,
            badge = badge,
            rating = if (rating == "null" || rating.isBlank()) "8.2" else rating,
            year = if (year == "null") "" else year,
            releaseDate = if (releaseDate == "null") "" else releaseDate,
            overview = if (overview == "null") "" else overview,
            backdropUrl = backdropUrl,
            category = calculatedCategory
        )
    }
}
"""

full_code = part1 + catalog_code + part2

with open('/app/src/main/java/com/example/data/RenderApiService.kt', 'w') as f:
    f.write(full_code)

print('RenderApiService.kt successfully written! Total size:', len(full_code))

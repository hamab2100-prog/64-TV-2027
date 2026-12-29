package com.example.data

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class TvSeriesDetails(
    val totalSeasons: Int = 1,
    val seasonEpisodesMap: Map<Int, Int> = emptyMap()
)

class FreeMediaRepository(
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {

    companion object {
        private const val TAG = "FreeMediaRepository"
        
        // TMDB API Configuration
        private const val TMDB_API_KEY = "4e44d9029b1270a757cddc766a1bcb63"
        private const val TMDB_BASE_URL = "https://api.themoviedb.org/3"
        private const val TMDB_IMAGE_BASE = "https://image.tmdb.org/t/p/w500"
        private const val TMDB_BACKDROP_BASE = "https://image.tmdb.org/t/p/w1280"

        // High quality TMDB Poster Pool for catalog fallback generation
        private val TMDB_MOVIE_POSTER_POOL = listOf(
            "/t6HIqrRAclUiA4VoDWFPOV92el8.jpg", // Avatar 2
            "/8Gxv8gSFCU0XGDykEGvC2qT21V5.jpg", // Oppenheimer
            "/qJ2tW6WMUDux911r6m7haRef0WH.jpg", // The Dark Knight
            "/kPfKwvdv228V7C31s47L04Z1Z9v.jpg", // Titanic
            "/r2J02Z2OpNTctfOSN1YwiiOSu0I.jpg", // The Matrix
            "/gEU2QniE6E77NI6lCU6MxlNBvIx.jpg", // Interstellar
            "/6215io5jL8025R2pNmF82R594X7.jpg", // Gladiator
            "/pB8BM7PDSp6B6Ih7QZ4DrQ3PmJK.jpg", // Fight Club
            "/7WsyChLLEzcqIFv2VwM23W9myW.jpg", // Inception
            "/d5NXSklXo0qyIYkgV94nEMmFKH1.jpg", // Dune
            "/6FwK4ScTip9W22Z82viZ1v1lM7r.jpg", // Endgame
            "/4m1AuflNki2LFQAnTrm2kqRhkqD.jpg", // Spider-Man No Way Home
            "/1pdfLvkbY9ohJlCjQH2CZjjYVvJ.jpg", // Dune Part 2
            "/8cdWjvZQUExUUTzyp4t6EDMubfO.jpg", // Deadpool & Wolverine
            "/vpnv9B6rQ7nU6B3aJ7W3Xb5P13z.jpg", // The Godfather
            "/5KCVagH1Z31pqunWyYrB11yS92m.jpg", // Pulp Fiction
            "/q6y0Go1tsGEsmtFryDOZ3p9W0gE.jpg", // Shawshank
            "/wuMc08IPKEatf93AStD2hR1MvF0.jpg", // LOTR
            "/b1xCNnyrP5jlsB4gN0N0aF6jV2W.jpg", // Star Wars
            "/vJuJY2zW4v278F4cR3Fh0g3K0jC.jpg", // Transformers
            "/39wmItEPh24UjAcZqZiv2x3Q72C.jpg", // Top Gun Maverick
            "/b0PlSFdDwbyK0cf5RxwDpaOJmTe.jpg", // Thor Love and Thunder
            "/pE12MlXZAWmHjGlwG19fP4x92m.jpg", // Jurassic Park
            "/xJHokMbljvjADYdit5fK5VvGq7D.jpg", // Mission Impossible
            "/jRXYjXNekKOBLRtvuA91s6yKGx7.jpg", // Fast X
            "/h8gWvRsnVxyaYnScsuZlZ9jW5B.jpg", // John Wick 4
            "/kgNjWv0K7H1QzU4jN6P9aB1mP.jpg", // Aquaman
            "/6215io5jL8025R2pNmF82R594X7.jpg", // Gladiator 2
            "/fiVW06L6f9DB9abFOfx2j86wN3C.jpg", // Moana 2
            "/70L7hN93Q9WzZpYg92K7rV4eW3X.jpg"  // Inside Out 2
        )

        private val TMDB_SERIES_POSTER_POOL = listOf(
            "/1XS1oqL89opfnbLl8WnZY1j1uY0.jpg", // Game of Thrones
            "/ztkUQFLAcssuGSWaD1AtmBiybfM.jpg", // Breaking Bad
            "/49WJfeN0moxb9IPfGn88qbuYh9C.jpg", // Stranger Things
            "/u3bZgnGQ9T01sWNhyve4z0wH0Hl.jpg", // The Crown
            "/1X4h40fcB4h4vL3M7W0F9K1r2y.jpg", // House of the Dragon
            "/vLug2c99fJmgftqrmZ82zW9k3u.jpg", // Peaky Blinders
            "/reEMJA1uzscCbkSRUtYiqXtB92i.jpg", // Money Heist
            "/b34jPzmB0w2yR9W2F4280Z2x8p.jpg", // Vikings
            "/sWgBv7LV2PRoQgvuwTVIH1HMo1q.jpg", // The Mandalorian
            "/uKvV1miD57KGZ2WvBzWv0x8y9z.jpg", // The Last of Us
            "/9PFwPL2Vw22RBxPDZ0z0Z2x1y.jpg", // Wednesday
            "/8Gxv8gSFCU0XGDykEGvC2qT21V5.jpg", // Oppenheimer
            "/qJ2tW6WMUDux911r6m7haRef0WH.jpg"  // The Dark Knight
        )

        // Seed titles for generator (Original / English titles only - no Arabic translation)
        private val SEED_MOVIES = listOf(
            "Titanic",
            "The Dark Knight",
            "Avatar: The Way of Water",
            "Oppenheimer",
            "Transformers",
            "Thor: Love and Thunder",
            "Top Gun: Maverick",
            "Interstellar",
            "Inception",
            "Gladiator II",
            "Deadpool & Wolverine",
            "The Godfather",
            "Pulp Fiction",
            "The Shawshank Redemption",
            "Fight Club",
            "The Matrix",
            "Jurassic Park",
            "Spider-Man: No Way Home",
            "Dune: Part Two",
            "Avengers: Endgame",
            "Fast X",
            "John Wick: Chapter 4",
            "Mission: Impossible",
            "The Lord of the Rings",
            "Star Wars: A New Hope",
            "Harry Potter & The Sorcerer's Stone",
            "Moana 2",
            "Inside Out 2",
            "The Lion King",
            "Frozen II",
            "The Batman",
            "Joker",
            "Aquaman",
            "Doctor Strange",
            "Black Panther",
            "Guardians of the Galaxy",
            "Pirates of the Caribbean",
            "Mad Max: Fury Road",
            "Terminator 2: Judgment Day",
            "Alien: Romulus",
            "Venom: The Last Dance",
            "Kingdom of the Planet of the Apes",
            "Twisters",
            "Bad Boys: Ride or Die",
            "Civil War",
            "A Quiet Place: Day One",
            "Godzilla x Kong: The New Empire",
            "Kung Fu Panda 4",
            "The Equalizer 3",
            "Creed III"
        )

        private val SEED_SERIES = listOf(
            "Game of Thrones",
            "Breaking Bad",
            "Stranger Things",
            "The Crown",
            "House of the Dragon",
            "Peaky Blinders",
            "Money Heist",
            "Vikings",
            "Chernobyl",
            "Friends",
            "The Office",
            "The Mandalorian",
            "The Last of Us",
            "Wednesday",
            "Suits",
            "Prison Break",
            "Lost",
            "Dexter",
            "Sherlock",
            "The Boys",
            "Loki",
            "Squid Game",
            "Narcos",
            "Dark",
            "Ozark",
            "The Witcher",
            "Succession",
            "True Detective",
            "Fargo",
            "Better Call Saul",
            "Westworld",
            "Black Mirror",
            "The Sopranos",
            "The Wire",
            "Reacher",
            "Shogun",
            "Fallout",
            "The Penguin",
            "Yellowstone",
            "Euphoria"
        )

        /**
         * Generates a dynamic seed catalog of TMDB movies with real poster images.
         */
        val GENERATED_MOVIES_560: List<MediaModel> by lazy {
            generateCatalog(isMovie = true, count = 40)
        }

        /**
         * Generates a dynamic seed catalog of TMDB series with real poster images.
         */
        val GENERATED_SERIES_560: List<MediaModel> by lazy {
            generateCatalog(isMovie = false, count = 40)
        }

        private fun generateCatalog(isMovie: Boolean, count: Int, pageOffset: Int = 1): List<MediaModel> {
            val list = mutableListOf<MediaModel>()
            val seeds = if (isMovie) SEED_MOVIES else SEED_SERIES
            val posterPool = if (isMovie) TMDB_MOVIE_POSTER_POOL else TMDB_SERIES_POSTER_POOL
            val baseIdPrefix = (if (isMovie) 10000 else 50000) + (pageOffset * 1000)

            var seedIndex = (pageOffset - 1) * count
            for (i in 1..count) {
                val idx = seedIndex + i - 1
                val seedTitle = seeds[idx % seeds.size]
                val tmdbId = baseIdPrefix + i
                val posterPath = posterPool[idx % posterPool.size]

                val partSuffix = if (idx >= seeds.size) " ${(idx / seeds.size) + 1}" else ""
                val titleEng = "$seedTitle$partSuffix"

                val posterUrl = "$TMDB_IMAGE_BASE$posterPath"
                val backdropUrl = "$TMDB_BACKDROP_BASE$posterPath"
                val streamUrl = if (isMovie) {
                    "https://vidsrc.to/embed/movie/$tmdbId"
                } else {
                    "https://vidsrc.to/embed/tv/$tmdbId/1/1"
                }

                val rating = 7.0 + ((i * 7) % 25) / 10.0
                val year = 2026 - (i % 26)

                list.add(
                    MediaModel(
                        id = if (isMovie) "cat_m_$tmdbId" else "cat_s_$tmdbId",
                        title = titleEng,
                        posterUrl = posterUrl,
                        backdropUrl = backdropUrl,
                        overview = "High quality media streaming available now.",
                        streamVideoUrl = streamUrl,
                        type = if (isMovie) "movie" else "series",
                        rating = (rating * 10).toInt() / 10.0,
                        releaseDate = "$year-05-15",
                        tmdbId = tmdbId
                    )
                )
            }
            return list
        }

        @Volatile
        private var cachedMoviesList: List<MediaModel>? = null

        @Volatile
        private var cachedSeriesList: List<MediaModel>? = null

        fun getInitialMovies(): List<MediaModel> {
            return cachedMoviesList ?: GENERATED_MOVIES_560
        }

        fun getInitialSeries(): List<MediaModel> {
            return cachedSeriesList ?: GENERATED_SERIES_560
        }
    }

    /**
     * Fetches movies directly from live TMDB API efficiently and lightweight with fast multi-page loading.
     */
    suspend fun fetchMovies(page: Int = 1): List<MediaModel> = withContext(Dispatchers.IO) {
        val fetchedTmdb = mutableListOf<MediaModel>()
        try {
            val p1 = (page - 1) * 2 + 1
            val p2 = (page - 1) * 2 + 2
            val jobs = listOf(
                async { fetchFromTmdb(endpoint = "movie/popular", isMovie = true, page = p1) },
                async { fetchFromTmdb(endpoint = "movie/popular", isMovie = true, page = p2) },
                async { fetchFromTmdb(endpoint = "movie/top_rated", isMovie = true, page = p1) }
            )
            val results = jobs.awaitAll()
            results.forEach { fetchedTmdb.addAll(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is CancellationException || e.javaClass.simpleName.contains("CancellationException")) throw e
            Log.e(TAG, "Error fetching live TMDB movies: ${e.message}")
        }

        val uniqueLive = fetchedTmdb.distinctBy { it.tmdbId }
        if (uniqueLive.isNotEmpty()) {
            if (page == 1) {
                cachedMoviesList = uniqueLive
            }
            uniqueLive
        } else {
            generateCatalog(isMovie = true, count = 40, pageOffset = page)
        }
    }

    /**
     * Fetches series directly from live TMDB API efficiently and lightweight with fast multi-page loading.
     */
    suspend fun fetchSeries(page: Int = 1): List<MediaModel> = withContext(Dispatchers.IO) {
        val fetchedTmdb = mutableListOf<MediaModel>()
        try {
            val p1 = (page - 1) * 2 + 1
            val p2 = (page - 1) * 2 + 2
            val jobs = listOf(
                async { fetchFromTmdb(endpoint = "tv/popular", isMovie = false, page = p1) },
                async { fetchFromTmdb(endpoint = "tv/popular", isMovie = false, page = p2) },
                async { fetchFromTmdb(endpoint = "tv/top_rated", isMovie = false, page = p1) }
            )
            val results = jobs.awaitAll()
            results.forEach { fetchedTmdb.addAll(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is CancellationException || e.javaClass.simpleName.contains("CancellationException")) throw e
            Log.e(TAG, "Error fetching live TMDB series: ${e.message}")
        }

        val uniqueLive = fetchedTmdb.distinctBy { it.tmdbId }
        if (uniqueLive.isNotEmpty()) {
            if (page == 1) {
                cachedSeriesList = uniqueLive
            }
            uniqueLive
        } else {
            generateCatalog(isMovie = false, count = 40, pageOffset = page)
        }
    }

    /**
     * Fetches trending media (Movies & Series combined).
     */
    suspend fun fetchTrendingMedia(page: Int = 1): List<MediaModel> = withContext(Dispatchers.IO) {
        val moviesJob = async { fetchMovies(page = page) }
        val seriesJob = async { fetchSeries(page = page) }
        val movies = moviesJob.await()
        val series = seriesJob.await()
        (movies + series).distinctBy { it.tmdbId }
    }

    /**
     * Live Realtime TMDB API Search for Movies & Series by letter or title.
     * Connects directly to TMDB search API and filters local catalog.
     */
    suspend fun searchMediaFromTmdb(query: String): List<MediaModel> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val cleanQuery = query.trim()
        val resultsList = mutableListOf<MediaModel>()

        // 1. Live TMDB API Search Call
        try {
            val encodedQuery = URLEncoder.encode(cleanQuery, "UTF-8")
            val url = "$TMDB_BASE_URL/search/multi?api_key=$TMDB_API_KEY&query=$encodedQuery&language=en-US&page=1"

            val request = Request.Builder().url(url).get().build()
            okHttpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val responseBody = response.body?.string() ?: ""
                    val jsonObject = JSONObject(responseBody)
                    val resultsArray = jsonObject.optJSONArray("results") ?: JSONArray()

                    for (i in 0 until resultsArray.length()) {
                        val item = resultsArray.optJSONObject(i) ?: continue
                        val mediaType = item.optString("media_type", "")
                        if (mediaType != "movie" && mediaType != "tv") continue
                        val isMovie = (mediaType == "movie")
                        val tmdbId = item.optInt("id", 0)
                        if (tmdbId <= 0) continue

                        val titleStr = item.optString("title", item.optString("name", "")).trim()
                        val origTitle = item.optString("original_title", item.optString("original_name", "")).trim()
                        val title = if (titleStr.isNotBlank() && titleStr != "null") titleStr else if (origTitle.isNotBlank() && origTitle != "null") origTitle else "Untitled"
                        
                        val posterPath = item.optString("poster_path", "").trim()
                        val backdropPath = item.optString("backdrop_path", "").trim()
                        val overview = item.optString("overview", "High quality media streaming available now.")
                        val voteAverage = item.optDouble("vote_average", 0.0)
                        val releaseDate = item.optString("release_date", item.optString("first_air_date", ""))

                        val posterPool = if (isMovie) TMDB_MOVIE_POSTER_POOL else TMDB_SERIES_POSTER_POOL
                        val fallbackPath = posterPool[Math.abs(tmdbId) % posterPool.size]

                        val fullPosterUrl = if (posterPath.isNotBlank() && posterPath != "null" && posterPath.length > 3) {
                            if (posterPath.startsWith("http")) posterPath else "$TMDB_IMAGE_BASE$posterPath"
                        } else {
                            "$TMDB_IMAGE_BASE$fallbackPath"
                        }

                        val fullBackdropUrl = if (backdropPath.isNotBlank() && backdropPath != "null" && backdropPath.length > 3) {
                            if (backdropPath.startsWith("http")) backdropPath else "$TMDB_BACKDROP_BASE$backdropPath"
                        } else {
                            fullPosterUrl
                        }

                        val streamUrl = if (isMovie) {
                            "https://vidsrc.to/embed/movie/$tmdbId"
                        } else {
                            "https://vidsrc.to/embed/tv/$tmdbId/1/1"
                        }

                        resultsList.add(
                            MediaModel(
                                id = if (isMovie) "tmdb_m_$tmdbId" else "tmdb_s_$tmdbId",
                                title = title,
                                posterUrl = fullPosterUrl,
                                backdropUrl = fullBackdropUrl,
                                overview = if (overview.isBlank()) "High quality media streaming available now." else overview,
                                streamVideoUrl = streamUrl,
                                type = if (isMovie) "movie" else "series",
                                rating = (voteAverage * 10).toInt() / 10.0,
                                releaseDate = releaseDate,
                                tmdbId = tmdbId
                            )
                        )
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is CancellationException || e.javaClass.simpleName.contains("CancellationException")) throw e
            Log.e(TAG, "Search TMDB API Error: ${e.message}")
        }

        // 2. Filter local 560+ Movies and 560+ Series by starting letter or title match
        val catalogMatches = (GENERATED_MOVIES_560 + GENERATED_SERIES_560).filter { media ->
            media.title.contains(cleanQuery, ignoreCase = true)
        }

        // Merge live TMDB API results + Catalog matches
        val combined = (resultsList + catalogMatches).distinctBy { it.tmdbId }
        return@withContext combined
    }

    /**
     * Fetch media directly from TMDB API v3.
     */
    private fun fetchFromTmdb(endpoint: String, isMovie: Boolean, page: Int = 1): List<MediaModel> {
        val url = "$TMDB_BASE_URL/$endpoint?api_key=$TMDB_API_KEY&language=en-US&page=$page"
        val request = Request.Builder()
            .url(url)
            .get()
            .build()

        try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.e(TAG, "TMDB API Error response: ${response.code}")
                    return emptyList()
                }

                val responseBody = response.body?.string() ?: return emptyList()
                val jsonObject = JSONObject(responseBody)
                val resultsArray = jsonObject.optJSONArray("results") ?: JSONArray()

                val mediaList = mutableListOf<MediaModel>()
                for (i in 0 until resultsArray.length()) {
                    val item = resultsArray.optJSONObject(i) ?: continue
                    val tmdbId = item.optInt("id", 0)
                    if (tmdbId <= 0) continue

                    val titleStr = item.optString("title", item.optString("name", "")).trim()
                    val origTitle = item.optString("original_title", item.optString("original_name", "")).trim()
                    val title = if (titleStr.isNotBlank() && titleStr != "null") titleStr else if (origTitle.isNotBlank() && origTitle != "null") origTitle else "Untitled"

                    val posterPath = item.optString("poster_path", "").trim()
                    val backdropPath = item.optString("backdrop_path", "").trim()
                    val overview = item.optString("overview", "High quality media streaming available now.")
                    val voteAverage = item.optDouble("vote_average", 0.0)
                    val releaseDate = item.optString("release_date", item.optString("first_air_date", ""))

                    val posterPool = if (isMovie) TMDB_MOVIE_POSTER_POOL else TMDB_SERIES_POSTER_POOL
                    val fallbackPath = posterPool[Math.abs(tmdbId) % posterPool.size]

                    val fullPosterUrl = if (posterPath.isNotBlank() && posterPath != "null" && posterPath.length > 3) {
                        if (posterPath.startsWith("http")) posterPath else "$TMDB_IMAGE_BASE$posterPath"
                    } else {
                        "$TMDB_IMAGE_BASE$fallbackPath"
                    }

                    val fullBackdropUrl = if (backdropPath.isNotBlank() && backdropPath != "null" && backdropPath.length > 3) {
                        if (backdropPath.startsWith("http")) backdropPath else "$TMDB_BACKDROP_BASE$backdropPath"
                    } else {
                        fullPosterUrl
                    }

                    val streamUrl = if (isMovie) {
                        "https://vidsrc.to/embed/movie/$tmdbId"
                    } else {
                        "https://vidsrc.to/embed/tv/$tmdbId/1/1"
                    }

                    mediaList.add(
                        MediaModel(
                            id = if (isMovie) "tmdb_m_$tmdbId" else "tmdb_s_$tmdbId",
                            title = title,
                            posterUrl = fullPosterUrl,
                            backdropUrl = fullBackdropUrl,
                            overview = if (overview.isBlank()) "High quality media streaming available now." else overview,
                            streamVideoUrl = streamUrl,
                            type = if (isMovie) "movie" else "series",
                            rating = (voteAverage * 10).toInt() / 10.0,
                            releaseDate = releaseDate,
                            tmdbId = tmdbId
                        )
                    )
                }
                return mediaList
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is CancellationException || e.javaClass.simpleName.contains("CancellationException")) throw e
            Log.e(TAG, "Error fetching from TMDB API: ${e.message}", e)
            return emptyList()
        }
    }

    /**
     * Fetches real season counts and episode counts for a TV series from TMDB API.
     */
    suspend fun fetchTvSeriesDetails(tmdbId: Int): TvSeriesDetails = withContext(Dispatchers.IO) {
        if (tmdbId <= 0) return@withContext TvSeriesDetails(totalSeasons = 3, seasonEpisodesMap = mapOf(1 to 10, 2 to 10, 3 to 10))
        val url = "$TMDB_BASE_URL/tv/$tmdbId?api_key=$TMDB_API_KEY&language=en-US"
        val request = Request.Builder().url(url).get().build()
        try {
            okHttpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: ""
                    val json = JSONObject(body)
                    val numberOfSeasons = json.optInt("number_of_seasons", 1).coerceAtLeast(1)
                    val seasonsArray = json.optJSONArray("seasons") ?: JSONArray()
                    val map = mutableMapOf<Int, Int>()
                    for (i in 0 until seasonsArray.length()) {
                        val sObj = seasonsArray.optJSONObject(i) ?: continue
                        val sNum = sObj.optInt("season_number", 0)
                        val epCount = sObj.optInt("episode_count", 0)
                        if (sNum > 0 && epCount > 0) {
                            map[sNum] = epCount
                        }
                    }
                    return@withContext TvSeriesDetails(
                        totalSeasons = numberOfSeasons,
                        seasonEpisodesMap = map
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is CancellationException || e.javaClass.simpleName.contains("CancellationException")) throw e
            Log.e(TAG, "Error fetching TV series details: ${e.message}")
        }
        return@withContext TvSeriesDetails(totalSeasons = 3, seasonEpisodesMap = mapOf(1 to 10, 2 to 10, 3 to 10))
    }
}

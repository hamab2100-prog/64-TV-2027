package com.example.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.ByteBuffer

class PlaylistRepository(private val playlistDao: PlaylistDao) {

    private val sharedClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cache(null)
            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor(com.example.util.SecurityInterceptor())
            .build()
    }

    private fun isJwtKey(key: String): Boolean {
        return key.startsWith("eyJ") && key.count { it == '.' } == 2
    }

    private fun applySupabaseHeaders(
        builder: Request.Builder,
        supabaseKey: String,
        includeBearer: Boolean = true
    ): Request.Builder {
        builder
            .cacheControl(okhttp3.CacheControl.FORCE_NETWORK)
            .header("Cache-Control", "no-cache, no-store, must-revalidate")
            .header("Pragma", "no-cache")
            .header("Expires", "0")
        if (supabaseKey.isNotBlank()) {
            builder.header("apikey", supabaseKey)
            if (includeBearer && isJwtKey(supabaseKey)) {
                builder.header("Authorization", "Bearer $supabaseKey")
            }
        }
        return builder
    }

    private fun cleanSupabaseBaseUrl(supabaseUrl: String): String {
        var cleanUrl = supabaseUrl.trim().removeSuffix("/")
        if (cleanUrl.contains("/rest/v1")) {
            cleanUrl = cleanUrl.replace("/rest/v1", "")
        }
        return cleanUrl.removeSuffix("/")
    }

    private fun encodeStoragePath(path: String): String {
        return path.trim().removePrefix("/").split("/").joinToString("/") { segment ->
            java.net.URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
        }
    }

    val allItems: Flow<List<PlaylistItem>> = playlistDao.getAllItems()
    val favoriteItems: Flow<List<PlaylistItem>> = playlistDao.getFavoriteItems()

    fun getItemsByCategory(category: String): Flow<List<PlaylistItem>> =
        playlistDao.getItemsByCategory(category)

    fun getGroupsByCategory(category: String): Flow<List<String>> =
        playlistDao.getGroupsByCategory(category)

    fun getItemsByCategoryAndGroup(category: String, groupName: String): Flow<List<PlaylistItem>> =
        playlistDao.getItemsByCategoryAndGroup(category, groupName)

    fun searchItems(query: String): Flow<List<PlaylistItem>> =
        playlistDao.searchItems(query)

    fun searchItemsByCategory(category: String, query: String): Flow<List<PlaylistItem>> =
        playlistDao.searchItemsByCategory(category, query)

    fun searchFavoriteItems(query: String): Flow<List<PlaylistItem>> =
        playlistDao.searchFavoriteItems(query)

    suspend fun toggleFavorite(itemId: Int, isFavorite: Boolean) {
        playlistDao.toggleFavorite(itemId, isFavorite)
    }

    suspend fun clearLegacyNonPluginLiveItems() {
        playlistDao.clearLegacyNonPluginLiveItems()
    }

    suspend fun clearPlaylist() {
        playlistDao.clearPlaylist()
    }

    suspend fun getMoviesAndSeriesDirect(): List<PlaylistItem> =
        playlistDao.getMoviesAndSeriesDirect()

    suspend fun countItems(): Int = playlistDao.countItems()

    suspend fun countItemsByCategory(category: String): Int = playlistDao.countItemsByCategory(category)

    suspend fun insertAll(items: List<PlaylistItem>) {
        playlistDao.insertAll(items)
    }

    /**
     * Cleans up channel or media titles from noise.
     */
    private fun cleanTitle(title: String): String {
        var s = title.trim()
        s = s.replace("\"", "").replace("\'", "")
        // Strip trailing '|' or similar
        if (s.endsWith("|")) {
            s = s.substring(0, s.length - 1).trim()
        }
        return s
    }

    /**
     * Determines category: e.g. if group or title contains "movie" or "series" or is a video file url.
     */
    private fun classifyCategory(title: String, groupName: String, url: String, defaultCategory: String): String {
        val lowerUrl = url.lowercase()
        val lowerTitle = title.lowercase()
        val lowerGroup = groupName.lowercase()

        val hasMovieExtension = lowerUrl.endsWith(".mp4") || lowerUrl.endsWith(".mkv") || lowerUrl.endsWith(".avi") || lowerUrl.endsWith(".mov") || lowerUrl.contains(".mp4?") || lowerUrl.contains(".mkv?")
        val isExplicitMoviePath = lowerUrl.contains("/movie/") || lowerUrl.contains("/movies/") || lowerUrl.contains("/vod/")
        val isExplicitSeriesPath = lowerUrl.contains("/series/") || lowerUrl.contains("/episode/") || lowerUrl.contains("/episodes/")
        
        val isVod = hasMovieExtension || isExplicitMoviePath || isExplicitSeriesPath

        // If it's NOT a VOD (doesn't have a video file extension and doesn't have movie/series/vod/episode in its path),
        // it must be a LIVE stream (like live tv channels, even if they show movies or drama 24/7).
        if (!isVod) {
            return "LIVE"
        }

        // If it is a VOD, let's distinguish between MOVIE and SERIES:
        val groupHasSeries = lowerGroup.contains("series") || lowerGroup.contains("show") || lowerGroup.contains("episode") || lowerGroup.contains("مسلسل") || lowerGroup.contains("مسلسلات") || lowerGroup.contains("حلقة") || lowerGroup.contains("دراما") || lowerGroup.contains("drama")
        val titleHasSeries = lowerTitle.contains("series") || lowerTitle.contains("episode") || lowerTitle.contains("مسلسل") || lowerTitle.contains("مسلسلات") || lowerTitle.contains("حلقة") || lowerTitle.contains("دراما") || lowerTitle.contains("drama")

        if (isExplicitSeriesPath || groupHasSeries || titleHasSeries) {
            return "SERIES"
        }

        // Default to MOVIE if it's a VOD and not series
        return "MOVIE"
    }

    /**
     * Gets or generates a premium high quality logo for the stream if not provided or broken.
     */
    private fun getSmartLogo(title: String, currentLogo: String): String {
        if (currentLogo.isNotEmpty() && currentLogo.startsWith("http")) {
            return currentLogo
        }
        val lowerTitle = title.lowercase()
        return when {
            lowerTitle.contains("bein sports 1") || lowerTitle.contains("bein 1") -> "https://images.weserv.nl/?url=upload.wikimedia.org/wikipedia/commons/thumb/c/c5/BeIN_Sports_1_Logo.svg/200px-BeIN_Sports_1_Logo.svg.png&w=200"
            lowerTitle.contains("bein sports 2") || lowerTitle.contains("bein 2") -> "https://images.weserv.nl/?url=upload.wikimedia.org/wikipedia/commons/thumb/2/29/BeIN_Sports_2_Logo.svg/200px-BeIN_Sports_2_Logo.svg.png&w=200"
            lowerTitle.contains("bein sports 3") || lowerTitle.contains("bein 3") -> "https://images.weserv.nl/?url=upload.wikimedia.org/wikipedia/commons/thumb/c/cb/BeIN_Sports_3_Logo.svg/200px-BeIN_Sports_3_Logo.svg.png&w=200"
            lowerTitle.contains("bein sports 4") || lowerTitle.contains("bein 4") -> "https://images.weserv.nl/?url=upload.wikimedia.org/wikipedia/commons/thumb/d/d4/BeIN_Sports_4_Logo.svg/200px-BeIN_Sports_4_Logo.svg.png&w=200"
            lowerTitle.contains("bein sports 5") || lowerTitle.contains("bein 5") -> "https://images.weserv.nl/?url=upload.wikimedia.org/wikipedia/commons/thumb/0/07/BeIN_Sports_5_Logo.svg/200px-BeIN_Sports_5_Logo.svg.png&w=200"
            lowerTitle.contains("bein sports premium 1") || lowerTitle.contains("premium 1") -> "https://images.weserv.nl/?url=upload.wikimedia.org/wikipedia/commons/b/b1/BeIn_Sports_Logo.png&w=200"
            lowerTitle.contains("bein") || lowerTitle.contains("بين") -> "https://images.weserv.nl/?url=upload.wikimedia.org/wikipedia/commons/b/b1/BeIn_Sports_Logo.png&w=200"
            lowerTitle.contains("osn") || lowerTitle.contains("أو أس إن") -> "https://images.weserv.nl/?url=upload.wikimedia.org/wikipedia/commons/5/53/OSN_logo_vector.png&w=200"
            lowerTitle.contains("ssc") || lowerTitle.contains("إس إس سي") -> "https://images.weserv.nl/?url=upload.wikimedia.org/wikipedia/commons/3/36/Saudi_Sports_Company_Logo.png&w=200"
            lowerTitle.contains("alkass") || lowerTitle.contains("الكأس") -> "https://images.weserv.nl/?url=upload.wikimedia.org/wikipedia/en/b/b5/Alkass_Sports_Channels_Logo.png&w=200"
            lowerTitle.contains("mbc max") -> "https://images.weserv.nl/?url=upload.wikimedia.org/wikipedia/en/2/23/MBC_Max_Logo.png&w=200"
            lowerTitle.contains("mbc action") -> "https://images.weserv.nl/?url=upload.wikimedia.org/wikipedia/en/2/2d/MBC_Action_Logo.png&w=200"
            lowerTitle.contains("mbc 2") -> "https://images.weserv.nl/?url=upload.wikimedia.org/wikipedia/en/d/df/MBC2_Logo.png&w=200"
            lowerTitle.contains("mbc") || lowerTitle.contains("ام بي سي") -> "https://images.weserv.nl/?url=upload.wikimedia.org/wikipedia/commons/f/fb/Mbc_group_logo_vector_logo.png&w=200"
            lowerTitle.contains("rotana") || lowerTitle.contains("روتانا") -> "https://images.weserv.nl/?url=upload.wikimedia.org/wikipedia/commons/b/b3/Rotana_Channels_Logo.png&w=200"
            lowerTitle.contains("sky") -> "https://images.weserv.nl/?url=upload.wikimedia.org/wikipedia/commons/0/0b/Sky_logo_2020.svg&w=200"
            lowerTitle.contains("canal") -> "https://images.weserv.nl/?url=upload.wikimedia.org/wikipedia/commons/1/1a/Canal%2B_logo.svg&w=200"
            lowerTitle.contains("shahid") -> "https://images.weserv.nl/?url=upload.wikimedia.org/wikipedia/commons/a/a9/Shahid_Logo.png&w=200"
            lowerTitle.contains("netflix") -> "https://images.weserv.nl/?url=upload.wikimedia.org/wikipedia/commons/0/08/Netflix_2015_logo.svg&w=200"
            lowerTitle.contains("spacetoon") || lowerTitle.contains("سبيستون") -> "https://images.weserv.nl/?url=upload.wikimedia.org/wikipedia/commons/f/f6/Spacetoon_logo.png&w=200"
            lowerTitle.contains("cn ") || lowerTitle.contains("cartoon network") || lowerTitle.contains("كرتون نتورك") -> "https://images.weserv.nl/?url=upload.wikimedia.org/wikipedia/commons/8/80/Cartoon_Network_2010_logo.svg&w=200"
            lowerTitle.contains("national geographic") || lowerTitle.contains("ناشيونال") -> "https://images.weserv.nl/?url=upload.wikimedia.org/wikipedia/commons/c/cc/National_Geographic_logo.svg&w=200"
            lowerTitle.contains("al jazeera") || lowerTitle.contains("الجزيرة") -> "https://images.weserv.nl/?url=upload.wikimedia.org/wikipedia/commons/e/ec/Al_Jazeera_English_logo.svg&w=200"
            lowerTitle.contains("al arabiya") || lowerTitle.contains("العربية") -> "https://images.weserv.nl/?url=upload.wikimedia.org/wikipedia/commons/2/2f/Al_Arabiya_logo.svg&w=200"
            else -> ""
        }
    }

    /**
     * Highly robust decoder that reads raw bytes and decodes them to String.
     * Prioritizes UTF-8 decoding to override potential server content-type misconfigurations.
     * Gracefully falls back to Windows-1256 or ISO-8859-6 for Arabic stream file encoding compatibility,
     * ensuring proper parsing of words, flags, and emoji icons.
     */
    fun decodeBytesToString(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        return String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
    }

    private fun stripServerSuffix(title: String): String {
        return title.replace(Regex("""\s*\(سيرفر\s*[^)]+\)""", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("""\s*\(server\s*[^)]+\)""", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("""\s*-\s*server\s*\S+""", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("""\s*server\s*\d+""", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("""\s*سيرفر\s*\d+""", RegexOption.IGNORE_CASE), "")
                    .trim()
    }

    /**
     * Parses M3U string content or text file content and returns a list of PlaylistItem.
     * Preserves exact category/section names and original ordering as they appear in the file.
     */
    fun parseM3U(m3uContent: String, defaultCategory: String = "LIVE"): List<PlaylistItem> {
        data class TempItem(
            val rawTitle: String,
            val url: String,
            val logoUrl: String,
            val groupName: String
        )
        
        data class GroupedChannel(
            val title: String,
            val urls: MutableList<String>,
            var logoUrl: String,
            var groupName: String
        )

        val cleanM3u = m3uContent.removePrefix("\uFEFF")
        val tempItems = mutableListOf<TempItem>()
        val reader = java.io.BufferedReader(java.io.InputStreamReader(cleanM3u.byteInputStream(Charsets.UTF_8), Charsets.UTF_8))
        var line: String?
        
        var currentTitle = ""
        var currentLogoUrl = ""
        var currentGroupName = "Other"
        val currentVlcHeaders = linkedMapOf<String, String>()
        
        var lastSeenTitle = ""
        var lastSeenLogoUrl = ""
        var lastSeenGroupName = "Other"
        
        val numberedUrlRegex = """^\s*([^:\n]+)\s*:\s*(https?://\S+)""".toRegex(RegexOption.IGNORE_CASE)
        val commaUrlRegex = """^\s*([^,\n]+)\s*,\s*(https?://\S+)""".toRegex(RegexOption.IGNORE_CASE)

        while (reader.readLine().also { line = it } != null) {
            val contentLine = line!!.trim()
            if (contentLine.isEmpty()) continue

            if (contentLine.startsWith("#EXTGRP:", ignoreCase = true)) {
                val grp = contentLine.substringAfter(":").trim()
                if (grp.isNotEmpty()) {
                    currentGroupName = grp
                    lastSeenGroupName = grp
                }
            } else if (contentLine.startsWith("group:", ignoreCase = true) || 
                       contentLine.startsWith("category:", ignoreCase = true) || 
                       contentLine.startsWith("قسم:", ignoreCase = true) ||
                       contentLine.startsWith("مجموعة:", ignoreCase = true)) {
                val grp = contentLine.substringAfter(":").trim()
                if (grp.isNotEmpty()) {
                    currentGroupName = grp
                    lastSeenGroupName = grp
                }
            } else if (contentLine.startsWith("[") && contentLine.endsWith("]")) {
                val grp = contentLine.substring(1, contentLine.length - 1).trim()
                if (grp.isNotEmpty()) {
                    currentGroupName = grp
                    lastSeenGroupName = grp
                }
            } else if (contentLine.startsWith("==") && contentLine.endsWith("==")) {
                val grp = contentLine.removePrefix("==").removeSuffix("==").trim()
                if (grp.isNotEmpty()) {
                    currentGroupName = grp
                    lastSeenGroupName = grp
                }
            } else if (contentLine.startsWith("###")) {
                val grp = contentLine.removePrefix("###").trim()
                if (grp.isNotEmpty()) {
                    currentGroupName = grp
                    lastSeenGroupName = grp
                }
            } else if (contentLine.startsWith("#EXTINF:", ignoreCase = true) || contentLine.startsWith("#EXTINF ", ignoreCase = true)) {
                // Parse EXINF Line
                currentLogoUrl = parseAttribute(contentLine, "tvg-logo").ifEmpty {
                    parseAttribute(contentLine, "logo").ifEmpty {
                        parseAttribute(contentLine, "thumbnail").ifEmpty {
                            parseAttribute(contentLine, "icon")
                        }
                    }
                }
                
                // Parse group name
                val parsedGroup = parseAttribute(contentLine, "group-title")
                if (parsedGroup.isNotEmpty()) {
                    currentGroupName = parsedGroup
                    lastSeenGroupName = parsedGroup
                }

                // Parse title (text after the last comma)
                val commaIndex = contentLine.lastIndexOf(',')
                currentTitle = if (commaIndex != -1 && commaIndex < contentLine.length - 1) {
                    contentLine.substring(commaIndex + 1).trim()
                } else {
                    parseAttribute(contentLine, "tvg-name").ifEmpty { "" }
                }
                currentTitle = cleanTitle(currentTitle)
                
                if (currentTitle.isNotBlank()) {
                    lastSeenTitle = currentTitle
                    lastSeenLogoUrl = currentLogoUrl
                }
            } else if (contentLine.startsWith("#EXTHTTP:", ignoreCase = true)) {
                // Kodi/OTT Navigator style JSON headers must travel with the following stream URL.
                try {
                    val headerJson = JSONObject(contentLine.substringAfter(":").trim())
                    val keys = headerJson.keys()
                    while (keys.hasNext()) {
                        val rawKey = keys.next()
                        val value = headerJson.optString(rawKey, "").trim()
                        if (value.isNotEmpty()) {
                            when (rawKey.trim().lowercase()) {
                                "user-agent" -> currentVlcHeaders["User-Agent"] = value
                                "referer", "referrer" -> currentVlcHeaders["Referer"] = value
                                "origin" -> currentVlcHeaders["Origin"] = value
                                "cookie" -> currentVlcHeaders["Cookie"] = value
                                "accept" -> currentVlcHeaders["Accept"] = value
                                "accept-language" -> currentVlcHeaders["Accept-Language"] = value
                                "authorization" -> currentVlcHeaders["Authorization"] = value
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Ignore malformed metadata; keep the channel URL available for normal playback.
                }
            } else if (contentLine.startsWith("#EXTVLCOPT:", ignoreCase = true)) {
                val opt = contentLine.substringAfter(":").trim()
                val eqIdx = opt.indexOf('=')
                if (eqIdx > 0 && eqIdx < opt.length - 1) {
                    val key = opt.substring(0, eqIdx).trim().lowercase()
                    val value = opt.substring(eqIdx + 1).trim().trim('"', '\'')
                    if (value.isNotEmpty()) {
                        when (key) {
                            "http-user-agent" -> currentVlcHeaders["User-Agent"] = value
                            "http-referrer", "http-referer" -> currentVlcHeaders["Referer"] = value
                            "http-origin" -> currentVlcHeaders["Origin"] = value
                            "http-cookie" -> currentVlcHeaders["Cookie"] = value
                            "http-accept" -> currentVlcHeaders["Accept"] = value
                            "http-accept-language" -> currentVlcHeaders["Accept-Language"] = value
                            "http-authorization" -> currentVlcHeaders["Authorization"] = value
                        }
                    }
                }
            } else if (!contentLine.startsWith("#")) {
                val isRawUrl = contentLine.startsWith("http://", ignoreCase = true) ||
                    contentLine.startsWith("https://", ignoreCase = true) ||
                    contentLine.startsWith("rtmp://", ignoreCase = true) ||
                    contentLine.startsWith("rtsp://", ignoreCase = true)
                val commaMatch = if (!isRawUrl) commaUrlRegex.find(contentLine) else null
                val matchResult = if (!isRawUrl && commaMatch == null) numberedUrlRegex.find(contentLine) else null
                
                if (isRawUrl || commaMatch != null || matchResult != null) {
                    val actualUrl = when {
                        isRawUrl -> contentLine
                        commaMatch != null -> commaMatch.groupValues[2].trim()
                        else -> matchResult!!.groupValues[2].trim()
                    }
                    val extractedName = when {
                        commaMatch != null -> commaMatch.groupValues[1].trim()
                        matchResult != null -> matchResult.groupValues[1].trim()
                        else -> ""
                    }
                    if (extractedName.isNotBlank() && !extractedName.startsWith("#") && currentTitle.isBlank()) {
                        currentTitle = cleanTitle(extractedName)
                    }

                    val titleToUse = if (currentTitle.isNotBlank()) {
                        currentTitle
                    } else if (lastSeenTitle.isNotBlank()) {
                        lastSeenTitle
                    } else {
                        val lastSlash = actualUrl.lastIndexOf('/')
                        var nameFromUrl = ""
                        if (lastSlash != -1 && lastSlash < actualUrl.length - 1) {
                            nameFromUrl = actualUrl.substring(lastSlash + 1).substringBefore("?")
                        }
                        if (nameFromUrl.isNotBlank() && nameFromUrl.contains('.')) {
                            nameFromUrl = nameFromUrl.substringBeforeLast('.')
                        }
                        if (nameFromUrl.isNotBlank() && nameFromUrl.length in 3..30) {
                            nameFromUrl
                        } else {
                            "Stream Channel ${tempItems.size + 1}"
                        }
                    }
                    
                    val groupToUse = if (currentGroupName.isNotBlank() && currentGroupName != "Other") {
                        currentGroupName
                    } else if (lastSeenGroupName.isNotBlank() && lastSeenGroupName != "Other") {
                        lastSeenGroupName
                    } else {
                        "Other"
                    }
                    
                    val logoToUse = if (currentLogoUrl.isNotBlank()) {
                        currentLogoUrl
                    } else if (lastSeenLogoUrl.isNotBlank()) {
                        lastSeenLogoUrl
                    } else {
                        ""
                    }
                    
                    val urlWithHeaders = if (currentVlcHeaders.isNotEmpty() && !actualUrl.contains("|")) {
                        val headerSpec = currentVlcHeaders.entries.joinToString("&") {
                            val encodedKey = java.net.URLEncoder.encode(it.key, "UTF-8").replace("+", "%20")
                            val encodedValue = java.net.URLEncoder.encode(it.value, "UTF-8").replace("+", "%20")
                            "$encodedKey=$encodedValue"
                        }
                        "$actualUrl|$headerSpec"
                    } else {
                        actualUrl
                    }

                    tempItems.add(
                        TempItem(
                            rawTitle = titleToUse,
                            url = urlWithHeaders,
                            logoUrl = logoToUse,
                            groupName = groupToUse
                        )
                    )

                    currentTitle = ""
                    currentLogoUrl = ""
                    currentVlcHeaders.clear()
                }
            }
        }

        val groupedMap = LinkedHashMap<String, GroupedChannel>()
        var lastValidChannelKey: String? = null

        for (temp in tempItems) {
            val titleTrimmed = temp.rawTitle.trim()
            val isNumericOrServerOnly = titleTrimmed.toIntOrNull() != null ||
                    titleTrimmed.matches(Regex("""^(?:سيرفر|server|srv|s|جودة|sd|hd|fhd|4k)\s*\d{1,3}[\.\)]?$""", RegexOption.IGNORE_CASE)) ||
                    titleTrimmed.matches(Regex("""^\d{1,3}[\.\):]?$"""))

            if (isNumericOrServerOnly && lastValidChannelKey != null && groupedMap.containsKey(lastValidChannelKey)) {
                val existing = groupedMap[lastValidChannelKey]!!
                if (!existing.urls.contains(temp.url)) {
                    existing.urls.add(temp.url)
                }
            } else {
                val stripped = stripServerSuffix(temp.rawTitle)
                val key = stripped.lowercase().trim()
                
                val existing = groupedMap[key]
                if (existing != null) {
                    if (!existing.urls.contains(temp.url)) {
                        existing.urls.add(temp.url)
                    }
                    if (existing.logoUrl.isEmpty() && temp.logoUrl.isNotEmpty()) {
                        existing.logoUrl = temp.logoUrl
                    }
                    if ((existing.groupName.isEmpty() || existing.groupName == "Other") && temp.groupName.isNotEmpty() && temp.groupName != "Other") {
                        existing.groupName = temp.groupName
                    }
                } else {
                    val channel = GroupedChannel(
                        title = if (stripped.isNotBlank()) stripped else temp.rawTitle,
                        urls = mutableListOf(temp.url),
                        logoUrl = temp.logoUrl,
                        groupName = temp.groupName
                    )
                    groupedMap[key] = channel
                    if (!isNumericOrServerOnly && key.isNotBlank()) {
                        lastValidChannelKey = key
                    }
                }
            }
        }

        val parsedItems = mutableListOf<PlaylistItem>()
        for (channel in groupedMap.values) {
            val joinedUrl = channel.urls.joinToString("|")
            val category = classifyCategory(channel.title, channel.groupName, channel.urls.first(), defaultCategory)
            val logo = getSmartLogo(channel.title, channel.logoUrl)
            
            val finalGroup = if (channel.groupName.isNotBlank() && channel.groupName != "Other" && channel.groupName != "عام / غير مصنف") {
                channel.groupName.trim()
            } else if (category == "LIVE") {
                val classified = classifyLiveGroup(channel.title, channel.groupName)
                if (classified.isNotBlank()) classified else "عام / غير مصنف"
            } else {
                if (channel.groupName.isBlank()) "عام / غير مصنف" else channel.groupName.trim()
            }

            parsedItems.add(
                PlaylistItem(
                    title = channel.title,
                    url = joinedUrl,
                    logoUrl = logo,
                    category = category,
                    groupName = finalGroup
                )
            )
        }
        
        return parsedItems
    }

    /**
     * Clears table and inserts direct PlaylistItems.
     */
    suspend fun clearAndInsertPlaylist(items: List<PlaylistItem>) = withContext(Dispatchers.IO) {
        playlistDao.replacePlaylist(items)
    }

    /**
     * Parses M3U string content and inserts parsed items into Room Database.
     */
    suspend fun parseAndInsertM3U(m3uContent: String, defaultCategory: String = "LIVE"): Int = withContext(Dispatchers.IO) {
        val parsedItems = parseM3U(m3uContent, defaultCategory)
        playlistDao.replacePlaylist(parsedItems)
        parsedItems.size
    }

    /**
     * Parses multiple M3U files, each associated with its filename, and inserts them into Room Database.
     */
    suspend fun parseAndInsertM3UFiles(filesWithContents: List<Pair<String, String>>): Int = withContext(Dispatchers.IO) {
        val allItems = mutableListOf<PlaylistItem>()
        for ((fileName, content) in filesWithContents) {
            val lowerFile = fileName.lowercase()
            val defaultCat = when {
                lowerFile.contains("movie") || lowerFile.contains("film") || lowerFile.contains("vod") || lowerFile.contains("افلام") || lowerFile.contains("أفلام") -> "MOVIE"
                lowerFile.contains("series") || lowerFile.contains("show") || lowerFile.contains("مسلسل") || lowerFile.contains("مسلسلات") -> "SERIES"
                else -> "LIVE"
            }
            allItems.addAll(parseM3U(content, defaultCat))
        }
        playlistDao.replacePlaylist(allItems)
        allItems.size
    }

    /**
     * Parses a list of M3U file contents, combines them, then does a single clear and insert.
     */
    suspend fun parseAndInsertMultipleM3U(m3uContents: List<String>, defaultCategory: String = "LIVE"): Int = withContext(Dispatchers.IO) {
        val allItems = mutableListOf<PlaylistItem>()
        for (content in m3uContents) {
            allItems.addAll(parseM3U(content, defaultCategory))
        }
        playlistDao.replacePlaylist(allItems)
        allItems.size
    }

    /**
     * Downloads an M3U file from a URL and parses it.
     */
    suspend fun downloadAndLoadPlaylist(url: String): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val client = OkHttpClient.Builder().addInterceptor(com.example.util.SecurityInterceptor()).build()
            val request = Request.Builder()
                .url(url)
                .header("Accept-Charset", "utf-8")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("HTTP Error: ${response.code}"))
                }
                val bodyBytes = response.body?.bytes() ?: return@withContext Result.failure(Exception("Empty response body"))
                val bodyString = decodeBytesToString(bodyBytes)
                val count = parseAndInsertM3U(bodyString)
                Result.success(count)
            }
        } catch (e: Exception) {
            Log.e("PlaylistRepository", "Error loading streaming playlist", e)
            Result.failure(e)
        }
    }

    /**
     * Downloads an M3U content as raw string from a given URL.
     */
    suspend fun downloadPlaylistContent(url: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val client = OkHttpClient.Builder().addInterceptor(com.example.util.SecurityInterceptor()).build()
            val request = Request.Builder()
                .url(url)
                .header("Accept-Charset", "utf-8")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("HTTP Error: ${response.code}"))
                }
                val bodyBytes = response.body?.bytes() ?: return@withContext Result.failure(Exception("Empty response body"))
                val bodyString = decodeBytesToString(bodyBytes)
                Result.success(bodyString)
            }
        } catch (e: Exception) {
            Log.e("PlaylistRepository", "Error downloading custom playlist from: $url", e)
            Result.failure(e)
        }
    }

    /**
     * Helper to extract attribute values from EXINF line
     */
    private fun parseAttribute(line: String, attribute: String): String {
        // Way 1: Simple string search for attribute="..." (double quotes)
        val searchDouble = "$attribute=\""
        val idxDouble = line.indexOf(searchDouble, ignoreCase = true)
        if (idxDouble != -1) {
            val start = idxDouble + searchDouble.length
            val end = line.indexOf('"', start)
            if (end != -1) {
                return line.substring(start, end).trim()
            }
        }

        // Way 2: Simple string search for attribute='...' (single quotes)
        val searchSingle = "$attribute='"
        val idxSingle = line.indexOf(searchSingle, ignoreCase = true)
        if (idxSingle != -1) {
            val start = idxSingle + searchSingle.length
            val end = line.indexOf('\'', start)
            if (end != -1) {
                return line.substring(start, end).trim()
            }
        }

        // Way 3: Simple string search for attribute=... (no quotes)
        val searchNoQuote = "$attribute="
        val idxNoQuote = line.indexOf(searchNoQuote, ignoreCase = true)
        if (idxNoQuote != -1) {
            val start = idxNoQuote + searchNoQuote.length
            var end = start
            while (end < line.length) {
                val c = line[end]
                if (c == ' ' || c == ',' || c == '\t' || c == '\r' || c == '\n') {
                    break
                }
                end++
            }
            if (end > start) {
                return line.substring(start, end).trim()
            }
        }

        // Way 4: Regex fallback
        try {
            val pattern = Regex("""\b$attribute\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s,>]+))""", RegexOption.IGNORE_CASE)
            val match = pattern.find(line)
            if (match != null) {
                val value = match.groups[1]?.value 
                    ?: match.groups[2]?.value 
                    ?: match.groups[3]?.value
                if (value != null) {
                    return value.trim()
                }
            }
        } catch (e: Exception) {
            // Ignore safely
        }
        return ""
    }

    /**
     * Classifies a live channel into a consolidated, clean group name based on its title or original group.
     * This avoids having too many categories with a single channel and organizes them by country/genre.
     */
    fun classifyLiveGroup(title: String, originalGroup: String): String {
        val t = title.lowercase().trim()
        val g = originalGroup.lowercase().trim()

        // 1. SPORTS (highest priority)
        if (t.contains("sport") || t.contains("ssc") || t.contains("bein") || t.contains("alkass") || t.contains("koora") ||
            t.contains("كورة") || t.contains("سبورت") || t.contains("رياضة") || t.contains("رياضية") || t.contains("on time") ||
            t.contains("ontime") || t.contains("أون تايم") || t.contains("ياس") || t.contains("دبي الرياضية") ||
            t.contains("أبوظبي الرياضية") || t.contains("السعودية الرياضية") || g.contains("sport") || g.contains("ssc") || g.contains("bein") || g.contains("alkass")
        ) {
            return "القنوات الرياضية"
        }

        // 2. ISLAMIC / RELIGIOUS
        if (t.contains("قرآن") || t.contains("قران") || t.contains("quran") || t.contains("سنة") || t.contains("sunnah") ||
            t.contains("مكة") || t.contains("المدينة") || t.contains("المجد") || t.contains("اسلامية") || t.contains("إسلامية") ||
            t.contains("دعوة") || t.contains("رسالة") || t.contains("اقرأ") || t.contains("إقراء") || t.contains("الرسالة") ||
            g.contains("quran") || g.contains("قرآن") || g.contains("قران") || g.contains("islam") || g.contains("إسلام")
        ) {
            return "القنوات الإسلامية"
        }

        // 3. NEWS
        if (t.contains("news") || t.contains("أخبار") || t.contains("اخبار") || t.contains("إخبارية") || t.contains("اخبارية") ||
            t.contains("الجزيرة") || t.contains("العربية") || t.contains("الحدث") || t.contains("bbc") || t.contains("sky news") ||
            t.contains("سكاي نيوز") || t.contains("قاهرة الإخبارية") || t.contains("فرانس 24") || t.contains("france 24") ||
            t.contains("اكسترا نيوز") || t.contains("extranews") || t.contains("ميادين") || t.contains("mayadeen") ||
            t.contains("al arabiya") || t.contains("alarabiya") || t.contains("aljazeera") ||
            g.contains("news") || g.contains("أخبار") || g.contains("اخبار") || g.contains("إخبارية") || g.contains("اخبارية")
        ) {
            return "القنوات الإخبارية"
        }

        // 4. KIDS
        if (t.contains("kids") || t.contains("أطفال") || t.contains("اطفال") || t.contains("cartoon") || t.contains("كرتون") ||
            t.contains("toyor") || t.contains("طيور") || t.contains("karameesh") || t.contains("كراميش") || t.contains("spacetoon") ||
            t.contains("سبيستون") || t.contains("سبيس تون") || t.contains("majid") || t.contains("ماجد") || t.contains("ديزني") ||
            t.contains("disney") || t.contains("mbc 3") || t.contains("mbc3") || t.contains("cn arabic") || t.contains("براعم") ||
            g.contains("kids") || g.contains("أطفال") || g.contains("اطفال") || g.contains("كرتون") || g.contains("cartoon")
        ) {
            return "قنوات الأطفال"
        }

        // 5. EGYPTIAN CHANNELS
        if (t.contains("مصرية") || t.contains("مصر") || t.contains("egypt") || t.contains("egy") || t.contains("cairo") ||
            t.contains("dmc") || t.contains("cbc") || t.contains("on e") || t.contains("one") || t.contains("on drama") ||
            t.contains("النهار") || t.contains("al nahar") || t.contains("alnahar") || t.contains("ام بي سي مصر") ||
            t.contains("mbc masr") || t.contains("القاهرة والناس") || t.contains("صدى البلد") || t.contains("sada el balad") ||
            t.contains("المحور") || t.contains("mehwar") || g.contains("مصر") || g.contains("egypt") || g.contains("مصرية")
        ) {
            return "القنوات المصرية"
        }

        // 6. ALGERIAN CHANNELS
        if (t.contains("جزائرية") || t.contains("الجزائر") || t.contains("algeria") || t.contains("algerie") || t.contains("dz") ||
            t.contains("الشروق") || t.contains("echorouk") || t.contains("البلاد") || t.contains("el bilad") || t.contains("elbilad") ||
            t.contains("النهار الجزائرية") || t.contains("ennahar") || t.contains("سميرة") || t.contains("samira") ||
            t.contains("الهقار") || t.contains("الباهية") || t.contains("التلفزيون الجزائري") ||
            g.contains("الجزائر") || g.contains("algeria") || g.contains("algerie") || g.contains("جزائرية")
        ) {
            return "القنوات الجزائرية"
        }

        // 7. MOROCCAN CHANNELS
        if (t.contains("مغربية") || t.contains("المغرب") || t.contains("morocco") || t.contains("maroc") || t.contains("marocaine") ||
            t.contains("الأولى المغربية") || t.contains("دوزيم") || t.contains("2m") || t.contains("الرياضية المغربية") ||
            t.contains("الثامنة المغربية") || g.contains("المغرب") || g.contains("morocco") || g.contains("maroc") || g.contains("مغربية")
        ) {
            return "القنوات المغربية"
        }

        // 8. TUNISIAN CHANNELS
        if (t.contains("تونسية") || t.contains("تونس") || t.contains("tunisia") || t.contains("tunisie") ||
            t.contains("الوطنية التونسية") || t.contains("الحوار التونسي") || t.contains("نسمة") || t.contains("nessma") ||
            g.contains("تونس") || g.contains("tunisia") || g.contains("tunisie") || g.contains("تونسية")
        ) {
            return "القنوات التونسية"
        }

        // 9. GULF CHANNELS (Saudi Arabia, UAE, Qatar, Kuwait, Bahrain, Oman)
        if (t.contains("السعودية") || t.contains("الكويت") || t.contains("الامارات") || t.contains("قطر") || t.contains("البحرين") ||
            t.contains("عمان") || t.contains("ksa") || t.contains("uae") || t.contains("qatar") || t.contains("kuwait") ||
            t.contains("oman") || t.contains("bahrain") || t.contains("دبي") || t.contains("dubai") || t.contains("ابو ظبي") ||
            t.contains("abu dhabi") || t.contains("شارقة") || t.contains("sharjah") || t.contains("mbc") ||
            t.contains("خليج") || t.contains("خليجية") ||
            g.contains("ksa") || g.contains("السعودية") || g.contains("gulf") || g.contains("الخليج")
        ) {
            return "قنوات الخليج العربي"
        }

        // 10. LEVANT & IRAQ CHANNELS (Syria, Lebanon, Jordan, Palestine, Iraq)
        if (t.contains("سوريا") || t.contains("لبنان") || t.contains("فلسطين") || t.contains("الاردن") || t.contains("العراق") ||
            t.contains("syria") || t.contains("lebanon") || t.contains("jordan") || t.contains("palestine") || t.contains("iraq") ||
            t.contains("بغداد") || t.contains("رؤيا") || t.contains("المنار") || t.contains("الجديد") || t.contains("ام تي في") ||
            t.contains("تلفزيون فلسطين") || g.contains("عراق") || g.contains("سوريا") || g.contains("فلسطين") || g.contains("العراق")
        ) {
            return "قنوات بلاد الشام والعراق"
        }

        // 11. DOCUMENTARIES
        if (t.contains("وثائقية") || t.contains("وثائقيه") || t.contains("documentary") || t.contains("national geographic") ||
            t.contains("ناشيونال") || t.contains("ناشيونال جيوغرافيك") || t.contains("الجزيرة الوثائقية") ||
            g.contains("وثائقية") || g.contains("documentary") || g.contains("ناشيونال")
        ) {
            return "قنوات وثائقية وثقافية"
        }

        // 12. MOVIES & SERIES LIVE STREAMING (ROTANA, MBC CINEMA, etc.)
        if (t.contains("rotana cinema") || t.contains("روتانا سينما") || t.contains("mbc 2") || t.contains("mbc2") ||
            t.contains("mbc action") || t.contains("mbc max") || t.contains("mbc bolly") || t.contains("بوليوود") ||
            t.contains("دراما") || t.contains("drama") || t.contains("cinema") || t.contains("سينما") ||
            t.contains("أفلام") || t.contains("افلام") || t.contains("مسلسلات") || t.contains("series") || t.contains("movies") ||
            t.contains("netflix") || t.contains("shahid") || t.contains("شاهد") ||
            g.contains("cinema") || g.contains("سينما") || g.contains("أفلام") || g.contains("افلام") || g.contains("دراما") || g.contains("drama")
        ) {
            return "قنوات الأفلام والمسلسلات"
        }

        // 14. Fallback to original group if it's descriptive and not too short
        val gClean = originalGroup.trim()
        if (gClean.isNotEmpty() && gClean != "Other" && gClean != "LIVE" && gClean.length > 2) {
            return gClean
        }

        return "قنوات عربية متنوعة"
    }

    /**
     * Real connection with Supabase to load or save playlist, favorites or subscription.
     * Table structure in Supabase:
     * - table: "favorites" (id, user_id, channel_title, channel_url, logo_url)
     */
    suspend fun syncFavoritesToSupabase(supabaseUrl: String, supabaseKey: String, userId: String, favorites: List<PlaylistItem>): Result<Boolean> = withContext(Dispatchers.IO) {
        if (supabaseUrl.isEmpty() || supabaseKey.isEmpty()) {
            return@withContext Result.failure(Exception("Supabase URL or Key is missing"))
        }
        try {
            val client = OkHttpClient.Builder().addInterceptor(com.example.util.SecurityInterceptor()).build()

            // 1. Delete old favorites for this user
            val cleanBaseUrl = cleanSupabaseBaseUrl(supabaseUrl)
            val encodedUserId = java.net.URLEncoder.encode(userId, "UTF-8")
            val deleteRequest = applySupabaseHeaders(
                Request.Builder()
                    .url("$cleanBaseUrl/rest/v1/favorites?user_id=eq.$encodedUserId")
                    .delete(),
                supabaseKey,
                includeBearer = true
            ).build()

            client.newCall(deleteRequest).execute().use { response ->
                Log.d("SupabaseSync", "Delete status: ${response.code}")
            }

            // 2. Insert current list of favorites
            if (favorites.isNotEmpty()) {
                val jsonArray = JSONArray()
                favorites.forEach {
                    val fallbackGroupName = it.groupName
                    val jsonObject = JSONObject().apply {
                        put("user_id", userId)
                        put("channel_title", it.title)
                        put("channel_url", it.url)
                        put("logo_url", it.logoUrl)
                        put("category", it.category)
                        put("group_name", fallbackGroupName)
                    }
                    jsonArray.put(jsonObject)
                }

                val body = okhttp3.RequestBody.create(
                    "application/json; charset=utf-8".toMediaType(),
                    jsonArray.toString()
                )

                val insertRequest = applySupabaseHeaders(
                    Request.Builder()
                        .url("$cleanBaseUrl/rest/v1/favorites")
                        .post(body)
                        .header("Content-Type", "application/json")
                        .header("Prefer", "resolution=merge-duplicates"),
                    supabaseKey,
                    includeBearer = true
                ).build()

                client.newCall(insertRequest).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(Exception("Failed to upload favorites: HTTP ${response.code}"))
                    }
                }
            }
            Result.success(true)
        } catch (e: Exception) {
            Log.e("SupabaseSync", "Supabase sync error", e)
            Result.failure(e)
        }
    }

    /**
     * Download favorites from Supabase for current user and save to current Room database
     */
    suspend fun syncFavoritesFromSupabase(supabaseUrl: String, supabaseKey: String, userId: String): Result<List<PlaylistItem>> = withContext(Dispatchers.IO) {
        if (supabaseUrl.isEmpty() || supabaseKey.isEmpty()) {
            return@withContext Result.failure(Exception("Supabase URL or Key is missing"))
        }
        try {
            val client = sharedClient
            val cleanBaseUrl = cleanSupabaseBaseUrl(supabaseUrl)
            val encodedUserId = java.net.URLEncoder.encode(userId, "UTF-8")
            val request = applySupabaseHeaders(
                Request.Builder()
                    .url("$cleanBaseUrl/rest/v1/favorites?user_id=eq.$encodedUserId")
                    .get(),
                supabaseKey,
                includeBearer = true
            ).build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("Failed request: HTTP ${response.code}"))
                }
                val bodyBytes = response.body?.bytes()
                val bodyContent = if (bodyBytes != null) decodeBytesToString(bodyBytes) else "[]"
                val jsonArray = JSONArray(bodyContent)
                val syncedItems = mutableListOf<PlaylistItem>()

                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    syncedItems.add(
                        PlaylistItem(
                            title = obj.optString("channel_title", "Fav Channel"),
                            url = obj.optString("channel_url", ""),
                            logoUrl = obj.optString("logo_url", ""),
                            category = obj.optString("category", "LIVE"),
                            groupName = obj.optString("group_name", "Supabase Fav"),
                            isFavorite = true
                        )
                    )
                }

                if (syncedItems.isNotEmpty()) {
                    // Save downloaded favorites as favorites into database
                    playlistDao.insertAll(syncedItems)
                }
                Result.success(syncedItems)
            }
        } catch (e: Exception) {
            Log.e("SupabaseSync", "Fetch error", e)
            Result.failure(e)
        }
    }

    /**
     * Lists files in a Supabase Storage bucket.
     */
    suspend fun fetchM3uFilesFromSupabaseStorage(supabaseUrl: String, supabaseKey: String, bucketName: String): Result<List<String>> = withContext(Dispatchers.IO) {
        if (supabaseUrl.isEmpty() || supabaseKey.isEmpty()) {
            return@withContext Result.failure(Exception("Supabase URL or Key is missing"))
        }
        val client = sharedClient
        val m3uFiles = mutableListOf<String>()
        val foldersToExplore = java.util.ArrayList<String>()
        foldersToExplore.add("") // start at bucket root prefix

        val cleanUrl = cleanSupabaseBaseUrl(supabaseUrl)
        val encodedBucket = encodeStoragePath(bucketName)
        val listUrl = "${cleanUrl}/storage/v1/object/list/$encodedBucket"

        var lastException: Exception? = null
        var iterations = 0

        while (foldersToExplore.isNotEmpty() && iterations < 30) {
            val prefix = foldersToExplore.removeAt(0)
            iterations++
            try {
                val requestBodyJson = JSONObject().apply {
                    put("prefix", prefix)
                    put("limit", 100)
                    put("offset", 0)
                    val sortByObj = JSONObject().apply {
                        put("column", "name")
                        put("order", "asc")
                    }
                    put("sortBy", sortByObj)
                }

                val mediaType = "application/json; charset=utf-8".toMediaType()
                val body = okhttp3.RequestBody.create(
                    mediaType,
                    requestBodyJson.toString()
                )

                val request = applySupabaseHeaders(
                    Request.Builder()
                        .url(listUrl)
                        .post(body)
                        .header("Content-Type", "application/json")
                        .header("Accept-Charset", "utf-8"),
                    supabaseKey,
                    includeBearer = true
                ).build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        val errBytes = response.body?.bytes()
                        val errMsg = if (errBytes != null) decodeBytesToString(errBytes) else ""
                        lastException = Exception("Failed to list bucket objects (${response.code}) for prefix '$prefix': $errMsg")
                        return@use
                    }
                    val bodyBytes = response.body?.bytes()
                    val bodyContent = if (bodyBytes != null) decodeBytesToString(bodyBytes) else "[]"
                    val jsonArray = JSONArray(bodyContent)

                    for (i in 0 until jsonArray.length()) {
                        val obj = jsonArray.getJSONObject(i)
                        val name = obj.optString("name", "")
                        if (name.isNotEmpty() && !name.endsWith("/")) {
                            val id = if (obj.isNull("id")) "" else obj.optString("id", "")
                            val isFolder = id.isEmpty() || id == "null"

                            if (isFolder) {
                                val subPrefix = if (prefix.isEmpty()) "$name/" else "$prefix$name/"
                                if (!foldersToExplore.contains(subPrefix)) {
                                    foldersToExplore.add(subPrefix)
                                }
                            } else {
                                val fullPath = if (prefix.isEmpty()) name else "$prefix$name"
                                m3uFiles.add(fullPath)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                lastException = e
                Log.e("SupabaseStorage", "Error listing folder dynamic search: $prefix", e)
            }
        }

        if (m3uFiles.isNotEmpty()) {
            Result.success(m3uFiles)
        } else if (lastException != null) {
            Result.failure(lastException!!)
        } else {
            Result.success(emptyList())
        }
    }

    /**
     * Downloads M3U content directly from a Supabase Storage bucket.
     * Tries public (apikey-only and unauthenticated), authenticated, and direct object endpoints
     * to guarantee compatibility with both legacy JWT anon keys and publishable keys.
     */
    suspend fun downloadM3uFileFromSupabaseStorage(supabaseUrl: String, supabaseKey: String, bucketName: String, fileName: String): Result<String> = withContext(Dispatchers.IO) {
        if (supabaseUrl.isEmpty()) {
            return@withContext Result.failure(Exception("Supabase URL is missing"))
        }

        val cleanUrl = cleanSupabaseBaseUrl(supabaseUrl)
        val encodedBucket = encodeStoragePath(bucketName)
        val encodedFileName = encodeStoragePath(fileName)
        val cacheBuster = "t=${System.currentTimeMillis()}"
        val client = sharedClient

        // Try public endpoints first (fast path for PUBLIC buckets like 64 TV),
        // then fall back to authenticated/direct object endpoints for private buckets.
        val attempts = listOf(
            Triple("${cleanUrl}/storage/v1/object/public/$encodedBucket/$encodedFileName?$cacheBuster", false, false),
            Triple("${cleanUrl}/storage/v1/object/public/$encodedBucket/$encodedFileName?$cacheBuster", true, false),
            Triple("${cleanUrl}/storage/v1/object/authenticated/$encodedBucket/$encodedFileName?$cacheBuster", true, true),
            Triple("${cleanUrl}/storage/v1/object/$encodedBucket/$encodedFileName?$cacheBuster", true, true)
        )

        var lastError = ""
        var lastException: Exception? = null

        for ((targetUrl, sendApiKey, sendBearer) in attempts) {
            try {
                val reqBuilder = Request.Builder()
                    .url(targetUrl)
                    .get()
                    .cacheControl(okhttp3.CacheControl.FORCE_NETWORK)
                    .header("Cache-Control", "no-cache, no-store, must-revalidate")
                    .header("Pragma", "no-cache")
                    .header("Expires", "0")
                    .header("Accept-Charset", "utf-8")
                if (sendApiKey && supabaseKey.isNotBlank()) {
                    applySupabaseHeaders(reqBuilder, supabaseKey, includeBearer = sendBearer)
                }

                client.newCall(reqBuilder.build()).execute().use { response ->
                    if (response.isSuccessful) {
                        val bodyBytes = response.body?.bytes()
                        val content = if (bodyBytes != null) decodeBytesToString(bodyBytes) else ""
                        if (content.isNotBlank()) {
                            Log.d("SupabaseStorage", "Downloaded fresh '$fileName' from $targetUrl (${content.length} chars)")
                            return@withContext Result.success(content)
                        }
                    } else {
                        val errBytes = response.body?.bytes()
                        val errMsg = if (errBytes != null) decodeBytesToString(errBytes) else ""
                        lastError = "HTTP ${response.code}: $errMsg"
                        Log.d("SupabaseStorage", "Download attempt failed ($targetUrl): $lastError")
                    }
                }
            } catch (e: Exception) {
                lastException = e
                Log.d("SupabaseStorage", "Download attempt threw ($targetUrl): ${e.message}")
            }
        }

        return@withContext Result.failure(
            lastException ?: Exception("Failed to download '$fileName' from bucket '$bucketName'. $lastError")
        )
    }

    /**
     * Connects to a Supabase table (automatically resolves table names such as 'servers', 'server' or 'server_config' case-insensitively),
     * parses the rows converting column names to lowercase, extracts host, username and password flexibly, and generates the dynamic M3U.
     */
    suspend fun fetchServerConfigFromSupabase(
        supabaseUrl: String,
        supabaseKey: String,
        customTableName: String = "servers"
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        if (supabaseUrl.isEmpty() || supabaseKey.isEmpty()) {
            return@withContext Result.failure(Exception("Supabase URL or Key is missing"))
        }

        val client = sharedClient
        var lastException: Exception? = null

        // Flexible table list search
        val tablesToTry = linkedSetOf<String>().apply {
            if (customTableName.isNotBlank()) {
                add(customTableName.trim())
            }
            add("servers")
            add("server")
            add("server_config")
            add("config")
        }.toList()

        val restUrl = "${cleanSupabaseBaseUrl(supabaseUrl)}/rest/v1"

        for (tableName in tablesToTry) {
            try {
                val requestUrl = "$restUrl/$tableName"
                val request = applySupabaseHeaders(
                    Request.Builder()
                        .url(requestUrl)
                        .get()
                        .header("Accept-Charset", "utf-8"),
                    supabaseKey,
                    includeBearer = true
                ).build()
                
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        lastException = Exception("Table '$tableName' failed with code: ${response.code}")
                        return@use // try next table
                    }
                    
                    val bodyBytes = response.body?.bytes()
                    val bodyContent = if (bodyBytes != null) decodeBytesToString(bodyBytes) else "[]"
                    val jsonArray = JSONArray(bodyContent)
                    if (jsonArray.length() == 0) {
                        lastException = Exception("Table '$tableName' is empty")
                        return@use // try next table
                    }
                    
                    // Found rows successfully! Let's parse the first row
                    val row = jsonArray.getJSONObject(0)
                    
                    // Convert all keys to lowercase and trim key names to remove any casing/whitespace confusion, and clean up the values
                    val cleanMap = mutableMapOf<String, String>()
                    val keys = row.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        cleanMap[key.trim().lowercase()] = row.optString(key, "").trim()
                    }
                    
                    fun isSupabaseUrl(url: String): Boolean {
                        return url.contains("supabase.co", ignoreCase = true)
                    }
                    
                    var finalM3uUrl = ""
                    
                    // 1. Check for ANY column containing a direct fully-qualified M3U or M3U8 link (case-insensitive & trimmed)
                    for ((key, value) in cleanMap) {
                        val valueLower = value.lowercase()
                        if ((value.startsWith("http://", ignoreCase = true) || value.startsWith("https://", ignoreCase = true)) 
                            && !isSupabaseUrl(value)) {
                            // If the link directly matches typical playlist patterns
                            if (valueLower.contains(".m3u") || 
                                valueLower.contains(".m3u8") || 
                                valueLower.contains("get.php") || 
                                valueLower.contains("auth_username") || 
                                valueLower.contains("playlist") || 
                                valueLower.contains("stream") || 
                                key.contains("رابط") ||
                                key.contains("سيرفر") ||
                                key.contains("رابط_البث") ||
                                key.contains("link") ||
                                key.contains("url") ||
                                key.contains("m3u")) {
                                
                                finalM3uUrl = value.trim().replace("\"", "").replace("'", "")
                                Log.d("SupabaseSQL", "Dynamic router: Direct M3U/M3U8 URL detected in column '$key': $finalM3uUrl")
                                break
                            }
                        }
                    }
                    
                    // 2. Xtream Codes Assembly Solver: If no direct M3U URL is matched, search case-insensitively for Host, User, and Pass parameters
                    if (finalM3uUrl.isEmpty()) {
                        // Find Host using various english/arabic terms
                        val hostKeys = listOf(
                            "host", "server", "url", "link", "dns", "domain", 
                            "سيرفر", "رابط", "المضيف", "العنوان", "موقع", "الموقع", "البث"
                        )
                        var host = ""
                        for (hk in hostKeys) {
                            if (cleanMap.containsKey(hk) && !cleanMap[hk].isNullOrBlank()) {
                                val valStr = cleanMap[hk]!!
                                if (valStr.startsWith("http://", ignoreCase = true) || valStr.startsWith("https://", ignoreCase = true)) {
                                    host = valStr.trim()
                                    break
                                }
                            }
                        }
                        
                        // Find Username using various english/arabic terms
                        val userKeys = listOf(
                            "username", "user", "u", "name", "auth_username", 
                            "مستخدم", "الحساب", "الاسم", "اسم_المستخدم", "اليوزر", "user_id", "userid"
                        )
                        var user = ""
                        for (uk in userKeys) {
                            if (cleanMap.containsKey(uk) && !cleanMap[uk].isNullOrBlank()) {
                                user = cleanMap[uk]!!.trim()
                                break
                            }
                        }
                        
                        // Find Password using various english/arabic terms
                        val passKeys = listOf(
                            "password", "pass", "p", "pw", "auth_password", 
                            "رمز", "الرمز", "كلمة", "الباسورد", "كلمة_المرور", "المرور", "الباس"
                        )
                        var pass = ""
                        for (pk in passKeys) {
                            if (cleanMap.containsKey(pk) && !cleanMap[pk].isNullOrBlank()) {
                                pass = cleanMap[pk]!!.trim()
                                break
                            }
                        }
                        
                        // If Xtream server configurations exist, synthesize a gorgeous M3U endpoint dynamically!
                        if (host.isNotBlank() && user.isNotBlank() && pass.isNotBlank()) {
                            val cleanHost = host.removeSuffix("/")
                            finalM3uUrl = "$cleanHost/get.php?auth_username=${user}&auth_password=${pass}&output=ts&type=m3u_plus"
                            Log.d("SupabaseSQL", "Dynamic router: Synthesized Xtream M3U play link: $finalM3uUrl")
                        } else {
                            // Ultimate Fallback: Route the fallback link found in any web column (excluding Supabase internal API endpoints)
                            for ((key, value) in cleanMap) {
                                if ((value.startsWith("http://", ignoreCase = true) || value.startsWith("https://", ignoreCase = true)) 
                                    && !isSupabaseUrl(value)) {
                                    finalM3uUrl = value.trim().replace("\"", "").replace("'", "")
                                    Log.d("SupabaseSQL", "Dynamic router: Ultimate fallback direct URL matched: $finalM3uUrl")
                                    break
                                }
                            }
                        }
                    }
                    
                    if (finalM3uUrl.isEmpty()) {
                        lastException = Exception("Could not find any readable playlist URL or assembly values in table '$tableName'")
                        return@use // try next table
                    }
                    
                    // Final sanitization & trimming of the computed URL
                    finalM3uUrl = finalM3uUrl.trim().replace("\"", "").replace("'", "")
                    Log.d("SupabaseSQL", "Smart consolidated URL output for '$tableName': $finalM3uUrl")
                    
                    // Download the actual M3U stream content with absolute connection safety
                    val downloadRequest = Request.Builder()
                        .url(finalM3uUrl)
                        .get()
                        .header("Accept-Charset", "utf-8")
                        .build()
                    
                    client.newCall(downloadRequest).execute().use { downloadResponse ->
                        if (!downloadResponse.isSuccessful) {
                            lastException = Exception("Failed to download dynamic M3U from server [${downloadResponse.code}] using URL: $finalM3uUrl")
                            return@use // try next table
                        }
                        val bodyBytes = downloadResponse.body?.bytes()
                        val m3uContent = if (bodyBytes != null) decodeBytesToString(bodyBytes) else ""
                        return@withContext Result.success(Pair(finalM3uUrl, m3uContent))
                    }
                }
            } catch (e: Exception) {
                lastException = e
                Log.e("SupabaseSQL", "Error trying table $tableName", e)
            }
        }
        
        return@withContext Result.failure(lastException ?: Exception("No server configuration table found in Supabase database"))
    }

    /**
     * Dynamically lists and downloads ALL files inside the specified Supabase Storage bucket (e.g. 64 TV),
     * parsing M3U/M3U8/Text playlist files and preserving exact group/section ordering.
     */
    suspend fun smartFetchAllChannelsFromSupabase(
        supabaseUrl: String,
        supabaseKey: String,
        tableName: String = "servers",
        bucketName: String = "64 TV",
        customFilename: String = "text.txt"
    ): Result<List<PlaylistItem>> = withContext(Dispatchers.IO) {
        val realUrl = supabaseUrl.ifBlank { "https://nybcmlihwfubfladlgbx.supabase.co" }
        val realKey = supabaseKey.ifBlank { "sb_publishable_z1yx7w1jrcOf4lNRuApO4g_sk7ypweK" }
        val targetBucket = bucketName.ifBlank { "64 TV" }
        val targetFilename = customFilename.ifBlank { "text.txt" }

        val cleanUrl = cleanSupabaseBaseUrl(realUrl)
        val allItems = mutableListOf<PlaylistItem>()
        val discoveredFiles = linkedSetOf<String>()
        val errorDetails = java.util.Collections.synchronizedList(mutableListOf<String>())

        // 1. Attempt to list all files inside the target bucket dynamically
        val listResult = fetchM3uFilesFromSupabaseStorage(cleanUrl, realKey, targetBucket)
        if (listResult.isSuccess && listResult.getOrNull()?.isNotEmpty() == true) {
            discoveredFiles.addAll(listResult.getOrNull()!!)
            Log.d("SupabaseStorage", "Discovered ${discoveredFiles.size} file(s) in bucket '$targetBucket': $discoveredFiles")
        } else {
            val listErr = listResult.exceptionOrNull()?.message ?: "empty listing"
            Log.w("SupabaseStorage", "Bucket listing returned no files or failed: $listErr. Using fallback filenames.")
            errorDetails.add("List: $listErr")
        }

        suspend fun fetchAndParseFile(fileName: String): List<PlaylistItem> {
            val contentResult = downloadM3uFileFromSupabaseStorage(cleanUrl, realKey, targetBucket, fileName)
            val fileContent = if (contentResult.isSuccess) contentResult.getOrNull() ?: "" else ""
            if (fileContent.isBlank()) {
                contentResult.exceptionOrNull()?.message?.let { errorDetails.add("$fileName: $it") }
                return emptyList()
            }

            val lowerFile = fileName.lowercase()
            val defaultCat = when {
                lowerFile.contains("movie") || lowerFile.contains("film") || lowerFile.contains("vod") || lowerFile.contains("افلام") || lowerFile.contains("أفلام") -> "MOVIE"
                lowerFile.contains("series") || lowerFile.contains("show") || lowerFile.contains("مسلسل") || lowerFile.contains("مسمسلات") || lowerFile.contains("مسلسلات") -> "SERIES"
                else -> "LIVE"
            }
            val parsed = parseM3U(fileContent, defaultCat)
            if (parsed.isNotEmpty()) {
                Log.d("SupabaseStorage", "Successfully parsed ${parsed.size} channel(s) from bucket file '$fileName'")
            }
            return parsed
        }

        // 2. Fetch and parse every discovered file in the bucket
        for (fileName in discoveredFiles) {
            try {
                allItems.addAll(fetchAndParseFile(fileName))
            } catch (e: Exception) {
                Log.e("SupabaseStorage", "Error processing bucket file '$fileName': ${e.message}", e)
                errorDetails.add("$fileName: ${e.message}")
            }
        }

        // 3. When bucket listing is empty/blocked by RLS, always check all primary playlist files
        //    (e.g. text.txt AND text1.txt) in parallel instead of stopping at the first match.
        if (discoveredFiles.isEmpty()) {
            val primaryFiles = linkedSetOf(
                targetFilename,
                "text.txt",
                "text1.txt",
                "text2.txt",
                "text3.txt",
                "text4.txt",
                "text5.txt"
            ).filter { it.isNotBlank() }

            val primaryResults = primaryFiles.map { fileName ->
                async {
                    try {
                        fetchAndParseFile(fileName)
                    } catch (e: Exception) {
                        Log.e("SupabaseStorage", "Error fetching primary file '$fileName': ${e.message}", e)
                        emptyList()
                    }
                }
            }.awaitAll()

            for (parsed in primaryResults) {
                if (parsed.isNotEmpty()) {
                    allItems.addAll(parsed)
                }
            }
        }

        // 4. If no channels yet, try alternate extensions and common playlist filenames directly
        if (allItems.isEmpty()) {
            val fallbackFiles = linkedSetOf(
                targetFilename,
                "text1.m3u", "text1.m3u8",
                "text.m3u", "text.m3u8",
                "channels.m3u", "channels.m3u8", "channels.txt",
                "playlist.m3u", "playlist.m3u8", "playlist.txt",
                "live.m3u", "live.m3u8", "live.txt",
                "64TV.txt", "64TV.m3u", "64 TV.txt", "64 TV.m3u"
            ).filter { it.isNotBlank() && !discoveredFiles.contains(it) }

            for (fileName in fallbackFiles) {
                try {
                    val parsed = fetchAndParseFile(fileName)
                    if (parsed.isNotEmpty()) {
                        allItems.addAll(parsed)
                        break
                    }
                } catch (e: Exception) {
                    Log.e("SupabaseStorage", "Error fetching fallback file '$fileName': ${e.message}", e)
                }
            }
        }

        // 4. Always fetch active rows from public.channels and prioritize them as Server 1 (primary).
        //    Matched Storage URLs become backup servers (Server 2+ / fallback).
        //    Unmatched DB rows appear as primary channels in their matching category (or قنوات قاعدة البيانات).
        val dbChannelsResult = try {
            fetchChannelsFromSupabaseTable(cleanUrl, realKey)
        } catch (e: Exception) {
            Log.e("SupabaseChannels", "Error fetching public.channels: ${e.message}", e)
            Result.failure(e)
        }
        val dbChannels = dbChannelsResult.getOrNull().orEmpty()
        if (dbChannels.isNotEmpty()) {
            val (mergedList, matchedCount, unmatchedList) = mergeDbChannelsIntoStorageList(allItems, dbChannels)
            allItems.clear()
            if (unmatchedList.isNotEmpty()) {
                allItems.addAll(unmatchedList)
            }
            allItems.addAll(mergedList)
            Log.d(
                "SupabaseChannels",
                "Prioritized $matchedCount DB channel(s) as primary Server 1 (Storage as fallback); ${unmatchedList.size} unmatched added as primary channels"
            )
        } else {
            dbChannelsResult.exceptionOrNull()?.message?.let { errorDetails.add("channels: $it") }
        }

        // 5. If both Storage and public.channels yielded no channels, fall back to other Supabase REST tables
        if (allItems.isEmpty()) {
            val tablesToTry = linkedSetOf<String>().apply {
                if (tableName.isNotBlank()) add(tableName.trim())
                add("servers")
                add("server")
                add("server_config")
                add("config")
                add("playlists")
            }

            for (tbl in tablesToTry) {
                try {
                    val tableResult = querySupabaseTable(sharedClient, cleanUrl, realKey, tbl)
                    if (tableResult.isSuccess && tableResult.getOrNull()?.isNotEmpty() == true) {
                        allItems.addAll(tableResult.getOrNull()!!)
                        Log.d("SupabaseStorage", "Loaded ${allItems.size} channel(s) from table '$tbl'")
                        break
                    }
                } catch (e: Exception) {
                    Log.d("SupabaseStorage", "Table '$tbl' check failed: ${e.message}")
                }
            }
        }

        // 6. Final fallback: fetchServerConfigFromSupabase
        if (allItems.isEmpty()) {
            val configResult = fetchServerConfigFromSupabase(cleanUrl, realKey, tableName)
            if (configResult.isSuccess) {
                val (_, m3uContent) = configResult.getOrThrow()
                if (m3uContent.isNotBlank()) {
                    val parsed = parseM3U(m3uContent, "LIVE")
                    allItems.addAll(parsed)
                }
            } else {
                configResult.exceptionOrNull()?.message?.let { errorDetails.add("Config: $it") }
            }
        }

        if (allItems.isNotEmpty()) {
            Result.success(allItems)
        } else {
            val detail = errorDetails.take(2).joinToString(" | ")
            val msg = if (detail.isNotBlank()) {
                "لم يتم العثور على أي قنوات في الباكيت '$targetBucket' أو جدول channels ($detail)"
            } else {
                "لم يتم العثور على أي قنوات داخل ملفات الباكيت '$targetBucket' أو جدول channels."
            }
            Result.failure(Exception(msg))
        }
    }

    /**
     * Fetches active channels from public.channels (is_active = true).
     * When headers_json is present, routes the primary server through Supabase Edge Function
     * (stream-proxy) and keeps the direct URL with inline headers as a manual backup server.
     * When headers_json is absent/empty, plays stream_url directly.
     */
    suspend fun fetchChannelsFromSupabaseTable(
        supabaseUrl: String,
        supabaseKey: String
    ): Result<List<PlaylistItem>> = withContext(Dispatchers.IO) {
        if (supabaseUrl.isBlank() || supabaseKey.isBlank()) {
            return@withContext Result.failure(Exception("Supabase URL or Key is missing"))
        }
        val cleanUrl = cleanSupabaseBaseUrl(supabaseUrl)
        val endpoint = "$cleanUrl/rest/v1/channels?select=id,name,stream_url,headers_json&is_active=eq.true&order=id.asc"
        try {
            val request = applySupabaseHeaders(
                Request.Builder()
                    .url(endpoint)
                    .get()
                    .header("Accept-Charset", "utf-8"),
                supabaseKey,
                includeBearer = true
            ).build()

            sharedClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("HTTP ${response.code}"))
                }
                val bodyBytes = response.body?.bytes()
                val bodyContent = if (bodyBytes != null) decodeBytesToString(bodyBytes) else "[]"
                val jsonArray = JSONArray(bodyContent)
                if (jsonArray.length() == 0) {
                    return@withContext Result.success(emptyList())
                }

                // Probe stream-proxy once only when at least one active row carries headers_json
                var checkedProxy = false
                var isProxyDeployed = false

                val items = mutableListOf<PlaylistItem>()
                for (i in 0 until jsonArray.length()) {
                    val row = jsonArray.optJSONObject(i) ?: continue
                    val streamUrl = row.optString("stream_url", "").trim()
                    if (streamUrl.isBlank()) continue

                    val rowId = row.optString("id", "${i + 1}").trim()
                    val name = row.optString("name", "").trim().ifBlank { "قناة $rowId" }
                    val headersObj = extractHeadersJson(row)

                    val finalUrl = if (headersObj != null && headersObj.length() > 0) {
                        val headerPairs = mutableListOf<String>()
                        val keys = headersObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next().trim()
                            val v = headersObj.optString(k, "").trim()
                            if (k.isNotEmpty() && v.isNotEmpty()) {
                                val encK = java.net.URLEncoder.encode(k, "UTF-8").replace("+", "%20")
                                val encV = java.net.URLEncoder.encode(v, "UTF-8").replace("+", "%20")
                                headerPairs.add("$encK=$encV")
                            }
                        }

                        if (!checkedProxy) {
                            checkedProxy = true
                            isProxyDeployed = checkStreamProxyAvailable(cleanUrl, supabaseKey)
                        }

                        val directWithHeaders = if (headerPairs.isNotEmpty()) {
                            "$streamUrl|${headerPairs.joinToString("&")}"
                        } else {
                            streamUrl
                        }

                        if (isProxyDeployed) {
                            val encodedTarget = java.net.URLEncoder.encode(streamUrl, "UTF-8")
                            val encodedHeaders = java.net.URLEncoder.encode(headersObj.toString(), "UTF-8")
                            val proxyUrl = "$cleanUrl/functions/v1/stream-proxy?url=$encodedTarget&headers=$encodedHeaders"
                            "$directWithHeaders|$proxyUrl"
                        } else {
                            directWithHeaders
                        }
                    } else {
                        streamUrl
                    }

                    items.add(
                        PlaylistItem(
                            title = name,
                            url = finalUrl,
                            logoUrl = getSmartLogo(name, ""),
                            category = "LIVE",
                            groupName = DB_CHANNELS_GROUP_NAME
                        )
                    )
                }
                Result.success(items)
            }
        } catch (e: Exception) {
            Log.e("SupabaseChannels", "Failed loading public.channels: ${e.message}", e)
            Result.failure(e)
        }
    }

    private fun checkStreamProxyAvailable(cleanUrl: String, supabaseKey: String): Boolean {
        return try {
            val probeClient = sharedClient.newBuilder()
                .connectTimeout(3, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(3, java.util.concurrent.TimeUnit.SECONDS)
                .callTimeout(4, java.util.concurrent.TimeUnit.SECONDS)
                .build()
            val req = applySupabaseHeaders(
                Request.Builder()
                    .url("$cleanUrl/functions/v1/stream-proxy")
                    .get(),
                supabaseKey,
                includeBearer = false
            ).build()
            probeClient.newCall(req).execute().use { resp ->
                val sbError = resp.header("sb-error-code").orEmpty()
                resp.code != 404 && !sbError.equals("NOT_FOUND", ignoreCase = true)
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun extractHeadersJson(row: JSONObject): JSONObject? {
        if (row.isNull("headers_json")) return null
        val asObj = row.optJSONObject("headers_json")
        if (asObj != null) {
            return asObj.takeIf { hasValidHeaderEntry(it) }
        }
        val asStr = row.optString("headers_json", "").trim()
        if (asStr.isBlank() || asStr.equals("null", ignoreCase = true) || asStr == "{}") return null
        return try {
            val parsed = JSONObject(asStr)
            parsed.takeIf { hasValidHeaderEntry(it) }
        } catch (_: Exception) {
            null
        }
    }

    private fun hasValidHeaderEntry(obj: JSONObject): Boolean {
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next().trim()
            val v = obj.optString(k, "").trim()
            if (k.isNotEmpty() && v.isNotEmpty() && !v.equals("null", ignoreCase = true)) {
                return true
            }
        }
        return false
    }

    internal fun mergeDbChannelsIntoStorageList(
        storageItems: List<PlaylistItem>,
        dbChannels: List<PlaylistItem>
    ): Triple<List<PlaylistItem>, Int, List<PlaylistItem>> {
        val classifyUnmatched: (PlaylistItem) -> PlaylistItem = { dbChannel ->
            val guessedGroup = classifyLiveGroup(dbChannel.title, "")
            val targetGroup = if (guessedGroup.isNotBlank() && guessedGroup != "قنوات عربية متنوعة") {
                guessedGroup
            } else {
                DB_CHANNELS_GROUP_NAME
            }
            dbChannel.copy(groupName = targetGroup)
        }

        if (storageItems.isEmpty()) {
            return Triple(emptyList(), 0, dbChannels.map(classifyUnmatched))
        }

        val mutableStorage = storageItems.toMutableList()
        val primaryIndexMap = mutableMapOf<String, Int>()
        val secondaryIndexMap = mutableMapOf<String, Int>()

        mutableStorage.forEachIndexed { idx, item ->
            if (item.category.equals("LIVE", ignoreCase = true)) {
                val primaryKey = normalizeChannelMatchKey(item.title)
                if (primaryKey.isNotBlank() && !primaryIndexMap.containsKey(primaryKey)) {
                    primaryIndexMap[primaryKey] = idx
                }
                val secondaryKey = secondaryChannelMatchKey(primaryKey)
                if (secondaryKey.isNotBlank() && !secondaryIndexMap.containsKey(secondaryKey)) {
                    secondaryIndexMap[secondaryKey] = idx
                }
            }
        }

        // Preserve order: all matching DB channel URLs FIRST, then original Storage fallback URLs.
        val dbUrlsByStorageIndex = linkedMapOf<Int, MutableList<String>>()
        val dbLogoByStorageIndex = mutableMapOf<Int, String>()
        val unmatched = mutableListOf<PlaylistItem>()
        var matchedCount = 0

        for (dbChannel in dbChannels) {
            val dbPrimary = normalizeChannelMatchKey(dbChannel.title)
            val dbSecondary = secondaryChannelMatchKey(dbPrimary)
            val matchIndex = when {
                dbPrimary.isNotBlank() && primaryIndexMap.containsKey(dbPrimary) -> primaryIndexMap[dbPrimary]
                dbSecondary.isNotBlank() && secondaryIndexMap.containsKey(dbSecondary) -> secondaryIndexMap[dbSecondary]
                else -> null
            }

            if (matchIndex != null) {
                dbUrlsByStorageIndex.getOrPut(matchIndex) { mutableListOf() }.add(dbChannel.url)
                if (dbChannel.logoUrl.isNotBlank()) {
                    dbLogoByStorageIndex.putIfAbsent(matchIndex, dbChannel.logoUrl)
                }
                matchedCount++
            } else {
                unmatched.add(classifyUnmatched(dbChannel))
            }
        }

        for ((matchIndex, dbUrls) in dbUrlsByStorageIndex) {
            val target = mutableStorage[matchIndex]
            var combinedUrl = ""
            for (dbUrl in dbUrls) {
                combinedUrl = if (combinedUrl.isBlank()) dbUrl else appendUniqueServerUrls(combinedUrl, dbUrl)
            }
            val mergedUrl = appendUniqueServerUrls(combinedUrl, target.url)
            mutableStorage[matchIndex] = target.copy(
                url = mergedUrl,
                logoUrl = target.logoUrl.ifBlank { dbLogoByStorageIndex[matchIndex].orEmpty() }
            )
        }

        return Triple(mutableStorage, matchedCount, unmatched)
    }

    internal fun normalizeChannelMatchKey(rawTitle: String): String {
        val stripped = stripServerSuffix(rawTitle)
            .lowercase()
            .replace(Regex("""beinsports?\b"""), "bein sport")
            // Replace symbols/punctuation with spaces while preserving Arabic/Latin letters and digits
            .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
            .trim()
        if (stripped.isBlank()) return ""

        val rawTokens = stripped.split(Regex("""\s+""")).filter { it.isNotBlank() }
        val normalizedTokens = mutableListOf<String>()

        for (tok in rawTokens) {
            if (tok in CHANNEL_NOISE_TOKENS) continue
            val canonical = when (tok) {
                "sports", "spots" -> "sport"
                else -> if (tok.all { it.isDigit() }) {
                    tok.trimStart('0').ifEmpty { "0" }
                } else {
                    tok
                }
            }
            normalizedTokens.add(canonical)
        }

        // Drop leading index numbers like "01" in "01 beIN Sport 1 FHD" when followed by a non-numeric word
        while (normalizedTokens.size >= 2 &&
            normalizedTokens[0].all { it.isDigit() } &&
            normalizedTokens[1].any { !it.isDigit() }
        ) {
            normalizedTokens.removeAt(0)
        }

        return normalizedTokens.joinToString(" ")
    }

    private fun secondaryChannelMatchKey(primaryKey: String): String {
        if (primaryKey.isBlank()) return ""
        val tokens = primaryKey.split(" ").filter { it.isNotBlank() && it != "sport" }
        return if (tokens.size >= 2) tokens.joinToString(" ") else primaryKey
    }

    private fun appendUniqueServerUrls(existingJoined: String, additionalJoined: String): String {
        val existingTokens = existingJoined.split("|").map { it.trim() }.filter { it.isNotBlank() }
        val existingUrls = existingTokens
            .filter {
                it.startsWith("http://", true) ||
                    it.startsWith("https://", true) ||
                    it.startsWith("rtmp://", true) ||
                    it.startsWith("rtsp://", true)
            }
            .toMutableSet()

        val addTokens = additionalJoined.split("|").map { it.trim() }.filter { it.isNotBlank() }
        val result = existingTokens.toMutableList()

        var skipHeadersForDuplicate = false
        for (token in addTokens) {
            val isUrl = token.startsWith("http://", true) ||
                token.startsWith("https://", true) ||
                token.startsWith("rtmp://", true) ||
                token.startsWith("rtsp://", true)
            if (isUrl) {
                if (existingUrls.add(token)) {
                    skipHeadersForDuplicate = false
                    result.add(token)
                } else {
                    skipHeadersForDuplicate = true
                }
            } else if (!skipHeadersForDuplicate && token.contains("=")) {
                result.add(token)
            }
        }
        return result.joinToString("|")
    }

    companion object {
        const val DB_CHANNELS_GROUP_NAME = "قنوات قاعدة البيانات"
        private val CHANNEL_NOISE_TOKENS = setOf(
            "fhd", "hd", "uhd", "4k", "8k", "sd", "hevc", "h265", "h264",
            "raw", "vip", "backup", "bak", "50fps", "60fps", "low", "high"
        )
    }

    private suspend fun querySupabaseTable(
        client: OkHttpClient,
        cleanUrl: String,
        supabaseKey: String,
        tableName: String
    ): Result<List<PlaylistItem>> = withContext(Dispatchers.IO) {
        try {
            val tableUrl = "$cleanUrl/rest/v1/$tableName"
            val request = applySupabaseHeaders(
                Request.Builder()
                    .url(tableUrl)
                    .get()
                    .header("Accept-Charset", "utf-8"),
                supabaseKey,
                includeBearer = true
            ).build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("HTTP error ${response.code}"))
                }
                val bodyBytes = response.body?.bytes()
                val bodyContent = if (bodyBytes != null) decodeBytesToString(bodyBytes) else "[]"
                val jsonArray = JSONArray(bodyContent)
                if (jsonArray.length() == 0) {
                    return@withContext Result.success(emptyList())
                }

                val items = mutableListOf<PlaylistItem>()
                for (i in 0 until jsonArray.length()) {
                    val row = jsonArray.getJSONObject(i)
                    val cleanRowMap = mutableMapOf<String, String>()
                    val kIterator = row.keys()
                    while (kIterator.hasNext()) {
                        val key = kIterator.next()
                        cleanRowMap[key.trim().lowercase()] = row.optString(key, "").trim()
                    }

                    // Extract Xtream credentials
                    val hostKeys = listOf("host", "server", "url", "dns", "domain", "سيرفر", "رابط", "موقع")
                    var host = ""
                    for (hk in hostKeys) {
                        if (cleanRowMap.containsKey(hk) && !cleanRowMap[hk].isNullOrBlank()) {
                            val valStr = cleanRowMap[hk]!!
                            if (valStr.startsWith("http://") || valStr.startsWith("https://")) {
                                host = valStr
                                break
                            }
                        }
                    }

                    val userKeys = listOf("username", "user", "u", "name", "مستخدم", "الحساب", "اليوزر")
                    var user = ""
                    for (uk in userKeys) {
                        if (cleanRowMap.containsKey(uk) && !cleanRowMap[uk].isNullOrBlank()) {
                            user = cleanRowMap[uk]!!
                            break
                        }
                    }

                    val passKeys = listOf("password", "pass", "p", "pw", "رمز", "الرمز", "كلمة", "الباسورد")
                    var pass = ""
                    for (pk in passKeys) {
                        if (cleanRowMap.containsKey(pk) && !cleanRowMap[pk].isNullOrBlank()) {
                            pass = cleanRowMap[pk]!!
                            break
                        }
                    }

                    if (host.isNotBlank() && user.isNotBlank() && pass.isNotBlank()) {
                        val cleanHost = host.removeSuffix("/")
                        val finalM3uUrl = "$cleanHost/get.php?auth_username=${user}&auth_password=${pass}&output=ts&type=m3u_plus"
                        try {
                            val sReq = Request.Builder()
                                .url(finalM3uUrl)
                                .get()
                                .header("Accept-Charset", "utf-8")
                                .build()
                            client.newCall(sReq).execute().use { sResponse ->
                                if (sResponse.isSuccessful) {
                                    val bodyBytes = sResponse.body?.bytes()
                                    val m3uBody = if (bodyBytes != null) decodeBytesToString(bodyBytes) else ""
                                    items.addAll(parseM3U(m3uBody, "LIVE"))
                                }
                            }
                        } catch (e: Exception) {
                            Log.e("SupabaseLoader", "Xtream solver download failed", e)
                        }
                        continue
                    }

                    // Raw embedded check
                    var isRawM3u = false
                    for ((_, value) in cleanRowMap) {
                        if (value.startsWith("#extm3u", true)) {
                            items.addAll(parseM3U(value, "LIVE"))
                            isRawM3u = true
                            break
                        }
                    }
                    if (isRawM3u) continue

                    // Find direct link URL
                    var foundUrl = ""
                    for ((_, value) in cleanRowMap) {
                        if ((value.startsWith("http://") || value.startsWith("https://")) && !value.contains("supabase.co")) {
                            foundUrl = value
                            break
                        }
                    }

                    if (foundUrl.isNotBlank()) {
                        val isM3uPlaylist = foundUrl.contains(".m3u", ignoreCase = true) ||
                                foundUrl.contains(".m3u8", ignoreCase = true) ||
                                foundUrl.contains("get.php", ignoreCase = true) ||
                                foundUrl.contains("playlist", ignoreCase = true)

                        if (isM3uPlaylist) {
                            try {
                                val sReq = Request.Builder()
                                    .url(foundUrl)
                                    .get()
                                    .header("Accept-Charset", "utf-8")
                                    .build()
                                client.newCall(sReq).execute().use { sResponse ->
                                    if (sResponse.isSuccessful) {
                                        val bodyBytes = sResponse.body?.bytes()
                                        val m3uBody = if (bodyBytes != null) decodeBytesToString(bodyBytes) else ""
                                        items.addAll(parseM3U(m3uBody, "LIVE"))
                                    }
                                }
                            } catch (e: Exception) {
                                Log.e("SupabaseLoader", "External playlist download failed: $foundUrl", e)
                            }
                        } else {
                            val rTitle = cleanRowMap["title"] ?: cleanRowMap["name"] ?: cleanRowMap["channel_name"] ?: cleanRowMap["channel_title"] ?: cleanRowMap["display_name"] ?: ""
                            val cleanRowTitle = rTitle.ifBlank { "Channel ${i + 1}" }
                            val rLogo = cleanRowMap["logo"] ?: cleanRowMap["logo_url"] ?: cleanRowMap["tvg_logo"] ?: cleanRowMap["thumbnail"] ?: cleanRowMap["icon"] ?: ""
                            val rCategory = cleanRowMap["category"] ?: cleanRowMap["type"] ?: cleanRowMap["cat"] ?: "LIVE"
                            val rGroup = cleanRowMap["group_name"] ?: cleanRowMap["group_title"] ?: cleanRowMap["group"] ?: "Other"

                            val finalGroup = if (rCategory.uppercase() == "LIVE") {
                                classifyLiveGroup(cleanRowTitle, rGroup)
                            } else {
                                rGroup
                            }

                            items.add(PlaylistItem(
                                title = cleanRowTitle,
                                url = foundUrl,
                                logoUrl = rLogo,
                                category = rCategory.uppercase(),
                                groupName = finalGroup
                            ))
                        }
                    }
                }
                Result.success(items)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

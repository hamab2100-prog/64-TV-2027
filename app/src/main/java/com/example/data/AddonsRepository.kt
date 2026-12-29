package com.example.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class SupabaseAddon(
    val id: String,
    val slug: String,
    val name: String,
    val description: String,
    val iconUrl: String,
    val targetSection: String,
    val groupTitle: String,
    val sourceType: String,
    val sourceUrl: String,
    val headersJson: Map<String, String>,
    val isActive: Boolean,
    val isEnabledGlobal: Boolean,
    val sortOrder: Int
)

sealed class AddonChannelLoadState {
    data object Loading : AddonChannelLoadState()
    data class Loaded(val items: List<PlaylistItem>) : AddonChannelLoadState()
    data class PendingSource(val message: String) : AddonChannelLoadState()
    data class Error(val message: String) : AddonChannelLoadState()
}

data class LiveAddonSection(
    val addon: SupabaseAddon,
    val displayTitle: String,
    val state: AddonChannelLoadState
)

/**
 * Loads active global addons from `public.addons` for any section (`live_tv`, `movies`, `series`)
 * and calls the Supabase Edge Function `addon-extractor` via POST with `{"section": "<section>"}`.
 * Handles `response.addons` as either a slug-keyed JSONObject (live contract) or a JSONArray.
 */
class AddonsRepository(private val playlistRepository: PlaylistRepository) {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor(com.example.util.SecurityInterceptor())
            .build()
    }

    private fun cleanBaseUrl(supabaseUrl: String): String {
        return supabaseUrl.trim().removeSuffix("/").replace("/rest/v1", "").removeSuffix("/")
    }

    private fun categoryForSection(section: String): String {
        return when (section.trim().lowercase()) {
            "movies", "movie" -> "MOVIE"
            "series", "tv" -> "SERIES"
            else -> "LIVE"
        }
    }

    private fun formatAddonDisplayTitle(addon: SupabaseAddon): String {
        val rawTitle = addon.groupTitle.ifBlank { addon.name }.trim()
        return rawTitle.ifBlank { addon.slug }
    }

    private fun deterministicNegativeId(addonId: String, category: String, key: String): Int {
        val hash = "$addonId|$category|$key".hashCode()
        val positive = if (hash == Int.MIN_VALUE) 1 else kotlin.math.abs(hash)
        return -(positive.coerceAtLeast(1))
    }

    suspend fun fetchAddonsForSection(
        supabaseUrl: String,
        supabaseKey: String,
        section: String
    ): Result<List<SupabaseAddon>> = withContext(Dispatchers.IO) {
        if (supabaseUrl.isBlank() || supabaseKey.isBlank()) {
            return@withContext Result.failure(Exception("إعدادات Supabase غير مكتملة"))
        }
        val baseUrl = cleanBaseUrl(supabaseUrl)
        val encodedSection = URLEncoder.encode(section.trim().lowercase(), "UTF-8")
        val endpoint = "$baseUrl/rest/v1/addons" +
            "?select=id,slug,name,description,icon_url,target_section,group_title,source_type,source_url,headers_json,is_active,is_enabled_global,sort_order" +
            "&is_active=eq.true&is_enabled_global=eq.true&target_section=eq.$encodedSection&order=sort_order.asc"

        try {
            val reqBuilder = Request.Builder()
                .url(endpoint)
                .get()
                .header("Accept", "application/json")
                .header("Accept-Charset", "utf-8")
                .header("apikey", supabaseKey)
            if (supabaseKey.startsWith("eyJ") && supabaseKey.count { it == '.' } == 2) {
                reqBuilder.header("Authorization", "Bearer $supabaseKey")
            }

            client.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("تعذر جلب إضافات $section (HTTP ${response.code})"))
                }
                val body = response.body?.string().orEmpty()
                val arr = JSONArray(body)
                val list = mutableListOf<SupabaseAddon>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").trim()
                    val slug = obj.optString("slug", "").trim()
                    if (id.isEmpty() || slug.isEmpty()) continue
                    list.add(
                        SupabaseAddon(
                            id = id,
                            slug = slug,
                            name = obj.optString("name", slug).trim(),
                            description = obj.optString("description", "").trim(),
                            iconUrl = obj.optString("icon_url", "").trim(),
                            targetSection = obj.optString("target_section", section).trim(),
                            groupTitle = obj.optString("group_title", "").trim(),
                            sourceType = obj.optString("source_type", "json").trim(),
                            sourceUrl = obj.optString("source_url", "").trim(),
                            headersJson = parseHeadersMap(obj),
                            isActive = obj.optBoolean("is_active", false),
                            isEnabledGlobal = obj.optBoolean("is_enabled_global", false),
                            sortOrder = obj.optInt("sort_order", i + 1)
                        )
                    )
                }
                val deduped = list.distinctBy { "${it.id.lowercase()}|${it.slug.lowercase()}" }
                    .distinctBy { it.slug.lowercase() }
                Result.success(deduped)
            }
        } catch (e: Exception) {
            Log.e("AddonsRepository", "Failed fetching public.addons ($section): ${e.message}", e)
            Result.failure(Exception("تعذر الاتصال بجدول الإضافات: ${e.message ?: "خطأ غير معروف"}"))
        }
    }

    /**
     * Calls POST `/functions/v1/addon-extractor` with `{"section": "<section>"}`,
     * merges returned entries with `activeAddons` from `public.addons`, and produces
     * independent [LiveAddonSection] objects with Loading/Loaded/PendingSource/Error states.
     */
    suspend fun fetchExtractedSections(
        supabaseUrl: String,
        supabaseKey: String,
        section: String,
        activeAddons: List<SupabaseAddon>
    ): List<LiveAddonSection> = withContext(Dispatchers.IO) {
        val normalizedSection = section.trim().lowercase()
        val category = categoryForSection(normalizedSection)
        val extractorMapResult = callAddonExtractorPost(supabaseUrl, supabaseKey, normalizedSection)

        if (extractorMapResult.isFailure) {
            val errMsg = extractorMapResult.exceptionOrNull()?.message ?: "تعذر الاتصال بدالة addon-extractor"
            // Fall back to each addon's own source_url if configured; otherwise isolate the error to that card
            return@withContext activeAddons.map { addon ->
                val title = formatAddonDisplayTitle(addon)
                if (addon.sourceUrl.isNotBlank()) {
                    val fb = fetchFromSourceUrl(addon, title, category)
                    if (fb.isSuccess && fb.getOrNull()?.isNotEmpty() == true) {
                        LiveAddonSection(addon, title, AddonChannelLoadState.Loaded(fb.getOrNull()!!))
                    } else {
                        LiveAddonSection(addon, title, AddonChannelLoadState.Error(errMsg))
                    }
                } else {
                    LiveAddonSection(addon, title, AddonChannelLoadState.Error(errMsg))
                }
            }
        }

        val extractedEntries = extractorMapResult.getOrNull().orEmpty()
        val activeBySlug = activeAddons.associateBy { it.slug.trim().lowercase() }
        val resultSections = mutableListOf<LiveAddonSection>()
        val handledSlugs = mutableSetOf<String>()

        // Preserve public.addons sort_order first without duplicating normalized slugs
        for (addon in activeAddons) {
            val slugKey = addon.slug.trim().lowercase()
            if (!handledSlugs.add(slugKey)) continue
            val entryObj = extractedEntries[slugKey]
            resultSections.add(buildSectionFromEntry(addon, entryObj, category))
        }

        // Also include any addon returned by response.addons that wasn't already in activeAddons
        for ((slugKey, entryObj) in extractedEntries) {
            if (slugKey in handledSlugs || activeBySlug.containsKey(slugKey)) continue
            val fallbackAddon = SupabaseAddon(
                id = "extractor_${normalizedSection}_$slugKey",
                slug = entryObj.optString("slug", slugKey).ifBlank { slugKey },
                name = entryObj.optString("name", slugKey).ifBlank { slugKey },
                description = entryObj.optString("message", ""),
                iconUrl = entryObj.optString("icon_url", ""),
                targetSection = entryObj.optString("target_section", normalizedSection),
                groupTitle = entryObj.optString("group_title", ""),
                sourceType = "json",
                sourceUrl = "",
                headersJson = emptyMap(),
                isActive = true,
                isEnabledGlobal = true,
                sortOrder = 999
            )
            resultSections.add(buildSectionFromEntry(fallbackAddon, entryObj, category))
        }

        resultSections
    }

    suspend fun retrySingleAddonSection(
        addon: SupabaseAddon,
        supabaseUrl: String,
        supabaseKey: String,
        section: String
    ): LiveAddonSection = withContext(Dispatchers.IO) {
        val normalizedSection = section.trim().lowercase()
        val category = categoryForSection(normalizedSection)
        val displayTitle = formatAddonDisplayTitle(addon)
        val slugKey = addon.slug.trim().lowercase()

        val extractorResult = callAddonExtractorPost(supabaseUrl, supabaseKey, normalizedSection)
        if (extractorResult.isSuccess) {
            val entryObj = extractorResult.getOrNull()?.get(slugKey)
            return@withContext buildSectionFromEntry(addon, entryObj, category)
        }

        if (addon.sourceUrl.isNotBlank()) {
            val fb = fetchFromSourceUrl(addon, displayTitle, category)
            if (fb.isSuccess && fb.getOrNull()?.isNotEmpty() == true) {
                return@withContext LiveAddonSection(addon, displayTitle, AddonChannelLoadState.Loaded(fb.getOrNull()!!))
            }
        }

        val errMsg = extractorResult.exceptionOrNull()?.message ?: "تعذر إعادة تحميل $displayTitle"
        LiveAddonSection(addon, displayTitle, AddonChannelLoadState.Error(errMsg))
    }

    private fun buildSectionFromEntry(
        addon: SupabaseAddon,
        entryObj: JSONObject?,
        category: String
    ): LiveAddonSection {
        val entryGroup = entryObj?.optString("group_title", "")?.trim().orEmpty()
        val entryName = entryObj?.optString("name", "")?.trim().orEmpty()
        val enrichedAddon = addon.copy(
            groupTitle = entryGroup.ifBlank { addon.groupTitle },
            name = entryName.ifBlank { addon.name }
        )
        val displayTitle = formatAddonDisplayTitle(enrichedAddon)

        if (entryObj != null) {
            val channelsArr = entryObj.optJSONArray("channels")
            val parsedItems = if (channelsArr != null && channelsArr.length() > 0) {
                parseJsonChannelArray(channelsArr, displayTitle, enrichedAddon.headersJson, enrichedAddon.id, category)
            } else {
                emptyList()
            }

            if (parsedItems.isNotEmpty()) {
                return LiveAddonSection(
                    addon = enrichedAddon,
                    displayTitle = displayTitle,
                    state = AddonChannelLoadState.Loaded(parsedItems)
                )
            }

            val needsSource = entryObj.optBoolean("needs_provider_source", false)
            val serverMsg = entryObj.optString("message", "").trim()

            // If a non-empty source_url is configured locally, try it before reporting pending
            if (enrichedAddon.sourceUrl.isNotBlank()) {
                val fb = fetchFromSourceUrl(enrichedAddon, displayTitle, category)
                if (fb.isSuccess && fb.getOrNull()?.isNotEmpty() == true) {
                    return LiveAddonSection(
                        addon = enrichedAddon,
                        displayTitle = displayTitle,
                        state = AddonChannelLoadState.Loaded(fb.getOrNull()!!)
                    )
                }
            }

            if (needsSource || parsedItems.isEmpty()) {
                val hint = if (serverMsg.isNotBlank()) serverMsg else ""
                return LiveAddonSection(
                    addon = enrichedAddon,
                    displayTitle = displayTitle,
                    state = AddonChannelLoadState.PendingSource(hint)
                )
            }
        }

        // No entry returned from extractor; try source_url fallback if set, else PendingSource
        if (enrichedAddon.sourceUrl.isNotBlank()) {
            val fb = fetchFromSourceUrl(enrichedAddon, displayTitle, category)
            if (fb.isSuccess && fb.getOrNull()?.isNotEmpty() == true) {
                return LiveAddonSection(
                    addon = enrichedAddon,
                    displayTitle = displayTitle,
                    state = AddonChannelLoadState.Loaded(fb.getOrNull()!!)
                )
            }
        }

        return LiveAddonSection(
            addon = enrichedAddon,
            displayTitle = displayTitle,
            state = AddonChannelLoadState.PendingSource("")
        )
    }

    private fun callAddonExtractorPost(
        supabaseUrl: String,
        supabaseKey: String,
        section: String
    ): Result<Map<String, JSONObject>> {
        val baseUrl = cleanBaseUrl(supabaseUrl)
        if (baseUrl.isBlank()) {
            return Result.failure(Exception("عنوان Supabase غير مضبوط"))
        }
        val endpoint = "$baseUrl/functions/v1/addon-extractor"
        val payload = JSONObject().apply {
            put("section", section)
        }

        return try {
            val reqBuilder = Request.Builder()
                .url(endpoint)
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("Accept", "application/json")
                .header("Content-Type", "application/json; charset=utf-8")
            if (supabaseKey.isNotBlank()) {
                reqBuilder.header("apikey", supabaseKey)
                if (supabaseKey.startsWith("eyJ") && supabaseKey.count { it == '.' } == 2) {
                    reqBuilder.header("Authorization", "Bearer $supabaseKey")
                }
            }

            client.newCall(reqBuilder.build()).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return Result.failure(Exception("HTTP ${response.code}"))
                }
                val root = JSONObject(rawBody)
                val map = linkedMapOf<String, JSONObject>()

                val addonsObj = root.optJSONObject("addons")
                if (addonsObj != null) {
                    val keys = addonsObj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val item = addonsObj.optJSONObject(key) ?: continue
                        val slugKey = item.optString("slug", key).trim().lowercase().ifEmpty { key.trim().lowercase() }
                        map[slugKey] = item
                    }
                } else {
                    val addonsArr = root.optJSONArray("addons")
                    if (addonsArr != null) {
                        for (i in 0 until addonsArr.length()) {
                            val item = addonsArr.optJSONObject(i) ?: continue
                            val slugKey = item.optString("slug", item.optString("name", "addon_$i")).trim().lowercase()
                            if (slugKey.isNotEmpty()) map[slugKey] = item
                        }
                    }
                }
                Result.success(map)
            }
        } catch (e: Exception) {
            Log.e("AddonsRepository", "POST addon-extractor ($section) failed: ${e.message}", e)
            Result.failure(Exception("خطأ في الاتصال بدالة addon-extractor: ${e.message ?: "خطأ غير معروف"}"))
        }
    }

    private fun fetchFromSourceUrl(
        addon: SupabaseAddon,
        displayTitle: String,
        category: String
    ): Result<List<PlaylistItem>> {
        val targetUrl = addon.sourceUrl.trim()
        if (!targetUrl.startsWith("http://", true) && !targetUrl.startsWith("https://", true)) {
            return Result.failure(Exception("رابط source_url غير صالح لإضافة $displayTitle."))
        }
        return try {
            val reqBuilder = Request.Builder().url(targetUrl).get()
            addon.headersJson.forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank()) {
                    reqBuilder.header(k, v)
                }
            }
            client.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    return Result.failure(Exception("فشل تحميل مصدر $displayTitle (HTTP ${response.code})."))
                }
                val bytes = response.body?.bytes() ?: return Result.failure(Exception("محتوى مصدر $displayTitle فارغ."))
                val text = playlistRepository.decodeBytesToString(bytes)
                val items = parseAddonPayload(text, displayTitle, addon.headersJson, addon.id, category)
                Result.success(items)
            }
        } catch (e: Exception) {
            Result.failure(Exception("تعذر الاتصال بمصدر $displayTitle: ${e.message ?: "خطأ غير معروف"}"))
        }
    }

    private fun parseAddonPayload(
        rawText: String,
        displayTitle: String,
        headers: Map<String, String>,
        addonId: String,
        category: String
    ): List<PlaylistItem> {
        val trimmed = rawText.trim().removePrefix("\uFEFF")
        if (trimmed.isBlank()) return emptyList()

        if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
            val array = try {
                if (trimmed.startsWith("[")) JSONArray(trimmed)
                else {
                    val root = JSONObject(trimmed)
                    root.optJSONArray("channels")
                        ?: root.optJSONArray("items")
                        ?: root.optJSONArray("data")
                        ?: root.optJSONArray("streams")
                }
            } catch (_: Exception) {
                null
            }
            if (array != null) {
                val jsonItems = parseJsonChannelArray(array, displayTitle, headers, addonId, category)
                if (jsonItems.isNotEmpty()) return jsonItems
            }
        }

        val parsed = playlistRepository.parseM3U(trimmed, category)
        return parsed.map { item ->
            item.copy(
                id = deterministicNegativeId(addonId, category, item.url.ifBlank { item.title }),
                url = attachHeadersIfMissing(item.url, headers),
                category = category,
                groupName = displayTitle
            )
        }
    }

    private fun parseJsonChannelArray(
        array: JSONArray,
        displayTitle: String,
        defaultHeaders: Map<String, String>,
        addonId: String,
        category: String
    ): List<PlaylistItem> {
        val result = mutableListOf<PlaylistItem>()
        val seenKeys = linkedSetOf<String>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val url = obj.optString("stream_url")
                .ifBlank { obj.optString("url") }
                .ifBlank { obj.optString("link") }
                .trim()
            if (!isValidPlayableUrl(url)) continue
            val name = obj.optString("name")
                .ifBlank { obj.optString("title") }
                .trim()
                .ifBlank { "$displayTitle ${i + 1}" }
            val logo = obj.optString("logo_url")
                .ifBlank { obj.optString("logo") }
                .ifBlank { obj.optString("icon_url") }
                .ifBlank { obj.optString("icon") }
                .trim()
            val itemGroup = obj.optString("group_title")
                .ifBlank { obj.optString("group_name") }
                .ifBlank { obj.optString("group") }
                .trim()
                .ifBlank { displayTitle }
            val dedupKey = "${url.substringBefore('|').trimEnd('/').lowercase()}|${name.lowercase()}"
            if (!seenKeys.add(dedupKey)) continue
            val rowHeaders = parseHeadersMap(obj).ifEmpty { defaultHeaders }
            result.add(
                PlaylistItem(
                    id = deterministicNegativeId(addonId, category, "$url#$i"),
                    title = name,
                    url = attachHeadersIfMissing(url, rowHeaders),
                    logoUrl = logo,
                    category = category,
                    groupName = itemGroup
                )
            )
        }
        return result
    }

    private fun isValidPlayableUrl(raw: String): Boolean {
        val clean = raw.trim()
        return clean.startsWith("http://", true) ||
            clean.startsWith("https://", true) ||
            clean.startsWith("rtmp://", true) ||
            clean.startsWith("rtsp://", true) ||
            clean.startsWith("cs3://", true)
    }

    private fun attachHeadersIfMissing(url: String, headers: Map<String, String>): String {
        if (headers.isEmpty() || url.contains("|")) return url
        val pairs = headers.entries.mapNotNull { (k, v) ->
            val ck = k.trim()
            val cv = v.trim()
            if (ck.isEmpty() || cv.isEmpty()) null
            else "${URLEncoder.encode(ck, "UTF-8").replace("+", "%20")}=${URLEncoder.encode(cv, "UTF-8").replace("+", "%20")}"
        }
        return if (pairs.isNotEmpty()) "$url|${pairs.joinToString("&")}" else url
    }

    private fun parseHeadersMap(obj: JSONObject): Map<String, String> {
        val rawObj = obj.optJSONObject("headers_json")
            ?: obj.optJSONObject("headers")
            ?: run {
                val asStr = obj.optString("headers_json", "").ifBlank { obj.optString("headers", "") }.trim()
                if (asStr.startsWith("{")) {
                    try { JSONObject(asStr) } catch (_: Exception) { null }
                } else null
            }
            ?: return emptyMap()

        val map = linkedMapOf<String, String>()
        val keys = rawObj.keys()
        while (keys.hasNext()) {
            val k = keys.next().trim()
            val v = rawObj.optString(k, "").trim()
            if (k.isNotEmpty() && v.isNotEmpty() && !v.equals("null", true)) {
                map[k] = v
            }
        }
        return map
    }
}

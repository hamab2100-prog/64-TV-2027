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
import java.io.IOException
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
 * Loads approved addon metadata and published media metadata only.
 * Provider playback URLs stay in private storage and are resolved after a viewer selects an item.
 */
class AddonsRepository {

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
        val normalizedSection = section.trim().lowercase()
        val encodedFilter = URLEncoder.encode("($normalizedSection,mixed)", "UTF-8")
        val endpoint = "$baseUrl/rest/v1/addon_public_metadata" +
            "?select=id,slug,name,description,icon_url,target_section,group_title,source_type,is_approved,is_active,is_enabled_global,sort_order" +
            "&target_section=in.$encodedFilter&order=sort_order.asc"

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
                    com.example.util.AppDiagnostics.report(
                        eventType = "addon_catalog_fetch_failed",
                        severity = "error",
                        screen = "AddonsRepository",
                        message = "Approved add-on metadata request failed for $section with HTTP ${response.code}."
                    )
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
                    // Defense in depth: never render an addon unless the server marks it approved.
                    if (!obj.optBoolean("is_approved", false)) continue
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
                            // Private repository/source URLs and headers must never be exposed to the client.
                            sourceUrl = "",
                            headersJson = emptyMap(),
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
            Log.e("AddonsRepository", "Failed fetching approved addon metadata ($section): ${e.message}", e)
            com.example.util.AppDiagnostics.report(
                eventType = "addon_catalog_fetch_failed",
                severity = "error",
                screen = "AddonsRepository",
                message = "Approved add-on metadata fetch failed for $section: ${e.message.orEmpty()}",
                throwable = e
            )
            Result.failure(Exception("تعذر جلب بيانات الإضافات المعتمدة: ${e.message ?: "خطأ غير معروف"}"))
        }
    }

    /**
     * Calls POST `/functions/v1/addon-extractor` with `{"section": "<section>"}`,
     * matches the returned entries against the approved metadata list and produces
     * independent [LiveAddonSection] objects with Loaded/PendingSource/Error states.
     */
    private suspend fun fetchPublishedMediaSection(
        supabaseUrl: String,
        supabaseKey: String,
        section: String
    ): List<LiveAddonSection> {
        val endpoint = "${cleanBaseUrl(supabaseUrl)}/functions/v1/media-catalog-api?section=$section&limit=300"
        val request = Request.Builder().url(endpoint).get()
            .header("apikey", supabaseKey).header("Accept", "application/json").build()
        val response = client.newCall(request).execute()
        val root = response.use {
            val raw = it.body?.string().orEmpty()
            if (!it.isSuccessful) throw IOException("تعذر تحميل كتالوج $section (HTTP ${it.code}).")
            JSONObject(raw).also { json ->
                if (!json.optBoolean("ok")) throw IOException("كتالوج $section غير متاح حالياً.")
            }
        }
        val array = root.optJSONArray("items") ?: JSONArray()
        val category = categoryForSection(section)
        val items = buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val contentId = item.optString("id").trim()
                val title = item.optString("title").trim()
                if (!contentId.matches(Regex("[0-9a-fA-F-]{36}")) || title.isBlank()) continue
                add(PlaylistItem(
                    id = (contentId.hashCode() and 0x7fffffff).coerceAtLeast(1),
                    title = title,
                    url = "64tv://content/$contentId",
                    logoUrl = item.optString("poster_url").ifBlank { item.optString("backdrop_url") },
                    category = category,
                    groupName = if (section == "movies") "أفلام الإضافات المعتمدة" else "مسلسلات الإضافات المعتمدة"
                ))
            }
        }.distinctBy { it.url }
        val addon = SupabaseAddon(
            id = "64tv-approved-$section",
            slug = "64tv-approved-$section",
            name = if (section == "movies") "كتالوج الأفلام" else "كتالوج المسلسلات",
            description = "محتوى منشور من الإضافات المعتمدة",
            iconUrl = "",
            targetSection = section,
            groupTitle = if (section == "movies") "أفلام الإضافات المعتمدة" else "مسلسلات الإضافات المعتمدة",
            sourceType = "catalog",
            sourceUrl = "",
            headersJson = emptyMap(),
            isActive = true,
            isEnabledGlobal = true,
            sortOrder = 0
        )
        return listOf(LiveAddonSection(addon, addon.groupTitle, AddonChannelLoadState.Loaded(items)))
    }

    suspend fun fetchExtractedSections(
        supabaseUrl: String,
        supabaseKey: String,
        section: String,
        activeAddons: List<SupabaseAddon>
    ): List<LiveAddonSection> = withContext(Dispatchers.IO) {
        val normalizedSection = section.trim().lowercase()
        if (normalizedSection == "live_tv") {
            // Live TV is sourced only from the protected Supabase live catalog / local CS3 runtime.
            return@withContext emptyList()
        }
        if (normalizedSection == "movies" || normalizedSection == "series") {
            return@withContext try {
                fetchPublishedMediaSection(supabaseUrl, supabaseKey, normalizedSection)
            } catch (e: Exception) {
                Log.e("AddonsRepository", "Published media catalog failed ($normalizedSection): ${e.message}", e)
                val addon = SupabaseAddon(
                    id = "64tv-approved-$normalizedSection",
                    slug = "64tv-approved-$normalizedSection",
                    name = if (normalizedSection == "movies") "كتالوج الأفلام" else "كتالوج المسلسلات",
                    description = "", iconUrl = "", targetSection = normalizedSection,
                    groupTitle = "", sourceType = "catalog", sourceUrl = "", headersJson = emptyMap(),
                    isActive = true, isEnabledGlobal = true, sortOrder = 0
                )
                listOf(LiveAddonSection(addon, addon.name, AddonChannelLoadState.Error(e.message ?: "تعذر تحميل الكتالوج")))
            }
        }
        val category = categoryForSection(normalizedSection)
        val extractorMapResult = callAddonExtractorPost(supabaseUrl, supabaseKey, normalizedSection)

        if (extractorMapResult.isFailure) {
            val errMsg = extractorMapResult.exceptionOrNull()?.message ?: "تعذر الاتصال بدالة addon-extractor"
            // Fail closed: no client-side source URL fallback is allowed.
            return@withContext activeAddons
                .filter { it.isActive && it.isEnabledGlobal }
                .map { addon ->
                    LiveAddonSection(
                        addon = addon.copy(sourceUrl = "", headersJson = emptyMap()),
                        displayTitle = formatAddonDisplayTitle(addon),
                        state = AddonChannelLoadState.Error(errMsg)
                    )
                }
        }

        val extractedEntries = extractorMapResult.getOrNull().orEmpty()
        val resultSections = mutableListOf<LiveAddonSection>()
        val handledSlugs = mutableSetOf<String>()

        // Only render addons present in the approved+enabled metadata response.
        for (addon in activeAddons.filter { it.isActive && it.isEnabledGlobal }) {
            val slugKey = addon.slug.trim().lowercase()
            if (!handledSlugs.add(slugKey)) continue
            val entryObj = extractedEntries[slugKey]
            resultSections.add(
                buildSectionFromEntry(
                    addon.copy(sourceUrl = "", headersJson = emptyMap()),
                    entryObj,
                    category
                )
            )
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
        if (normalizedSection == "live_tv") {
            return@withContext LiveAddonSection(
                addon = addon.copy(sourceUrl = "", headersJson = emptyMap()),
                displayTitle = formatAddonDisplayTitle(addon),
                state = AddonChannelLoadState.PendingSource("تُدار القنوات عبر كتالوج البث المباشر المحمي.")
            )
        }
        if (normalizedSection == "movies" || normalizedSection == "series") {
            return@withContext try {
                fetchPublishedMediaSection(supabaseUrl, supabaseKey, normalizedSection).first()
            } catch (e: Exception) {
                LiveAddonSection(addon, formatAddonDisplayTitle(addon), AddonChannelLoadState.Error(e.message ?: "تعذر تحميل الكتالوج"))
            }
        }
        val category = categoryForSection(normalizedSection)
        val displayTitle = formatAddonDisplayTitle(addon)
        val slugKey = addon.slug.trim().lowercase()

        val extractorResult = callAddonExtractorPost(supabaseUrl, supabaseKey, normalizedSection)
        if (extractorResult.isSuccess) {
            val entryObj = extractorResult.getOrNull()?.get(slugKey)
            return@withContext buildSectionFromEntry(
                addon.copy(sourceUrl = "", headersJson = emptyMap()),
                entryObj,
                category
            )
        }

        val errMsg = extractorResult.exceptionOrNull()?.message ?: "تعذر إعادة تحميل $displayTitle"
        LiveAddonSection(
            addon = addon.copy(sourceUrl = "", headersJson = emptyMap()),
            displayTitle = displayTitle,
            state = AddonChannelLoadState.Error(errMsg)
        )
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

            if (needsSource || parsedItems.isEmpty()) {
                val hint = if (serverMsg.isNotBlank()) serverMsg else ""
                return LiveAddonSection(
                    addon = enrichedAddon,
                    displayTitle = displayTitle,
                    state = AddonChannelLoadState.PendingSource(hint)
                )
            }
        }

        // No approved server-side catalog entry means no content is rendered.
        return LiveAddonSection(
            addon = enrichedAddon.copy(sourceUrl = "", headersJson = emptyMap()),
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

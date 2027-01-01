package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class MediaCatalogSyncResult(
    val section: String,
    val addonsSeen: Int,
    val saved: Int,
    val sources: Int,
    val skipped: Int,
    val skippedDetails: List<String> = emptyList()
)

data class RuntimeMediaCatalogItem(
    val pluginId: String,
    val pluginName: String,
    val addonSourceUrl: String,
    val itemUrl: String,
    val pluginRef: String,
    val title: String,
    val contentType: String,
    val categoryName: String,
    val posterUrl: String,
    val year: Int?,
    val tvType: String,
    val isAnime: Boolean,
    val episodeCount: Int?
)

/** Admin-only importer; private playback URLs are written server-side and never returned. */
class SupabaseMediaCatalogRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()

    suspend fun resolveContent(
        item: PlaylistItem,
        accessToken: String,
        pluginHost: com.example.plugins.PluginHostController
    ): Result<Pair<PlaylistItem, com.sixtyfourtv.cloudstream.lab.LabStreamLink>> = withContext(Dispatchers.IO) {
        try {
            val contentId = item.url.removePrefix("64tv://content/").substringBefore('?')
            require(item.url.startsWith("64tv://content/") &&
                contentId.matches(Regex("[0-9a-fA-F-]{36}"))) { "مرجع المحتوى غير صالح." }
            require(accessToken.isNotBlank()) { "جلسة الحساب غير متاحة." }

            val issued = postPlayback(
                JSONObject().put("action", "issue_content").put("content_id", contentId),
                accessToken
            )
            val token = issued.optString("token").trim()
            if (token.isBlank()) throw IOException("تعذر إصدار تصريح تشغيل المحتوى.")

            val resolved = postPlayback(
                JSONObject().put("action", "resolve_content").put("token", token),
                accessToken
            )
            val servers = resolved.optJSONArray("servers") ?: org.json.JSONArray()
            var selected: com.sixtyfourtv.cloudstream.lab.LabStreamLink? = null

            for (i in 0 until minOf(servers.length(), 8)) {
                val server = servers.optJSONObject(i) ?: continue
                val stream = server.optString("url").trim()
                val streamKind = server.optString("type").trim().lowercase()

                if (streamKind == "plugin_ref") {
                    val ref = com.example.plugins.PluginHostController.decodeRef(stream) ?: continue
                    val playback = pluginHost.resolvePlayableLinks(
                        pluginId = ref.pluginId,
                        targetUrl = ref.targetUrl,
                        isEpisodeData = ref.isEpisodeData
                    ).getOrNull() ?: continue
                    val playbackUrl = playback.primaryUrl.ifBlank { playback.combinedStreamUrl.substringBefore('|') }.trim()
                    if (playbackUrl.isBlank()) continue
                    val format = when {
                        playback.isM3u8 -> com.sixtyfourtv.cloudstream.lab.StreamFormat.HLS
                        playback.isDash -> com.sixtyfourtv.cloudstream.lab.StreamFormat.DASH
                        else -> com.sixtyfourtv.cloudstream.lab.StreamFormat.VIDEO
                    }
                    selected = com.sixtyfourtv.cloudstream.lab.LabStreamLink(
                        id = playback.pluginId + ":" + playbackUrl.hashCode(),
                        label = playback.title.ifBlank { item.title },
                        source = playback.pluginId,
                        url = playbackUrl,
                        quality = 0,
                        qualityLabel = "Auto",
                        format = format,
                        referer = playback.headers.entries.firstOrNull { it.key.equals("Referer", true) }?.value.orEmpty(),
                        headers = playback.headers
                    )
                    break
                }

                if (!stream.startsWith("http://", true) && !stream.startsWith("https://", true)) continue
                val headers = linkedMapOf<String, String>()
                val headerObject = server.optJSONObject("headers")
                if (headerObject != null) {
                    val keys = headerObject.keys()
                    while (keys.hasNext()) {
                        val name = keys.next()
                        val value = headerObject.optString(name).trim()
                        if (name.isNotBlank() && value.isNotBlank()) headers[name] = value
                    }
                }
                val format = when {
                    streamKind.contains("hls") || stream.substringBefore('?').endsWith(".m3u8", true) ->
                        com.sixtyfourtv.cloudstream.lab.StreamFormat.HLS
                    streamKind.contains("dash") || stream.substringBefore('?').endsWith(".mpd", true) ->
                        com.sixtyfourtv.cloudstream.lab.StreamFormat.DASH
                    else -> com.sixtyfourtv.cloudstream.lab.StreamFormat.VIDEO
                }
                selected = com.sixtyfourtv.cloudstream.lab.LabStreamLink(
                    id = "supabase:$contentId:$i",
                    label = item.title,
                    source = "Supabase",
                    url = stream,
                    quality = 0,
                    qualityLabel = "Auto",
                    format = format,
                    referer = headers.entries.firstOrNull { it.key.equals("Referer", true) }?.value.orEmpty(),
                    headers = headers
                )
                break
            }

            val streamLink = selected ?: throw IOException("لا توجد مصادر تشغيل صالحة لهذا العمل.")
            Result.success(item.copy(url = streamLink.url) to streamLink)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun postPlayback(payload: JSONObject, accessToken: String): JSONObject {
        val request = Request.Builder()
            .url("${SupabaseAdminAuthRepository.PROJECT_URL.trimEnd('/')}/functions/v1/playback-api")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("apikey", SupabaseAdminAuthRepository.PUBLISHABLE_KEY)
            .header("Authorization", "Bearer $accessToken")
            .header("Content-Type", "application/json")
            .build()
        return client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException("تعذر تجهيز تشغيل المحتوى (HTTP ${response.code}).")
            JSONObject(body).also {
                if (!it.optBoolean("ok")) throw IOException("تعذر تجهيز تشغيل المحتوى.")
            }
        }
    }

    suspend fun syncRuntimeCatalog(
        section: String,
        items: List<RuntimeMediaCatalogItem>,
        accessToken: String
    ): Result<MediaCatalogSyncResult> = withContext(Dispatchers.IO) {
        try {
            val normalized = section.trim().lowercase()
            require(normalized == "movies" || normalized == "series") { "قسم محتوى غير صالح." }
            require(accessToken.isNotBlank()) { "جلسة المدير غير متاحة." }
            if (items.isEmpty()) return@withContext Result.success(
                MediaCatalogSyncResult(normalized, 0, 0, 0, 0)
            )
            var saved = 0
            var sources = 0
            var skipped = 0
            val skippedDetails = mutableListOf<String>()
            for (batch in items.chunked(500)) {
                val array = org.json.JSONArray()
                batch.forEach { item ->
                    array.put(JSONObject()
                        .put("plugin_id", item.pluginId)
                        .put("plugin_name", item.pluginName)
                        .put("addon_source_url", item.addonSourceUrl)
                        .put("item_url", item.itemUrl)
                        .put("plugin_ref", item.pluginRef)
                        .put("title", item.title)
                        .put("content_type", item.contentType)
                        .put("category_name", item.categoryName)
                        .put("poster_url", item.posterUrl)
                        .put("year", item.year)
                        .put("tv_type", item.tvType)
                        .put("is_anime", item.isAnime)
                        .put("episode_count", item.episodeCount))
                }
                val payload = JSONObject().put("section", normalized).put("items", array)
                val request = Request.Builder()
                    .url("${SupabaseAdminAuthRepository.PROJECT_URL.trimEnd('/')}/functions/v1/media-catalog-runtime-sync")
                    .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .header("apikey", SupabaseAdminAuthRepository.PUBLISHABLE_KEY)
                    .header("Authorization", "Bearer $accessToken")
                    .header("Content-Type", "application/json")
                    .build()
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    val root = try { JSONObject(body) } catch (_: Exception) {
                        throw IOException("استجابة مزامنة إضافات CS3 غير صالحة.")
                    }
                    if (!response.isSuccessful || !root.optBoolean("ok")) {
                        val reason = root.optString("error")
                        throw IOException(when (reason) {
                            "admin_required" -> "حسابك لا يملك صلاحية مزامنة محتوى CS3."
                            "invalid_session" -> "انتهت جلسة المدير. أعد تسجيل الدخول."
                            "no_valid_cs3_items" -> "لم يتم العثور على عناصر CS3 صالحة للمزامنة."
                            "rate_limit_exceeded" -> "طلبات مزامنة كثيرة. حاول لاحقاً."
                            else -> "فشلت مزامنة محتوى CS3 (HTTP ${response.code})."
                        })
                    }
                    val result = root.optJSONObject("result") ?: JSONObject()
                    saved += result.optInt("saved")
                    sources += result.optInt("sources")
                    skipped += result.optInt("skipped")
                    val details = result.optJSONArray("skipped_items") ?: org.json.JSONArray()
                    for (i in 0 until details.length()) {
                        val detail = details.optJSONObject(i) ?: continue
                        val addon = detail.optString("addon").ifBlank { "إضافة غير معروفة" }
                        val title = detail.optString("title").ifBlank { "عنصر بلا عنوان" }
                        val reason = detail.optString("reason").ifBlank { "سبب غير محدد" }
                        if (skippedDetails.size < 200) skippedDetails += "$addon — $title: $reason"
                    }
                }
            }
            Result.success(MediaCatalogSyncResult(
                section = normalized,
                addonsSeen = items.map { it.pluginId }.distinct().size,
                saved = saved,
                sources = sources,
                skipped = skipped,
                skippedDetails = skippedDetails
            ))
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    suspend fun syncApprovedCatalog(section: String, accessToken: String): Result<MediaCatalogSyncResult> =
        withContext(Dispatchers.IO) {
            try {
                val normalized = section.trim().lowercase()
                require(normalized == "movies" || normalized == "series") { "قسم محتوى غير صالح." }
                require(accessToken.isNotBlank()) { "جلسة المدير غير متاحة." }
                val payload = JSONObject().put("section", normalized)
                val request = Request.Builder()
                    .url("${SupabaseAdminAuthRepository.PROJECT_URL.trimEnd('/')}/functions/v1/media-catalog-sync")
                    .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .header("apikey", SupabaseAdminAuthRepository.PUBLISHABLE_KEY)
                    .header("Authorization", "Bearer $accessToken")
                    .header("Content-Type", "application/json")
                    .build()
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    val root = try { JSONObject(body) } catch (_: Exception) {
                        throw IOException("استجابة مزامنة الكتالوج غير صالحة.")
                    }
                    if (!response.isSuccessful || !root.optBoolean("ok")) {
                        val reason = root.optString("error")
                        throw IOException(when (reason) {
                            "admin_required" -> "حسابك لا يملك صلاحية مزامنة الكتالوج."
                            "invalid_session" -> "انتهت جلسة المدير. أعد تسجيل الدخول."
                            "rate_limit_exceeded" -> "طلبات مزامنة كثيرة. حاول لاحقاً."
                            else -> "فشلت مزامنة كتالوج $normalized (HTTP ${response.code})."
                        })
                    }
                    Result.success(MediaCatalogSyncResult(
                        section = normalized,
                        addonsSeen = root.optInt("addons_seen"),
                        saved = root.optInt("saved"),
                        sources = root.optInt("sources"),
                        skipped = root.optInt("skipped"),
                        skippedDetails = buildList {
                            val details = root.optJSONArray("skipped_items") ?: org.json.JSONArray()
                            for (i in 0 until details.length()) {
                                val detail = details.optJSONObject(i) ?: continue
                                val addon = detail.optString("addon").ifBlank { "إضافة غير معروفة" }
                                val title = detail.optString("title").ifBlank { "عنصر بلا عنوان" }
                                val reason = detail.optString("reason").ifBlank { "سبب غير محدد" }
                                if (size < 200) add("$addon — $title: $reason")
                            }
                        }
                    ))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}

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
    val skipped: Int
)

data class RuntimeMediaCatalogItem(
    val pluginId: String,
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
    ): Result<PlaylistItem> = withContext(Dispatchers.IO) {
        try {
            val contentId = item.url.removePrefix("64tv://content/").substringBefore('?')
            require(item.url.startsWith("64tv://content/") &&
                contentId.matches(Regex("[0-9a-fA-F-]{36}"))) { "مرجع المحتوى غير صالح." }
            require(accessToken.isNotBlank()) { "جلسة الحساب غير متاحة." }
            val issued = postPlayback(JSONObject().put("action", "issue_content").put("content_id", contentId), accessToken)
            val token = issued.optString("token").trim()
            if (token.isBlank()) throw IOException("تعذر إصدار تصريح تشغيل المحتوى.")
            val resolved = postPlayback(JSONObject().put("action", "resolve_content").put("token", token), accessToken)
            val servers = resolved.optJSONArray("servers") ?: org.json.JSONArray()
            val candidates = mutableListOf<String>()
            for (i in 0 until minOf(servers.length(), 8)) {
                val server = servers.optJSONObject(i) ?: continue
                val stream = server.optString("url").trim()
                val streamKind = server.optString("type").trim().lowercase()
                if (streamKind == "plugin_ref") {
                    val ref = com.example.plugins.PluginHostController.decodeRef(stream) ?: continue
                    val pluginPlayback = pluginHost.resolvePlayableLinks(
                        pluginId = ref.pluginId,
                        targetUrl = ref.targetUrl,
                        isEpisodeData = ref.isEpisodeData
                    ).getOrNull() ?: continue
                    if (pluginPlayback.combinedStreamUrl.isNotBlank()) candidates.add(pluginPlayback.combinedStreamUrl)
                    continue
                }
                if (!stream.startsWith("https://", true)) continue
                val candidate = StringBuilder(stream)
                val headers = server.optJSONObject("headers")
                if (headers != null) {
                    val keys = headers.keys()
                    while (keys.hasNext()) {
                        val name = keys.next()
                        val value = headers.optString(name).trim()
                        if (name.isNotBlank() && value.isNotBlank()) candidate.append('|')
                            .append(java.net.URLEncoder.encode(name, "UTF-8"))
                            .append('=').append(java.net.URLEncoder.encode(value, "UTF-8"))
                    }
                }
                candidates.add(candidate.toString())
            }
            if (candidates.isEmpty()) throw IOException("لا توجد مصادر تشغيل متاحة لهذا العمل.")
            Result.success(item.copy(url = candidates.joinToString("|")))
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
            for (batch in items.chunked(500)) {
                val array = org.json.JSONArray()
                batch.forEach { item ->
                    array.put(JSONObject()
                        .put("plugin_id", item.pluginId)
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
                }
            }
            Result.success(MediaCatalogSyncResult(
                section = normalized,
                addonsSeen = items.map { it.pluginId }.distinct().size,
                saved = saved,
                sources = sources,
                skipped = skipped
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
                        skipped = root.optInt("skipped")
                    ))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}

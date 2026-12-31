package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import com.example.plugins.PluginHostController

data class SupabaseLiveCatalog(
    val channels: List<PlaylistItem>,
    val groups: List<String>
)

data class AdminManagedLiveChannel(
    val id: String,
    val title: String,
    val categoryName: String,
    val isActive: Boolean,
    val isPublished: Boolean
)

data class LiveCatalogIngestItem(
    val pluginId: String,
    val itemUrl: String,
    val title: String,
    val addonSourceUrl: String,
    val categoryName: String,
    val logoUrl: String = ""
)

data class SupabasePlaybackServer(
    val id: String,
    val name: String,
    val quality: String,
    val priority: Int
)

/**
 * The Supabase catalog is the source of truth for Live TV.
 * The public catalog contains no source URLs. A selected channel is resolved
 * through a short-lived opaque token; CS3 references are then executed locally.
 */
class SupabaseLiveCatalogRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()

    private val baseUrl = SupabaseAdminAuthRepository.PROJECT_URL.trimEnd('/')
    private val apiKey = SupabaseAdminAuthRepository.PUBLISHABLE_KEY


    suspend fun fetchAdminChannels(accessToken: String): Result<List<AdminManagedLiveChannel>> = withContext(Dispatchers.IO) {
        try {
            require(accessToken.isNotBlank()) { "جلسة المدير غير متاحة." }
            val payload = JSONObject().put("action", "live_channels.list").put("payload", JSONObject())
            val request = Request.Builder()
                .url("$baseUrl/functions/v1/admin-api")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("apikey", apiKey)
                .header("Authorization", "Bearer $accessToken")
                .header("Content-Type", "application/json")
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IOException("تعذر تحميل إدارة القنوات (HTTP ${response.code}).")
                val root = JSONObject(body)
                if (!root.optBoolean("ok")) throw IOException("رفض Supabase تحميل قائمة القنوات.")
                val array = root.optJSONArray("data") ?: org.json.JSONArray()
                val channels = ArrayList<AdminManagedLiveChannel>(array.length())
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val id = item.optString("id").trim()
                    val title = item.optString("title").trim()
                    if (id.isBlank() || title.isBlank()) continue
                    channels.add(AdminManagedLiveChannel(
                        id = id,
                        title = title,
                        categoryName = item.optString("category_name").ifBlank { "قنوات أخرى" },
                        isActive = item.optBoolean("is_active", true),
                        isPublished = item.optBoolean("is_published", true)
                    ))
                }
                Result.success(channels)
            }
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    suspend fun setAdminChannelVisibility(
        channelId: String,
        visible: Boolean,
        accessToken: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            require(accessToken.isNotBlank()) { "جلسة المدير غير متاحة." }
            require(channelId.matches(Regex("[0-9a-fA-F-]{36}"))) { "مرجع القناة غير صالح." }
            val payload = JSONObject()
                .put("action", "live_channels.set_status")
                .put("payload", JSONObject()
                    .put("channel_id", channelId)
                    .put("is_active", visible)
                    .put("is_published", visible))
            val request = Request.Builder()
                .url("$baseUrl/functions/v1/admin-api")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("apikey", apiKey)
                .header("Authorization", "Bearer $accessToken")
                .header("Content-Type", "application/json")
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IOException("تعذر حفظ ظهور القناة في Supabase (HTTP ${response.code}).")
                val root = JSONObject(body)
                if (!root.optBoolean("ok")) throw IOException("رفض Supabase تحديث حالة القناة.")
                Result.success(Unit)
            }
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    suspend fun fetchCatalog(): Result<SupabaseLiveCatalog> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("$baseUrl/functions/v1/catalog-api?limit=300")
                .get()
                .header("apikey", apiKey)
                .header("Accept", "application/json")
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IOException("تعذر تحميل كتالوج القنوات من Supabase (HTTP ${response.code}).")
                }
                val root = JSONObject(body)
                if (!root.optBoolean("ok")) throw IOException("كتالوج القنوات غير متاح حالياً.")
                val array = root.optJSONArray("channels") ?: org.json.JSONArray()
                val channels = ArrayList<PlaylistItem>(array.length())
                val groups = linkedSetOf<String>()
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val channelId = item.optString("id").trim()
                    val title = item.optString("title").trim()
                    if (channelId.isBlank() || title.isBlank()) continue
                    val group = item.optString("category_name").trim().ifBlank { "قنوات أخرى" }
                    groups.add(group)
                    val stableId = (channelId.hashCode() and 0x7fffffff).coerceAtLeast(1)
                    channels.add(
                        PlaylistItem(
                            id = stableId,
                            title = title,
                            url = "64tv://channel/$channelId",
                            logoUrl = item.optString("logo_url").trim(),
                            category = "LIVE",
                            groupName = group
                        )
                    )
                }
                Result.success(SupabaseLiveCatalog(channels, groups.toList()))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun ingestLiveCatalog(
        items: List<LiveCatalogIngestItem>,
        accessToken: String
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        try {
            require(accessToken.isNotBlank()) { "جلسة المدير غير متاحة." }
            if (items.isEmpty()) throw IOException("لا توجد قنوات مستخرجة جاهزة للمزامنة.")
            var saved = 0
            var skipped = 0
            var uniqueChannels = 0
            for (batch in items.chunked(300)) {
                val array = org.json.JSONArray()
                batch.forEach { item ->
                    array.put(JSONObject()
                        .put("plugin_id", item.pluginId)
                        .put("item_url", item.itemUrl)
                        .put("title", item.title)
                        .put("addon_source_url", item.addonSourceUrl)
                        .put("category_name", item.categoryName)
                        .put("logo_url", item.logoUrl))
                }
                val payload = JSONObject().put("items", array)
                val request = Request.Builder()
                    .url("$baseUrl/functions/v1/live-catalog-ingest")
                    .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .header("apikey", apiKey)
                    .header("Authorization", "Bearer $accessToken")
                    .header("Content-Type", "application/json")
                    .build()
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        throw IOException("فشلت مزامنة القنوات إلى Supabase (HTTP ${response.code}).")
                    }
                    val root = JSONObject(body)
                    if (!root.optBoolean("ok")) throw IOException("رفض Supabase استيراد القنوات.")
                    val result = root.optJSONObject("result") ?: JSONObject()
                    saved += result.optInt("saved_sources")
                    skipped += result.optInt("skipped_items")
                    uniqueChannels += result.optInt("unique_channels")
                }
            }
            Result.success(JSONObject()
                .put("saved_sources", saved)
                .put("skipped_items", skipped)
                .put("unique_channels", uniqueChannels))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun resolveChannel(
        channel: PlaylistItem,
        pluginHost: PluginHostController,
        accessToken: String
    ): Result<PlaylistItem> = withContext(Dispatchers.IO) {
        try {
            val channelId = channel.url.removePrefix("64tv://channel/").substringBefore('?')
            if (!channel.url.startsWith("64tv://channel/") ||
                !channelId.matches(Regex("[0-9a-fA-F-]{36}"))
            ) throw IOException("مرجع القناة غير صالح.")

            require(accessToken.isNotBlank()) { "جلسة الحساب غير متاحة." }
            val response = postPlayback(JSONObject()
                .put("action", "resolve_all")
                .put("channel_id", channelId), accessToken)
            val servers = response.optJSONArray("servers") ?: org.json.JSONArray()
            if (servers.length() == 0) throw IOException("لا توجد سيرفرات معتمدة لهذه القناة.")

            val candidates = mutableListOf<String>()
            for (index in 0 until minOf(servers.length(), 8)) {
                val server = servers.optJSONObject(index) ?: continue
                val streamUrl = server.optString("url").trim()
                val streamKind = server.optString("type").trim().lowercase()
                if (streamKind == "plugin_ref") {
                    val ref = PluginHostController.decodeRef(streamUrl) ?: continue
                    val pluginPlayback = pluginHost.resolvePlayableLinks(
                        pluginId = ref.pluginId,
                        targetUrl = ref.targetUrl,
                        isEpisodeData = ref.isEpisodeData
                    ).getOrNull() ?: continue
                    if (pluginPlayback.combinedStreamUrl.isNotBlank()) {
                        candidates.add(pluginPlayback.combinedStreamUrl)
                    }
                    continue
                }
                if (!streamUrl.startsWith("https://", true)) continue

                val candidate = StringBuilder(streamUrl)
                val headers = server.optJSONObject("headers")
                if (headers != null) {
                    val keys = headers.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val value = headers.optString(key).trim()
                        if (key.isNotBlank() && value.isNotBlank()) {
                            candidate.append('|')
                                .append(encode(key))
                                .append('=')
                                .append(encode(value))
                        }
                    }
                }
                candidates.add(candidate.toString())
            }

            if (candidates.isEmpty()) throw IOException("تعذر تجهيز أي سيرفر صالح لهذه القناة.")
            Result.success(channel.copy(url = candidates.joinToString("|")))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun postPlayback(payload: JSONObject, accessToken: String): JSONObject {
        val request = Request.Builder()
            .url("$baseUrl/functions/v1/playback-api")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("apikey", apiKey)
            .header("Authorization", "Bearer $accessToken")
            .header("Content-Type", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val safe = try { JSONObject(body).optString("error") } catch (_: Exception) { "" }
                throw IOException(
                    when (safe) {
                        "playback_unavailable", "servers_unavailable" -> "القناة لا تحتوي حالياً على سيرفر متاح."
                        "playback_token_expired" -> "انتهت صلاحية رابط التشغيل، أعد المحاولة."
                        "rate_limit_exceeded" -> "طلبات تشغيل كثيرة. انتظر قليلاً ثم أعد المحاولة."
                        else -> "تعذر الاتصال بخدمة تشغيل القنوات (HTTP ${response.code})."
                    }
                )
            }
            return JSONObject(body).also {
                if (!it.optBoolean("ok")) throw IOException("رفضت خدمة تشغيل القنوات الطلب.")
            }
        }
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}

package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class SubscriberAccount(
    val userId: String,
    val username: String,
    val plan: String,
    val status: String,
    val startsAt: String,
    val expiresAt: String?,
    val createdAt: String,
    val lastLoginAt: String?
)

data class SubscriberCatalogItem(
    val id: String,
    val title: String,
    val type: String,
    val subtitle: String = "",
    val imageUrl: String = ""
)

data class SubscriberCatalog(
    val liveChannels: List<SubscriberCatalogItem>,
    val mediaItems: List<SubscriberCatalogItem>
)

data class SubscriberAccountContent(
    val account: SubscriberAccount,
    val liveChannelIds: Set<String>,
    val mediaContentIds: Set<String>
)

class SubscriberAdminRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val baseUrl = SupabaseAdminAuthRepository.PROJECT_URL.trimEnd('/')
    private val apiKey = SupabaseAdminAuthRepository.PUBLISHABLE_KEY
    private val endpoint = "$baseUrl/functions/v1/subscriber-admin-api"

    suspend fun loadCatalog(accessToken: String): SubscriberCatalog {
        val root = request("catalog", JSONObject(), accessToken)
        return SubscriberCatalog(
            liveChannels = parseItems(root.optJSONArray("live_channels"), "live_tv"),
            mediaItems = parseItems(root.optJSONArray("media_items"), "")
        )
    }

    suspend fun loadAccounts(accessToken: String): List<SubscriberAccount> {
        val root = request("accounts.list", JSONObject(), accessToken)
        val array = root.optJSONArray("accounts") ?: JSONArray()
        return (0 until array.length()).mapNotNull { array.optJSONObject(it)?.let(::parseAccount) }
    }

    suspend fun loadAccountContent(accessToken: String, userId: String): SubscriberAccountContent {
        val root = request("accounts.get", JSONObject().put("user_id", userId), accessToken)
        val account = root.optJSONObject("account")?.let(::parseAccount)
            ?: throw IOException("تعذر قراءة بيانات الحساب.")
        return SubscriberAccountContent(
            account = account,
            liveChannelIds = readIds(root.optJSONArray("live_channel_ids")),
            mediaContentIds = readIds(root.optJSONArray("media_content_ids"))
        )
    }

    suspend fun createAccount(
        accessToken: String,
        username: String,
        password: String,
        plan: String,
        liveIds: Set<String>,
        mediaIds: Set<String>
    ): SubscriberAccount {
        val payload = JSONObject()
            .put("username", username.trim().lowercase())
            .put("password", password)
            .put("subscription_plan", plan)
            .put("live_channel_ids", toJsonArray(liveIds))
            .put("media_content_ids", toJsonArray(mediaIds))
        val root = request("accounts.create", payload, accessToken)
        return root.optJSONObject("account")?.let(::parseAccount)
            ?: throw IOException("لم يُرجع الخادم الحساب المنشأ.")
    }

    suspend fun updateAccount(
        accessToken: String,
        userId: String,
        plan: String,
        status: String
    ): SubscriberAccount {
        val root = request(
            "accounts.update",
            JSONObject().put("user_id", userId)
                .put("subscription_plan", plan)
                .put("status", status),
            accessToken
        )
        return root.optJSONObject("account")?.let(::parseAccount)
            ?: throw IOException("تعذر تحديث الحساب.")
    }

    suspend fun setContent(
        accessToken: String,
        userId: String,
        liveIds: Set<String>,
        mediaIds: Set<String>
    ) {
        request(
            "accounts.set_content",
            JSONObject().put("user_id", userId)
                .put("live_channel_ids", toJsonArray(liveIds))
                .put("media_content_ids", toJsonArray(mediaIds)),
            accessToken
        )
    }

    suspend fun deleteAccount(accessToken: String, userId: String) {
        request(
            "accounts.delete",
            JSONObject().put("user_id", userId),
            accessToken
        )
    }

    suspend fun resetPassword(accessToken: String, userId: String, password: String) {
        request(
            "accounts.reset_password",
            JSONObject().put("user_id", userId).put("password", password),
            accessToken
        )
    }

    private suspend fun request(action: String, payload: JSONObject, accessToken: String): JSONObject =
        withContext(Dispatchers.IO) {
            if (accessToken.isBlank()) throw IOException("جلسة المدير غير متاحة. أعد تسجيل الدخول.")
            val body = JSONObject().put("action", action).put("payload", payload)
            val request = Request.Builder()
                .url(endpoint)
                .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("apikey", apiKey)
                .header("Authorization", "Bearer $accessToken")
                .header("Content-Type", "application/json")
                .build()
            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val root = try { JSONObject(raw) } catch (_: Exception) {
                    throw IOException("استجابة إدارة الاشتراكات غير صالحة.")
                }
                if (!response.isSuccessful || !root.optBoolean("ok")) {
                    val message = when (root.optString("error")) {
                        "username_already_exists" -> "اسم المستخدم مستخدم بالفعل."
                        "invalid_username" -> "اسم المستخدم يجب أن يكون 3 إلى 32 حرفاً إنجليزياً أو رقماً أو . _ -."
                        "invalid_password" -> "كلمة المرور يجب ألا تقل عن 8 أحرف."
                        "invalid_subscription_plan" -> "مدة الاشتراك غير صالحة."
                        "invalid_content_selection" -> "بعض عناصر المحتوى لم تعد متاحة. حدّث القائمة ثم حاول مجدداً."
                        "content_catalog_unavailable" -> "تعذر تحميل كتالوج المحتوى من Supabase."
                        "admin_required" -> "هذه العملية متاحة للمدير فقط."
                        "invalid_session" -> "انتهت جلسة المدير. أعد تسجيل الدخول."
                        "rate_limit_exceeded" -> "طلبات كثيرة. انتظر قليلاً ثم أعد المحاولة."
                        "account_not_found" -> "الحساب المطلوب غير موجود."
                        "accounts_unavailable" -> "تعذر تحميل قائمة الاشتراكات من قاعدة البيانات."
                        "account_content_unavailable" -> "تعذر تحميل صلاحيات المحتوى لهذا الحساب."
                        "account_delete_failed" -> "تعذر حذف حساب المشترك من النظام."
                        else -> "تعذر تنفيذ العملية (HTTP ${response.code})."
                    }
                    throw IOException(message)
                }
                root
            }
        }

    private fun parseAccount(row: JSONObject) = SubscriberAccount(
        userId = row.optString("user_id"),
        username = row.optString("username"),
        plan = row.optString("subscription_plan"),
        status = row.optString("status"),
        startsAt = row.optString("starts_at"),
        expiresAt = row.optString("expires_at").takeIf { it.isNotBlank() && it != "null" },
        createdAt = row.optString("created_at"),
        lastLoginAt = row.optString("last_login_at").takeIf { it.isNotBlank() && it != "null" }
    )

    private fun parseItems(array: JSONArray?, fallbackType: String): List<SubscriberCatalogItem> {
        val source = array ?: JSONArray()
        return (0 until source.length()).mapNotNull { index ->
            val item = source.optJSONObject(index) ?: return@mapNotNull null
            val id = item.optString("id").trim()
            val title = item.optString("title").trim()
            if (id.isBlank() || title.isBlank()) return@mapNotNull null
            val type = item.optString("content_type").ifBlank { fallbackType }
            val subtitle = when {
                type == "movie" -> item.optString("year")
                type == "series" -> item.optString("year")
                else -> ""
            }
            SubscriberCatalogItem(
                id = id,
                title = title,
                type = type,
                subtitle = subtitle,
                imageUrl = item.optString("poster_url").ifBlank { item.optString("logo_url") }
            )
        }
    }

    private fun readIds(array: JSONArray?): Set<String> {
        val source = array ?: JSONArray()
        return (0 until source.length()).mapNotNull { source.optString(it).takeIf(String::isNotBlank) }.toSet()
    }

    private fun toJsonArray(values: Set<String>) = JSONArray().apply {
        values.forEach { put(it) }
    }
}

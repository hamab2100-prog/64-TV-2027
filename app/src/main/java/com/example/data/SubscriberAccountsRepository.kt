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
    val subscriptionPlan: String,
    val status: String,
    val startsAt: String?,
    val expiresAt: String?,
    val lastLoginAt: String?
)

class SubscriberAccountsRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun listAccounts(adminToken: String): List<SubscriberAccount> = withContext(Dispatchers.IO) {
        val response = call("accounts.list", JSONObject(), adminToken)
        val array = response.optJSONArray("accounts") ?: JSONArray()
        (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.toAccount()
        }
    }

    suspend fun createAccount(
        username: String,
        password: String,
        plan: String,
        adminToken: String
    ): SubscriberAccount = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("username", username.trim().lowercase())
            .put("password", password)
            .put("subscription_plan", plan)
            .put("live_channel_ids", JSONArray())
        call("accounts.create", payload, adminToken)
            .optJSONObject("account")?.toAccount()
            ?: throw IOException("لم يُرجع الخادم بيانات الاشتراك الجديد.")
    }

    suspend fun updateAccount(
        userId: String,
        plan: String,
        status: String,
        adminToken: String
    ): SubscriberAccount = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("user_id", userId)
            .put("subscription_plan", plan)
            .put("status", status)
        call("accounts.update", payload, adminToken)
            .optJSONObject("account")?.toAccount()
            ?: throw IOException("لم يُرجع الخادم بيانات الاشتراك بعد التعديل.")
    }

    private fun call(action: String, payload: JSONObject, token: String): JSONObject {
        require(token.isNotBlank()) { "جلسة المدير غير متاحة. أعد تسجيل الدخول." }
        val body = JSONObject()
            .put("action", action)
            .put("payload", payload)
            .toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url("${com.example.data.SupabaseAdminAuthRepository.PROJECT_URL}/functions/v1/subscriber-admin-api")
            .post(body)
            .header("apikey", SupabaseAdminAuthRepository.PUBLISHABLE_KEY)
            .header("Authorization", "Bearer $token")
            .header("Content-Type", "application/json")
            .build()
        return client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            val json = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
            if (!response.isSuccessful || !json.optBoolean("ok", false)) {
                val message = when (json.optString("error")) {
                    "username_already_exists" -> "اسم المستخدم مستخدم بالفعل."
                    "invalid_username" -> "اسم المستخدم يجب أن يكون من 3 إلى 32 حرفاً إنجليزياً أو رقماً."
                    "invalid_password" -> "كلمة المرور يجب ألا تقل عن 8 أحرف."
                    "invalid_subscription_plan" -> "مدة الاشتراك غير صالحة."
                    "admin_required" -> "الحساب الحالي لا يملك صلاحية إدارة المشتركين."
                    "invalid_session", "admin_session_required" -> "انتهت جلسة المدير. أعد تسجيل الدخول."
                    "rate_limit_exceeded" -> "طلبات كثيرة. انتظر قليلاً ثم أعد المحاولة."
                    else -> "تعذرت إدارة حسابات المشتركين (HTTP ${response.code})."
                }
                throw IOException(message)
            }
            json
        }
    }

    private fun JSONObject.toAccount() = SubscriberAccount(
        userId = optString("user_id"),
        username = optString("username"),
        subscriptionPlan = optString("subscription_plan"),
        status = optString("status"),
        startsAt = optString("starts_at").takeIf { it.isNotBlank() && it != "null" },
        expiresAt = optString("expires_at").takeIf { it.isNotBlank() && it != "null" },
        lastLoginAt = optString("last_login_at").takeIf { it.isNotBlank() && it != "null" }
    )
}

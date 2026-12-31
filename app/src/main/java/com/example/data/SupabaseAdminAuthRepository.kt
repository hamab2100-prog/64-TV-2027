package com.example.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Authenticates administrators with Supabase Auth and verifies their role
 * through the protected admin-api Edge Function. Only publishable project
 * configuration is embedded in the client; the service-role key never leaves
 * the Edge Function environment.
 */
class SupabaseAdminAuthRepository(context: Context) {
    companion object {
        const val PROJECT_URL = "https://xsgvvzdryvtbwxwyepdt.supabase.co"
        const val PUBLISHABLE_KEY = "sb_publishable_QIqaAz31wJrMljHn4Y72-Q_FiToLkIQ"
        private const val PREFS_NAME = "64tv_admin_auth_secure"
        private const val ACCESS_TOKEN = "access_token"
        private const val REFRESH_TOKEN = "refresh_token"
        private const val EMAIL = "email"
    }

    private val prefs by lazy {
        val masterKey = MasterKey.Builder(context.applicationContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context.applicationContext,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    data class AdminSession(val email: String, val role: String)

    suspend fun signIn(identifier: String, password: String): AdminSession {
        val login = identifier.trim()
        require(
            (login.contains("@") && login.length <= 254) ||
                login.matches(Regex("^[a-zA-Z0-9][a-zA-Z0-9._-]{2,31}$"))
        ) { "أدخل البريد الإلكتروني أو اسم المستخدم الصحيح." }
        require(password.isNotEmpty() && password.length <= 256) { "أدخل كلمة المرور." }

        val authResponse = if (login.contains("@")) {
            postJson(
                "$PROJECT_URL/auth/v1/token?grant_type=password",
                JSONObject().put("email", login).put("password", password),
                bearer = null
            )
        } else {
            postJson(
                "$PROJECT_URL/functions/v1/admin-login-api",
                JSONObject().put("username", login).put("password", password),
                bearer = null
            )
        }
        val accessToken = authResponse.optString("access_token")
        val refreshToken = authResponse.optString("refresh_token")
        if (accessToken.isBlank() || refreshToken.isBlank()) {
            throw IOException("لم يُرجع خادم المصادقة جلسة صالحة.")
        }

        val authenticatedEmail = authResponse.optJSONObject("user")
            ?.optString("email").orEmpty().ifBlank { login }
        val role = verifyAdminRole(accessToken)
        prefs.edit()
            .putString(ACCESS_TOKEN, accessToken)
            .putString(REFRESH_TOKEN, refreshToken)
            .putString(EMAIL, authenticatedEmail)
            .apply()
        return AdminSession(authenticatedEmail, role)
    }

    suspend fun restoreSession(): AdminSession? {
        val refreshToken = prefs.getString(REFRESH_TOKEN, null) ?: return null
        return try {
            val refreshed = postJson(
                "$PROJECT_URL/auth/v1/token?grant_type=refresh_token",
                JSONObject().put("refresh_token", refreshToken),
                bearer = null
            )
            val access = refreshed.optString("access_token")
            val nextRefresh = refreshed.optString("refresh_token")
            if (access.isBlank() || nextRefresh.isBlank()) throw IOException("انتهت الجلسة.")
            val user = refreshed.optJSONObject("user")
            val email = user?.optString("email").orEmpty().ifBlank {
                prefs.getString(EMAIL, "").orEmpty()
            }
            val role = verifyAdminRole(access)
            prefs.edit()
                .putString(ACCESS_TOKEN, access)
                .putString(REFRESH_TOKEN, nextRefresh)
                .putString(EMAIL, email)
                .apply()
            AdminSession(email, role)
        } catch (_: Exception) {
            clearSession()
            null
        }
    }

    fun currentAccessToken(): String? = prefs.getString(ACCESS_TOKEN, null)

    fun clearSession() {
        if (runCatching { prefs.edit().clear().commit() }.isFailure) {
            // A corrupt keystore entry must not keep an invalid admin session alive.
        }
    }

    private suspend fun verifyAdminRole(accessToken: String): String {
        val response = postJson(
            "$PROJECT_URL/functions/v1/admin-api",
            JSONObject().put("action", "overview").put("payload", JSONObject()),
            bearer = accessToken
        )
        if (response.optBoolean("ok") != true) {
            throw IOException("هذا الحساب لا يملك صلاحية إدارة 64 TV.")
        }
        val role = response.optString("role")
        if (role != "owner" && role != "admin") {
            throw IOException("الحساب غير مخوّل لدخول غرفة الإدارة.")
        }
        return role
    }

    private suspend fun postJson(url: String, payload: JSONObject, bearer: String?): JSONObject {
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val builder = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("apikey", PUBLISHABLE_KEY)
                .header("Content-Type", "application/json")
            if (!bearer.isNullOrBlank()) builder.header("Authorization", "Bearer $bearer")
            client.newCall(builder.build()).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val safeMessage = when (response.code) {
                        400, 401 -> "بيانات الدخول غير صحيحة أو انتهت الجلسة."
                        403 -> "تم رفض الدخول: الحساب ليس مديرًا معتمدًا."
                        429 -> "طلبات كثيرة. انتظر قليلًا ثم أعد المحاولة."
                        else -> "تعذّر الاتصال بخدمة الإدارة (HTTP ${response.code})."
                    }
                    throw IOException(safeMessage)
                }
                JSONObject(body)
            }
        }
    }
}

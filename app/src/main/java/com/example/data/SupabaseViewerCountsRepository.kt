package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class SupabaseViewerCountsRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .build()

    suspend fun fetchCounts(adminAccessToken: String): Result<Map<String, Int>> = withContext(Dispatchers.IO) {
        try {
            require(adminAccessToken.isNotBlank()) { "جلسة المدير غير متاحة." }
            val base = SupabaseAdminAuthRepository.PROJECT_URL.trimEnd('/')
            val key = SupabaseAdminAuthRepository.PUBLISHABLE_KEY
            require(base.isNotBlank() && key.isNotBlank()) { "إعدادات Supabase غير متاحة." }
            val body = JSONObject().put("action", "counts").toString()
                .toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = Request.Builder()
                .url("$base/functions/v1/viewer-presence-api")
                .post(body)
                .header("apikey", key)
                .header("Authorization", "Bearer $adminAccessToken")
                .header("Content-Type", "application/json")
                .build()
            client.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
                val root = JSONObject(text)
                if (!root.optBoolean("ok")) throw IllegalStateException("Viewer counts unavailable")
                val json = root.optJSONObject("counts") ?: JSONObject()
                val counts = mutableMapOf<String, Int>()
                val keys = json.keys()
                while (keys.hasNext()) {
                    val id = keys.next()
                    counts[id] = json.optInt(id, 0).coerceAtLeast(0)
                }
                Result.success(counts)
            }
        } catch (error: Exception) {
            Result.failure(error)
        }
    }
}

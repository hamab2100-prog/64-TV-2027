package com.example.data

import android.content.Context
import android.content.SharedPreferences

// Structure to hold subscription accounts - easily extensible for future sales!
data class SubscriptionAccount(
    val username: String,
    val securityCode: String,
    val plan: String,
    val expirationDate: String
)

class SubscriptionManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("solo_iptv_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_LOGGED_IN = "logged_in"
        private const val KEY_USERNAME = "username"
        private const val KEY_SUBSCRIPTION_PLAN = "sub_plan"
        private const val KEY_EXPIRATION_DATE = "exp_date"
        private const val KEY_SUPABASE_URL = "supabase_url"
        private const val KEY_SUPABASE_KEY = "supabase_key"
        private const val KEY_SUPABASE_BUCKET = "supabase_bucket"
        private const val KEY_SUPABASE_TABLE = "supabase_table"
        private const val KEY_SUPABASE_FILENAME = "supabase_filename"
    }

    // LIST OF SUBSCRIPTIONS: Add new customers and subscription accounts here in the future!
    // قائمة الاشتراكات: يمكنك إضافة مشتركين وحسابات جديدة هنا في المستقبل لبيع الاشتراكات!
    private val activeSubscriptions = listOf(
        SubscriptionAccount(
            username = "hama",
            securityCode = "hamab2100",
            plan = "Admin Developer Plan",
            expirationDate = "لا منتهي (Unlimited)"
        ),
        SubscriptionAccount(
            username = "KSAR",
            securityCode = "CHELLALA",
            plan = "64 TV Ultimate Ultra 4K",
            expirationDate = "لا منتهي (Unlimited)"
        ),
        SubscriptionAccount(
            username = "admin",
            securityCode = "admin123",
            plan = "Admin Developer Plan",
            expirationDate = "لا منتهي (Unlimited)"
        ),
        SubscriptionAccount(
            username = "standard",
            securityCode = "standard123",
            plan = "Standard Gold Plan",
            expirationDate = "Jan 01, 2027"
        )
    )

    init {
        // Pre-configure default cloud integration configs
        val currentUrl = prefs.getString(KEY_SUPABASE_URL, "") ?: ""
        val currentKey = prefs.getString(KEY_SUPABASE_KEY, "") ?: ""
        if (prefs.getString(KEY_USERNAME, null) == null || currentKey.contains("demo") || currentKey.isEmpty() || currentUrl.contains("onrender") || currentUrl.isEmpty()) {
            prefs.edit().apply {
                if (prefs.getString(KEY_USERNAME, null) == null) {
                    putString(KEY_USERNAME, "Guest")
                    putBoolean(KEY_LOGGED_IN, false)
                    putString(KEY_SUBSCRIPTION_PLAN, "None")
                    putString(KEY_EXPIRATION_DATE, "Expired")
                }
                putString(KEY_SUPABASE_URL, "https://nybcmlihwfubfladlgbx.supabase.co")
                putString(KEY_SUPABASE_KEY, "sb_publishable_z1yx7w1jrcOf4lNRuApO4g_sk7ypweK")
                putString(KEY_SUPABASE_BUCKET, "64 TV")
                putString(KEY_SUPABASE_FILENAME, "text.txt")
                apply()
            }
        } else if (prefs.getString(KEY_USERNAME, "") == "fdgf" || prefs.getBoolean(KEY_LOGGED_IN, false) && prefs.getString(KEY_USERNAME, "") == "Guest") {
            // Force logout of old sandboxed account to present the login screen on startup
            prefs.edit().apply {
                putBoolean(KEY_LOGGED_IN, false)
                putString(KEY_USERNAME, "Guest")
                putString(KEY_SUBSCRIPTION_PLAN, "None")
                putString(KEY_EXPIRATION_DATE, "Expired")
                apply()
            }
        }

        // Migrate older default bucket 'playlists' to the new '64 TV' bucket
        val currentBucket = prefs.getString(KEY_SUPABASE_BUCKET, "") ?: ""
        if (currentBucket == "playlists" || currentBucket.isEmpty()) {
            prefs.edit().putString(KEY_SUPABASE_BUCKET, "64 TV").apply()
        }
        val currentFilename = prefs.getString(KEY_SUPABASE_FILENAME, "") ?: ""
        if (currentFilename.isEmpty()) {
            prefs.edit().putString(KEY_SUPABASE_FILENAME, "text.txt").apply()
        }
    }

    fun isUserLoggedIn(): Boolean = prefs.getBoolean(KEY_LOGGED_IN, false)

    fun loginUser(username: String, subscriptionCode: String): Boolean {
        val cleanUsername = username.trim()
        val cleanCode = subscriptionCode.trim()

        // Check if the credentials match any of the active subscriptions (case-insensitive & trimmed)
        val matchedAccount = activeSubscriptions.find {
            it.username.trim().equals(cleanUsername, ignoreCase = true) &&
            it.securityCode.trim().equals(cleanCode, ignoreCase = true)
        }

        if (matchedAccount != null) {
            prefs.edit().apply {
                putBoolean(KEY_LOGGED_IN, true)
                putString(KEY_USERNAME, matchedAccount.username)
                putString(KEY_SUBSCRIPTION_PLAN, matchedAccount.plan)
                putString(KEY_EXPIRATION_DATE, matchedAccount.expirationDate)
                apply()
            }
            return true
        }
        return false
    }

    fun logout() {
        prefs.edit().apply {
            putBoolean(KEY_LOGGED_IN, false)
            putString(KEY_USERNAME, "Guest")
            putString(KEY_SUBSCRIPTION_PLAN, "None")
            putString(KEY_EXPIRATION_DATE, "Expired")
            apply()
        }
    }

    fun getUsername(): String = prefs.getString(KEY_USERNAME, "Guest") ?: "Guest"

    fun getSubscriptionPlan(): String = prefs.getString(KEY_SUBSCRIPTION_PLAN, "None") ?: "None"

    fun getExpirationDate(): String = prefs.getString(KEY_EXPIRATION_DATE, "Expired") ?: "Expired"

    fun getSupabaseUrl(): String {
        val url = prefs.getString(KEY_SUPABASE_URL, "") ?: ""
        return if (url.isBlank() || url.contains("onrender")) "https://nybcmlihwfubfladlgbx.supabase.co" else url
    }

    fun getSupabaseKey(): String {
        val key = prefs.getString(KEY_SUPABASE_KEY, "") ?: ""
        return if (key.isBlank() || key.contains("demo")) "sb_publishable_z1yx7w1jrcOf4lNRuApO4g_sk7ypweK" else key
    }

    fun getSupabaseBucket(): String {
        val bucket = prefs.getString(KEY_SUPABASE_BUCKET, "64 TV") ?: "64 TV"
        return if (bucket.isEmpty()) "64 TV" else bucket
    }

    fun getSupabaseTable(): String = prefs.getString(KEY_SUPABASE_TABLE, "servers") ?: "servers"

    fun getSupabaseFilename(): String {
        val filename = prefs.getString(KEY_SUPABASE_FILENAME, "text.txt") ?: "text.txt"
        return if (filename.isEmpty()) "text.txt" else filename
    }

    fun getLanguage(): String = prefs.getString("app_language", "ar") ?: "ar"

    fun saveLanguage(lang: String) {
        prefs.edit().putString("app_language", lang).apply()
    }

    fun saveSupabaseSettings(url: String, key: String) {
        prefs.edit().apply {
            putString(KEY_SUPABASE_URL, url)
            putString(KEY_SUPABASE_KEY, key)
            apply()
        }
    }

    fun saveSupabaseBucket(bucket: String) {
        prefs.edit().putString(KEY_SUPABASE_BUCKET, bucket).apply()
    }

    fun saveSupabaseTable(table: String) {
        prefs.edit().putString(KEY_SUPABASE_TABLE, table).apply()
    }

    fun saveSupabaseFilename(fileName: String) {
        prefs.edit().putString(KEY_SUPABASE_FILENAME, fileName).apply()
    }

    fun getSupabaseAdminToken(): String = prefs.getString("supabase_admin_token", "") ?: ""

    fun saveSupabaseAdminToken(token: String) {
        prefs.edit().putString("supabase_admin_token", token).apply()
    }
}

package com.example.util

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.example.BuildConfig
import com.example.data.SupabaseAdminAuthRepository
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Lightweight, privacy-conscious diagnostics.
 * Only technical crash/stall context is queued; credentials, URLs, emails and query values are redacted.
 */
object AppDiagnostics {
    private const val TAG = "64TVDiagnostics"
    private const val PREFS = "64tv_diagnostics"
    private const val KEY_INSTALLATION = "installation_id"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_QUEUE = "pending_events"
    private const val MAX_QUEUE = 25
    private const val ENDPOINT = "https://xsgvvzdryvtbwxwyepdt.supabase.co/functions/v1/diagnostics-ingest"

    private val worker = Executors.newSingleThreadExecutor { r ->
        Thread(r, "64tv-diagnostics-upload").apply { isDaemon = true }
    }
    private val watchdog = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "64tv-main-thread-watchdog").apply { isDaemon = true }
    }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val uploading = AtomicBoolean(false)
    private val lastHeartbeat = AtomicLong(SystemClock.elapsedRealtime())
    private val lastStallReport = AtomicLong(0L)
    @Volatile private var appContext: Context? = null
    @Volatile private var currentScreen: String = "Application"

    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .writeTimeout(4, TimeUnit.SECONDS)
            .callTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    fun initialize(context: Context) {
        if (appContext != null) return
        synchronized(this) {
            if (appContext != null) return
            appContext = context.applicationContext
            lastHeartbeat.set(SystemClock.elapsedRealtime())
            installCrashHandler()
            startMainThreadWatchdog()
        }
        flushPending()
    }

    fun setCurrentScreen(screen: String) {
        currentScreen = screen.take(80).ifBlank { "Unknown" }
    }

    fun isEnabled(): Boolean =
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.getBoolean(KEY_ENABLED, true) != false

    fun setEnabled(enabled: Boolean) {
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            ?.edit()?.putBoolean(KEY_ENABLED, enabled)?.apply()
        if (enabled) flushPending()
    }

    fun report(
        eventType: String,
        severity: String = "error",
        screen: String = currentScreen,
        message: String,
        throwable: Throwable? = null,
        stackTrace: String? = null
    ) {
        if (!isEnabled()) return
        val context = appContext ?: return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val installationId = prefs.getString(KEY_INSTALLATION, null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString(KEY_INSTALLATION, it).commit()
        }
        val event = JSONObject().apply {
            put("installation_id", installationId)
            put("event_type", eventType)
            put("severity", severity)
            put("screen", sanitize(screen).take(80))
            put("message", sanitize(message).take(2000))
            put("stack_trace", sanitize(throwable?.stackTraceToString() ?: stackTrace.orEmpty()).take(12000))
            put("app_version", BuildConfig.VERSION_NAME.take(32))
            put("android_version", (Build.VERSION.RELEASE ?: "").take(40))
            put("device_model", "${Build.MANUFACTURER} ${Build.MODEL}".take(120))
            put("thread_name", Thread.currentThread().name.take(80))
            put("client_occurred_at", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ", Locale.US).format(Date()))
        }
        synchronized(prefs) {
            val queue = runCatching { JSONArray(prefs.getString(KEY_QUEUE, "[]")) }.getOrDefault(JSONArray())
            queue.put(event)
            while (queue.length() > MAX_QUEUE) queue.remove(0)
            prefs.edit().putString(KEY_QUEUE, queue.toString()).commit()
        }
        Log.w(TAG, "Queued diagnostic event: $eventType")
        flushPending()
    }

    private fun sanitize(input: String): String {
        if (input.isBlank()) return ""
        return input
            .replace(Regex("(?i)bearer\\s+[A-Za-z0-9._~+/-]+=*"), "Bearer [REDACTED]")
            .replace(Regex("(?i)(authorization|apikey|access_token|refresh_token|password|secret|token)(\\s*[:=]\\s*)[^\\s&,;]+"), "$1$2[REDACTED]")
            .replace(Regex("(?i)https?://[^\\s\\\"']+"), "[URL]")
            .replace(Regex("[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}", RegexOption.IGNORE_CASE), "[EMAIL]")
    }

    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            report(
                eventType = "uncaught_exception",
                severity = "fatal",
                screen = currentScreen,
                message = "${error.javaClass.simpleName}: ${error.message.orEmpty()} on ${thread.name}",
                throwable = error
            )
            try { previous?.uncaughtException(thread, error) } catch (handlerError: Throwable) {
                Log.e(TAG, "Previous crash handler failed", handlerError)
            }
        }
    }

    private fun startMainThreadWatchdog() {
        watchdog.scheduleAtFixedRate({
            val now = SystemClock.elapsedRealtime()
            mainHandler.post { lastHeartbeat.set(SystemClock.elapsedRealtime()) }
            val stalledFor = now - lastHeartbeat.get()
            val lastReported = lastStallReport.get()
            if (stalledFor >= 4_000L && now - lastReported >= 30_000L) {
                if (lastStallReport.compareAndSet(lastReported, now)) {
                    val mainThread = Looper.getMainLooper().thread
                    val mainStack = mainThread.stackTrace
                        .take(80)
                        .joinToString("\n") { frame -> "at $frame" }
                    report(
                        eventType = "main_thread_stall",
                        severity = "error",
                        screen = currentScreen,
                        message = "Main thread did not process a heartbeat for at least ${stalledFor / 1000} seconds. state=${mainThread.state}",
                        stackTrace = mainStack
                    )
                }
            }
        }, 1, 1, TimeUnit.SECONDS)
    }

    private fun flushPending() {
        if (!isEnabled() || !uploading.compareAndSet(false, true)) return
        worker.execute {
            try {
                val context = appContext ?: return@execute
                val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                while (isEnabled()) {
                    val first = synchronized(prefs) {
                        runCatching { JSONArray(prefs.getString(KEY_QUEUE, "[]")) }
                            .getOrDefault(JSONArray()).optJSONObject(0)
                    } ?: break

                    val request = Request.Builder()
                        .url(ENDPOINT)
                        .post(first.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                        .header("apikey", SupabaseAdminAuthRepository.PUBLISHABLE_KEY)
                        .header("Content-Type", "application/json")
                        .build()

                    val accepted = try {
                        http.newCall(request).execute().use { response ->
                            response.isSuccessful && response.code in 200..299
                        }
                    } catch (error: Exception) {
                        Log.w(TAG, "Diagnostic upload deferred: ${error.javaClass.simpleName}")
                        false
                    }
                    if (!accepted) break

                    synchronized(prefs) {
                        val queue = runCatching { JSONArray(prefs.getString(KEY_QUEUE, "[]")) }
                            .getOrDefault(JSONArray())
                        if (queue.length() > 0) queue.remove(0)
                        prefs.edit().putString(KEY_QUEUE, queue.toString()).commit()
                    }
                }
            } finally {
                uploading.set(false)
            }
        }
    }
}

package com.lagradost.cloudstream3.mvvm

import android.util.Log
import com.sixtyfourtv.cloudstream.runtime.PluginLogSanitizer

/**
 * Aligned with official CloudStream v4.9.1:
 * library/src/commonMain/kotlin/com/lagradost/cloudstream3/mvvm/ArchComponentExt.kt
 *
 * Provides `com.lagradost.cloudstream3.mvvm.ArchComponentExtKt.logError(Throwable)`.
 */
fun logError(throwable: Throwable) {
    val safeMessage = PluginLogSanitizer.redact(throwable.message ?: throwable::class.java.simpleName)
    Log.d("ApiError", "safeApiCall (${throwable::class.java.simpleName}): $safeMessage")
}

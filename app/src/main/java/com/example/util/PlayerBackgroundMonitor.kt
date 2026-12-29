package com.example.util

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PlayerErrorData(
    val source: String,
    val url: String,
    val errorCode: Int,
    val description: String,
    val timestamp: Long = System.currentTimeMillis()
)

object PlayerBackgroundMonitor {
    private var errorCount = 0
    private val errorLogs = mutableListOf<String>()

    private val _lastError = MutableStateFlow<PlayerErrorData?>(null)
    val lastError: StateFlow<PlayerErrorData?> = _lastError.asStateFlow()

    fun reportPlayerError(context: Context?, source: String, url: String, errorCode: Int, description: String) {
        errorCount++
        val errMessage = "CRITICAL_PLAYER_MONITOR_ERROR [$source] Code $errorCode on URL: $url | Details: $description"
        synchronized(errorLogs) {
            if (errorLogs.size > 50) errorLogs.removeAt(0)
            errorLogs.add(errMessage)
        }
        val errData = PlayerErrorData(source, url, errorCode, description)
        _lastError.value = errData
        Log.e("PlayerBackgroundMonitor", errMessage)
        Log.e("PlayerDiagnostic", "Playback issue detected by Background Monitor: $description")
    }

    fun reportException(source: String, url: String, throwable: Throwable) {
        errorCount++
        val description = throwable.localizedMessage ?: throwable.message ?: "Unknown playback error"
        val errMessage = "PLAYER_EXCEPTION_MONITOR [$source] Exception on URL: $url | Message: $description"
        synchronized(errorLogs) {
            if (errorLogs.size > 50) errorLogs.removeAt(0)
            errorLogs.add(errMessage)
        }
        val errData = PlayerErrorData(source, url, -1, description)
        _lastError.value = errData
        Log.e("PlayerBackgroundMonitor", errMessage, throwable)
    }

    fun clearLastError() {
        _lastError.value = null
    }

    fun getLogs(): List<String> {
        synchronized(errorLogs) {
            return errorLogs.toList()
        }
    }

    fun getErrorCount(): Int = errorCount
}


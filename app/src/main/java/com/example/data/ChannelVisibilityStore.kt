package com.example.data

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import java.util.Locale

/**
 * Per-device admin visibility choices for live channels.
 * The upstream catalog remains intact; this only controls what the app displays locally.
 */
object ChannelVisibilityStore {
    private const val PREFS = "64tv_channel_visibility_v1"
    private const val PREFIX = "visible:"
    private val revisionState = mutableIntStateOf(0)
    val revision: Int get() = revisionState.intValue

    private fun key(title: String): String =
        PREFIX + title.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

    fun isVisible(context: Context, title: String): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(key(title), true)

    fun setVisible(context: Context, title: String, visible: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(key(title), visible).apply()
        revisionState.intValue++
    }
}

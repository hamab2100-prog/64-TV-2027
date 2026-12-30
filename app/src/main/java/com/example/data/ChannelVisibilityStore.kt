package com.example.data

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import java.util.Locale

/**
 * Per-device channel visibility preferences.
 * Batch updates are committed with one SharedPreferences editor and one Compose revision.
 */
object ChannelVisibilityStore {
    private const val PREFS = "64tv_channel_visibility_v1"
    private const val PREFIX = "visible:"
    private val revisionState = mutableIntStateOf(0)
    val revision: Int get() = revisionState.intValue

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun key(title: String): String =
        PREFIX + title.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

    fun isVisible(context: Context, title: String): Boolean =
        preferences(context).getBoolean(key(title), true)

    fun visibilitySnapshot(context: Context, titles: Collection<String>): Map<String, Boolean> {
        val prefs = preferences(context)
        return titles.associateWith { title -> prefs.getBoolean(key(title), true) }
    }

    fun setVisible(context: Context, title: String, visible: Boolean) {
        val prefs = preferences(context)
        if (prefs.getBoolean(key(title), true) == visible) return
        prefs.edit().putBoolean(key(title), visible).apply()
        revisionState.intValue++
    }

    fun setAllVisible(context: Context, titles: Collection<String>, visible: Boolean) {
        if (titles.isEmpty()) return
        val prefs = preferences(context)
        val editor = prefs.edit()
        var changed = false
        titles.forEach { title ->
            val itemKey = key(title)
            if (prefs.getBoolean(itemKey, true) != visible) {
                editor.putBoolean(itemKey, visible)
                changed = true
            }
        }
        if (changed) {
            editor.apply()
            revisionState.intValue++
        }
    }
}
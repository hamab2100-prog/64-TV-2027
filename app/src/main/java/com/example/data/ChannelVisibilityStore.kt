package com.example.data

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Per-device channel visibility preferences.
 * Batch updates are committed with one SharedPreferences editor and one Compose revision.
 */
object ChannelVisibilityStore {
    private const val PREFS = "64tv_channel_visibility_v1"
    private const val PREFIX = "visible:"
    private val revisionState = mutableIntStateOf(0)
    private val visibilityCache = ConcurrentHashMap<String, Boolean>()
    private val whitespaceRegex = Regex("\\s+")
    val revision: Int get() = revisionState.intValue

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun key(title: String): String =
        PREFIX + title.trim().lowercase(Locale.ROOT).replace(whitespaceRegex, " ")

    fun isVisible(context: Context, title: String): Boolean {
        val itemKey = key(title)
        return visibilityCache.getOrPut(itemKey) {
            preferences(context).getBoolean(itemKey, true)
        }
    }

    fun visibilitySnapshot(context: Context, titles: Collection<String>): Map<String, Boolean> {
        val prefs = preferences(context)
        return titles.associateWith { title ->
            val itemKey = key(title)
            visibilityCache.getOrPut(itemKey) { prefs.getBoolean(itemKey, true) }
        }
    }

    fun setVisible(context: Context, title: String, visible: Boolean) {
        val prefs = preferences(context)
        val itemKey = key(title)
        val previous = visibilityCache[itemKey] ?: prefs.getBoolean(itemKey, true)
        if (previous == visible) return
        prefs.edit().putBoolean(itemKey, visible).apply()
        visibilityCache[itemKey] = visible
        revisionState.intValue++
    }

    fun setAllVisible(context: Context, titles: Collection<String>, visible: Boolean) {
        if (titles.isEmpty()) return
        val prefs = preferences(context)
        val editor = prefs.edit()
        var changed = false
        titles.forEach { title ->
            val itemKey = key(title)
            val previous = visibilityCache[itemKey] ?: prefs.getBoolean(itemKey, true)
            if (previous != visible) {
                editor.putBoolean(itemKey, visible)
                visibilityCache[itemKey] = visible
                changed = true
            }
        }
        if (changed) {
            editor.apply()
            revisionState.intValue++
        }
    }
}
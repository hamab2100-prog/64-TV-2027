package com.example.data

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import java.util.concurrent.ConcurrentHashMap

/**
 * Admin-controlled visibility for top-level app sections and optional plugin-to-Anime routing.
 * Settings are local to the installation and are observed through one Compose revision counter.
 */
object AppSectionSettingsStore {
    private const val PREFS = "64tv_app_section_settings_v1"
    private const val SECTION_PREFIX = "section_visible:"
    private const val ANIME_PLUGIN_PREFIX = "anime_plugin:"
    private val revisionState = mutableIntStateOf(0)
    private val cache = ConcurrentHashMap<String, Boolean>()
    val revision: Int get() = revisionState.intValue

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun sectionKey(section: String) = SECTION_PREFIX + section.trim().uppercase()
    private fun pluginKey(pluginId: String) = ANIME_PLUGIN_PREFIX + pluginId.trim()

    fun isSectionVisible(context: Context, section: String): Boolean {
        val key = sectionKey(section)
        return cache.getOrPut(key) { prefs(context).getBoolean(key, true) }
    }

    fun setSectionVisible(context: Context, section: String, visible: Boolean) {
        setValue(context, sectionKey(section), visible)
    }

    fun isPluginRoutedToAnime(context: Context, pluginId: String): Boolean {
        if (pluginId.isBlank()) return false
        val key = pluginKey(pluginId)
        return cache.getOrPut(key) { prefs(context).getBoolean(key, false) }
    }

    fun setPluginRoutedToAnime(context: Context, pluginId: String, routed: Boolean) {
        if (pluginId.isBlank()) return
        setValue(context, pluginKey(pluginId), routed)
    }

    private fun setValue(context: Context, key: String, value: Boolean) {
        val preferences = prefs(context)
        val previous = cache[key] ?: preferences.getBoolean(key, !key.startsWith(ANIME_PLUGIN_PREFIX))
        if (previous == value) return
        preferences.edit().putBoolean(key, value).apply()
        cache[key] = value
        revisionState.intValue++
    }
}

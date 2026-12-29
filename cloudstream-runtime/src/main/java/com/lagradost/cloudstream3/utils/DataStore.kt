package com.lagradost.cloudstream3.utils

import android.content.Context
import android.content.SharedPreferences
import com.lagradost.cloudstream3.mvvm.logError
import com.lagradost.cloudstream3.utils.AppUtils.parseJson
import com.lagradost.cloudstream3.utils.AppUtils.toJsonLiteral

const val PREFERENCES_NAME = "rebuild_preference"

/**
 * Aligned with official CloudStream v4.9.1:
 * app/src/main/java/com/lagradost/cloudstream3/utils/DataStore.kt
 *
 * Extension `Context.getSharedPrefs()` compiles in JVM/DEX bytecode to:
 * `com.lagradost.cloudstream3.utils.DataStore.getSharedPrefs(Landroid/content/Context;)Landroid/content/SharedPreferences;`
 * matching the exact descriptor referenced by `Yacintv.cs3`.
 */
object DataStore {

    private fun getPreferences(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    }

    fun Context.getSharedPrefs(): SharedPreferences {
        return getPreferences(this)
    }

    fun getFolderName(folder: String, path: String): String {
        return "$folder/$path"
    }

    fun Context.getKeys(folder: String): List<String> {
        val prefix = "$folder/"
        return getSharedPrefs().all.keys.filter { it.startsWith(prefix) }
    }

    fun Context.containsKey(folder: String, path: String): Boolean {
        return containsKey(getFolderName(folder, path))
    }

    fun Context.containsKey(path: String): Boolean {
        return getSharedPrefs().contains(path)
    }

    fun Context.removeKey(folder: String, path: String) {
        removeKey(getFolderName(folder, path))
    }

    fun Context.removeKey(path: String) {
        try {
            val prefs = getSharedPrefs()
            if (prefs.contains(path)) {
                prefs.edit().remove(path).apply()
            }
        } catch (e: Exception) {
            logError(e)
        }
    }

    fun Context.removeKeys(folder: String): Int {
        return try {
            val keys = getKeys(folder)
            if (keys.isEmpty()) return 0
            val editor = getSharedPrefs().edit()
            keys.forEach { editor.remove(it) }
            editor.apply()
            keys.size
        } catch (e: Exception) {
            logError(e)
            0
        }
    }

    fun <T> Context.setKey(path: String, value: T) {
        try {
            val encoded = value?.toJsonLiteral()
            getSharedPrefs().edit().putString(path, encoded).apply()
        } catch (e: Exception) {
            logError(e)
        }
    }

    fun <T> Context.setKey(folder: String, path: String, value: T) {
        setKey(getFolderName(folder, path), value)
    }

    fun <T : Any> Context.setKeyClass(path: String, value: T) {
        setKey(path, value)
    }

    fun <T : Any> Context.getKey(path: String, valueType: Class<T>): T? {
        return try {
            val raw = getSharedPrefs().getString(path, null) ?: return null
            parseJson(raw, valueType.kotlin)
        } catch (e: Exception) {
            logError(e)
            null
        }
    }

    inline fun <reified T : Any> Context.getKey(path: String, defVal: T?): T? {
        return try {
            val raw = getSharedPrefs().getString(path, null) ?: return defVal
            parseJson<T>(raw)
        } catch (_: Exception) {
            defVal
        }
    }

    inline fun <reified T : Any> Context.getKey(path: String): T? {
        return getKey(path, null)
    }

    inline fun <reified T : Any> Context.getKey(folder: String, path: String): T? {
        return getKey(getFolderName(folder, path), null)
    }

    inline fun <reified T : Any> Context.getKey(folder: String, path: String, defVal: T?): T? {
        return getKey(getFolderName(folder, path), defVal) ?: defVal
    }
}

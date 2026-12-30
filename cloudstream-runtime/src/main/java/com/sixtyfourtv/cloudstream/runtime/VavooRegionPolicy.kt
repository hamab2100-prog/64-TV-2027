package com.sixtyfourtv.cloudstream.runtime

import android.content.Context

/** Applies the 64 TV-specific regional selection for the doGior Vavoo provider. */
object VavooRegionPolicy {
    private const val VAVOO_PLUGIN_CLASS = "it.dogior.hadEnough.VavooPlugin"
    private const val PREFERENCES_NAME = "Vavoo"
    private const val COUNTRIES_KEY = "countries"
    private const val ARABIA_ONLY_JSON = "{\"Arabia\":true}"

    fun isVavooPlugin(pluginClassName: String): Boolean =
        pluginClassName.trim().equals(VAVOO_PLUGIN_CLASS, ignoreCase = true)

    /**
     * doGior names its Arabic-language channel group "Arabia" internally.
     * Persisting only that enabled key makes Vavoo.mainPage expose that group alone.
     */
    fun enforceArabicOnly(context: Context, pluginClassName: String) {
        if (!isVavooPlugin(pluginClassName)) return
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(COUNTRIES_KEY, ARABIA_ONLY_JSON)
            .apply()
    }
}

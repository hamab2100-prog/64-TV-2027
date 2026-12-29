package com.lagradost.cloudstream3

import com.lagradost.cloudstream3.utils.ExtractorApi
import com.lagradost.cloudstream3.utils.extractorApis

/**
 * Isolated registry aligned with official CloudStream v4.9.1 `APIHolder`
 * (defined in `library/src/commonMain/kotlin/com/lagradost/cloudstream3/MainAPI.kt`).
 *
 * NOTE ON OFFICIAL DIFFERENCE:
 * Official v4.9.1 backs `allProviders` and `apis` with `kotlinx-atomicfu`'s `AtomicList<MainAPI>`.
 * This isolated PoC keeps `@Synchronized` `MutableList<MainAPI>` to avoid adding `kotlinx-atomicfu`
 * while no audited plugin reads `APIHolder.allProviders` or `APIHolder.apis` directly.
 */
object APIHolder {
    val unixTimeMS: Long
        get() = System.currentTimeMillis()

    val unixTime: Long
        get() = unixTimeMS / 1000L

    val allProviders: MutableList<MainAPI> = mutableListOf()
    var apis: MutableList<MainAPI> = mutableListOf()
    var apiMap: Map<String, Int>? = null

    private val pluginMapping: MutableMap<String, String> = linkedMapOf()

    /** String extension helper matching official v4.9.1 `APIHolder.capitalize()`. */
    fun String.capitalize(): String {
        return this.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }

    @Synchronized
    fun initAll() {
        for (api in allProviders) {
            api.init()
        }
        apiMap = null
    }

    @Synchronized
    fun registerProvider(element: MainAPI) {
        removeByInstance(element)
        allProviders.add(element)
        addPluginMapping(element)
    }

    @Synchronized
    fun registerExtractorApi(element: ExtractorApi) {
        extractorApis.removeAll {
            it === element || (it.name == element.name && it.sourcePlugin == element.sourcePlugin)
        }
        extractorApis.add(element)
    }

    @Synchronized
    fun addPluginMapping(plugin: MainAPI) {
        apis.removeAll { it === plugin || (it.name == plugin.name && it.sourcePlugin == plugin.sourcePlugin) }
        apis.add(plugin)
        val pluginName = plugin.sourcePlugin
        if (pluginName != null) {
            pluginMapping[plugin.name] = pluginName
        }
        initMap(forcedUpdate = true)
    }

    @Synchronized
    fun removePluginMapping(plugin: MainAPI) {
        apis.removeAll { it === plugin || (it.name == plugin.name && it.sourcePlugin == plugin.sourcePlugin) }
        pluginMapping.remove(plugin.name)
        initMap(forcedUpdate = true)
    }

    @Synchronized
    fun unregisterByPlugin(pluginFilename: String?) {
        if (pluginFilename == null) return
        val removed = allProviders.filter { it.sourcePlugin == pluginFilename }
        removed.forEach { removePluginMapping(it) }
        allProviders.removeAll { it.sourcePlugin == pluginFilename }
        apis.removeAll { it.sourcePlugin == pluginFilename }
        extractorApis.removeAll { it.sourcePlugin == pluginFilename }
        initMap(forcedUpdate = true)
    }

    @Synchronized
    fun getPluginMapping(apiName: String): String? = pluginMapping[apiName]

    @Synchronized
    fun getApiFromNameNull(apiName: String?): MainAPI? {
        if (apiName.isNullOrBlank()) return null
        return allProviders.firstOrNull { it.name.equals(apiName, ignoreCase = true) }
    }

    @Synchronized
    fun clearAllForTest() {
        allProviders.clear()
        apis.clear()
        pluginMapping.clear()
        extractorApis.clear()
        apiMap = null
    }

    private fun initMap(forcedUpdate: Boolean = false) {
        if (apiMap == null || forcedUpdate) {
            apiMap = apis.mapIndexed { index, api -> api.name to index }.toMap()
        }
    }

    private fun removeByInstance(element: MainAPI) {
        allProviders.removeAll {
            it === element || (it.name == element.name && it.sourcePlugin == element.sourcePlugin)
        }
        apis.removeAll {
            it === element || (it.name == element.name && it.sourcePlugin == element.sourcePlugin)
        }
    }
}

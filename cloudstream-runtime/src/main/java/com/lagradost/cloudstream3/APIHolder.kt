package com.lagradost.cloudstream3

import com.lagradost.cloudstream3.utils.AtomicList
import com.lagradost.cloudstream3.utils.AtomicMutableList
import com.lagradost.cloudstream3.utils.atomicListOf

/**
 * CloudStream v4.9.1 provider registry API shape.
 *
 * The official implementation uses atomicfu-backed AtomicList. 64 TV keeps the
 * same public list types and method surface while using a JVM-monitor-backed
 * implementation in this isolated Android runtime module.
 */
object APIHolder {
    val unixTimeMS: Long
        get() = System.currentTimeMillis()

    val unixTime: Long
        get() = unixTimeMS / 1000L

    val allProviders: AtomicMutableList<MainAPI> = atomicListOf()
    var apis: AtomicList<MainAPI> = atomicListOf()
    var apiMap: Map<String, Int>? = null

    private val pluginMapping: MutableMap<String, String> = linkedMapOf()

    fun String.capitalize(): String =
        replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }

    fun initAll() {
        allProviders.withLock {
            allProviders.forEach { it.init() }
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
    fun addPluginMapping(plugin: MainAPI) {
        apis = apis.filter {
            it !== plugin && !(it.name == plugin.name && it.sourcePlugin == plugin.sourcePlugin)
        } + plugin
        plugin.sourcePlugin?.let { pluginMapping[plugin.name] = it }
        initMap(forcedUpdate = true)
    }

    @Synchronized
    fun removePluginMapping(plugin: MainAPI) {
        apis = apis.filter {
            it !== plugin && !(it.name == plugin.name && it.sourcePlugin == plugin.sourcePlugin)
        }
        pluginMapping.remove(plugin.name)
        initMap(forcedUpdate = true)
    }

    @Synchronized
    fun unregisterByPlugin(pluginFilename: String?) {
        if (pluginFilename == null) return
        val removed = allProviders.withLock { allProviders.filter { it.sourcePlugin == pluginFilename } }
        removed.forEach { removePluginMapping(it) }
        allProviders.removeAll { it.sourcePlugin == pluginFilename }
        apis = apis.filter { it.sourcePlugin != pluginFilename }
        pluginMapping.entries.removeAll { it.value == pluginFilename }
        initMap(forcedUpdate = true)
    }

    @Synchronized
    fun getPluginMapping(apiName: String): String? = pluginMapping[apiName]

    fun getApiFromNameNull(apiName: String?): MainAPI? {
        if (apiName == null) return null
        return allProviders.withLock {
            apis.withLock {
                apiMap?.get(apiName)?.let { apis.getOrNull(it) }
                    ?: apis.firstOrNull { it.name.equals(apiName, ignoreCase = true) }
                    ?: allProviders.firstOrNull { it.name.equals(apiName, ignoreCase = true) }
            }
        }
    }

    fun getApiFromUrlNull(url: String?): MainAPI? {
        if (url == null) return null
        return allProviders.withLock {
            allProviders.firstOrNull { url.startsWith(it.mainUrl) }
        }
    }

    @Synchronized
    fun clearAllForTest() {
        allProviders.clear()
        apis = atomicListOf()
        pluginMapping.clear()
        apiMap = null
    }

    private fun initMap(forcedUpdate: Boolean = false) {
        apis.withLock {
            if (apiMap == null || forcedUpdate) {
                apiMap = apis.mapIndexed { index, api -> api.name to index }.toMap()
            }
        }
    }

    private fun removeByInstance(element: MainAPI) {
        allProviders.removeAll {
            it === element || (it.name == element.name && it.sourcePlugin == element.sourcePlugin)
        }
        apis = apis.filter {
            it !== element && !(it.name == element.name && it.sourcePlugin == element.sourcePlugin)
        }
    }
}

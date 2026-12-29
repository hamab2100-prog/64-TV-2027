package com.lagradost.cloudstream3.plugins

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.utils.ExtractorApi
import com.lagradost.cloudstream3.utils.extractorApis

const val PLUGIN_TAG = "PluginInstance"

/**
 * Aligned with official CloudStream v4.9.1:
 * library/src/commonMain/kotlin/com/lagradost/cloudstream3/plugins/BasePlugin.kt
 */
abstract class BasePlugin {
    var filename: String? = null

    fun registerMainAPI(element: MainAPI) {
        element.sourcePlugin = this.filename
        APIHolder.registerProvider(element)
    }

    fun registerExtractorAPI(element: ExtractorApi) {
        element.sourcePlugin = this.filename
        extractorApis.add(element)
    }

    @Throws(Throwable::class)
    open fun load() {
    }

    @Throws(Throwable::class)
    open fun beforeUnload() {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    class Manifest {
        @JsonProperty("name")
        var name: String? = null

        @JsonProperty("pluginClassName")
        var pluginClassName: String? = null

        @JsonProperty("requiresResources")
        var requiresResources: Boolean = false

        @JsonProperty("version")
        var version: Int? = null
    }
}

package com.lagradost.cloudstream3.plugins

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.utils.ExtractorApi
import com.lagradost.cloudstream3.utils.extractorApis
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val PLUGIN_TAG = "PluginInstance"

/**
 * Aligned with official CloudStream v4.9.1:
 * library/src/commonMain/kotlin/com/lagradost/cloudstream3/plugins/BasePlugin.kt
 */
abstract class BasePlugin {
    var filename: String? = null

    /** Binary/source compatibility alias retained by CloudStream v4.9.1. */
    @Deprecated(
        "Renamed to filename to follow conventions",
        replaceWith = ReplaceWith("filename"),
        level = DeprecationLevel.ERROR
    )
    var __filename: String?
        get() = filename
        set(value) { filename = value }

    fun registerMainAPI(element: MainAPI) {
        element.sourcePlugin = this.filename
        APIHolder.allProviders.add(element)
        APIHolder.addPluginMapping(element)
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

    @Serializable
    @JsonIgnoreProperties(ignoreUnknown = true)
    class Manifest {
        @JsonProperty("name") @SerialName("name")
        var name: String? = null

        @JsonProperty("pluginClassName") @SerialName("pluginClassName")
        var pluginClassName: String? = null

        @JsonProperty("requiresResources") @SerialName("requiresResources")
        var requiresResources: Boolean = false

        @JsonProperty("version") @SerialName("version")
        var version: Int? = null
    }
}

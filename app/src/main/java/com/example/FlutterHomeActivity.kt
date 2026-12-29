package com.example

import android.net.Uri
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import com.example.plugins.PluginHostController
import com.sixtyfourtv.cloudstream.runtime.PluginSectionKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect

/**
 * Flutter add-to-app host. The legacy Compose MainActivity remains available as a fallback.
 * CS3 work is delegated to the same PluginHostController instance used by IPTVViewModel.
 */
class FlutterHomeActivity : FlutterActivity() {
    companion object {
        private const val METHOD_CHANNEL = "com.sixtyfourtv/64tv_cs3"
        private const val EVENT_CHANNEL = "com.sixtyfourtv/64tv_cs3/events"
        private const val CONTRACT_VERSION = 1
    }

    private val bridgeScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val pluginHost: PluginHostController
        get() = (application as SoloIPTVApplication).pluginHostController
    private var eventJob: Job? = null

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, METHOD_CHANNEL)
            .setMethodCallHandler(::handleBridgeCall)
        EventChannel(flutterEngine.dartExecutor.binaryMessenger, EVENT_CHANNEL)
            .setStreamHandler(object : EventChannel.StreamHandler {
                override fun onListen(arguments: Any?, events: EventChannel.EventSink?) {
                    eventJob?.cancel()
                    if (events == null) return
                    eventJob = bridgeScope.launch {
                        pluginHost.registry.collect { snapshot ->
                            events.success(
                                mapOf(
                                    "version" to CONTRACT_VERSION,
                                    "type" to "registryChanged",
                                    "payload" to mapOf(
                                        "pluginCount" to snapshot.plugins.size,
                                        "enabledCount" to snapshot.plugins.count { it.enabled }
                                    )
                                )
                            )
                        }
                    }
                }

                override fun onCancel(arguments: Any?) {
                    eventJob?.cancel()
                    eventJob = null
                }
            })
    }

    private fun handleBridgeCall(call: MethodCall, result: MethodChannel.Result) {
        val args = call.arguments as? Map<*, *> ?: emptyMap<Any, Any>()
        val requestId = args["requestId"]?.toString().orEmpty()
        val version = (args["version"] as? Number)?.toInt()
        if (version != CONTRACT_VERSION) {
            result.success(envelope(requestId, false, errorCode = "UNSUPPORTED_BRIDGE_VERSION",
                message = "Unsupported CS3 bridge contract version."))
            return
        }

        bridgeScope.launch {
            try {
                val data: Map<String, Any?> = when (call.method) {
                    "getRuntimeStatus" -> mapOf(
                        "ready" to true,
                        "pluginCount" to pluginHost.registry.value.plugins.size,
                        "classpath" to pluginHost.runtimeClasspathReport()
                    )
                    "listInstalledPlugins" -> mapOf(
                        "plugins" to pluginHost.registry.value.plugins.map { plugin ->
                            mapOf(
                                "pluginId" to plugin.pluginId,
                                "name" to plugin.displayName,
                                "enabled" to plugin.enabled,
                                "hasSignature" to plugin.hasSignature,
                                "unsignedApproved" to plugin.userApprovedUnsigned,
                                "sha256" to plugin.sha256,
                                "assignedSections" to plugin.assignedSections.map { it.name },
                                "detectedSections" to plugin.detectedSections.map { it.name },
                                "missingDependencies" to plugin.missingDependencies,
                                "lastError" to plugin.lastError
                            )
                        }
                    )
                    "addPluginFromUrl" -> {
                        val url = args["url"]?.toString().orEmpty()
                        require(url.isNotBlank()) { "URL is required." }
                        mapOf("message" to pluginHost.connectAndAddUrl(url).getOrThrow())
                    }
                    "addPluginFromFile" -> {
                        val uri = Uri.parse(args["uri"]?.toString().orEmpty())
                        val imported = pluginHost.importLocalCs3(uri).getOrThrow()
                        mapOf(
                            "pluginId" to imported.first.pluginId,
                            "name" to imported.first.displayName,
                            "sha256" to imported.second.sha256,
                            "hasSignature" to imported.second.hasSignature
                        )
                    }
                    "removePlugin" -> {
                        pluginHost.deletePlugin(args["pluginId"]?.toString().orEmpty())
                        mapOf("removed" to true)
                    }
                    "setPluginEnabled" -> {
                        val id = args["pluginId"]?.toString().orEmpty()
                        val enabled = args["enabled"] as? Boolean ?: false
                        mapOf("message" to pluginHost.setPluginEnabled(id, enabled).getOrThrow())
                    }
                    "refreshPlugin" -> {
                        val id = args["pluginId"]?.toString().orEmpty()
                        pluginHost.retryPlugin(id)
                        mapOf("requested" to true, "pluginId" to id)
                    }
                    "getPluginSections" -> {
                        val plugin = pluginHost.registry.value.plugins.firstOrNull {
                            it.pluginId == args["pluginId"]?.toString()
                        } ?: error("Plugin not found.")
                        mapOf(
                            "assigned" to plugin.assignedSections.map { it.name },
                            "detected" to plugin.detectedSections.map { it.name }
                        )
                    }
                    "setPluginRouting" -> {
                        val id = args["pluginId"]?.toString().orEmpty()
                        val sections = (args["sections"] as? List<*>)?.mapNotNull {
                            runCatching { PluginSectionKey.valueOf(it.toString().uppercase()) }.getOrNull()
                        }?.toSet().orEmpty()
                        mapOf("message" to pluginHost.updatePluginRouting(id, sections).getOrThrow())
                    }
                    "approveUnsignedPlugin" -> {
                        val id = args["pluginId"]?.toString().orEmpty()
                        val approved = args["approved"] as? Boolean ?: false
                        mapOf("message" to pluginHost.approveUnsignedPlugin(id, approved).getOrThrow())
                    }
                    "getHomePage" -> {
                        val section = sectionFrom(args["section"]?.toString())
                        val items = if (section == PluginSectionKey.LIVE) {
                            pluginHost.buildLiveSections().flatMap { liveSection ->
                                val loaded = liveSection.state as? com.example.data.AddonChannelLoadState.Loaded
                                loaded?.items.orEmpty().map(::reflectiveWireMap)
                            }
                        } else {
                            pluginHost.buildMediaModels(section).map(::reflectiveWireMap)
                        }
                        mapOf("items" to items)
                    }
                    "loadMediaDetails" -> {
                        val detail = pluginHost.resolveSeriesDetails(
                            args["pluginId"]?.toString().orEmpty(),
                            args["itemUrl"]?.toString().orEmpty()
                        ).getOrThrow()
                        mapOf(
                            "details" to mapOf(
                                "pluginId" to detail.pluginId,
                                "itemUrl" to detail.itemUrl,
                                "title" to detail.title,
                                "plot" to detail.plot,
                                "posterUrl" to detail.posterUrl,
                                "backgroundUrl" to detail.backgroundUrl,
                                "year" to detail.year,
                                "rating" to detail.rating?.toDouble(),
                                "tags" to detail.tags,
                                "isAnime" to detail.isAnime
                            )
                        )
                    }
                    "loadEpisodes" -> {
                        val detail = pluginHost.resolveSeriesDetails(
                            args["pluginId"]?.toString().orEmpty(),
                            args["itemUrl"]?.toString().orEmpty()
                        ).getOrThrow()
                        val episodes = detail.seasons.flatMap { (seasonNumber, seasonEpisodes) ->
                            seasonEpisodes.map { episode ->
                                mapOf(
                                    "dataUrl" to episode.dataUrl,
                                    "title" to episode.title,
                                    "season" to seasonNumber,
                                    "episodeNumber" to episode.episodeNumber,
                                    "posterUrl" to episode.posterUrl,
                                    "description" to episode.description,
                                    "rating" to episode.rating?.toDouble(),
                                    "runtimeMinutes" to episode.runtimeMinutes
                                )
                            }
                        }
                        mapOf("episodes" to episodes)
                    }
                    "resolvePlayback" -> {
                        val playback = pluginHost.resolvePlayableLinks(
                            args["pluginId"]?.toString().orEmpty(),
                            args["targetUrl"]?.toString().orEmpty(),
                            args["isEpisode"] as? Boolean ?: false
                        ).getOrThrow()
                        mapOf(
                            "playback" to mapOf(
                                "pluginId" to playback.pluginId,
                                "title" to playback.title,
                                "combinedStreamUrl" to playback.combinedStreamUrl,
                                "primaryUrl" to playback.primaryUrl,
                                "headers" to playback.headers,
                                "isM3u8" to playback.isM3u8,
                                "isDash" to playback.isDash,
                                "serverCount" to playback.serverCount,
                                "subtitles" to playback.subtitles.map { pair ->
                                    mapOf("language" to pair.first, "url" to pair.second)
                                }
                            )
                        )
                    }
                    "getSubtitles" -> {
                        val playback = pluginHost.resolvePlayableLinks(
                            args["pluginId"]?.toString().orEmpty(),
                            args["targetUrl"]?.toString().orEmpty(),
                            false
                        ).getOrThrow()
                        mapOf(
                            "available" to playback.subtitles.isNotEmpty(),
                            "subtitles" to playback.subtitles.map { pair ->
                                mapOf("language" to pair.first, "url" to pair.second)
                            }
                        )
                    }
                    "searchPlugin" -> throw UnsupportedOperationException(
                        "Plugin search has not yet been exposed by the native host."
                    )
                    else -> throw NoSuchElementException("Unknown CS3 bridge method: ${call.method}")
                }
                result.success(envelope(requestId, true, data = data))
            } catch (error: Throwable) {
                result.success(
                    envelope(
                        requestId,
                        false,
                        errorCode = when (error) {
                            is UnsupportedOperationException -> "NOT_IMPLEMENTED"
                            is NoSuchElementException -> "NOT_FOUND"
                            is IllegalArgumentException -> "INVALID_ARGUMENT"
                            else -> "CS3_HOST_ERROR"
                        },
                        message = error.message ?: "CS3 host operation failed."
                    )
                )
            }
        }
    }

    private fun sectionFrom(value: String?): PluginSectionKey = when (value?.uppercase()) {
        "LIVE" -> PluginSectionKey.LIVE
        "MOVIE", "MOVIES" -> PluginSectionKey.MOVIE
        "SERIES", "TV" -> PluginSectionKey.SERIES
        else -> PluginSectionKey.MOVIE
    }

    private fun reflectiveWireMap(value: Any): Map<String, Any?> {
        val names = listOf(
            "id", "pluginId", "title", "name", "description", "overview", "plot", "url", "itemUrl",
            "posterUrl", "backdropUrl", "backgroundUrl", "logoUrl", "category", "categoryName",
            "year", "rating", "streamUrl", "streamVideoUrl", "combinedStreamUrl", "headers",
            "type", "releaseDate", "isEpisode", "season", "episode", "episodeNumber", "dataUrl"
        )
        return names.mapNotNull { name ->
            val getter = "get" + name.replaceFirstChar { it.uppercase() }
            val method = value.javaClass.methods.firstOrNull {
                it.name == getter && it.parameterCount == 0
            } ?: return@mapNotNull null
            val raw = runCatching { method.invoke(value) }.getOrNull() ?: return@mapNotNull null
            val safe = when (raw) {
                is Float -> raw.toDouble()
                is String, is Int, is Long, is Double, is Boolean -> raw
                is Map<*, *> -> raw.entries.associate { it.key.toString() to it.value?.toString() }
                is Iterable<*> -> raw.map { it?.toString() }
                else -> raw.toString()
            }
            name to safe
        }.toMap()
    }

    private fun envelope(
        requestId: String,
        ok: Boolean,
        data: Map<String, Any?> = emptyMap(),
        errorCode: String? = null,
        message: String? = null
    ): Map<String, Any?> = mapOf(
        "version" to CONTRACT_VERSION,
        "requestId" to requestId,
        "ok" to ok,
        "data" to data,
        "errorCode" to errorCode,
        "message" to message
    )

    override fun onDestroy() {
        eventJob?.cancel()
        bridgeScope.cancel()
        super.onDestroy()
    }
}

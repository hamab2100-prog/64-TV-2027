package com.sixtyfourtv.cloudstream.lab

import android.content.Context
import android.util.Log
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.CloudStreamApp
import com.lagradost.cloudstream3.LiveStreamLoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.MovieLoadResponse
import com.lagradost.cloudstream3.plugins.Plugin
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.sixtyfourtv.cloudstream.runtime.AllowedPluginEntry
import com.sixtyfourtv.cloudstream.runtime.CloudStreamCompatibilityAdapter
import com.sixtyfourtv.cloudstream.runtime.Cs3InspectionResult
import com.sixtyfourtv.cloudstream.runtime.Cs3StaticInspector
import com.sixtyfourtv.cloudstream.runtime.RuntimeSecurityPolicy
import dalvik.system.PathClassLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class StreamPlaybackProbeResult(
    val attempted: Boolean,
    val urlRedacted: String,
    val httpCode: Int?,
    val contentType: String?,
    val playlistFormat: String?,
    val reachable: Boolean,
    val note: String
)

data class LabRunReport(
    val archiveRead: Boolean,
    val manifestValid: Boolean,
    val pluginClassName: String?,
    val pluginName: String?,
    val pluginVersion: Int?,
    val sha256: String,
    val hasSignature: Boolean,
    val coreAbiReady: Boolean,
    val oscarAbiReady: Boolean,
    val missingAbiSymbols: List<String>,
    val settingsUiMissingSymbols: List<String>,
    val pluginLoaded: Boolean,
    val pluginInstanceCreated: Boolean,
    val mainApiRegistered: Boolean,
    val mainApiName: String?,
    val supportedTypes: Set<String>,
    val categoriesCount: Int,
    val channelsCount: Int,
    val liveChannelsCount: Int,
    val vodItemsCount: Int,
    val logosCount: Int,
    val sampleChannelTitles: List<String>,
    val streamUrlsFound: Int,
    val firstStreamUrl: String?,
    val firstStreamHeaders: Map<String, String>,
    val headersPresentCount: Int,
    val responseTypesObserved: Set<String>,
    val playbackProbe: StreamPlaybackProbeResult?,
    val externalWarnings: List<String>,
    val errors: List<String>,
    val redactedLogs: List<String>
)

/**
 * Isolated test harness for evaluating **Oscar TV** (`OscarTv.cs3`) inside `CloudStreamPluginLab`.
 *
 * SECURITY NOTICE:
 * `PathClassLoader` + `file.setReadOnly()` satisfies Android 14+ W^X checks ONLY.
 * It is **NOT** a security sandbox — loaded DEX executes under the lab app's own UID.
 * `CloudStreamPluginLab` ships as a separate APK (`com.sixtyfourtv.cloudstream.lab`)
 * with ZERO 64 TV secrets, ZERO Room DB, ZERO Supabase keys, and `allowBackup=false`.
 */
object LabPluginRunner {
    private const val TAG = "CloudStreamLab"

    const val OSCARTV_SOURCE_URL =
        "https://raw.githubusercontent.com/Abodabodd/re-3arabi/builds/OscarTv.cs3"
    const val OSCARTV_PLUGIN_CLASS = "com.oscartv.OscarTvPlugin"
    const val OSCARTV_PLUGIN_NAME = "OscarTv"
    const val KNOWN_OSCARTV_SHA256 =
        "96d38a8600841574b27ea9d2330a43db3ecc64f54b28743a7346d2892c264d93"

    private val defaultAllowlist = listOf(
        AllowedPluginEntry(
            internalName = OSCARTV_PLUGIN_NAME,
            pluginClassName = OSCARTV_PLUGIN_CLASS,
            expectedSha256 = KNOWN_OSCARTV_SHA256,
            apiVersion = RuntimeSecurityPolicy.SUPPORTED_PLUGIN_API_VERSION,
            requireSignature = true
        )
    )

    data class AbiCheckReport(
        val coreReady: Boolean,
        val oscarReady: Boolean,
        val missingSymbols: List<String>,
        val settingsUiMissingSymbols: List<String>
    )

    /**
     * Checks core CloudStream v4.9.1 ABI descriptors AND the exact descriptors
     * statically required by `OscarTv.cs3` for loading and extracting channels/streams.
     * Settings UI-only classes (`PreferenceManager`) are reported separately so they
     * never falsely block headless extraction checks.
     */
    fun checkOscarTvAbi(): AbiCheckReport {
        val coreMissing = mutableListOf<String>()
        val oscarMissing = mutableListOf<String>()
        val settingsMissing = mutableListOf<String>()

        fun check(target: MutableList<String>, label: String, block: () -> Unit) {
            try {
                block()
            } catch (t: Throwable) {
                target.add("$label (${t::class.java.simpleName}: ${t.message})")
            }
        }

        // Core CloudStream v4.9.1 symbols
        check(coreMissing, "MainAPIKt.getJson()") {
            Class.forName("com.lagradost.cloudstream3.MainAPIKt").getMethod("getJson")
        }
        check(coreMissing, "MainAPIKt.getMapper()") {
            Class.forName("com.lagradost.cloudstream3.MainAPIKt").getMethod("getMapper")
        }
        check(coreMissing, "ExtractorApiKt.newExtractorLink") {
            Class.forName("com.lagradost.cloudstream3.utils.ExtractorApiKt")
        }
        check(coreMissing, "AppUtils.toJson(Object)") {
            Class.forName("com.lagradost.cloudstream3.utils.AppUtils").getMethod("toJson", Any::class.java)
        }
        check(coreMissing, "ArchComponentExtKt.logError(Throwable)") {
            Class.forName("com.lagradost.cloudstream3.mvvm.ArchComponentExtKt")
                .getMethod("logError", Throwable::class.java)
        }
        check(coreMissing, "ExtractorLink.setHeaders(Map)") {
            Class.forName("com.lagradost.cloudstream3.utils.ExtractorLink")
                .getMethod("setHeaders", Map::class.java)
        }
        check(coreMissing, "ExtractorLink.setQuality(int)") {
            Class.forName("com.lagradost.cloudstream3.utils.ExtractorLink")
                .getMethod("setQuality", Int::class.javaPrimitiveType)
        }
        check(coreMissing, "LiveStreamLoadResponse.setPlot/setPosterUrl") {
            val c = Class.forName("com.lagradost.cloudstream3.LiveStreamLoadResponse")
            c.getMethod("setPlot", String::class.java)
            c.getMethod("setPosterUrl", String::class.java)
        }

        // Additional symbols statically required by OscarTv.cs3 extraction path
        check(oscarMissing, "MainActivityKt.getApp(): nicehttp.Requests") {
            val m = Class.forName("com.lagradost.cloudstream3.MainActivityKt").getMethod("getApp")
            check(m.returnType.name == "com.lagradost.nicehttp.Requests") { "Unexpected return ${m.returnType}" }
        }
        check(oscarMissing, "nicehttp.Requests.get\$default (16 params)") {
            val m = Class.forName("com.lagradost.nicehttp.Requests").methods
                .first { it.name == "get\$default" }
            check(m.parameterCount == 16) { "Expected 16 params, got ${m.parameterCount}" }
        }
        check(oscarMissing, "nicehttp.Requests.post\$default (20 params)") {
            val m = Class.forName("com.lagradost.nicehttp.Requests").methods
                .first { it.name == "post\$default" }
            check(m.parameterCount == 20) { "Expected 20 params, got ${m.parameterCount}" }
        }
        check(oscarMissing, "nicehttp.NiceResponse.getBody(): ResponseBody") {
            val m = Class.forName("com.lagradost.nicehttp.NiceResponse").getMethod("getBody")
            check(m.returnType.name == "okhttp3.ResponseBody") { "Unexpected return ${m.returnType}" }
        }
        check(oscarMissing, "MainAPIKt.mainPageOf(Pair[])") {
            Class.forName("com.lagradost.cloudstream3.MainAPIKt")
                .getMethod("mainPageOf", Class.forName("[Lkotlin.Pair;"))
        }
        check(oscarMissing, "MainAPIKt.newSearchResponseList(List, Boolean)") {
            Class.forName("com.lagradost.cloudstream3.MainAPIKt")
                .getMethod("newSearchResponseList", List::class.java, Boolean::class.javaObjectType)
        }
        check(oscarMissing, "MainAPIKt.newEpisode(MainAPI, Object, Function1)") {
            Class.forName("com.lagradost.cloudstream3.MainAPIKt")
                .getMethod("newEpisode", MainAPI::class.java, Any::class.java, Function1::class.java)
        }
        check(oscarMissing, "MainAPIKt.newMovieSearchResponse\$default") {
            Class.forName("com.lagradost.cloudstream3.MainAPIKt").methods
                .first { it.name == "newMovieSearchResponse\$default" }
        }
        check(oscarMissing, "MainAPIKt.newTvSeriesSearchResponse\$default") {
            Class.forName("com.lagradost.cloudstream3.MainAPIKt").methods
                .first { it.name == "newTvSeriesSearchResponse\$default" }
        }
        check(oscarMissing, "MainAPIKt.newAnimeSearchResponse\$default") {
            Class.forName("com.lagradost.cloudstream3.MainAPIKt").methods
                .first { it.name == "newAnimeSearchResponse\$default" }
        }
        check(oscarMissing, "MainAPIKt.newTvSeriesLoadResponse") {
            Class.forName("com.lagradost.cloudstream3.MainAPIKt").methods
                .first { it.name == "newTvSeriesLoadResponse" }
        }
        check(oscarMissing, "com.lagradost.cloudstream3.Actor") {
            Class.forName("com.lagradost.cloudstream3.Actor")
                .getConstructor(String::class.java, String::class.java)
        }
        check(oscarMissing, "com.lagradost.cloudstream3.ActorData (6-arg default ctor)") {
            val defaultMarker = Class.forName("kotlin.jvm.internal.DefaultConstructorMarker")
            Class.forName("com.lagradost.cloudstream3.ActorData").getConstructor(
                Class.forName("com.lagradost.cloudstream3.Actor"),
                Class.forName("com.lagradost.cloudstream3.ActorRole"),
                String::class.java,
                Class.forName("com.lagradost.cloudstream3.Actor"),
                Int::class.javaPrimitiveType,
                defaultMarker
            )
        }
        check(oscarMissing, "com.lagradost.cloudstream3.Score.Companion.from10(Float)") {
            Class.forName("com.lagradost.cloudstream3.Score\$Companion")
                .getMethod("from10", Float::class.javaObjectType)
        }
        check(oscarMissing, "com.lagradost.cloudstream3.Episode") {
            Class.forName("com.lagradost.cloudstream3.Episode")
        }
        check(oscarMissing, "com.lagradost.cloudstream3.ErrorLoadingException") {
            Class.forName("com.lagradost.cloudstream3.ErrorLoadingException")
                .getConstructor(String::class.java)
        }
        check(oscarMissing, "com.lagradost.cloudstream3.MovieSearchResponse") {
            Class.forName("com.lagradost.cloudstream3.MovieSearchResponse")
        }
        check(oscarMissing, "com.lagradost.cloudstream3.TvSeriesSearchResponse") {
            Class.forName("com.lagradost.cloudstream3.TvSeriesSearchResponse")
        }
        check(oscarMissing, "com.lagradost.cloudstream3.AnimeSearchResponse") {
            Class.forName("com.lagradost.cloudstream3.AnimeSearchResponse")
        }
        check(oscarMissing, "com.lagradost.cloudstream3.TvSeriesLoadResponse") {
            Class.forName("com.lagradost.cloudstream3.TvSeriesLoadResponse")
        }
        check(oscarMissing, "com.lagradost.cloudstream3.SearchResponseList") {
            Class.forName("com.lagradost.cloudstream3.SearchResponseList")
        }

        // Required by OscarTvProvider.<init>() / getMainPage() / OscarTvPlugin / OscarTvSettings
        check(oscarMissing, "androidx.preference.PreferenceManager") {
            Class.forName("androidx.preference.PreferenceManager")
        }
        check(oscarMissing, "androidx.fragment.app.FragmentActivity") {
            Class.forName("androidx.fragment.app.FragmentActivity")
        }
        check(oscarMissing, "com.google.android.material.bottomsheet.BottomSheetDialogFragment") {
            Class.forName("com.google.android.material.bottomsheet.BottomSheetDialogFragment")
        }

        val allMissing = coreMissing + oscarMissing
        return AbiCheckReport(
            coreReady = coreMissing.isEmpty(),
            oscarReady = allMissing.isEmpty(),
            missingSymbols = allMissing,
            settingsUiMissingSymbols = settingsMissing
        )
    }

    suspend fun inspectAndOptionallyRun(
        context: Context,
        cs3Bytes: ByteArray,
        allowUnsignedLabExecution: Boolean = false,
        expectedSha256Override: String? = null,
        maxChannelsToProbe: Int = 2,
        probePlaybackHttp: Boolean = true
    ): LabRunReport = withContext(Dispatchers.IO) {
        val logs = mutableListOf<String>()
        val errors = mutableListOf<String>()
        val warnings = mutableListOf(
            "PathClassLoader + setReadOnly() is NOT a sandbox. Lab APK holds no 64 TV secrets/DB."
        )

        fun logInfo(msg: String) {
            val safe = LabLogSanitizer.redact(msg)
            logs.add(safe)
            try {
                Log.i(TAG, safe)
            } catch (_: Throwable) {
                // JVM unit test fallback where android.util.Log is stubbed.
            }
        }

        val inspection: Cs3InspectionResult = Cs3StaticInspector.inspectBytes(cs3Bytes)
        logInfo("Read archive: size=${inspection.sizeBytes}B valid=${inspection.isValidArchive} sha256=${inspection.sha256}")

        val manifest = inspection.manifest
        val manifestValid = inspection.isValidArchive &&
            inspection.hasValidDex &&
            manifest != null &&
            !manifest.pluginClassName.isNullOrBlank()

        if (!manifestValid) {
            errors.add(inspection.error ?: "Invalid .cs3 manifest or DEX header")
            return@withContext baseReport(
                inspection = inspection,
                coreAbiReady = false,
                oscarAbiReady = false,
                missingAbiSymbols = emptyList(),
                settingsUiMissingSymbols = emptyList(),
                warnings = warnings,
                errors = errors,
                logs = logs
            )
        }

        logInfo(
            "Manifest: name=${manifest!!.name} class=${manifest.pluginClassName} " +
                "version=${manifest.version} requiresResources=${manifest.requiresResources} " +
                "signed=${inspection.hasSignature}"
        )

        val abi = checkOscarTvAbi()
        if (!abi.oscarReady) {
            logInfo("Oscar TV ABI check found ${abi.missingSymbols.size} missing symbol(s)")
            abi.missingSymbols.forEach { sym ->
                errors.add("Missing ABI: $sym")
            }
        } else {
            logInfo("Oscar TV extraction-path ABI preflight passed")
        }
        if (abi.settingsUiMissingSymbols.isNotEmpty()) {
            warnings.add("Settings UI only (not needed for extraction): ${abi.settingsUiMissingSymbols.joinToString()}")
        }

        val effectiveAllowlist = if (!expectedSha256Override.isNullOrBlank()) {
            listOf(
                AllowedPluginEntry(
                    internalName = manifest.name.orEmpty(),
                    pluginClassName = manifest.pluginClassName.orEmpty(),
                    expectedSha256 = expectedSha256Override.trim(),
                    requireSignature = !allowUnsignedLabExecution
                )
            )
        } else if (allowUnsignedLabExecution) {
            defaultAllowlist.map { it.copy(requireSignature = false) }
        } else {
            defaultAllowlist
        }

        val policyDecision = RuntimeSecurityPolicy(effectiveAllowlist).evaluate(inspection)
        if (!policyDecision.allowed) {
            policyDecision.reasons.forEach { reason ->
                errors.add(reason)
                logInfo("Policy blocked load: $reason")
            }
            return@withContext baseReport(
                inspection = inspection,
                coreAbiReady = abi.coreReady,
                oscarAbiReady = abi.oscarReady,
                missingAbiSymbols = abi.missingSymbols,
                settingsUiMissingSymbols = abi.settingsUiMissingSymbols,
                warnings = warnings,
                errors = errors,
                logs = logs
            )
        }

        if (!allowUnsignedLabExecution && !inspection.hasSignature) {
            errors.add("Unsigned plugin refused.")
            return@withContext baseReport(
                inspection = inspection,
                coreAbiReady = abi.coreReady,
                oscarAbiReady = abi.oscarReady,
                missingAbiSymbols = abi.missingSymbols,
                settingsUiMissingSymbols = abi.settingsUiMissingSymbols,
                warnings = warnings,
                errors = errors,
                logs = logs
            )
        }

        if (!abi.oscarReady) {
            errors.add("Cannot load OscarTv.cs3 until required ABI dependencies are provided.")
            return@withContext baseReport(
                inspection = inspection,
                coreAbiReady = abi.coreReady,
                oscarAbiReady = false,
                missingAbiSymbols = abi.missingSymbols,
                settingsUiMissingSymbols = abi.settingsUiMissingSymbols,
                warnings = warnings,
                errors = errors,
                logs = logs
            )
        }

        val isAndroidRuntime = try {
            System.getProperty("java.vm.name")?.contains("Dalvik", ignoreCase = true) == true
        } catch (_: Throwable) {
            false
        }
        if (!isAndroidRuntime) {
            errors.add("Non-Android JVM detected: Dalvik/ART is required to execute classes.dex via PathClassLoader.")
            return@withContext baseReport(
                inspection = inspection,
                coreAbiReady = abi.coreReady,
                oscarAbiReady = abi.oscarReady,
                missingAbiSymbols = abi.missingSymbols,
                settingsUiMissingSymbols = abi.settingsUiMissingSymbols,
                warnings = warnings,
                errors = errors,
                logs = logs
            )
        }

        var loadedFile: File? = null
        var pluginInstance: Plugin? = null
        try {
            val pluginDir = File(context.codeCacheDir, "cs3_lab").apply { mkdirs() }
            loadedFile = File(pluginDir, "${inspection.sha256.take(12)}.cs3")
            loadedFile.writeBytes(cs3Bytes)
            // Required on Android 14+ (targetSdk >= 34) for dynamic code loading; NOT a security sandbox.
            loadedFile.setReadOnly()

            CloudStreamApp.context = context.applicationContext
            APIHolder.clearAllForTest()

            val classLoader = PathClassLoader(loadedFile.absolutePath, context.classLoader)
            val pluginClass = classLoader.loadClass(manifest.pluginClassName!!)
            pluginInstance = pluginClass.getDeclaredConstructor().newInstance() as Plugin
            pluginInstance.filename = loadedFile.name
            logInfo("Plugin instance created: ${pluginClass.name}")

            pluginInstance.load(context.applicationContext)
            logInfo("Plugin.load(context) completed; registered providers=${APIHolder.allProviders.size}")

            val api = APIHolder.allProviders.firstOrNull()
            if (api == null) {
                errors.add("Plugin loaded but did not register any MainAPI provider.")
                return@withContext baseReport(
                    inspection = inspection,
                    coreAbiReady = abi.coreReady,
                    oscarAbiReady = abi.oscarReady,
                    missingAbiSymbols = abi.missingSymbols,
                    settingsUiMissingSymbols = abi.settingsUiMissingSymbols,
                    pluginLoaded = true,
                    pluginInstanceCreated = true,
                    warnings = warnings,
                    errors = errors,
                    logs = logs
                )
            }

            val probe = executeProviderProbe(api, maxChannelsToProbe, ::logInfo)
            val playbackProbe = if (probePlaybackHttp && !probe.firstStreamUrl.isNullOrBlank()) {
                probeStreamReachability(probe.firstStreamUrl, probe.firstStreamHeaders)
            } else {
                null
            }

            return@withContext LabRunReport(
                archiveRead = true,
                manifestValid = true,
                pluginClassName = manifest.pluginClassName,
                pluginName = manifest.name,
                pluginVersion = manifest.version,
                sha256 = inspection.sha256,
                hasSignature = inspection.hasSignature,
                coreAbiReady = abi.coreReady,
                oscarAbiReady = abi.oscarReady,
                missingAbiSymbols = abi.missingSymbols,
                settingsUiMissingSymbols = abi.settingsUiMissingSymbols,
                pluginLoaded = true,
                pluginInstanceCreated = true,
                mainApiRegistered = true,
                mainApiName = api.name,
                supportedTypes = api.supportedTypes.map { it.name }.toSet(),
                categoriesCount = probe.categoriesCount,
                channelsCount = probe.channelsCount,
                liveChannelsCount = probe.liveChannelsCount,
                vodItemsCount = probe.vodItemsCount,
                logosCount = probe.logosCount,
                sampleChannelTitles = probe.sampleChannelTitles,
                streamUrlsFound = probe.streamUrlsFound,
                firstStreamUrl = probe.firstStreamUrl,
                firstStreamHeaders = probe.firstStreamHeaders,
                headersPresentCount = probe.headersPresentCount,
                responseTypesObserved = probe.responseTypesObserved,
                playbackProbe = playbackProbe,
                externalWarnings = warnings,
                errors = probe.errors,
                redactedLogs = logs
            )
        } catch (t: Throwable) {
            val safeErr = LabLogSanitizer.redact("${t::class.java.name}: ${t.message}")
            errors.add(safeErr)
            logInfo("Execution error: $safeErr")
            return@withContext baseReport(
                inspection = inspection,
                coreAbiReady = abi.coreReady,
                oscarAbiReady = abi.oscarReady,
                missingAbiSymbols = abi.missingSymbols,
                settingsUiMissingSymbols = abi.settingsUiMissingSymbols,
                pluginLoaded = pluginInstance != null,
                pluginInstanceCreated = pluginInstance != null,
                mainApiRegistered = APIHolder.allProviders.isNotEmpty(),
                warnings = warnings,
                errors = errors,
                logs = logs
            )
        } finally {
            runCatching { pluginInstance?.beforeUnload() }
            APIHolder.clearAllForTest()
            CloudStreamApp.clearContext()
            loadedFile?.delete()
        }
    }

    data class ProviderProbeResult(
        val categoriesCount: Int,
        val channelsCount: Int,
        val liveChannelsCount: Int,
        val vodItemsCount: Int,
        val logosCount: Int,
        val sampleChannelTitles: List<String>,
        val streamUrlsFound: Int,
        val firstStreamUrl: String?,
        val firstStreamHeaders: Map<String, String>,
        val headersPresentCount: Int,
        val responseTypesObserved: Set<String>,
        val errors: List<String>
    )

    suspend fun executeProviderProbe(
        api: MainAPI,
        maxChannelsToProbe: Int = 2,
        logger: (String) -> Unit = {}
    ): ProviderProbeResult {
        val probeErrors = mutableListOf<String>()
        val responseTypes = linkedSetOf<String>()
        var categoriesCount = 0
        var channelsCount = 0
        var liveChannelsCount = 0
        var vodItemsCount = 0
        var logosCount = 0
        var streamUrlsFound = 0
        var headersPresentCount = 0
        var firstUrl: String? = null
        var firstHeaders: Map<String, String> = emptyMap()
        val sampleTitles = mutableListOf<String>()
        val allItems = mutableListOf<com.lagradost.cloudstream3.SearchResponse>()

        try {
            val requests = if (api.mainPage.isNotEmpty()) {
                api.mainPage.map { MainPageRequest(it.name, it.data, it.horizontalImages) }
            } else {
                listOf(MainPageRequest("Default", ""))
            }

            for (req in requests) {
                val home = api.getMainPage(1, req)
                if (home == null) {
                    probeErrors.add("getMainPage returned null for '${req.name}'")
                    continue
                }
                categoriesCount += home.items.size
                val items = home.items.flatMap { it.list }
                allItems.addAll(items)
            }

            channelsCount = allItems.size
            liveChannelsCount = allItems.count { it.type == com.lagradost.cloudstream3.TvType.Live }
            vodItemsCount = channelsCount - liveChannelsCount
            logosCount = allItems.count { !it.posterUrl.isNullOrBlank() }
            sampleTitles.addAll(
                allItems.sortedByDescending { it.type == com.lagradost.cloudstream3.TvType.Live }
                    .take(8)
                    .map { "[${it.type?.name ?: "?"}] ${it.name}" }
            )
            logger(
                "getMainPage: categories=$categoriesCount total=$channelsCount " +
                    "live=$liveChannelsCount vod=$vodItemsCount logos=$logosCount"
            )

            // Prefer probing live channels first when available so movies/series are not mixed in
            val probeTargets = allItems
                .sortedByDescending { it.type == com.lagradost.cloudstream3.TvType.Live }
                .take(maxChannelsToProbe)

            for (item in probeTargets) {
                val loadRes = api.load(item.url)
                if (loadRes == null) {
                    probeErrors.add("load() returned null for ${item.name}")
                    continue
                }
                responseTypes.add(loadRes::class.java.simpleName)
                val dataUrl = when (loadRes) {
                    is MovieLoadResponse -> loadRes.dataUrl
                    is LiveStreamLoadResponse -> loadRes.dataUrl
                    else -> loadRes.url
                }
                val links = mutableListOf<ExtractorLink>()
                api.loadLinks(dataUrl, false, {}, { links.add(it) })
                streamUrlsFound += links.count { it.url.isNotBlank() }
                headersPresentCount += links.count { it.getAllHeaders().isNotEmpty() }

                if (firstUrl == null) {
                    val best = links.filter { it.url.isNotBlank() }.maxByOrNull { it.quality }
                    if (best != null) {
                        firstUrl = best.url
                        firstHeaders = best.getAllHeaders()
                    }
                }

                val adapted = CloudStreamCompatibilityAdapter.adaptLoadResponse(loadRes, api.name, links)
                logger("Probed '${adapted.title}': category=${adapted.category} servers=${adapted.serverCount}")
            }
        } catch (t: Throwable) {
            val safe = LabLogSanitizer.redact("${t::class.java.simpleName}: ${t.message}")
            probeErrors.add(safe)
            logger("Probe error: $safe")
        }

        return ProviderProbeResult(
            categoriesCount = categoriesCount,
            channelsCount = channelsCount,
            liveChannelsCount = liveChannelsCount,
            vodItemsCount = vodItemsCount,
            logosCount = logosCount,
            sampleChannelTitles = sampleTitles,
            streamUrlsFound = streamUrlsFound,
            firstStreamUrl = firstUrl,
            firstStreamHeaders = firstHeaders,
            headersPresentCount = headersPresentCount,
            responseTypesObserved = responseTypes,
            errors = probeErrors
        )
    }

    /**
     * Performs a bounded HTTP GET probe against an extracted stream URL using its
     * returned headers to verify reachability and manifest format (`HLS` / `DASH`).
     */
    fun probeStreamReachability(
        rawUrl: String,
        headers: Map<String, String>
    ): StreamPlaybackProbeResult {
        val redactedUrl = LabLogSanitizer.redact(rawUrl)
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(rawUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                instanceFollowRedirects = true
                setRequestProperty("Range", "bytes=0-2047")
                headers.forEach { (k, v) ->
                    if (k.isNotBlank() && v.isNotBlank()) {
                        setRequestProperty(k, v)
                    }
                }
            }
            val code = conn.responseCode
            val contentType = conn.contentType
            val sample = runCatching {
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                stream?.bufferedReader()?.use { reader ->
                    val buf = CharArray(512)
                    val len = reader.read(buf)
                    if (len > 0) String(buf, 0, len) else ""
                }.orEmpty()
            }.getOrDefault("")
            val format = when {
                sample.contains("#EXTM3U") -> "HLS"
                sample.contains("<MPD") -> "DASH"
                contentType?.contains("mpegurl", true) == true -> "HLS"
                contentType?.contains("dash", true) == true -> "DASH"
                contentType?.contains("video/", true) == true -> "VIDEO"
                else -> null
            }
            val ok = code in 200..299
            StreamPlaybackProbeResult(
                attempted = true,
                urlRedacted = redactedUrl,
                httpCode = code,
                contentType = contentType,
                playlistFormat = format,
                reachable = ok,
                note = if (ok) "HTTP $code (${format ?: "unknown format"})" else "HTTP $code"
            )
        } catch (t: Throwable) {
            StreamPlaybackProbeResult(
                attempted = true,
                urlRedacted = redactedUrl,
                httpCode = null,
                contentType = null,
                playlistFormat = null,
                reachable = false,
                note = LabLogSanitizer.redact("${t::class.java.simpleName}: ${t.message}")
            )
        } finally {
            conn?.disconnect()
        }
    }

    private fun baseReport(
        inspection: Cs3InspectionResult,
        coreAbiReady: Boolean,
        oscarAbiReady: Boolean,
        missingAbiSymbols: List<String>,
        settingsUiMissingSymbols: List<String>,
        pluginLoaded: Boolean = false,
        pluginInstanceCreated: Boolean = false,
        mainApiRegistered: Boolean = false,
        warnings: List<String>,
        errors: List<String>,
        logs: List<String>
    ): LabRunReport {
        val manifest = inspection.manifest
        return LabRunReport(
            archiveRead = inspection.isValidArchive,
            manifestValid = inspection.isValidArchive && inspection.hasValidDex && manifest != null,
            pluginClassName = manifest?.pluginClassName,
            pluginName = manifest?.name,
            pluginVersion = manifest?.version,
            sha256 = inspection.sha256,
            hasSignature = inspection.hasSignature,
            coreAbiReady = coreAbiReady,
            oscarAbiReady = oscarAbiReady,
            missingAbiSymbols = missingAbiSymbols,
            settingsUiMissingSymbols = settingsUiMissingSymbols,
            pluginLoaded = pluginLoaded,
            pluginInstanceCreated = pluginInstanceCreated,
            mainApiRegistered = mainApiRegistered,
            mainApiName = APIHolder.allProviders.firstOrNull()?.name,
            supportedTypes = APIHolder.allProviders.firstOrNull()?.supportedTypes
                ?.map { it.name }?.toSet() ?: emptySet(),
            categoriesCount = 0,
            channelsCount = 0,
            liveChannelsCount = 0,
            vodItemsCount = 0,
            logosCount = 0,
            sampleChannelTitles = emptyList(),
            streamUrlsFound = 0,
            firstStreamUrl = null,
            firstStreamHeaders = emptyMap(),
            headersPresentCount = 0,
            responseTypesObserved = emptySet(),
            playbackProbe = null,
            externalWarnings = warnings,
            errors = errors,
            redactedLogs = logs
        )
    }
}

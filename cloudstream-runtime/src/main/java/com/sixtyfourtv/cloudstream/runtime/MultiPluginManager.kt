package com.sixtyfourtv.cloudstream.runtime

import android.content.Context
import android.content.res.AssetManager
import android.content.res.Resources
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.CloudStreamApp
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.MovieLoadResponse
import com.lagradost.cloudstream3.LiveStreamLoadResponse
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.TvSeriesLoadResponse
import com.lagradost.cloudstream3.TvSeriesSearchResponse
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.plugins.BasePlugin
import com.lagradost.cloudstream3.plugins.Plugin
import com.lagradost.cloudstream3.utils.ExtractorLink
import dalvik.system.PathClassLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Abstraction for instantiating [MainAPI] provider(s) for a registered plugin.
 * Production Android hosts use [AndroidCs3ProviderLoader]; JVM unit tests inject fakes.
 */
fun interface PluginProviderLoader {
    suspend fun loadProviders(record: RegisteredPluginRecord): List<MainAPI>
}

/**
 * Production Android `.cs3` loader using `PathClassLoader` on a read-only DEX copy.
 *
 * SECURITY NOTICE:
 * Calling `setReadOnly()` before `PathClassLoader` satisfies Android 14+ W^X enforcement only.
 * It is **NOT** a security sandbox. Loaded DEX executes with full host app privileges.
 */
class AndroidCs3ProviderLoader(
    private val context: Context,
    private val dexWorkDir: File,
    private val logger: (String) -> Unit = {}
) : PluginProviderLoader {

    private val registrationMutex = Mutex()
    private val loadedPlugins = ConcurrentHashMap<String, BasePlugin>()
    private val pluginAssetManagers = ConcurrentHashMap<String, AssetManager>()

    override suspend fun loadProviders(record: RegisteredPluginRecord): List<MainAPI> =
        withContext(Dispatchers.IO) {
            val file = File(record.localFilePath)
            if (!file.exists() || !file.isFile) {
                throw IllegalStateException("CS3 file missing on disk for plugin '${record.displayName}'")
            }
            val bytes = file.readBytes()
            val inspection = Cs3StaticInspector.inspectBytes(bytes)
            if (!inspection.isValidArchive || !inspection.hasValidDex) {
                throw IllegalStateException(
                    "Invalid CS3 archive: ${inspection.error ?: "missing valid classes.dex"}"
                )
            }
            val manifest = inspection.manifest
                ?: throw IllegalStateException("Missing or invalid manifest.json")
            if (manifest.requiresResources &&
                inspection.entries.none { it.removePrefix("./") == "resources.arsc" }
            ) {
                throw IllegalStateException(
                    "Plugin declares requiresResources=true but resources.arsc is missing from the CS3 archive"
                )
            }
            if (!inspection.hasSignature &&
                (!record.userApprovedUnsigned || !record.approvedSha256.equals(inspection.sha256, ignoreCase = true))
            ) {
                throw SecurityException(
                    "Plugin signature is not cryptographically verified; explicit approval is required for SHA-256 ${inspection.sha256.take(12)}..."
                )
            }

            val pluginClassName = manifest.pluginClassName?.trim().orEmpty()
            if (pluginClassName.isEmpty()) {
                throw IllegalStateException("manifest.json does not declare pluginClassName")
            }

            if (!dexWorkDir.exists()) dexWorkDir.mkdirs()
            val safeKey = inspection.sha256.take(16)
            val readonlyArchive = File(dexWorkDir, "plugin_${safeKey}.cs3")
            if (!readonlyArchive.exists() || readonlyArchive.length() != bytes.size.toLong()) {
                val tmp = File(dexWorkDir, "plugin_${safeKey}.cs3.tmp")
                tmp.writeBytes(bytes)
                if (readonlyArchive.exists()) {
                    readonlyArchive.setWritable(true)
                    readonlyArchive.delete()
                }
                if (!tmp.renameTo(readonlyArchive)) {
                    readonlyArchive.writeBytes(bytes)
                    tmp.delete()
                }
            }
            readonlyArchive.setReadOnly()

            val optDir = File(dexWorkDir, "opt_${safeKey}").apply { if (!exists()) mkdirs() }
            val classLoader = PathClassLoader(
                readonlyArchive.absolutePath,
                optDir.absolutePath,
                context.classLoader
            )

            // Hold Mutex strictly during Plugin.load(context) to isolate APIHolder mutations.
            registrationMutex.withLock {
                CloudStreamApp.context = context.applicationContext
                APIHolder.unregisterByPlugin(record.pluginId)

                val before = APIHolder.allProviders.toSet()
                val clazz = classLoader.loadClass(pluginClassName)
                val instance = clazz.getDeclaredConstructor().newInstance()
                val plugin = instance as? BasePlugin
                    ?: throw IllegalStateException("$pluginClassName does not extend BasePlugin")
                if (manifest.requiresResources && plugin !is Plugin) {
                    throw IllegalStateException(
                        "هذه الإضافة تعلن requiresResources=true لكنها لا تطبق واجهة CloudStream Plugin اللازمة لربط موارد Android."
                    )
                }
                plugin.filename = record.pluginId
                loadedPlugins[record.pluginId] = plugin

                if (plugin is Plugin && manifest.requiresResources) {
                    val assets = createPluginAssetManager(readonlyArchive)
                    plugin.resources = Resources(
                        assets,
                        context.resources.displayMetrics,
                        context.resources.configuration
                    )
                    pluginAssetManagers.put(record.pluginId, assets)?.let { old ->
                        runCatching { old.close() }
                    }
                }

                // Vavoo exposes multiple regional groups; 64 TV intentionally enables Arabia only.
                VavooRegionPolicy.enforceArabicOnly(context.applicationContext, pluginClassName)

                if (plugin is Plugin) {
                    plugin.load(context.applicationContext)
                } else {
                    plugin.load()
                }

                val after = APIHolder.allProviders.toList()
                val newlyRegistered = after.filter { it !in before }
                newlyRegistered.forEach { api ->
                    api.sourcePlugin = record.pluginId
                    APIHolder.addPluginMapping(api)
                }
                logger(
                    PluginLogSanitizer.redact(
                        "Loaded plugin=${record.pluginId} providers=${newlyRegistered.size} sha=${inspection.sha256.take(12)}"
                    )
                )
                newlyRegistered
            }
        }

    /**
     * Attach the CS3 archive as an Android resource package. The plugin still runs
     * in the host process; this only supplies its packaged Android resources.
     */
    private fun createPluginAssetManager(archive: File): AssetManager {
        val assets = AssetManager::class.java
            .getDeclaredConstructor()
            .apply { isAccessible = true }
            .newInstance()
        try {
            val addAssetPath = AssetManager::class.java
                .getDeclaredMethod("addAssetPath", String::class.java)
                .apply { isAccessible = true }
            val cookie = addAssetPath.invoke(assets, archive.absolutePath) as? Int ?: 0
            if (cookie == 0) {
                throw IllegalStateException("Android rejected the plugin resource archive")
            }
            return assets
        } catch (error: Throwable) {
            runCatching { assets.close() }
            throw IllegalStateException(
                "تعذر إرفاق موارد Android الخاصة بالإضافة: ${error.cause?.message ?: error.message}",
                error
            )
        }
    }

    suspend fun unload(pluginId: String) {
        registrationMutex.withLock {
            val removed = loadedPlugins.remove(pluginId)
            runCatching { removed?.beforeUnload() }
            pluginAssetManagers.remove(pluginId)?.let { assets -> runCatching { assets.close() } }
            APIHolder.unregisterByPlugin(pluginId)
        }
    }
}

/**
 * Generic multi-plugin orchestrator supporting:
 * - Zero plugin-specific hardcoding
 * - Controlled parallelism via [Semaphore]
 * - Per-plugin error isolation via [SupervisorJob]
 * - Mutex-guarded provider registration in [APIHolder]
 * - Immediate cache emission + progressive page-1-first background sync
 * - Deduplication within each plugin and across merged catalog sections
 * - Lazy on-demand series detail & playback link extraction
 */
class MultiPluginManager(
    private val providerLoader: PluginProviderLoader,
    private val cacheStore: PluginCacheStore = InMemoryPluginCacheStore(),
    private val maxConcurrency: Int = 3,
    private val maxPagesPerSection: Int = DEFAULT_MAX_PAGES_PER_SECTION,
    private val onUnload: (suspend (String) -> Unit)? = null,
    private val logger: (String) -> Unit = {}
) {
    companion object {
        const val DEFAULT_MAX_PAGES_PER_SECTION = 100
        private const val SYNC_TAG = "MultiPluginManager"
    }

    private val supervisorJob = SupervisorJob()
    private val scope = CoroutineScope(supervisorJob + Dispatchers.IO)
    private val concurrencySemaphore = Semaphore(maxConcurrency.coerceAtLeast(1))
    private val registerMutex = Mutex()
    private val pluginJobs = ConcurrentHashMap<String, Job>()

    private val activeProviders = ConcurrentHashMap<String, List<MainAPI>>()
    private val activeRecords = ConcurrentHashMap<String, RegisteredPluginRecord>()
    private val itemProviderNames = ConcurrentHashMap<String, String>()

    private val _states = MutableStateFlow<Map<String, PluginRuntimeState>>(emptyMap())
    val states: StateFlow<Map<String, PluginRuntimeState>> = _states.asStateFlow()

    /**
     * Emits immediately when any plugin completes cache hydration, page 1, or full sync.
     */
    private val _catalogVersion = MutableStateFlow(0L)
    val catalogVersion: StateFlow<Long> = _catalogVersion.asStateFlow()

    /**
     * Loads and syncs all enabled plugins concurrently (bounded by [maxConcurrency]).
     * Each plugin runs inside an isolated coroutine so failures never cancel siblings.
     */
    suspend fun syncAll(records: List<RegisteredPluginRecord>) = coroutineScope {
        val enabledIds = records.filter { it.enabled }.map { it.pluginId }.toSet()
        // Remove states for plugins no longer present
        val removed = activeRecords.keys.filter { it !in enabledIds }
        removed.forEach { removePlugin(it) }

        records.map { record ->
            async {
                if (!record.enabled) {
                    markDisabled(record)
                } else {
                    syncPlugin(record)
                }
            }
        }.awaitAll()
    }

    /**
     * Launches a single plugin sync asynchronously and returns the isolated [Job].
     */
    fun launchSyncPlugin(record: RegisteredPluginRecord): Job {
        pluginJobs[record.pluginId]?.cancel()
        val job = scope.launch {
            syncPlugin(record)
        }
        pluginJobs[record.pluginId] = job
        return job
    }

    /**
     * Synchronizes one plugin:
     * 1. Emits cached snapshots immediately (if available) so UI renders with zero wait.
     * 2. Loads providers under [registerMutex] isolation.
     * 3. Fetches **page 1** across all `mainPage` entries and publishes immediately.
     * 4. Fetches pages `2..maxPagesPerSection` in the background with URL dedup and loop guards.
     * 5. Preserves existing cached catalog if network refresh fails.
     */
    suspend fun syncPlugin(record: RegisteredPluginRecord) {
        if (!record.enabled) {
            markDisabled(record)
            return
        }

        val syncStartMs = System.currentTimeMillis()
        activeRecords[record.pluginId] = record

        // Step 1: Hydrate cache immediately before touching network or DEX loader.
        val cachedSections = mutableMapOf<PluginSectionKey, PluginSectionSnapshot>()
        var hadAnyCache = false
        for (section in PluginSectionKey.entries) {
            val env = cacheStore.read(record.pluginId, section, expectedSha256 = record.sha256.ifBlank { null })
            // Only expose a cached catalog when its previous sync reached the end.
            // Page-1-only cache snapshots (commonly 30 items) are intentionally withheld;
            // otherwise users see a misleading partial catalog until background paging finishes.
            if (env != null && env.items.isNotEmpty() && env.syncComplete) {
                hadAnyCache = true
                env.items.forEach { item ->
                    if (item.apiName.isNotBlank() && item.itemUrl.isNotBlank()) {
                        itemProviderNames["${record.pluginId}|${item.itemUrl.trim()}"] = item.apiName
                    }
                }
                cachedSections[section] = PluginSectionSnapshot(
                    pluginId = record.pluginId,
                    pluginName = record.displayName,
                    section = section,
                    items = env.items,
                    stage = PluginLoadStage.CACHED,
                    fromCache = true,
                    syncComplete = env.syncComplete,
                    pagesFetched = env.pagesFetched
                )
            }
        }

        val initialDetected = linkedSetOf<PluginSectionKey>().apply {
            addAll(record.detectedSections)
            addAll(PluginSectionKey.detectFromTvTypes(record.tvTypes))
            addAll(cachedSections.keys)
        }
        updateState(record) { prev ->
            prev.copy(
                stage = if (hadAnyCache) PluginLoadStage.CACHED else PluginLoadStage.LOADING_PAGE_1,
                sections = if (hadAnyCache) cachedSections else prev.sections,
                detectedSections = initialDetected,
                errorMessage = null,
                warningMessage = if (!record.hasSignature && record.sourceType != PluginSourceType.REPOSITORY_ITEM) {
                    SecurityDecision.SANDBOX_WARNING
                } else null,
                telemetry = prev.telemetry.copy(servedFromCache = hadAnyCache)
            )
        }
        if (hadAnyCache) {
            _catalogVersion.update { it + 1 }
        }

        // Step 2: Acquire concurrency permit for provider loading + network sync.
        concurrencySemaphore.withPermit {
            try {
                val loadStart = System.currentTimeMillis()
                val providers = registerMutex.withLock {
                    val loaded = providerLoader.loadProviders(record)
                    loaded.forEach { it.sourcePlugin = record.pluginId }
                    activeProviders[record.pluginId] = loaded
                    loaded
                }
                val loadDuration = System.currentTimeMillis() - loadStart

                if (providers.isEmpty()) {
                    throw IllegalStateException("Plugin registered zero MainAPI providers")
                }

                val runtimeDetectedSections = linkedSetOf<PluginSectionKey>().apply {
                    addAll(initialDetected)
                    providers.forEach { api ->
                        api.supportedTypes.forEach { type ->
                            PluginSectionKey.fromStrictTvType(type)?.let { add(it) }
                        }
                    }
                }
                val sectionBuckets = linkedMapOf<PluginSectionKey, MutableList<PluginCatalogItem>>()
                val sectionSeenUrls = linkedMapOf<PluginSectionKey, MutableSet<String>>()
                val sectionPages = linkedMapOf<PluginSectionKey, Int>()
                var totalDuplicatesDropped = 0
                var partialErrors = 0
                var firstResultMs = 0L
                val stopReasons = mutableListOf<String>()
                // Capture actionable per-request failures for the Admin UI diagnostic report.
                val failureDetails = mutableListOf<String>()

                fun addItem(item: PluginCatalogItem): Boolean {
                    val urlKey = item.itemUrl.trim()
                    if (urlKey.isEmpty()) return false
                    val seen = sectionSeenUrls.getOrPut(item.section) { linkedSetOf() }
                    val dedupKey = "${item.categoryName.trim().lowercase()}|$urlKey|${item.title.trim().lowercase()}"
                    if (!seen.add(dedupKey)) {
                        totalDuplicatesDropped++
                        return false
                    }
                    sectionBuckets.getOrPut(item.section) { mutableListOf() }.add(item)
                    return true
                }

                // Track which (provider, mainPage) still have more pages to fetch.
                data class PageCursor(
                    val api: MainAPI,
                    val request: MainPageRequest,
                    val hasNextAfterPage1: Boolean,
                    val defaultSection: PluginSectionKey
                )

                val remainingCursors = mutableListOf<PageCursor>()

                // Step 3: Fetch PAGE 1 for every mainPage request first and emit immediately.
                for (api in providers) {
                    val fallbackSection = inferFallbackSection(api)
                    val entries = api.mainPage
                    if (entries.isEmpty()) {
                        // Do not assume every plugin declares mainPage or sets hasMainPage=true.
                        // Always try a safe page-1 default request and classify whatever real items come back.
                        val defaultReq = MainPageRequest(api.name, "", false)
                        try {
                            val resp = api.getMainPage(1, defaultReq)
                            if (resp != null) {
                                val added = ingestHomePageResponse(record, api, fallbackSection, resp, ::addItem)
                                if (added > 0 && firstResultMs == 0L) {
                                    firstResultMs = System.currentTimeMillis() - syncStartMs
                                }
                                val touchedSections = resp.items
                                    .flatMap { list ->
                                        list.list.map { classifyItemSection(it, fallbackSection) }
                                    }
                                    .toSet()
                                    .ifEmpty { setOf(fallbackSection) }
                                touchedSections.forEach { sec ->
                                    sectionPages[sec] = (sectionPages[sec] ?: 0) + 1
                                }
                                if (resp.hasNext && maxPagesPerSection > 1) {
                                    remainingCursors.add(
                                        PageCursor(api, defaultReq, true, fallbackSection)
                                    )
                                } else {
                                    stopReasons.add("hasNext=false")
                                }
                            } else {
                                stopReasons.add("null_response")
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            partialErrors++
                            val detail = "PAGE1 provider=${api.name} request=${defaultReq.name}: ${describeFailure(e)}"
                            failureDetails.add(detail)
                            log("$SYNC_TAG plugin=${record.pluginId} $detail")
                        } catch (e: LinkageError) {
                            partialErrors++
                            val detail = "PAGE1_LINKAGE provider=${api.name}: ${describeFailure(e)}"
                            failureDetails.add(detail)
                            log("$SYNC_TAG plugin=${record.pluginId} $detail")
                        }
                        continue
                    }

                    for (entry in entries) {
                        val req = MainPageRequest(entry.name, entry.data, entry.horizontalImages)
                        try {
                            val resp = api.getMainPage(1, req)
                            if (resp != null) {
                                val added = ingestHomePageResponse(record, api, fallbackSection, resp, ::addItem)
                                if (added > 0 && firstResultMs == 0L) {
                                    firstResultMs = System.currentTimeMillis() - syncStartMs
                                }
                                val touchedSections = resp.items
                                    .flatMap { list ->
                                        list.list.map { classifyItemSection(it, fallbackSection) }
                                    }
                                    .toSet()
                                    .ifEmpty { setOf(fallbackSection) }
                                touchedSections.forEach { sec ->
                                    sectionPages[sec] = (sectionPages[sec] ?: 0) + 1
                                }
                                if (resp.hasNext && maxPagesPerSection > 1) {
                                    remainingCursors.add(PageCursor(api, req, true, fallbackSection))
                                } else {
                                    stopReasons.add("hasNext=false")
                                }
                            } else {
                                stopReasons.add("null_response")
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            // Vavoo's Arabia category can fail when its category-specific response
                            // omits the expected JSON "items" array. Retry once through the provider's
                            // default page request; VavooRegionPolicy still limits its data to Arabia.
                            var recoveredByDefaultRequest = false
                            var fallbackFailure: String? = null
                            if (api.name.equals("Vavoo", ignoreCase = true) && isMissingItemsJsonError(e)) {
                                try {
                                    val fallbackRequest = MainPageRequest(api.name, "", false)
                                    val fallbackResponse = api.getMainPage(1, fallbackRequest)
                                    if (fallbackResponse != null) {
                                        val hasProviderItems = fallbackResponse.items.any { it.list.isNotEmpty() }
                                        ingestHomePageResponse(record, api, fallbackSection, fallbackResponse, ::addItem)
                                        if (hasProviderItems) {
                                            recoveredByDefaultRequest = true
                                            if (firstResultMs == 0L) {
                                                firstResultMs = System.currentTimeMillis() - syncStartMs
                                            }
                                            val fallbackSections = fallbackResponse.items
                                                .flatMap { list -> list.list.map { classifyItemSection(it, fallbackSection) } }
                                                .toSet()
                                                .ifEmpty { setOf(fallbackSection) }
                                            fallbackSections.forEach { sec -> sectionPages[sec] = (sectionPages[sec] ?: 0) + 1 }
                                            if (fallbackResponse.hasNext && maxPagesPerSection > 1) {
                                                remainingCursors.add(PageCursor(api, fallbackRequest, true, fallbackSection))
                                            } else {
                                                stopReasons.add("vavoo_default_fallback_hasNext_false")
                                            }
                                            log("$SYNC_TAG plugin=${record.pluginId} Vavoo category request recovered by default page request")
                                        }
                                    }
                                } catch (fallbackError: Exception) {
                                    fallbackFailure = "Vavoo default-request fallback: ${describeFailure(fallbackError)}"
                                } catch (fallbackError: LinkageError) {
                                    fallbackFailure = "Vavoo default-request fallback linkage: ${describeFailure(fallbackError)}"
                                }
                            }
                            if (!recoveredByDefaultRequest) {
                                partialErrors++
                                val detail = "PAGE1 provider=${api.name} category=${entry.name}: ${describeFailure(e)}" +
                                    (fallbackFailure?.let { " | $it" } ?: "")
                                failureDetails.add(detail)
                                log("$SYNC_TAG plugin=${record.pluginId} $detail")
                            }
                        } catch (e: LinkageError) {
                            partialErrors++
                            val detail = "PAGE1_LINKAGE provider=${api.name} category=${entry.name}: ${describeFailure(e)}"
                            failureDetails.add(detail)
                            log("$SYNC_TAG plugin=${record.pluginId} $detail")
                        }
                    }
                }

                val page1CompleteMs = System.currentTimeMillis() - syncStartMs
                val page1Count = sectionBuckets.values.sumOf { it.size }
                if (page1Count > 0) {
                    // Do not publish page 1 as the user-visible catalog. Providers often
                    // return exactly 30 items per page; publish only after all hasNext pages
                    // have been fetched so extraction and Live TV see one complete snapshot.
                    runtimeDetectedSections.addAll(sectionBuckets.keys)
                    updateState(record) { prev ->
                        prev.copy(
                            stage = if (remainingCursors.isNotEmpty()) PluginLoadStage.SYNCING_REMAINING else PluginLoadStage.READY,
                            detectedSections = runtimeDetectedSections.toSet(),
                            errorMessage = null,
                            telemetry = prev.telemetry.copy(
                                loadDurationMs = loadDuration,
                                timeToFirstResultMs = if (firstResultMs > 0L) firstResultMs else page1CompleteMs,
                                page1CompleteMs = page1CompleteMs,
                                pagesFetched = sectionPages.values.sum(),
                                uniqueItemsCount = page1Count,
                                duplicatesDropped = totalDuplicatesDropped,
                                partialErrors = partialErrors
                            ),
                            lastUpdatedAtMs = System.currentTimeMillis()
                        )
                    }
                }

                // Step 4: Fetch independent category/provider cursors concurrently.
                // Each cursor still requests its own pages sequentially to preserve provider paging semantics.
                data class PageFetchBatch(
                    val cursor: PageCursor,
                    val pages: List<Pair<Int, com.lagradost.cloudstream3.HomePageResponse>>,
                    val failureDetail: String?,
                    val failurePage: Int?,
                    val stopReason: String?,
                    val maxPagesReached: Boolean
                )
                val pageFetchSemaphore = Semaphore(3)
                val providerPageMutexes = ConcurrentHashMap<MainAPI, Mutex>()
                val pageBatches = coroutineScope {
                    remainingCursors.filter { it.hasNextAfterPage1 }.map { cursor ->
                        async {
                            pageFetchSemaphore.withPermit {
                                val fetchedPages = mutableListOf<Pair<Int, com.lagradost.cloudstream3.HomePageResponse>>()
                                var page = 2
                                var stopped = false
                                var failureDetail: String? = null
                                var failurePage: Int? = null
                                var stopReason: String? = null
                                while (page <= maxPagesPerSection && !stopped) {
                                    try {
                                        val providerMutex = providerPageMutexes.computeIfAbsent(cursor.api) { Mutex() }
                                        val response = providerMutex.withLock { cursor.api.getMainPage(page, cursor.request) }
                                        if (response == null) {
                                            stopReason = "null_response"
                                            stopped = true
                                        } else {
                                            fetchedPages.add(page to response)
                                            if (!response.hasNext) {
                                                stopReason = "hasNext=false"
                                                stopped = true
                                            } else {
                                                page++
                                            }
                                        }
                                    } catch (ce: CancellationException) {
                                        throw ce
                                    } catch (e: Exception) {
                                        failurePage = page
                                        stopReason = "page_error"
                                        failureDetail = "PAGE=$page provider=${cursor.api.name} category=${cursor.request.name}: ${describeFailure(e)}"
                                        stopped = true
                                    } catch (e: LinkageError) {
                                        failurePage = page
                                        stopReason = "linkage_error"
                                        failureDetail = "PAGE_LINKAGE=$page provider=${cursor.api.name} category=${cursor.request.name}: ${describeFailure(e)}"
                                        stopped = true
                                    }
                                }
                                PageFetchBatch(
                                    cursor = cursor,
                                    pages = fetchedPages,
                                    failureDetail = failureDetail,
                                    failurePage = failurePage,
                                    stopReason = stopReason,
                                    maxPagesReached = !stopped && page > maxPagesPerSection
                                )
                            }
                        }
                    }.awaitAll()
                }

                // Merge results in deterministic cursor/page order; shared catalog maps remain single-writer.
                pageBatches.forEach { batch ->
                    batch.pages.forEach { (_, response) ->
                        ingestHomePageResponse(
                            record = record,
                            api = batch.cursor.api,
                            fallbackSection = batch.cursor.defaultSection,
                            response = response,
                            addItem = ::addItem
                        )
                        val touchedSections = response.items
                            .flatMap { list ->
                                list.list.map { classifyItemSection(it, batch.cursor.defaultSection) }
                            }
                            .toSet()
                            .ifEmpty { setOf(batch.cursor.defaultSection) }
                        touchedSections.forEach { section ->
                            sectionPages[section] = (sectionPages[section] ?: 0) + 1
                        }
                    }
                    batch.stopReason?.let { stopReasons.add(it) }
                    if (batch.failureDetail != null) {
                        partialErrors++
                        failureDetails.add(batch.failureDetail)
                        log("$SYNC_TAG plugin=${record.pluginId} ${batch.failureDetail}")
                    }
                    if (batch.maxPagesReached) stopReasons.add("max_pages_reached")
                }

                val finalCount = sectionBuckets.values.sumOf { it.size }
                val totalDuration = System.currentTimeMillis() - syncStartMs
                val finalStopReason = stopReasons.distinct().joinToString(",")

                if (finalCount == 0 && partialErrors > 0 && hadAnyCache) {
                    // Preserve cache instead of wiping it when network failed completely.
                    updateState(record) { prev ->
                        prev.copy(
                            stage = PluginLoadStage.CACHED,
                            errorMessage = buildDiagnosticReport(record, failureDetails, partialErrors, stopReasons),
                            telemetry = prev.telemetry.copy(
                                loadDurationMs = loadDuration,
                                fullSyncDurationMs = totalDuration,
                                partialErrors = partialErrors,
                                servedFromCache = true,
                                stopReason = "refresh_failed_kept_cache"
                            )
                        )
                    }
                    return@withPermit
                }

                val finalSnapshots = buildSectionSnapshots(
                    record = record,
                    buckets = sectionBuckets,
                    pages = sectionPages,
                    stage = PluginLoadStage.READY,
                    syncComplete = true
                )

                val nowMs = System.currentTimeMillis()
                runtimeDetectedSections.addAll(sectionBuckets.keys)
                val previousSnapshots = if (hadAnyCache) cachedSections.toMap() else emptyMap()
                // A partial refresh must not replace a previously complete catalog with only
                // the subset fetched before one provider/page failed.
                val snapshotsToPersist = if (partialErrors > 0) {
                    // A partial refresh may be merged only with a previously complete cache.
                    // Never publish a first-run subset (for example the first 30 channels)
                    // as if it were the full catalog when a later page failed.
                    if (previousSnapshots.isNotEmpty()) {
                        mergeSnapshotsPreservingPartial(previousSnapshots, finalSnapshots)
                    } else {
                        emptyMap()
                    }
                } else {
                    finalSnapshots
                }

                // Persist the merged snapshot so successful partial results do not erase cache.
                for ((section, snapshot) in snapshotsToPersist) {
                    if (snapshot.items.isNotEmpty()) {
                        cacheStore.write(
                            PluginCacheEnvelope(
                                pluginId = record.pluginId,
                                sha256 = record.sha256,
                                section = section,
                                updatedAtMs = nowMs,
                                syncComplete = snapshot.syncComplete,
                                pagesFetched = snapshot.pagesFetched,
                                items = snapshot.items
                            )
                        )
                    }
                }

                updateState(record) { prev ->
                    val merged = if (snapshotsToPersist.isNotEmpty()) snapshotsToPersist else prev.sections
                    prev.copy(
                        stage = if (partialErrors > 0 && previousSnapshots.isEmpty()) PluginLoadStage.ERROR else PluginLoadStage.READY,
                        sections = if (partialErrors > 0 && previousSnapshots.isEmpty()) prev.sections else merged,
                        detectedSections = runtimeDetectedSections.toSet(),
                        errorMessage = if (partialErrors > 0) {
                            buildDiagnosticReport(record, failureDetails, partialErrors, stopReasons)
                        } else null,
                        telemetry = PluginTelemetryMetrics(
                            pluginId = record.pluginId,
                            pluginName = record.displayName,
                            loadDurationMs = loadDuration,
                            timeToFirstResultMs = if (firstResultMs > 0L) firstResultMs else page1CompleteMs,
                            page1CompleteMs = page1CompleteMs,
                            fullSyncDurationMs = totalDuration,
                            pagesFetched = sectionPages.values.sum(),
                            uniqueItemsCount = snapshotsToPersist.values.sumOf { it.items.size },
                            duplicatesDropped = totalDuplicatesDropped,
                            servedFromCache = hadAnyCache,
                            partialErrors = partialErrors,
                            stopReason = finalStopReason
                        ),
                        lastUpdatedAtMs = nowMs
                    )
                }
                _catalogVersion.update { it + 1 }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Throwable) {
                if (e is VirtualMachineError) throw e
                val rawErr = describeFailure(e)
                val safeMsg = PluginLogSanitizer.redact(rawErr)
                log("$SYNC_TAG plugin=${record.pluginId} failed: $safeMsg")
                val stage = when {
                    e is SecurityException -> PluginLoadStage.PENDING_TRUST
                    hadAnyCache -> PluginLoadStage.CACHED
                    else -> PluginLoadStage.ERROR
                }
                updateState(record) { prev ->
                    prev.copy(
                        stage = stage,
                        errorMessage = safeMsg,
                        telemetry = prev.telemetry.copy(
                            fullSyncDurationMs = System.currentTimeMillis() - syncStartMs,
                            stopReason = if (e is LinkageError) "linkage_error" else "error",
                            servedFromCache = hadAnyCache
                        )
                    )
                }
                if (hadAnyCache) _catalogVersion.update { it + 1 }
            }
        }
    }

    /**
     * Lazy detail loader for Series/Anime/TV Shows — invoked ONLY when the user opens a series.
     */
    suspend fun resolveSeriesDetails(
        pluginId: String,
        itemUrl: String
    ): Result<PluginSeriesDetail> = withContext(Dispatchers.IO) {
        try {
            val api = ensureProvider(pluginId, itemUrl)
                ?: return@withContext Result.failure(IllegalStateException("Plugin '$pluginId' is not loaded"))
            val response = api.load(itemUrl)
                ?: return@withContext Result.failure(IllegalStateException("Plugin returned no details for this item"))
            when (response) {
                is TvSeriesLoadResponse -> {
                    val grouped = linkedMapOf<Int, MutableList<PluginEpisode>>()
                    response.episodes.forEachIndexed { idx, ep ->
                        val season = (ep.season ?: 1).coerceAtLeast(1)
                        val epNum = ep.episode ?: (idx + 1)
                        val epTitle = ep.name?.trim().orEmpty().ifBlank { "Episode $epNum" }
                        grouped.getOrPut(season) { mutableListOf() }.add(
                            PluginEpisode(
                                dataUrl = ep.data,
                                title = epTitle,
                                season = season,
                                episodeNumber = epNum,
                                posterUrl = ep.posterUrl.orEmpty(),
                                description = ep.description.orEmpty(),
                                rating = ep.score?.toFloat(10),
                                runtimeMinutes = ep.runTime
                            )
                        )
                    }
                    val sortedSeasons = grouped.toSortedMap().mapValues { (_, eps) ->
                        eps.sortedBy { it.episodeNumber }
                    }
                    val isAnime = response.type == TvType.Anime || response.type == TvType.OVA
                    Result.success(
                        PluginSeriesDetail(
                            pluginId = pluginId,
                            itemUrl = response.url,
                            title = response.name,
                            plot = response.plot.orEmpty(),
                            posterUrl = response.posterUrl.orEmpty(),
                            backgroundUrl = response.backgroundPosterUrl.orEmpty(),
                            year = response.year,
                            rating = response.score?.toFloat(10),
                            tags = response.tags.orEmpty(),
                            isAnime = isAnime,
                            seasons = sortedSeasons
                        )
                    )
                }
                is MovieLoadResponse -> {
                    // Edge case: plugin classified a single-feature item under series
                    Result.success(
                        PluginSeriesDetail(
                            pluginId = pluginId,
                            itemUrl = response.url,
                            title = response.name,
                            plot = response.plot.orEmpty(),
                            posterUrl = response.posterUrl.orEmpty(),
                            backgroundUrl = response.backgroundPosterUrl.orEmpty(),
                            year = response.year,
                            rating = response.score?.toFloat(10),
                            tags = response.tags.orEmpty(),
                            isAnime = response.type == TvType.AnimeMovie,
                            seasons = mapOf(
                                1 to listOf(
                                    PluginEpisode(
                                        dataUrl = response.dataUrl,
                                        title = response.name,
                                        season = 1,
                                        episodeNumber = 1,
                                        posterUrl = response.posterUrl.orEmpty(),
                                        description = response.plot.orEmpty(),
                                        rating = response.score?.toFloat(10),
                                        runtimeMinutes = response.duration
                                    )
                                )
                            )
                        )
                    )
                }
                else -> Result.failure(IllegalStateException("Item is not a series/movie detail response"))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(Exception(PluginLogSanitizer.redact(e.message ?: "Failed to load series details"), e))
        } catch (e: LinkageError) {
            Result.failure(Exception(PluginLogSanitizer.redact("${e::class.java.simpleName}: ${e.message ?: "incompatible plugin bytecode"}"), e))
        }
    }

    /**
     * Lazy link resolver — calls `load()` (if not already an episode dataUrl) and `loadLinks()`
     * ONLY when the user taps play on a channel, movie, or episode.
     */
    suspend fun resolvePlayableLinks(
        pluginId: String,
        targetUrl: String,
        isEpisodeData: Boolean = false
    ): Result<PluginPlaybackResult> = withContext(Dispatchers.IO) {
        try {
            val api = ensureProvider(pluginId, targetUrl)
                ?: return@withContext Result.failure(IllegalStateException("Plugin '$pluginId' is not loaded"))

            var loadTitle = ""
            var responseHeaders: Map<String, String> = emptyMap()
            val dataForLoadLinks: String = if (isEpisodeData) {
                targetUrl
            } else {
                val loaded: LoadResponse? = api.load(targetUrl)
                if (loaded != null) {
                    loadTitle = loaded.name
                    responseHeaders = loaded.headers.orEmpty()
                    when (loaded) {
                        is LiveStreamLoadResponse -> loaded.dataUrl.ifBlank { loaded.url }
                        is MovieLoadResponse -> loaded.dataUrl.ifBlank { loaded.url }
                        is TvSeriesLoadResponse -> loaded.episodes.firstOrNull()?.data.orEmpty().ifBlank { loaded.url }
                        else -> loaded.url
                    }
                } else {
                    targetUrl
                }
            }

            val links = mutableListOf<ExtractorLink>()
            val subtitles = mutableListOf<SubtitleFile>()
            api.loadLinks(
                data = dataForLoadLinks,
                isCasting = false,
                subtitleCallback = { sub ->
                    synchronized(subtitles) { subtitles.add(sub) }
                },
                callback = { link ->
                    if (link.url.isNotBlank()) {
                        synchronized(links) { links.add(link) }
                    }
                }
            )

            val effectiveLinks = links.toList().sortedByDescending { it.quality }
            val combinedUrl = if (effectiveLinks.isNotEmpty()) {
                CloudStreamCompatibilityAdapter.combineServersFor64TvPlayer(effectiveLinks)
            } else if (dataForLoadLinks.startsWith("http://", true) || dataForLoadLinks.startsWith("https://", true)) {
                CloudStreamCompatibilityAdapter.formatHeadersFor64TvPlayer(dataForLoadLinks, responseHeaders)
            } else {
                ""
            }

            if (combinedUrl.isBlank()) {
                return@withContext Result.failure(IllegalStateException("No playable stream URL returned by plugin"))
            }

            val primary = effectiveLinks.firstOrNull()
            val primaryHeaders = if (primary != null) {
                mergeMissingHeaders(primary.getAllHeaders(), responseHeaders)
            } else {
                responseHeaders
            }
            val primaryUrl = primary?.url ?: dataForLoadLinks
            val effectiveCombinedUrl = if (effectiveLinks.isNotEmpty() && responseHeaders.isNotEmpty()) {
                effectiveLinks.joinToString("|") { link ->
                    CloudStreamCompatibilityAdapter.formatHeadersFor64TvPlayer(
                        link.url,
                        mergeMissingHeaders(link.getAllHeaders(), responseHeaders)
                    )
                }
            } else {
                combinedUrl
            }
            log(
                "$SYNC_TAG resolved plugin=$pluginId servers=${effectiveLinks.size} m3u8=${primary?.isM3u8 == true} headers=${PluginLogSanitizer.redactHeaders(primaryHeaders).keys}"
            )
            Result.success(
                PluginPlaybackResult(
                    pluginId = pluginId,
                    title = loadTitle,
                    combinedStreamUrl = effectiveCombinedUrl,
                    primaryUrl = primaryUrl,
                    headers = primaryHeaders,
                    isM3u8 = primary?.isM3u8 ?: primaryUrl.contains(".m3u8", ignoreCase = true),
                    isDash = primary?.isDash ?: primaryUrl.contains(".mpd", ignoreCase = true),
                    serverCount = if (effectiveLinks.isNotEmpty()) effectiveLinks.size else 1,
                    subtitles = subtitles.map { it.lang to it.url }
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(Exception(PluginLogSanitizer.redact(e.message ?: "Failed to extract stream link"), e))
        } catch (e: LinkageError) {
            Result.failure(Exception(PluginLogSanitizer.redact("${e::class.java.simpleName}: ${e.message ?: "incompatible plugin bytecode"}"), e))
        }
    }

    /**
     * Updates cached routing metadata for a plugin immediately (e.g. after a manual Admin edit)
     * without re-downloading or re-syncing the plugin's catalog.
     */
    fun updateRecordRouting(record: RegisteredPluginRecord) {
        activeRecords[record.pluginId] = record
        _catalogVersion.update { it + 1 }
    }

    /**
     * Builds a canonical cross-plugin deduplication key using normalized URL and title.
     * Keeping the title prevents distinct channel aliases that share one endpoint from collapsing.
     */
    fun canonicalDedupeKey(section: PluginSectionKey, itemUrl: String, title: String = "", categoryName: String = ""): String {
        val normalizedUrl = canonicalizeDedupeUrl(itemUrl)
        val normalizedTitle = title.trim().lowercase()
        return if (normalizedUrl.isNotBlank()) {
            when (section) {
                // Different live channel names may intentionally share one stream endpoint.
                PluginSectionKey.LIVE -> "${section.wireValue}|$normalizedUrl|title:$normalizedTitle"
                // For VOD, the same content URL from multiple providers is one catalog item.
                PluginSectionKey.MOVIE, PluginSectionKey.SERIES -> "${section.wireValue}|$normalizedUrl"
            }
        } else {
            "${section.wireValue}|title:$normalizedTitle|${categoryName.trim().lowercase()}"
        }
    }

    /**
     * Merges items across all enabled plugins routed to [section],
     * deduplicating equivalent URL+title entries while keeping distinct channel names intact.
     */
    fun getMergedSectionItems(section: PluginSectionKey): List<PluginCatalogItem> {
        val seen = linkedSetOf<String>()
        val result = mutableListOf<PluginCatalogItem>()
        _states.value.values
            .filter { it.stage != PluginLoadStage.DISABLED }
            .forEach { state ->
                val record = activeRecords[state.pluginId]
                if (record != null) {
                    // Profile routing and explicit Admin Room assignments isolate sections.
                    // Only plugins using automatic routing may expand into sections discovered
                    // from runtime provider types and fetched catalog items.
                    val configuredSections = record.effectiveSections()
                    val runtimeSections = state.detectedSections + state.sections.keys
                    val allowedSections = if (record.isManualRouting || record.isProfileRouting) {
                        configuredSections
                    } else {
                        configuredSections + runtimeSections
                    }
                    if ((record.isManualRouting || allowedSections.isNotEmpty()) &&
                        section !in allowedSections
                    ) return@forEach
                }
                val items = state.sections[section]?.items.orEmpty()
                items.forEach { item ->
                    val key = canonicalDedupeKey(section, item.itemUrl, item.title, item.categoryName)
                    if (seen.add(key)) {
                        result.add(item)
                    }
                }
            }
        return result
    }

    fun canonicalizeDedupeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return try {
            val uri = java.net.URI(trimmed.replace(" ", "%20"))
            val scheme = uri.scheme?.lowercase().orEmpty()
            val host = uri.host?.lowercase().orEmpty()
            if (scheme.isNotEmpty() && host.isNotEmpty()) {
                val portPart = if (uri.port != -1 && uri.port != 80 && uri.port != 443) ":${uri.port}" else ""
                val pathPart = uri.rawPath.orEmpty().let { if (it.length > 1) it.trimEnd('/') else it }
                val queryPart = uri.rawQuery?.takeIf { it.isNotEmpty() }?.let { "?$it" }.orEmpty()
                "$scheme://$host$portPart$pathPart$queryPart"
            } else {
                trimmed.substringBefore('#').trimEnd('/')
            }
        } catch (_: Exception) {
            trimmed.substringBefore('#').trimEnd('/')
        }
    }

    suspend fun removePlugin(pluginId: String, clearCache: Boolean = true) {
        pluginJobs.remove(pluginId)?.cancel()
        activeRecords.remove(pluginId)
        activeProviders.remove(pluginId)
        itemProviderNames.keys.removeAll { it.startsWith("$pluginId|") }
        registerMutex.withLock {
            onUnload?.invoke(pluginId)
            APIHolder.unregisterByPlugin(pluginId)
        }
        if (clearCache) {
            cacheStore.clearPlugin(pluginId)
        }
        _states.update { it - pluginId }
        _catalogVersion.update { it + 1 }
    }

    fun markDisabled(record: RegisteredPluginRecord) {
        pluginJobs.remove(record.pluginId)?.cancel()
        activeProviders.remove(record.pluginId)
        _states.update { map ->
            val current = map[record.pluginId]
            map + (
                record.pluginId to (current?.copy(
                    stage = PluginLoadStage.DISABLED,
                    pluginName = record.displayName
                ) ?: PluginRuntimeState(
                    pluginId = record.pluginId,
                    pluginName = record.displayName,
                    iconUrl = record.iconUrl,
                    stage = PluginLoadStage.DISABLED
                ))
            )
        }
        _catalogVersion.update { it + 1 }
    }

    fun shutdown() {
        supervisorJob.cancel()
    }

    private suspend fun ensureProvider(pluginId: String, itemUrl: String = ""): MainAPI? {
        val loaded = activeProviders[pluginId] ?: run {
            val record = activeRecords[pluginId] ?: return null
            if (!record.enabled) return null
            registerMutex.withLock {
                activeProviders[pluginId] ?: run {
                    val fresh = providerLoader.loadProviders(record)
                    fresh.forEach { it.sourcePlugin = record.pluginId }
                    activeProviders[pluginId] = fresh
                    fresh
                }
            }
        }
        return selectProviderForItem(pluginId, itemUrl, loaded)
    }

    private fun selectProviderForItem(pluginId: String, itemUrl: String, providers: List<MainAPI>): MainAPI? {
        if (providers.isEmpty()) return null
        if (providers.size == 1) return providers.first()
        val trimmedUrl = itemUrl.trim()
        if (trimmedUrl.isNotEmpty()) {
            val recordedName = itemProviderNames["$pluginId|$trimmedUrl"]
            if (!recordedName.isNullOrBlank()) {
                providers.firstOrNull { it.name.equals(recordedName, ignoreCase = true) }?.let { return it }
            }
            providers.firstOrNull { api ->
                val base = api.mainUrl.trim().trimEnd('/')
                (base.startsWith("http://", true) || base.startsWith("https://", true)) &&
                    trimmedUrl.startsWith(base, ignoreCase = true)
            }?.let { return it }
        }
        return providers.first()
    }

    private fun mergeMissingHeaders(
        primary: Map<String, String>,
        fallback: Map<String, String>
    ): Map<String, String> {
        if (fallback.isEmpty()) return primary
        if (primary.isEmpty()) return fallback
        val merged = linkedMapOf<String, String>()
        merged.putAll(primary)
        fallback.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank() && merged.keys.none { it.equals(k, ignoreCase = true) }) {
                merged[k] = v
            }
        }
        return merged
    }

    private fun ingestHomePageResponse(
        record: RegisteredPluginRecord,
        api: MainAPI,
        fallbackSection: PluginSectionKey,
        response: com.lagradost.cloudstream3.HomePageResponse,
        addItem: (PluginCatalogItem) -> Boolean
    ): Int {
        var added = 0
        response.items.forEachIndexed { groupIdx, homeList ->
            val categoryName = homeList.name.trim().ifBlank { api.name }
            homeList.list.forEachIndexed { itemIdx, sr ->
                val section = classifyItemSection(sr, fallbackSection)
                val tvType = sr.type
                val isAnime = tvType == TvType.Anime || tvType == TvType.OVA || tvType == TvType.AnimeMovie
                val year = when (sr) {
                    is com.lagradost.cloudstream3.MovieSearchResponse -> sr.year
                    is TvSeriesSearchResponse -> sr.year
                    is com.lagradost.cloudstream3.AnimeSearchResponse -> sr.year
                    else -> null
                }
                val epCount = (sr as? TvSeriesSearchResponse)?.episodes
                val resolvedApiName = sr.apiName.ifBlank { api.name }
                val cleanUrl = sr.url.trim()
                if (cleanUrl.isNotEmpty() && resolvedApiName.isNotBlank()) {
                    itemProviderNames["${record.pluginId}|$cleanUrl"] = resolvedApiName
                }
                val item = PluginCatalogItem(
                    pluginId = record.pluginId,
                    pluginName = record.displayName.ifBlank { api.name },
                    section = section,
                    categoryName = categoryName,
                    title = sr.name.trim(),
                    itemUrl = cleanUrl,
                    posterUrl = sr.posterUrl.orEmpty().trim(),
                    year = year,
                    rating = sr.score?.toFloat(10),
                    tvTypeName = tvType?.name.orEmpty(),
                    isAnime = isAnime,
                    episodeCount = epCount,
                    sourceOrder = groupIdx * 10000 + itemIdx,
                    apiName = resolvedApiName
                )
                if (addItem(item)) added++
            }
        }
        return added
    }

    private fun classifyItemSection(sr: SearchResponse, fallback: PluginSectionKey): PluginSectionKey {
        return PluginSectionKey.fromTvType(sr.type, fallback = fallback)
    }

    private fun inferFallbackSection(api: MainAPI): PluginSectionKey {
        val types = api.supportedTypes
        return when {
            types.size == 1 -> PluginSectionKey.fromTvType(types.first())
            TvType.Live in types && TvType.Movie !in types && TvType.TvSeries !in types -> PluginSectionKey.LIVE
            TvType.Movie in types && TvType.TvSeries !in types && TvType.Live !in types -> PluginSectionKey.MOVIE
            else -> PluginSectionKey.SERIES
        }
    }

    private fun buildSectionSnapshots(
        record: RegisteredPluginRecord,
        buckets: Map<PluginSectionKey, List<PluginCatalogItem>>,
        pages: Map<PluginSectionKey, Int>,
        stage: PluginLoadStage,
        syncComplete: Boolean
    ): Map<PluginSectionKey, PluginSectionSnapshot> {
        return buckets.mapValues { (section, items) ->
            PluginSectionSnapshot(
                pluginId = record.pluginId,
                pluginName = record.displayName,
                section = section,
                items = items.toList(),
                stage = stage,
                fromCache = false,
                syncComplete = syncComplete,
                pagesFetched = pages[section] ?: 1
            )
        }
    }

    private fun mergeSnapshotsPreservingPartial(
        previous: Map<PluginSectionKey, PluginSectionSnapshot>,
        incoming: Map<PluginSectionKey, PluginSectionSnapshot>
    ): Map<PluginSectionKey, PluginSectionSnapshot> {
        if (incoming.isEmpty()) return previous
        val merged = previous.toMutableMap()
        incoming.forEach { (section, fresh) ->
            val cached = previous[section]
            if (cached == null) {
                merged[section] = fresh
            } else {
                val uniqueItems = linkedMapOf<String, PluginCatalogItem>()
                fresh.items.forEach { item ->
                    uniqueItems[canonicalDedupeKey(section, item.itemUrl, item.title, item.categoryName)] = item
                }
                cached.items.forEach { item ->
                    uniqueItems.putIfAbsent(
                        canonicalDedupeKey(section, item.itemUrl, item.title, item.categoryName),
                        item
                    )
                }
                merged[section] = fresh.copy(
                    items = uniqueItems.values.toList(),
                    syncComplete = false,
                    pagesFetched = maxOf(fresh.pagesFetched, cached.pagesFetched)
                )
            }
        }
        return merged
    }
    private fun mergeSnapshotsPreservingFallback(
        previous: Map<PluginSectionKey, PluginSectionSnapshot>,
        incoming: Map<PluginSectionKey, PluginSectionSnapshot>
    ): Map<PluginSectionKey, PluginSectionSnapshot> {
        if (incoming.isEmpty()) return previous
        val merged = previous.toMutableMap()
        incoming.forEach { (k, v) -> merged[k] = v }
        return merged
    }

    private fun updateState(
        record: RegisteredPluginRecord,
        transform: (PluginRuntimeState) -> PluginRuntimeState
    ) {
        _states.update { current ->
            val prev = current[record.pluginId] ?: PluginRuntimeState(
                pluginId = record.pluginId,
                pluginName = record.displayName,
                iconUrl = record.iconUrl
            )
            current + (record.pluginId to transform(prev))
        }
    }

    private fun isMissingItemsJsonError(error: Throwable): Boolean {
        return generateSequence(error) { it.cause }.any { cause ->
            cause::class.java.simpleName.equals("JSONException", ignoreCase = true) ||
                cause.message.orEmpty().contains("No value for items", ignoreCase = true)
        }
    }

    private fun describeFailure(error: Throwable): String {
        val chain = generateSequence(error) { it.cause }
            .take(6)
            .map { cause ->
                val type = cause::class.java.simpleName.ifBlank { cause::class.java.name }
                val message = cause.message?.trim().orEmpty().ifBlank { "<no message>" }
                "$type: $message"
            }
            .joinToString(" <- ")
        return PluginLogSanitizer.redact(chain).take(1200)
    }

    private fun buildDiagnosticReport(
        record: RegisteredPluginRecord,
        failures: List<String>,
        partialErrors: Int,
        stopReasons: List<String>
    ): String {
        val details = failures.distinct().take(8).joinToString("\n")
            .ifBlank { "No exception detail was captured. Check network access and plugin logs." }
        val report = buildString {
            appendLine("PLUGIN_CONTENT_SYNC_FAILED")
            appendLine("pluginId=${record.pluginId}")
            appendLine("pluginName=${record.displayName}")
            appendLine("pluginVersion=${record.versionName.ifBlank { record.version.toString() }}")
            appendLine("partialErrors=$partialErrors")
            appendLine("stopReasons=${stopReasons.distinct().joinToString(",").ifBlank { "none" }}")
            appendLine("details:")
            append(details)
        }
        return PluginLogSanitizer.redact(report).take(5000)
    }

    private fun log(message: String) {
        logger(PluginLogSanitizer.redact(message))
    }
}

package com.example.plugins

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.example.data.AddonChannelLoadState
import com.example.data.LiveAddonSection
import com.example.data.MediaModel
import com.example.data.RuntimeMediaCatalogItem
import com.example.data.PlaylistItem
import com.example.data.SupabaseAddon
import com.sixtyfourtv.cloudstream.runtime.AndroidCs3ProviderLoader
import com.sixtyfourtv.cloudstream.runtime.Cs3CompatibilityAnalyzer
import com.sixtyfourtv.cloudstream.runtime.Cs3CompatibilityReport
import com.sixtyfourtv.cloudstream.runtime.FilePluginCacheStore
import com.sixtyfourtv.cloudstream.runtime.MultiPluginManager
import com.sixtyfourtv.cloudstream.runtime.ParsedRepositoryResult
import com.sixtyfourtv.cloudstream.runtime.PluginCatalogItem
import com.sixtyfourtv.cloudstream.runtime.PluginCompatibilityStatus
import com.sixtyfourtv.cloudstream.runtime.PluginLoadStage
import com.sixtyfourtv.cloudstream.runtime.PluginLogSanitizer
import com.sixtyfourtv.cloudstream.runtime.PluginPlaybackResult
import com.sixtyfourtv.cloudstream.runtime.PluginRegistrySnapshot
import com.sixtyfourtv.cloudstream.runtime.PluginRegistryStore
import com.sixtyfourtv.cloudstream.runtime.PluginRepositoryParser
import com.sixtyfourtv.cloudstream.runtime.PluginRepositoryRecord
import com.sixtyfourtv.cloudstream.runtime.PluginRoutingProfile
import com.sixtyfourtv.cloudstream.runtime.PluginRoutingResolver
import com.sixtyfourtv.cloudstream.runtime.PluginRuntimeState
import com.sixtyfourtv.cloudstream.runtime.PluginSectionKey
import com.sixtyfourtv.cloudstream.runtime.PluginSeriesDetail
import com.sixtyfourtv.cloudstream.runtime.PluginSourceType
import com.sixtyfourtv.cloudstream.runtime.PluginStaticReport
import com.sixtyfourtv.cloudstream.runtime.RegisteredPluginRecord
import com.sixtyfourtv.cloudstream.runtime.SecurityDecision
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Android host bridge connecting `:cloudstream-runtime` (`MultiPluginManager`,
 * `PluginRegistryStore`, `FilePluginCacheStore`, `Cs3StaticInspector`) to 64 TV's
 * ViewModel, Admin Panel, Live TV, Movies, Series, and ExoPlayer playback flow.
 */
class PluginHostController(private val appContext: Context) {

    companion object {
        private const val TAG = "PluginHostController"
        const val CS3_REF_SCHEME = "cs3://"
        const val CS3_MEDIA_ID_PREFIX = "cs3:"
        private const val MAX_CS3_DOWNLOAD_BYTES = 20L * 1024L * 1024L
        private const val MAX_PLUGIN_LISTS_PER_REPO = 10

        /**
         * Editable initial routing presets seeded once into `cloudstream_registry.json`.
         * Keeps routing completely outside `:cloudstream-runtime` engine logic so users can
         * override or reset any plugin's sections from the Admin Panel.
         */
        val DEFAULT_ROUTING_PROFILES: List<PluginRoutingProfile> = listOf(
            PluginRoutingProfile(matchKey = "oscartv", targetSections = setOf(PluginSectionKey.LIVE)),
            PluginRoutingProfile(matchKey = "faselhd", targetSections = setOf(PluginSectionKey.MOVIE, PluginSectionKey.SERIES))
        )

        fun encodeRef(pluginId: String, itemUrl: String, isEpisode: Boolean = false): String {
            val epFlag = if (isEpisode) "1" else "0"
            val encId = URLEncoder.encode(pluginId, "UTF-8")
            val encUrl = URLEncoder.encode(itemUrl, "UTF-8")
            return "$CS3_REF_SCHEME$encId/$epFlag/$encUrl"
        }

        fun decodeRef(raw: String): DecodedPluginRef? {
            if (!raw.startsWith(CS3_REF_SCHEME)) return null
            val body = raw.removePrefix(CS3_REF_SCHEME)
            val firstSlash = body.indexOf('/')
            if (firstSlash <= 0) return null
            val secondSlash = body.indexOf('/', firstSlash + 1)
            if (secondSlash <= firstSlash) return null
            return try {
                val pluginId = URLDecoder.decode(body.substring(0, firstSlash), "UTF-8")
                val isEpisode = body.substring(firstSlash + 1, secondSlash) == "1"
                val targetUrl = URLDecoder.decode(body.substring(secondSlash + 1), "UTF-8")
                if (pluginId.isBlank() || targetUrl.isBlank()) null
                else DecodedPluginRef(pluginId = pluginId, targetUrl = targetUrl, isEpisodeData = isEpisode)
            } catch (_: Exception) {
                null
            }
        }

        fun isPluginRef(raw: String?): Boolean = raw?.startsWith(CS3_REF_SCHEME) == true

        fun deterministicNegativeId(pluginId: String, section: String, itemUrl: String, title: String = "", categoryName: String = ""): Int {
            val hash = "cs3|$pluginId|$section|$itemUrl|${title.trim().lowercase()}|${categoryName.trim().lowercase()}".hashCode()
            val pos = if (hash == Int.MIN_VALUE) 1 else abs(hash)
            return -(pos.coerceAtLeast(1))
        }
    }

    data class DecodedPluginRef(
        val pluginId: String,
        val targetUrl: String,
        val isEpisodeData: Boolean
    )

    private val pluginsDir = File(appContext.filesDir, "cloudstream_plugins").apply { mkdirs() }
    private val dexWorkDir = File(appContext.codeCacheDir, "cloudstream_dex").apply { mkdirs() }
    private val registryStore = PluginRegistryStore(
        registryFile = File(appContext.filesDir, "cloudstream_registry.json"),
        onError = { msg -> Log.w(TAG, PluginLogSanitizer.redact(msg)) }
    )
    private val cacheStore = FilePluginCacheStore(File(appContext.cacheDir, "cloudstream_cache"))

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val androidLoader = AndroidCs3ProviderLoader(
        context = appContext,
        dexWorkDir = dexWorkDir,
        logger = { msg -> Log.i(TAG, PluginLogSanitizer.redact(msg)) }
    )

    val manager = MultiPluginManager(
        providerLoader = androidLoader,
        cacheStore = cacheStore,
        maxConcurrency = 3,
        maxPagesPerSection = MultiPluginManager.DEFAULT_MAX_PAGES_PER_SECTION,
        onUnload = { pluginId -> androidLoader.unload(pluginId) },
        logger = { msg -> Log.i(TAG, PluginLogSanitizer.redact(msg)) }
    )

    private val _registry = MutableStateFlow(loadAndMigrateRegistry())
    val registry: StateFlow<PluginRegistrySnapshot> = _registry.asStateFlow()

    val runtimeStates: StateFlow<Map<String, PluginRuntimeState>> = manager.states
    val catalogVersion: StateFlow<Long> = manager.catalogVersion

    private fun loadAndMigrateRegistry(): PluginRegistrySnapshot {
        val raw = registryStore.load()
        val profiles = raw.defaultRoutingProfiles.ifEmpty { DEFAULT_ROUTING_PROFILES }
        var changed = raw.defaultRoutingProfiles.isEmpty()
        val migratedPlugins = raw.plugins.map { plugin ->
            var next = plugin
            if (!next.isManualRouting) {
                val internalName = next.pluginClassName.substringAfterLast('.')
                    .removeSuffix("Plugin").removeSuffix("Provider")
                val (detected, assigned) = PluginRoutingResolver.resolveInitialRouting(
                    displayName = next.displayName,
                    internalName = internalName,
                    tvTypes = next.tvTypes,
                    profiles = profiles
                )
                val profileRouting = PluginRoutingResolver.hasMatchingProfile(
                    displayName = next.displayName,
                    internalName = internalName,
                    profiles = profiles
                )
                val mergedDetected = next.detectedSections + detected
                val resolvedAssigned = if (profileRouting || next.assignedSections.isEmpty()) {
                    assigned
                } else {
                    next.assignedSections
                }
                if (mergedDetected != next.detectedSections ||
                    resolvedAssigned != next.assignedSections ||
                    profileRouting != next.isProfileRouting
                ) {
                    changed = true
                    next = next.copy(
                        detectedSections = mergedDetected,
                        assignedSections = resolvedAssigned,
                        isProfileRouting = profileRouting
                    )
                }
            }
            if (next.localFilePath.isNotBlank()) {
                val file = File(next.localFilePath)
                if (file.exists() && file.isFile) {
                    val fileBytes = runCatching { file.readBytes() }.getOrNull()
                    val compat = fileBytes?.let {
                        runCatching {
                            Cs3CompatibilityAnalyzer.analyzeBytes(it, classLoader = appContext.classLoader, deviceApiLevel = android.os.Build.VERSION.SDK_INT)
                        }.getOrNull()
                    }
                    if (compat != null) {
                        val actualSha = compat.inspection.sha256
                        val hashChangedAfterApproval = !next.hasSignature &&
                            next.userApprovedUnsigned &&
                            next.approvedSha256.isNotBlank() &&
                            !next.approvedSha256.equals(actualSha, ignoreCase = true)
                        val hashChangedStored = next.sha256.isNotBlank() && !next.sha256.equals(actualSha, ignoreCase = true)
                        val nextApproved = if (hashChangedAfterApproval) false else next.userApprovedUnsigned
                        val nextApprovedSha = if (hashChangedAfterApproval) "" else next.approvedSha256
                        val approvalMatchesCurrentFile = nextApproved &&
                            nextApprovedSha.isNotBlank() &&
                            nextApprovedSha.equals(actualSha, ignoreCase = true)
                        val incompatibleOnThisDevice =
                            compat.status == com.sixtyfourtv.cloudstream.runtime.PluginCompatibilityStatus.INCOMPATIBLE ||
                                compat.status == com.sixtyfourtv.cloudstream.runtime.PluginCompatibilityStatus.NEEDS_DEPENDENCIES ||
                                compat.missingDependencies.isNotEmpty()
                        val nextEnabled = if (
                            hashChangedAfterApproval ||
                            incompatibleOnThisDevice ||
                            (!compat.inspection.hasSignature && !approvalMatchesCurrentFile)
                        ) false else next.enabled
                        val nextError = when {
                            hashChangedAfterApproval -> "تغيّرت بصمة SHA-256 لملف الإضافة على الجهاز — يلزم إعادة الموافقة قبل التشغيل."
                            incompatibleOnThisDevice -> compat.summaryReason
                            else -> next.lastError
                        }
                        if (hashChangedAfterApproval || hashChangedStored ||
                            compat.inspection.hasSignatureEntries != next.hasSignatureEntries ||
                            compat.status != next.compatibilityStatus ||
                            compat.missingDependencies != next.missingDependencies ||
                            compat.optionalMissingDependencies != next.optionalMissingDependencies ||
                            compat.usesWebViewChallenge != next.usesWebViewChallenge ||
                            compat.summaryReason != next.compatibilityNote
                        ) {
                            changed = true
                            next = next.copy(
                                sha256 = actualSha,
                                hasSignature = compat.inspection.hasSignature,
                                hasSignatureEntries = compat.inspection.hasSignatureEntries,
                                userApprovedUnsigned = nextApproved,
                                approvedSha256 = nextApprovedSha,
                                enabled = nextEnabled,
                                lastError = nextError,
                                compatibilityStatus = compat.status,
                                missingDependencies = compat.missingDependencies,
                                optionalMissingDependencies = compat.optionalMissingDependencies,
                                usesWebViewChallenge = compat.usesWebViewChallenge,
                                compatibilityNote = compat.summaryReason
                            )
                        }
                    }
                }
            }
            next
        }
        val result = raw.copy(defaultRoutingProfiles = profiles, plugins = migratedPlugins)
        if (changed) {
            registryStore.save(result)
        }
        result.plugins.forEach { manager.updateRecordRouting(it) }
        return result
    }

    /**
     * Statically inspects and imports a `.cs3` file chosen via Android's Storage Access Framework
     * (`OpenDocument`), without requiring broad storage permissions.
     */
    suspend fun importLocalCs3(uri: Uri): Result<Pair<RegisteredPluginRecord, PluginStaticReport>> =
        withContext(Dispatchers.IO) {
            try {
                val displayFileName = queryDisplayName(uri) ?: "plugin.cs3"
                val bytes = appContext.contentResolver.openInputStream(uri)?.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_CS3_DOWNLOAD_BYTES) {
                            return@withContext Result.failure(
                                IllegalArgumentException("حجم الملف يتجاوز الحد الأقصى المسموح (20MB)")
                            )
                        }
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                } ?: return@withContext Result.failure(IllegalStateException("تعذر قراءة ملف الإضافة المحدد"))

                val compat = Cs3CompatibilityAnalyzer.analyzeBytes(bytes, classLoader = appContext.classLoader, deviceApiLevel = android.os.Build.VERSION.SDK_INT)
                if (compat.status == com.sixtyfourtv.cloudstream.runtime.PluginCompatibilityStatus.INCOMPATIBLE) {
                    return@withContext Result.failure(IllegalArgumentException(compat.summaryReason))
                }
                val report = compat.toStaticReport()
                if (!report.isValidArchive) {
                    return@withContext Result.failure(
                        IllegalArgumentException("ملف غير صالح: ${report.error ?: "الأرشيف تالف"}")
                    )
                }
                if (!report.hasValidDex) {
                    return@withContext Result.failure(
                        IllegalArgumentException("ملف classes.dex مفقود أو غير صالح (${report.dexMagic})")
                    )
                }
                if (report.pluginClassName.isBlank()) {
                    return@withContext Result.failure(
                        IllegalArgumentException("manifest.json لا يحتوي على pluginClassName صالح")
                    )
                }
                val pluginId = "local_${report.sha256.take(16)}"
                val storedFile = File(pluginsDir, "$pluginId.cs3")
                storedFile.writeBytes(bytes)
                val now = System.currentTimeMillis()
                val existing = _registry.value.plugins.firstOrNull { it.pluginId == pluginId }

                val displayName = report.manifestName.ifBlank { displayFileName.removeSuffix(".cs3") }
                val (detectedSecs, assignedSecs) = PluginRoutingResolver.resolveInitialRouting(
                    displayName = displayName,
                    internalName = report.pluginClassName.substringAfterLast('.').removeSuffix("Plugin").removeSuffix("Provider"),
                    tvTypes = existing?.tvTypes.orEmpty(),
                    profiles = _registry.value.defaultRoutingProfiles
                )
                val keepManual = existing?.isManualRouting == true
                val hasMissingCore = compat.missingDependencies.isNotEmpty()
                val record = RegisteredPluginRecord(
                    pluginId = pluginId,
                    displayName = displayName,
                    description = when {
                        report.hasSignature -> "توقيع الإضافة تم التحقق منه تشفيرياً"
                        report.hasSignatureEntries -> "توجد ملفات توقيع غير متحقق منها تشفيرياً — يلزم اعتماد SHA-256 وموافقتك"
                        else -> "إضافة غير موقّعة — يلزم اعتماد SHA-256 وموافقتك قبل التشغيل"
                    },
                    version = report.manifestVersion,
                    versionName = "v${report.manifestVersion}",
                    sourceType = PluginSourceType.LOCAL_CS3,
                    localFilePath = storedFile.absolutePath,
                    sha256 = report.sha256,
                    pluginClassName = report.pluginClassName,
                    hasSignature = report.hasSignature,
                    hasSignatureEntries = report.hasSignatureEntries,
                    hasValidDex = report.hasValidDex,
                    dexMagic = report.dexMagic,
                    sizeBytes = report.sizeBytes,
                    tvTypes = existing?.tvTypes.orEmpty(),
                    detectedSections = (existing?.detectedSections.orEmpty()) + detectedSecs,
                    assignedSections = if (keepManual) existing!!.assignedSections else assignedSecs,
                    isManualRouting = keepManual,
                    isProfileRouting = !keepManual && PluginRoutingResolver.hasMatchingProfile(
                        displayName = displayName,
                        internalName = report.pluginClassName.substringAfterLast('.').removeSuffix("Plugin").removeSuffix("Provider"),
                        profiles = _registry.value.defaultRoutingProfiles
                    ),
                    compatibilityStatus = compat.status,
                    missingDependencies = compat.missingDependencies,
                    optionalMissingDependencies = compat.optionalMissingDependencies,
                    usesWebViewChallenge = compat.usesWebViewChallenge,
                    compatibilityNote = compat.summaryReason,
                    enabled = if (hasMissingCore) false else (
                        existing?.enabled == true &&
                            existing.userApprovedUnsigned &&
                            existing.approvedSha256.equals(report.sha256, ignoreCase = true)
                    ),
                    userApprovedUnsigned = existing?.userApprovedUnsigned == true && existing.approvedSha256.equals(report.sha256, ignoreCase = true),
                    approvedSha256 = existing?.approvedSha256?.takeIf { it.equals(report.sha256, ignoreCase = true) }.orEmpty(),
                    addedAtMs = existing?.addedAtMs ?: now,
                    updatedAtMs = now
                )

                val next = registryStore.upsertPlugin(record)
                _registry.value = next
                manager.updateRecordRouting(record)
                if (!hasMissingCore && record.enabled && (record.hasSignature || record.userApprovedUnsigned)) {
                    manager.launchSyncPlugin(record)
                }
                Result.success(record to report)
            } catch (e: Exception) {
                val msg = PluginLogSanitizer.redact(e.message ?: "فشل فحص أو استيراد ملف CS3")
                Result.failure(Exception(msg, e))
            } catch (e: LinkageError) {
                val msg = PluginLogSanitizer.redact("${e::class.java.simpleName}: ${e.message ?: "فشل ربط الإضافة"}")
                Result.failure(Exception(msg, e))
            }
        }

    /**
     * Connects to either a direct `.cs3` URL or a JSON repository/catalog URL (e.g. `plugins.json`).
     * Persists the repository & discovered plugins locally across restarts.
     */
    suspend fun connectAndAddUrl(rawUrl: String): Result<String> = withContext(Dispatchers.IO) {
        val cleanUrl = PluginRepositoryParser.normalizeUrl(rawUrl)
        if (!PluginRepositoryParser.isValidHttpUrl(cleanUrl)) {
            return@withContext Result.failure(
                IllegalArgumentException("الرابط غير صالح — يجب أن يبدأ بـ http:// أو https://")
            )
        }

        if (PluginRepositoryParser.isDirectCs3Url(cleanUrl)) {
            return@withContext downloadAndRegisterCs3(
                sourceUrl = cleanUrl,
                repoUrl = "",
                fallbackName = PluginRepositoryParser.inferPluginNameFromUrl(cleanUrl),
                description = "إضافة CS3 مضافة برابط مباشر",
                iconUrl = "",
                tvTypes = emptyList(),
                sourceType = PluginSourceType.REMOTE_CS3
            ).map { "تم تحميل وفحص الإضافة '${it.displayName}' بنجاح" }
        }

        try {
            val body = fetchText(cleanUrl)
            when (val parsed = PluginRepositoryParser.parseBody(cleanUrl, body)) {
                is ParsedRepositoryResult.Invalid -> {
                    Result.failure(IllegalArgumentException(parsed.reason))
                }
                is ParsedRepositoryResult.DirectCs3 -> {
                    downloadAndRegisterCs3(
                        sourceUrl = parsed.url,
                        repoUrl = "",
                        fallbackName = parsed.inferredName,
                        description = "إضافة CS3 مضافة برابط مباشر",
                        iconUrl = "",
                        tvTypes = emptyList(),
                        sourceType = PluginSourceType.REMOTE_CS3
                    ).map { "تم تحميل وفحص الإضافة '${it.displayName}' بنجاح" }
                }
                is ParsedRepositoryResult.Catalog -> {
                    val savedCount = saveDiscoveredCatalog(
                        repoUrl = cleanUrl,
                        title = parsed.title,
                        description = parsed.description,
                        plugins = parsed.plugins
                    )
                    Result.success("تم الاتصال بالمستودع '${parsed.title}' واكتشاف $savedCount إضافة")
                }
                is ParsedRepositoryResult.PluginLists -> {
                    val collected = linkedMapOf<String, com.sixtyfourtv.cloudstream.runtime.DiscoveredRepositoryPlugin>()
                    val listErrors = mutableListOf<String>()
                    val boundedLists = parsed.listUrls.take(MAX_PLUGIN_LISTS_PER_REPO)
                    for (listUrl in boundedLists) {
                        val normalizedListUrl = PluginRepositoryParser.normalizeUrl(listUrl)
                        if (PluginRepositoryParser.isDirectCs3Url(normalizedListUrl)) {
                            val name = PluginRepositoryParser.inferPluginNameFromUrl(normalizedListUrl)
                            collected.putIfAbsent(
                                normalizedListUrl.lowercase(),
                                com.sixtyfourtv.cloudstream.runtime.DiscoveredRepositoryPlugin(
                                    internalName = name,
                                    displayName = name,
                                    description = parsed.description,
                                    url = normalizedListUrl
                                )
                            )
                            continue
                        }
                        try {
                            val listBody = fetchText(normalizedListUrl)
                            when (val subParsed = PluginRepositoryParser.parseBody(normalizedListUrl, listBody)) {
                                is ParsedRepositoryResult.Catalog -> {
                                    subParsed.plugins.forEach { p ->
                                        collected.putIfAbsent(p.url.lowercase(), p)
                                    }
                                }
                                is ParsedRepositoryResult.DirectCs3 -> {
                                    collected.putIfAbsent(
                                        subParsed.url.lowercase(),
                                        com.sixtyfourtv.cloudstream.runtime.DiscoveredRepositoryPlugin(
                                            internalName = subParsed.inferredName,
                                            displayName = subParsed.inferredName,
                                            description = parsed.description,
                                            url = subParsed.url
                                        )
                                    )
                                }
                                is ParsedRepositoryResult.PluginLists -> {
                                    listErrors.add("قائمة متداخلة غير مدعومة: ${PluginLogSanitizer.redact(normalizedListUrl)}")
                                }
                                is ParsedRepositoryResult.Invalid -> {
                                    listErrors.add(PluginLogSanitizer.redact(subParsed.reason))
                                }
                            }
                        } catch (e: Exception) {
                            listErrors.add(PluginLogSanitizer.redact(e.message ?: "فشل قراءة قائمة الإضافات"))
                        }
                    }
                    if (collected.isEmpty()) {
                        val detail = listErrors.firstOrNull() ?: "لم يتم العثور على إضافات داخل pluginLists"
                        val failedRepo = PluginRepositoryRecord(
                            repoUrl = cleanUrl,
                            title = parsed.title,
                            description = parsed.description,
                            lastSyncedAtMs = System.currentTimeMillis(),
                            discoveredPluginCount = 0,
                            lastError = detail
                        )
                        _registry.value = registryStore.upsertRepository(failedRepo)
                        Result.failure(IllegalStateException("فشل جلب إضافات المستودع '${parsed.title}': $detail"))
                    } else {
                        val savedCount = saveDiscoveredCatalog(
                            repoUrl = cleanUrl,
                            title = parsed.title,
                            description = parsed.description,
                            plugins = collected.values.toList(),
                            lastError = listErrors.take(2).joinToString(" • ")
                        )
                        Result.success("تم الاتصال بالمستودع '${parsed.title}' واكتشاف $savedCount إضافة")
                    }
                }
            }
        } catch (e: Exception) {
            val safe = PluginLogSanitizer.redact(e.message ?: "فشل الاتصال بالرابط")
            Result.failure(Exception("تعذر الاتصال بالرابط: $safe", e))
        } catch (e: LinkageError) {
            val safe = PluginLogSanitizer.redact("${e::class.java.simpleName}: ${e.message.orEmpty()}")
            Result.failure(Exception("تعذر تحليل المستودع: $safe", e))
        }
    }

    private fun saveDiscoveredCatalog(
        repoUrl: String,
        title: String,
        description: String,
        plugins: List<com.sixtyfourtv.cloudstream.runtime.DiscoveredRepositoryPlugin>,
        lastError: String = ""
    ): Int {
        val now = System.currentTimeMillis()
        val repoRecord = PluginRepositoryRecord(
            repoUrl = repoUrl,
            title = title,
            description = description,
            lastSyncedAtMs = now,
            discoveredPluginCount = plugins.size,
            lastError = lastError
        )
        _registry.value = registryStore.upsertRepository(repoRecord)

        var currentSnapshot = _registry.value
        plugins.forEach { discovered ->
            val pluginId = "repo_${abs("${repoUrl}|${discovered.internalName}|${discovered.url}".hashCode())}"
            val existing = currentSnapshot.plugins.firstOrNull { it.pluginId == pluginId }
            val (detectedSecs, assignedSecs) = PluginRoutingResolver.resolveInitialRouting(
                displayName = discovered.displayName,
                internalName = discovered.internalName,
                tvTypes = discovered.tvTypes,
                profiles = currentSnapshot.defaultRoutingProfiles
            )
            val keepManual = existing?.isManualRouting == true
            val record = RegisteredPluginRecord(
                pluginId = pluginId,
                displayName = discovered.displayName,
                description = discovered.description,
                version = discovered.version,
                versionName = "v${discovered.version}",
                sourceType = PluginSourceType.REPOSITORY_ITEM,
                sourceUrl = discovered.url,
                repoUrl = repoUrl,
                localFilePath = existing?.localFilePath.orEmpty(),
                iconUrl = discovered.iconUrl,
                sha256 = existing?.sha256.orEmpty(),
                pluginClassName = existing?.pluginClassName.orEmpty(),
                hasSignature = existing?.hasSignature ?: false,
                hasValidDex = existing?.hasValidDex ?: false,
                dexMagic = existing?.dexMagic.orEmpty(),
                sizeBytes = existing?.sizeBytes ?: 0L,
                tvTypes = discovered.tvTypes,
                detectedSections = (existing?.detectedSections.orEmpty()) + detectedSecs,
                assignedSections = if (keepManual) existing!!.assignedSections else assignedSecs,
                isManualRouting = keepManual,
                isProfileRouting = !keepManual && PluginRoutingResolver.hasMatchingProfile(
                    displayName = discovered.displayName,
                    internalName = discovered.internalName,
                    profiles = currentSnapshot.defaultRoutingProfiles
                ),
                compatibilityStatus = existing?.compatibilityStatus ?: PluginCompatibilityStatus.UNKNOWN,
                missingDependencies = existing?.missingDependencies.orEmpty(),
                optionalMissingDependencies = existing?.optionalMissingDependencies.orEmpty(),
                usesWebViewChallenge = existing?.usesWebViewChallenge ?: false,
                compatibilityNote = existing?.compatibilityNote.orEmpty(),
                enabled = existing?.enabled ?: false,
                userApprovedUnsigned = existing?.userApprovedUnsigned ?: false,
                approvedSha256 = existing?.approvedSha256.orEmpty(),
                addedAtMs = existing?.addedAtMs ?: now,
                updatedAtMs = now,
                lastError = existing?.lastError.orEmpty()
            )
            currentSnapshot = registryStore.upsertPlugin(record)
            manager.updateRecordRouting(record)
        }
        _registry.value = currentSnapshot
        return plugins.size
    }

    suspend fun refreshRepository(repoUrl: String): Result<String> {
        return connectAndAddUrl(repoUrl)
    }

    /**
     * Downloads a discovered repository `.cs3` file on demand, runs full static inspection,
     * and keeps it ready for user trust approval & activation.
     */
    suspend fun ensurePluginDownloaded(pluginId: String): Result<RegisteredPluginRecord> = withContext(Dispatchers.IO) {
        val current = _registry.value.plugins.firstOrNull { it.pluginId == pluginId }
            ?: return@withContext Result.failure(IllegalArgumentException("الإضافة غير موجودة"))
        if (current.localFilePath.isNotBlank() && File(current.localFilePath).exists()) {
            return@withContext Result.success(current)
        }
        if (current.sourceUrl.isBlank()) {
            return@withContext Result.failure(IllegalStateException("لا يوجد رابط تحميل لهذه الإضافة"))
        }
        downloadAndRegisterCs3(
            sourceUrl = current.sourceUrl,
            repoUrl = current.repoUrl,
            fallbackName = current.displayName,
            description = current.description,
            iconUrl = current.iconUrl,
            tvTypes = current.tvTypes,
            sourceType = current.sourceType,
            fixedPluginId = current.pluginId,
            keepEnabled = current.enabled
        )
    }

    suspend fun setPluginEnabled(pluginId: String, enabled: Boolean): Result<String> = withContext(Dispatchers.IO) {
        val current = _registry.value.plugins.firstOrNull { it.pluginId == pluginId }
            ?: return@withContext Result.failure(IllegalArgumentException("الإضافة غير موجودة"))

        var target = current
        if (enabled && (target.localFilePath.isBlank() || !File(target.localFilePath).exists())) {
            val downloaded = ensurePluginDownloaded(pluginId)
            if (downloaded.isFailure) {
                val err = downloaded.exceptionOrNull()?.message ?: "تعذر تحميل ملف الإضافة"
                _registry.value = registryStore.upsertPlugin(current.copy(lastError = err, enabled = false))
                return@withContext Result.failure(Exception(err))
            }
            target = downloaded.getOrThrow()
        }

        if (enabled && target.compatibilityStatus == com.sixtyfourtv.cloudstream.runtime.PluginCompatibilityStatus.INCOMPATIBLE) {
            val reason = target.compatibilityNote.ifBlank { "ملف الإضافة غير متوافق مع إصدار Android الحالي." }
            val blocked = target.copy(enabled = false, lastError = reason, updatedAtMs = System.currentTimeMillis())
            _registry.value = registryStore.upsertPlugin(blocked)
            manager.markDisabled(blocked)
            return@withContext Result.failure(IllegalStateException(reason))
        }

        if (enabled && target.missingDependencies.isNotEmpty()) {
            val depMsg = "تعذر تفعيل الإضافة بسبب اعتماديات أساسية ناقصة: ${target.missingDependencies.joinToString(" • ")}"
            val blocked = target.copy(enabled = false, lastError = depMsg, updatedAtMs = System.currentTimeMillis())
            _registry.value = registryStore.upsertPlugin(blocked)
            manager.markDisabled(blocked)
            return@withContext Result.failure(IllegalStateException(depMsg))
        }

        if (enabled && !target.hasSignature &&
            (!target.userApprovedUnsigned || !target.approvedSha256.equals(target.sha256, ignoreCase = true))
        ) {
            val secMsg = "لم يتم التحقق تشفيرياً من توقيع هذه الإضافة. يرجى اعتماد بصمة SHA-256 وموافقتك أولاً."
            val blocked = target.copy(enabled = false, lastError = secMsg, updatedAtMs = System.currentTimeMillis())
            _registry.value = registryStore.upsertPlugin(blocked)
            manager.markDisabled(blocked)
            return@withContext Result.failure(SecurityException(secMsg))
        }

        val updated = target.copy(enabled = enabled, lastError = "", updatedAtMs = System.currentTimeMillis())
        _registry.value = registryStore.upsertPlugin(updated)

        if (!enabled) {
            manager.markDisabled(updated)
            return@withContext Result.success("تم تعطيل الإضافة '${updated.displayName}'")
        }

        manager.launchSyncPlugin(updated)
        Result.success("تم تفعيل الإضافة '${updated.displayName}' وبدء مزامنة المحتوى")
    }

    suspend fun approveUnsignedPlugin(pluginId: String, approved: Boolean): Result<String> = withContext(Dispatchers.IO) {
        val current = _registry.value.plugins.firstOrNull { it.pluginId == pluginId }
            ?: return@withContext Result.failure(IllegalArgumentException("الإضافة غير موجودة"))
        if (approved && current.compatibilityStatus == com.sixtyfourtv.cloudstream.runtime.PluginCompatibilityStatus.INCOMPATIBLE) {
            return@withContext Result.failure(
                IllegalStateException(current.compatibilityNote.ifBlank { "الإضافة غير متوافقة مع هذا الجهاز." })
            )
        }
        val hasMissingDeps = current.missingDependencies.isNotEmpty()
        val shouldEnable = approved && !hasMissingDeps &&
            current.compatibilityStatus != com.sixtyfourtv.cloudstream.runtime.PluginCompatibilityStatus.NEEDS_DEPENDENCIES
        val depMsg = if (approved && !shouldEnable) {
            "تم حفظ الموافقة، لكن تعذر التشغيل بسبب اعتماديات أو توافق غير مكتمل: " +
                current.missingDependencies.joinToString(" • ").ifBlank { current.compatibilityNote }
        } else {
            ""
        }
        val updated = current.copy(
            userApprovedUnsigned = approved,
            approvedSha256 = if (approved) current.sha256 else "",
            enabled = shouldEnable,
            lastError = depMsg,
            updatedAtMs = System.currentTimeMillis()
        )
        _registry.value = registryStore.upsertPlugin(updated)
        if (shouldEnable && updated.localFilePath.isNotBlank() && File(updated.localFilePath).exists()) {
            manager.launchSyncPlugin(updated)
            Result.success("تم اعتماد الإضافة '${updated.displayName}' وبدء التحميل")
        } else if (approved && hasMissingDeps) {
            manager.markDisabled(updated)
            Result.failure(IllegalStateException(depMsg))
        } else {
            manager.markDisabled(updated)
            Result.success("تم إلغاء اعتماد الإضافة '${updated.displayName}'")
        }
    }

    suspend fun updatePluginRouting(
        pluginId: String,
        sections: Set<PluginSectionKey>,
        manual: Boolean = true
    ): Result<String> = withContext(Dispatchers.IO) {
        val current = _registry.value.plugins.firstOrNull { it.pluginId == pluginId }
            ?: return@withContext Result.failure(IllegalArgumentException("الإضافة غير موجودة"))
        val runtimeDetected = runtimeStates.value[pluginId]?.detectedSections.orEmpty()
        val combinedDetected = current.detectedSections + runtimeDetected + PluginSectionKey.detectFromTvTypes(current.tvTypes)

        val updated = if (manual) {
            current.copy(
                detectedSections = combinedDetected,
                assignedSections = sections,
                isManualRouting = true,
                isProfileRouting = false,
                updatedAtMs = System.currentTimeMillis()
            )
        } else {
            val (detected, autoAssigned) = PluginRoutingResolver.resolveInitialRouting(
                displayName = current.displayName,
                internalName = current.pluginClassName.substringAfterLast('.').removeSuffix("Plugin").removeSuffix("Provider"),
                tvTypes = current.tvTypes,
                profiles = _registry.value.defaultRoutingProfiles
            )
            val allDetected = combinedDetected + detected
            val resolvedAuto = if (autoAssigned.isNotEmpty()) autoAssigned else allDetected
            current.copy(
                detectedSections = allDetected,
                assignedSections = resolvedAuto,
                isManualRouting = false,
                isProfileRouting = PluginRoutingResolver.hasMatchingProfile(
                    displayName = current.displayName,
                    internalName = current.pluginClassName.substringAfterLast('.').removeSuffix("Plugin").removeSuffix("Provider"),
                    profiles = _registry.value.defaultRoutingProfiles
                ),
                updatedAtMs = System.currentTimeMillis()
            )
        }

        _registry.value = registryStore.upsertPlugin(updated)
        manager.updateRecordRouting(updated)
        val summary = if (updated.effectiveSections().isEmpty()) {
            "غير مرتبطة بأي قسم"
        } else {
            updated.effectiveSections().joinToString(" + ") { it.wireValue }
        }
        val modeLabel = if (updated.isManualRouting) "يدوي" else "تلقائي"
        Result.success("تم حفظ توزيع '${updated.displayName}' ($modeLabel): $summary")
    }

    suspend fun deletePlugin(pluginId: String) = withContext(Dispatchers.IO) {
        val existing = _registry.value.plugins.firstOrNull { it.pluginId == pluginId }
        manager.removePlugin(pluginId, clearCache = true)
        existing?.localFilePath?.takeIf { it.isNotBlank() }?.let { path ->
            runCatching { File(path).delete() }
        }
        _registry.value = registryStore.removePlugin(pluginId)
    }

    suspend fun deleteRepository(repoUrl: String, removeLinkedPlugins: Boolean = true) = withContext(Dispatchers.IO) {
        if (removeLinkedPlugins) {
            val linked = _registry.value.plugins.filter { it.repoUrl.equals(repoUrl, ignoreCase = true) }
            linked.forEach { plugin ->
                manager.removePlugin(plugin.pluginId, clearCache = true)
                plugin.localFilePath.takeIf { it.isNotBlank() }?.let { runCatching { File(it).delete() } }
            }
        }
        _registry.value = registryStore.removeRepository(repoUrl, removeLinkedPlugins)
    }

    private fun runnableEnabledPlugins(): List<RegisteredPluginRecord> {
        _registry.value.plugins.forEach { manager.updateRecordRouting(it) }
        return _registry.value.plugins.filter { record ->
            if (!record.enabled || record.localFilePath.isBlank()) return@filter false
            if (
                record.compatibilityStatus == PluginCompatibilityStatus.INCOMPATIBLE ||
                record.compatibilityStatus == PluginCompatibilityStatus.NEEDS_DEPENDENCIES ||
                record.missingDependencies.isNotEmpty()
            ) {
                val blocked = record.copy(
                    enabled = false,
                    lastError = record.compatibilityNote.ifBlank { "الإضافة غير متوافقة مع هذا الجهاز." },
                    updatedAtMs = System.currentTimeMillis()
                )
                _registry.value = registryStore.upsertPlugin(blocked)
                manager.markDisabled(blocked)
                return@filter false
            }
            val file = File(record.localFilePath)
            if (!file.exists() || !file.isFile) return@filter false
            val expectedSha = if (record.hasSignature) record.sha256 else record.approvedSha256
            if (!record.hasSignature && (!record.userApprovedUnsigned || expectedSha.isBlank())) {
                return@filter false
            }
            if (expectedSha.isNotBlank() && !com.example.util.AppIntegrityVerifier.verifyFileSha256(file, expectedSha)) {
                val actualSha = com.example.util.AppIntegrityVerifier.sha256Hex(file).orEmpty()
                val msg = "تم إيقاف الإضافة لأن بصمة SHA-256 تغيّرت بعد الموافقة — يلزم إعادة التأكيد."
                val revoked = record.copy(
                    sha256 = actualSha.ifBlank { record.sha256 },
                    userApprovedUnsigned = false,
                    approvedSha256 = "",
                    enabled = false,
                    lastError = msg,
                    updatedAtMs = System.currentTimeMillis()
                )
                _registry.value = registryStore.upsertPlugin(revoked)
                manager.markDisabled(revoked)
                return@filter false
            }
            true
        }
    }

    /** Fire-and-forget sync retained for UI actions that do not need a loaded catalog immediately. */
    fun syncEnabledPlugins() {
        runnableEnabledPlugins().forEach { manager.launchSyncPlugin(it) }
    }

    /** Waits for every eligible plugin to finish its first catalog sync before consumers read media lists. */
    suspend fun syncEnabledPluginsAndAwait() {
        manager.syncAll(runnableEnabledPlugins())
    }

    fun retryPlugin(pluginId: String) {
        val record = _registry.value.plugins.firstOrNull { it.pluginId == pluginId } ?: return
        if (!record.enabled) return
        if (
            record.compatibilityStatus == com.sixtyfourtv.cloudstream.runtime.PluginCompatibilityStatus.INCOMPATIBLE ||
            record.compatibilityStatus == com.sixtyfourtv.cloudstream.runtime.PluginCompatibilityStatus.NEEDS_DEPENDENCIES ||
            record.missingDependencies.isNotEmpty()
        ) return
        if (!record.hasSignature && (!record.userApprovedUnsigned || !record.approvedSha256.equals(record.sha256, true))) {
            return
        }
        manager.launchSyncPlugin(record)
    }

    suspend fun resolveSeriesDetails(pluginId: String, itemUrl: String): Result<PluginSeriesDetail> {
        return manager.resolveSeriesDetails(pluginId, itemUrl)
    }

    suspend fun resolvePlayableLinks(
        pluginId: String,
        targetUrl: String,
        isEpisodeData: Boolean
    ): Result<PluginPlaybackResult> {
        return manager.resolvePlayableLinks(pluginId, targetUrl, isEpisodeData = isEpisodeData)
    }

    /**
     * Reports which optional/core classes are actually visible on the host `appContext.classLoader`
     * inherited by every CS3 plugin's `PathClassLoader`.
     */
    fun runtimeClasspathReport(): Map<String, Boolean> {
        return Cs3CompatibilityAnalyzer.probeClasspath(appContext.classLoader)
    }

    fun buildLiveSections(includeDuplicateChannels: Boolean = false): List<LiveAddonSection> {
        val statesMap = runtimeStates.value
        val seenLiveKeys = linkedSetOf<String>()
        return _registry.value.plugins
            .mapNotNull { record ->
                val state = statesMap[record.pluginId]
                if (!record.enabled) return@mapNotNull null
                // Auto-routing must include provider types discovered only after DEX loading.
                // Explicit Admin Room routing remains authoritative.
                val configuredSections = record.effectiveSections()
                val runtimeSections = state?.let { it.detectedSections + it.sections.keys }.orEmpty()
                // Explicit Admin Room routing is strict. Automatic routing unions manifest hints
                // with actual provider types and fetched sections; manifests are often partial.
                val allowedSections = if (record.isManualRouting || record.isProfileRouting) {
                    configuredSections
                } else {
                    configuredSections + runtimeSections
                }
                if ((record.isManualRouting || allowedSections.isNotEmpty()) &&
                    PluginSectionKey.LIVE !in allowedSections
                ) return@mapNotNull null
                val liveSnap = state?.sections?.get(PluginSectionKey.LIVE)
                val rawItems = liveSnap?.items.orEmpty()
                val items = rawItems.filter { item ->
                    val key = manager.canonicalDedupeKey(PluginSectionKey.LIVE, item.itemUrl, item.title, item.categoryName)
                    if (includeDuplicateChannels) true else seenLiveKeys.add(key)
                }
                val stage = state?.stage ?: PluginLoadStage.IDLE

                // Skip plugins that completed cleanly and have zero live channels (e.g. Movie-only plugin)
                if (stage == PluginLoadStage.READY && items.isEmpty()) return@mapNotNull null

                val addonMeta = SupabaseAddon(
                    id = record.pluginId,
                    slug = record.pluginId,
                    name = "القنوات المباشرة",
                    description = "",
                    iconUrl = "",
                    targetSection = "live_tv",
                    groupTitle = "القنوات المباشرة",
                    sourceType = "cs3",
                    sourceUrl = record.sourceUrl,
                    headersJson = emptyMap(),
                    isActive = true,
                    isEnabledGlobal = true,
                    sortOrder = 0
                )

                val loadState: AddonChannelLoadState = when {
                    items.isNotEmpty() -> AddonChannelLoadState.Loaded(
                        items.map { it.toPlaylistItem() }
                    )
                    stage == PluginLoadStage.PENDING_TRUST -> AddonChannelLoadState.PendingSource(
                        "يلزم تأكيد الثقة للإضافة غير الموقّعة من غرفة المدير"
                    )
                    stage == PluginLoadStage.ERROR -> AddonChannelLoadState.Error(
                        state?.errorMessage ?: "تعذر تحميل قنوات الإضافة"
                    )
                    else -> AddonChannelLoadState.Loading
                }

                LiveAddonSection(
                    addon = addonMeta,
                    displayTitle = "القنوات المباشرة",
                    state = loadState
                )
            }
    }

    fun buildMediaModels(section: PluginSectionKey): List<MediaModel> {
        return manager.getMergedSectionItems(section).map { it.toMediaModel() }
    }

    /**
     * Exports only already-loaded, enabled, approved CS3 metadata to the protected
     * Supabase catalog. No resolved stream URLs, cookies, headers, or playback tokens
     * are uploaded; the server stores a stable cs3:// reference for on-device resolution.
     */
    fun buildMediaCatalogSyncItems(section: PluginSectionKey): List<RuntimeMediaCatalogItem> {
        val approvedRecords = _registry.value.plugins
            .filter { record ->
                record.enabled &&
                    record.sourceUrl.startsWith("https://", ignoreCase = true) &&
                    (record.hasSignature ||
                        (record.userApprovedUnsigned && record.approvedSha256.equals(record.sha256, ignoreCase = true))) &&
                    record.compatibilityStatus != PluginCompatibilityStatus.INCOMPATIBLE
            }
            .associateBy { it.pluginId }

        return manager.getMergedSectionItems(section)
            .mapNotNull { item ->
                val record = approvedRecords[item.pluginId] ?: return@mapNotNull null
                val itemUrl = item.itemUrl.trim()
                if (!itemUrl.startsWith("https://", ignoreCase = true) || item.title.isBlank()) {
                    return@mapNotNull null
                }
                RuntimeMediaCatalogItem(
                    pluginId = item.pluginId,
                    addonSourceUrl = record.sourceUrl,
                    itemUrl = itemUrl,
                    pluginRef = encodeRef(item.pluginId, itemUrl, isEpisode = false),
                    title = item.title.trim(),
                    contentType = if (section == PluginSectionKey.MOVIE) "movie" else "series",
                    categoryName = item.categoryName,
                    posterUrl = item.posterUrl,
                    year = item.year,
                    tvType = item.tvTypeName,
                    isAnime = item.isAnime,
                    episodeCount = item.episodeCount
                )
            }
            .distinctBy { it.pluginId + "|" + it.itemUrl }
    }

    fun buildMediaSections(section: PluginSectionKey): List<LiveAddonSection> {
        val statesMap = runtimeStates.value
        return _registry.value.plugins
            .filter { record ->
                if (!record.enabled) return@filter false
                val configured = record.effectiveSections()
                val runtime = statesMap[record.pluginId]?.let { it.detectedSections + it.sections.keys }.orEmpty()
                if (record.isManualRouting || record.isProfileRouting) section in configured else section in configured || section in runtime
            }
            .mapNotNull { record ->
                val state = statesMap[record.pluginId]
                val snap = state?.sections?.get(section)
                val items = snap?.items.orEmpty()
                val stage = state?.stage ?: PluginLoadStage.IDLE
                // Loaded items are rendered once via buildMediaModels(section) in MediaHomeScreen;
                // keep buildMediaSections solely for non-loaded status cards (loading/error/pending trust).
                if (items.isNotEmpty() || stage == PluginLoadStage.READY) return@mapNotNull null

                val addonMeta = SupabaseAddon(
                    id = record.pluginId,
                    slug = record.pluginId,
                    name = record.displayName,
                    description = record.description,
                    iconUrl = record.iconUrl,
                    targetSection = if (section == PluginSectionKey.MOVIE) "movies" else "series",
                    groupTitle = record.displayName,
                    sourceType = "cs3",
                    sourceUrl = record.sourceUrl,
                    headersJson = emptyMap(),
                    isActive = true,
                    isEnabledGlobal = true,
                    sortOrder = 0
                )

                val loadState: AddonChannelLoadState = when {
                    items.isNotEmpty() -> AddonChannelLoadState.Loaded(items.map { it.toPlaylistItem() })
                    stage == PluginLoadStage.PENDING_TRUST -> AddonChannelLoadState.PendingSource(
                        "يلزم تأكيد الثقة للإضافة من غرفة المدير"
                    )
                    stage == PluginLoadStage.ERROR -> AddonChannelLoadState.Error(
                        state?.errorMessage ?: "تعذر جلب المحتوى من الإضافة"
                    )
                    else -> AddonChannelLoadState.Loading
                }

                LiveAddonSection(addon = addonMeta, displayTitle = record.displayName, state = loadState)
            }
    }

    private fun PluginCatalogItem.toPlaylistItem(): PlaylistItem {
        val cat = when (section) {
            PluginSectionKey.LIVE -> "LIVE"
            PluginSectionKey.MOVIE -> "MOVIE"
            PluginSectionKey.SERIES -> "SERIES"
        }
        return PlaylistItem(
            id = deterministicNegativeId(pluginId, cat, itemUrl, title, categoryName),
            title = title,
            url = encodeRef(pluginId, itemUrl, isEpisode = false),
            logoUrl = posterUrl,
            category = cat,
            groupName = if (section == PluginSectionKey.LIVE) {
                inferLiveChannelBundle(title, categoryName)
            } else {
                categoryName.ifBlank { "قنوات أخرى" }
            }
        )
    }

    private fun inferLiveChannelBundle(title: String, sourceCategory: String): String {
        val text = "$title $sourceCategory".trim().lowercase()
        val source = sourceCategory.trim()
        val isGenericSourceCategory = source.isBlank() ||
            source.equals("default", true) ||
            source.equals("القنوات المباشرة", true) ||
            source.equals("live", true) ||
            source.equals("channels", true)

        return when {
            Regex("""\\bbein(?:\\s*[-._]?\\s*sports?)?\\b|beinsports|بي\\s*إن|بين\\s*سبورت""").containsMatchIn(text) ->
                "beIN SPORTS"
            Regex("""\\bmbc(?:\\s*[-._]?\\s*\\d+)?\\b|إم\\s*بي\\s*سي|ام\\s*بي\\s*سي""").containsMatchIn(text) ->
                "MBC"
            Regex("""\\bssc(?:\\s*sports?)?(?:\\s*\\d+)?\\b|اس\\s*اس\\s*سي""").containsMatchIn(text) ->
                "SSC SPORTS"
            Regex("""\\babu\\s*dhabi\\s*sports?\\b|أبوظبي الرياضية|ابوظبي الرياضية""").containsMatchIn(text) ->
                "أبوظبي الرياضية"
            Regex("""\\balkass\\b|الكأس الرياضية|قنوات الكأس""").containsMatchIn(text) ->
                "قنوات الكأس"
            Regex("""\\bdubai\\s*sports?\\b|دبي الرياضية""").containsMatchIn(text) ->
                "دبي الرياضية"
            Regex("""الجزائرية|الجزائر|algeria|algerie|entv|eptv|canal\\s*alg[eé]rie|الشروق|النهار|البلاد|الهداف|سميرة|الأمازيغية|الأمازيغية""").containsMatchIn(text) ->
                "القنوات الجزائرية"
            Regex("""\\brotana\\b|روتانا""").containsMatchIn(text) ->
                "روتانا"
            Regex("""\\bosn\\b""").containsMatchIn(text) ->
                "OSN"
            Regex("""\\b(cartoon network|spacetoon|mbc3|jeem|majid kids)\\b|سبيستون|كرتون نتورك|ماجد أطفال|جيم أطفال""").containsMatchIn(text) ->
                "قنوات الأطفال"
            Regex("""\\b(aljazeera|alarabiya|sky news arabia|bbc arabic)\\b|الجزيرة|العربية|سكاي نيوز عربية|بي بي سي عربي""").containsMatchIn(text) ->
                "قنوات الأخبار"
            isGenericSourceCategory -> "قنوات أخرى"
            else -> source
        }
    }

    private fun PluginCatalogItem.toMediaModel(): MediaModel {
        val typeStr = if (section == PluginSectionKey.MOVIE) "movie" else "series"
        val refUrl = encodeRef(pluginId, itemUrl, isEpisode = false)
        return MediaModel(
            id = "$CS3_MEDIA_ID_PREFIX$pluginId|${itemUrl.hashCode()}|${title.trim().lowercase().hashCode()}",
            title = title,
            posterUrl = posterUrl,
            backdropUrl = posterUrl,
            overview = buildString {
                if (isAnime) append("أنمي")
                if (categoryName.isNotBlank()) {
                    if (isNotEmpty()) append(" • ")
                    append(categoryName)
                }
            },
            streamVideoUrl = refUrl,
            type = typeStr,
            rating = rating?.toDouble() ?: 0.0,
            releaseDate = year?.toString().orEmpty(),
            tmdbId = 0
        )
    }

    private suspend fun downloadAndRegisterCs3(
        sourceUrl: String,
        repoUrl: String,
        fallbackName: String,
        description: String,
        iconUrl: String,
        tvTypes: List<String>,
        sourceType: PluginSourceType,
        fixedPluginId: String? = null,
        keepEnabled: Boolean? = null
    ): Result<RegisteredPluginRecord> = withContext(Dispatchers.IO) {
        try {
            val bytes = fetchBytesBounded(sourceUrl, MAX_CS3_DOWNLOAD_BYTES)
            val compat = Cs3CompatibilityAnalyzer.analyzeBytes(bytes, classLoader = appContext.classLoader, deviceApiLevel = android.os.Build.VERSION.SDK_INT)
            if (compat.status == com.sixtyfourtv.cloudstream.runtime.PluginCompatibilityStatus.INCOMPATIBLE) {
                return@withContext Result.failure(IllegalArgumentException(compat.summaryReason))
            }
            val report = compat.toStaticReport()
            if (!report.isValidArchive || !report.hasValidDex || report.pluginClassName.isBlank()) {
                return@withContext Result.failure(
                    IllegalArgumentException(
                        "ملف CS3 غير صالح: ${report.error ?: "تأكد من احتوائه على classes.dex و manifest.json"}"
                    )
                )
            }
            val pluginId = fixedPluginId ?: "remote_${report.sha256.take(16)}"
            val storedFile = File(pluginsDir, "$pluginId.cs3")
            storedFile.writeBytes(bytes)
            val now = System.currentTimeMillis()
            val existing = _registry.value.plugins.firstOrNull { it.pluginId == pluginId }
            val approvedSameHash = existing?.userApprovedUnsigned == true && existing.approvedSha256.equals(report.sha256, true)

            val displayName = report.manifestName.ifBlank { fallbackName }
            val (detectedSecs, assignedSecs) = PluginRoutingResolver.resolveInitialRouting(
                displayName = displayName,
                internalName = report.pluginClassName.substringAfterLast('.').removeSuffix("Plugin").removeSuffix("Provider"),
                tvTypes = tvTypes,
                profiles = _registry.value.defaultRoutingProfiles
            )
            val keepManual = existing?.isManualRouting == true
            val hasMissingCore = compat.missingDependencies.isNotEmpty()
            val record = RegisteredPluginRecord(
                pluginId = pluginId,
                displayName = displayName,
                description = description.ifBlank {
                    when {
                        report.hasSignature -> "توقيع الإضافة تم التحقق منه تشفيرياً"
                        report.hasSignatureEntries -> "توجد ملفات توقيع غير متحقق منها تشفيرياً — يلزم اعتماد SHA-256 وموافقة المدير"
                        else -> SecurityDecision.SANDBOX_WARNING
                    }
                },
                version = report.manifestVersion,
                versionName = "v${report.manifestVersion}",
                sourceType = sourceType,
                sourceUrl = sourceUrl,
                repoUrl = repoUrl,
                localFilePath = storedFile.absolutePath,
                iconUrl = iconUrl,
                sha256 = report.sha256,
                pluginClassName = report.pluginClassName,
                hasSignature = report.hasSignature,
                hasSignatureEntries = report.hasSignatureEntries,
                hasValidDex = report.hasValidDex,
                dexMagic = report.dexMagic,
                sizeBytes = report.sizeBytes,
                tvTypes = tvTypes,
                detectedSections = (existing?.detectedSections.orEmpty()) + detectedSecs,
                assignedSections = if (keepManual) existing!!.assignedSections else assignedSecs,
                isManualRouting = keepManual,
                isProfileRouting = !keepManual && PluginRoutingResolver.hasMatchingProfile(
                    displayName = displayName,
                    internalName = report.pluginClassName.substringAfterLast('.').removeSuffix("Plugin").removeSuffix("Provider"),
                    profiles = _registry.value.defaultRoutingProfiles
                ),
                compatibilityStatus = compat.status,
                missingDependencies = compat.missingDependencies,
                optionalMissingDependencies = compat.optionalMissingDependencies,
                usesWebViewChallenge = compat.usesWebViewChallenge,
                compatibilityNote = compat.summaryReason,
                enabled = if (hasMissingCore) false else (
                    (report.hasSignature || approvedSameHash) &&
                        (keepEnabled ?: existing?.enabled ?: report.hasSignature)
                ),
                userApprovedUnsigned = approvedSameHash,
                approvedSha256 = if (approvedSameHash) report.sha256 else "",
                addedAtMs = existing?.addedAtMs ?: now,
                updatedAtMs = now
            )
            _registry.value = registryStore.upsertPlugin(record)
            manager.updateRecordRouting(record)
            if (!hasMissingCore && record.enabled && (record.hasSignature || record.userApprovedUnsigned)) {
                manager.launchSyncPlugin(record)
            }
            Result.success(record)
        } catch (e: Exception) {
            val safe = PluginLogSanitizer.redact(e.message ?: "فشل تحميل ملف CS3")
            Result.failure(Exception(safe, e))
        } catch (e: LinkageError) {
            val safe = PluginLogSanitizer.redact("${e::class.java.simpleName}: ${e.message ?: "فشل ربط الإضافة"}")
            Result.failure(Exception(safe, e))
        }
    }

    private fun Cs3CompatibilityReport.toStaticReport(): PluginStaticReport {
        val result = this.inspection
        return PluginStaticReport(
            isValidArchive = result.isValidArchive,
            sha256 = result.sha256,
            sizeBytes = result.sizeBytes,
            hasValidDex = result.hasValidDex,
            dexMagic = result.dexMagic.orEmpty(),
            hasSignature = result.hasSignature,
            signatureEntries = result.signatureEntries,
            hasSignatureEntries = result.hasSignatureEntries,
            pluginClassName = result.manifest?.pluginClassName.orEmpty().trim(),
            manifestName = result.manifest?.name.orEmpty().trim(),
            manifestVersion = result.manifest?.version ?: 1,
            requiresResources = result.manifest?.requiresResources ?: false,
            error = result.error
        )
    }

    private fun fetchText(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json, text/plain, */*")
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0.0.0 Mobile Safari/537.36")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}")
            }
            return resp.body?.string().orEmpty()
        }
    }

    private fun fetchBytesBounded(url: String, maxBytes: Long): ByteArray {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0.0.0 Mobile Safari/537.36")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}")
            }
            val body = resp.body ?: throw IllegalStateException("استجابة فارغة من الخادم")
            val len = body.contentLength()
            if (len > maxBytes) {
                throw IllegalArgumentException("حجم ملف CS3 يتجاوز الحد المسموح (20MB)")
            }
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0L
            body.byteStream().use { input ->
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) {
                        throw IllegalArgumentException("حجم ملف CS3 يتجاوز الحد المسموح (20MB)")
                    }
                    out.write(buf, 0, read)
                }
            }
            return out.toByteArray()
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }
}

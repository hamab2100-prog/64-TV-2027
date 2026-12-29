package com.sixtyfourtv.cloudstream.lab

import android.content.Context
import android.util.Log
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.CloudStreamApp
import com.lagradost.cloudstream3.LiveStreamLoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.MovieLoadResponse
import com.lagradost.cloudstream3.TvSeriesLoadResponse
import com.lagradost.cloudstream3.plugins.Plugin
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.Qualities
import com.sixtyfourtv.cloudstream.runtime.Cs3StaticInspector
import dalvik.system.PathClassLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class LoadSessionResult(
    val success: Boolean,
    val registeredApiName: String? = null,
    val supportedTypes: Set<String> = emptySet(),
    val mainPageCount: Int = 0,
    val error: String? = null
)

data class ExtractCategoriesResult(
    val categories: List<LabCategory>,
    val errors: List<String>,
    val pagesFetched: Int = 0
)

data class ExtractLinksResult(
    val episodes: List<LabEpisodeItem> = emptyList(),
    val links: List<LabStreamLink> = emptyList(),
    val error: String? = null
)

/**
 * Interactive standalone session managing the real Android ART lifecycle of `OscarTv.cs3`.
 *
 * SECURITY NOTICE:
 * - Only runs inside standalone `Oscar TV Lab` (`com.sixtyfourtv.cloudstream.lab`).
 * - `PathClassLoader` + `file.setReadOnly()` satisfies Android 14+ W^X checks ONLY;
 *   it is **NOT** a security sandbox. Loaded DEX code runs with this lab app's UID.
 * - Never performs mock loading, mock channel extraction, or mock stream generation.
 */
class OscarLabSession {

    private var loadedFile: File? = null
    private var pluginInstance: Plugin? = null
    private var activeApi: MainAPI? = null

    val isLoaded: Boolean
        get() = pluginInstance != null && activeApi != null

    fun inspectArchive(fileName: String, cs3Bytes: ByteArray): LabPluginInfo {
        val inspection = Cs3StaticInspector.inspectBytes(cs3Bytes)
        val abi = LabPluginRunner.checkOscarTvAbi()
        val manifest = inspection.manifest
        return LabPluginInfo(
            fileName = fileName,
            fileSizeBytes = inspection.sizeBytes,
            name = manifest?.name,
            internalClassName = manifest?.pluginClassName,
            version = manifest?.version,
            requiresResources = manifest?.requiresResources,
            sha256 = inspection.sha256,
            matchesKnownHash = inspection.sha256.equals(
                LabPluginRunner.KNOWN_OSCARTV_SHA256,
                ignoreCase = true
            ),
            hasSignature = inspection.hasSignature,
            hasValidDex = inspection.hasValidDex,
            coreAbiReady = abi.coreReady,
            oscarAbiReady = abi.oscarReady,
            missingAbiSymbols = abi.missingSymbols,
            settingsUiMissingSymbols = abi.settingsUiMissingSymbols
        )
    }

    suspend fun loadPlugin(
        context: Context,
        cs3Bytes: ByteArray,
        info: LabPluginInfo,
        userConfirmedUnsigned: Boolean,
        onLog: (LabLogLevel, String) -> Unit
    ): LoadSessionResult = withContext(Dispatchers.IO) {
        unload(onLog)

        if (!info.hasValidDex || info.internalClassName.isNullOrBlank()) {
            val msg = "الأرشيف غير صالح أو لا يحتوي على manifest.json / classes.dex صحيح."
            onLog(LabLogLevel.ERROR, msg)
            return@withContext LoadSessionResult(success = false, error = msg)
        }

        if (!info.oscarAbiReady) {
            val msg = "توافق ABI ناقص لمسار الاستخراج: ${info.missingAbiSymbols.joinToString()}"
            onLog(LabLogLevel.ERROR, msg)
            return@withContext LoadSessionResult(success = false, error = msg)
        }

        if (!info.hasSignature && !userConfirmedUnsigned) {
            val msg = "تم رفض التحميل: الإضافة غير موقّعة ولم يؤكد المستخدم وضع المختبر."
            onLog(LabLogLevel.WARN, msg)
            return@withContext LoadSessionResult(success = false, error = msg)
        }

        val isAndroidArt = try {
            System.getProperty("java.vm.name")?.contains("Dalvik", ignoreCase = true) == true
        } catch (_: Throwable) {
            false
        }
        if (!isAndroidArt) {
            val msg = "بيئة JVM ليست Android ART/Dalvik — لا يمكن تشغيل ملف classes.dex هنا."
            onLog(LabLogLevel.ERROR, msg)
            return@withContext LoadSessionResult(success = false, error = msg)
        }

        try {
            val pluginDir = File(context.codeCacheDir, "oscar_lab").apply { mkdirs() }
            val tempFile = File(pluginDir, "${info.sha256.take(16)}.cs3")
            if (tempFile.exists()) {
                tempFile.setWritable(true)
                tempFile.delete()
            }
            tempFile.writeBytes(cs3Bytes)
            // Mandatory on Android 14+ (API 34+) for PathClassLoader / DCL W^X policy.
            val readOnlyOk = tempFile.setReadOnly()
            loadedFile = tempFile
            onLog(
                LabLogLevel.INFO,
                "تم تجهيز ملف DEX في الذاكرة المؤقتة (readOnly=$readOnlyOk, size=${tempFile.length()}B)."
            )

            CloudStreamApp.context = context.applicationContext
            APIHolder.clearAllForTest()

            val classLoader = PathClassLoader(tempFile.absolutePath, context.classLoader)
            val pluginClassName = info.internalClassName
            val pluginClass = classLoader.loadClass(pluginClassName)
            onLog(LabLogLevel.INFO, "تم تحميل الكلاس: ${pluginClass.name}")

            val instance = pluginClass.getDeclaredConstructor().newInstance() as Plugin
            instance.filename = tempFile.name
            pluginInstance = instance
            onLog(LabLogLevel.INFO, "تم إنشاء Plugin instance بنجاح، جارٍ تنفيذ Plugin.load(context)...")

            instance.load(context.applicationContext)

            val registered = APIHolder.allProviders
            onLog(LabLogLevel.INFO, "اكتمل Plugin.load — عدد المزودين المسجّلين في APIHolder: ${registered.size}")

            val api = registered.firstOrNull {
                it.name.contains("oscar", ignoreCase = true)
            } ?: registered.firstOrNull()

            if (api == null) {
                val msg = "اكتمل Plugin.load لكن لم يتم تسجيل أي مزود MainAPI في APIHolder."
                onLog(LabLogLevel.ERROR, msg)
                unload(onLog)
                return@withContext LoadSessionResult(success = false, error = msg)
            }

            activeApi = api
            val types = api.supportedTypes.map { it.name }.toSet()
            onLog(
                LabLogLevel.SUCCESS,
                "تم تسجيل المزود '${api.name}' (mainPage=${api.mainPage.size}, types=${types.joinToString()})"
            )
            LoadSessionResult(
                success = true,
                registeredApiName = api.name,
                supportedTypes = types,
                mainPageCount = api.mainPage.size
            )
        } catch (t: Throwable) {
            val detail = formatThrowable(t)
            onLog(LabLogLevel.ERROR, "فشل تحميل الإضافة على ART: $detail")
            Log.e(TAG, detail, t)
            unload(onLog)
            LoadSessionResult(success = false, error = detail)
        }
    }

    suspend fun extractCategories(
        onLog: (LabLogLevel, String) -> Unit
    ): ExtractCategoriesResult = withContext(Dispatchers.IO) {
        val api = activeApi
        if (api == null) {
            val msg = "لا يوجد مزود MainAPI محمّل حالياً."
            onLog(LabLogLevel.ERROR, msg)
            return@withContext ExtractCategoriesResult(emptyList(), listOf(msg))
        }
        extractCategoriesFromProvider(
            api = api,
            maxPagesPerSection = MAX_PAGES_PER_SECTION,
            onLog = onLog
        )
    }

    internal suspend fun extractCategoriesFromProvider(
        api: MainAPI,
        maxPagesPerSection: Int = MAX_PAGES_PER_SECTION,
        onLog: (LabLogLevel, String) -> Unit
    ): ExtractCategoriesResult {
        val effectiveMaxPages = maxPagesPerSection.coerceAtLeast(1)
        val collected = linkedMapOf<String, MutableList<LabChannelItem>>()
        val seenUrlsPerCategory = mutableMapOf<String, MutableSet<String>>()
        val errors = mutableListOf<String>()
        var totalPagesFetched = 0

        val requests = if (api.mainPage.isNotEmpty()) {
            api.mainPage.map { MainPageRequest(it.name, it.data, it.horizontalImages) }
        } else {
            listOf(MainPageRequest("الرئيسية", ""))
        }

        onLog(
            LabLogLevel.INFO,
            "بدء استخراج التصنيفات من '${api.name}' (${requests.size} قسم، حد أقصى $effectiveMaxPages صفحة/قسم)..."
        )

        for (req in requests) {
            var page = 1
            var sectionPagesFetched = 0
            var sectionUniqueAdded = 0
            var sectionDuplicatesSkipped = 0
            var stopReason = "max_pages_limit($effectiveMaxPages)"

            while (page <= effectiveMaxPages) {
                try {
                    val home = api.getMainPage(page, req)
                    if (home == null) {
                        val err = "getMainPage('${req.name}', page=$page) أعادت null."
                        if (page == 1) {
                            errors.add(err)
                        }
                        onLog(LabLogLevel.WARN, err)
                        stopReason = "null_response"
                        break
                    }

                    sectionPagesFetched += 1
                    totalPagesFetched += 1
                    var newUniqueInPage = 0

                    for (section in home.items) {
                        val catName = section.name.ifBlank { req.name }.ifBlank { "غير مصنف" }
                        val bucket = collected.getOrPut(catName) { mutableListOf() }
                        val seenUrls = seenUrlsPerCategory.getOrPut(catName) { mutableSetOf() }

                        for (item in section.list) {
                            val normalizedUrl = item.url.trim()
                            if (normalizedUrl.isBlank() || item.name.isBlank()) continue
                            if (!seenUrls.add(normalizedUrl)) {
                                sectionDuplicatesSkipped += 1
                                continue
                            }
                            bucket.add(
                                LabChannelItem(
                                    id = "${catName}_${bucket.size}_${normalizedUrl.hashCode()}",
                                    categoryName = catName,
                                    name = item.name,
                                    url = normalizedUrl,
                                    typeName = item.type?.name ?: "Unknown",
                                    posterUrl = item.posterUrl,
                                    apiName = item.apiName.ifBlank { api.name }
                                )
                            )
                            newUniqueInPage += 1
                            sectionUniqueAdded += 1
                        }
                    }

                    if (!home.hasNext) {
                        stopReason = "hasNext=false"
                        break
                    }
                    if (newUniqueInPage == 0) {
                        stopReason = "no_new_unique_items"
                        break
                    }
                    if (page >= effectiveMaxPages) {
                        stopReason = "max_pages_limit($effectiveMaxPages)"
                        break
                    }
                    page += 1
                } catch (t: Throwable) {
                    val err = "فشل جلب '${req.name}' (صفحة $page): ${formatThrowable(t)}"
                    errors.add(err)
                    onLog(LabLogLevel.ERROR, err)
                    stopReason = "error"
                    break
                }
            }

            onLog(
                LabLogLevel.INFO,
                "قسم '${req.name}': الصفحات=$sectionPagesFetched | عناصر فريدة=$sectionUniqueAdded | مكررة محذوفة=$sectionDuplicatesSkipped | التوقف=$stopReason"
            )
        }

        val categories = collected.entries
            .filter { it.value.isNotEmpty() }
            .map { LabCategory(name = it.key, items = it.value.toList()) }

        val totalItems = categories.sumOf { it.items.size }
        if (categories.isNotEmpty()) {
            onLog(
                LabLogLevel.SUCCESS,
                "تم استخراج ${categories.size} تصنيف بإجمالي $totalItems عنصر فريد عبر $totalPagesFetched صفحة."
            )
        } else {
            onLog(LabLogLevel.WARN, "انتهى الاستخراج دون العثور على أي قنوات أو عناصر.")
        }

        return ExtractCategoriesResult(
            categories = categories,
            errors = errors,
            pagesFetched = totalPagesFetched
        )
    }

    suspend fun extractLinksForChannel(
        channel: LabChannelItem,
        onLog: (LabLogLevel, String) -> Unit
    ): ExtractLinksResult = withContext(Dispatchers.IO) {
        val api = activeApi
        if (api == null) {
            val msg = "لا يوجد مزود MainAPI محمّل حالياً."
            onLog(LabLogLevel.ERROR, msg)
            return@withContext ExtractLinksResult(error = msg)
        }

        try {
            onLog(LabLogLevel.INFO, "جارٍ استدعاء api.load لـ '${channel.name}'...")
            val loadRes = api.load(channel.url)
            if (loadRes == null) {
                val msg = "أعادت الدالة load() قيمة null للعنصر '${channel.name}'."
                onLog(LabLogLevel.ERROR, msg)
                return@withContext ExtractLinksResult(error = msg)
            }

            if (loadRes is TvSeriesLoadResponse && loadRes.episodes.isNotEmpty()) {
                val episodes = loadRes.episodes.mapIndexed { idx, ep ->
                    LabEpisodeItem(
                        id = "${idx}_${ep.data.hashCode()}",
                        name = ep.name?.ifBlank { null } ?: "الحلقة ${ep.episode ?: (idx + 1)}",
                        dataUrl = ep.data,
                        season = ep.season,
                        episode = ep.episode
                    )
                }
                val firstEp = episodes.first()
                onLog(
                    LabLogLevel.INFO,
                    "العنصر من نوع TvSeriesLoadResponse (${episodes.size} حلقة) — جارٍ استخراج روابط '${firstEp.name}'..."
                )
                val links = invokeLoadLinks(api, firstEp.dataUrl, firstEp.name, onLog)
                return@withContext ExtractLinksResult(episodes = episodes, links = links)
            }

            val dataUrl = when (loadRes) {
                is LiveStreamLoadResponse -> loadRes.dataUrl
                is MovieLoadResponse -> loadRes.dataUrl
                else -> loadRes.url
            }
            onLog(LabLogLevel.INFO, "النوع: ${loadRes::class.java.simpleName} — جارٍ استخراج روابط البث...")
            val links = invokeLoadLinks(api, dataUrl, channel.name, onLog)
            ExtractLinksResult(links = links)
        } catch (t: Throwable) {
            val err = "فشل استخراج روابط '${channel.name}': ${formatThrowable(t)}"
            onLog(LabLogLevel.ERROR, err)
            ExtractLinksResult(error = err)
        }
    }

    suspend fun extractLinksForEpisode(
        episode: LabEpisodeItem,
        onLog: (LabLogLevel, String) -> Unit
    ): ExtractLinksResult = withContext(Dispatchers.IO) {
        val api = activeApi
        if (api == null) {
            val msg = "لا يوجد مزود MainAPI محمّل حالياً."
            onLog(LabLogLevel.ERROR, msg)
            return@withContext ExtractLinksResult(error = msg)
        }
        try {
            val links = invokeLoadLinks(api, episode.dataUrl, episode.name, onLog)
            ExtractLinksResult(links = links)
        } catch (t: Throwable) {
            val err = "فشل استخراج روابط '${episode.name}': ${formatThrowable(t)}"
            onLog(LabLogLevel.ERROR, err)
            ExtractLinksResult(error = err)
        }
    }

    private suspend fun invokeLoadLinks(
        api: MainAPI,
        dataUrl: String,
        label: String,
        onLog: (LabLogLevel, String) -> Unit
    ): List<LabStreamLink> {
        val rawLinks = mutableListOf<ExtractorLink>()
        api.loadLinks(
            data = dataUrl,
            isCasting = false,
            subtitleCallback = {},
            callback = { rawLinks.add(it) }
        )

        val rawCount = rawLinks.size
        val validLinks = rawLinks.filter { it.url.isNotBlank() }
        val mapped = validLinks
            .sortedByDescending { it.quality }
            .mapIndexed { idx, link ->
                val format = when {
                    link.isM3u8 -> StreamFormat.HLS
                    link.isDash -> StreamFormat.DASH
                    else -> StreamFormat.VIDEO
                }
                val qLabel = Qualities.getStringByInt(link.quality).ifBlank { "Auto" }
                val mergedHeaders = link.getAllHeaders()
                LabStreamLink(
                    id = "${idx}_${link.url.hashCode()}",
                    label = "${link.name.ifBlank { link.source.ifBlank { "سيرفر ${idx + 1}" } }} • $qLabel • ${format.name}",
                    source = link.source,
                    url = link.url,
                    quality = link.quality,
                    qualityLabel = qLabel,
                    format = format,
                    referer = link.referer,
                    headers = mergedHeaders
                )
            }

        if (mapped.isEmpty()) {
            onLog(
                LabLogLevel.WARN,
                "loadLinks('$label') انتهت بدون روابط بث صالحة (raw=$rawCount, valid=0)."
            )
        } else {
            val first = mapped.first()
            val rawType = validLinks.maxByOrNull { it.quality }?.type?.name ?: "?"
            val headerKeys = first.headers.keys.joinToString().ifBlank { "none" }
            val hasReferer = first.referer.isNotBlank() ||
                first.headers.keys.any { it.equals("referer", ignoreCase = true) }
            val safeTarget = describeSafeStreamTarget(first.url)
            onLog(
                LabLogLevel.SUCCESS,
                "تم استخراج ${mapped.size} رابط بث لـ '$label' (raw=$rawCount, valid=${validLinks.size}) | " +
                    "type=$rawType | format=${first.format.name} | quality=${first.qualityLabel} | " +
                    "target=$safeTarget | headerKeys=[$headerKeys] | referer=${if (hasReferer) "present" else "none"}"
            )
        }
        return mapped
    }

    /** Returns only `scheme://host` + file extension (never query params, credentials, or token paths). */
    private fun describeSafeStreamTarget(rawUrl: String): String {
        return runCatching {
            val uri = java.net.URI(rawUrl.trim())
            val scheme = uri.scheme?.lowercase() ?: "no-scheme"
            val host = uri.host ?: "no-host"
            val port = if (uri.port > 0) ":${uri.port}" else ""
            val path = uri.path.orEmpty()
            val fileName = path.substringAfterLast('/')
            val ext = if (fileName.contains('.')) ".${fileName.substringAfterLast('.').lowercase().take(8)}" else "no-ext"
            val hasQuery = !uri.rawQuery.isNullOrEmpty()
            "$scheme://$host$port/…($ext, query=${if (hasQuery) "yes" else "no"})"
        }.getOrElse { "invalid-uri(${it::class.java.simpleName})" }
    }

    fun unload(onLog: ((LabLogLevel, String) -> Unit)? = null) {
        val hadPlugin = pluginInstance != null || loadedFile != null
        runCatching { pluginInstance?.beforeUnload() }
        pluginInstance = null
        activeApi = null
        APIHolder.clearAllForTest()
        CloudStreamApp.clearContext()
        loadedFile?.let { f ->
            runCatching {
                f.setWritable(true)
                f.delete()
            }
        }
        loadedFile = null
        if (hadPlugin) {
            onLog?.invoke(LabLogLevel.INFO, "تم تفريغ الإضافة وحذف النسخة المؤقتة.")
        }
    }

    private fun formatThrowable(t: Throwable): String {
        val cause = t.cause
        val base = "${t::class.java.simpleName}: ${t.message ?: "(no message)"}"
        val full = if (cause != null && cause !== t) {
            "$base | Cause: ${cause::class.java.simpleName}: ${cause.message ?: "(no message)"}"
        } else {
            base
        }
        return LabLogSanitizer.redact(full)
    }

    companion object {
        private const val TAG = "OscarLabSession"
        const val MAX_PAGES_PER_SECTION = 100
    }
}

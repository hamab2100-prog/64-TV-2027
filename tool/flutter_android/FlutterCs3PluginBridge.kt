package com.sixtyfourtv.sixty_four_tv

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.os.Handler
import android.os.Looper
import androidx.core.content.FileProvider
import com.lagradost.cloudstream3.CloudStreamApp
import com.example.data.SubscriptionManager
import com.sixtyfourtv.cloudstream.runtime.AndroidCs3ProviderLoader
import com.sixtyfourtv.cloudstream.runtime.Cs3CompatibilityAnalyzer
import com.sixtyfourtv.cloudstream.runtime.FilePluginCacheStore
import com.sixtyfourtv.cloudstream.runtime.MultiPluginManager
import com.sixtyfourtv.cloudstream.runtime.ParsedRepositoryResult
import com.sixtyfourtv.cloudstream.runtime.PluginCompatibilityStatus
import com.sixtyfourtv.cloudstream.runtime.PluginLoadStage
import com.sixtyfourtv.cloudstream.runtime.PluginLogSanitizer
import com.sixtyfourtv.cloudstream.runtime.PluginRegistryStore
import com.sixtyfourtv.cloudstream.runtime.PluginRepositoryParser
import com.sixtyfourtv.cloudstream.runtime.PluginRepositoryRecord
import com.sixtyfourtv.cloudstream.runtime.PluginSectionKey
import com.sixtyfourtv.cloudstream.runtime.PluginSourceType
import com.sixtyfourtv.cloudstream.runtime.RegisteredPluginRecord
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Flutter-facing adapter for the existing 64 TV CS3 runtime.
 *
 * CS3 code runs inside the host process and is NOT sandboxed. Installing a file never
 * executes it. Every plugin starts disabled; unsigned files require approval of the exact
 * SHA-256 digest, and the user must separately enable the plugin.
 */
class FlutterCs3PluginBridge(context: Context) : MethodChannel.MethodCallHandler {
    private val app = context.applicationContext
    private val subscriptionManager = SubscriptionManager(app)
    @Volatile private var runtimeInitialized = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val pluginDir = File(app.filesDir, "cloudstream_plugins").apply { mkdirs() }
    private val dexDir = File(app.codeCacheDir, "cloudstream_dex").apply { mkdirs() }
    private val registry = PluginRegistryStore(File(app.filesDir, "cloudstream_registry.json")) {
        android.util.Log.w("64TV-CS3", PluginLogSanitizer.redact(it))
    }
    private val cache = FilePluginCacheStore(File(app.cacheDir, "cloudstream_cache"))
    private val loader = AndroidCs3ProviderLoader(app, dexDir) {
        android.util.Log.i("64TV-CS3", PluginLogSanitizer.redact(it))
    }
    private val manager = MultiPluginManager(
        providerLoader = loader,
        cacheStore = cache,
        maxConcurrency = 2,
        onUnload = { pluginId -> loader.unload(pluginId) },
        logger = { android.util.Log.i("64TV-CS3", PluginLogSanitizer.redact(it)) }
    )
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    init {
        // Defer executable CS3 loading until a valid subscription session exists.
        CloudStreamApp.context = app
    }

    private fun ensureRuntimeInitialized() {
        if (runtimeInitialized || !subscriptionManager.isUserLoggedIn()) return
        synchronized(this) {
            if (runtimeInitialized || !subscriptionManager.isUserLoggedIn()) return
            registry.load().plugins.filter { it.enabled }.forEach { record ->
                val actualSha = runCatching {
                    val file = File(record.localFilePath)
                    require(file.isFile) { "CS3 file is missing" }
                    Cs3CompatibilityAnalyzer.analyzeBytes(file.readBytes(), app.classLoader).inspection.sha256
                }.getOrNull()
                val digestMatches = actualSha != null && actualSha.equals(record.sha256, true)
                val unsignedApprovalMatches = record.hasSignature ||
                    (record.userApprovedUnsigned && record.approvedSha256.equals(actualSha, true))
                if (digestMatches && unsignedApprovalMatches) {
                    manager.launchSyncPlugin(record)
                } else {
                    registry.upsertPlugin(record.copy(
                        enabled = false,
                        userApprovedUnsigned = false,
                        approvedSha256 = "",
                        lastError = "تم إيقاف الإضافة تلقائياً لأن ملفها أو بصمة الموافقة لم تعد مطابقة. أعد استيراد الملف وراجعه قبل الموافقة مجدداً."
                    ))
                }
            }
            runtimeInitialized = true
        }
    }

    private suspend fun deactivateRuntime() {
        if (!runtimeInitialized) return
        registry.load().plugins.filter { it.enabled }.forEach { record ->
            manager.removePlugin(record.pluginId, clearCache = false)
        }
        runtimeInitialized = false
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        scope.launch {
            try {
                if (call.method !in setOf("getSession", "login", "logout")) {
                    require(subscriptionManager.isUserLoggedIn()) { "سجّل الدخول بحساب اشتراك صالح قبل استخدام هذه الوظيفة." }
                    ensureRuntimeInitialized()
                }
                val value: Any? = when (call.method) {
                    "getSession" -> withContext(Dispatchers.IO) {
                        ensureRuntimeInitialized()
                        sessionSnapshot()
                    }
                    "login" -> withContext(Dispatchers.IO) {
                        val username = call.requiredString("username")
                        val code = call.requiredString("code")
                        val success = subscriptionManager.loginUser(username, code)
                        if (success) ensureRuntimeInitialized()
                        mapOf("success" to success).plus(sessionSnapshot())
                    }
                    "logout" -> withContext(Dispatchers.IO) {
                        deactivateRuntime()
                        subscriptionManager.logout()
                        sessionSnapshot()
                    }
                    "listPlugins" -> withContext(Dispatchers.IO) { listPlugins() }
                    "addUrl" -> withContext(Dispatchers.IO) {
                        val url = call.argument<String>("url") ?: error("رابط الإضافة مطلوب")
                        addUrl(url)
                    }
                    "importCs3" -> withContext(Dispatchers.IO) {
                        val bytes = call.argument<ByteArray>("bytes") ?: error("لم يتم استلام ملف CS3")
                        val name = call.argument<String>("fileName") ?: "plugin.cs3"
                        registerBytes(bytes, name, PluginSourceType.LOCAL_CS3, "", "")
                    }
                    "approveUnsigned" -> withContext(Dispatchers.IO) {
                        approveUnsigned(call.requiredString("pluginId"), call.requiredString("sha256"))
                    }
                    "setEnabled" -> withContext(Dispatchers.IO) {
                        setEnabled(call.requiredString("pluginId"), call.argument<Boolean>("enabled") == true)
                    }
                    "removePlugin" -> withContext(Dispatchers.IO) {
                        removePlugin(call.requiredString("pluginId"))
                    }
                    "downloadAndInstallApk" -> withContext(Dispatchers.IO) {
                        downloadAndInstallApk(
                            call.requiredString("url"),
                            call.argument<String>("sha256").orEmpty()
                        )
                    }
                    "inspectAppIntegrity" -> withContext(Dispatchers.IO) { inspectAppIntegrity() }
                    "listContent" -> withContext(Dispatchers.IO) {
                        listContent(call.argument<String>("section") ?: "MOVIE")
                    }
                    "resolvePlayableLinks" -> withContext(Dispatchers.IO) {
                        val id = call.requiredString("pluginId")
                        val url = call.requiredString("itemUrl")
                        val episode = call.argument<Boolean>("isEpisodeData") == true
                        val playback = manager.resolvePlayableLinks(id, url, episode).getOrThrow()
                        mapOf(
                            "pluginId" to playback.pluginId,
                            "title" to playback.title,
                            "combinedStreamUrl" to playback.combinedStreamUrl,
                            "primaryUrl" to playback.primaryUrl,
                            "headers" to playback.headers,
                            "isM3u8" to playback.isM3u8,
                            "isDash" to playback.isDash,
                            "serverCount" to playback.serverCount,
                            "subtitles" to playback.subtitles.map { mapOf("language" to it.first, "url" to it.second) }
                        )
                    }
                    "resolveSeriesDetails" -> withContext(Dispatchers.IO) {
                        val detail = manager.resolveSeriesDetails(
                            call.requiredString("pluginId"),
                            call.requiredString("itemUrl")
                        ).getOrThrow()
                        mapOf(
                            "pluginId" to detail.pluginId,
                            "itemUrl" to detail.itemUrl,
                            "title" to detail.title,
                            "plot" to detail.plot,
                            "posterUrl" to detail.posterUrl,
                            "backgroundUrl" to detail.backgroundUrl,
                            "year" to detail.year,
                            "rating" to detail.rating,
                            "tags" to detail.tags,
                            "isAnime" to detail.isAnime,
                            "seasons" to detail.seasons.map { (season, episodes) ->
                                mapOf("season" to season, "episodes" to episodes.map { episode ->
                                    mapOf(
                                        "dataUrl" to episode.dataUrl,
                                        "title" to episode.title,
                                        "season" to episode.season,
                                        "episodeNumber" to episode.episodeNumber,
                                        "posterUrl" to episode.posterUrl,
                                        "description" to episode.description,
                                        "rating" to episode.rating,
                                        "runtimeMinutes" to episode.runtimeMinutes
                                    )
                                })
                            }
                        )
                    }
                    "refreshPlugin" -> withContext(Dispatchers.IO) {
                        val record = findPlugin(call.requiredString("pluginId"))
                        require(record.enabled) { "فعّل الإضافة أولاً قبل تحديث محتواها" }
                        manager.syncPlugin(record)
                        listPlugins()
                    }
                    else -> null
                }
                mainHandler.post { result.success(value) }
            } catch (error: Throwable) {
                val message = PluginLogSanitizer.redact(error.message ?: error.javaClass.simpleName)
                mainHandler.post { result.error("64TV_CS3_ERROR", message, null) }
            }
        }
    }

    private fun MethodCall.requiredString(key: String): String =
        argument<String>(key)?.trim()?.takeIf { it.isNotEmpty() } ?: error("الحقل $key مطلوب")

    private fun sessionSnapshot(): Map<String, Any?> = mapOf(
        "isLoggedIn" to subscriptionManager.isUserLoggedIn(),
        "username" to subscriptionManager.getUsername(),
        "plan" to subscriptionManager.getSubscriptionPlan(),
        "expirationDate" to subscriptionManager.getExpirationDate()
    )

    private fun listPlugins(): List<Map<String, Any?>> {
        val states = manager.states.value
        return registry.load().plugins.map { record ->
            val state = states[record.pluginId]
            mapOf(
                "pluginId" to record.pluginId,
                "name" to record.displayName,
                "description" to record.description,
                "version" to record.version,
                "iconUrl" to record.iconUrl,
                "sourceUrl" to record.sourceUrl,
                "sha256" to record.sha256,
                "hasSignature" to record.hasSignature,
                "enabled" to record.enabled,
                "userApprovedUnsigned" to record.userApprovedUnsigned,
                "requiresApproval" to (!record.hasSignature && !record.userApprovedUnsigned),
                "approvedSha256" to record.approvedSha256,
                "compatibilityStatus" to record.compatibilityStatus.name,
                "compatibilityNote" to record.compatibilityNote,
                "missingDependencies" to record.missingDependencies,
                "sections" to record.effectiveSections().map { it.wireValue },
                "runtimeStage" to (state?.stage?.name ?: PluginLoadStage.IDLE.name),
                "runtimeError" to state?.errorMessage,
                "warning" to state?.warningMessage
            )
        }
    }

    private fun listContent(rawSection: String): List<Map<String, Any?>> {
        val section = PluginSectionKey.fromRaw(rawSection) ?: error("قسم المحتوى غير صالح")
        return manager.getMergedSectionItems(section).map { item ->
            mapOf(
                "pluginId" to item.pluginId,
                "pluginName" to item.pluginName,
                "section" to item.section.wireValue,
                "categoryName" to item.categoryName,
                "title" to item.title,
                "itemUrl" to item.itemUrl,
                "posterUrl" to item.posterUrl,
                "year" to item.year,
                "rating" to item.rating,
                "tvTypeName" to item.tvTypeName,
                "isAnime" to item.isAnime,
                "episodeCount" to item.episodeCount
            )
        }
    }

    private fun findPlugin(pluginId: String): RegisteredPluginRecord =
        registry.load().plugins.firstOrNull { it.pluginId == pluginId } ?: error("الإضافة غير مسجلة")

    private fun addUrl(rawUrl: String): List<Map<String, Any?>> {
        val url = PluginRepositoryParser.normalizeUrl(rawUrl)
        require(PluginRepositoryParser.isValidHttpUrl(url)) { "رابط المستودع غير صالح" }
        val now = System.currentTimeMillis()
        val result = addUrlRecursive(url, 0)
        registry.upsertRepository(
            PluginRepositoryRecord(
                repoUrl = url,
                title = PluginRepositoryParser.inferPluginNameFromUrl(url),
                lastSyncedAtMs = now,
                discoveredPluginCount = result.size
            )
        )
        return result
    }

    private fun addUrlRecursive(url: String, depth: Int): List<Map<String, Any?>> {
        require(depth <= 3) { "تجاوز المستودع الحد الأقصى للتداخل" }
        if (PluginRepositoryParser.isDirectCs3Url(url)) {
            val bytes = fetchBytes(url, MAX_CS3_BYTES)
            val record = registerBytes(
                bytes,
                PluginRepositoryParser.inferPluginNameFromUrl(url) + ".cs3",
                PluginSourceType.REMOTE_CS3,
                url,
                ""
            )
            return listOf(record)
        }
        val body = fetchText(url)
        return when (val parsed = PluginRepositoryParser.parseBody(url, body)) {
            is ParsedRepositoryResult.Invalid -> error(parsed.reason)
            is ParsedRepositoryResult.DirectCs3 -> addUrlRecursive(parsed.url, depth + 1)
            is ParsedRepositoryResult.PluginLists -> parsed.listUrls.take(20).flatMap { addUrlRecursive(it, depth + 1) }
            is ParsedRepositoryResult.Catalog -> parsed.plugins
                .filter { it.status > 0 }
                .take(MAX_PLUGINS_PER_REPOSITORY)
                .map { plugin ->
                    val bytes = fetchBytes(plugin.url, MAX_CS3_BYTES)
                    registerBytes(
                        bytes,
                        plugin.displayName + ".cs3",
                        PluginSourceType.REPOSITORY_ITEM,
                        plugin.url,
                        url,
                        plugin.displayName,
                        plugin.description,
                        plugin.version,
                        plugin.iconUrl,
                        plugin.tvTypes
                    )
                }
        }
    }

    private fun registerBytes(
        bytes: ByteArray,
        fileName: String,
        sourceType: PluginSourceType,
        sourceUrl: String,
        repoUrl: String,
        displayName: String = fileName.removeSuffix(".cs3"),
        description: String = "",
        version: Int = 1,
        iconUrl: String = "",
        tvTypes: List<String> = emptyList()
    ): Map<String, Any?> {
        require(bytes.isNotEmpty() && bytes.size <= MAX_CS3_BYTES) { "حجم ملف CS3 غير صالح" }
        val report = Cs3CompatibilityAnalyzer.analyzeBytes(bytes, app.classLoader)
        val inspection = report.inspection
        require(inspection.isValidArchive) { inspection.error ?: "أرشيف CS3 غير صالح" }
        require(inspection.hasValidDex) { "ملف classes.dex مفقود أو غير صالح" }
        val manifest = inspection.manifest ?: error("manifest.json مفقود أو غير صالح")
        require(!manifest.requiresResources) { "هذه الإضافة تتطلب موارد Android داخلية غير مدعومة" }
        val pluginClassName = manifest.pluginClassName?.trim().orEmpty()
        require(pluginClassName.isNotEmpty()) { "pluginClassName مفقود في manifest.json" }

        val sha = inspection.sha256
        val pluginId = "cs3_${sha.take(20)}"
        val target = File(pluginDir, "$pluginId.cs3")
        if (!target.exists() || target.length() != bytes.size.toLong()) {
            target.writeBytes(bytes)
        }
        val sections = PluginSectionKey.detectFromTvTypes(tvTypes)
        val record = RegisteredPluginRecord(
            pluginId = pluginId,
            displayName = manifest.name?.takeIf { it.isNotBlank() } ?: displayName,
            description = description,
            version = version,
            versionName = manifest.version?.toString().orEmpty(),
            sourceType = sourceType,
            sourceUrl = sourceUrl,
            repoUrl = repoUrl,
            localFilePath = target.absolutePath,
            iconUrl = iconUrl,
            sha256 = sha,
            pluginClassName = pluginClassName,
            apiVersion = manifest.version ?: version,
            hasSignature = inspection.hasSignature,
            hasValidDex = inspection.hasValidDex,
            dexMagic = inspection.dexMagic.orEmpty(),
            sizeBytes = inspection.sizeBytes,
            tvTypes = tvTypes,
            detectedSections = sections,
            assignedSections = sections,
            compatibilityStatus = report.status,
            missingDependencies = report.missingDependencies,
            optionalMissingDependencies = report.optionalMissingDependencies,
            usesWebViewChallenge = report.usesWebViewChallenge,
            compatibilityNote = report.summaryReason,
            enabled = false,
            userApprovedUnsigned = false,
            approvedSha256 = "",
            addedAtMs = System.currentTimeMillis(),
            updatedAtMs = System.currentTimeMillis()
        )
        registry.upsertPlugin(record)
        return mapOf(
            "pluginId" to record.pluginId,
            "name" to record.displayName,
            "sha256" to record.sha256,
            "hasSignature" to record.hasSignature,
            "enabled" to false,
            "requiresApproval" to !record.hasSignature,
            "compatibilityStatus" to record.compatibilityStatus.name,
            "compatibilityNote" to record.compatibilityNote,
            "sections" to record.effectiveSections().map { it.wireValue }
        )
    }

    private fun approveUnsigned(pluginId: String, sha256: String): Map<String, Any?> {
        val record = findPlugin(pluginId)
        require(!record.hasSignature) { "هذه الإضافة موقعة ولا تحتاج موافقة الإضافات غير الموقعة" }
        val bytes = File(record.localFilePath).readBytes()
        val currentSha = Cs3CompatibilityAnalyzer.analyzeBytes(bytes, app.classLoader).inspection.sha256
        require(currentSha.equals(sha256, true) && currentSha.equals(record.sha256, true)) {
            "بصمة SHA-256 لا تطابق الملف الحالي؛ أعد استيراد الإضافة"
        }
        val next = record.copy(
            userApprovedUnsigned = true,
            approvedSha256 = currentSha,
            updatedAtMs = System.currentTimeMillis()
        )
        registry.upsertPlugin(next)
        return mapOf("pluginId" to pluginId, "approved" to true, "sha256" to currentSha, "enabled" to false)
    }

    private suspend fun setEnabled(pluginId: String, enabled: Boolean): Map<String, Any?> {
        val record = findPlugin(pluginId)
        if (enabled && !record.hasSignature) {
            val approved = record.userApprovedUnsigned && record.approvedSha256.equals(record.sha256, true)
            require(approved) { "يجب الموافقة على بصمة SHA-256 لهذه الإضافة غير الموقعة أولاً" }
        }
        if (enabled) {
            require(record.missingDependencies.isEmpty()) {
                "اعتماديات الإضافة الأساسية ناقصة: ${record.missingDependencies.joinToString()}"
            }
            val currentSha = Cs3CompatibilityAnalyzer.analyzeBytes(File(record.localFilePath).readBytes(), app.classLoader).inspection.sha256
            require(currentSha.equals(record.sha256, true)) { "تغير ملف الإضافة بعد فحصه؛ أعد استيراده" }
        }
        val next = record.copy(enabled = enabled, updatedAtMs = System.currentTimeMillis())
        registry.upsertPlugin(next)
        if (enabled) {
            // Wait until provider loading and the first catalog synchronization have settled.
            // This prevents the Admin Room from reporting success while the plugin is still
            // silently loading or has already failed during DEX/provider initialization.
            manager.launchSyncPlugin(next).join()
        } else {
            // Unregister provider classes and cancel any in-flight sync while retaining cache.
            manager.removePlugin(pluginId, clearCache = false)
            manager.markDisabled(next)
        }
        return listPlugins().first { it["pluginId"] == pluginId }
    }

    @Suppress("DEPRECATION")
    private fun inspectAppIntegrity(): Map<String, Any?> {
        val packageManager = app.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val packageInfo = packageManager.getPackageInfo(app.packageName, flags)
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.longVersionCode
        } else {
            packageInfo.versionCode.toLong()
        }
        val isDebuggable = (app.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        return mapOf(
            "packageName" to app.packageName,
            "versionName" to packageInfo.versionName.orEmpty(),
            "versionCode" to versionCode,
            "isDebuggable" to isDebuggable,
            "signingCertSha256" to signingCertificateDigests(packageInfo).sorted()
        )
    }

    private fun downloadAndInstallApk(rawUrl: String, expectedSha256: String): Map<String, Any?> {
        val uri = Uri.parse(rawUrl.trim())
        require(uri.scheme.equals("https", true) && !uri.host.isNullOrBlank()) {
            "رابط تحديث التطبيق يجب أن يستخدم HTTPS."
        }

        val updateDir = File(app.cacheDir, "updates").apply { mkdirs() }
        val apkFile = File(updateDir, "64tv-update.apk")
        val digest = MessageDigest.getInstance("SHA-256")
        val request = Request.Builder()
            .url(uri.toString())
            .header("User-Agent", "64TV-Android-Updater")
            .get()
            .build()

        val updater = http.newBuilder()
            .readTimeout(120, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.MINUTES)
            .build()
        updater.newCall(request).execute().use { response ->
            val finalUrl = response.request.url
            val finalHost = finalUrl.host.lowercase()
            require(finalUrl.isHttps && (
                finalHost == "github.com" ||
                    finalHost == "githubusercontent.com" ||
                    finalHost.endsWith(".githubusercontent.com")
            )) { "تم تحويل رابط التحديث إلى مضيف غير موثوق." }
            require(response.isSuccessful) { "فشل تنزيل التحديث (HTTP ${response.code})." }
            val body = response.body ?: error("ملف التحديث فارغ.")
            require(body.contentLength() <= 0 || body.contentLength() <= MAX_APK_BYTES) {
                "حجم ملف التحديث يتجاوز الحد المسموح (250 MB)."
            }
            var total = 0L
            FileOutputStream(apkFile).use { output ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= MAX_APK_BYTES) { "حجم ملف التحديث يتجاوز الحد المسموح (250 MB)." }
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                    }
                    output.flush()
                }
            }
        }

        val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
        if (expectedSha256.isNotBlank()) {
            val normalizedExpected = expectedSha256.trim().removePrefix("sha256:").replace(":", "")
            require(actualSha256.equals(normalizedExpected, true)) {
                "فشل التحقق من SHA-256 لملف التحديث؛ تم رفض التثبيت."
            }
        }

        @Suppress("DEPRECATION")
        val archiveInfo = app.packageManager.getPackageArchiveInfo(
            apkFile.absolutePath,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES
            else PackageManager.GET_SIGNATURES
        ) ?: error("الملف الذي تم تنزيله ليس APK صالحاً.")

        require(archiveInfo.packageName == app.packageName) {
            "معرّف الحزمة في التحديث لا يطابق تطبيق 64 TV المثبت."
        }

        @Suppress("DEPRECATION")
        val installedInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_SIGNATURES)
        }
        val installedSigners = signingCertificateDigests(installedInfo)
        val updateSigners = signingCertificateDigests(archiveInfo)
        require(installedSigners.isNotEmpty() && updateSigners.isNotEmpty() &&
            installedSigners.intersect(updateSigners).isNotEmpty()) {
            "شهادة توقيع التحديث لا تطابق شهادة التطبيق المثبت؛ لن يتم فتح التثبيت."
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !app.packageManager.canRequestPackageInstalls()
        ) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${app.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            app.startActivity(settingsIntent)
            return mapOf(
                "status" to "permission_required",
                "message" to "اسمح لـ64 TV بتثبيت التحديثات من هذا المصدر، ثم أعد الضغط على تنزيل وتثبيت."
            )
        }

        val apkUri = FileProvider.getUriForFile(
            app,
            "${app.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        app.startActivity(installIntent)
        return mapOf(
            "status" to "installer_opened",
            "message" to "تم التحقق من ملف التحديث وفتح مثبت Android.",
            "sha256" to actualSha256
        )
    }

    @Suppress("DEPRECATION")
    private fun signingCertificateDigests(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return emptySet()
            if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners
            else signingInfo.signingCertificateHistory
        } else {
            info.signatures.orEmpty()
        }
        return signatures.map { signature ->
            MessageDigest.getInstance("SHA-256")
                .digest(signature.toByteArray())
                .joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    private suspend fun removePlugin(pluginId: String): Boolean {
        val record = findPlugin(pluginId)
        manager.removePlugin(pluginId, clearCache = true)
        registry.removePlugin(pluginId)
        File(record.localFilePath).delete()
        return true
    }

    private fun fetchText(url: String): String {
        val request = Request.Builder().url(url).header("Accept", "application/json").build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("فشل تحميل المستودع (HTTP ${response.code})")
            val body = response.body ?: error("استجابة المستودع فارغة")
            require(body.contentLength() <= 0 || body.contentLength() <= MAX_REPOSITORY_BYTES) {
                "ملف المستودع أكبر من الحد المسموح"
            }
            val output = ByteArrayOutputStream()
            body.byteStream().use { input ->
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= MAX_REPOSITORY_BYTES) { "ملف المستودع أكبر من الحد المسموح" }
                    output.write(buffer, 0, count)
                }
            }
            return output.toByteArray().toString(Charsets.UTF_8).removePrefix("\uFEFF")
        }
    }

    private fun fetchBytes(url: String, maxBytes: Int): ByteArray {
        val request = Request.Builder().url(url).build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("فشل تحميل الإضافة (HTTP ${response.code})")
            val body = response.body ?: error("ملف الإضافة فارغ")
            require(body.contentLength() <= 0 || body.contentLength() <= maxBytes) { "حجم الإضافة يتجاوز 20MB" }
            val output = ByteArrayOutputStream()
            body.byteStream().use { input ->
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= maxBytes) { "حجم الإضافة يتجاوز 20MB" }
                    output.write(buffer, 0, count)
                }
            }
            return output.toByteArray()
        }
    }

    fun dispose() {
        scope.cancel()
        manager.shutdown()
        CloudStreamApp.clearContext()
        http.dispatcher.executorService.shutdown()
        http.connectionPool.evictAll()
    }

    companion object {
        private const val MAX_CS3_BYTES = 20 * 1024 * 1024
        private const val MAX_REPOSITORY_BYTES = 2 * 1024 * 1024
        private const val MAX_APK_BYTES = 250L * 1024L * 1024L
        private const val MAX_PLUGINS_PER_REPOSITORY = 100
    }
}

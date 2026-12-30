package com.sixtyfourtv.cloudstream.runtime

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipInputStream

/**
 * Purely static compatibility report produced by inspecting a `.cs3` archive's
 * `manifest.json` and `classes.dex` string table **without** loading or executing DEX bytecode.
 *
 * Classpath probes use `Class.forName(name, false, classLoader)` so static initializers never run.
 */
data class Cs3CompatibilityReport(
    val inspection: Cs3InspectionResult,
    val status: PluginCompatibilityStatus,
    val missingDependencies: List<String> = emptyList(),
    val optionalMissingDependencies: List<String> = emptyList(),
    val requiresSettingsUi: Boolean = false,
    val usesWebViewChallenge: Boolean = false,
    val requiresAppCompatActivityHost: Boolean = false,
    val minimumAndroidApi: Int? = null,
    val summaryReason: String = ""
)

object Cs3CompatibilityAnalyzer {
    private const val MAX_DEX_READ_BYTES = 16 * 1024 * 1024

    private data class DependencyRule(
        val dexPrefix: String,
        val probeClassName: String,
        val coordinateLabel: String,
        val optionalSettingsOnly: Boolean
    )

    private val DEPENDENCY_RULES = listOf(
        DependencyRule(
            dexPrefix = "Lorg/jsoup/",
            probeClassName = "org.jsoup.Jsoup",
            coordinateLabel = "org.jsoup:jsoup",
            optionalSettingsOnly = false
        ),
        DependencyRule(
            dexPrefix = "Lcom/lagradost/nicehttp/",
            probeClassName = "com.lagradost.nicehttp.Requests",
            coordinateLabel = "com.lagradost.nicehttp",
            optionalSettingsOnly = false
        ),
        DependencyRule(
            dexPrefix = "Lokhttp3/",
            probeClassName = "okhttp3.OkHttpClient",
            coordinateLabel = "com.squareup.okhttp3:okhttp",
            optionalSettingsOnly = false
        ),
        DependencyRule(
            dexPrefix = "Lcom/fasterxml/jackson/",
            probeClassName = "com.fasterxml.jackson.databind.ObjectMapper",
            coordinateLabel = "com.fasterxml.jackson",
            optionalSettingsOnly = false
        ),
        DependencyRule(
            dexPrefix = "Lkotlinx/serialization/",
            probeClassName = "kotlinx.serialization.json.Json",
            coordinateLabel = "org.jetbrains.kotlinx:kotlinx-serialization-json",
            optionalSettingsOnly = false
        ),
        DependencyRule(
            dexPrefix = "Landroidx/preference/",
            probeClassName = "androidx.preference.PreferenceFragmentCompat",
            coordinateLabel = "androidx.preference:preference",
            optionalSettingsOnly = true
        ),
        DependencyRule(
            dexPrefix = "Lcom/google/android/material/bottomsheet/",
            probeClassName = "com.google.android.material.bottomsheet.BottomSheetDialogFragment",
            coordinateLabel = "com.google.android.material:material",
            optionalSettingsOnly = true
        ),
        DependencyRule(
            dexPrefix = "Landroidx/appcompat/app/AppCompatActivity;",
            probeClassName = "androidx.appcompat.app.AppCompatActivity",
            coordinateLabel = "androidx.appcompat:appcompat",
            optionalSettingsOnly = true
        )
    )

    fun analyzeBytes(
        bytes: ByteArray,
        classLoader: ClassLoader = Cs3CompatibilityAnalyzer::class.java.classLoader
            ?: Thread.currentThread().contextClassLoader,
        isAppCompatHostAvailable: Boolean = false,
        deviceApiLevel: Int? = null
    ): Cs3CompatibilityReport {
        val inspection = Cs3StaticInspector.inspectBytes(bytes)
        if (!inspection.isValidArchive) {
            return Cs3CompatibilityReport(
                inspection = inspection,
                status = PluginCompatibilityStatus.INCOMPATIBLE,
                summaryReason = inspection.error ?: "ملف CS3 تالف أو ليس أرشيف ZIP صالحاً"
            )
        }
        if (!inspection.hasValidDex) {
            return Cs3CompatibilityReport(
                inspection = inspection,
                status = PluginCompatibilityStatus.INCOMPATIBLE,
                summaryReason = "ملف classes.dex مفقود أو بصيغة غير مدعومة (${inspection.dexMagic ?: "none"})"
            )
        }
        val manifest = inspection.manifest
        if (manifest == null || manifest.pluginClassName.isNullOrBlank()) {
            return Cs3CompatibilityReport(
                inspection = inspection,
                status = PluginCompatibilityStatus.INCOMPATIBLE,
                summaryReason = "manifest.json مفقود أو لا يحتوي على pluginClassName صالح"
            )
        }
        if (manifest.requiresResources) {
            return Cs3CompatibilityReport(
                inspection = inspection,
                status = PluginCompatibilityStatus.INCOMPATIBLE,
                summaryReason = "الإضافة تتطلب موارد Android داخلية (requiresResources=true) غير مدعومة حالياً"
            )
        }

        // DEX versions were introduced progressively by Android releases.
        // Reject a package before DexClassLoader when the installed ART cannot parse its DEX format.
        val dexVersion = inspection.dexMagic?.takeLast(3)
        val minimumAndroidApi = when (dexVersion) {
            "035" -> 21
            "037" -> 24
            "038" -> 26
            "039" -> 28
            "040" -> 29
            else -> Int.MAX_VALUE
        }
        if (deviceApiLevel != null && deviceApiLevel < minimumAndroidApi) {
            return Cs3CompatibilityReport(
                inspection = inspection,
                status = PluginCompatibilityStatus.INCOMPATIBLE,
                minimumAndroidApi = minimumAndroidApi,
                summaryReason = "صيغة DEX " + (dexVersion ?: "غير معروفة") +
                    " تتطلب Android API " + minimumAndroidApi +
                    "، بينما الجهاز يعمل بـ API " + deviceApiLevel
            )
        }

        val dexBytes = extractClassesDexBounded(bytes)
        val strings = if (dexBytes != null) readDexStrings(dexBytes) else emptyList()

        val missingCore = mutableListOf<String>()
        val missingOptional = mutableListOf<String>()

        for (rule in DEPENDENCY_RULES) {
            val referenced = strings.any { it.startsWith(rule.dexPrefix) }
            if (!referenced) continue
            val available = isClassPresent(rule.probeClassName, classLoader)
            if (!available) {
                if (rule.optionalSettingsOnly) {
                    missingOptional.add(rule.coordinateLabel)
                } else {
                    missingCore.add(rule.coordinateLabel)
                }
            }
        }

        val requiresSettingsUi = strings.any {
            it.startsWith("Landroidx/preference/") ||
                it.contains("BottomSheetDialogFragment") ||
                it == "setOpenSettings"
        }
        val usesAppCompat = strings.any { it == "Landroidx/appcompat/app/AppCompatActivity;" }
        val usesWebViewChallenge = strings.any { it == "Landroid/webkit/WebView;" } &&
            strings.any { s -> s.contains("Cloudflare", ignoreCase = true) || s.contains("SslErrorHandler") }

        val needsAppCompatHost = usesAppCompat && !isAppCompatHostAvailable
        val notes = mutableListOf<String>()

        if (missingCore.isNotEmpty()) {
            notes.add("اعتماديات أساسية ناقصة: ${missingCore.joinToString(", ")}")
        }
        if (missingOptional.isNotEmpty()) {
            notes.add("اعتماديات اختيارية لواجهة الإعدادات ناقصة: ${missingOptional.joinToString(", ")}")
        }
        if (usesWebViewChallenge) {
            notes.add("تتضمن الإضافة مسار WebView/Cloudflare غير مدعوم — لا يتجاوز التطبيق أنظمة الحماية")
        }
        if (needsAppCompatHost) {
            notes.add("تطلب AppCompatActivity بينما Host التطبيق يعتمد ComponentActivity")
        }

        val status = when {
            missingCore.isNotEmpty() -> PluginCompatibilityStatus.NEEDS_DEPENDENCIES
            !inspection.hasSignature -> PluginCompatibilityStatus.PENDING_APPROVAL
            else -> PluginCompatibilityStatus.COMPATIBLE_READY
        }

        val summary = when {
            notes.isNotEmpty() -> notes.joinToString(" • ")
            inspection.hasSignature -> "فحص ساكن ناجح — تم التحقق من التوقيع تشفيرياً"
            inspection.hasSignatureEntries -> "فحص ساكن ناجح — توجد ملفات توقيع لكن لم يتم التحقق منها تشفيرياً؛ يلزم اعتماد SHA-256 وموافقة المدير"
            else -> "فحص ساكن ناجح — الإضافة غير موقّعة؛ يلزم اعتماد SHA-256 وموافقة المدير"
        }

        return Cs3CompatibilityReport(
            inspection = inspection,
            status = status,
            missingDependencies = missingCore.distinct(),
            optionalMissingDependencies = missingOptional.distinct(),
            requiresSettingsUi = requiresSettingsUi,
            usesWebViewChallenge = usesWebViewChallenge,
            requiresAppCompatActivityHost = needsAppCompatHost,
            summaryReason = summary
        )
    }

    fun probeClasspath(
        classLoader: ClassLoader = Cs3CompatibilityAnalyzer::class.java.classLoader
            ?: Thread.currentThread().contextClassLoader
    ): Map<String, Boolean> {
        val result = linkedMapOf<String, Boolean>()
        for (rule in DEPENDENCY_RULES) {
            result[rule.coordinateLabel] = isClassPresent(rule.probeClassName, classLoader)
        }
        return result
    }

    internal fun isClassPresent(className: String, classLoader: ClassLoader): Boolean {
        return try {
            Class.forName(className, false, classLoader)
            true
        } catch (_: Throwable) {
            false
        }
    }

    internal fun readDexStrings(dex: ByteArray): List<String> {
        if (dex.size < 112) return emptyList()
        if (dex[0] != 'd'.code.toByte() ||
            dex[1] != 'e'.code.toByte() ||
            dex[2] != 'x'.code.toByte() ||
            dex[3] != '\n'.code.toByte()
        ) {
            return emptyList()
        }
        return try {
            val buf = ByteBuffer.wrap(dex).order(ByteOrder.LITTLE_ENDIAN)
            val stringIdsSize = buf.getInt(56)
            val stringIdsOff = buf.getInt(60)
            if (stringIdsSize <= 0 || stringIdsOff < 0 || stringIdsOff + stringIdsSize * 4L > dex.size) {
                return emptyList()
            }
            val result = ArrayList<String>(stringIdsSize.coerceAtMost(200_000))
            val maxItems = stringIdsSize.coerceAtMost(200_000)
            for (i in 0 until maxItems) {
                val strDataOff = buf.getInt(stringIdsOff + i * 4)
                if (strDataOff < 0 || strDataOff >= dex.size) continue
                var p = strDataOff
                // Skip ULEB128 UTF-16 length prefix
                var guard = 0
                while (p < dex.size && (dex[p].toInt() and 0x80) != 0 && guard < 5) {
                    p++
                    guard++
                }
                p++ // advance past final byte of ULEB128
                if (p >= dex.size) continue
                var end = p
                while (end < dex.size && dex[end] != 0.toByte()) {
                    end++
                }
                result.add(String(dex, p, end - p, Charsets.UTF_8))
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun extractClassesDexBounded(zipBytes: ByteArray): ByteArray? {
        return try {
            ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && entry.name.removePrefix("./") == "classes.dex") {
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val read = zis.read(buf)
                            if (read <= 0) break
                            total += read
                            if (total > MAX_DEX_READ_BYTES) return null
                            out.write(buf, 0, read)
                        }
                        return out.toByteArray()
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
                null
            }
        } catch (_: Exception) {
            null
        }
    }
}

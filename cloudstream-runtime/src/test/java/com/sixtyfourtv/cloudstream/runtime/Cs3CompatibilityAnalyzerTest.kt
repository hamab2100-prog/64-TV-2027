package com.sixtyfourtv.cloudstream.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class Cs3CompatibilityAnalyzerTest {

    @get:Rule
    val tempDir = TemporaryFolder()

    /**
     * Builds a minimal valid `dex\n035\0` header + string_ids + string_data table
     * purely in memory for static analyzer unit testing (no bytecode is executed).
     */
    private fun buildMinimalDexWithStrings(strings: List<String>): ByteArray {
        val sorted = strings.distinct().sorted()
        val headerSize = 112
        val stringIdsOff = headerSize
        val stringDataStart = stringIdsOff + sorted.size * 4

        val dataOut = ByteArrayOutputStream()
        val offsets = IntArray(sorted.size)
        for ((idx, s) in sorted.withIndex()) {
            offsets[idx] = stringDataStart + dataOut.size()
            val utf8 = s.toByteArray(Charsets.UTF_8)
            // Single-byte ULEB128 length for test strings (< 128 chars)
            dataOut.write(s.length.coerceAtMost(127))
            dataOut.write(utf8)
            dataOut.write(0)
        }
        val stringData = dataOut.toByteArray()
        val totalSize = stringDataStart + stringData.size

        val buf = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(byteArrayOf('d'.code.toByte(), 'e'.code.toByte(), 'x'.code.toByte(), '\n'.code.toByte(), '0'.code.toByte(), '3'.code.toByte(), '5'.code.toByte(), 0))
        buf.putInt(32, totalSize)
        buf.putInt(36, headerSize)
        buf.putInt(40, 0x12345678)
        buf.putInt(56, sorted.size)
        buf.putInt(60, stringIdsOff)
        buf.position(stringIdsOff)
        for (off in offsets) {
            buf.putInt(off)
        }
        buf.position(stringDataStart)
        buf.put(stringData)
        return buf.array()
    }

    private fun buildCs3Zip(
        manifestJson: String?,
        dexBytes: ByteArray?,
        signed: Boolean = false
    ): ByteArray {
        return ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                if (manifestJson != null) {
                    zos.putNextEntry(ZipEntry("manifest.json"))
                    zos.write(manifestJson.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
                if (dexBytes != null) {
                    zos.putNextEntry(ZipEntry("classes.dex"))
                    zos.write(dexBytes)
                    zos.closeEntry()
                }
                if (signed) {
                    zos.putNextEntry(ZipEntry("META-INF/CERT.RSA"))
                    zos.write(byteArrayOf(1, 2, 3, 4))
                    zos.closeEntry()
                }
            }
            baos.toByteArray()
        }
    }

    @Test
    fun jsoupIsAvailableOnRuntimeClasspathAndNotReportedMissing() {
        val dex = buildMinimalDexWithStrings(
            listOf(
                "Lorg/jsoup/Jsoup;",
                "Lorg/jsoup/nodes/Document;",
                "Lcom/lagradost/nicehttp/Requests;",
                "Lokhttp3/OkHttpClient;"
            )
        )
        val zip = buildCs3Zip(
            manifestJson = """{"pluginClassName":"com.test.Scraper","name":"Scraper","version":1,"requiresResources":false}""",
            dexBytes = dex,
            signed = true
        )
        val report = Cs3CompatibilityAnalyzer.analyzeBytes(zip)
        assertEquals(PluginCompatibilityStatus.PENDING_APPROVAL, report.status)
        assertTrue("Expected jsoup to be present on classpath", report.missingDependencies.isEmpty())
        assertFalse(report.usesWebViewChallenge)
    }

    @Test
    fun optionalSettingsAndWebViewCloudflareFlagsAreReportedHonestly() {
        val dex = buildMinimalDexWithStrings(
            listOf(
                "Lorg/jsoup/Jsoup;",
                "Landroidx/preference/PreferenceFragmentCompat;",
                "Lcom/google/android/material/bottomsheet/BottomSheetDialogFragment;",
                "Landroidx/appcompat/app/AppCompatActivity;",
                "Landroid/webkit/WebView;",
                "Landroid/webkit/SslErrorHandler;",
                "CloudflareSolver",
                "setOpenSettings"
            )
        )
        val zip = buildCs3Zip(
            manifestJson = """{"pluginClassName":"com.test.Complex","name":"Complex","version":2,"requiresResources":false}""",
            dexBytes = dex,
            signed = false
        )
        // Simulate a host where the optional UI libraries are genuinely absent,
        // while delegating all core dependencies (including jsoup) to the real test classpath.
        val optionalMissingLoader = object : ClassLoader(Cs3CompatibilityAnalyzer::class.java.classLoader) {
            override fun loadClass(name: String, resolve: Boolean): Class<*> {
                if (
                    name.startsWith("androidx.preference.") ||
                    name.startsWith("com.google.android.material.") ||
                    name.startsWith("androidx.appcompat.")
                ) {
                    throw ClassNotFoundException(name)
                }
                return super.loadClass(name, resolve)
            }
        }
        val report = Cs3CompatibilityAnalyzer.analyzeBytes(
            zip,
            classLoader = optionalMissingLoader,
            isAppCompatHostAvailable = false
        )
        assertEquals(PluginCompatibilityStatus.PENDING_APPROVAL, report.status)
        assertTrue(report.missingDependencies.isEmpty())
        assertTrue(report.requiresSettingsUi)
        assertTrue(report.usesWebViewChallenge)
        assertTrue(report.requiresAppCompatActivityHost)
        assertTrue(report.optionalMissingDependencies.contains("androidx.preference:preference"))
        assertTrue(report.optionalMissingDependencies.contains("com.google.android.material:material"))
        assertTrue(report.optionalMissingDependencies.contains("androidx.appcompat:appcompat"))
        assertTrue(report.summaryReason.contains("WebView/Cloudflare"))
    }

    @Test
    fun missingCoreDependencyReportsNeedsDependenciesStatus() {
        val dex = buildMinimalDexWithStrings(listOf("Lorg/jsoup/Jsoup;"))
        val zip = buildCs3Zip(
            manifestJson = """{"pluginClassName":"com.test.NeedsJsoup","name":"NeedsJsoup","version":1}""",
            dexBytes = dex,
            signed = true
        )
        // Use a restricted classloader that cannot see org.jsoup.Jsoup
        val emptyLoader = object : ClassLoader(null) {}
        val report = Cs3CompatibilityAnalyzer.analyzeBytes(zip, classLoader = emptyLoader)
        assertEquals(PluginCompatibilityStatus.NEEDS_DEPENDENCIES, report.status)
        assertTrue(report.missingDependencies.contains("org.jsoup:jsoup"))
    }

    @Test
    fun corruptMissingDexAndRequiresResourcesReportIncompatible() {
        val corrupt = Cs3CompatibilityAnalyzer.analyzeBytes("not-a-zip".toByteArray())
        assertEquals(PluginCompatibilityStatus.INCOMPATIBLE, corrupt.status)

        val noDex = buildCs3Zip(
            manifestJson = """{"pluginClassName":"com.test.NoDex","name":"NoDex","version":1}""",
            dexBytes = null
        )
        assertEquals(PluginCompatibilityStatus.INCOMPATIBLE, Cs3CompatibilityAnalyzer.analyzeBytes(noDex).status)

        val resDex = buildCs3Zip(
            manifestJson = """{"pluginClassName":"com.test.Res","name":"Res","version":1,"requiresResources":true}""",
            dexBytes = buildMinimalDexWithStrings(listOf("Lokhttp3/OkHttpClient;"))
        )
        val resReport = Cs3CompatibilityAnalyzer.analyzeBytes(resDex)
        assertEquals(PluginCompatibilityStatus.INCOMPATIBLE, resReport.status)
        assertTrue(resReport.summaryReason.contains("requiresResources"))
    }

    @Test
    fun registryPersistsCompatibilityFieldsAcrossRestart() {
        val file = tempDir.newFile("compat_registry.json")
        val store1 = PluginRegistryStore(file)
        store1.upsertPlugin(
            RegisteredPluginRecord(
                pluginId = "compat_1",
                displayName = "Compat Plugin",
                sourceType = PluginSourceType.LOCAL_CS3,
                compatibilityStatus = PluginCompatibilityStatus.NEEDS_DEPENDENCIES,
                missingDependencies = listOf("org.jsoup:jsoup"),
                optionalMissingDependencies = listOf("androidx.preference:preference"),
                usesWebViewChallenge = true,
                compatibilityNote = "test note",
                enabled = false
            )
        )
        val loaded = PluginRegistryStore(file).load().plugins.first()
        assertEquals(PluginCompatibilityStatus.NEEDS_DEPENDENCIES, loaded.compatibilityStatus)
        assertEquals(listOf("org.jsoup:jsoup"), loaded.missingDependencies)
        assertEquals(listOf("androidx.preference:preference"), loaded.optionalMissingDependencies)
        assertTrue(loaded.usesWebViewChallenge)
        assertEquals("test note", loaded.compatibilityNote)
    }

    @Test
    fun probeClasspathReportsActualVisibilityHonestly() {
        val probe = Cs3CompatibilityAnalyzer.probeClasspath()
        assertEquals(true, probe["org.jsoup:jsoup"])
        assertEquals(true, probe["com.squareup.okhttp3:okhttp"])
        assertEquals(true, probe["androidx.preference:preference"])
        assertEquals(true, probe["androidx.appcompat:appcompat"])
    }

    @Test
    fun signatureFilesAloneDoNotCountAsVerifiedSignature() {
        val dex = buildMinimalDexWithStrings(listOf("Lokhttp3/OkHttpClient;"))
        val archive = buildCs3Zip(
            manifestJson = """{"pluginClassName":"com.example.Untrusted","name":"Untrusted","version":1}""",
            dexBytes = dex,
            signed = true
        )

        val inspection = Cs3StaticInspector.inspectBytes(archive)

        assertTrue(inspection.isValidArchive)
        assertTrue(inspection.signatureEntries.isNotEmpty())
        assertFalse("Unverified signature files must not bypass SHA approval", inspection.hasSignature)
        assertEquals(PluginCompatibilityStatus.PENDING_APPROVAL, Cs3CompatibilityAnalyzer.analyzeBytes(archive).status)
    }

    @Test
    fun oversizedUnknownZipEntryIsRejectedByExpandedSizeLimit() {
        val dex = buildMinimalDexWithStrings(listOf("Lokhttp3/OkHttpClient;"))
        val archive = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("manifest.json"))
                zos.write("""{"pluginClassName":"com.example.Large","name":"Large","version":1}""".toByteArray())
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("classes.dex"))
                zos.write(dex)
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("assets/large.bin"))
                zos.write(ByteArray(17 * 1024 * 1024))
                zos.closeEntry()
            }
            baos.toByteArray()
        }

        val inspection = Cs3StaticInspector.inspectBytes(archive)
        assertFalse(inspection.isValidArchive)
        assertTrue(inspection.error.orEmpty().contains("safe size limit"))
    }

    @Test
    fun staticInspectorAcceptsBomUnknownManifestFieldsAndDotSlashEntries() {
        val dex = buildMinimalDexWithStrings(listOf("Lokhttp3/OkHttpClient;"))
        val manifestWithBomAndExtras = "\uFEFF" + """
            {
              "pluginClassName": "com.example.RealPlugin",
              "name": "Real Plugin",
              "version": 4,
              "requiresResources": false,
              "authors": ["Someone"],
              "tvTypes": ["Live", "Movie"],
              "status": 1,
              "repositoryUrl": "https://example.invalid/repo.json",
              "customUnknownField": true
            }
        """.trimIndent()
        val zip = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("./manifest.json"))
                zos.write(manifestWithBomAndExtras.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("./classes.dex"))
                zos.write(dex)
                zos.closeEntry()
            }
            baos.toByteArray()
        }
        val report = Cs3CompatibilityAnalyzer.analyzeBytes(zip)
        assertTrue(report.inspection.isValidArchive)
        assertTrue(report.inspection.hasValidDex)
        assertEquals("com.example.RealPlugin", report.inspection.manifest?.pluginClassName)
        assertEquals("Real Plugin", report.inspection.manifest?.name)
        assertEquals(4, report.inspection.manifest?.version)
        assertEquals(PluginCompatibilityStatus.PENDING_APPROVAL, report.status)
    }
}

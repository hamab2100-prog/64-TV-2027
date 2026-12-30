package com.sixtyfourtv.cloudstream.runtime

import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.HomePageList
import com.lagradost.cloudstream3.HomePageResponse
import com.lagradost.cloudstream3.LiveSearchResponse
import com.lagradost.cloudstream3.LiveStreamLoadResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.MovieLoadResponse
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.plugins.Plugin
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.Qualities
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.URLDecoder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class CloudStreamRuntimePocTest {

    @Before
    fun setUp() {
        APIHolder.clearAllForTest()
    }

    @After
    fun tearDown() {
        APIHolder.clearAllForTest()
    }

    @CloudstreamPlugin
    private class SyntheticLivePlugin : Plugin() {
        var unloaded = false

        override fun load() {
            registerMainAPI(SyntheticLiveApi())
        }

        override fun beforeUnload() {
            unloaded = true
            APIHolder.unregisterByPlugin(filename)
        }
    }

    private class SyntheticLiveApi : MainAPI() {
        override var name = "Synthetic Sport"
        override var mainUrl = "https://example.invalid"
        override var hasMainPage = true
        override var supportedTypes = setOf(TvType.Live, TvType.Movie)

        override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
            return HomePageResponse(
                items = listOf(
                    HomePageList(
                        name = "beIN SPORTS",
                        list = listOf(
                            LiveSearchResponse(
                                name = "beIN SPORTS 1",
                                url = "channel://bein1",
                                apiName = name,
                                posterUrl = "https://cdn.example.invalid/bein1.png",
                                id = 101
                            ),
                            LiveSearchResponse(
                                name = "beIN SPORTS 2",
                                url = "movie://bein2",
                                apiName = name,
                                posterUrl = "https://cdn.example.invalid/bein2.png",
                                id = 102
                            )
                        )
                    )
                ),
                hasNext = false
            )
        }

        override suspend fun load(url: String): LoadResponse {
            return if (url.startsWith("movie://")) {
                // Mirrors Yacintv.cs3 which uses MovieLoadResponse for stream items
                MovieLoadResponse(
                    name = "beIN SPORTS 2",
                    url = url,
                    apiName = name,
                    type = TvType.Live,
                    dataUrl = "stream://bein2",
                    posterUrl = "https://cdn.example.invalid/bein2.png",
                    headers = mapOf("Referer" to "https://player.example.invalid/")
                )
            } else {
                LiveStreamLoadResponse(
                    name = "beIN SPORTS 1",
                    url = url,
                    apiName = name,
                    dataUrl = "stream://bein1",
                    posterUrl = "https://cdn.example.invalid/bein1.png",
                    headers = mapOf("Referer" to "https://player.example.invalid/")
                )
            }
        }

        override suspend fun loadLinks(
            data: String,
            isCasting: Boolean,
            subtitleCallback: (SubtitleFile) -> Unit,
            callback: (ExtractorLink) -> Unit
        ): Boolean {
            // Deliberately emit unsorted qualities (360p, 1080p, 720p) to verify sorting
            callback(
                ExtractorLink(
                    source = name,
                    name = "360P",
                    url = "https://edge.example.invalid/$data/360.m3u8",
                    referer = "https://player.example.invalid/",
                    quality = Qualities.P360.value,
                    type = ExtractorLinkType.M3U8,
                    headers = mapOf(
                        "User-Agent" to "SyntheticTV/1.0",
                        "Origin" to "https://player.example.invalid"
                    )
                )
            )
            callback(
                ExtractorLink(
                    source = name,
                    name = "1080P",
                    url = "https://edge.example.invalid/$data/1080.m3u8",
                    referer = "https://player.example.invalid/",
                    quality = Qualities.P1080.value,
                    type = ExtractorLinkType.M3U8,
                    headers = mapOf(
                        "User-Agent" to "SyntheticTV/1.0",
                        "Origin" to "https://player.example.invalid"
                    )
                )
            )
            callback(
                ExtractorLink(
                    source = name,
                    name = "720P",
                    url = "https://edge.example.invalid/$data/720.m3u8",
                    referer = "https://player.example.invalid/",
                    quality = Qualities.P720.value,
                    type = ExtractorLinkType.M3U8,
                    headers = mapOf(
                        "User-Agent" to "SyntheticTV/1.0",
                        "Origin" to "https://player.example.invalid"
                    )
                )
            )
            return true
        }
    }

    @Test
    fun pluginLifecycleRegistersAndUnregistersProvider() {
        val plugin = SyntheticLivePlugin().apply { filename = "synthetic.cs3" }
        assertTrue(plugin::class.java.isAnnotationPresent(CloudstreamPlugin::class.java))

        plugin.load()
        assertEquals(1, APIHolder.allProviders.size)
        assertEquals("synthetic.cs3", APIHolder.getPluginMapping("Synthetic Sport"))
        assertNotNull(APIHolder.getApiFromNameNull("synthetic sport"))

        plugin.beforeUnload()
        assertTrue(plugin.unloaded)
        assertTrue(APIHolder.allProviders.isEmpty())
        assertTrue(APIHolder.apis.isEmpty())
        assertNull(APIHolder.getPluginMapping("Synthetic Sport"))
    }

    @Test
    fun providerAdaptsLiveAndMovieResponsesWithSortedMultiServerHeaders() = runTest {
        val plugin = SyntheticLivePlugin().apply { filename = "synthetic.cs3" }
        plugin.load()

        val api = APIHolder.getApiFromNameNull("Synthetic Sport")!!
        val home = api.getMainPage(1, MainPageRequest("Live", "live"))
        assertNotNull(home)
        val channels = home!!.items.first().list
        assertEquals(2, channels.size)

        // Test LiveStreamLoadResponse path
        val liveLoad = api.load(channels[0].url)!!
        assertTrue(liveLoad is LiveStreamLoadResponse)
        val liveLinks = mutableListOf<ExtractorLink>()
        assertTrue(api.loadLinks((liveLoad as LiveStreamLoadResponse).dataUrl, false, {}, { liveLinks.add(it) }))
        val adaptedLive = CloudStreamCompatibilityAdapter.adaptLoadResponse(liveLoad, "Synthetic Sport", liveLinks)

        assertEquals("LIVE", adaptedLive.category)
        assertEquals("1080p", adaptedLive.qualityLabel)
        assertEquals(3, adaptedLive.serverCount)
        assertTrue(adaptedLive.isM3u8)

        val liveCandidates = parseCandidatesMirror(adaptedLive.url)
        assertEquals(3, liveCandidates.size)
        assertTrue(liveCandidates[0].url.endsWith("/1080.m3u8"))
        assertTrue(liveCandidates[1].url.endsWith("/720.m3u8"))
        assertTrue(liveCandidates[2].url.endsWith("/360.m3u8"))
        assertEquals("SyntheticTV/1.0", liveCandidates[0].headers["User-Agent"])
        assertEquals("https://player.example.invalid", liveCandidates[0].headers["Origin"])
        assertEquals("https://player.example.invalid/", liveCandidates[0].headers["Referer"])

        // Inline URL headers and separate CloudStream headers must survive the adapter together.
        val mergedHeaderUrl = CloudStreamCompatibilityAdapter.formatHeadersFor64TvPlayer(
            "https://cdn.example.invalid/master.m3u8|Referer=https%3A%2F%2Fold.example.invalid%2F&User-Agent=InlineAgent",
            mapOf(
                "Referer" to "https://player.example.invalid/",
                "Origin" to "https://player.example.invalid"
            )
        )
        val mergedCandidate = parseCandidatesMirror(mergedHeaderUrl).single()
        assertEquals("https://player.example.invalid/", mergedCandidate.headers["Referer"])
        assertEquals("InlineAgent", mergedCandidate.headers["User-Agent"])
        assertEquals("https://player.example.invalid", mergedCandidate.headers["Origin"])

        // Test MovieLoadResponse path (mirrors Yacintv.cs3 metadata finding)
        val movieLoad = api.load(channels[1].url)!!
        assertTrue(movieLoad is MovieLoadResponse)
        val movieLinks = mutableListOf<ExtractorLink>()
        assertTrue(api.loadLinks((movieLoad as MovieLoadResponse).dataUrl, false, {}, { movieLinks.add(it) }))
        val adaptedMovie = CloudStreamCompatibilityAdapter.adaptLoadResponse(movieLoad, "Synthetic Sport", movieLinks)
        assertEquals("LIVE", adaptedMovie.category)
        assertEquals("beIN SPORTS 2", adaptedMovie.title)
        assertEquals(3, adaptedMovie.serverCount)
    }

    @Test
    fun staticInspectorAndSecurityPolicyRequireExactShaApprovalForUnverifiedPackages() {
        val fakeDex = byteArrayOf(
            'd'.code.toByte(), 'e'.code.toByte(), 'x'.code.toByte(), '\n'.code.toByte(),
            '0'.code.toByte(), '3'.code.toByte(), '5'.code.toByte(), 0.toByte(),
            1, 2, 3, 4
        )
        val manifestJson =
            """{"pluginClassName":"com.yacin.YacineTVPlugin","name":"Yacintv","version":6,"requiresResources":false}"""

        val unsignedCs3 = buildZip(
            mapOf(
                "manifest.json" to manifestJson.toByteArray(Charsets.UTF_8),
                "classes.dex" to fakeDex
            )
        )
        val unsignedInspection = Cs3StaticInspector.inspectBytes(unsignedCs3)
        assertTrue(unsignedInspection.isValidArchive)
        assertTrue(unsignedInspection.hasValidDex)
        assertEquals("dex035", unsignedInspection.dexMagic)
        assertEquals("com.yacin.YacineTVPlugin", unsignedInspection.manifest?.pluginClassName)
        assertEquals(6, unsignedInspection.manifest?.version)
        assertFalse(unsignedInspection.hasSignature)
        assertFalse(unsignedInspection.hasSignatureEntries)

        // A policy requiring a verified signature must reject an unsigned package.
        val strictPolicy = RuntimeSecurityPolicy(
            listOf(
                AllowedPluginEntry(
                    internalName = "Yacintv",
                    pluginClassName = "com.yacin.YacineTVPlugin",
                    expectedSha256 = unsignedInspection.sha256,
                    requireSignature = true
                )
            )
        )
        val unsignedDecision = strictPolicy.evaluate(unsignedInspection)
        assertFalse(unsignedDecision.allowed)
        assertTrue(unsignedDecision.reasons.any { it.contains("cryptographically verified signature") || it.contains("Explicit approval") })

        // Tampered hash must be rejected even if signature exists
        val signedCs3 = buildZip(
            mapOf(
                "manifest.json" to manifestJson.toByteArray(Charsets.UTF_8),
                "classes.dex" to fakeDex,
                "META-INF/TEST.RSA" to byteArrayOf(0x30, 0x01)
            )
        )
        val signedInspection = Cs3StaticInspector.inspectBytes(signedCs3)
        assertFalse(signedInspection.hasSignature)
        assertTrue(signedInspection.hasSignatureEntries)
        val hashMismatchDecision = strictPolicy.evaluate(signedInspection)
        assertFalse(hashMismatchDecision.allowed)
        assertTrue(hashMismatchDecision.reasons.any { it.contains("SHA-256 mismatch") })

        // A matching approved SHA-256 allows an unverified package when signature enforcement is not requested.
        val matchingPolicy = RuntimeSecurityPolicy(
            listOf(
                AllowedPluginEntry(
                    internalName = "Yacintv",
                    pluginClassName = "com.yacin.YacineTVPlugin",
                    expectedSha256 = signedInspection.sha256,
                    requireSignature = false
                )
            )
        )
        val allowedDecision = matchingPolicy.evaluate(
            signedInspection,
            userApprovedSha256 = signedInspection.sha256
        )
        assertTrue(allowedDecision.allowed)
        assertTrue(allowedDecision.sandboxWarning.contains("not a sandbox", ignoreCase = true))

        // Zip-slip path must be rejected
        val zipSlipBytes = buildZip(mapOf("../evil.dex" to fakeDex))
        val zipSlipResult = Cs3StaticInspector.inspectBytes(zipSlipBytes)
        assertFalse(zipSlipResult.isValidArchive)
        assertTrue(zipSlipResult.error.orEmpty().contains("Unsafe zip entry path"))

        // requiresResources = true must be blocked in Phase 1 PoC
        val resManifest =
            """{"pluginClassName":"com.example.ResPlugin","name":"ResPlugin","version":1,"requiresResources":true}"""
        val resZip = buildZip(
            mapOf(
                "manifest.json" to resManifest.toByteArray(Charsets.UTF_8),
                "classes.dex" to fakeDex,
                "META-INF/TEST.RSA" to byteArrayOf(0x30, 0x01)
            )
        )
        val resInspection = Cs3StaticInspector.inspectBytes(resZip)
        val resPolicy = RuntimeSecurityPolicy(
            listOf(
                AllowedPluginEntry(
                    internalName = "ResPlugin",
                    pluginClassName = "com.example.ResPlugin",
                    expectedSha256 = resInspection.sha256,
                    requireSignature = true
                )
            )
        )
        val resDecision = resPolicy.evaluate(resInspection)
        assertFalse(resDecision.allowed)
        assertTrue(resDecision.reasons.any { it.contains("requires Android resources") })
    }

    private fun buildZip(entries: Map<String, ByteArray>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            entries.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content)
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    private data class ParsedCandidate(val url: String, val headers: Map<String, String>)

    /**
     * Exact JVM mirror of 64 TV's `StreamPlaybackUtils.parseStreamCandidates()`
     * so we verify wire-format compatibility without depending on `:app` or `android.net.Uri`.
     */
    private fun parseCandidatesMirror(raw: String): List<ParsedCandidate> {
        val tokens = raw.split("|").map { it.trim() }.filter { it.isNotBlank() }
        val candidates = mutableListOf<ParsedCandidate>()
        var pendingUrl: String? = null
        val pendingHeaders = linkedMapOf<String, String>()

        fun flush() {
            val u = pendingUrl ?: return
            candidates.add(ParsedCandidate(u, pendingHeaders.toMap()))
            pendingUrl = null
            pendingHeaders.clear()
        }

        for (token in tokens) {
            val isUrl = token.startsWith("http://", true) ||
                token.startsWith("https://", true) ||
                token.startsWith("rtmp://", true) ||
                token.startsWith("rtsp://", true)
            if (isUrl) {
                flush()
                pendingUrl = token
            } else if (pendingUrl != null && token.contains("=")) {
                token.split("&").forEach { pair ->
                    val idx = pair.indexOf('=')
                    if (idx > 0 && idx < pair.length - 1) {
                        val key = URLDecoder.decode(pair.substring(0, idx).trim(), "UTF-8")
                        val value = URLDecoder.decode(pair.substring(idx + 1).trim(), "UTF-8").trim('"', '\'')
                        if (key.isNotEmpty() && value.isNotEmpty()) {
                            pendingHeaders[key] = value
                        }
                    }
                }
            }
        }
        flush()
        return candidates
    }
}

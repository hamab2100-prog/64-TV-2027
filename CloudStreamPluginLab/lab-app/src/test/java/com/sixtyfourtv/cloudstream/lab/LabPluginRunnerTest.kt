package com.sixtyfourtv.cloudstream.lab

import android.content.ContextWrapper
import com.lagradost.cloudstream3.Actor
import com.lagradost.cloudstream3.ActorData
import com.lagradost.cloudstream3.ActorRole
import com.lagradost.cloudstream3.ErrorLoadingException
import com.lagradost.cloudstream3.HomePageResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.Score
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.mainPageOf
import com.lagradost.cloudstream3.newAnimeSearchResponse
import com.lagradost.cloudstream3.newEpisode
import com.lagradost.cloudstream3.newHomePageResponse
import com.lagradost.cloudstream3.newLiveSearchResponse
import com.lagradost.cloudstream3.newMovieSearchResponse
import com.lagradost.cloudstream3.newSearchResponseList
import com.lagradost.cloudstream3.newTvSeriesLoadResponse
import com.lagradost.cloudstream3.newTvSeriesSearchResponse
import com.sixtyfourtv.cloudstream.runtime.Cs3StaticInspector
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.PrintWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.concurrent.thread

class LabPluginRunnerTest {

    @Test
    fun sanitizerRedactsKeysTokensAndHeaders() {
        val raw = "POST https://example.invalid/api?token=secret123&apikey=abc " +
            "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.abcdef " +
            "X-Goog-Api-Key: AIzaSyDUMMYKEY12345678901234567890"
        val safe = LabLogSanitizer.redact(raw)
        assertFalse(safe.contains("secret123"))
        assertFalse(safe.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(safe.contains("AIzaSyDUMMYKEY"))
        assertTrue(safe.contains("[REDACTED]"))
        assertTrue(safe.contains("[REDACTED_TOKEN]"))
        assertTrue(safe.contains("[REDACTED_API_KEY]"))
    }

    @Test
    fun oscarTvExtractionPathAbiIsCompleteAndSettingsUiReportedSeparately() {
        val abi = LabPluginRunner.checkOscarTvAbi()
        assertTrue("Core CloudStream v4.9.1 subset must be ready", abi.coreReady)
        assertTrue(
            "OscarTv extraction ABI must be complete; missing=${abi.missingSymbols}",
            abi.oscarReady
        )
        assertTrue(abi.missingSymbols.isEmpty())
        assertTrue(
            "All required AndroidX/Material classes should now be present; missing=${abi.settingsUiMissingSymbols}",
            abi.settingsUiMissingSymbols.isEmpty()
        )
    }

    @Test
    fun extendedMainApiModelsAndDslBuildersMatchV491() = runTest {
        val api = object : MainAPI() {
            override var name = "Contract Test"
            override var mainUrl = "https://example.invalid"
            override val mainPage = mainPageOf(
                "/channels" to "Channels",
                "/movies" to "Movies"
            )
        }
        assertEquals(2, api.mainPage.size)
        assertEquals("Channels", api.mainPage[0].name)
        assertEquals("/channels", api.mainPage[0].data)

        val score = Score.from10(8.5f)
        assertNotNull(score)
        assertEquals(8.5f, score!!.toFloat(10), 0.01f)
        assertTrue(Score.from10(15f) == null)

        val actorData = ActorData(Actor("Test Actor", "https://example.invalid/a.jpg"), ActorRole.Main)
        assertEquals("Test Actor", actorData.actor.name)

        val movie = api.newMovieSearchResponse("Film", "/m/1") {
            posterUrl = "https://example.invalid/m1.png"
            year = 2025
            this.score = score
        }
        val series = api.newTvSeriesSearchResponse("Show", "/s/1") { year = 2024 }
        val anime = api.newAnimeSearchResponse("Anime", "/a/1") { otherName = "JP Title" }
        val live = api.newLiveSearchResponse("Channel 1", "/c/1") {
            posterUrl = "https://example.invalid/c1.png"
        }

        val searchList = newSearchResponseList(listOf(movie, series, anime, live))
        assertTrue(searchList.hasNext)
        assertEquals(4, searchList.items.size)

        val ep = api.newEpisode(mapOf("id" to 10, "server" to "main")) {
            name = "Episode 1"
            season = 1
            episode = 1
        }
        assertTrue(ep.data.contains("\"id\":10"))

        val seriesLoad = api.newTvSeriesLoadResponse("Show", "/s/1", TvType.TvSeries, listOf(ep)) {
            actors = listOf(actorData)
            this.score = score
            tags = listOf("Drama")
            plot = "Series plot"
        }
        assertFalse(seriesLoad.comingSoon)
        assertEquals(1, seriesLoad.episodes.size)
        assertEquals(1, seriesLoad.actors?.size)

        val ex = ErrorLoadingException("test failure")
        assertEquals("test failure", ex.message)

        val home = newHomePageResponse("Mixed", listOf(live, movie), hasNext = false)
        assertEquals(1, home.items.size)
    }

    @Test
    fun niceHttpOkHttp410ClientPerformsRealLoopbackGetPostAndHlsProbe() = runTest {
        val server = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        val port = server.localPort
        val receivedRequests = mutableListOf<String>()

        val worker = thread(start = true) {
            repeat(3) {
                server.accept().use { sock ->
                    val reader = sock.getInputStream().bufferedReader()
                    val reqLine = reader.readLine().orEmpty()
                    synchronized(receivedRequests) { receivedRequests.add(reqLine) }
                    val headers = mutableMapOf<String, String>()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        val idx = line.indexOf(':')
                        if (idx > 0) headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                    }
                    val contentLen = headers["content-length"]?.toIntOrNull() ?: 0
                    val bodyBuf = CharArray(contentLen)
                    if (contentLen > 0) reader.read(bodyBuf)
                    val bodyStr = if (reqLine.contains("/playlist.m3u8")) {
                        "#EXTM3U\n#EXT-X-VERSION:3\n"
                    } else {
                        """{"req":"$reqLine","referer":"${headers["referer"].orEmpty()}","bodyLen":$contentLen}"""
                    }
                    val ctype = if (reqLine.contains("/playlist.m3u8")) {
                        "application/vnd.apple.mpegurl"
                    } else {
                        "application/json"
                    }
                    val pw = PrintWriter(sock.getOutputStream(), false)
                    pw.print("HTTP/1.1 200 OK\r\n")
                    pw.print("Content-Type: $ctype\r\n")
                    pw.print("Content-Length: ${bodyStr.toByteArray(Charsets.UTF_8).size}\r\n")
                    pw.print("Connection: close\r\n\r\n")
                    pw.print(bodyStr)
                    pw.flush()
                }
            }
        }

        try {
            val getResp = app.get(
                url = "http://127.0.0.1:$port/channels",
                referer = "https://oscar.example.invalid/",
                params = mapOf("page" to "1")
            )
            assertEquals(200, getResp.code)
            assertTrue(getResp.isSuccessful)
            assertTrue(getResp.text.contains("oscar.example.invalid"))
            assertTrue(getResp.text.contains("page=1"))

            val postResp = app.post(
                url = "http://127.0.0.1:$port/resolve",
                json = mapOf("id" to "42")
            )
            assertEquals(200, postResp.code)
            assertTrue(postResp.text.contains("POST /resolve"))
            assertFalse(postResp.text.contains("\"bodyLen\":0"))

            val probe = LabPluginRunner.probeStreamReachability(
                rawUrl = "http://127.0.0.1:$port/playlist.m3u8",
                headers = mapOf("Referer" to "https://oscar.example.invalid/")
            )
            assertTrue(probe.attempted)
            assertTrue(probe.reachable)
            assertEquals(200, probe.httpCode)
            assertEquals("HLS", probe.playlistFormat)
        } finally {
            worker.join(5000)
            server.close()
        }
    }

    @Test
    fun unsignedOscarTvArchiveIsBlockedAndNeverFakesExtraction() = runTest {
        val fakeDex = byteArrayOf(
            'd'.code.toByte(), 'e'.code.toByte(), 'x'.code.toByte(), '\n'.code.toByte(),
            '0'.code.toByte(), '3'.code.toByte(), '5'.code.toByte(), 0.toByte(),
            0, 0, 0, 0
        )
        val manifest =
            """{"pluginClassName":"com.oscartv.OscarTvPlugin","name":"OscarTv","version":3,"requiresResources":false}"""
        val cs3 = buildZip(
            mapOf(
                "manifest.json" to manifest.toByteArray(Charsets.UTF_8),
                "classes.dex" to fakeDex
            )
        )
        val sha = Cs3StaticInspector.computeSha256(cs3)
        val ctx = ContextWrapper(null)

        val report = LabPluginRunner.inspectAndOptionallyRun(
            context = ctx,
            cs3Bytes = cs3,
            allowUnsignedLabExecution = false,
            expectedSha256Override = sha,
            probePlaybackHttp = false
        )
        assertTrue(report.archiveRead)
        assertTrue(report.manifestValid)
        assertEquals("com.oscartv.OscarTvPlugin", report.pluginClassName)
        assertEquals("OscarTv", report.pluginName)
        assertEquals(3, report.pluginVersion)
        assertTrue(report.coreAbiReady)
        assertTrue(report.oscarAbiReady)
        assertFalse(report.pluginLoaded)
        assertEquals(0, report.channelsCount)
        assertEquals(0, report.liveChannelsCount)
        assertEquals(0, report.streamUrlsFound)
        assertTrue(report.errors.any { it.contains("Unsigned plugin rejected") })

        // Even with override on JVM: honestly reports Dalvik/ART is required
        val jvmReport = LabPluginRunner.inspectAndOptionallyRun(
            context = ctx,
            cs3Bytes = cs3,
            allowUnsignedLabExecution = true,
            expectedSha256Override = sha,
            probePlaybackHttp = false
        )
        assertFalse(jvmReport.pluginLoaded)
        assertTrue(jvmReport.errors.any { it.contains("Dalvik/ART is required") })
    }

    @Test
    fun oscarLabSessionBlocksUnsignedAndRequiresArtWithoutFakingData() = runTest {
        val fakeDex = byteArrayOf(
            'd'.code.toByte(), 'e'.code.toByte(), 'x'.code.toByte(), '\n'.code.toByte(),
            '0'.code.toByte(), '3'.code.toByte(), '5'.code.toByte(), 0.toByte(),
            0, 0, 0, 0
        )
        val manifest =
            """{"pluginClassName":"com.oscartv.OscarTvPlugin","name":"OscarTv","version":3,"requiresResources":false}"""
        val cs3 = buildZip(
            mapOf(
                "manifest.json" to manifest.toByteArray(Charsets.UTF_8),
                "classes.dex" to fakeDex
            )
        )
        val session = OscarLabSession()
        val info = session.inspectArchive("OscarTv.cs3", cs3)
        assertTrue(info.hasValidDex)
        assertFalse(info.hasSignature)
        assertTrue(info.coreAbiReady)
        assertTrue(info.oscarAbiReady)
        assertEquals("com.oscartv.OscarTvPlugin", info.internalClassName)

        val logs = mutableListOf<Pair<LabLogLevel, String>>()
        val blocked = session.loadPlugin(
            context = ContextWrapper(null),
            cs3Bytes = cs3,
            info = info,
            userConfirmedUnsigned = false,
            onLog = { level, msg -> logs.add(level to msg) }
        )
        assertFalse(blocked.success)
        assertFalse(session.isLoaded)
        assertTrue(blocked.error.orEmpty().contains("غير موقّعة"))

        val artRequired = session.loadPlugin(
            context = ContextWrapper(null),
            cs3Bytes = cs3,
            info = info,
            userConfirmedUnsigned = true,
            onLog = { level, msg -> logs.add(level to msg) }
        )
        assertFalse(artRequired.success)
        assertFalse(session.isLoaded)
        assertTrue(artRequired.error.orEmpty().contains("ART/Dalvik"))

        val cats = session.extractCategories { level, msg -> logs.add(level to msg) }
        assertTrue(cats.categories.isEmpty())
    }

    @Test
    fun extractCategoriesFetchesAllPagesAcrossSectionsAndStopsAtHasNextFalse() = runTest {
        val pageCounts = mapOf(
            "Live" to 3,
            "Movies" to 2,
            "Series" to 2,
            "Anime" to 2,
            "Wrestling" to 2
        )
        val calls = mutableListOf<String>()
        val api = object : MainAPI() {
            override var name = "Oscar Pagination Test"
            override var mainUrl = "https://example.invalid"
            override val mainPage = mainPageOf(
                "/api/channels/" to "Live",
                "/api/movies/" to "Movies",
                "/api/series/" to "Series",
                "/api/anime/" to "Anime",
                "/api/wrestling/" to "Wrestling"
            )

            override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
                calls.add("${request.name}:$page")
                val totalPages = pageCounts.getValue(request.name)
                val items = (1..2).map { idx ->
                    val num = (page - 1) * 2 + idx
                    val url = "${request.data}item-$num"
                    when (request.name) {
                        "Live" -> newLiveSearchResponse("Live $num", url)
                        "Movies" -> newMovieSearchResponse("Movie $num", url)
                        "Series" -> newTvSeriesSearchResponse("Series $num", url)
                        "Anime" -> newAnimeSearchResponse("Anime $num", url)
                        else -> newMovieSearchResponse("Wrestling $num", url)
                    }
                }
                return newHomePageResponse(request.name, items, hasNext = page < totalPages)
            }
        }

        val logs = mutableListOf<Pair<LabLogLevel, String>>()
        val result = OscarLabSession().extractCategoriesFromProvider(
            api = api,
            onLog = { level, msg -> logs.add(level to msg) }
        )

        assertTrue(result.errors.isEmpty())
        assertEquals(11, result.pagesFetched)
        assertEquals(5, result.categories.size)
        assertEquals(6, result.categories.first { it.name == "Live" }.items.size)
        assertEquals(4, result.categories.first { it.name == "Movies" }.items.size)
        assertEquals(4, result.categories.first { it.name == "Series" }.items.size)
        assertEquals(4, result.categories.first { it.name == "Anime" }.items.size)
        assertEquals(4, result.categories.first { it.name == "Wrestling" }.items.size)
        assertEquals(11, calls.size)
        assertTrue(logs.any { it.second.contains("الصفحات=3") && it.second.contains("عناصر فريدة=6") && it.second.contains("hasNext=false") })
    }

    @Test
    fun extractCategoriesDeduplicatesUrlsWithinEachCategory() = runTest {
        val api = object : MainAPI() {
            override var name = "Dedup Test"
            override var mainUrl = "https://example.invalid"
            override val mainPage = mainPageOf(
                "/api/channels/" to "Live",
                "/api/movies/" to "Movies"
            )

            override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
                return if (request.name == "Live") {
                    if (page == 1) {
                        newHomePageResponse(
                            "Live",
                            listOf(
                                newLiveSearchResponse("Ch A", "/shared/a", fix = false),
                                newLiveSearchResponse("Ch A dup", " /shared/a ", fix = false),
                                newLiveSearchResponse("Ch B", "/live/b", fix = false)
                            ),
                            hasNext = true
                        )
                    } else {
                        newHomePageResponse(
                            "Live",
                            listOf(
                                newLiveSearchResponse("Ch B overlap", "/live/b", fix = false),
                                newLiveSearchResponse("Ch C", "/live/c", fix = false)
                            ),
                            hasNext = false
                        )
                    }
                } else {
                    newHomePageResponse(
                        "Movies",
                        listOf(
                            newMovieSearchResponse("Shared URL Different Cat", "/shared/a", fix = false)
                        ),
                        hasNext = false
                    )
                }
            }
        }

        val logs = mutableListOf<Pair<LabLogLevel, String>>()
        val result = OscarLabSession().extractCategoriesFromProvider(
            api = api,
            onLog = { level, msg -> logs.add(level to msg) }
        )

        val liveItems = result.categories.first { it.name == "Live" }.items
        val movieItems = result.categories.first { it.name == "Movies" }.items
        assertEquals(3, liveItems.size)
        assertEquals(listOf("/shared/a", "/live/b", "/live/c"), liveItems.map { it.url })
        assertEquals(1, movieItems.size)
        assertEquals("/shared/a", movieItems.first().url)
        assertTrue(logs.any { it.second.contains("مكررة محذوفة=2") })
    }

    @Test
    fun extractCategoriesStopsWhenPageHasNoNewUniqueItemsEvenIfHasNextTrue() = runTest {
        var pagesCalled = 0
        val api = object : MainAPI() {
            override var name = "NoNewItems Loop Guard"
            override var mainUrl = "https://example.invalid"
            override val mainPage = mainPageOf("/api/channels/" to "Live")

            override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
                pagesCalled += 1
                // Always returns the exact same items with hasNext = true.
                return newHomePageResponse(
                    "Live",
                    listOf(
                        newLiveSearchResponse("Ch 1", "/live/1"),
                        newLiveSearchResponse("Ch 2", "/live/2")
                    ),
                    hasNext = true
                )
            }
        }

        val logs = mutableListOf<Pair<LabLogLevel, String>>()
        val result = OscarLabSession().extractCategoriesFromProvider(
            api = api,
            onLog = { level, msg -> logs.add(level to msg) }
        )

        assertEquals(2, pagesCalled)
        assertEquals(2, result.pagesFetched)
        assertEquals(2, result.categories.first().items.size)
        assertTrue(logs.any { it.second.contains("no_new_unique_items") })
    }

    @Test
    fun extractCategoriesEnforcesMaxPagesPerSectionCap() = runTest {
        var pagesCalled = 0
        val api = object : MainAPI() {
            override var name = "Endless Unique Guard"
            override var mainUrl = "https://example.invalid"
            override val mainPage = mainPageOf("/api/movies/" to "Movies")

            override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
                pagesCalled += 1
                return newHomePageResponse(
                    "Movies",
                    listOf(newMovieSearchResponse("Movie $page", "/movies/$page")),
                    hasNext = true
                )
            }
        }

        val logs = mutableListOf<Pair<LabLogLevel, String>>()
        val result = OscarLabSession().extractCategoriesFromProvider(
            api = api,
            onLog = { level, msg -> logs.add(level to msg) }
        )

        assertEquals(OscarLabSession.MAX_PAGES_PER_SECTION, pagesCalled)
        assertEquals(OscarLabSession.MAX_PAGES_PER_SECTION, result.pagesFetched)
        assertEquals(OscarLabSession.MAX_PAGES_PER_SECTION, result.categories.first().items.size)
        assertTrue(logs.any { it.second.contains("max_pages_limit(100)") })
    }

    @Test
    fun extractCategoriesPreservesEarlierPagesWhenLaterPageFails() = runTest {
        val api = object : MainAPI() {
            override var name = "Partial Error Guard"
            override var mainUrl = "https://example.invalid"
            override val mainPage = mainPageOf(
                "/api/channels/" to "Live",
                "/api/anime/" to "Anime"
            )

            override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
                if (request.name == "Live") {
                    if (page == 1) {
                        return newHomePageResponse(
                            "Live",
                            listOf(newLiveSearchResponse("Ch 1", "/live/1")),
                            hasNext = true
                        )
                    }
                    throw IllegalStateException("HTTP 502 simulated on page 2")
                }
                return newHomePageResponse(
                    "Anime",
                    listOf(newAnimeSearchResponse("Anime 1", "/anime/1")),
                    hasNext = false
                )
            }
        }

        val logs = mutableListOf<Pair<LabLogLevel, String>>()
        val result = OscarLabSession().extractCategoriesFromProvider(
            api = api,
            onLog = { level, msg -> logs.add(level to msg) }
        )

        assertEquals(1, result.errors.size)
        assertEquals(2, result.pagesFetched)
        assertEquals(1, result.categories.first { it.name == "Live" }.items.size)
        assertEquals(1, result.categories.first { it.name == "Anime" }.items.size)
        assertTrue(logs.any { it.second.contains("التوقف=error") })
    }

    private fun buildZip(entries: Map<String, ByteArray>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            entries.forEach { (k, v) ->
                zos.putNextEntry(ZipEntry(k))
                zos.write(v)
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }
}

package com.sixtyfourtv.cloudstream.runtime

import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.HomePageList
import com.lagradost.cloudstream3.HomePageResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageData
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.newEpisode
import com.lagradost.cloudstream3.newLiveSearchResponse
import com.lagradost.cloudstream3.newLiveStreamLoadResponse
import com.lagradost.cloudstream3.newMovieSearchResponse
import com.lagradost.cloudstream3.newTvSeriesLoadResponse
import com.lagradost.cloudstream3.newTvSeriesSearchResponse
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.Qualities
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class MultiPluginManagerTest {

    @get:Rule
    val tempDir = TemporaryFolder()

    private fun record(id: String, name: String = id, enabled: Boolean = true): RegisteredPluginRecord {
        return RegisteredPluginRecord(
            pluginId = id,
            displayName = name,
            sourceType = PluginSourceType.LOCAL_CS3,
            sha256 = "sha_$id",
            enabled = enabled
        )
    }

    private class FakeProvider(
        override var name: String,
        override var mainUrl: String = "https://example.invalid",
        override var hasMainPage: Boolean = true,
        override var supportedTypes: Set<TvType> = setOf(TvType.Live, TvType.Movie, TvType.TvSeries),
        override val mainPage: List<MainPageData> = listOf(MainPageData("All", "all")),
        private val pageHandler: suspend MainAPI.(page: Int, request: MainPageRequest) -> HomePageResponse?,
        private val loadHandler: suspend MainAPI.(url: String) -> LoadResponse? = { null },
        private val linkHandler: suspend MainAPI.(data: String, callback: (ExtractorLink) -> Unit) -> Boolean = { _, _ -> false }
    ) : MainAPI() {
        val loadCalls = AtomicInteger(0)
        val linkCalls = AtomicInteger(0)

        override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse? {
            return pageHandler(page, request)
        }

        override suspend fun load(url: String): LoadResponse? {
            loadCalls.incrementAndGet()
            return loadHandler(url)
        }

        override suspend fun loadLinks(
            data: String,
            isCasting: Boolean,
            subtitleCallback: (SubtitleFile) -> Unit,
            callback: (ExtractorLink) -> Unit
        ): Boolean {
            linkCalls.incrementAndGet()
            return linkHandler(data, callback)
        }
    }

    @Test
    fun singlePluginClassifiesByTvTypeAndNeverCallsLoadDuringSync() = runBlocking {
        val fake = FakeProvider(
            name = "GenericAlpha",
            mainPage = listOf(MainPageData("Catalog", "catalog")),
            pageHandler = { _, _ ->
                HomePageResponse(
                    items = listOf(
                        HomePageList(
                            "Mixed",
                            listOf(
                                newLiveSearchResponse("Live 1", "https://example.invalid/live/1", TvType.Live, fix = false),
                                newMovieSearchResponse("Movie 1", "https://example.invalid/movie/1", TvType.Movie, fix = false),
                                newMovieSearchResponse("Doc 1", "https://example.invalid/doc/1", TvType.Documentary, fix = false),
                                newTvSeriesSearchResponse("Show 1", "https://example.invalid/show/1", TvType.TvSeries, fix = false),
                                newTvSeriesSearchResponse("Anime 1", "https://example.invalid/anime/1", TvType.Anime, fix = false)
                            )
                        )
                    ),
                    hasNext = false
                )
            },
            loadHandler = { url ->
                newLiveStreamLoadResponse("Live 1", url, "https://stream.example/live.m3u8")
            },
            linkHandler = { data, cb ->
                cb(
                    ExtractorLink(
                        source = "GenericAlpha",
                        name = "HD",
                        url = data,
                        referer = "https://ref.example/",
                        quality = Qualities.P720.value,
                        type = ExtractorLinkType.M3U8,
                        headers = mapOf("User-Agent" to "TestAgent/1.0")
                    )
                )
                true
            }
        )

        val manager = MultiPluginManager(
            providerLoader = { listOf(fake) },
            cacheStore = InMemoryPluginCacheStore()
        )
        manager.syncPlugin(record("p_alpha", "Alpha"))

        assertEquals(1, manager.getMergedSectionItems(PluginSectionKey.LIVE).size)
        assertEquals(2, manager.getMergedSectionItems(PluginSectionKey.MOVIE).size)
        val series = manager.getMergedSectionItems(PluginSectionKey.SERIES)
        assertEquals(2, series.size)
        assertTrue(series.any { it.isAnime && it.title == "Anime 1" })

        assertEquals(0, fake.loadCalls.get())
        assertEquals(0, fake.linkCalls.get())

        val playback = manager.resolvePlayableLinks("p_alpha", "https://example.invalid/live/1")
        assertTrue(playback.isSuccess)
        assertEquals(1, fake.loadCalls.get())
        assertEquals(1, fake.linkCalls.get())
        val stream = playback.getOrThrow()
        assertTrue(stream.combinedStreamUrl.contains("https://stream.example/live.m3u8|"))
        assertTrue(stream.combinedStreamUrl.contains("Referer="))
        assertTrue(stream.combinedStreamUrl.contains("User-Agent="))
        manager.shutdown()
    }

    @Test
    fun vavooRetriesArabiaWithDefaultRequestWhenCategoryResponseOmitsItems() = runBlocking {
        val fake = FakeProvider(
            name = "Vavoo",
            mainPage = listOf(MainPageData("Arabia", "arabia")),
            pageHandler = { _, request ->
                if (request.data == "arabia") {
                    throw IllegalStateException("No value for items")
                }
                HomePageResponse(
                    items = listOf(
                        HomePageList(
                            "Arabia",
                            listOf(
                                newLiveSearchResponse(
                                    "Arabic Channel",
                                    "https://example.invalid/vavoo/channel",
                                    TvType.Live,
                                    fix = false
                                )
                            )
                        )
                    ),
                    hasNext = false
                )
            }
        )
        val manager = MultiPluginManager(
            providerLoader = { listOf(fake) },
            cacheStore = InMemoryPluginCacheStore()
        )

        manager.syncPlugin(record("vavoo", "Vavoo"))

        assertEquals(1, manager.getMergedSectionItems(PluginSectionKey.LIVE).size)
        assertEquals(PluginLoadStage.READY, manager.states.value["vavoo"]?.stage)
        assertEquals(null, manager.states.value["vavoo"]?.errorMessage)
        manager.shutdown()
    }

    @Test
    fun concurrentPluginsRespectSemaphoreAndIsolateErrors() = runBlocking {
        val activeNow = AtomicInteger(0)
        val maxObserved = AtomicInteger(0)

        val manager = MultiPluginManager(
            providerLoader = { rec ->
                if (rec.pluginId == "p_fail") {
                    throw IllegalStateException("simulated plugin crash")
                }
                listOf(
                    FakeProvider(
                        name = rec.displayName,
                        pageHandler = { _, _ ->
                            val now = activeNow.incrementAndGet()
                            maxObserved.updateAndGet { prev -> maxOf(prev, now) }
                            delay(60)
                            activeNow.decrementAndGet()
                            HomePageResponse(
                                items = listOf(
                                    HomePageList(
                                        "Live",
                                        listOf(
                                            newLiveSearchResponse(
                                                "${rec.displayName} Ch",
                                                "https://example.invalid/${rec.pluginId}/ch1",
                                                TvType.Live,
                                                fix = false
                                            )
                                        )
                                    )
                                ),
                                hasNext = false
                            )
                        }
                    )
                )
            },
            cacheStore = InMemoryPluginCacheStore(),
            maxConcurrency = 2
        )

        val startedAt = System.currentTimeMillis()
        manager.syncAll(
            listOf(
                record("p_1", "One"),
                record("p_fail", "Broken"),
                record("p_2", "Two"),
                record("p_3", "Three")
            )
        )
        val elapsedMs = System.currentTimeMillis() - startedAt
        println("TELEMETRY concurrent_3ok_1fail_cap2 elapsedMs=$elapsedMs maxParallel=${maxObserved.get()}")

        assertTrue("Expected semaphore cap <= 2 but saw ${maxObserved.get()}", maxObserved.get() <= 2)
        assertEquals(PluginLoadStage.ERROR, manager.states.value["p_fail"]?.stage)
        assertEquals(PluginLoadStage.READY, manager.states.value["p_1"]?.stage)
        assertEquals(PluginLoadStage.READY, manager.states.value["p_2"]?.stage)
        assertEquals(PluginLoadStage.READY, manager.states.value["p_3"]?.stage)
        assertEquals(3, manager.getMergedSectionItems(PluginSectionKey.LIVE).size)
        manager.shutdown()
    }

    @Test
    fun publishesCompleteCatalogOnlyAfterRemainingPagesAndGuardsInfiniteLoops() = runBlocking {
        val observedPartialCatalog = AtomicBoolean(false)

        val fake = FakeProvider(
            name = "PagedSource",
            mainPage = listOf(MainPageData("Movies", "movies")),
            pageHandler = { page, _ ->
                when (page) {
                    1 -> HomePageResponse(
                        items = listOf(
                            HomePageList(
                                "Movies",
                                listOf(
                                    newMovieSearchResponse("M1", "https://example.invalid/m/1", TvType.Movie, fix = false),
                                    newMovieSearchResponse("M1", "https://example.invalid/m/1", TvType.Movie, fix = false)
                                )
                            )
                        ),
                        hasNext = true
                    )
                    2 -> {
                        delay(120)
                        // Page 2 overlaps page 1 completely; page 3 still has a new item.
                        HomePageResponse(
                            items = listOf(
                                HomePageList(
                                    "Movies",
                                    listOf(
                                        newMovieSearchResponse("M1", "https://example.invalid/m/1", TvType.Movie, fix = false)
                                    )
                                )
                            ),
                            hasNext = true
                        )
                    }
                    3 -> HomePageResponse(
                        items = listOf(
                            HomePageList(
                                "Movies",
                                listOf(
                                    newMovieSearchResponse("M2", "https://example.invalid/m/2", TvType.Movie, fix = false)
                                )
                            )
                        ),
                        hasNext = true
                    )
                    else -> HomePageResponse(
                        items = listOf(
                            HomePageList(
                                "Movies",
                                listOf(
                                    newMovieSearchResponse("M2", "https://example.invalid/m/2", TvType.Movie, fix = false)
                                )
                            )
                        ),
                        hasNext = false
                    )
                }
            }
        )

        val manager = MultiPluginManager(
            providerLoader = { listOf(fake) },
            cacheStore = InMemoryPluginCacheStore(),
            maxPagesPerSection = 10
        )

        val collectorJob = launch {
            manager.states.collect { map ->
                val state = map["p_paged"]
                if (state?.stage == PluginLoadStage.SYNCING_REMAINING &&
                    (state.sections[PluginSectionKey.MOVIE]?.items?.isNotEmpty() == true)
                ) {
                    observedPartialCatalog.set(true)
                }
            }
        }

        manager.syncPlugin(record("p_paged", "Paged"))
        delay(20)
        collectorJob.cancel()

        val telemetry = manager.states.value["p_paged"]!!.telemetry
        println(
            "TELEMETRY progressive_paging page1Ms=${telemetry.page1CompleteMs} fullMs=${telemetry.fullSyncDurationMs} " +
                "pages=${telemetry.pagesFetched} unique=${telemetry.uniqueItemsCount} dups=${telemetry.duplicatesDropped} stop=${telemetry.stopReason}"
        )
        assertFalse("Partial page-1 catalog must not be exposed while pagination is running", observedPartialCatalog.get())
        assertEquals(2, manager.getMergedSectionItems(PluginSectionKey.MOVIE).size)
        assertTrue(telemetry.duplicatesDropped >= 2)
        assertTrue("Expected page 2+ requests after an overlapping page", telemetry.pagesFetched >= 4)
        assertTrue(telemetry.stopReason.contains("hasNext=false"))
        manager.shutdown()
    }

    @Test
    fun fileCachePersistsAcrossRestartAndSurvivesRefreshFailure() = runBlocking {
        val cacheDir = tempDir.newFolder("plugin_cache")
        val cacheStore = FilePluginCacheStore(cacheDir)

        val manager1 = MultiPluginManager(
            providerLoader = {
                listOf(
                    FakeProvider(
                        name = "Cacheable",
                        pageHandler = { _, _ ->
                            HomePageResponse(
                                items = listOf(
                                    HomePageList(
                                        "Live",
                                        listOf(newLiveSearchResponse("Ch A", "https://example.invalid/a", TvType.Live, fix = false))
                                    )
                                ),
                                hasNext = false
                            )
                        }
                    )
                )
            },
            cacheStore = cacheStore
        )
        manager1.syncPlugin(record("p_cache", "Cacheable"))
        assertEquals(1, manager1.getMergedSectionItems(PluginSectionKey.LIVE).size)
        manager1.shutdown()

        val manager2 = MultiPluginManager(
            providerLoader = { throw RuntimeException("offline") },
            cacheStore = FilePluginCacheStore(cacheDir)
        )
        manager2.syncPlugin(record("p_cache", "Cacheable"))
        val cachedItems = manager2.getMergedSectionItems(PluginSectionKey.LIVE)
        assertEquals(1, cachedItems.size)
        assertEquals("Ch A", cachedItems.first().title)
        assertEquals(PluginLoadStage.CACHED, manager2.states.value["p_cache"]?.stage)
        manager2.shutdown()
    }

    @Test
    fun seriesDetailsGroupSeasonsAndEpisodesLazily() = runBlocking {
        val fake = FakeProvider(
            name = "SeriesSource",
            pageHandler = { _, _ -> HomePageResponse(emptyList(), false) },
            loadHandler = { url ->
                newTvSeriesLoadResponse(
                    name = "Demo Series",
                    url = url,
                    type = TvType.TvSeries,
                    episodes = listOf(
                        newEpisode("https://example.invalid/ep/s2e1", { name = "S2 Ep1"; season = 2; episode = 1 }, fix = false),
                        newEpisode("https://example.invalid/ep/s1e2", { name = "S1 Ep2"; season = 1; episode = 2 }, fix = false),
                        newEpisode("https://example.invalid/ep/s1e1", { name = "S1 Ep1"; season = 1; episode = 1 }, fix = false)
                    )
                ) {
                    plot = "Test plot"
                    year = 2025
                }
            }
        )
        val manager = MultiPluginManager(providerLoader = { listOf(fake) })
        manager.syncPlugin(record("p_series", "Series"))
        val detail = manager.resolveSeriesDetails("p_series", "https://example.invalid/show/1")
        assertTrue(detail.isSuccess)
        val parsed = detail.getOrThrow()
        assertEquals(listOf(1, 2), parsed.seasons.keys.toList())
        assertEquals(listOf("S1 Ep1", "S1 Ep2"), parsed.seasons[1]!!.map { it.title })
        assertEquals(1, parsed.seasons[2]!!.size)
        manager.shutdown()
    }

    @Test
    fun apiHolderIsolatesProvidersByPluginId() {
        APIHolder.clearAllForTest()
        val a = FakeProvider(name = "SameName", pageHandler = { _, _ -> null }).apply { sourcePlugin = "plugin_a" }
        val b = FakeProvider(name = "SameName", pageHandler = { _, _ -> null }).apply { sourcePlugin = "plugin_b" }
        APIHolder.registerProvider(a)
        APIHolder.registerProvider(b)
        assertEquals(2, APIHolder.allProviders.size)

        APIHolder.unregisterByPlugin("plugin_a")
        assertEquals(1, APIHolder.allProviders.size)
        assertEquals("plugin_b", APIHolder.allProviders.first().sourcePlugin)
        APIHolder.clearAllForTest()
    }

    @Test
    fun repositoryParserHandlesDirectUrlObjectArrayAndInvalidJson() {
        assertTrue(PluginRepositoryParser.isDirectCs3Url("https://host.example/repo/MyPlugin.cs3?v=2"))
        assertFalse(PluginRepositoryParser.isDirectCs3Url("https://host.example/repo/plugins.json"))

        val arrayParsed = PluginRepositoryParser.parseBody(
            "https://host.example/repo/plugins.json",
            """[{"name":"Sample","internalName":"Sample","url":"./Sample.cs3","version":3,"tvTypes":["Live","Movie"]}]"""
        )
        assertTrue(arrayParsed is ParsedRepositoryResult.Catalog)
        val list1 = (arrayParsed as ParsedRepositoryResult.Catalog).plugins
        assertEquals(1, list1.size)
        assertEquals("https://host.example/repo/Sample.cs3", list1[0].url)

        val objectParsed = PluginRepositoryParser.parseBody(
            "https://host.example/repo/index.json",
            """{"name":"My Repo","plugins":[{"name":"P1","url":"https://cdn.example/p1.cs3","description":"desc"}]}"""
        )
        assertTrue(objectParsed is ParsedRepositoryResult.Catalog)
        assertEquals("My Repo", (objectParsed as ParsedRepositoryResult.Catalog).title)

        val invalid = PluginRepositoryParser.parseBody("https://host.example/bad.json", "{not-json")
        assertTrue(invalid is ParsedRepositoryResult.Invalid)
    }

    @Test
    fun logSanitizerRedactsSecrets() {
        val raw = "GET https://example.com/stream.m3u8?token=SECRET123&apiKey=XYZ|Cookie=sess=abc&User-Agent=Ok Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.abcdef"
        val clean = PluginLogSanitizer.redact(raw)
        assertFalse(clean.contains("SECRET123"))
        assertFalse(clean.contains("XYZ"))
        assertFalse(clean.contains("sess=abc"))
        assertFalse(clean.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertTrue(clean.contains("[REDACTED"))
    }

    @Test
    fun paginationHasHardPageLimitWhenProviderNeverClearsHasNext() = runBlocking {
        val calls = AtomicInteger(0)
        val fake = FakeProvider(
            name = "InfinitePageSource",
            supportedTypes = setOf(TvType.Live),
            pageHandler = { _, _ ->
                calls.incrementAndGet()
                HomePageResponse(
                    listOf(HomePageList("Live", listOf(
                        newLiveSearchResponse("Stable", "https://infinite.example/live/1", TvType.Live, fix = false)
                    ))),
                    hasNext = true
                )
            }
        )
        val manager = MultiPluginManager(providerLoader = { listOf(fake) }, maxPagesPerSection = 3)
        manager.syncPlugin(record("p_infinite", "Infinite"))
        assertEquals(3, calls.get())
        assertTrue(manager.states.value["p_infinite"]!!.telemetry.stopReason.contains("max_pages_reached"))
        manager.shutdown()
    }

    @Test
    fun sameStreamUrlWithDifferentLiveChannelNamesKeepsBothChannels() = runBlocking {
        val fake = FakeProvider(
            name = "SharedStreamChannels",
            supportedTypes = setOf(TvType.Live),
            pageHandler = { _, _ ->
                HomePageResponse(
                    items = listOf(
                        HomePageList(
                            "Live",
                            listOf(
                                newLiveSearchResponse("News", "https://example.invalid/live/shared", TvType.Live, fix = false),
                                newLiveSearchResponse("Sports", "https://example.invalid/live/shared", TvType.Live, fix = false)
                            )
                        )
                    ),
                    hasNext = false
                )
            }
        )
        val manager = MultiPluginManager(providerLoader = { listOf(fake) })
        manager.syncPlugin(record("p_shared", "Shared"))
        val channels = manager.getMergedSectionItems(PluginSectionKey.LIVE)
        assertEquals(2, channels.size)
        assertTrue(channels.any { it.title == "News" })
        assertTrue(channels.any { it.title == "Sports" })
        manager.shutdown()
    }

    @Test
    fun automaticRoutingIncludesRuntimeLiveTypesButManualRoutingStaysStrict() = runBlocking {
        val fake = FakeProvider(
            name = "RuntimeLive",
            supportedTypes = setOf(TvType.Live),
            pageHandler = { _, _ ->
                HomePageResponse(
                    items = listOf(
                        HomePageList("Live", listOf(
                            newLiveSearchResponse("Runtime Channel", "https://example.invalid/live/runtime", TvType.Live, fix = false)
                        )),
                        HomePageList("Movies", listOf(
                            newMovieSearchResponse("Runtime Movie", "https://example.invalid/movie/runtime", TvType.Movie, fix = false)
                        ))
                    ),
                    hasNext = false
                )
            }
        )
        val autoRecord = record("p_auto", "Auto").copy(
            tvTypes = listOf("Movie"),
            detectedSections = setOf(PluginSectionKey.MOVIE),
            assignedSections = setOf(PluginSectionKey.MOVIE),
            isManualRouting = false
        )
        val autoManager = MultiPluginManager(providerLoader = { listOf(fake) })
        autoManager.syncPlugin(autoRecord)
        assertEquals(1, autoManager.getMergedSectionItems(PluginSectionKey.LIVE).size)
        assertEquals(1, autoManager.getMergedSectionItems(PluginSectionKey.MOVIE).size)
        autoManager.shutdown()

        // A selected routing profile isolates the plugin to its assigned sections.
        // Runtime expansion applies only to automatic routing with no profile/manual override.
        val profileRecord = autoRecord.copy(
            pluginId = "p_profile",
            isProfileRouting = true,
            isManualRouting = false
        )
        val profileManager = MultiPluginManager(providerLoader = { listOf(fake) })
        profileManager.syncPlugin(profileRecord)
        assertTrue(profileManager.getMergedSectionItems(PluginSectionKey.LIVE).isEmpty())
        assertEquals(1, profileManager.getMergedSectionItems(PluginSectionKey.MOVIE).size)
        profileManager.shutdown()

        val manualRecord = autoRecord.copy(
            pluginId = "p_manual",
            isManualRouting = true,
            assignedSections = setOf(PluginSectionKey.MOVIE)
        )
        val manualManager = MultiPluginManager(providerLoader = { listOf(fake) })
        manualManager.syncPlugin(manualRecord)
        assertTrue(manualManager.getMergedSectionItems(PluginSectionKey.LIVE).isEmpty())
        manualManager.shutdown()
    }

    @Test
    fun crossPluginDeduplicationRemovesDuplicateUrlsAcrossEnabledPlugins() = runBlocking {
        val manager = MultiPluginManager(
            providerLoader = { rec ->
                listOf(
                    FakeProvider(
                        name = rec.displayName,
                        pageHandler = { _, _ ->
                            val dupUrl = if (rec.pluginId == "p_one") {
                                "https://Example.invalid/movies/shared-1/"
                            } else {
                                "https://example.invalid/movies/shared-1"
                            }
                            HomePageResponse(
                                items = listOf(
                                    HomePageList(
                                        if (rec.pluginId == "p_one") "Cat A" else "Cat B",
                                        listOf(
                                            newMovieSearchResponse("Shared Movie", dupUrl, TvType.Movie, fix = false),
                                            newMovieSearchResponse(
                                                "Unique ${rec.pluginId}",
                                                "https://example.invalid/movies/${rec.pluginId}",
                                                TvType.Movie,
                                                fix = false
                                            )
                                        )
                                    )
                                ),
                                hasNext = false
                            )
                        }
                    )
                )
            },
            cacheStore = InMemoryPluginCacheStore()
        )
        manager.syncAll(listOf(record("p_one", "First"), record("p_two", "Second")))
        val mergedMovies = manager.getMergedSectionItems(PluginSectionKey.MOVIE)
        assertEquals("Expected 3 unique movies after cross-plugin dedup", 3, mergedMovies.size)
        manager.shutdown()
    }

    @Test
    fun repositoryParserEncodesRawSpacesAndRejectsBrokenInputs() {
        val rawJson = """
            [
              {"name":"Spaced Plugin","internalName":"SpacedPlugin","url":"https://raw.githubusercontent.com/org/repo/builds/My Plugin 2.cs3","version":2,"tvTypes":["live","Movie"]}
            ]
        """.trimIndent()
        val parsed = PluginRepositoryParser.parseBody("https://raw.githubusercontent.com/org/repo/builds/plugins.json", rawJson)
        assertTrue(parsed is ParsedRepositoryResult.Catalog)
        val plugins = (parsed as ParsedRepositoryResult.Catalog).plugins
        assertEquals(1, plugins.size)
        assertEquals("https://raw.githubusercontent.com/org/repo/builds/My%20Plugin%202.cs3", plugins[0].url)
        assertTrue(PluginRepositoryParser.isDirectCs3Url(plugins[0].url))
        assertFalse(PluginRepositoryParser.isValidHttpUrl("ftp://invalid.example/plugins.json"))
        assertTrue(PluginRepositoryParser.parseBody("https://host.example/plugins.json", "") is ParsedRepositoryResult.Invalid)
        assertTrue(PluginRepositoryParser.parseBody("https://host.example/plugins.json", """{"foo":"bar"}""") is ParsedRepositoryResult.Invalid)
    }

    @Test
    fun registryStorePersistsEnableDisableAcrossRestart() {
        val file = tempDir.newFile("cloudstream_registry.json")
        val store1 = PluginRegistryStore(file)
        store1.upsertRepository(
            PluginRepositoryRecord(
                repoUrl = "https://host.example/plugins.json",
                title = "Demo Repo",
                discoveredPluginCount = 1
            )
        )
        val initial = RegisteredPluginRecord(
            pluginId = "local_1",
            displayName = "Demo Plugin",
            sourceType = PluginSourceType.LOCAL_CS3,
            sha256 = "abc123",
            hasSignature = false,
            enabled = true,
            userApprovedUnsigned = true,
            approvedSha256 = "abc123"
        )
        store1.upsertPlugin(initial)
        store1.upsertPlugin(initial.copy(enabled = false))

        // Simulate app restart with brand-new store instance
        val store2 = PluginRegistryStore(file)
        val loaded = store2.load()
        assertEquals(1, loaded.repositories.size)
        assertEquals(1, loaded.plugins.size)
        assertFalse(loaded.plugins.first().enabled)
        assertTrue(loaded.plugins.first().userApprovedUnsigned)
    }

    @Test
    fun staticInspectorRejectsCorruptMissingDexAndZipSlip() {
        val emptyResult = Cs3StaticInspector.inspectBytes(ByteArray(0))
        assertFalse(emptyResult.isValidArchive)

        val corruptResult = Cs3StaticInspector.inspectBytes("not a zip archive".toByteArray())
        assertFalse(corruptResult.isValidArchive)

        // Valid ZIP missing classes.dex
        val missingDexBytes = java.io.ByteArrayOutputStream().use { baos ->
            java.util.zip.ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(java.util.zip.ZipEntry("manifest.json"))
                zos.write("""{"pluginClassName":"com.test.P","name":"Test","version":1}""".toByteArray())
                zos.closeEntry()
            }
            baos.toByteArray()
        }
        val missingDex = Cs3StaticInspector.inspectBytes(missingDexBytes)
        assertTrue(missingDex.isValidArchive)
        assertFalse(missingDex.hasValidDex)
        assertFalse(missingDex.hasSignature)
        assertEquals("com.test.P", missingDex.manifest?.pluginClassName)

        // Zip-slip guard
        val slipBytes = java.io.ByteArrayOutputStream().use { baos ->
            java.util.zip.ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(java.util.zip.ZipEntry("../evil.dex"))
                zos.write("x".toByteArray())
                zos.closeEntry()
            }
            baos.toByteArray()
        }
        val slipResult = Cs3StaticInspector.inspectBytes(slipBytes)
        assertFalse(slipResult.isValidArchive)
    }

    @Test
    fun staticInspectorBlocksUnsignedAndRequiresResourcesExecutionPolicy() {
        val fakeZip = java.io.ByteArrayOutputStream().use { baos ->
            java.util.zip.ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(java.util.zip.ZipEntry("manifest.json"))
                zos.write("""{"pluginClassName":"com.test.Res","name":"ResPlugin","version":1,"requiresResources":true}""".toByteArray())
                zos.closeEntry()
                zos.putNextEntry(java.util.zip.ZipEntry("classes.dex"))
                zos.write(byteArrayOf('d'.code.toByte(), 'e'.code.toByte(), 'x'.code.toByte(), '\n'.code.toByte(), '0'.code.toByte(), '3'.code.toByte(), '5'.code.toByte(), 0))
                zos.closeEntry()
            }
            baos.toByteArray()
        }
        val inspected = Cs3StaticInspector.inspectBytes(fakeZip)
        assertTrue(inspected.isValidArchive)
        assertTrue(inspected.hasValidDex)
        assertEquals("dex035", inspected.dexMagic)
        assertFalse(inspected.hasSignature)
        assertEquals(true, inspected.manifest?.requiresResources)
    }

    @Test
    fun liveMoviesAndSeriesOnlyPluginsRouteToCorrectSections() = runBlocking {
        val manager = MultiPluginManager(
            providerLoader = { rec ->
                when (rec.pluginId) {
                    "p_live" -> listOf(
                        FakeProvider(
                            name = "LiveOnly",
                            supportedTypes = setOf(TvType.Live),
                            pageHandler = { _, _ ->
                                HomePageResponse(
                                    listOf(
                                        HomePageList(
                                            "Sports",
                                            listOf(newLiveSearchResponse("Ch 1", "https://live.example/1", TvType.Live, fix = false))
                                        )
                                    ),
                                    hasNext = false
                                )
                            }
                        )
                    )
                    "p_movie" -> listOf(
                        FakeProvider(
                            name = "MoviesOnly",
                            supportedTypes = setOf(TvType.Movie),
                            pageHandler = { _, _ ->
                                HomePageResponse(
                                    listOf(
                                        HomePageList(
                                            "New Movies",
                                            listOf(newMovieSearchResponse("Film 1", "https://movie.example/1", TvType.Movie, fix = false))
                                        )
                                    ),
                                    hasNext = false
                                )
                            }
                        )
                    )
                    else -> listOf(
                        FakeProvider(
                            name = "SeriesOnly",
                            supportedTypes = setOf(TvType.TvSeries),
                            pageHandler = { _, _ ->
                                HomePageResponse(
                                    listOf(
                                        HomePageList(
                                            "Drama",
                                            listOf(newTvSeriesSearchResponse("Show 1", "https://series.example/1", TvType.TvSeries, fix = false))
                                        )
                                    ),
                                    hasNext = false
                                )
                            }
                        )
                    )
                }
            },
            cacheStore = InMemoryPluginCacheStore()
        )
        manager.syncAll(listOf(record("p_live", "Live"), record("p_movie", "Movies"), record("p_series", "Series")))
        assertEquals(listOf("Ch 1"), manager.getMergedSectionItems(PluginSectionKey.LIVE).map { it.title })
        assertEquals(listOf("Film 1"), manager.getMergedSectionItems(PluginSectionKey.MOVIE).map { it.title })
        assertEquals(listOf("Show 1"), manager.getMergedSectionItems(PluginSectionKey.SERIES).map { it.title })
        manager.shutdown()
    }

    @Test
    fun pluginWithoutHasMainPageAndEmptyMainPageStillFetchesFallbackCatalog() = runBlocking {
        val fake = FakeProvider(
            name = "ImplicitCatalog",
            hasMainPage = false,
            mainPage = emptyList(),
            supportedTypes = setOf(TvType.Live, TvType.Movie),
            pageHandler = { page, req ->
                assertEquals(1, page)
                assertEquals("ImplicitCatalog", req.name)
                HomePageResponse(
                    listOf(
                        HomePageList(
                            "Default",
                            listOf(
                                newLiveSearchResponse("Live X", "https://implicit.example/live/1", TvType.Live, fix = false),
                                newMovieSearchResponse("Movie X", "https://implicit.example/movie/1", TvType.Movie, fix = false)
                            )
                        )
                    ),
                    hasNext = false
                )
            }
        )
        val manager = MultiPluginManager(providerLoader = { listOf(fake) }, cacheStore = InMemoryPluginCacheStore())
        manager.syncPlugin(record("p_implicit", "Implicit"))
        assertEquals(PluginLoadStage.READY, manager.states.value["p_implicit"]?.stage)
        assertEquals(1, manager.getMergedSectionItems(PluginSectionKey.LIVE).size)
        assertEquals(1, manager.getMergedSectionItems(PluginSectionKey.MOVIE).size)
        manager.shutdown()
    }

    @Test
    fun emptyCatalogPluginCompletesReadyWithoutError() = runBlocking {
        val fake = FakeProvider(
            name = "EmptyCatalog",
            hasMainPage = true,
            pageHandler = { _, _ -> HomePageResponse(emptyList(), hasNext = false) }
        )
        val manager = MultiPluginManager(providerLoader = { listOf(fake) }, cacheStore = InMemoryPluginCacheStore())
        manager.syncPlugin(record("p_empty", "Empty"))
        val state = manager.states.value["p_empty"]!!
        assertEquals(PluginLoadStage.READY, state.stage)
        assertTrue(state.errorMessage == null)
        assertTrue(manager.getMergedSectionItems(PluginSectionKey.LIVE).isEmpty())
        assertTrue(manager.getMergedSectionItems(PluginSectionKey.MOVIE).isEmpty())
        assertTrue(manager.getMergedSectionItems(PluginSectionKey.SERIES).isEmpty())
        manager.shutdown()
    }

    @Test
    fun partialRefreshKeepsPreviouslyCachedSectionsWhenAnotherCategoryFails() = runBlocking {
        val shouldFailMovies = AtomicBoolean(false)
        val fake = FakeProvider(
            name = "MixedFlaky",
            supportedTypes = setOf(TvType.Live, TvType.Movie),
            mainPage = listOf(MainPageData("Live", "live"), MainPageData("Movies", "movies")),
            pageHandler = { _, request ->
                if (request.name == "Movies" && shouldFailMovies.get()) {
                    throw RuntimeException("movies endpoint temporarily unavailable")
                }
                val item = if (request.name == "Live") {
                    newLiveSearchResponse("Live Channel", "https://mixed.example/live/1", TvType.Live, fix = false)
                } else {
                    newMovieSearchResponse("Cached Movie", "https://mixed.example/movie/1", TvType.Movie, fix = false)
                }
                HomePageResponse(listOf(HomePageList(request.name, listOf(item))), hasNext = false)
            }
        )
        val manager = MultiPluginManager(providerLoader = { listOf(fake) }, cacheStore = InMemoryPluginCacheStore())
        manager.syncPlugin(record("p_mixed_flaky", "Mixed"))
        assertEquals(1, manager.getMergedSectionItems(PluginSectionKey.MOVIE).size)

        shouldFailMovies.set(true)
        manager.syncPlugin(record("p_mixed_flaky", "Mixed"))
        assertEquals(1, manager.getMergedSectionItems(PluginSectionKey.LIVE).size)
        assertEquals("Cached Movie", manager.getMergedSectionItems(PluginSectionKey.MOVIE).single().title)
        assertTrue(manager.states.value["p_mixed_flaky"]!!.telemetry.partialErrors > 0)
        manager.shutdown()
    }

    @Test
    fun pageLoadErrorReportsErrorWithoutCacheAndPreservesCacheOnRefresh() = runBlocking {
        val cache = InMemoryPluginCacheStore()
        val shouldFail = AtomicBoolean(true)
        val manager = MultiPluginManager(
            providerLoader = {
                listOf(
                    FakeProvider(
                        name = "Flaky",
                        pageHandler = { _, _ ->
                            if (shouldFail.get()) throw RuntimeException("HTTP 503 upstream down")
                            HomePageResponse(
                                listOf(
                                    HomePageList(
                                        "Live",
                                        listOf(newLiveSearchResponse("Stable Ch", "https://flaky.example/1", TvType.Live, fix = false))
                                    )
                                ),
                                hasNext = false
                            )
                        }
                    )
                )
            },
            cacheStore = cache
        )

        // First attempt with no cache -> ERROR
        manager.syncPlugin(record("p_flaky", "Flaky"))
        assertEquals(PluginLoadStage.ERROR, manager.states.value["p_flaky"]?.stage)

        // Succeed -> READY and cached
        shouldFail.set(false)
        manager.syncPlugin(record("p_flaky", "Flaky"))
        assertEquals(PluginLoadStage.READY, manager.states.value["p_flaky"]?.stage)
        assertEquals(1, manager.getMergedSectionItems(PluginSectionKey.LIVE).size)

        // Refresh fails -> CACHED, items preserved
        shouldFail.set(true)
        manager.syncPlugin(record("p_flaky", "Flaky"))
        assertEquals(PluginLoadStage.CACHED, manager.states.value["p_flaky"]?.stage)
        assertEquals(1, manager.getMergedSectionItems(PluginSectionKey.LIVE).size)
        manager.shutdown()
    }

    @Test
    fun refreshDoesNotDuplicateItemsAndPreservesMultiProviderHeaderForwarding() = runBlocking {
        val liveApi = FakeProvider(
            name = "LivePart",
            mainUrl = "https://live-part.example",
            supportedTypes = setOf(TvType.Live),
            pageHandler = { _, _ ->
                HomePageResponse(
                    listOf(
                        HomePageList(
                            "News",
                            listOf(newLiveSearchResponse("News HD", "https://live-part.example/news", TvType.Live, fix = false))
                        )
                    ),
                    hasNext = false
                )
            }
        )
        val movieApi = FakeProvider(
            name = "MoviePart",
            mainUrl = "https://movie-part.example",
            supportedTypes = setOf(TvType.Movie),
            pageHandler = { _, _ ->
                HomePageResponse(
                    listOf(
                        HomePageList(
                            "Action",
                            listOf(newMovieSearchResponse("Action Film", "https://movie-part.example/film/9", TvType.Movie, fix = false))
                        )
                    ),
                    hasNext = false
                )
            },
            loadHandler = { url ->
                com.lagradost.cloudstream3.MovieLoadResponse(
                    name = "Action Film",
                    url = url,
                    apiName = "MoviePart",
                    type = TvType.Movie,
                    dataUrl = "https://movie-part.example/embed/9",
                    headers = mapOf("Cookie" to "sid=keep123", "Origin" to "https://movie-part.example")
                )
            },
            linkHandler = { _, cb ->
                cb(
                    ExtractorLink(
                        source = "MoviePart",
                        name = "1080p",
                        url = "https://cdn.example/action.m3u8",
                        referer = "https://movie-part.example/",
                        quality = Qualities.P1080.value,
                        type = ExtractorLinkType.M3U8,
                        headers = mapOf("User-Agent" to "CustomPlayer/1.0")
                    )
                )
                true
            }
        )

        val manager = MultiPluginManager(
            providerLoader = { listOf(liveApi, movieApi) },
            cacheStore = InMemoryPluginCacheStore()
        )
        val rec = record("p_multi", "Multi")
        manager.syncPlugin(rec)
        manager.syncPlugin(rec) // refresh again -> zero duplicates

        assertEquals(1, manager.getMergedSectionItems(PluginSectionKey.LIVE).size)
        assertEquals(1, manager.getMergedSectionItems(PluginSectionKey.MOVIE).size)

        // Must resolve against MoviePart (2nd provider), NOT LivePart (1st provider), and merge load() + link() headers.
        val playback = manager.resolvePlayableLinks("p_multi", "https://movie-part.example/film/9")
        assertTrue("Expected movie playback to succeed via MoviePart provider", playback.isSuccess)
        val result = playback.getOrThrow()
        assertEquals("https://cdn.example/action.m3u8", result.primaryUrl)
        assertEquals("https://movie-part.example/", result.headers["Referer"])
        assertEquals("CustomPlayer/1.0", result.headers["User-Agent"])
        assertEquals("sid=keep123", result.headers["Cookie"])
        assertEquals("https://movie-part.example", result.headers["Origin"])
        assertTrue(result.combinedStreamUrl.contains("Referer="))
        assertTrue(result.combinedStreamUrl.contains("Cookie="))
        assertEquals(1, movieApi.loadCalls.get())
        assertEquals(0, liveApi.loadCalls.get())
        manager.shutdown()
    }

    @Test
    fun repositoryParserSupportsPluginListsGithubBlobBomAndRejectsHtml() {
        val normalized = PluginRepositoryParser.normalizeUrl(
            "\uFEFF https://github.com/owner/cs-repo/blob/main/repo.json "
        )
        assertEquals("https://raw.githubusercontent.com/owner/cs-repo/main/repo.json", normalized)

        val repoJson = "\uFEFF" + """
            {
              "name": "Arabic Repo",
              "description": "Community CS3 repo",
              "manifestVersion": 1,
              "pluginLists": [
                "https://raw.githubusercontent.com/owner/cs-repo/builds/plugins.json",
                "./extra/plugins.json"
              ]
            }
        """.trimIndent()
        val parsed = PluginRepositoryParser.parseBody(normalized, repoJson)
        assertTrue("Expected PluginLists result", parsed is ParsedRepositoryResult.PluginLists)
        val lists = parsed as ParsedRepositoryResult.PluginLists
        assertEquals("Arabic Repo", lists.title)
        assertEquals(
            listOf(
                "https://raw.githubusercontent.com/owner/cs-repo/builds/plugins.json",
                "https://raw.githubusercontent.com/owner/cs-repo/main/extra/plugins.json"
            ),
            lists.listUrls
        )

        val htmlResp = PluginRepositoryParser.parseBody(
            "https://github.com/owner/cs-repo/blob/main/repo.json",
            "<!DOCTYPE html><html><body>GitHub</body></html>"
        )
        assertTrue(htmlResp is ParsedRepositoryResult.Invalid)
        assertTrue((htmlResp as ParsedRepositoryResult.Invalid).reason.contains("HTML"))
    }

    @Test
    fun linkageErrorInOnePluginIsContainedAndReportedWithoutCrashingSiblings() = runBlocking {
        val manager = MultiPluginManager(
            providerLoader = { rec ->
                if (rec.pluginId == "p_linkage") {
                    throw NoClassDefFoundError("androidx.preference.PreferenceFragmentCompat")
                }
                listOf(
                    FakeProvider(
                        name = "Healthy",
                        supportedTypes = setOf(TvType.Live),
                        pageHandler = { _, _ ->
                            HomePageResponse(
                                listOf(
                                    HomePageList(
                                        "Live",
                                        listOf(newLiveSearchResponse("OK Ch", "https://ok.example/1", TvType.Live, fix = false))
                                    )
                                ),
                                hasNext = false
                            )
                        }
                    )
                )
            },
            cacheStore = InMemoryPluginCacheStore()
        )
        manager.syncAll(listOf(record("p_linkage", "BrokenDex"), record("p_ok", "Healthy")))
        val broken = manager.states.value["p_linkage"]!!
        val healthy = manager.states.value["p_ok"]!!
        assertEquals(PluginLoadStage.ERROR, broken.stage)
        assertTrue(broken.errorMessage.orEmpty().contains("NoClassDefFoundError"))
        assertEquals("linkage_error", broken.telemetry.stopReason)
        assertEquals(PluginLoadStage.READY, healthy.stage)
        assertEquals(1, manager.getMergedSectionItems(PluginSectionKey.LIVE).size)
        manager.shutdown()
    }

    @Test
    fun registryStoreInvokesOnErrorCallbackForCorruptJson() {
        val file = tempDir.newFile("corrupt_registry.json")
        file.writeText("{not valid json")
        var capturedError = ""
        val store = PluginRegistryStore(file, onError = { capturedError = it })
        val snapshot = store.load()
        assertTrue(snapshot.plugins.isEmpty())
        assertTrue("Expected error callback to be invoked", capturedError.contains("Failed to read plugin registry"))
    }
}

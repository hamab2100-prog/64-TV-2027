package com.sixtyfourtv.cloudstream.runtime

import com.lagradost.cloudstream3.HomePageList
import com.lagradost.cloudstream3.HomePageResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageData
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.newLiveSearchResponse
import com.lagradost.cloudstream3.newMovieSearchResponse
import com.lagradost.cloudstream3.newTvSeriesSearchResponse
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PluginRoutingTest {

    @get:Rule
    val tempDir = TemporaryFolder()

    private class MixedCatalogProvider(
        override var name: String,
        override var supportedTypes: Set<TvType>,
        private val itemsBuilder: MainAPI.() -> List<SearchResponse>
    ) : MainAPI() {
        override var mainUrl: String = "https://example.invalid"
        override var hasMainPage: Boolean = true
        override val mainPage: List<MainPageData> = listOf(MainPageData("All", "all"))

        override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
            return HomePageResponse(
                items = listOf(HomePageList("Catalog", itemsBuilder(this))),
                hasNext = false
            )
        }
    }

    @Test
    fun routingProfilesIsolateLiveAndVodSectionsWithoutMixing() = runBlocking {
        val profiles = listOf(
            PluginRoutingProfile(matchKey = "provider_live", targetSections = setOf(PluginSectionKey.LIVE)),
            PluginRoutingProfile(matchKey = "provider_vod", targetSections = setOf(PluginSectionKey.MOVIE, PluginSectionKey.SERIES))
        )

        val (liveDetected, liveAssigned) = PluginRoutingResolver.resolveInitialRouting(
            displayName = "Provider Live",
            internalName = "provider_live",
            tvTypes = listOf("Live", "Movie", "TvSeries"),
            profiles = profiles
        )
        assertEquals(setOf(PluginSectionKey.LIVE, PluginSectionKey.MOVIE, PluginSectionKey.SERIES), liveDetected)
        assertEquals(setOf(PluginSectionKey.LIVE), liveAssigned)

        val (vodDetected, vodAssigned) = PluginRoutingResolver.resolveInitialRouting(
            displayName = "Provider VOD",
            internalName = "provider_vod",
            tvTypes = listOf("Movie", "TvSeries"),
            profiles = profiles
        )
        assertEquals(setOf(PluginSectionKey.MOVIE, PluginSectionKey.SERIES), vodDetected)
        assertEquals(setOf(PluginSectionKey.MOVIE, PluginSectionKey.SERIES), vodAssigned)

        val recLive = RegisteredPluginRecord(
            pluginId = "p_live",
            displayName = "Provider Live",
            sourceType = PluginSourceType.REPOSITORY_ITEM,
            tvTypes = listOf("Live", "Movie", "TvSeries"),
            detectedSections = liveDetected,
            assignedSections = liveAssigned,
            isProfileRouting = true,
            enabled = true
        )
        val recVod = RegisteredPluginRecord(
            pluginId = "p_vod",
            displayName = "Provider VOD",
            sourceType = PluginSourceType.REPOSITORY_ITEM,
            tvTypes = listOf("Movie", "TvSeries"),
            detectedSections = vodDetected,
            assignedSections = vodAssigned,
            isProfileRouting = true,
            enabled = true
        )

        val manager = MultiPluginManager(
            providerLoader = { rec ->
                if (rec.pluginId == "p_live") {
                    listOf(
                        MixedCatalogProvider(
                            name = rec.displayName,
                            supportedTypes = setOf(TvType.Live, TvType.Movie, TvType.TvSeries)
                        ) {
                            listOf(
                                newLiveSearchResponse("Ch 1", "https://example.invalid/live/1", TvType.Live, fix = false),
                                newMovieSearchResponse("Hidden Movie", "https://example.invalid/movie/from-live", TvType.Movie, fix = false),
                                newTvSeriesSearchResponse("Hidden Series", "https://example.invalid/series/from-live", TvType.TvSeries, fix = false)
                            )
                        }
                    )
                } else {
                    listOf(
                        MixedCatalogProvider(
                            name = rec.displayName,
                            supportedTypes = setOf(TvType.Movie, TvType.TvSeries)
                        ) {
                            listOf(
                                newLiveSearchResponse("Hidden Live", "https://example.invalid/live/from-vod", TvType.Live, fix = false),
                                newMovieSearchResponse("Movie 1", "https://example.invalid/movie/1", TvType.Movie, fix = false),
                                newTvSeriesSearchResponse("Series 1", "https://example.invalid/series/1", TvType.TvSeries, fix = false)
                            )
                        }
                    )
                }
            },
            cacheStore = InMemoryPluginCacheStore()
        )

        manager.syncAll(listOf(recLive, recVod))

        // LIVE contains only Provider Live's channel (VOD live leaked nothing)
        val live = manager.getMergedSectionItems(PluginSectionKey.LIVE)
        assertEquals(listOf("Ch 1"), live.map { it.title })

        // MOVIE contains only Provider VOD's movie (Provider Live's movie leaked nothing)
        val movies = manager.getMergedSectionItems(PluginSectionKey.MOVIE)
        assertEquals(listOf("Movie 1"), movies.map { it.title })

        // SERIES contains only Provider VOD's series (Provider Live's series leaked nothing)
        val series = manager.getMergedSectionItems(PluginSectionKey.SERIES)
        assertEquals(listOf("Series 1"), series.map { it.title })

        manager.shutdown()
    }

    @Test
    fun thirdUnknownMultiTypePluginAutoRoutesToAllSupportedSectionsAndDeduplicates() = runBlocking {
        val profiles = listOf(
            PluginRoutingProfile(matchKey = "provider_live", targetSections = setOf(PluginSectionKey.LIVE))
        )
        val (detected, assigned) = PluginRoutingResolver.resolveInitialRouting(
            displayName = "New Third Pack",
            internalName = "newthirdpack",
            tvTypes = listOf("Live", "Movie", "Anime", "TvSeries"),
            profiles = profiles
        )
        assertEquals(setOf(PluginSectionKey.LIVE, PluginSectionKey.MOVIE, PluginSectionKey.SERIES), detected)
        assertEquals(detected, assigned)

        val p1 = RegisteredPluginRecord(
            pluginId = "p1",
            displayName = "First",
            sourceType = PluginSourceType.REPOSITORY_ITEM,
            detectedSections = setOf(PluginSectionKey.LIVE, PluginSectionKey.MOVIE),
            assignedSections = setOf(PluginSectionKey.LIVE, PluginSectionKey.MOVIE),
            enabled = true
        )
        val p3 = RegisteredPluginRecord(
            pluginId = "p3",
            displayName = "New Third Pack",
            sourceType = PluginSourceType.REPOSITORY_ITEM,
            detectedSections = detected,
            assignedSections = assigned,
            enabled = true
        )
        val broken = RegisteredPluginRecord(
            pluginId = "p_broken",
            displayName = "Broken Pack",
            sourceType = PluginSourceType.REPOSITORY_ITEM,
            enabled = true
        )

        val manager = MultiPluginManager(
            providerLoader = { rec ->
                when (rec.pluginId) {
                    "p_broken" -> throw IllegalStateException("simulated failure")
                    "p1" -> listOf(
                        MixedCatalogProvider(
                            name = "First",
                            supportedTypes = setOf(TvType.Live, TvType.Movie)
                        ) {
                            listOf(
                                newLiveSearchResponse("Shared Ch", "https://Example.invalid/ch/shared/", TvType.Live, fix = false),
                                newMovieSearchResponse("Shared Film", "https://example.invalid/film/shared", TvType.Movie, fix = false)
                            )
                        }
                    )
                    else -> listOf(
                        MixedCatalogProvider(
                            name = "New Third Pack",
                            supportedTypes = setOf(TvType.Live, TvType.Movie, TvType.Anime)
                        ) {
                            listOf(
                                newLiveSearchResponse("Shared Ch Dup", "https://example.invalid/ch/shared", TvType.Live, fix = false),
                                newLiveSearchResponse("Unique Ch 3", "https://example.invalid/ch/3", TvType.Live, fix = false),
                                newMovieSearchResponse("Shared Film Dup", "https://Example.invalid/film/shared/", TvType.Movie, fix = false),
                                newTvSeriesSearchResponse("Anime 3", "https://example.invalid/anime/3", TvType.Anime, fix = false)
                            )
                        }
                    )
                }
            },
            cacheStore = InMemoryPluginCacheStore()
        )

        manager.syncAll(listOf(p1, broken, p3))

        assertEquals(PluginLoadStage.ERROR, manager.states.value["p_broken"]?.stage)
        assertEquals(2, manager.getMergedSectionItems(PluginSectionKey.LIVE).size)
        assertEquals(1, manager.getMergedSectionItems(PluginSectionKey.MOVIE).size)
        assertEquals(1, manager.getMergedSectionItems(PluginSectionKey.SERIES).size)
        assertTrue(
            manager.states.value["p3"]!!.detectedSections.containsAll(
                setOf(PluginSectionKey.LIVE, PluginSectionKey.MOVIE, PluginSectionKey.SERIES)
            )
        )

        // Manual override hides p3 from SERIES immediately without re-sync
        manager.updateRecordRouting(p3.copy(assignedSections = setOf(PluginSectionKey.LIVE), isManualRouting = true))
        assertEquals(0, manager.getMergedSectionItems(PluginSectionKey.SERIES).size)
        assertEquals(2, manager.getMergedSectionItems(PluginSectionKey.LIVE).size)

        // Manual override with empty set hides p3 from all sections cleanly
        manager.updateRecordRouting(p3.copy(assignedSections = emptySet(), isManualRouting = true))
        assertEquals(1, manager.getMergedSectionItems(PluginSectionKey.LIVE).size)

        manager.shutdown()
    }

    @Test
    fun canonicalDeduplicationPreservesLiveAliasesButCollapsesVodAliases() {
        val manager = MultiPluginManager(
            providerLoader = { emptyList() },
            cacheStore = InMemoryPluginCacheStore()
        )
        val url = "https://example.invalid/shared/item/"
        assertTrue(
            manager.canonicalDedupeKey(PluginSectionKey.LIVE, url, "Channel One") !=
                manager.canonicalDedupeKey(PluginSectionKey.LIVE, url, "Channel Two")
        )
        assertEquals(
            manager.canonicalDedupeKey(PluginSectionKey.MOVIE, url, "Film One"),
            manager.canonicalDedupeKey(PluginSectionKey.MOVIE, url, "Film Two")
        )
        assertEquals(
            manager.canonicalDedupeKey(PluginSectionKey.SERIES, url, "Series One"),
            manager.canonicalDedupeKey(PluginSectionKey.SERIES, url, "Series Two")
        )
        manager.shutdown()
    }

    @Test
    fun registryStorePersistsManualRoutingAndReadsLegacyJsonWithoutRoutingFields() {
        val file = tempDir.newFile("cloudstream_registry.json")
        // Simulate an older registry file written before routing fields existed
        file.writeText(
            """
            {
              "schemaVersion": 1,
              "repositories": [],
              "plugins": [
                {
                  "pluginId": "legacy_1",
                  "displayName": "Legacy Plugin",
                  "sourceType": "LOCAL_CS3",
                  "enabled": true
                }
              ]
            }
            """.trimIndent()
        )

        val store1 = PluginRegistryStore(file)
        val migrated = store1.load()
        assertEquals(1, migrated.plugins.size)
        assertFalse(migrated.plugins.first().isManualRouting)
        assertTrue(migrated.plugins.first().assignedSections.isEmpty())
        assertTrue(migrated.defaultRoutingProfiles.isEmpty())

        // Persist manual routing override + custom profile
        val updated = migrated.plugins.first().copy(
            detectedSections = setOf(PluginSectionKey.LIVE, PluginSectionKey.MOVIE),
            assignedSections = setOf(PluginSectionKey.MOVIE),
            isManualRouting = true
        )
        store1.save(
            migrated.copy(
                plugins = listOf(updated),
                defaultRoutingProfiles = listOf(
                    PluginRoutingProfile("legacyplugin", setOf(PluginSectionKey.LIVE))
                )
            )
        )

        // Simulate app restart
        val store2 = PluginRegistryStore(file)
        val reloaded = store2.load()
        val p = reloaded.plugins.first()
        assertTrue(p.isManualRouting)
        assertEquals(setOf(PluginSectionKey.MOVIE), p.assignedSections)
        assertEquals(setOf(PluginSectionKey.LIVE, PluginSectionKey.MOVIE), p.detectedSections)
        assertEquals(1, reloaded.defaultRoutingProfiles.size)
    }
}

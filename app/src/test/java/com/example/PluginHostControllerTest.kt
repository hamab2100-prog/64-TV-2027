package com.example

import com.example.plugins.PluginHostController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginHostControllerTest {

    @Test
    fun encodeAndDecodePluginRefsRoundTrip() {
        val ref = PluginHostController.encodeRef(
            pluginId = "local_abc123",
            itemUrl = "https://host.example/watch?id=42&lang=ar",
            isEpisode = true
        )
        assertTrue(PluginHostController.isPluginRef(ref))
        assertFalse(PluginHostController.isPluginRef("https://host.example/live.m3u8"))

        val decoded = PluginHostController.decodeRef(ref)
        assertNotNull(decoded)
        assertEquals("local_abc123", decoded!!.pluginId)
        assertEquals("https://host.example/watch?id=42&lang=ar", decoded.targetUrl)
        assertTrue(decoded.isEpisodeData)
    }

    @Test
    fun deterministicNegativeIdsAvoidCollisionsAcrossPlugins() {
        val ids = (1..5).flatMap { p ->
            (1..200).map { i ->
                PluginHostController.deterministicNegativeId("plugin_$p", "MOVIE", "https://example.invalid/m/$i")
            }
        }
        assertTrue(ids.all { it < 0 })
        assertEquals(ids.size, ids.toSet().size)
        assertNotEquals(
            PluginHostController.deterministicNegativeId("p1", "LIVE", "https://example.invalid/1"),
            PluginHostController.deterministicNegativeId("p2", "LIVE", "https://example.invalid/1")
        )
    }

    @Test
    fun defaultRoutingProfilesRouteOscarToLiveFaselToVodAndNewPluginsAutomatically() {
        val profiles = PluginHostController.DEFAULT_ROUTING_PROFILES

        val (oscarDetected, oscarAssigned) = com.sixtyfourtv.cloudstream.runtime.PluginRoutingResolver.resolveInitialRouting(
            displayName = "OscarTv",
            internalName = "OscarTv",
            tvTypes = listOf("Movie", "TvSeries", "Anime", "TvChannel", "Live"),
            profiles = profiles
        )
        assertEquals(
            setOf(
                com.sixtyfourtv.cloudstream.runtime.PluginSectionKey.LIVE,
                com.sixtyfourtv.cloudstream.runtime.PluginSectionKey.MOVIE,
                com.sixtyfourtv.cloudstream.runtime.PluginSectionKey.SERIES
            ),
            oscarDetected
        )
        assertEquals(
            setOf(com.sixtyfourtv.cloudstream.runtime.PluginSectionKey.LIVE),
            oscarAssigned
        )

        val (faselDetected, faselAssigned) = com.sixtyfourtv.cloudstream.runtime.PluginRoutingResolver.resolveInitialRouting(
            displayName = "Faselhd",
            internalName = "Faselhd",
            tvTypes = listOf("TvSeries", "Movie"),
            profiles = profiles
        )
        assertEquals(
            setOf(
                com.sixtyfourtv.cloudstream.runtime.PluginSectionKey.MOVIE,
                com.sixtyfourtv.cloudstream.runtime.PluginSectionKey.SERIES
            ),
            faselDetected
        )
        assertEquals(faselDetected, faselAssigned)

        // Third unknown plugin auto-routes from its declared tvTypes
        val (thirdDetected, thirdAssigned) = com.sixtyfourtv.cloudstream.runtime.PluginRoutingResolver.resolveInitialRouting(
            displayName = "FuturePack",
            internalName = "FuturePack",
            tvTypes = listOf("Live", "Movie", "TvSeries"),
            profiles = profiles
        )
        assertEquals(
            setOf(
                com.sixtyfourtv.cloudstream.runtime.PluginSectionKey.LIVE,
                com.sixtyfourtv.cloudstream.runtime.PluginSectionKey.MOVIE,
                com.sixtyfourtv.cloudstream.runtime.PluginSectionKey.SERIES
            ),
            thirdDetected
        )
        assertEquals(thirdDetected, thirdAssigned)
    }
}

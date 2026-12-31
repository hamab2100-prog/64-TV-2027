package com.example

import com.example.ui.components.parseStreamCandidates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CinematicPlayerStreamHeadersTest {

    @Test
    fun parsesInlineIptvHeadersAndKeepsBackupCandidatesSeparate() {
        val candidates = parseStreamCandidates(
            "https://edge.example/live/index.m3u8|User-Agent=TV Client&Referer=https://portal.example/&Cookie=session=abc|https://backup.example/live.m3u8|Origin=https://portal.example"
        )

        assertEquals(2, candidates.size)
        assertEquals("https://edge.example/live/index.m3u8", candidates[0].url)
        assertEquals("TV Client", candidates[0].headers["User-Agent"])
        assertEquals("https://portal.example/", candidates[0].headers["Referer"])
        assertEquals("session=abc", candidates[0].headers["Cookie"])
        assertEquals("https://backup.example/live.m3u8", candidates[1].url)
        assertEquals("https://portal.example", candidates[1].headers["Origin"])
    }

    @Test
    fun acceptsHeaderOnlyCandidateWithoutInventingHeaders() {
        val candidates = parseStreamCandidates("https://edge.example/live.m3u8")
        assertEquals(1, candidates.size)
        assertTrue(candidates.single().headers.isEmpty())
    }
}

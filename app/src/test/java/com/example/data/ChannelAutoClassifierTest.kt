package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ChannelAutoClassifierTest {

    @Test
    fun beInIsSeparatedFromGenericSports() {
        assertEquals("beIN SPORTS", ChannelAutoClassifier.classifyGroup("beIN MAX 2 HD", "Sports"))
        assertEquals("beIN SPORTS", ChannelAutoClassifier.classifyGroup("قناة بين سبورت 1", "الرياضة"))
    }

    @Test
    fun alwanSportsHasItsOwnGroup() {
        assertEquals("ألوان سبورت", ChannelAutoClassifier.classifyGroup("ALWAN SPORTS 2 HD", "Sports"))
        assertEquals("ألوان سبورت", ChannelAutoClassifier.classifyGroup("ألوان سبورت 1", "عام"))
    }

    @Test
    fun countriesAreSeparatedAndCanHaveGenreSubgroups() {
        assertEquals("الجزائر", ChannelAutoClassifier.classifyGroup("ENTV", "ALGERIA"))
        assertEquals("الجزائر • أخبار", ChannelAutoClassifier.classifyGroup("قناة الشروق", "أخبار الجزائر"))
        assertEquals("تونس", ChannelAutoClassifier.classifyGroup("الوطنية 1", "TUNISIA"))
        assertEquals("مصر • أخبار", ChannelAutoClassifier.classifyGroup("CBC Extra", "Egypt News"))
        assertEquals("المغرب • رياضة", ChannelAutoClassifier.classifyGroup("Arryadia", "Morocco Sports"))
    }

    @Test
    fun specialistGenresAreDetected() {
        assertEquals("طبخ", ChannelAutoClassifier.classifyGroup("Fatafeat", "Cooking"))
        assertEquals("أطفال", ChannelAutoClassifier.classifyGroup("Spacetoon", "Kids"))
        assertEquals("وثائقيات", ChannelAutoClassifier.classifyGroup("National Geographic", "Documentary"))
        assertEquals("ديني", ChannelAutoClassifier.classifyGroup("قناة القرآن الكريم", "General"))
        assertEquals("موسيقى", ChannelAutoClassifier.classifyGroup("Rotana Music", "Music"))
    }

    @Test
    fun unknownGroupsAreKeptOrSafelyGrouped() {
        assertEquals("قنوات أخرى", ChannelAutoClassifier.classifyGroup("Channel X", "Default"))
        assertEquals("Entertainment HD", ChannelAutoClassifier.classifyGroup("Channel X", "Entertainment HD"))
    }

    @Test
    fun nonLiveItemsAreNotChanged() {
        val movie = PlaylistItem(id = 1, title = "Cooking Show", url = "opaque", category = "MOVIE", groupName = "Default")
        assertSame(movie, ChannelAutoClassifier.classify(movie))
    }
}

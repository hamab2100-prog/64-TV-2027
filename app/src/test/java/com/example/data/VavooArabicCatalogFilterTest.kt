package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Test

class VavooArabicCatalogFilterTest {
    @Test
    fun keepsOnlyArabicCategoryForVavoo() {
        val items = listOf(
            item("Vavoo.cs3", "Arabic"),
            item("Vavoo.cs3", "German"),
            item("Vavoo.cs3", "Sports"),
            item("Other.cs3", "German")
        )

        val filtered = filterVavooArabicCatalogItems(items)

        assertEquals(listOf("Arabic", "German"), filtered.map { it.categoryName })
    }

    @Test
    fun arabicMatchIsCaseInsensitiveAndTrimsWhitespace() {
        val filtered = filterVavooArabicCatalogItems(listOf(item("Vavoo.cs3", "  aRaBiC  ")))
        assertEquals(1, filtered.size)
    }

    private fun item(file: String, category: String) = LiveCatalogIngestItem(
        pluginId = "repo_plugin",
        itemUrl = "https://example.org/channel",
        title = "Test channel",
        addonSourceUrl = "https://raw.githubusercontent.com/doGior/doGiorsHadEnough/builds/$file",
        categoryName = category
    )
}

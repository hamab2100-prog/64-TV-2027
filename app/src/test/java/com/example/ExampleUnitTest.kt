package com.example

import org.junit.Assert.*
import org.junit.Test
import okhttp3.OkHttpClient
import okhttp3.Request
import com.example.data.PlaylistRepository
import com.example.data.PlaylistDao
import com.example.data.PlaylistItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

class ExampleUnitTest {
  
  private val dummyDao = object : PlaylistDao {
    override fun getAllItems(): Flow<List<PlaylistItem>> = emptyFlow()
    override fun getItemsByCategory(category: String): Flow<List<PlaylistItem>> = emptyFlow()
    override fun getFavoriteItems(): Flow<List<PlaylistItem>> = emptyFlow()
    override fun getGroupsByCategory(category: String): Flow<List<String>> = emptyFlow()
    override fun getItemsByCategoryAndGroup(category: String, groupName: String): Flow<List<PlaylistItem>> = emptyFlow()
    override fun searchItems(query: String): Flow<List<PlaylistItem>> = emptyFlow()
    override fun searchItemsByCategory(category: String, query: String): Flow<List<PlaylistItem>> = emptyFlow()
    override fun searchFavoriteItems(query: String): Flow<List<PlaylistItem>> = emptyFlow()
    override suspend fun getMoviesAndSeriesDirect(): List<PlaylistItem> = emptyList()
    override suspend fun countItemsByCategory(category: String): Int = 0
    override suspend fun insertAll(items: List<PlaylistItem>) {}
    override suspend fun toggleFavorite(itemId: Int, isFavorite: Boolean) {}
    override suspend fun clearPlaylist() {}
    override suspend fun clearLegacyNonPluginLiveItems() {}
    override suspend fun countItems(): Int = 0
  }

  @Test
  fun testClassifyLiveGroup() {
    val repository = PlaylistRepository(dummyDao)

    // Test Sports
    assertEquals("القنوات الرياضية", repository.classifyLiveGroup("beIN SPORTS 1 HD", "Other"))
    assertEquals("القنوات الرياضية", repository.classifyLiveGroup("SSC Sports 5", "MyGroup"))
    assertEquals("القنوات الرياضية", repository.classifyLiveGroup("OnTime Sports 1", "Sports"))

    // Test News
    assertEquals("القنوات الإخبارية", repository.classifyLiveGroup("الجزيرة الإخبارية - بث مباشر", "Other"))
    assertEquals("القنوات الإخبارية", repository.classifyLiveGroup("Sky News Arabia", "News"))
    assertEquals("القنوات الإخبارية", repository.classifyLiveGroup("Al Arabiya HD", "Other"))

    // Test Islamic
    assertEquals("القنوات الإسلامية", repository.classifyLiveGroup("قناة القرآن الكريم", "Other"))
    assertEquals("القنوات الإسلامية", repository.classifyLiveGroup("مكة مباشر", "Islamic"))

    // Test Kids
    assertEquals("قنوات الأطفال", repository.classifyLiveGroup("Spacetoon HD", "Kids"))
    assertEquals("قنوات الأطفال", repository.classifyLiveGroup("طيور الجنة", "Other"))

    // Test Egyptian
    assertEquals("القنوات المصرية", repository.classifyLiveGroup("DMC HD", "Other"))
    assertEquals("القنوات المصرية", repository.classifyLiveGroup("CBC Drama", "Egypt"))
    assertEquals("القنوات المصرية", repository.classifyLiveGroup("MBC Masr", "Other"))

    // Test Algerian
    assertEquals("القنوات الجزائرية", repository.classifyLiveGroup("قناة الشروق الجزائرية", "Other"))
    assertEquals("القنوات الجزائرية", repository.classifyLiveGroup("Echorouk TV", "Algeria"))

    // Test Gulf
    assertEquals("قنوات الخليج العربي", repository.classifyLiveGroup("روتانا خليجية", "Other"))
    assertEquals("قنوات الخليج العربي", repository.classifyLiveGroup("دبي TV", "Other"))

    // Test Levant
    assertEquals("قنوات بلاد الشام والعراق", repository.classifyLiveGroup("رؤيا الأردنية", "Other"))
  }

  @Test
  fun testKoooraFetch() {
    val client = OkHttpClient()
    val request = Request.Builder()
        .url("https://www.kooora.com/default.aspx?rss=true")
        .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) UserAgent")
        .header("Referer", "https://www.kooora.com/")
        .build()
    try {
        client.newCall(request).execute().use { response ->
            println("Kooora RSS code: ${response.code}")
            val body = response.body?.string() ?: ""
            println("Kooora RSS length: ${body.length}")
            if (body.isNotEmpty()) {
                println(body.take(1500))
            }
        }
    } catch(e: Exception) {
        println("Error fetching kooora RSS: ${e.message}")
        e.printStackTrace()
    }
  }
}


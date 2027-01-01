package com.sixtyfourtv.cloudstream.runtime

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import com.fasterxml.jackson.databind.json.JsonMapper
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.CloudStreamApp
import com.lagradost.cloudstream3.HomePageList
import com.lagradost.cloudstream3.HomePageResponse
import com.lagradost.cloudstream3.LiveSearchResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.MovieLoadResponse
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.AudioFile
import com.lagradost.cloudstream3.plugins.BasePlugin
import com.lagradost.cloudstream3.utils.ExtractorApi
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.VPNStatus
import com.lagradost.cloudstream3.fixUrl
import com.lagradost.cloudstream3.json
import com.lagradost.cloudstream3.mapper
import com.lagradost.cloudstream3.mvvm.logError
import com.lagradost.cloudstream3.newHomePageResponse
import com.lagradost.cloudstream3.newLiveSearchResponse
import com.lagradost.cloudstream3.newLiveStreamLoadResponse
import com.lagradost.cloudstream3.newMovieLoadResponse
import com.lagradost.cloudstream3.utils.AppUtils
import com.lagradost.cloudstream3.utils.AppUtils.parseJson
import com.lagradost.cloudstream3.utils.AppUtils.toJson
import com.lagradost.cloudstream3.utils.DataStore
import com.lagradost.cloudstream3.utils.DataStore.getSharedPrefs
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.AtomicList
import com.lagradost.cloudstream3.utils.AtomicMutableList
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.INFER_TYPE
import com.lagradost.cloudstream3.utils.PREFERENCES_NAME
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.utils.newExtractorLink
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Modifier
import kotlin.coroutines.Continuation
import kotlin.jvm.functions.Function1
import kotlin.jvm.functions.Function2

/**
 * Verifies exact JVM/DEX ABI compatibility against official CloudStream v4.9.1
 * and every CloudStream method/field descriptor referenced statically by `Yacintv.cs3`.
 *
 * No `.cs3` or DEX code is loaded or executed here.
 */
class CloudStreamAbiCompatibilityTest {

    @Before
    fun setUp() {
        APIHolder.clearAllForTest()
        CloudStreamApp.clearContext()
    }

    @After
    fun tearDown() {
        APIHolder.clearAllForTest()
        CloudStreamApp.clearContext()
    }

    @Test
    fun verifyApiHolderAtomicListAbiAndRegistryLifecycle() {
        val holder = APIHolder::class.java
        assertEquals(AtomicMutableList::class.java, holder.getMethod("getAllProviders").returnType)
        assertEquals(AtomicList::class.java, holder.getMethod("getApis").returnType)

        val provider = object : MainAPI() {
            override var name = "ABI Registry Provider"
            override var mainUrl = "https://abi-registry.example.invalid"
            override var hasMainPage = false
        }
        provider.sourcePlugin = "abi-test-plugin"

        APIHolder.registerProvider(provider)
        assertTrue(APIHolder.allProviders.withLock { provider in APIHolder.allProviders })
        assertTrue(APIHolder.apis.withLock { provider in APIHolder.apis })
        assertEquals(provider, APIHolder.getApiFromNameNull(provider.name))
        assertEquals(provider, APIHolder.getApiFromUrlNull(provider.mainUrl + "/path"))

        APIHolder.unregisterByPlugin("abi-test-plugin")
        assertFalse(APIHolder.allProviders.withLock { provider in APIHolder.allProviders })
        assertFalse(APIHolder.apis.withLock { provider in APIHolder.apis })
    }

    @Test
    fun verifyExtractorAndBasePluginCompatibilityDescriptors() {
        val base = BasePlugin::class.java
        assertEquals(String::class.java, base.getMethod("getFilename").returnType)
        assertEquals(String::class.java, base.getMethod("get__filename").returnType)
        assertEquals(Void.TYPE, base.getMethod("set__filename", String::class.java).returnType)
        base.getMethod("registerMainAPI", MainAPI::class.java)
        base.getMethod("registerExtractorAPI", ExtractorApi::class.java)

        val extractor = ExtractorApi::class.java
        extractor.getMethod(
            "getUrl",
            String::class.java,
            String::class.java,
            Continuation::class.java
        )
        extractor.getMethod(
            "getUrl",
            String::class.java,
            String::class.java,
            Function1::class.java,
            Function1::class.java,
            Continuation::class.java
        )
        extractor.getMethod(
            "getSafeUrl",
            String::class.java,
            String::class.java,
            Function1::class.java,
            Function1::class.java,
            Continuation::class.java
        )
        extractor.getMethod("getExtractorUrl", String::class.java)

        val link = ExtractorLink::class.java
        link.getConstructor(
            String::class.java,
            String::class.java,
            String::class.java,
            String::class.java,
            Int::class.javaPrimitiveType,
            Map::class.java,
            String::class.java,
            ExtractorLinkType::class.java,
            List::class.java
        )
        assertEquals(List::class.java, link.getMethod("getAudioTracks").returnType)
        assertNotNull(AudioFile("https://audio.example.invalid/aac"))
    }

    @Test
    fun verifyExactYacintvCloudStreamMethodAndFieldDescriptors() {
        // 1. CloudStreamApp & Companion
        val csApp = Class.forName("com.lagradost.cloudstream3.CloudStreamApp")
        val companionField = csApp.getField("Companion")
        val companionClass = companionField.type
        assertEquals(Context::class.java, companionClass.getMethod("getContext").returnType)
        assertEquals(
            Void.TYPE,
            companionClass.getMethod("setKey", String::class.java, Any::class.java).returnType
        )

        // 2. HomePageList constructor(String, List, boolean, int, DefaultConstructorMarker)
        val defaultMarker = Class.forName("kotlin.jvm.internal.DefaultConstructorMarker")
        val hpl = Class.forName("com.lagradost.cloudstream3.HomePageList")
        hpl.getConstructor(
            String::class.java,
            List::class.java,
            Boolean::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
            defaultMarker
        )

        // 3. LiveSearchResponse & MovieLoadResponse mutable properties
        val lsr = Class.forName("com.lagradost.cloudstream3.LiveSearchResponse")
        assertEquals(Void.TYPE, lsr.getMethod("setPosterUrl", String::class.java).returnType)
        assertEquals(Void.TYPE, lsr.getMethod("setType", TvType::class.java).returnType)

        val mlr = Class.forName("com.lagradost.cloudstream3.MovieLoadResponse")
        assertEquals(Void.TYPE, mlr.getMethod("setPlot", String::class.java).returnType)
        assertEquals(Void.TYPE, mlr.getMethod("setPosterUrl", String::class.java).returnType)
        assertEquals(Void.TYPE, mlr.getMethod("setDataUrl", String::class.java).returnType)

        // 4. MainAPIKt top-level getters & builders ($default + suspend Continuation)
        val mainApiKt = Class.forName("com.lagradost.cloudstream3.MainAPIKt")
        assertEquals(Json::class.java, mainApiKt.getMethod("getJson").returnType)
        assertEquals(JsonMapper::class.java, mainApiKt.getMethod("getMapper").returnType)
        assertEquals(
            HomePageResponse::class.java,
            mainApiKt.getMethod(
                "newHomePageResponse\$default",
                List::class.java,
                Boolean::class.javaObjectType,
                Int::class.javaPrimitiveType,
                Any::class.java
            ).returnType
        )
        assertEquals(
            LiveSearchResponse::class.java,
            mainApiKt.getMethod(
                "newLiveSearchResponse\$default",
                MainAPI::class.java,
                String::class.java,
                String::class.java,
                TvType::class.java,
                Boolean::class.javaPrimitiveType,
                Function1::class.java,
                Int::class.javaPrimitiveType,
                Any::class.java
            ).returnType
        )
        assertEquals(
            Any::class.java,
            mainApiKt.getMethod(
                "newMovieLoadResponse",
                MainAPI::class.java,
                String::class.java,
                String::class.java,
                TvType::class.java,
                String::class.java,
                Function2::class.java,
                Continuation::class.java
            ).returnType
        )

        // 5. ArchComponentExtKt.logError(Throwable)
        val archExt = Class.forName("com.lagradost.cloudstream3.mvvm.ArchComponentExtKt")
        val logErr = archExt.getMethod("logError", Throwable::class.java)
        assertTrue(Modifier.isStatic(logErr.modifiers))
        assertEquals(Void.TYPE, logErr.returnType)

        // 6. Plugin & BasePlugin
        val plugin = Class.forName("com.lagradost.cloudstream3.plugins.Plugin")
        plugin.getConstructor()
        plugin.getMethod("load", Context::class.java)
        plugin.getMethod("registerMainAPI", MainAPI::class.java)
        plugin.getMethod("setOpenSettings", Function1::class.java)

        // 7. AppUtils.INSTANCE.toJson(Object)String
        val appUtils = Class.forName("com.lagradost.cloudstream3.utils.AppUtils")
        assertNotNull(appUtils.getField("INSTANCE").get(null))
        assertEquals(String::class.java, appUtils.getMethod("toJson", Any::class.java).returnType)

        // 8. DataStore.INSTANCE.getSharedPrefs(Context)SharedPreferences
        val dataStore = Class.forName("com.lagradost.cloudstream3.utils.DataStore")
        assertNotNull(dataStore.getField("INSTANCE").get(null))
        assertEquals(
            SharedPreferences::class.java,
            dataStore.getMethod("getSharedPrefs", Context::class.java).returnType
        )

        // 9. ExtractorApiKt.newExtractorLink$default
        val extractorApiKt = Class.forName("com.lagradost.cloudstream3.utils.ExtractorApiKt")
        assertEquals(
            Any::class.java,
            extractorApiKt.getMethod(
                "newExtractorLink\$default",
                String::class.java,
                String::class.java,
                String::class.java,
                ExtractorLinkType::class.java,
                Function2::class.java,
                Continuation::class.java,
                Int::class.javaPrimitiveType,
                Any::class.java
            ).returnType
        )

        // 10. ExtractorLink mutable setters & Qualities
        val extractorLink = Class.forName("com.lagradost.cloudstream3.utils.ExtractorLink")
        assertEquals(Void.TYPE, extractorLink.getMethod("setHeaders", Map::class.java).returnType)
        assertEquals(Void.TYPE, extractorLink.getMethod("setQuality", Int::class.javaPrimitiveType).returnType)
        assertEquals(Void.TYPE, extractorLink.getMethod("setReferer", String::class.java).returnType)

        val qualities = Class.forName("com.lagradost.cloudstream3.utils.Qualities")
        assertNotNull(qualities.getField("Unknown").get(null))
        assertEquals(Int::class.javaPrimitiveType, qualities.getMethod("getValue").returnType)

        // 11. TvType.Live enum field
        val tvType = Class.forName("com.lagradost.cloudstream3.TvType")
        assertEquals(TvType.Live, tvType.getField("Live").get(null))

        // 12. VPNStatus enum and MainAPI getter used by CloudStream CS3 providers.
        val vpnStatusClass = Class.forName("com.lagradost.cloudstream3.VPNStatus")
        assertEquals(
            listOf("None", "MightBeNeeded", "Torrent"),
            vpnStatusClass.enumConstants.map { (it as Enum<*>).name }
        )
        assertEquals(
            vpnStatusClass,
            MainAPI::class.java.getMethod("getVpnStatus").returnType
        )
        // MainAPI is abstract; verify the ABI through the getter signature and enum constants above.
    }

    @Test
    fun verifyDslBuildersDataModelsAndCompatibilityAdapter() = runTest {
        val provider = object : MainAPI() {
            override var name = "Dsl Live"
            override var mainUrl = "https://cdn.example.invalid"
            override var hasMainPage = true
            override var supportedTypes = setOf(TvType.Live)

            override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
                val item = newLiveSearchResponse(
                    name = "Sports HD",
                    url = "/ch/1",
                    type = TvType.Live
                ) {
                    posterUrl = "https://cdn.example.invalid/logo1.png"
                }
                return newHomePageResponse(listOf(HomePageList("Sports", listOf(item), isHorizontalImages = true)))
            }

            override suspend fun load(url: String): MovieLoadResponse {
                return newMovieLoadResponse(
                    name = "Sports HD",
                    url = url,
                    type = TvType.Live,
                    dataUrl = "stream-id-1"
                ) {
                    posterUrl = "https://cdn.example.invalid/logo1.png"
                    plot = "Live HD sports feed"
                }
            }

            override suspend fun loadLinks(
                data: String,
                isCasting: Boolean,
                subtitleCallback: (SubtitleFile) -> Unit,
                callback: (ExtractorLink) -> Unit
            ): Boolean {
                callback(
                    newExtractorLink(
                        source = name,
                        name = "Server 1080P",
                        url = "https://edge.example.invalid/$data/master.m3u8",
                        type = INFER_TYPE
                    ) {
                        referer = "https://player.example.invalid/"
                        quality = Qualities.P1080.value
                        headers = mapOf(
                            "User-Agent" to "CustomTV/1.0",
                            "Origin" to "https://player.example.invalid"
                        )
                    }
                )
                return true
            }
        }

        assertEquals("https://cdn.example.invalid/ch/1", provider.fixUrl("/ch/1"))
        val home = provider.getMainPage(1, MainPageRequest("Sports", "sports"))
        assertTrue(home.hasNext)
        val firstChannel = home.items.first().list.first()
        assertEquals("https://cdn.example.invalid/ch/1", firstChannel.url)
        assertEquals("https://cdn.example.invalid/logo1.png", firstChannel.posterUrl)

        // Mutate HomePageList.list (must be var matching v4.9.1)
        home.items.first().list = listOf(firstChannel)

        val movieLoad = provider.load(firstChannel.url)
        assertEquals("Live HD sports feed", movieLoad.plot)
        assertFalse(movieLoad.comingSoon)

        val liveLoad = provider.newLiveStreamLoadResponse("News", "https://cdn.example.invalid/n1", "")
        assertTrue(liveLoad.comingSoon)

        val links = mutableListOf<ExtractorLink>()
        assertTrue(provider.loadLinks(movieLoad.dataUrl, false, {}, { links.add(it) }))
        assertEquals(1, links.size)
        assertEquals(ExtractorLinkType.M3U8, links[0].type)
        assertTrue(links[0].isM3u8)
        assertEquals(Qualities.P1080.value, links[0].quality)

        val adapted = CloudStreamCompatibilityAdapter.adaptLoadResponse(movieLoad, "Sports", links)
        assertEquals("Sports HD", adapted.title)
        assertEquals("Sports", adapted.groupName)
        assertEquals("LIVE", adapted.category)
        assertEquals("https://cdn.example.invalid/logo1.png", adapted.logoUrl)
        assertEquals("1080p", adapted.qualityLabel)
        assertTrue(adapted.url.contains("Referer=https%3A%2F%2Fplayer.example.invalid%2F"))
        assertTrue(adapted.url.contains("User-Agent=CustomTV%2F1.0"))
        assertTrue(adapted.url.contains("Origin=https%3A%2F%2Fplayer.example.invalid"))
    }

    @Test
    fun verifyAppUtilsDataStoreCloudStreamAppAndArchComponentExt() {
        val prefs = InMemorySharedPreferences()
        val fakeContext = object : ContextWrapper(null) {
            override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences {
                assertEquals(PREFERENCES_NAME, name)
                return prefs
            }
        }
        CloudStreamApp.context = fakeContext

        // Real DataStore.getSharedPrefs + CloudStreamApp.setKey/getKey round-trip
        assertEquals(prefs, fakeContext.getSharedPrefs())
        CloudStreamApp.setKey("YACINE_SAVED_DOMAIN_URL", "https://api.example.invalid")
        assertEquals("https://api.example.invalid", CloudStreamApp.getKey<String>("YACINE_SAVED_DOMAIN_URL"))

        // Folder keys
        CloudStreamApp.setKey("yacine", "channel_count", 42)
        assertEquals(42, CloudStreamApp.getKey<Int>("yacine", "channel_count"))
        assertEquals(listOf("yacine/channel_count"), CloudStreamApp.getKeys("yacine"))
        assertEquals(1, CloudStreamApp.removeKeys("yacine"))
        assertNull(CloudStreamApp.getKey<Int>("yacine", "channel_count"))

        // AppUtils.toJson & parseJson using both Jackson mapper and kotlinx.serialization Json
        val payload = SampleConfig(host = "https://example.invalid", retries = 3)
        val encoded = with(AppUtils) { payload.toJson() }
        assertTrue(encoded.contains("example.invalid"))
        val decoded = parseJson<SampleConfig>(encoded)
        assertEquals(payload, decoded)
        assertNotNull(json)
        assertNotNull(mapper)

        // Strings returned as-is by AppUtils.toJson matching v4.9.1
        assertEquals("raw-text", with(AppUtils) { "raw-text".toJson() })

        // Verify ArchComponentExtKt.logError executes cleanly
        logError(IllegalStateException("Expected test diagnostic"))

        // APIHolder helpers
        assertTrue(APIHolder.unixTime > 0L)
        assertEquals("arabic", "Arabic".lowercase())
        with(APIHolder) {
            assertEquals("Bein", "bein".capitalize())
        }
    }

    data class SampleConfig(val host: String, val retries: Int)

    private class InMemorySharedPreferences : SharedPreferences {
        private val data = linkedMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = data.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? =
            (data[key] as? String) ?: defValue

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (data[key] as? MutableSet<String>) ?: defValues

        override fun getInt(key: String?, defValue: Int): Int = (data[key] as? Int) ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = (data[key] as? Long) ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = (data[key] as? Float) ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = (data[key] as? Boolean) ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = linkedMapOf<String, Any?>()
            private val removals = mutableSetOf<String>()
            private var clearAll = false

            override fun putString(key: String?, value: String?) = apply { if (key != null) pending[key] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = apply {
                if (key != null) pending[key] = values?.toMutableSet()
            }
            override fun putInt(key: String?, value: Int) = apply { if (key != null) pending[key] = value }
            override fun putLong(key: String?, value: Long) = apply { if (key != null) pending[key] = value }
            override fun putFloat(key: String?, value: Float) = apply { if (key != null) pending[key] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) pending[key] = value }
            override fun remove(key: String?) = apply { if (key != null) removals.add(key) }
            override fun clear() = apply { clearAll = true }

            override fun commit(): Boolean {
                apply()
                return true
            }

            override fun apply() {
                if (clearAll) data.clear()
                removals.forEach { data.remove(it) }
                pending.forEach { (k, v) ->
                    if (v == null) data.remove(k) else data[k] = v
                }
            }
        }

        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    }
}

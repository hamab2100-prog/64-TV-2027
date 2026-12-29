package com.lagradost.nicehttp

import com.lagradost.cloudstream3.mapper
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.reflect.KClass

/**
 * Generic NiceHttp v0.4.18 ABI-compatible HTTP client built directly on **OkHttp 4.10.0**.
 *
 * Avoids pulling `com.github.Blatzar:NiceHttp:0.4.18`, which transitively forces
 * `okhttp-jvm:5.3.2`, `kotlin-stdlib-jdk8:2.3.20`, and newer transitive dependencies
 * incompatible with 64 TV's pinned `OkHttp 4.10.0` and `Kotlin 2.2.10`.
 *
 * Executes real HTTP GET/POST/HEAD requests through OkHttp.
 */
interface ResponseParser {
    fun <T : Any> parse(text: String, kClass: KClass<T>): T
    fun <T : Any> parseSafe(text: String, kClass: KClass<T>): T?
    fun writeValueAsString(obj: Any): String
}

class DefaultJacksonResponseParser : ResponseParser {
    override fun <T : Any> parse(text: String, kClass: KClass<T>): T {
        return mapper.readValue(text, kClass.java)
    }

    override fun <T : Any> parseSafe(text: String, kClass: KClass<T>): T? {
        return runCatching { parse(text, kClass) }.getOrNull()
    }

    override fun writeValueAsString(obj: Any): String {
        return mapper.writeValueAsString(obj)
    }
}

class NiceResponse(
    val okhttpResponse: Response,
    val parser: ResponseParser = DefaultJacksonResponseParser()
) {
    val body: ResponseBody
        get() = okhttpResponse.body ?: "".toResponseBody("text/plain".toMediaType())

    val code: Int
        get() = okhttpResponse.code

    val isSuccessful: Boolean
        get() = okhttpResponse.isSuccessful

    val headers: Headers
        get() = okhttpResponse.headers

    val url: String
        get() = okhttpResponse.request.url.toString()

    val cookies: Map<String, String> by lazy {
        val map = linkedMapOf<String, String>()
        okhttpResponse.headers("Set-Cookie").forEach { raw ->
            val pair = raw.substringBefore(';').trim()
            val idx = pair.indexOf('=')
            if (idx > 0) {
                map[pair.substring(0, idx).trim()] = pair.substring(idx + 1).trim()
            }
        }
        map
    }

    val text: String by lazy {
        runCatching { body.string() }.getOrDefault("")
    }

    fun <T : Any> parsed(kClass: KClass<T>): T = parser.parse(text, kClass)
    fun <T : Any> parsedSafe(kClass: KClass<T>): T? = parser.parseSafe(text, kClass)
}

open class Requests(
    var baseClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build(),
    var defaultHeaders: Map<String, String> = mapOf(
        "User-Agent" to "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
    ),
    var defaultReferer: String? = null,
    var defaultData: Map<String, String> = emptyMap(),
    var defaultCookies: Map<String, String> = emptyMap(),
    var defaultCacheTime: Int = 0,
    var defaultCacheTimeUnit: TimeUnit = TimeUnit.MINUTES,
    var defaultTimeOut: Long = 15L,
    var responseParser: ResponseParser = DefaultJacksonResponseParser()
) {

    /** Matches NiceHttp 0.4.18 exact 16-parameter `get$default` descriptor (receiver + 12 args + mask + marker + Continuation). */
    suspend fun get(
        url: String,
        headers: Map<String, String> = mapOf(),
        referer: String? = null,
        params: Map<String, String> = mapOf(),
        cookies: Map<String, String> = mapOf(),
        allowRedirects: Boolean = true,
        cacheTime: Int = defaultCacheTime,
        cacheUnit: TimeUnit = defaultCacheTimeUnit,
        timeout: Long = defaultTimeOut,
        interceptor: Interceptor? = null,
        verify: Boolean = true,
        responseParser: ResponseParser? = this.responseParser
    ): NiceResponse {
        return custom(
            method = "GET",
            url = url,
            headers = headers,
            referer = referer,
            params = params,
            cookies = cookies,
            data = null,
            files = null,
            json = null,
            requestBody = null,
            allowRedirects = allowRedirects,
            timeout = timeout,
            interceptor = interceptor,
            responseParser = responseParser ?: this.responseParser
        )
    }

    /** Matches NiceHttp 0.4.18 exact 20-parameter `post$default` descriptor (receiver + 16 args + mask + marker + Continuation). */
    suspend fun post(
        url: String,
        headers: Map<String, String> = mapOf(),
        referer: String? = null,
        params: Map<String, String> = mapOf(),
        cookies: Map<String, String> = mapOf(),
        data: Map<String, String>? = defaultData,
        files: List<Any>? = null,
        json: Any? = null,
        requestBody: RequestBody? = null,
        allowRedirects: Boolean = true,
        cacheTime: Int = defaultCacheTime,
        cacheUnit: TimeUnit = defaultCacheTimeUnit,
        timeout: Long = defaultTimeOut,
        interceptor: Interceptor? = null,
        verify: Boolean = true,
        responseParser: ResponseParser? = this.responseParser
    ): NiceResponse {
        return custom(
            method = "POST",
            url = url,
            headers = headers,
            referer = referer,
            params = params,
            cookies = cookies,
            data = data,
            files = files,
            json = json,
            requestBody = requestBody,
            allowRedirects = allowRedirects,
            timeout = timeout,
            interceptor = interceptor,
            responseParser = responseParser ?: this.responseParser
        )
    }

    suspend fun head(
        url: String,
        headers: Map<String, String> = mapOf(),
        referer: String? = null,
        params: Map<String, String> = mapOf(),
        cookies: Map<String, String> = mapOf(),
        allowRedirects: Boolean = true,
        timeout: Long = defaultTimeOut,
        interceptor: Interceptor? = null
    ): NiceResponse {
        return custom(
            method = "HEAD",
            url = url,
            headers = headers,
            referer = referer,
            params = params,
            cookies = cookies,
            data = null,
            files = null,
            json = null,
            requestBody = null,
            allowRedirects = allowRedirects,
            timeout = timeout,
            interceptor = interceptor,
            responseParser = this.responseParser
        )
    }

    private suspend fun custom(
        method: String,
        url: String,
        headers: Map<String, String>,
        referer: String?,
        params: Map<String, String>,
        cookies: Map<String, String>,
        data: Map<String, String>?,
        files: List<Any>?,
        json: Any?,
        requestBody: RequestBody?,
        allowRedirects: Boolean,
        timeout: Long,
        interceptor: Interceptor?,
        responseParser: ResponseParser
    ): NiceResponse {
        val targetUrl = if (params.isNotEmpty()) {
            val builder = url.toHttpUrlOrNull()?.newBuilder()
                ?: throw IllegalArgumentException("Invalid URL: $url")
            params.forEach { (k, v) -> builder.addQueryParameter(k, v) }
            builder.build().toString()
        } else {
            url
        }

        val reqBuilder = Request.Builder().url(targetUrl)

        val mergedHeaders = linkedMapOf<String, String>()
        mergedHeaders.putAll(defaultHeaders)
        mergedHeaders.putAll(headers)
        val effectiveReferer = referer ?: defaultReferer
        if (!effectiveReferer.isNullOrBlank() && mergedHeaders.keys.none { it.equals("referer", true) }) {
            mergedHeaders["Referer"] = effectiveReferer
        }
        val mergedCookies = linkedMapOf<String, String>()
        mergedCookies.putAll(defaultCookies)
        mergedCookies.putAll(cookies)
        if (mergedCookies.isNotEmpty() && mergedHeaders.keys.none { it.equals("cookie", true) }) {
            mergedHeaders["Cookie"] = mergedCookies.entries.joinToString("; ") { "${it.key}=${it.value}" }
        }
        mergedHeaders.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) {
                reqBuilder.header(k, v)
            }
        }

        when (method.uppercase()) {
            "GET" -> reqBuilder.get()
            "HEAD" -> reqBuilder.head()
            "POST" -> {
                val body = when {
                    requestBody != null -> requestBody
                    json != null -> {
                        val rawJson = if (json is String) json else responseParser.writeValueAsString(json)
                        rawJson.toRequestBody("application/json; charset=utf-8".toMediaType())
                    }
                    !data.isNullOrEmpty() -> FormBody.Builder().apply {
                        data.forEach { (k, v) -> add(k, v) }
                    }.build()
                    else -> "".toRequestBody(null)
                }
                reqBuilder.post(body)
            }
            else -> throw UnsupportedOperationException("HTTP method $method not supported")
        }

        val effectiveClient = baseClient.newBuilder()
            .followRedirects(allowRedirects)
            .followSslRedirects(allowRedirects)
            .connectTimeout(timeout, TimeUnit.SECONDS)
            .readTimeout(timeout, TimeUnit.SECONDS)
            .apply {
                if (interceptor != null) addInterceptor(interceptor)
            }
            .build()

        val response = executeSuspending(effectiveClient.newCall(reqBuilder.build()))
        return NiceResponse(response, responseParser)
    }

    private suspend fun executeSuspending(call: Call): Response {
        return suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    if (cont.isActive) cont.resume(response) else response.close()
                }
            })
        }
    }
}

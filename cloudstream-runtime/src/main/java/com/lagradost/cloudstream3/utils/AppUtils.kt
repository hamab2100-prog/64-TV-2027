package com.lagradost.cloudstream3.utils

import com.fasterxml.jackson.module.kotlin.readValue
import com.lagradost.cloudstream3.json
import com.lagradost.cloudstream3.mapper
import com.lagradost.cloudstream3.mvvm.logError
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.InternalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.serializer
import kotlinx.serialization.serializerOrNull
import kotlin.reflect.KClass

/**
 * Aligned with official CloudStream v4.9.1:
 * library/src/commonMain/kotlin/com/lagradost/cloudstream3/utils/AppUtils.kt
 *
 * Extension `Any.toJson()` compiles in JVM/DEX bytecode to:
 * `com.lagradost.cloudstream3.utils.AppUtils.toJson(Ljava/lang/Object;)Ljava/lang/String;`
 * which matches the exact descriptor referenced by real `.cs3` plugins such as `Yacintv.cs3`.
 */
@OptIn(ExperimentalSerializationApi::class, InternalSerializationApi::class)
object AppUtils {

    /** Any object as a JSON string. Strings are returned as-is matching official v4.9.1. */
    fun Any.toJson(): String {
        if (this is String) return this
        return toJsonLiteral()
    }

    /** Encodes a value as JSON even when it is already a String. */
    fun Any.toJsonLiteral(): String {
        val serializer =
            this::class.serializerOrNull() ?: json.serializersModule.getContextual(this::class)
        return if (serializer != null) {
            try {
                @Suppress("UNCHECKED_CAST")
                json.encodeToString(serializer as KSerializer<Any>, this)
            } catch (e: SerializationException) {
                logError(e)
                mapper.writeValueAsString(this)
            }
        } else {
            mapper.writeValueAsString(this)
        }
    }

    fun <T : Any> parseJson(value: String, kClass: KClass<T>): T {
        val serializer = kClass.serializerOrNull() ?: json.serializersModule.getContextual(kClass)
        if (serializer != null) {
            try {
                return json.decodeFromString(serializer, value)
            } catch (e: SerializationException) {
                logError(e)
            }
        }
        return mapper.readValue(value, kClass.java)
    }

    inline fun <reified T : Any> parseJson(value: String): T {
        val serializer = runCatching { serializer<T>() }
            .recoverCatching { json.serializersModule.getContextual(T::class) }
            .getOrNull()
        if (serializer != null) {
            try {
                return json.decodeFromString(serializer, value)
            } catch (e: SerializationException) {
                logError(e)
            } catch (_: Throwable) {
                // Fall back to Jackson when a runtime serializer cannot be resolved.
            }
        }
        return mapper.readValue(value)
    }

    inline fun <reified T> tryParseJson(value: String?): T? {
        return try {
            if (value == null) return null
            val kClass = T::class
            @Suppress("UNCHECKED_CAST")
            parseJson(value, kClass as KClass<Any>) as T
        } catch (_: Exception) {
            null
        }
    }
}

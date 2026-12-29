package com.sixtyfourtv.cloudstream.runtime

import com.lagradost.cloudstream3.mapper
import java.io.File
import java.security.MessageDigest

/**
 * Contract for durable catalog metadata caching.
 * Ephemeral stream URLs, cookies, headers, and bearer tokens must never be stored here.
 */
interface PluginCacheStore {
    suspend fun read(pluginId: String, section: PluginSectionKey, expectedSha256: String? = null): PluginCacheEnvelope?
    suspend fun write(envelope: PluginCacheEnvelope)
    suspend fun clearPlugin(pluginId: String)
    suspend fun clearAll()
}

/**
 * Atomic JSON file-backed cache writing `.tmp` files then replacing via rename.
 */
class FilePluginCacheStore(
    private val cacheDir: File
) : PluginCacheStore {

    private val lock = Any()

    init {
        if (!cacheDir.exists()) {
            cacheDir.mkdirs()
        }
    }

    override suspend fun read(
        pluginId: String,
        section: PluginSectionKey,
        expectedSha256: String?
    ): PluginCacheEnvelope? = synchronized(lock) {
        val file = fileFor(pluginId, section)
        if (!file.exists()) return null
        return try {
            val raw = file.readText(Charsets.UTF_8)
            val envelope = mapper.readValue(raw, PluginCacheEnvelope::class.java)
            if (envelope.schemaVersion != PluginCacheEnvelope.CURRENT_SCHEMA_VERSION) {
                return null
            }
            if (!expectedSha256.isNullOrBlank() &&
                envelope.sha256.isNotBlank() &&
                !envelope.sha256.equals(expectedSha256, ignoreCase = true)
            ) {
                return null
            }
            envelope
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun write(envelope: PluginCacheEnvelope) = synchronized(lock) {
        if (!cacheDir.exists()) cacheDir.mkdirs()
        val target = fileFor(envelope.pluginId, envelope.section)
        val tmp = File(cacheDir, "${target.name}.tmp")
        val payload = mapper.writeValueAsString(envelope)
        tmp.writeText(payload, Charsets.UTF_8)
        if (target.exists() && !target.delete()) {
            // Best-effort overwrite fallback if rename over existing file fails on some FS
            target.writeText(payload, Charsets.UTF_8)
            tmp.delete()
            return
        }
        if (!tmp.renameTo(target)) {
            target.writeText(payload, Charsets.UTF_8)
            tmp.delete()
        }
    }

    override suspend fun clearPlugin(pluginId: String) = synchronized(lock) {
        PluginSectionKey.entries.forEach { section ->
            val file = fileFor(pluginId, section)
            if (file.exists()) file.delete()
        }
    }

    override suspend fun clearAll(): Unit = synchronized(lock) {
        cacheDir.listFiles()?.forEach { it.delete() }
    }

    private fun fileFor(pluginId: String, section: PluginSectionKey): File {
        val key = safeHash(pluginId)
        return File(cacheDir, "p_${key}_${section.wireValue.lowercase()}.json")
    }

    private fun safeHash(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }
}

/**
 * In-memory cache store useful for lightweight unit tests.
 */
class InMemoryPluginCacheStore : PluginCacheStore {
    private val map = linkedMapOf<Pair<String, PluginSectionKey>, PluginCacheEnvelope>()

    override suspend fun read(
        pluginId: String,
        section: PluginSectionKey,
        expectedSha256: String?
    ): PluginCacheEnvelope? = synchronized(map) {
        val envelope = map[pluginId to section] ?: return null
        if (!expectedSha256.isNullOrBlank() &&
            envelope.sha256.isNotBlank() &&
            !envelope.sha256.equals(expectedSha256, ignoreCase = true)
        ) {
            return null
        }
        envelope
    }

    override suspend fun write(envelope: PluginCacheEnvelope) = synchronized(map) {
        map[envelope.pluginId to envelope.section] = envelope
    }

    override suspend fun clearPlugin(pluginId: String) = synchronized(map) {
        PluginSectionKey.entries.forEach { map.remove(pluginId to it) }
    }

    override suspend fun clearAll() = synchronized(map) {
        map.clear()
    }
}

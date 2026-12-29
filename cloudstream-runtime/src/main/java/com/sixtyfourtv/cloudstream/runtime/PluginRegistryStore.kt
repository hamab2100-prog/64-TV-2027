package com.sixtyfourtv.cloudstream.runtime

import com.lagradost.cloudstream3.mapper
import java.io.File

/**
 * Persists registered CS3 plugins, repository URLs, enabled/disabled states, and
 * explicit SHA-256 trust approvals atomically on local app storage.
 * Does NOT touch Room database schema.
 */
class PluginRegistryStore(
    private val registryFile: File,
    private val onError: (String) -> Unit = {}
) {
    private val lock = Any()

    fun load(): PluginRegistrySnapshot = synchronized(lock) {
        if (!registryFile.exists()) return PluginRegistrySnapshot()
        return try {
            val raw = registryFile.readText(Charsets.UTF_8).removePrefix("\uFEFF")
            mapper.readValue(raw, PluginRegistrySnapshot::class.java)
        } catch (e: Exception) {
            onError("Failed to read plugin registry: ${PluginLogSanitizer.redact(e.message ?: e::class.java.simpleName)}")
            PluginRegistrySnapshot()
        }
    }

    fun save(snapshot: PluginRegistrySnapshot) = synchronized(lock) {
        registryFile.parentFile?.let { if (!it.exists()) it.mkdirs() }
        val tmp = File(registryFile.parentFile ?: File("."), "${registryFile.name}.tmp")
        val payload = mapper.writeValueAsString(snapshot)
        tmp.writeText(payload, Charsets.UTF_8)
        if (registryFile.exists() && !registryFile.delete()) {
            registryFile.writeText(payload, Charsets.UTF_8)
            tmp.delete()
            return
        }
        if (!tmp.renameTo(registryFile)) {
            registryFile.writeText(payload, Charsets.UTF_8)
            tmp.delete()
        }
    }

    fun upsertPlugin(record: RegisteredPluginRecord): PluginRegistrySnapshot = synchronized(lock) {
        val current = load()
        val updated = current.plugins.toMutableList()
        val idx = updated.indexOfFirst { it.pluginId == record.pluginId }
        if (idx >= 0) updated[idx] = record else updated.add(record)
        val next = current.copy(plugins = updated)
        save(next)
        next
    }

    fun removePlugin(pluginId: String): PluginRegistrySnapshot = synchronized(lock) {
        val current = load()
        val next = current.copy(plugins = current.plugins.filterNot { it.pluginId == pluginId })
        save(next)
        next
    }

    fun upsertRepository(repo: PluginRepositoryRecord): PluginRegistrySnapshot = synchronized(lock) {
        val current = load()
        val updated = current.repositories.toMutableList()
        val idx = updated.indexOfFirst { it.repoUrl.equals(repo.repoUrl, ignoreCase = true) }
        if (idx >= 0) updated[idx] = repo else updated.add(repo)
        val next = current.copy(repositories = updated)
        save(next)
        next
    }

    fun removeRepository(repoUrl: String, removeLinkedPlugins: Boolean): PluginRegistrySnapshot = synchronized(lock) {
        val current = load()
        val nextRepos = current.repositories.filterNot { it.repoUrl.equals(repoUrl, ignoreCase = true) }
        val nextPlugins = if (removeLinkedPlugins) {
            current.plugins.filterNot { it.repoUrl.equals(repoUrl, ignoreCase = true) }
        } else {
            current.plugins
        }
        val next = current.copy(repositories = nextRepos, plugins = nextPlugins)
        save(next)
        next
    }
}

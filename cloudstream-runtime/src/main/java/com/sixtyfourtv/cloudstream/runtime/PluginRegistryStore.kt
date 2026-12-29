package com.sixtyfourtv.cloudstream.runtime

import com.lagradost.cloudstream3.mapper
import java.io.File
import java.io.FileOutputStream

/**
 * Persists registered CS3 plugins, repository URLs, enabled/disabled states, and
 * explicit SHA-256 trust approvals on local app storage.
 * The primary registry is replaced atomically and the previous valid version is retained
 * as a recovery backup so a partial write cannot silently erase plugin trust state.
 */
class PluginRegistryStore(
    private val registryFile: File,
    private val onError: (String) -> Unit = {}
) {
    private val lock = Any()
    private val backupFile: File
        get() = File(registryFile.parentFile ?: File("."), "${registryFile.name}.bak")

    fun load(): PluginRegistrySnapshot = synchronized(lock) {
        if (!registryFile.exists()) {
            val recovered = readSnapshot(backupFile)
            if (recovered != null) {
                runCatching { backupFile.copyTo(registryFile, overwrite = true) }
                return recovered
            }
            return PluginRegistrySnapshot()
        }

        val primary = readSnapshot(registryFile)
        if (primary != null) return primary

        onError("Plugin registry is corrupt; attempting recovery from backup")
        val backup = readSnapshot(backupFile)
        if (backup != null) {
            runCatching { backupFile.copyTo(registryFile, overwrite = true) }
            return backup
        }

        val quarantine = File(
            registryFile.parentFile ?: File("."),
            "${registryFile.name}.corrupt.${System.currentTimeMillis()}"
        )
        runCatching { registryFile.renameTo(quarantine) }
        onError("Plugin registry and recovery backup are unreadable; corrupt file was quarantined")
        PluginRegistrySnapshot()
    }

    fun save(snapshot: PluginRegistrySnapshot) = synchronized(lock) {
        registryFile.parentFile?.let { if (!it.exists()) it.mkdirs() }
        val tmp = File(registryFile.parentFile ?: File("."), "${registryFile.name}.tmp")
        val payload = mapper.writeValueAsBytes(snapshot)

        FileOutputStream(tmp).use { output ->
            output.write(payload)
            output.fd.sync()
        }

        if (registryFile.exists()) {
            if (backupFile.exists() && !backupFile.delete()) {
                tmp.delete()
                error("Unable to replace plugin registry backup")
            }
            if (!registryFile.renameTo(backupFile)) {
                runCatching { registryFile.copyTo(backupFile, overwrite = true) }
                    .getOrElse {
                        tmp.delete()
                        throw IllegalStateException("Unable to preserve previous plugin registry", it)
                    }
                if (!registryFile.delete()) {
                    tmp.delete()
                    error("Unable to move previous plugin registry")
                }
            }
        }

        if (!tmp.renameTo(registryFile)) {
            if (backupFile.exists()) {
                runCatching { backupFile.copyTo(registryFile, overwrite = true) }
            }
            tmp.delete()
            error("Unable to atomically replace plugin registry")
        }
    }

    private fun readSnapshot(file: File): PluginRegistrySnapshot? {
        if (!file.isFile) return null
        return try {
            val raw = file.readText(Charsets.UTF_8).removePrefix("﻿")
            mapper.readValue(raw, PluginRegistrySnapshot::class.java)
        } catch (e: Exception) {
            onError("Failed to read plugin registry: ${PluginLogSanitizer.redact(e.message ?: e::class.java.simpleName)}")
            null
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

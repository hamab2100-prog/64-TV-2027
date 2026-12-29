package com.sixtyfourtv.cloudstream.runtime

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI

/**
 * Parses either a direct `.cs3` plugin URL or a JSON repository/catalog document
 * (supporting bare JSON arrays, `{"plugins": [...]}`, `{"addons": [...]}`, or
 * nested `pluginLists` metadata).
 */
object PluginRepositoryParser {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val githubBlobRegex = Regex(
        "^https?://github\\.com/([^/]+)/([^/]+)/blob/(.+)$",
        RegexOption.IGNORE_CASE
    )

    fun normalizeUrl(raw: String): String {
        val cleaned = raw.removePrefix("\uFEFF").trim().replace(" ", "%20")
        val blobMatch = githubBlobRegex.matchEntire(cleaned)
        return if (blobMatch != null) {
            val owner = blobMatch.groupValues[1]
            val repo = blobMatch.groupValues[2]
            val rest = blobMatch.groupValues[3]
            "https://raw.githubusercontent.com/$owner/$repo/$rest"
        } else {
            cleaned
        }
    }

    fun isValidHttpUrl(raw: String): Boolean {
        val trimmed = normalizeUrl(raw)
        if (trimmed.isEmpty()) return false
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase().orEmpty()
            (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    fun isDirectCs3Url(rawUrl: String): Boolean {
        val trimmed = normalizeUrl(rawUrl)
        if (!isValidHttpUrl(trimmed)) return false
        return try {
            val path = URI(trimmed).path.orEmpty().lowercase()
            path.endsWith(".cs3")
        } catch (_: Exception) {
            trimmed.substringBefore('?').substringBefore('#').lowercase().endsWith(".cs3")
        }
    }

    fun inferPluginNameFromUrl(url: String): String {
        val path = try {
            URI(normalizeUrl(url)).path.orEmpty()
        } catch (_: Exception) {
            url.substringBefore('?').substringBefore('#')
        }
        val fileName = path.substringAfterLast('/').removeSuffix(".cs3").removeSuffix(".CS3").replace("%20", " ").trim()
        return fileName.ifBlank { "CS3 Plugin" }
    }

    fun parseBody(sourceUrl: String, rawBody: String): ParsedRepositoryResult {
        val normalizedSourceUrl = normalizeUrl(sourceUrl)
        if (!isValidHttpUrl(normalizedSourceUrl)) {
            return ParsedRepositoryResult.Invalid("Invalid URL. Must start with http:// or https://")
        }
        val trimmed = rawBody.removePrefix("\uFEFF").trim()
        if (trimmed.isEmpty()) {
            return ParsedRepositoryResult.Invalid("Empty response body from repository URL")
        }
        val lowerStart = trimmed.take(64).lowercase()
        if (lowerStart.startsWith("<!doctype") || lowerStart.startsWith("<html")) {
            return ParsedRepositoryResult.Invalid("الرابط أعاد صفحة ويب HTML بدلاً من ملف JSON أو CS3 — استخدم رابط raw مباشر")
        }

        val root = try {
            json.parseToJsonElement(trimmed)
        } catch (e: Exception) {
            return ParsedRepositoryResult.Invalid("Invalid JSON format: ${PluginLogSanitizer.redact(e.message ?: "parse error")}")
        }

        var repoTitle = ""
        var repoDescription = ""
        val itemsArray: JsonArray = when (root) {
            is JsonArray -> root
            is JsonObject -> {
                repoTitle = root.str("name", "title")
                repoDescription = root.str("description", "desc")
                when {
                    root["plugins"] is JsonArray -> root["plugins"]!!.jsonArray
                    root["addons"] is JsonArray -> root["addons"]!!.jsonArray
                    root["items"] is JsonArray -> root["items"]!!.jsonArray
                    root["data"] is JsonArray -> root["data"]!!.jsonArray
                    root["pluginLists"] is JsonArray -> {
                        val listUrls = root.stringList("pluginLists")
                            .map { resolveUrl(normalizedSourceUrl, it) }
                            .filter { isValidHttpUrl(it) }
                            .distinct()
                        return if (listUrls.isNotEmpty()) {
                            ParsedRepositoryResult.PluginLists(
                                title = repoTitle.ifBlank { inferPluginNameFromUrl(normalizedSourceUrl) },
                                description = repoDescription,
                                listUrls = listUrls
                            )
                        } else {
                            ParsedRepositoryResult.Invalid("repo.json contains pluginLists but no valid HTTP/HTTPS URLs")
                        }
                    }
                    else -> {
                        val single = parseSinglePlugin(root, normalizedSourceUrl)
                        return if (single != null) {
                            ParsedRepositoryResult.Catalog(
                                title = repoTitle.ifBlank { single.displayName },
                                description = repoDescription,
                                plugins = listOf(single)
                            )
                        } else {
                            ParsedRepositoryResult.Invalid("JSON does not contain a plugins/addons/pluginLists array")
                        }
                    }
                }
            }
            else -> return ParsedRepositoryResult.Invalid("Unsupported JSON root type")
        }

        val discovered = mutableListOf<DiscoveredRepositoryPlugin>()
        val seenUrls = hashSetOf<String>()
        for (element in itemsArray) {
            if (element !is JsonObject) continue
            val parsed = parseSinglePlugin(element, normalizedSourceUrl) ?: continue
            val canonicalKey = normalizeUrl(parsed.url).lowercase()
            if (seenUrls.add(canonicalKey)) {
                discovered.add(parsed)
            }
        }

        if (discovered.isEmpty()) {
            return ParsedRepositoryResult.Invalid("No valid CS3 plugin entries found in repository JSON")
        }

        return ParsedRepositoryResult.Catalog(
            title = repoTitle.ifBlank { inferPluginNameFromUrl(normalizedSourceUrl) },
            description = repoDescription,
            plugins = discovered
        )
    }

    private fun parseSinglePlugin(obj: JsonObject, baseUrl: String): DiscoveredRepositoryPlugin? {
        val rawUrl = obj.str("url", "source_url", "downloadUrl", "cs3Url")
        val resolvedUrl = resolveUrl(baseUrl, rawUrl)
        if (!isValidHttpUrl(resolvedUrl)) return null

        val internalName = obj.str("internalName", "internal_name", "slug", "id")
            .ifBlank { obj.str("name", "title") }
            .ifBlank { inferPluginNameFromUrl(resolvedUrl) }

        val displayName = obj.str("name", "displayName", "title", "group_title")
            .ifBlank { internalName }

        val description = obj.str("description", "desc")
        val version = obj.int("version", "apiVersion") ?: 1
        val status = obj.int("status") ?: 1
        val iconUrl = obj.str("iconUrl", "icon_url", "icon")
            .replace("%size%", "128")
        val tvTypes = obj.stringList("tvTypes", "tv_types", "types")
        val authors = obj.stringList("authors", "author")

        return DiscoveredRepositoryPlugin(
            internalName = internalName.trim(),
            displayName = displayName.trim(),
            description = description.trim(),
            url = normalizeUrl(resolvedUrl),
            version = version,
            iconUrl = iconUrl.trim(),
            tvTypes = tvTypes,
            authors = authors,
            status = status
        )
    }

    private fun resolveUrl(baseUrl: String, candidate: String): String {
        val clean = normalizeUrl(candidate)
        if (clean.isEmpty()) return ""
        if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) return clean
        return try {
            URI(normalizeUrl(baseUrl)).resolve(clean).toString()
        } catch (_: Exception) {
            clean
        }
    }

    private fun JsonObject.str(vararg keys: String): String {
        for (key in keys) {
            val value = this[key]
            if (value is JsonPrimitive) {
                val content = value.contentOrNull?.trim().orEmpty()
                if (content.isNotEmpty() && !content.equals("null", true)) return content
            }
        }
        return ""
    }

    private fun JsonObject.int(vararg keys: String): Int? {
        for (key in keys) {
            val value = this[key]
            if (value is JsonPrimitive) {
                value.intOrNull?.let { return it }
                value.contentOrNull?.trim()?.toIntOrNull()?.let { return it }
            }
        }
        return null
    }

    private fun JsonObject.stringList(vararg keys: String): List<String> {
        for (key in keys) {
            val elem: JsonElement = this[key] ?: continue
            when (elem) {
                is JsonArray -> {
                    val out = elem.mapNotNull { runCatching { it.jsonPrimitive.contentOrNull?.trim() }.getOrNull() }
                        .filter { it.isNotEmpty() && !it.equals("null", true) }
                    if (out.isNotEmpty()) return out
                }
                is JsonPrimitive -> {
                    val text = elem.contentOrNull?.trim().orEmpty()
                    if (text.isNotEmpty()) return listOf(text)
                }
                else -> Unit
            }
        }
        return emptyList()
    }
}

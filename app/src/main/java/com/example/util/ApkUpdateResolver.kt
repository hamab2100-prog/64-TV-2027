package com.example.util

import android.net.Uri
import android.util.Base64
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.util.regex.Pattern

object ApkUpdateResolver {

    const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    private val MEDIAFIRE_DOWNLOAD_PATTERNS = listOf(
        Pattern.compile("""href=["'](https?://download\d*\.mediafire\.com/[^"']+)["']""", Pattern.CASE_INSENSITIVE),
        Pattern.compile("""aria-label=["']Download file["'][^>]*href=["'](https?://[^"']+)["']""", Pattern.CASE_INSENSITIVE),
        Pattern.compile("""id=["']downloadButton["'][^>]*href=["'](https?://[^"']+)["']""", Pattern.CASE_INSENSITIVE),
        Pattern.compile("""href=["'](https?://[^"']+)["'][^>]*id=["']downloadButton["']""", Pattern.CASE_INSENSITIVE)
    )

    private val MEDIAFIRE_SCRAMBLED_PATTERN = Pattern.compile(
        """data-scrambled-url=["']([A-Za-z0-9+/=]+)["']""",
        Pattern.CASE_INSENSITIVE
    )

    private val GENERIC_APK_LINK_PATTERN = Pattern.compile(
        """href=["'](https?://[^"']*\.apk(?:\?[^"']*)?)["']""",
        Pattern.CASE_INSENSITIVE
    )

    private val META_REFRESH_PATTERN = Pattern.compile(
        """http-equiv=["']refresh["'][^>]*url=([^"'\s>]+)""",
        Pattern.CASE_INSENSITIVE
    )

    private val DRIVE_CONFIRM_PATTERN = Pattern.compile(
        """href=["'](/uc\?export=download[^"']+)["']|action=["'](https://drive\.usercontent\.google\.com/download)["']""",
        Pattern.CASE_INSENSITIVE
    )

    /**
     * Resolves share-page links (MediaFire, Google Drive, Dropbox, or HTML download pages)
     * into a direct binary APK download URL. Returns the original URL if already direct.
     */
    fun resolveDirectApkUrl(client: OkHttpClient, rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return trimmed

        val lower = trimmed.lowercase()

        // 1. Dropbox direct link conversion
        if (lower.contains("dropbox.com")) {
            return convertDropboxUrl(trimmed)
        }

        // 2. Google Drive direct download conversion
        if (lower.contains("drive.google.com") || lower.contains("docs.google.com")) {
            extractGoogleDriveId(trimmed)?.let { id ->
                return "https://drive.usercontent.google.com/download?id=$id&export=download&confirm=t"
            }
        }

        // 3. MediaFire share page -> extract actual downloadXXXX.mediafire.com binary URL
        if (lower.contains("mediafire.com") && !lower.contains("download")) {
            resolveMediaFireDirectUrl(client, trimmed)?.let { return it }
        }

        // 4. GitHub blob page -> raw download
        if (lower.contains("github.com") && lower.contains("/blob/")) {
            return trimmed.replace("/blob/", "/raw/")
        }

        return trimmed
    }

    /**
     * Extracts a direct download URL from HTML content when a host returns a landing page
     * instead of the APK binary itself.
     */
    fun extractDirectUrlFromHtml(html: String, sourceUrl: String): String? {
        if (html.isBlank()) return null
        val lowerSource = sourceUrl.lowercase()

        if (lowerSource.contains("mediafire.com")) {
            extractMediaFireFromHtml(html)?.let { return it }
        }

        if (lowerSource.contains("drive.google.com") || lowerSource.contains("drive.usercontent.google.com")) {
            extractGoogleDriveId(sourceUrl)?.let { id ->
                val confirmMatcher = DRIVE_CONFIRM_PATTERN.matcher(html)
                if (confirmMatcher.find()) {
                    val rel = confirmMatcher.group(1)
                    if (!rel.isNullOrBlank()) {
                        return "https://drive.google.com${rel.replace("&amp;", "&")}"
                    }
                    return "https://drive.usercontent.google.com/download?id=$id&export=download&confirm=t"
                }
            }
        }

        val apkMatcher = GENERIC_APK_LINK_PATTERN.matcher(html)
        if (apkMatcher.find()) {
            val found = apkMatcher.group(1)?.replace("&amp;", "&")
            if (!found.isNullOrBlank()) return found
        }

        val metaMatcher = META_REFRESH_PATTERN.matcher(html)
        if (metaMatcher.find()) {
            val found = metaMatcher.group(1)?.replace("&amp;", "&")?.trim('"', '\'')
            if (!found.isNullOrBlank() && found.startsWith("http")) return found
        }

        return null
    }

    /**
     * Checks ZIP/APK magic bytes ('PK' = 0x50 0x4B) to ensure the downloaded file
     * is a genuine APK archive and not an HTML error/landing page.
     */
    fun isValidApkArchive(file: File): Boolean {
        if (!file.exists() || file.length() < 4) return false
        return try {
            FileInputStream(file).use { fis ->
                val header = ByteArray(2)
                val read = fis.read(header)
                read == 2 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun resolveMediaFireDirectUrl(client: OkHttpClient, pageUrl: String): String? {
        return try {
            val request = Request.Builder()
                .url(pageUrl)
                .header("User-Agent", BROWSER_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                if (!contentType.contains("text/html")) {
                    // Server already redirected straight to the binary APK
                    return response.request.url.toString()
                }
                val html = response.body?.string().orEmpty()
                extractMediaFireFromHtml(html)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractMediaFireFromHtml(html: String): String? {
        for (pattern in MEDIAFIRE_DOWNLOAD_PATTERNS) {
            val matcher = pattern.matcher(html)
            if (matcher.find()) {
                val url = matcher.group(1)?.replace("&amp;", "&")
                if (!url.isNullOrBlank() && url.startsWith("http")) {
                    return url
                }
            }
        }
        val scrambled = MEDIAFIRE_SCRAMBLED_PATTERN.matcher(html)
        if (scrambled.find()) {
            val b64 = scrambled.group(1)
            if (!b64.isNullOrBlank()) {
                return try {
                    val decoded = String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8).trim()
                    if (decoded.startsWith("http")) decoded else null
                } catch (_: Exception) {
                    null
                }
            }
        }
        return null
    }

    private fun convertDropboxUrl(url: String): String {
        return try {
            val uri = Uri.parse(url)
            val builder = uri.buildUpon().clearQuery()
            var hasDl = false
            for (param in uri.queryParameterNames) {
                if (param == "dl") {
                    builder.appendQueryParameter("dl", "1")
                    hasDl = true
                } else {
                    builder.appendQueryParameter(param, uri.getQueryParameter(param))
                }
            }
            if (!hasDl) builder.appendQueryParameter("dl", "1")
            builder.build().toString()
        } catch (_: Exception) {
            if (url.contains("dl=0")) url.replace("dl=0", "dl=1") else url
        }
    }

    private fun extractGoogleDriveId(url: String): String? {
        val fileMatcher = Pattern.compile("""/file/d/([a-zA-Z0-9_-]+)""").matcher(url)
        if (fileMatcher.find()) return fileMatcher.group(1)
        val idMatcher = Pattern.compile("""[?&]id=([a-zA-Z0-9_-]+)""").matcher(url)
        if (idMatcher.find()) return idMatcher.group(1)
        return null
    }
}

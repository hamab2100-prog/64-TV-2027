package com.sixtyfourtv.cloudstream.runtime

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import com.lagradost.cloudstream3.plugins.BasePlugin
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.jar.JarInputStream
import java.util.zip.ZipInputStream

/**
 * Static .cs3 ZIP inspection. It validates the archive, manifest and DEX header
 * without loading or executing plugin bytecode.
 *
 * A signature is reported only when the JAR signature is cryptographically verified
 * for both manifest.json and classes.dex. Merely adding signature block files under META-INF
 * does not make an archive trusted.
 */
data class Cs3InspectionResult(
    val isValidArchive: Boolean,
    val sizeBytes: Long,
    val sha256: String,
    val entries: List<String>,
    val manifest: BasePlugin.Manifest?,
    val hasValidDex: Boolean,
    val dexMagic: String?,
    val dexSizeBytes: Long,
    val hasSignature: Boolean,
    val signatureEntries: List<String>,
    val error: String? = null
)

object Cs3StaticInspector {
    private const val MAX_ARCHIVE_BYTES = 20L * 1024L * 1024L
    private const val MAX_ENTRY_BYTES = 16L * 1024L * 1024L
    private const val MAX_MANIFEST_BYTES = 128 * 1024
    private const val MAX_TOTAL_UNCOMPRESSED_BYTES = 32L * 1024L * 1024L
    private const val MAX_ENTRY_COUNT = 256

    private val SUPPORTED_DEX_VERSIONS = setOf("035", "037", "038", "039", "040")
    private val objectMapper = ObjectMapper()
        .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)

    fun inspectBytes(bytes: ByteArray): Cs3InspectionResult {
        val sha256 = computeSha256(bytes)
        if (bytes.isEmpty()) {
            return invalidResult(bytes.size.toLong(), sha256, "Empty .cs3 payload")
        }
        if (bytes.size.toLong() > MAX_ARCHIVE_BYTES) {
            return invalidResult(bytes.size.toLong(), sha256, "Archive exceeds max allowed size")
        }

        val entryNames = mutableListOf<String>()
        val seenNames = mutableSetOf<String>()
        val signatureEntries = mutableListOf<String>()
        var manifestBytes: ByteArray? = null
        var dexHeader: ByteArray? = null
        var dexSize = 0L
        var totalUncompressed = 0L

        return try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (entryNames.size >= MAX_ENTRY_COUNT) {
                        return invalidResult(bytes.size.toLong(), sha256, "Too many entries in archive")
                    }

                    val name = entry.name
                    val normalizedName = normalizeEntryName(name)
                        ?: return invalidResult(bytes.size.toLong(), sha256, "Unsafe zip entry path")
                    val duplicateKey = normalizedName.lowercase(Locale.ROOT)
                    if (!seenNames.add(duplicateKey)) {
                        return invalidResult(bytes.size.toLong(), sha256, "Duplicate zip entry: $normalizedName")
                    }
                    entryNames.add(name)

                    if (!entry.isDirectory) {
                        val entrySize = when {
                            normalizedName == "manifest.json" -> {
                                val data = readBounded(zis, MAX_MANIFEST_BYTES)
                                manifestBytes = data
                                data.size.toLong()
                            }
                            normalizedName == "classes.dex" -> {
                                val (header, count) = readHeaderAndCount(zis, 8, MAX_ENTRY_BYTES)
                                dexHeader = header
                                dexSize = count
                                count
                            }
                            else -> {
                                if (isSignatureFile(normalizedName)) {
                                    signatureEntries.add(normalizedName)
                                }
                                readDiscardBounded(zis, MAX_ENTRY_BYTES)
                            }
                        }
                        totalUncompressed += entrySize
                        if (totalUncompressed > MAX_TOTAL_UNCOMPRESSED_BYTES) {
                            return invalidResult(bytes.size.toLong(), sha256, "Archive expands beyond the safe total size limit")
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            if (entryNames.isEmpty()) {
                return invalidResult(bytes.size.toLong(), sha256, "Not a valid ZIP/.cs3 archive (no entries found)")
            }

            val parsedManifest = manifestBytes?.let { raw ->
                val cleanText = raw.toString(Charsets.UTF_8).removePrefix("\uFEFF").trim()
                objectMapper.readValue(cleanText, BasePlugin.Manifest::class.java)
            }
            val dexMagic = dexHeader?.let { formatDexMagic(it) }
            val hasValidDex = dexHeader?.let { isValidDexHeader(it) } ?: false
            val verifiedSignature = if (signatureEntries.isNotEmpty()) verifyJarSignature(bytes) else false

            Cs3InspectionResult(
                isValidArchive = true,
                sizeBytes = bytes.size.toLong(),
                sha256 = sha256,
                entries = entryNames,
                manifest = parsedManifest,
                hasValidDex = hasValidDex,
                dexMagic = dexMagic,
                dexSizeBytes = dexSize,
                hasSignature = verifiedSignature,
                signatureEntries = signatureEntries
            )
        } catch (e: Exception) {
            invalidResult(bytes.size.toLong(), sha256, e.message ?: e::class.java.simpleName)
        }
    }

    fun computeSha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun normalizeEntryName(raw: String): String? {
        if (raw.isBlank() || raw.contains('\u0000')) return null
        val slashed = raw.replace('\\', '/')
        if (slashed.startsWith('/') || Regex("^[A-Za-z]:").containsMatchIn(slashed)) return null
        val normalized = slashed.removePrefix("./")
        if (normalized.split('/').any { it == ".." }) return null
        return normalized
    }

    private fun isSignatureFile(name: String): Boolean {
        val upper = name.uppercase(Locale.ROOT)
        return upper.startsWith("META-INF/") &&
            (upper.endsWith(".RSA") || upper.endsWith(".DSA") || upper.endsWith(".EC") || upper.endsWith(".SF"))
    }

    private fun isValidDexHeader(header: ByteArray): Boolean {
        if (header.size < 8) return false
        val prefix = header[0] == 'd'.code.toByte() &&
            header[1] == 'e'.code.toByte() &&
            header[2] == 'x'.code.toByte() &&
            header[3] == '\n'.code.toByte() &&
            header[7] == 0.toByte()
        if (!prefix) return false
        val version = String(header, 4, 3, Charsets.US_ASCII)
        return version in SUPPORTED_DEX_VERSIONS
    }

    private fun formatDexMagic(header: ByteArray): String {
        val sb = StringBuilder()
        for (b in header) {
            val c = b.toInt()
            if (c in 32..126) sb.append(c.toChar())
        }
        return sb.toString()
    }

    private fun readBounded(zis: ZipInputStream, maxBytes: Int): ByteArray {
        val buffer = ByteArray(4096)
        val out = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = zis.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) throw IllegalStateException("manifest.json exceeds safe size limit")
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun readHeaderAndCount(
        zis: ZipInputStream,
        headerLen: Int,
        maxBytes: Long
    ): Pair<ByteArray, Long> {
        val buffer = ByteArray(8192)
        val header = ByteArray(headerLen)
        var headerFilled = 0
        var total = 0L
        while (true) {
            val read = zis.read(buffer)
            if (read <= 0) break
            if (headerFilled < headerLen) {
                val copyCount = minOf(read, headerLen - headerFilled)
                System.arraycopy(buffer, 0, header, headerFilled, copyCount)
                headerFilled += copyCount
            }
            total += read
            if (total > maxBytes) throw IllegalStateException("classes.dex exceeds safe size limit")
        }
        return (if (headerFilled == headerLen) header else header.copyOf(headerFilled)) to total
    }

    private fun readDiscardBounded(zis: ZipInputStream, maxBytes: Long): Long {
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = zis.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) throw IllegalStateException("Archive entry exceeds safe size limit")
        }
        return total
    }

    /**
     * JAR signature entries alone are not proof of a signature. Read every entry to
     * trigger JarInputStream verification and require the same verified signer set on
     * both executable DEX and the plugin manifest.
     */
    private fun verifyJarSignature(bytes: ByteArray): Boolean {
        return try {
            var commonSigners: Set<String>? = null
            var sawDex = false
            var sawPluginManifest = false
            var total = 0L
            JarInputStream(ByteArrayInputStream(bytes), true).use { jar ->
                if (jar.manifest == null) return false
                val buffer = ByteArray(8192)
                while (true) {
                    val entry = jar.nextJarEntry ?: break
                    var entryTotal = 0L
                    while (true) {
                        val read = jar.read(buffer)
                        if (read <= 0) break
                        entryTotal += read
                        total += read
                        if (entryTotal > MAX_ENTRY_BYTES || total > MAX_TOTAL_UNCOMPRESSED_BYTES) {
                            return false
                        }
                    }
                    if (!entry.isDirectory && !entry.name.startsWith("META-INF/", ignoreCase = true)) {
                        val fingerprints = entry.certificates
                            ?.map { cert -> computeSha256(cert.encoded) }
                            ?.toSet()
                            .orEmpty()
                        // Require every non-metadata payload (including secondary DEX files)
                        // to be signed by the same verified publisher certificate.
                        if (fingerprints.isEmpty()) return false
                        val prior = commonSigners
                        if (prior != null && prior != fingerprints) return false
                        commonSigners = fingerprints
                        if (entry.name == "classes.dex") sawDex = true
                        if (entry.name == "manifest.json") sawPluginManifest = true
                    }
                }
            }
            sawDex && sawPluginManifest && commonSigners != null
        } catch (_: Exception) {
            false
        }
    }

    private fun invalidResult(sizeBytes: Long, sha256: String, error: String): Cs3InspectionResult {
        return Cs3InspectionResult(
            isValidArchive = false,
            sizeBytes = sizeBytes,
            sha256 = sha256,
            entries = emptyList(),
            manifest = null,
            hasValidDex = false,
            dexMagic = null,
            dexSizeBytes = 0L,
            hasSignature = false,
            signatureEntries = emptyList(),
            error = error
        )
    }
}

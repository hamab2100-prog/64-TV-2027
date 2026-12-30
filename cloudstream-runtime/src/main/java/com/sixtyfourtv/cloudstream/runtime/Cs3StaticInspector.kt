package com.sixtyfourtv.cloudstream.runtime

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import com.lagradost.cloudstream3.plugins.BasePlugin
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * Purely static `.cs3` ZIP archive inspector.
 *
 * Reads bytes in memory using [ZipInputStream] and validates:
 * - SHA-256 digest
 * - Presence of `META-INF/` signature-shaped entries (not cryptographically verified)
 * - `manifest.json` deserialization via Jackson 2.13.1 into [BasePlugin.Manifest]
 * - `classes.dex` magic header (`dex\n035\u0000` .. `dex\n040\u0000`)
 *
 * This class **NEVER** writes DEX files to disk, **NEVER** instantiates `PathClassLoader`
 * or `DexClassLoader`, and **NEVER** executes any bytecode from the archive.
 */
data class Cs3InspectionResult(
    val isValidArchive: Boolean,
    val sizeBytes: Long,
    val sha256: String,
    val entries: List<String>,
    val manifest: BasePlugin.Manifest?,
    val hasValidDex: Boolean,
    val dexMagic: String?,
    // True only when a cryptographic verifier has validated the signature. No verifier is enabled yet.
    val hasSignature: Boolean,
    // Presence of META-INF signature-shaped files is informational and is NOT proof of a valid signature.
    val hasSignatureEntries: Boolean,
    val signatureEntries: List<String>,
    val error: String? = null,
    val dexSizeBytes: Long = 0L
)

object Cs3StaticInspector {
    private const val MAX_ARCHIVE_BYTES = 20L * 1024L * 1024L // 20 MiB guard against zip bombs
    private const val MAX_ENTRY_BYTES = 16L * 1024L * 1024L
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
        val signatureEntries = mutableListOf<String>()
        var manifestBytes: ByteArray? = null
        var dexHeader: ByteArray? = null
        var dexSize = 0L

        return try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (entryNames.size >= MAX_ENTRY_COUNT) {
                        return invalidResult(bytes.size.toLong(), sha256, "Too many entries in archive")
                    }
                    val name = entry.name
                    if (name.contains("..")) {
                        return invalidResult(bytes.size.toLong(), sha256, "Unsafe zip entry path: $name")
                    }
                    entryNames.add(name)

                    val normalizedEntryName = name.removePrefix("./")
                    if (!entry.isDirectory) {
                        when {
                            normalizedEntryName.equals("manifest.json", ignoreCase = false) -> {
                                manifestBytes = readBounded(zis, 128 * 1024)
                            }
                            normalizedEntryName.equals("classes.dex", ignoreCase = false) -> {
                                val (header, totalLen) = readHeaderAndCount(zis, 8, MAX_ENTRY_BYTES)
                                dexHeader = header
                                dexSize = totalLen
                            }
                            isSignatureFile(normalizedEntryName) -> {
                                signatureEntries.add(normalizedEntryName)
                            }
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

            Cs3InspectionResult(
                isValidArchive = true,
                sizeBytes = bytes.size.toLong(),
                sha256 = sha256,
                entries = entryNames,
                manifest = parsedManifest,
                hasValidDex = hasValidDex,
                dexMagic = dexMagic,
                dexSizeBytes = dexSize,
                hasSignature = false,
                hasSignatureEntries = signatureEntries.isNotEmpty(),
                signatureEntries = signatureEntries
            )
        } catch (e: Exception) {
            invalidResult(bytes.size.toLong(), sha256, e.message ?: e::class.java.simpleName)
        }
    }

    fun computeSha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(String.format("%02x", b))
        }
        return sb.toString()
    }

    private fun isSignatureFile(name: String): Boolean {
        val upper = name.uppercase()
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
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = zis.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalStateException("manifest.json exceeds safe size limit")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun readHeaderAndCount(zis: ZipInputStream, headerLen: Int, maxBytes: Long): Pair<ByteArray, Long> {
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
            if (total > maxBytes) {
                throw IllegalStateException("classes.dex exceeds safe size limit")
            }
        }
        val actualHeader = if (headerFilled == headerLen) header else header.copyOf(headerFilled)
        return actualHeader to total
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
            hasSignatureEntries = false,
            signatureEntries = emptyList(),
            error = error
        )
    }
}

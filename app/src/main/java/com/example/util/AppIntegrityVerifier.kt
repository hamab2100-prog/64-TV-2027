package com.example.util

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.security.MessageDigest

/**
 * Lightweight client-side integrity diagnostics helper.
 *
 * NOTE: Client-side checks can always be bypassed on rooted or modified devices.
 * Authoritative security validation must live on the backend server.
 */
object AppIntegrityVerifier {

    data class IntegrityReport(
        val packageName: String,
        val isDebuggable: Boolean,
        val signingCertSha256: List<String>,
        val hasExpectedSigner: Boolean?
    )

    fun sha256Hex(file: File): String? {
        if (!file.exists() || !file.isFile) return null
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(8192)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    digest.update(buf, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            null
        }
    }

    fun verifyFileSha256(file: File, expectedSha256: String): Boolean {
        val cleanExpected = expectedSha256.trim()
        if (cleanExpected.isEmpty()) return false
        val actual = sha256Hex(file) ?: return false
        return actual.equals(cleanExpected, ignoreCase = true)
    }

    @Suppress("DEPRECATION")
    fun inspectApp(context: Context, expectedSignerSha256: Set<String> = emptySet()): IntegrityReport {
        val isDebuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val certHashes = try {
            val pm = context.packageManager
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val pkgInfo = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val signingInfo = pkgInfo.signingInfo
                when {
                    signingInfo == null -> emptyArray()
                    signingInfo.hasMultipleSigners() -> signingInfo.apkContentsSigners
                    else -> signingInfo.signingCertificateHistory
                }
            } else {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures.orEmpty()
            }
            signatures.map { sig ->
                MessageDigest.getInstance("SHA-256")
                    .digest(sig.toByteArray())
                    .joinToString("") { "%02x".format(it) }
            }
        } catch (_: Exception) {
            emptyList()
        }

        val matchesExpected = if (expectedSignerSha256.isEmpty()) {
            null
        } else {
            val normalizedExpected = expectedSignerSha256.map { it.replace(":", "").lowercase() }.toSet()
            certHashes.any { it.lowercase() in normalizedExpected }
        }

        return IntegrityReport(
            packageName = context.packageName,
            isDebuggable = isDebuggable,
            signingCertSha256 = certHashes,
            hasExpectedSigner = matchesExpected
        )
    }
}

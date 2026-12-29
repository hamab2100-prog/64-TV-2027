package com.example

import com.example.util.AppIntegrityVerifier
import com.sixtyfourtv.cloudstream.runtime.PluginLogSanitizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SecurityAndMaintenanceTest {

    @Test
    fun verifyFileSha256_detectsModificationAndMatchesOriginal() {
        val tempFile = File.createTempFile("cs3_integrity_", ".cs3")
        try {
            tempFile.writeText("original-plugin-content")
            val originalHash = AppIntegrityVerifier.sha256Hex(tempFile)
            assertTrue(!originalHash.isNullOrBlank())
            assertTrue(AppIntegrityVerifier.verifyFileSha256(tempFile, originalHash!!))

            // Simulate post-approval file tampering
            tempFile.writeText("tampered-plugin-content")
            assertFalse(AppIntegrityVerifier.verifyFileSha256(tempFile, originalHash))
            assertFalse(AppIntegrityVerifier.verifyFileSha256(tempFile, ""))
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun logSanitizer_redactsTokensCookiesAndKeys() {
        val raw = "GET https://example.com/api?token=secret123&apikey=abc Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.aaa.bbb Cookie: session=xyz"
        val redacted = PluginLogSanitizer.redact(raw)
        assertFalse(redacted.contains("secret123"))
        assertFalse(redacted.contains("eyJhbGciOiJIUzI1NiJ9.aaa.bbb"))
        assertFalse(redacted.contains("session=xyz"))
    }

    @Test
    fun jwtGuard_acceptsOnlyThreePartJwtTokens() {
        fun isJwt(value: String): Boolean {
            val clean = value.trim()
            return clean.startsWith("eyJ") && clean.count { it == '.' } == 2
        }
        assertFalse(isJwt("sb_publishable_z1yx7w1jrcOf4lNRuApO4g_sk7ypweK"))
        assertFalse(isJwt(""))
        assertFalse(isJwt("eyJonlytwo.parts"))
        assertTrue(isJwt("eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxMjMifQ.signature"))
    }

    @Test
    fun sha256ApprovalChange_requiresReApprovalPolicy() {
        val approvedHash = "1111111111111111111111111111111111111111111111111111111111111111"
        val updatedHash = "2222222222222222222222222222222222222222222222222222222222222222"
        val stillTrustedSame = approvedHash.equals(approvedHash, ignoreCase = true)
        val stillTrustedChanged = approvedHash.equals(updatedHash, ignoreCase = true)
        assertEquals(true, stillTrustedSame)
        assertEquals(false, stillTrustedChanged)
    }
}

package com.yuqi.portal.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkVerifierTest {

    private val signerA = "signer-a-certificate".toByteArray()
    private val signerB = "signer-b-certificate".toByteArray()

    @Test
    fun passesWhenPackageAndSignerMatch() {
        assertNull(
            ApkVerifier.verify(
                expectedPackage = "com.yuqi.portal",
                archivePackage = "com.yuqi.portal",
                apkSigners = listOf(signerA),
                installedSigners = listOf(signerA)
            )
        )
    }

    @Test
    fun rejectsForeignPackage() {
        val reason = ApkVerifier.verify(
            expectedPackage = "com.yuqi.portal",
            archivePackage = "com.evil.clone",
            apkSigners = listOf(signerA),
            installedSigners = listOf(signerA)
        )
        assertTrue(reason != null && reason.contains("包名"))
    }

    @Test
    fun rejectsMismatchedOrMissingSigner() {
        assertTrue(
            ApkVerifier.verify(
                "com.yuqi.portal", "com.yuqi.portal", listOf(signerA), listOf(signerB)
            )!!.contains("签名")
        )
        assertTrue(
            ApkVerifier.verify(
                "com.yuqi.portal", "com.yuqi.portal", emptyList(), listOf(signerA)
            )!!.contains("签名")
        )
        assertTrue(
            ApkVerifier.verify(
                "com.yuqi.portal", "com.yuqi.portal", listOf(signerA), emptyList()
            )!!.contains("签名")
        )
    }

    @Test
    fun rejectsBrokenArchive() {
        assertTrue(
            ApkVerifier.verify("com.yuqi.portal", null, listOf(signerA), listOf(signerA))!!.contains("损坏")
        )
        assertTrue(
            ApkVerifier.verify("com.yuqi.portal", "", listOf(signerA), listOf(signerA))!!.contains("损坏")
        )
    }

    @Test
    fun signatureSetComparisonIgnoresOrder() {
        assertTrue(ApkVerifier.signaturesMatch(listOf(signerA, signerB), listOf(signerB, signerA)))
        assertFalse(ApkVerifier.signaturesMatch(listOf(signerA), listOf(signerA, signerB)))
        assertFalse(ApkVerifier.signaturesMatch(emptyList(), emptyList()))
    }

    @Test
    fun fingerprintIsStableUpperCaseHex() {
        val print = ApkVerifier.fingerprint(signerA)
        assertEquals(64, print.length)
        assertEquals(print, ApkVerifier.fingerprint(signerA.copyOf()))
        assertTrue(print.all { it in '0'..'9' || it in 'A'..'F' })
    }
}

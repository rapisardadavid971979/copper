package com.example

import com.example.crypto.Ed25519Crypto
import com.example.domain.AuditChainEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditChainEngineTest {
    @Test
    fun ed25519KeypairRoundtripAndSignatureVerify() {
        val generated = Ed25519Crypto.generateKeypair("Auditor")
        assertEquals(64, generated.privateSeedHex.length)
        assertEquals(64, generated.publicKeyHex.length)
        assertEquals(64, generated.keyId.length)

        val restored = Ed25519Crypto.fromPrivateSeedHex(generated.privateSeedHex, "Restored")
        assertEquals(generated.publicKeyHex, restored.publicKeyHex)
        assertEquals(generated.keyId, restored.keyId)

        val msg = "copper-audit-payload".toByteArray(Charsets.UTF_8)
        val sig = Ed25519Crypto.sign(generated.privateSeedHex, msg)
        assertEquals(128, sig.length)
        assertTrue(Ed25519Crypto.verify(generated.publicKeyHex, msg, sig))
        assertFalse(Ed25519Crypto.verify(generated.publicKeyHex, "tampered".toByteArray(), sig))
    }

    @Test
    fun blockSealingAndTamperDetectionWorkEndToEnd() {
        val alice = Ed25519Crypto.generateKeypair("Alice")
        val bob = Ed25519Crypto.generateKeypair("Bob")

        val record = AuditChainEngine.createSignedRecord(
            keypair = alice,
            targetKeyId = bob.keyId,
            label = "Build Attestation #1",
            sequenceWeight = 3,
            timestampMillis = 1704067250000L,
        )
        assertTrue(AuditChainEngine.verifyRecord(record))

        val genesis = AuditChainEngine.createGenesisBlock()
        val block1 = AuditChainEngine.sealNextBlock(
            chain = listOf(genesis),
            pendingRecords = listOf(record),
            sealTag = "RELEASE-1",
            timestampMillis = 1704067260000L,
        )
        val validReport = AuditChainEngine.validateChain(listOf(genesis, block1))
        assertTrue(validReport.isValid)

        val tamperedBlock1 = block1.copy(sealTag = "RELEASE-1-TAMPERED")
        val tamperedReport = AuditChainEngine.validateChain(listOf(genesis, tamperedBlock1))
        assertFalse(tamperedReport.isValid)
        assertEquals(1, tamperedReport.brokenAtIndex)
    }
}

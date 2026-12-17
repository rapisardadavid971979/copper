package com.example.crypto

import net.i2p.crypto.eddsa.EdDSAEngine
import net.i2p.crypto.eddsa.EdDSAPrivateKey
import net.i2p.crypto.eddsa.EdDSAPublicKey
import net.i2p.crypto.eddsa.spec.EdDSANamedCurveTable
import net.i2p.crypto.eddsa.spec.EdDSAParameterSpec
import net.i2p.crypto.eddsa.spec.EdDSAPrivateKeySpec
import net.i2p.crypto.eddsa.spec.EdDSAPublicKeySpec
import java.security.MessageDigest
import java.security.SecureRandom

data class SigningKeypair(
    val alias: String,
    val privateSeedHex: String,
    val publicKeyHex: String,
    val keyId: String,
)

object Ed25519Crypto {
    private val curveSpec: EdDSAParameterSpec =
        EdDSANamedCurveTable.getByName(EdDSANamedCurveTable.ED_25519)
    private val random = SecureRandom()

    fun sha256Hex(input: String): String = sha256Hex(input.toByteArray(Charsets.UTF_8))

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.toHexString()
    }

    fun generateKeypair(alias: String): SigningKeypair {
        val seed = ByteArray(32)
        random.nextBytes(seed)
        return fromPrivateSeedBytes(seed, alias)
    }

    fun fromPrivateSeedHex(seedHex: String, alias: String): SigningKeypair {
        val normalized = seedHex.trim().lowercase()
        val seed = normalized.hexToByteArray()
        require(seed.size == 32) { "Ed25519 seed must be 32 bytes (64 hex chars)" }
        return fromPrivateSeedBytes(seed, alias)
    }

    private fun fromPrivateSeedBytes(seed: ByteArray, alias: String): SigningKeypair {
        val privateSpec = EdDSAPrivateKeySpec(seed, curveSpec)
        val privateKey = EdDSAPrivateKey(privateSpec)
        val publicSpec = EdDSAPublicKeySpec(privateKey.a, curveSpec)
        val publicKey = EdDSAPublicKey(publicSpec)
        val pubHex = publicKey.abyte.toHexString()
        val keyId = sha256Hex(pubHex)
        return SigningKeypair(
            alias = alias.ifBlank { "Key-${keyId.take(6)}" },
            privateSeedHex = seed.toHexString(),
            publicKeyHex = pubHex,
            keyId = keyId,
        )
    }

    fun sign(privateSeedHex: String, message: ByteArray): String {
        val seed = privateSeedHex.trim().hexToByteArray()
        require(seed.size == 32) { "Ed25519 seed must be 32 bytes" }
        val privateSpec = EdDSAPrivateKeySpec(seed, curveSpec)
        val privateKey = EdDSAPrivateKey(privateSpec)
        val signer = EdDSAEngine(MessageDigest.getInstance(curveSpec.hashAlgorithm))
        signer.initSign(privateKey)
        signer.update(message)
        return signer.sign().toHexString()
    }

    fun verify(publicKeyHex: String, message: ByteArray, signatureHex: String): Boolean {
        return runCatching {
            val pubBytes = publicKeyHex.trim().hexToByteArray()
            val sigBytes = signatureHex.trim().hexToByteArray()
            if (pubBytes.size != 32 || sigBytes.size != 64) return false
            val pubKey = EdDSAPublicKey(EdDSAPublicKeySpec(pubBytes, curveSpec))
            val verifier = EdDSAEngine(MessageDigest.getInstance(curveSpec.hashAlgorithm))
            verifier.initVerify(pubKey)
            verifier.update(message)
            verifier.verify(sigBytes)
        }.getOrDefault(false)
    }

    fun ByteArray.toHexString(): String =
        joinToString(separator = "") { "%02x".format(it) }

    fun String.hexToByteArray(): ByteArray {
        val clean = trim()
        require(clean.length % 2 == 0) { "Hex string must have even length" }
        return ByteArray(clean.length / 2) { index ->
            val hi = clean[index * 2].digitToIntOrNull(16)
                ?: throw IllegalArgumentException("Invalid hex character")
            val lo = clean[index * 2 + 1].digitToIntOrNull(16)
                ?: throw IllegalArgumentException("Invalid hex character")
            ((hi shl 4) or lo).toByte()
        }
    }
}

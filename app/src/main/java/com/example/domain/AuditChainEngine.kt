package com.example.domain

import com.example.crypto.Ed25519Crypto
import com.example.crypto.SigningKeypair
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

object AuditChainEngine {
    val jsonFormat = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    fun canonicalRecordPayload(
        signerKeyId: String,
        targetKeyId: String,
        label: String,
        sequenceWeight: Int,
        timestampMillis: Long,
    ): String {
        val obj = buildJsonObject {
            put("label", label)
            put("sequenceWeight", sequenceWeight)
            put("signerKeyId", signerKeyId)
            put("targetKeyId", targetKeyId)
            put("timestampMillis", timestampMillis)
        }
        return canonicalJson(obj)
    }

    fun computeRecordId(
        signerKeyId: String,
        targetKeyId: String,
        label: String,
        sequenceWeight: Int,
        timestampMillis: Long,
    ): String = Ed25519Crypto.sha256Hex(
        canonicalRecordPayload(signerKeyId, targetKeyId, label, sequenceWeight, timestampMillis),
    )

    fun createSignedRecord(
        keypair: SigningKeypair,
        targetKeyId: String,
        label: String,
        sequenceWeight: Int,
        timestampMillis: Long = System.currentTimeMillis(),
    ): AuditRecord {
        val trimmedLabel = label.trim()
        require(trimmedLabel.isNotEmpty()) { "Record label cannot be empty" }
        require(sequenceWeight > 0) { "Sequence weight must be positive" }
        val target = targetKeyId.trim()
        require(target.isNotEmpty()) { "Target key ID cannot be empty" }

        val canonical = canonicalRecordPayload(
            signerKeyId = keypair.keyId,
            targetKeyId = target,
            label = trimmedLabel,
            sequenceWeight = sequenceWeight,
            timestampMillis = timestampMillis,
        )
        val recordId = Ed25519Crypto.sha256Hex(canonical)
        val signatureHex = Ed25519Crypto.sign(
            keypair.privateSeedHex,
            canonical.toByteArray(Charsets.UTF_8),
        )
        return AuditRecord(
            recordId = recordId,
            signerKeyId = keypair.keyId,
            targetKeyId = target,
            label = trimmedLabel,
            sequenceWeight = sequenceWeight,
            timestampMillis = timestampMillis,
            publicKeyHex = keypair.publicKeyHex,
            signatureHex = signatureHex,
        )
    }

    fun verifyRecord(record: AuditRecord): Boolean {
        if (record.sequenceWeight <= 0 || record.label.isBlank()) return false
        if (Ed25519Crypto.sha256Hex(record.publicKeyHex) != record.signerKeyId) return false
        val canonical = canonicalRecordPayload(
            signerKeyId = record.signerKeyId,
            targetKeyId = record.targetKeyId,
            label = record.label,
            sequenceWeight = record.sequenceWeight,
            timestampMillis = record.timestampMillis,
        )
        if (Ed25519Crypto.sha256Hex(canonical) != record.recordId) return false
        return Ed25519Crypto.verify(
            publicKeyHex = record.publicKeyHex,
            message = canonical.toByteArray(Charsets.UTF_8),
            signatureHex = record.signatureHex,
        )
    }

    fun computeBlockHash(
        index: Int,
        timestampMillis: Long,
        records: List<AuditRecord>,
        previousHash: String,
        sealTag: String,
    ): String {
        val headerObj = buildJsonObject {
            put("index", index)
            put("previousHash", previousHash)
            put(
                "records",
                buildJsonArray {
                    records.forEach { rec ->
                        add(
                            buildJsonObject {
                                put("label", rec.label)
                                put("publicKeyHex", rec.publicKeyHex)
                                put("recordId", rec.recordId)
                                put("sequenceWeight", rec.sequenceWeight)
                                put("signatureHex", rec.signatureHex)
                                put("signerKeyId", rec.signerKeyId)
                                put("targetKeyId", rec.targetKeyId)
                                put("timestampMillis", rec.timestampMillis)
                            },
                        )
                    }
                },
            )
            put("sealTag", sealTag)
            put("timestampMillis", timestampMillis)
        }
        return Ed25519Crypto.sha256Hex(canonicalJson(headerObj))
    }

    fun createGenesisBlock(): AuditBlock {
        val timestamp = 1704067200000L
        val prevHash = "0".repeat(64)
        val sealTag = "GENESIS-COPPER-AUDIT-V1"
        val hash = computeBlockHash(
            index = 0,
            timestampMillis = timestamp,
            records = emptyList(),
            previousHash = prevHash,
            sealTag = sealTag,
        )
        return AuditBlock(
            index = 0,
            timestampMillis = timestamp,
            records = emptyList(),
            previousHash = prevHash,
            sealTag = sealTag,
            hash = hash,
        )
    }

    fun sealNextBlock(
        chain: List<AuditBlock>,
        pendingRecords: List<AuditRecord>,
        sealTag: String = "SEAL-${chain.size}",
        timestampMillis: Long = System.currentTimeMillis(),
    ): AuditBlock {
        require(chain.isNotEmpty()) { "Chain must have a genesis block" }
        pendingRecords.forEach { record ->
            require(verifyRecord(record)) { "Invalid signature in record ${record.recordId.take(8)}" }
        }
        val latest = chain.last()
        val index = latest.index + 1
        val cleanTag = sealTag.ifBlank { "SEAL-$index" }
        val hash = computeBlockHash(
            index = index,
            timestampMillis = timestampMillis,
            records = pendingRecords,
            previousHash = latest.hash,
            sealTag = cleanTag,
        )
        return AuditBlock(
            index = index,
            timestampMillis = timestampMillis,
            records = pendingRecords,
            previousHash = latest.hash,
            sealTag = cleanTag,
            hash = hash,
        )
    }

    fun validateChain(chain: List<AuditBlock>): ChainVerificationReport {
        if (chain.isEmpty()) {
            return ChainVerificationReport(
                isValid = false,
                brokenAtIndex = 0,
                reason = "Ledger is empty",
                blockValidity = emptyMap(),
            )
        }
        val validity = mutableMapOf<Int, Boolean>()
        var firstBrokenIndex: Int? = null
        var firstReason: String? = null

        for (pos in chain.indices) {
            val block = chain[pos]
            var blockOk = true
            var blockReason: String? = null

            if (block.index != pos) {
                blockOk = false
                blockReason = "Block index ${block.index} does not match position $pos"
            } else if (pos == 0 && block.previousHash != "0".repeat(64)) {
                blockOk = false
                blockReason = "Genesis previousHash must be 64 zeros"
            } else if (pos > 0 && block.previousHash != chain[pos - 1].hash) {
                blockOk = false
                blockReason = "Block #$pos previousHash does not match Block #${pos - 1} hash"
            } else if (pos > 0 && validity[pos - 1] == false) {
                blockOk = false
                blockReason = "Upstream block #${pos - 1} integrity failed"
            } else {
                val expectedHash = computeBlockHash(
                    index = block.index,
                    timestampMillis = block.timestampMillis,
                    records = block.records,
                    previousHash = block.previousHash,
                    sealTag = block.sealTag,
                )
                if (expectedHash != block.hash) {
                    blockOk = false
                    blockReason = "Block #$pos hash mismatch (payload tampered)"
                } else {
                    val badRecord = block.records.firstOrNull { !verifyRecord(it) }
                    if (badRecord != null) {
                        blockOk = false
                        blockReason = "Record ${badRecord.recordId.take(8)} failed Ed25519 signature check"
                    }
                }
            }

            validity[pos] = blockOk
            if (!blockOk && firstBrokenIndex == null) {
                firstBrokenIndex = pos
                firstReason = blockReason
            }
        }

        return ChainVerificationReport(
            isValid = firstBrokenIndex == null,
            brokenAtIndex = firstBrokenIndex,
            reason = firstReason,
            blockValidity = validity,
        )
    }

    fun canonicalJson(element: JsonElement): String = when (element) {
        is JsonObject -> element.entries
            .sortedBy { it.key }
            .joinToString(prefix = "{", postfix = "}", separator = ",") { (k, v) ->
                "${JsonPrimitive(k)}:${canonicalJson(v)}"
            }
        is JsonArray -> element.joinToString(prefix = "[", postfix = "]", separator = ",") {
            canonicalJson(it)
        }
        is JsonPrimitive -> element.toString()
    }
}

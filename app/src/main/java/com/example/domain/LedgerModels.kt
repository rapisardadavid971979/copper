package com.example.domain

import kotlinx.serialization.Serializable

@Serializable
data class AuditRecord(
    val recordId: String,
    val signerKeyId: String,
    val targetKeyId: String,
    val label: String,
    val sequenceWeight: Int,
    val timestampMillis: Long,
    val publicKeyHex: String,
    val signatureHex: String,
)

@Serializable
data class AuditBlock(
    val index: Int,
    val timestampMillis: Long,
    val records: List<AuditRecord>,
    val previousHash: String,
    val sealTag: String,
    val hash: String,
)

data class ChainVerificationReport(
    val isValid: Boolean,
    val brokenAtIndex: Int?,
    val reason: String?,
    val blockValidity: Map<Int, Boolean>,
)

data class PeerNodeSummary(
    val id: Long = 0,
    val url: String,
    val label: String,
    val lastChainHeight: Int? = null,
    val lastPendingCount: Int? = null,
    val lastStatusText: String = "Not checked",
    val isReachable: Boolean = false,
)

data class CliLogEntry(
    val id: Long,
    val command: String,
    val output: String,
    val isError: Boolean = false,
)

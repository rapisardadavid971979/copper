package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "signing_identities")
data class IdentityEntity(
    @PrimaryKey val keyId: String,
    val alias: String,
    val privateSeedHex: String,
    val publicKeyHex: String,
    val createdAtMillis: Long,
)

@Entity(tableName = "audit_blocks")
data class BlockEntity(
    @PrimaryKey val blockIndex: Int,
    val timestampMillis: Long,
    val recordsJson: String,
    val previousHash: String,
    val sealTag: String,
    val hash: String,
)

@Entity(tableName = "pending_records")
data class PendingRecordEntity(
    @PrimaryKey val recordId: String,
    val signerKeyId: String,
    val targetKeyId: String,
    val label: String,
    val sequenceWeight: Int,
    val timestampMillis: Long,
    val publicKeyHex: String,
    val signatureHex: String,
)

@Entity(tableName = "peer_nodes")
data class PeerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val label: String,
    val lastChainHeight: Int? = null,
    val lastPendingCount: Int? = null,
    val lastStatusText: String = "Not checked",
    val isReachable: Boolean = false,
)

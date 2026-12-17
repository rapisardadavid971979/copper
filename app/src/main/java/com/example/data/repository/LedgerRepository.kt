package com.example.data.repository

import com.example.crypto.Ed25519Crypto
import com.example.crypto.SigningKeypair
import com.example.data.local.BlockEntity
import com.example.data.local.IdentityEntity
import com.example.data.local.LedgerDao
import com.example.data.local.PeerEntity
import com.example.data.local.PendingRecordEntity
import com.example.data.remote.PeerNodeClient
import com.example.domain.AuditBlock
import com.example.domain.AuditChainEngine
import com.example.domain.AuditRecord
import com.example.domain.ChainVerificationReport
import com.example.domain.PeerNodeSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString

class LedgerRepository(
    private val dao: LedgerDao,
    private val peerClient: PeerNodeClient = PeerNodeClient(),
) {
    private var lastValidBackup: List<AuditBlock>? = null

    val identities: Flow<List<SigningKeypair>> = dao.observeIdentities().map { rows ->
        rows.map {
            SigningKeypair(
                alias = it.alias,
                privateSeedHex = it.privateSeedHex,
                publicKeyHex = it.publicKeyHex,
                keyId = it.keyId,
            )
        }
    }

    val blocks: Flow<List<AuditBlock>> = dao.observeBlocks().map { rows ->
        rows.map { it.toDomain() }
    }

    val pendingRecords: Flow<List<AuditRecord>> = dao.observePendingRecords().map { rows ->
        rows.map { it.toDomain() }
    }

    val peers: Flow<List<PeerNodeSummary>> = dao.observePeers().map { rows ->
        rows.map {
            PeerNodeSummary(
                id = it.id,
                url = it.url,
                label = it.label,
                lastChainHeight = it.lastChainHeight,
                lastPendingCount = it.lastPendingCount,
                lastStatusText = it.lastStatusText,
                isReachable = it.isReachable,
            )
        }
    }

    suspend fun ensureInitialized() {
        val currentBlocks = dao.getBlocksOnce()
        if (currentBlocks.isEmpty()) {
            val genesis = AuditChainEngine.createGenesisBlock()
            dao.insertBlock(genesis.toEntity())
        }
        val currentIdentities = dao.getIdentitiesOnce()
        if (currentIdentities.isEmpty()) {
            val primary = Ed25519Crypto.generateKeypair("Primary Auditor")
            val secondary = Ed25519Crypto.generateKeypair("Release Verifier")
            dao.insertIdentity(primary.toEntity())
            dao.insertIdentity(secondary.toEntity())
        }
        val currentPeers = dao.getPeersOnce()
        if (currentPeers.isEmpty()) {
            dao.insertPeer(
                PeerEntity(
                    url = "http://10.0.2.2:5000",
                    label = "Local Host Node",
                    lastStatusText = "Tap Check to inspect local Flask node",
                ),
            )
        }
    }

    suspend fun createIdentity(alias: String): SigningKeypair {
        val pair = Ed25519Crypto.generateKeypair(alias)
        dao.insertIdentity(pair.toEntity())
        return pair
    }

    suspend fun importIdentity(seedHex: String, alias: String): SigningKeypair {
        val pair = Ed25519Crypto.fromPrivateSeedHex(seedHex, alias)
        dao.insertIdentity(pair.toEntity())
        return pair
    }

    suspend fun deleteIdentity(keyId: String) {
        dao.deleteIdentity(keyId)
    }

    suspend fun signAndQueueRecord(
        signer: SigningKeypair,
        targetKeyId: String,
        label: String,
        sequenceWeight: Int,
    ): AuditRecord {
        val record = AuditChainEngine.createSignedRecord(
            keypair = signer,
            targetKeyId = targetKeyId,
            label = label,
            sequenceWeight = sequenceWeight,
        )
        require(AuditChainEngine.verifyRecord(record)) { "Signature self-check failed" }
        dao.insertPendingRecord(record.toEntity())
        return record
    }

    suspend fun removePendingRecord(recordId: String) {
        dao.deletePendingRecord(recordId)
    }

    suspend fun sealPendingBlock(sealTag: String): AuditBlock {
        val currentChain = dao.getBlocksOnce().map { it.toDomain() }
        val report = AuditChainEngine.validateChain(currentChain)
        require(report.isValid) {
            report.reason ?: "Restore chain integrity before sealing new blocks"
        }
        val pending = dao.getPendingRecordsOnce().map { it.toDomain() }
        val nextBlock = AuditChainEngine.sealNextBlock(
            chain = currentChain,
            pendingRecords = pending,
            sealTag = sealTag,
        )
        lastValidBackup = null
        dao.sealBlockTransaction(nextBlock.toEntity())
        return nextBlock
    }

    suspend fun verifyCurrentChain(): ChainVerificationReport {
        val chain = dao.getBlocksOnce().map { it.toDomain() }
        return AuditChainEngine.validateChain(chain)
    }

    suspend fun simulateTamperAt(blockIndex: Int): ChainVerificationReport {
        val chain = dao.getBlocksOnce().map { it.toDomain() }
        if (chain.isEmpty()) return AuditChainEngine.validateChain(chain)
        val reportBefore = AuditChainEngine.validateChain(chain)
        if (reportBefore.isValid && lastValidBackup == null) {
            lastValidBackup = chain
        }
        val targetIndex = blockIndex.coerceIn(0, chain.lastIndex)
        val mutated = chain.mapIndexed { idx, block ->
            if (idx == targetIndex) {
                block.copy(sealTag = "${block.sealTag}-TAMPERED")
            } else {
                block
            }
        }
        dao.replaceChainTransaction(mutated.map { it.toEntity() })
        return AuditChainEngine.validateChain(mutated)
    }

    suspend fun restoreValidChain(): Boolean {
        val backup = lastValidBackup ?: return false
        dao.replaceChainTransaction(backup.map { it.toEntity() })
        lastValidBackup = null
        return true
    }

    fun hasBackupForRestore(): Boolean = lastValidBackup != null

    suspend fun addPeer(url: String, label: String) {
        val normalized = url.trim().trimEnd('/')
        require(normalized.startsWith("http://") || normalized.startsWith("https://")) {
            "Peer URL must begin with http:// or https://"
        }
        dao.insertPeer(
            PeerEntity(
                url = normalized,
                label = label.ifBlank { normalized },
                lastStatusText = "Pending check",
            ),
        )
    }

    suspend fun deletePeer(id: Long) {
        dao.deletePeer(id)
    }

    suspend fun checkPeer(peer: PeerNodeSummary): Result<String> {
        val result = peerClient.inspectNode(peer.url)
        return result.fold(
            onSuccess = { snap ->
                dao.insertPeer(
                    PeerEntity(
                        id = peer.id,
                        url = peer.url,
                        label = peer.label,
                        lastChainHeight = snap.height,
                        lastPendingCount = snap.mempoolCount,
                        lastStatusText = snap.summaryText,
                        isReachable = true,
                    ),
                )
                Result.success(snap.summaryText)
            },
            onFailure = { err ->
                dao.insertPeer(
                    PeerEntity(
                        id = peer.id,
                        url = peer.url,
                        label = peer.label,
                        lastChainHeight = peer.lastChainHeight,
                        lastPendingCount = peer.lastPendingCount,
                        lastStatusText = err.message ?: "Connection failed",
                        isReachable = false,
                    ),
                )
                Result.failure(err)
            },
        )
    }

    suspend fun getChainSnapshotOnce(): List<AuditBlock> =
        dao.getBlocksOnce().map { it.toDomain() }

    suspend fun getPendingSnapshotOnce(): List<AuditRecord> =
        dao.getPendingRecordsOnce().map { it.toDomain() }

    suspend fun getIdentitiesSnapshotOnce(): List<SigningKeypair> =
        dao.getIdentitiesOnce().map {
            SigningKeypair(it.alias, it.privateSeedHex, it.publicKeyHex, it.keyId)
        }

    private fun BlockEntity.toDomain(): AuditBlock {
        val parsedRecords = runCatching {
            AuditChainEngine.jsonFormat.decodeFromString<List<AuditRecord>>(recordsJson)
        }.getOrDefault(emptyList())
        return AuditBlock(
            index = blockIndex,
            timestampMillis = timestampMillis,
            records = parsedRecords,
            previousHash = previousHash,
            sealTag = sealTag,
            hash = hash,
        )
    }

    private fun AuditBlock.toEntity(): BlockEntity = BlockEntity(
        blockIndex = index,
        timestampMillis = timestampMillis,
        recordsJson = AuditChainEngine.jsonFormat.encodeToString(records),
        previousHash = previousHash,
        sealTag = sealTag,
        hash = hash,
    )

    private fun PendingRecordEntity.toDomain(): AuditRecord = AuditRecord(
        recordId = recordId,
        signerKeyId = signerKeyId,
        targetKeyId = targetKeyId,
        label = label,
        sequenceWeight = sequenceWeight,
        timestampMillis = timestampMillis,
        publicKeyHex = publicKeyHex,
        signatureHex = signatureHex,
    )

    private fun AuditRecord.toEntity(): PendingRecordEntity = PendingRecordEntity(
        recordId = recordId,
        signerKeyId = signerKeyId,
        targetKeyId = targetKeyId,
        label = label,
        sequenceWeight = sequenceWeight,
        timestampMillis = timestampMillis,
        publicKeyHex = publicKeyHex,
        signatureHex = signatureHex,
    )

    private fun SigningKeypair.toEntity(): IdentityEntity = IdentityEntity(
        keyId = keyId,
        alias = alias,
        privateSeedHex = privateSeedHex,
        publicKeyHex = publicKeyHex,
        createdAtMillis = System.currentTimeMillis(),
    )
}

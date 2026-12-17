package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface LedgerDao {
    @Query("SELECT * FROM signing_identities ORDER BY createdAtMillis ASC")
    fun observeIdentities(): Flow<List<IdentityEntity>>

    @Query("SELECT * FROM signing_identities ORDER BY createdAtMillis ASC")
    suspend fun getIdentitiesOnce(): List<IdentityEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIdentity(identity: IdentityEntity)

    @Query("DELETE FROM signing_identities WHERE keyId = :keyId")
    suspend fun deleteIdentity(keyId: String)

    @Query("SELECT * FROM audit_blocks ORDER BY blockIndex ASC")
    fun observeBlocks(): Flow<List<BlockEntity>>

    @Query("SELECT * FROM audit_blocks ORDER BY blockIndex ASC")
    suspend fun getBlocksOnce(): List<BlockEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBlock(block: BlockEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBlocks(blocks: List<BlockEntity>)

    @Query("DELETE FROM audit_blocks")
    suspend fun clearBlocks()

    @Query("SELECT * FROM pending_records ORDER BY timestampMillis ASC")
    fun observePendingRecords(): Flow<List<PendingRecordEntity>>

    @Query("SELECT * FROM pending_records ORDER BY timestampMillis ASC")
    suspend fun getPendingRecordsOnce(): List<PendingRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPendingRecord(record: PendingRecordEntity)

    @Query("DELETE FROM pending_records WHERE recordId = :recordId")
    suspend fun deletePendingRecord(recordId: String)

    @Query("DELETE FROM pending_records")
    suspend fun clearPendingRecords()

    @Query("SELECT * FROM peer_nodes ORDER BY id ASC")
    fun observePeers(): Flow<List<PeerEntity>>

    @Query("SELECT * FROM peer_nodes ORDER BY id ASC")
    suspend fun getPeersOnce(): List<PeerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPeer(peer: PeerEntity)

    @Query("DELETE FROM peer_nodes WHERE id = :id")
    suspend fun deletePeer(id: Long)

    @Transaction
    suspend fun sealBlockTransaction(block: BlockEntity) {
        insertBlock(block)
        clearPendingRecords()
    }

    @Transaction
    suspend fun replaceChainTransaction(blocks: List<BlockEntity>) {
        clearBlocks()
        insertBlocks(blocks)
    }
}

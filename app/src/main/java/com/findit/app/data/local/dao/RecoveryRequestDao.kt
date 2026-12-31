package com.findit.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.findit.app.data.local.entity.RecoveryRequestEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RecoveryRequestDao {
    @Query("SELECT * FROM recovery_requests WHERE requesterId = :userId ORDER BY updatedAtEpochMillis DESC")
    fun observeByRequester(userId: String): Flow<List<RecoveryRequestEntity>>

    @Query("SELECT * FROM recovery_requests WHERE reporterId = :userId ORDER BY updatedAtEpochMillis DESC")
    fun observeByReporter(userId: String): Flow<List<RecoveryRequestEntity>>

    @Query("SELECT * FROM recovery_requests WHERE itemId = :itemId ORDER BY createdAtEpochMillis DESC")
    fun observeByItemId(itemId: Long): Flow<List<RecoveryRequestEntity>>

    @Query("SELECT * FROM recovery_requests WHERE id = :requestId LIMIT 1")
    fun observeById(requestId: Long): Flow<RecoveryRequestEntity?>

    @Query("SELECT * FROM recovery_requests WHERE id = :requestId LIMIT 1")
    suspend fun getById(requestId: Long): RecoveryRequestEntity?

    @Query("SELECT * FROM recovery_requests WHERE cloudId = :cloudId LIMIT 1")
    suspend fun getByCloudId(cloudId: String): RecoveryRequestEntity?

    @Query("SELECT * FROM recovery_requests WHERE syncState != 'SYNCED'")
    suspend fun getPendingSync(): List<RecoveryRequestEntity>

    @Query(
        "UPDATE recovery_requests SET requesterId = :newUserId, syncState = 'PENDING_UPLOAD' " +
            "WHERE requesterId = :oldUserId",
    )
    suspend fun reassignRequester(oldUserId: String, newUserId: String): Int

    @Query(
        "UPDATE recovery_requests SET reporterId = :newUserId, syncState = 'PENDING_UPLOAD' " +
            "WHERE reporterId = :oldUserId",
    )
    suspend fun reassignReporter(oldUserId: String, newUserId: String): Int

    @Query(
        "SELECT * FROM recovery_requests " +
            "WHERE itemId = :itemId AND requesterId = :requesterId AND status IN ('PENDING', 'APPROVED') " +
            "LIMIT 1",
    )
    suspend fun getActiveRequestForItemAndUser(itemId: Long, requesterId: String): RecoveryRequestEntity?

    @Query("SELECT * FROM recovery_requests WHERE itemId = :itemId AND status = 'PENDING'")
    suspend fun getPendingRequestsForItem(itemId: Long): List<RecoveryRequestEntity>

    @Query("SELECT * FROM recovery_requests WHERE itemId = :itemId AND status IN ('PENDING', 'APPROVED')")
    suspend fun getActiveRequestsForItem(itemId: Long): List<RecoveryRequestEntity>

    @Insert
    suspend fun insert(entity: RecoveryRequestEntity): Long

    @Update
    suspend fun update(entity: RecoveryRequestEntity): Int

    @Query(
        "DELETE FROM recovery_requests WHERE syncState = 'SYNCED' " +
            "AND (requesterId = :userId OR reporterId = :userId) " +
            "AND requesterId NOT IN (:protectedUserIds) " +
            "AND reporterId NOT IN (:protectedUserIds)",
    )
    suspend fun deleteSyncedForAccount(userId: String, protectedUserIds: List<String>): Int

    @Query("SELECT DISTINCT itemId FROM recovery_requests")
    suspend fun getReferencedReportIds(): List<Long>
}

package com.findit.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.findit.app.data.local.entity.ReportEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ReportDao {
    @Query("SELECT * FROM reports WHERE isDeletedLocally = 0 ORDER BY reportedAtEpochMillis DESC")
    fun observeAll(): Flow<List<ReportEntity>>

    @Query("SELECT * FROM reports WHERE isDeletedLocally = 0 ORDER BY reportedAtEpochMillis DESC")
    suspend fun getAll(): List<ReportEntity>

    @Query("SELECT * FROM reports WHERE ownerId = :ownerId AND isDeletedLocally = 0 ORDER BY reportedAtEpochMillis DESC")
    fun observeByOwner(ownerId: String): Flow<List<ReportEntity>>

    @Query("SELECT * FROM reports WHERE id = :reportId AND isDeletedLocally = 0 LIMIT 1")
    fun observeById(reportId: Long): Flow<ReportEntity?>

    @Query("SELECT * FROM reports WHERE id = :reportId AND isDeletedLocally = 0 LIMIT 1")
    suspend fun getById(reportId: Long): ReportEntity?

    @Query("SELECT * FROM reports")
    suspend fun getAllIncludingDeleted(): List<ReportEntity>

    @Query("SELECT * FROM reports WHERE id = :reportId LIMIT 1")
    suspend fun getByIdIncludingDeleted(reportId: Long): ReportEntity?

    @Query("SELECT * FROM reports WHERE cloudId = :cloudId LIMIT 1")
    suspend fun getByCloudId(cloudId: String): ReportEntity?

    @Query("SELECT * FROM reports WHERE syncState != 'SYNCED'")
    suspend fun getPendingSync(): List<ReportEntity>

    @Insert
    suspend fun insert(entity: ReportEntity): Long

    @Update
    suspend fun update(entity: ReportEntity): Int

    @Query(
        "UPDATE reports SET status = :status, updatedAtEpochMillis = :updatedAtEpochMillis, " +
            "syncState = 'PENDING_UPLOAD' WHERE id = :reportId",
    )
    suspend fun updateStatus(reportId: Long, status: String, updatedAtEpochMillis: Long): Int

    @Query(
        "UPDATE reports SET status = :status, updatedAtEpochMillis = :updatedAtEpochMillis, " +
            "syncState = 'SYNCED' WHERE id = :reportId",
    )
    suspend fun updateStatusSynced(reportId: Long, status: String, updatedAtEpochMillis: Long): Int

    @Query(
        "UPDATE reports SET isDeletedLocally = 1, syncState = 'PENDING_DELETE', " +
            "updatedAtEpochMillis = :updatedAtEpochMillis WHERE id = :reportId",
    )
    suspend fun markDeletedLocally(reportId: Long, updatedAtEpochMillis: Long): Int

    @Query("DELETE FROM reports WHERE id = :reportId")
    suspend fun deleteById(reportId: Long): Int

    @Query(
        "UPDATE reports SET ownerId = :newOwnerId, syncState = 'PENDING_UPLOAD' " +
            "WHERE ownerId = :oldOwnerId",
    )
    suspend fun reassignOwner(oldOwnerId: String, newOwnerId: String): Int
}

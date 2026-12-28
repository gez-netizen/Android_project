package com.findit.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.findit.app.data.local.entity.ReportEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ReportDao {
    @Query("SELECT * FROM reports ORDER BY reportedAtEpochMillis DESC")
    fun observeAll(): Flow<List<ReportEntity>>

    @Query("SELECT * FROM reports WHERE ownerId = :ownerId ORDER BY reportedAtEpochMillis DESC")
    fun observeByOwner(ownerId: String): Flow<List<ReportEntity>>

    @Query("SELECT * FROM reports WHERE id = :reportId LIMIT 1")
    fun observeById(reportId: Long): Flow<ReportEntity?>

    @Query("SELECT * FROM reports WHERE id = :reportId LIMIT 1")
    suspend fun getById(reportId: Long): ReportEntity?

    @Insert
    suspend fun insert(entity: ReportEntity): Long

    @Update
    suspend fun update(entity: ReportEntity): Int

    @Query("UPDATE reports SET status = :status, updatedAtEpochMillis = :updatedAtEpochMillis WHERE id = :reportId")
    suspend fun updateStatus(reportId: Long, status: String, updatedAtEpochMillis: Long): Int

    @Query("DELETE FROM reports WHERE id = :reportId")
    suspend fun deleteById(reportId: Long): Int
}

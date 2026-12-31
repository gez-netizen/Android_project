package com.findit.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.findit.app.data.local.entity.ReportMatchEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ReportMatchDao {
    @Query(
        "SELECT * FROM report_matches " +
            "WHERE (lostOwnerId = :userId AND dismissedByLostOwner = 0) " +
            "OR (foundOwnerId = :userId AND dismissedByFoundOwner = 0) " +
            "ORDER BY score DESC, updatedAtEpochMillis DESC",
    )
    fun observeForUser(userId: String): Flow<List<ReportMatchEntity>>

    @Query("SELECT * FROM report_matches WHERE id = :matchId LIMIT 1")
    suspend fun getById(matchId: Long): ReportMatchEntity?

    @Query(
        "SELECT * FROM report_matches " +
            "WHERE lostReportId = :lostReportId AND foundReportId = :foundReportId LIMIT 1",
    )
    suspend fun getByPair(lostReportId: Long, foundReportId: Long): ReportMatchEntity?

    @Query("SELECT * FROM report_matches")
    suspend fun getAll(): List<ReportMatchEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: ReportMatchEntity): Long

    @Update
    suspend fun update(entity: ReportMatchEntity): Int

    @Query(
        "UPDATE report_matches SET dismissedByLostOwner = 1, updatedAtEpochMillis = :updatedAtEpochMillis " +
            "WHERE id = :matchId AND lostOwnerId = :userId",
    )
    suspend fun dismissForLostOwner(matchId: Long, userId: String, updatedAtEpochMillis: Long): Int

    @Query(
        "UPDATE report_matches SET dismissedByFoundOwner = 1, updatedAtEpochMillis = :updatedAtEpochMillis " +
            "WHERE id = :matchId AND foundOwnerId = :userId",
    )
    suspend fun dismissForFoundOwner(matchId: Long, userId: String, updatedAtEpochMillis: Long): Int

    @Query("DELETE FROM report_matches WHERE lostReportId = :reportId OR foundReportId = :reportId")
    suspend fun deleteByReportId(reportId: Long): Int

    @Query("DELETE FROM report_matches WHERE lostReportId = :lostReportId AND foundReportId = :foundReportId")
    suspend fun deletePair(lostReportId: Long, foundReportId: Long): Int

    @Query("UPDATE report_matches SET lostOwnerId = :newUserId WHERE lostOwnerId = :oldUserId")
    suspend fun reassignLostOwner(oldUserId: String, newUserId: String): Int

    @Query("UPDATE report_matches SET foundOwnerId = :newUserId WHERE foundOwnerId = :oldUserId")
    suspend fun reassignFoundOwner(oldUserId: String, newUserId: String): Int

    @Query(
        "DELETE FROM report_matches WHERE (lostOwnerId = :userId OR foundOwnerId = :userId) " +
            "AND lostOwnerId NOT IN (:protectedUserIds) " +
            "AND foundOwnerId NOT IN (:protectedUserIds)",
    )
    suspend fun deleteForAccount(userId: String, protectedUserIds: List<String>): Int

    @Query("SELECT DISTINCT lostReportId FROM report_matches")
    suspend fun getReferencedLostReportIds(): List<Long>

    @Query("SELECT DISTINCT foundReportId FROM report_matches")
    suspend fun getReferencedFoundReportIds(): List<Long>
}

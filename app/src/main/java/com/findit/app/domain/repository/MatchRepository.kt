package com.findit.app.domain.repository

import com.findit.app.domain.model.ReportMatchCandidate
import kotlinx.coroutines.flow.Flow

interface MatchRepository {
    fun observeMatchesForUser(userId: String): Flow<List<ReportMatchCandidate>>

    suspend fun getMatchById(matchId: Long): ReportMatchCandidate?

    suspend fun recomputeMatchesForReport(
        reportId: Long,
        actorUserId: String? = null,
    ): Result<Int>

    suspend fun recomputeAllActiveMatches(actorUserId: String? = null): Result<Int>

    suspend fun dismissMatch(matchId: Long, actorUserId: String): Result<Unit>

    suspend fun removeMatchesForReport(reportId: Long)
}

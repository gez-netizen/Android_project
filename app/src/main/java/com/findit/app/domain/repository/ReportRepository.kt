package com.findit.app.domain.repository

import com.findit.app.domain.model.Report
import com.findit.app.domain.model.ReportStatus
import kotlinx.coroutines.flow.Flow

/**
 * The only way the UI reads and writes reports.
 * The Room implementation lives in the data layer.
 */
interface ReportRepository {
    fun observeReports(): Flow<List<Report>>

    fun observeReportsByOwner(ownerId: String): Flow<List<Report>>

    fun observeReportById(reportId: Long): Flow<Report?>

    suspend fun getReportById(reportId: Long): Report?

    suspend fun addReport(report: Report): Long

    suspend fun updateReport(report: Report): Boolean

    suspend fun updateReportStatus(reportId: Long, status: ReportStatus): Boolean

    suspend fun deleteReport(reportId: Long): Boolean

    suspend fun updateReportForOwner(report: Report, actorUserId: String): Result<Unit>

    suspend fun updateReportStatusForOwner(
        reportId: Long,
        status: ReportStatus,
        actorUserId: String,
    ): Result<Unit>

    suspend fun deleteReportForOwner(reportId: Long, actorUserId: String): Result<Unit>
}

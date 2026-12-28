package com.findit.app.data.repository

import com.findit.app.data.local.dao.ReportDao
import com.findit.app.data.mapper.toDomain
import com.findit.app.data.mapper.toEntity
import com.findit.app.domain.model.Report
import com.findit.app.domain.model.ReportStatus
import com.findit.app.domain.repository.ReportRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ReportRepositoryImpl(
    private val reportDao: ReportDao,
) : ReportRepository {

    override fun observeReports(): Flow<List<Report>> {
        return reportDao.observeAll().map { entities ->
            entities.map { entity -> entity.toDomain() }
        }
    }

    override fun observeReportsByOwner(ownerId: String): Flow<List<Report>> {
        return reportDao.observeByOwner(ownerId).map { entities ->
            entities.map { entity -> entity.toDomain() }
        }
    }

    override fun observeReportById(reportId: Long): Flow<Report?> {
        return reportDao.observeById(reportId).map { entity -> entity?.toDomain() }
    }

    override suspend fun getReportById(reportId: Long): Report? {
        return reportDao.getById(reportId)?.toDomain()
    }

    override suspend fun addReport(report: Report): Long {
        return reportDao.insert(report.toEntity())
    }

    override suspend fun updateReport(report: Report): Boolean {
        return reportDao.update(report.toEntity()) > 0
    }

    override suspend fun updateReportStatus(reportId: Long, status: ReportStatus): Boolean {
        return reportDao.updateStatus(
            reportId = reportId,
            status = status.name,
            updatedAtEpochMillis = System.currentTimeMillis(),
        ) > 0
    }

    override suspend fun deleteReport(reportId: Long): Boolean {
        return reportDao.deleteById(reportId) > 0
    }
}

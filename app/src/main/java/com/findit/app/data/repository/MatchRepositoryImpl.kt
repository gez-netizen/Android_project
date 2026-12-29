package com.findit.app.data.repository

import com.findit.app.data.local.dao.NotificationDao
import com.findit.app.data.local.dao.ReportDao
import com.findit.app.data.local.dao.ReportMatchDao
import com.findit.app.data.local.entity.NotificationEntity
import com.findit.app.data.local.entity.ReportEntity
import com.findit.app.data.local.entity.ReportMatchEntity
import com.findit.app.data.mapper.toDomain
import com.findit.app.domain.matching.ReportMatchingEngine
import com.findit.app.domain.model.MatchLevel
import com.findit.app.domain.model.MatchScoringConfig
import com.findit.app.domain.model.NotificationDestination
import com.findit.app.domain.model.NotificationType
import com.findit.app.domain.model.ReportMatchCandidate
import com.findit.app.domain.model.ReportStatus
import com.findit.app.domain.repository.MatchRepository
import com.findit.app.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext

class MatchRepositoryImpl(
    private val reportMatchDao: ReportMatchDao,
    private val reportDao: ReportDao,
    private val notificationDao: NotificationDao,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val matchingEngine: ReportMatchingEngine = ReportMatchingEngine(),
    private val scoringConfig: MatchScoringConfig = MatchScoringConfig(),
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val runInTransaction: suspend (suspend () -> Unit) -> Unit = { block -> block() },
) : MatchRepository {

    override fun observeMatchesForUser(userId: String): Flow<List<ReportMatchCandidate>> {
        return combine(
            reportMatchDao.observeForUser(userId),
            reportDao.observeAll(),
        ) { matchEntities, reportEntities ->
            val reportsById = reportEntities.associateBy { it.id }
            matchEntities
                .mapNotNull { entity -> toCandidateIfActive(entity, reportsById, userId) }
                .sortedWith(
                    compareByDescending<ReportMatchCandidate> { it.score }
                        .thenByDescending { it.updatedAtEpochMillis },
                )
        }
    }

    override suspend fun getMatchById(matchId: Long): ReportMatchCandidate? {
        val entity = reportMatchDao.getById(matchId) ?: return null
        val lostReport = reportDao.getById(entity.lostReportId)?.toDomain() ?: return null
        val foundReport = reportDao.getById(entity.foundReportId)?.toDomain() ?: return null
        if (lostReport.status != ReportStatus.OPEN || foundReport.status != ReportStatus.OPEN) {
            return null
        }
        return ReportMatchCandidate(
            id = entity.id,
            lostReport = lostReport,
            foundReport = foundReport,
            score = entity.score,
            level = MatchLevel.fromStorageName(entity.matchLevel),
            reasons = decodeReasons(entity.reasonsText),
            createdAtEpochMillis = entity.createdAtEpochMillis,
            updatedAtEpochMillis = entity.updatedAtEpochMillis,
        )
    }

    override suspend fun recomputeMatchesForReport(
        reportId: Long,
        actorUserId: String?,
    ): Result<Int> = runCatching {
        val target = reportDao.getById(reportId)?.toDomain()
        if (target == null || target.status != ReportStatus.OPEN) {
            reportMatchDao.deleteByReportId(reportId)
            return@runCatching 0
        }

        val allReports = reportDao.getAll().map { it.toDomain() }
        val now = nowProvider()
        val scoredCandidates = withContext(computeDispatcher) {
            matchingEngine.findMatchesForReport(target, allReports, now)
        }

        var activeCount = 0
        runInTransaction {
            val existingForReport = reportMatchDao.getAll()
                .filter { it.lostReportId == reportId || it.foundReportId == reportId }
            val scoredPairs = scoredCandidates.associateBy { it.pairKey }

            // Clean up any stale pair involving this report that no longer qualifies
            existingForReport.forEach { existing ->
                val pairKey = "${existing.lostReportId}:${existing.foundReportId}"
                if (pairKey !in scoredPairs) {
                    reportMatchDao.deletePair(existing.lostReportId, existing.foundReportId)
                }
            }

            scoredCandidates.forEach { candidate ->
                upsertCandidateAndNotify(candidate, actorUserId, now)
                activeCount++
            }
        }
        activeCount
    }

    override suspend fun recomputeAllActiveMatches(actorUserId: String?): Result<Int> = runCatching {
        val allReports = reportDao.getAll().map { it.toDomain() }
        val now = nowProvider()
        val scoredCandidates = withContext(computeDispatcher) {
            matchingEngine.findAllMatches(allReports, now)
        }

        var activeCount = 0
        runInTransaction {
            val scoredPairs = scoredCandidates.associateBy { it.pairKey }
            reportMatchDao.getAll().forEach { existing ->
                val pairKey = "${existing.lostReportId}:${existing.foundReportId}"
                if (pairKey !in scoredPairs) {
                    reportMatchDao.deletePair(existing.lostReportId, existing.foundReportId)
                }
            }

            scoredCandidates.forEach { candidate ->
                upsertCandidateAndNotify(candidate, actorUserId, now)
                activeCount++
            }
        }
        activeCount
    }

    override suspend fun dismissMatch(matchId: Long, actorUserId: String): Result<Unit> = runCatching {
        require(actorUserId.isNotBlank()) { "You must be signed in to dismiss a suggestion." }
        val entity = reportMatchDao.getById(matchId)
            ?: error("Match suggestion could not be found.")
        val now = nowProvider()
        val updated = when (actorUserId) {
            entity.lostOwnerId -> reportMatchDao.dismissForLostOwner(matchId, actorUserId, now)
            entity.foundOwnerId -> reportMatchDao.dismissForFoundOwner(matchId, actorUserId, now)
            else -> error("You do not have permission to dismiss this suggestion.")
        }
        check(updated > 0) { "Unable to dismiss suggestion." }
    }

    override suspend fun removeMatchesForReport(reportId: Long) {
        reportMatchDao.deleteByReportId(reportId)
    }

    private suspend fun upsertCandidateAndNotify(
        candidate: ReportMatchCandidate,
        actorUserId: String?,
        now: Long,
    ) {
        val lostId = candidate.lostReport.id
        val foundId = candidate.foundReport.id
        val lostOwnerId = candidate.lostReport.ownerId
        val foundOwnerId = candidate.foundReport.ownerId
        val encodedReasons = encodeReasons(candidate.reasons)

        val existing = reportMatchDao.getByPair(lostId, foundId)
        var currentEntity: ReportMatchEntity
        if (existing == null) {
            val newEntity = ReportMatchEntity(
                lostReportId = lostId,
                foundReportId = foundId,
                lostOwnerId = lostOwnerId,
                foundOwnerId = foundOwnerId,
                score = candidate.score,
                matchLevel = candidate.level.name,
                reasonsText = encodedReasons,
                createdAtEpochMillis = now,
                updatedAtEpochMillis = now,
            )
            val insertedId = reportMatchDao.insert(newEntity)
            currentEntity = if (insertedId > 0L) {
                newEntity.copy(id = insertedId)
            } else {
                reportMatchDao.getByPair(lostId, foundId) ?: return
            }
        } else {
            currentEntity = existing.copy(
                score = candidate.score,
                matchLevel = candidate.level.name,
                reasonsText = encodedReasons,
                updatedAtEpochMillis = now,
            )
            reportMatchDao.update(currentEntity)
        }

        if (candidate.score < scoringConfig.notificationMinScore) return

        var notifiedLost = currentEntity.notifiedLostOwner
        var notifiedFound = currentEntity.notifiedFoundOwner
        val pairToken = if (!candidate.lostReport.cloudId.isNullOrBlank() &&
            !candidate.foundReport.cloudId.isNullOrBlank()
        ) {
            "${candidate.lostReport.cloudId}_${candidate.foundReport.cloudId}"
        } else {
            "$lostId:$foundId"
        }

        val shouldNotifyLostOwner = !notifiedLost &&
            !currentEntity.dismissedByLostOwner &&
            lostOwnerId.isNotBlank() &&
            lostOwnerId != actorUserId &&
            userPreferencesRepository.isMatchAlertsEnabledForUser(lostOwnerId)

        if (shouldNotifyLostOwner) {
            val lostKey = "match:$pairToken:$lostOwnerId"
            notificationDao.insert(
                NotificationEntity(
                    recipientId = lostOwnerId,
                    relatedReportId = lostId,
                    relatedRequestId = null,
                    relatedMatchId = currentEntity.id,
                    destination = NotificationDestination.POTENTIAL_MATCHES.name,
                    eventKey = lostKey,
                    type = NotificationType.POTENTIAL_MATCH.name,
                    title = "${candidate.level.label} found",
                    message = "\"${candidate.foundReport.title}\" may match your lost \"${candidate.lostReport.title}\".",
                    isUnread = true,
                    createdAtEpochMillis = now,
                    cloudId = lostKey,
                ),
            )
            notifiedLost = true
        }

        val shouldNotifyFoundOwner = !notifiedFound &&
            !currentEntity.dismissedByFoundOwner &&
            foundOwnerId.isNotBlank() &&
            actorUserId != null &&
            foundOwnerId != actorUserId &&
            userPreferencesRepository.isMatchAlertsEnabledForUser(foundOwnerId)

        if (shouldNotifyFoundOwner) {
            val foundKey = "match:$pairToken:$foundOwnerId"
            notificationDao.insert(
                NotificationEntity(
                    recipientId = foundOwnerId,
                    relatedReportId = foundId,
                    relatedRequestId = null,
                    relatedMatchId = currentEntity.id,
                    destination = NotificationDestination.POTENTIAL_MATCHES.name,
                    eventKey = foundKey,
                    type = NotificationType.POTENTIAL_MATCH.name,
                    title = "${candidate.level.label} for found item",
                    message = "\"${candidate.lostReport.title}\" may match the \"${candidate.foundReport.title}\" you reported.",
                    isUnread = true,
                    createdAtEpochMillis = now,
                    cloudId = foundKey,
                ),
            )
            notifiedFound = true
        }

        if (notifiedLost != currentEntity.notifiedLostOwner || notifiedFound != currentEntity.notifiedFoundOwner) {
            reportMatchDao.update(
                currentEntity.copy(
                    notifiedLostOwner = notifiedLost,
                    notifiedFoundOwner = notifiedFound,
                ),
            )
        }
    }

    private fun toCandidateIfActive(
        entity: ReportMatchEntity,
        reportsById: Map<Long, ReportEntity>,
        currentUserId: String,
    ): ReportMatchCandidate? {
        val lostEntity = reportsById[entity.lostReportId] ?: return null
        val foundEntity = reportsById[entity.foundReportId] ?: return null
        if (lostEntity.status != ReportStatus.OPEN.name || foundEntity.status != ReportStatus.OPEN.name) {
            return null
        }
        if (lostEntity.ownerId == foundEntity.ownerId) return null
        val isDismissed = when (currentUserId) {
            entity.lostOwnerId -> entity.dismissedByLostOwner
            entity.foundOwnerId -> entity.dismissedByFoundOwner
            else -> return null
        }
        if (isDismissed) return null

        return ReportMatchCandidate(
            id = entity.id,
            lostReport = lostEntity.toDomain(),
            foundReport = foundEntity.toDomain(),
            score = entity.score,
            level = MatchLevel.fromStorageName(entity.matchLevel),
            reasons = decodeReasons(entity.reasonsText),
            isDismissedForCurrentUser = isDismissed,
            createdAtEpochMillis = entity.createdAtEpochMillis,
            updatedAtEpochMillis = entity.updatedAtEpochMillis,
        )
    }

    private fun encodeReasons(reasons: List<String>): String =
        reasons.joinToString(separator = REASONS_DELIMITER) { it.replace(REASONS_DELIMITER, " ") }

    private fun decodeReasons(raw: String): List<String> =
        raw.split(REASONS_DELIMITER).map { it.trim() }.filter { it.isNotEmpty() }

    private companion object {
        const val REASONS_DELIMITER = "\n"
    }
}

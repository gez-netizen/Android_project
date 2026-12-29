package com.findit.app.domain.repository

import com.findit.app.domain.model.RecoveryRequest
import com.findit.app.domain.model.RecoveryRequestStatus
import com.findit.app.domain.model.RecoveryRequestWithItem
import kotlinx.coroutines.flow.Flow

interface RecoveryRequestRepository {
    fun observeSubmittedRequests(requesterId: String): Flow<List<RecoveryRequestWithItem>>

    fun observeIncomingRequests(reporterId: String): Flow<List<RecoveryRequestWithItem>>

    fun observeRequestsForItem(itemId: Long): Flow<List<RecoveryRequest>>

    fun observeRequestDetail(requestId: Long): Flow<RecoveryRequestWithItem?>

    suspend fun getRequestById(requestId: Long): RecoveryRequest?

    suspend fun submitRequest(
        itemId: Long,
        requesterId: String,
        message: String,
        privateVerificationDetails: String,
        additionalNote: String?,
    ): Result<Long>

    suspend fun approveRequest(requestId: Long, actorUserId: String): Result<Unit>

    suspend fun rejectRequest(requestId: Long, actorUserId: String): Result<Unit>

    suspend fun confirmHandoverAsReporter(
        requestId: Long,
        actorUserId: String,
    ): Result<RecoveryRequestStatus>

    suspend fun acknowledgeRecoveryAsRequester(
        requestId: Long,
        actorUserId: String,
    ): Result<RecoveryRequestStatus>
}

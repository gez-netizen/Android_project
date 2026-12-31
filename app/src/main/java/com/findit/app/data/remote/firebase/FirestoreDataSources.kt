package com.findit.app.data.remote.firebase

import com.findit.app.data.remote.CloudMatchPreferenceDataSource
import com.findit.app.data.remote.CloudNotificationDataSource
import com.findit.app.data.remote.CloudNotificationDto
import com.findit.app.data.remote.CloudRecoveryRequestDataSource
import com.findit.app.data.remote.CloudRecoveryRequestDto
import com.findit.app.data.remote.CloudReportDataSource
import com.findit.app.data.remote.CloudReportDto
import com.findit.app.data.remote.CloudUserDataSource
import com.findit.app.data.remote.CloudUserProfile
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.tasks.await

private object FirestoreCollections {
    const val USERS = "users"
    const val DEVICES = "devices"
    const val REPORTS = "reports"
    const val RECOVERY_REQUESTS = "recovery_requests"
    const val NOTIFICATIONS = "notifications"
    const val MATCH_PREFERENCES = "match_preferences"
}

class FirestoreUserDataSourceImpl(
    private val firestore: FirebaseFirestore,
) : CloudUserDataSource {

    override suspend fun upsertUserProfile(profile: CloudUserProfile): Result<Unit> = runCatching {
        val data = hashMapOf(
            "uid" to profile.uid,
            "fullName" to profile.fullName,
            "email" to profile.email,
            "matchAlertsEnabled" to profile.matchAlertsEnabled,
            "createdAtEpochMillis" to profile.createdAtEpochMillis,
            "updatedAtEpochMillis" to profile.updatedAtEpochMillis,
            "serverUpdatedAt" to FieldValue.serverTimestamp(),
        )
        firestore.collection(FirestoreCollections.USERS)
            .document(profile.uid)
            .set(data, SetOptions.merge())
            .await()
        Unit
    }

    override suspend fun getUserProfile(uid: String): CloudUserProfile? {
        val snap = firestore.collection(FirestoreCollections.USERS)
            .document(uid)
            .get()
            .await()
        if (!snap.exists()) return null
        return CloudUserProfile(
            uid = snap.getString("uid") ?: uid,
            fullName = snap.getString("fullName").orEmpty(),
            email = snap.getString("email").orEmpty(),
            matchAlertsEnabled = snap.getBoolean("matchAlertsEnabled") ?: true,
            createdAtEpochMillis = snap.getLong("createdAtEpochMillis") ?: 0L,
            updatedAtEpochMillis = snap.getLong("updatedAtEpochMillis") ?: 0L,
        )
    }

    override suspend fun updateMatchAlerts(
        uid: String,
        enabled: Boolean,
        updatedAtEpochMillis: Long,
    ): Result<Unit> = runCatching {
        firestore.collection(FirestoreCollections.USERS)
            .document(uid)
            .set(
                mapOf(
                    "matchAlertsEnabled" to enabled,
                    "updatedAtEpochMillis" to updatedAtEpochMillis,
                    "serverUpdatedAt" to FieldValue.serverTimestamp(),
                ),
                SetOptions.merge(),
            )
            .await()
        Unit
    }

    override suspend fun registerDeviceToken(
        uid: String,
        deviceId: String,
        token: String,
        updatedAtEpochMillis: Long,
    ): Result<Unit> = runCatching {
        firestore.collection(FirestoreCollections.USERS)
            .document(uid)
            .collection(FirestoreCollections.DEVICES)
            .document(deviceId)
            .set(
                mapOf(
                    "token" to token,
                    "platform" to "android",
                    "updatedAtEpochMillis" to updatedAtEpochMillis,
                ),
                SetOptions.merge(),
            )
            .await()
        Unit
    }

    override suspend fun unregisterDeviceToken(uid: String, deviceId: String): Result<Unit> = runCatching {
        firestore.collection(FirestoreCollections.USERS)
            .document(uid)
            .collection(FirestoreCollections.DEVICES)
            .document(deviceId)
            .delete()
            .await()
        Unit
    }
}

class FirestoreReportDataSourceImpl(
    private val firestore: FirebaseFirestore,
) : CloudReportDataSource {

    override fun observeRecentReports(limit: Int): Flow<List<CloudReportDto>> = callbackFlow {
        val registration = firestore.collection(FirestoreCollections.REPORTS)
            .orderBy("updatedAtEpochMillis", Query.Direction.DESCENDING)
            .limit(limit.toLong())
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull(::toReportDto).orEmpty()
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    override suspend fun fetchRecentReports(limit: Int): Result<List<CloudReportDto>> = runCatching {
        val snapshot = firestore.collection(FirestoreCollections.REPORTS)
            .orderBy("updatedAtEpochMillis", Query.Direction.DESCENDING)
            .limit(limit.toLong())
            .get()
            .await()
        snapshot.documents.mapNotNull(::toReportDto)
    }

    override suspend fun upsertReport(report: CloudReportDto): Result<Unit> = runCatching {
        val payload = hashMapOf(
            "cloudId" to report.cloudId,
            "title" to report.title,
            "description" to report.description,
            "category" to report.category,
            "kind" to report.kind,
            "status" to report.status,
            "location" to report.location,
            "eventDateEpochMillis" to report.eventDateEpochMillis,
            "identifyingCharacteristics" to report.identifyingCharacteristics,
            "cloudImagePath" to report.cloudImagePath,
            "reward" to report.reward,
            "ownerId" to report.ownerId,
            "reportedAtEpochMillis" to report.reportedAtEpochMillis,
            "updatedAtEpochMillis" to report.updatedAtEpochMillis,
            "isDeleted" to report.isDeleted,
            "serverUpdatedAt" to FieldValue.serverTimestamp(),
        )
        firestore.collection(FirestoreCollections.REPORTS)
            .document(report.cloudId)
            .set(payload, SetOptions.merge())
            .await()
        Unit
    }

    override suspend fun softDeleteReport(
        cloudId: String,
        ownerId: String,
        deletedAtEpochMillis: Long,
    ): Result<Unit> = runCatching {
        firestore.collection(FirestoreCollections.REPORTS)
            .document(cloudId)
            .set(
                mapOf(
                    "cloudId" to cloudId,
                    "ownerId" to ownerId,
                    "isDeleted" to true,
                    "updatedAtEpochMillis" to deletedAtEpochMillis,
                    "serverUpdatedAt" to FieldValue.serverTimestamp(),
                ),
                SetOptions.merge(),
            )
            .await()
        Unit
    }

    private fun toReportDto(doc: DocumentSnapshot): CloudReportDto? {
        val title = doc.getString("title") ?: return null
        val ownerId = doc.getString("ownerId") ?: return null
        return CloudReportDto(
            cloudId = doc.getString("cloudId") ?: doc.id,
            title = title,
            description = doc.getString("description").orEmpty(),
            category = doc.getString("category") ?: "OTHER",
            kind = doc.getString("kind") ?: "LOST",
            status = doc.getString("status") ?: "OPEN",
            location = doc.getString("location").orEmpty(),
            eventDateEpochMillis = doc.getLong("eventDateEpochMillis") ?: 0L,
            identifyingCharacteristics = doc.getString("identifyingCharacteristics"),
            cloudImagePath = doc.getString("cloudImagePath"),
            reward = doc.getString("reward"),
            ownerId = ownerId,
            reportedAtEpochMillis = doc.getLong("reportedAtEpochMillis") ?: 0L,
            updatedAtEpochMillis = doc.getLong("updatedAtEpochMillis") ?: 0L,
            isDeleted = doc.getBoolean("isDeleted") ?: false,
        )
    }
}

class FirestoreRecoveryRequestDataSourceImpl(
    private val firestore: FirebaseFirestore,
) : CloudRecoveryRequestDataSource {

    override fun observeRequestsForUser(uid: String): Flow<List<CloudRecoveryRequestDto>> {
        val collection = firestore.collection(FirestoreCollections.RECOVERY_REQUESTS)
        // Query requesterId and reporterId separately so Firestore security rules can
        // statically validate each list query against resource.data.requesterId / reporterId.
        return combineRecoveryRequestStreams(
            requesterStream = observeRequestQueryMap(collection.whereEqualTo("requesterId", uid)),
            reporterStream = observeRequestQueryMap(collection.whereEqualTo("reporterId", uid)),
        )
    }

    override suspend fun fetchRequestsForUser(uid: String): Result<List<CloudRecoveryRequestDto>> = runCatching {
        val collection = firestore.collection(FirestoreCollections.RECOVERY_REQUESTS)
        coroutineScope {
            val requesterDeferred = async {
                toRequestMap(collection.whereEqualTo("requesterId", uid).get().await())
            }
            val reporterDeferred = async {
                toRequestMap(collection.whereEqualTo("reporterId", uid).get().await())
            }
            mergeRecoveryRequestMaps(requesterDeferred.await(), reporterDeferred.await())
        }
    }

    private fun observeRequestQueryMap(query: Query): Flow<Map<String, CloudRecoveryRequestDto>> = callbackFlow {
        val registration = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            trySend(toRequestMap(snapshot))
        }
        awaitClose { registration.remove() }
    }

    private fun toRequestMap(snapshot: QuerySnapshot?): Map<String, CloudRecoveryRequestDto> {
        val documents = snapshot?.documents ?: return emptyMap()
        val byDocId = LinkedHashMap<String, CloudRecoveryRequestDto>(documents.size)
        for (doc in documents) {
            val dto = toRequestDto(doc) ?: continue
            byDocId[doc.id] = dto
        }
        return byDocId
    }

    override suspend fun upsertRequest(request: CloudRecoveryRequestDto): Result<Unit> = runCatching {
        val payload = hashMapOf(
            "cloudId" to request.cloudId,
            "itemCloudId" to request.itemCloudId,
            "requesterId" to request.requesterId,
            "reporterId" to request.reporterId,
            "participants" to listOf(request.requesterId, request.reporterId),
            "message" to request.message,
            "privateVerificationDetails" to request.privateVerificationDetails,
            "additionalNote" to request.additionalNote,
            "status" to request.status,
            "reporterConfirmedRecovery" to request.reporterConfirmedRecovery,
            "requesterAcknowledgedRecovery" to request.requesterAcknowledgedRecovery,
            "createdAtEpochMillis" to request.createdAtEpochMillis,
            "updatedAtEpochMillis" to request.updatedAtEpochMillis,
            "serverUpdatedAt" to FieldValue.serverTimestamp(),
        )
        firestore.collection(FirestoreCollections.RECOVERY_REQUESTS)
            .document(request.cloudId)
            .set(payload, SetOptions.merge())
            .await()
        Unit
    }

    private fun toRequestDto(doc: DocumentSnapshot): CloudRecoveryRequestDto? {
        val itemCloudId = doc.getString("itemCloudId") ?: return null
        val requesterId = doc.getString("requesterId") ?: return null
        val reporterId = doc.getString("reporterId") ?: return null
        return CloudRecoveryRequestDto(
            cloudId = doc.getString("cloudId") ?: doc.id,
            itemCloudId = itemCloudId,
            requesterId = requesterId,
            reporterId = reporterId,
            message = doc.getString("message").orEmpty(),
            privateVerificationDetails = doc.getString("privateVerificationDetails").orEmpty(),
            additionalNote = doc.getString("additionalNote"),
            status = doc.getString("status") ?: "PENDING",
            reporterConfirmedRecovery = doc.getBoolean("reporterConfirmedRecovery") ?: false,
            requesterAcknowledgedRecovery = doc.getBoolean("requesterAcknowledgedRecovery") ?: false,
            createdAtEpochMillis = doc.getLong("createdAtEpochMillis") ?: 0L,
            updatedAtEpochMillis = doc.getLong("updatedAtEpochMillis") ?: 0L,
        )
    }
}

internal fun combineRecoveryRequestStreams(
    requesterStream: Flow<Map<String, CloudRecoveryRequestDto>>,
    reporterStream: Flow<Map<String, CloudRecoveryRequestDto>>,
): Flow<List<CloudRecoveryRequestDto>> = combine(requesterStream, reporterStream, ::mergeRecoveryRequestMaps)

internal fun mergeRecoveryRequestMaps(
    requesterByDocId: Map<String, CloudRecoveryRequestDto>,
    reporterByDocId: Map<String, CloudRecoveryRequestDto>,
): List<CloudRecoveryRequestDto> {
    val merged = LinkedHashMap<String, CloudRecoveryRequestDto>(
        requesterByDocId.size + reporterByDocId.size,
    )
    for ((docId, dto) in requesterByDocId) {
        merged[docId] = dto
    }
    for ((docId, dto) in reporterByDocId) {
        val existing = merged[docId]
        if (existing == null || dto.updatedAtEpochMillis >= existing.updatedAtEpochMillis) {
            merged[docId] = dto
        }
    }
    return merged.values.sortedWith(
        compareByDescending<CloudRecoveryRequestDto> { it.updatedAtEpochMillis }
            .thenBy { it.cloudId },
    )
}

class FirestoreNotificationDataSourceImpl(
    private val firestore: FirebaseFirestore,
) : CloudNotificationDataSource {

    override fun observeNotificationsForUser(uid: String): Flow<List<CloudNotificationDto>> = callbackFlow {
        val registration = firestore.collection(FirestoreCollections.USERS)
            .document(uid)
            .collection(FirestoreCollections.NOTIFICATIONS)
            .orderBy("createdAtEpochMillis", Query.Direction.DESCENDING)
            .limit(100)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { toNotificationDto(uid, it) }.orEmpty()
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    override suspend fun fetchNotificationsForUser(uid: String): Result<List<CloudNotificationDto>> = runCatching {
        val snapshot = firestore.collection(FirestoreCollections.USERS)
            .document(uid)
            .collection(FirestoreCollections.NOTIFICATIONS)
            .orderBy("createdAtEpochMillis", Query.Direction.DESCENDING)
            .limit(100)
            .get()
            .await()
        snapshot.documents.mapNotNull { toNotificationDto(uid, it) }
    }

    override suspend fun upsertNotification(notification: CloudNotificationDto): Result<Unit> = runCatching {
        val payload = hashMapOf(
            "cloudId" to notification.cloudId,
            "recipientId" to notification.recipientId,
            "relatedReportCloudId" to notification.relatedReportCloudId,
            "relatedRequestCloudId" to notification.relatedRequestCloudId,
            "relatedMatchPairKey" to notification.relatedMatchPairKey,
            "destination" to notification.destination,
            "eventKey" to notification.eventKey,
            "type" to notification.type,
            "title" to notification.title,
            "message" to notification.message,
            "isUnread" to notification.isUnread,
            "createdAtEpochMillis" to notification.createdAtEpochMillis,
        )
        firestore.collection(FirestoreCollections.USERS)
            .document(notification.recipientId)
            .collection(FirestoreCollections.NOTIFICATIONS)
            .document(notification.cloudId)
            .set(payload, SetOptions.merge())
            .await()
        Unit
    }

    override suspend fun markAsRead(recipientId: String, cloudId: String): Result<Unit> = runCatching {
        firestore.collection(FirestoreCollections.USERS)
            .document(recipientId)
            .collection(FirestoreCollections.NOTIFICATIONS)
            .document(cloudId)
            .update("isUnread", false)
            .await()
        Unit
    }

    override suspend fun markAllAsRead(recipientId: String): Result<Unit> = runCatching {
        val col = firestore.collection(FirestoreCollections.USERS)
            .document(recipientId)
            .collection(FirestoreCollections.NOTIFICATIONS)
        val unread = col.whereEqualTo("isUnread", true).get().await()
        if (!unread.isEmpty) {
            unread.documents.chunked(BATCH_WRITE_LIMIT).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { batch.update(it.reference, "isUnread", false) }
                batch.commit().await()
            }
        }
        Unit
    }

    override suspend fun clearAll(recipientId: String): Result<Unit> = runCatching {
        val col = firestore.collection(FirestoreCollections.USERS)
            .document(recipientId)
            .collection(FirestoreCollections.NOTIFICATIONS)
        val docs = col.get().await()
        if (!docs.isEmpty) {
            docs.documents.chunked(BATCH_WRITE_LIMIT).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
        }
        Unit
    }

    private companion object {
        const val BATCH_WRITE_LIMIT = 450
    }

    private fun toNotificationDto(uid: String, doc: DocumentSnapshot): CloudNotificationDto? {
        val title = doc.getString("title") ?: return null
        return CloudNotificationDto(
            cloudId = doc.getString("cloudId") ?: doc.id,
            recipientId = doc.getString("recipientId") ?: uid,
            relatedReportCloudId = doc.getString("relatedReportCloudId"),
            relatedRequestCloudId = doc.getString("relatedRequestCloudId"),
            relatedMatchPairKey = doc.getString("relatedMatchPairKey"),
            destination = doc.getString("destination"),
            eventKey = doc.getString("eventKey"),
            type = doc.getString("type") ?: "NEW_RECOVERY_REQUEST",
            title = title,
            message = doc.getString("message").orEmpty(),
            isUnread = doc.getBoolean("isUnread") ?: true,
            createdAtEpochMillis = doc.getLong("createdAtEpochMillis") ?: 0L,
        )
    }
}

class FirestoreMatchPreferenceDataSourceImpl(
    private val firestore: FirebaseFirestore,
) : CloudMatchPreferenceDataSource {

    override fun observeDismissedPairs(uid: String): Flow<Set<String>> = callbackFlow {
        val registration = firestore.collection(FirestoreCollections.USERS)
            .document(uid)
            .collection(FirestoreCollections.MATCH_PREFERENCES)
            .whereEqualTo("dismissed", true)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val keys = snapshot?.documents?.mapNotNull { it.getString("pairKey") ?: it.id }?.toSet().orEmpty()
                trySend(keys)
            }
        awaitClose { registration.remove() }
    }

    override suspend fun setDismissedPair(
        uid: String,
        pairKey: String,
        updatedAtEpochMillis: Long,
    ): Result<Unit> = runCatching {
        val docId = pairKey.replace(":", "_")
        firestore.collection(FirestoreCollections.USERS)
            .document(uid)
            .collection(FirestoreCollections.MATCH_PREFERENCES)
            .document(docId)
            .set(
                mapOf(
                    "pairKey" to pairKey,
                    "dismissed" to true,
                    "updatedAtEpochMillis" to updatedAtEpochMillis,
                ),
                SetOptions.merge(),
            )
            .await()
        Unit
    }
}

package com.findit.app.data.mapper

import com.findit.app.data.local.entity.ReportEntity
import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.Report
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.ReportStatus
import com.findit.app.domain.model.SyncState

fun ReportEntity.toDomain(): Report {
    return Report(
        id = id,
        title = title,
        description = description,
        category = ItemCategory.fromStorageName(category),
        kind = ReportKind.valueOf(kind),
        status = ReportStatus.valueOf(status),
        location = location,
        eventDateEpochMillis = eventDateEpochMillis,
        identifyingCharacteristics = identifyingCharacteristics,
        imageUri = imageUri,
        reward = reward,
        ownerId = ownerId,
        reportedAtEpochMillis = reportedAtEpochMillis,
        updatedAtEpochMillis = updatedAtEpochMillis,
        cloudId = cloudId,
        cloudImagePath = cloudImagePath,
        syncState = SyncState.fromStorageName(syncState),
        isDeletedLocally = isDeletedLocally,
    )
}

fun Report.toEntity(): ReportEntity {
    return ReportEntity(
        id = id,
        title = title,
        description = description,
        category = category.name,
        kind = kind.name,
        status = status.name,
        location = location,
        eventDateEpochMillis = eventDateEpochMillis,
        identifyingCharacteristics = identifyingCharacteristics,
        imageUri = imageUri,
        reward = reward,
        ownerId = ownerId,
        reportedAtEpochMillis = reportedAtEpochMillis,
        updatedAtEpochMillis = updatedAtEpochMillis,
        cloudId = cloudId,
        cloudImagePath = cloudImagePath,
        syncState = syncState.name,
        isDeletedLocally = isDeletedLocally,
    )
}

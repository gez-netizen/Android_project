package com.findit.app.domain.model

/**
 * A lost or found item report. [id] stays 0 until Room assigns one.
 */
data class Report(
    val id: Long = 0,
    val title: String,
    val description: String,
    val category: ItemCategory = ItemCategory.OTHER,
    val kind: ReportKind,
    val status: ReportStatus = ReportStatus.OPEN,
    val location: String,
    val eventDateEpochMillis: Long,
    val identifyingCharacteristics: String? = null,
    val imageUri: String? = null,
    val reward: String? = null,
    val ownerId: String = GUEST_DEMO_USER_ID,
    val reportedAtEpochMillis: Long,
    val updatedAtEpochMillis: Long = reportedAtEpochMillis,
    val cloudId: String? = null,
    val cloudImagePath: String? = null,
    val syncState: SyncState = SyncState.PENDING_UPLOAD,
    val isDeletedLocally: Boolean = false,
) {
    val isImageLocalOnly: Boolean
        get() = !imageUri.isNullOrBlank() && cloudImagePath.isNullOrBlank()
}

/** Whether the person is missing an item or has found one. */
enum class ReportKind(val label: String) {
    LOST("Lost"),
    FOUND("Found"),
}

/** Open reports still need attention. Resolved reports are finished. */
enum class ReportStatus(val label: String) {
    OPEN("Open"),
    RESOLVED("Resolved"),
}

/** High-level item categories for Lost & Found reports. */
enum class ItemCategory(val label: String) {
    ELECTRONICS("Electronics"),
    STUDENT_ID("Student ID"),
    WALLET("Wallet"),
    KEYS("Keys"),
    BOOKS("Books"),
    BAGS("Bags"),
    ACCESSORIES("Accessories"),
    CLOTHING("Clothing"),
    OTHER("Other"),
    ;

    companion object {
        fun fromStorageName(raw: String?): ItemCategory {
            return entries.firstOrNull { it.name == raw } ?: OTHER
        }
    }
}

const val GUEST_DEMO_USER_ID = "guest_demo_user"

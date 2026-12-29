package com.findit.app.domain.model

enum class MatchLevel(val label: String) {
    STRONG("Strong Match"),
    POSSIBLE("Possible Match"),
    LOW("Low Confidence"),
    ;

    companion object {
        fun fromStorageName(raw: String?): MatchLevel {
            return entries.firstOrNull { it.name == raw } ?: LOW
        }
    }
}

data class MatchScoringConfig(
    val minimumDisplayScore: Int = 30,
    val notificationMinScore: Int = 45,
    val strongMatchMinScore: Int = 70,
    val possibleMatchMinScore: Int = 45,
)

/**
 * Explainable match suggestion pairing an OPEN [lostReport] and an OPEN [foundReport].
 * A match is strictly a suggestion and never proves ownership.
 */
data class ReportMatchCandidate(
    val id: Long = 0L,
    val lostReport: Report,
    val foundReport: Report,
    val score: Int,
    val level: MatchLevel,
    val reasons: List<String>,
    val isDismissedForCurrentUser: Boolean = false,
    val createdAtEpochMillis: Long = 0L,
    val updatedAtEpochMillis: Long = createdAtEpochMillis,
) {
    val pairKey: String
        get() = "${lostReport.id}:${foundReport.id}"

    fun userOwnedReport(currentUserId: String): Report? = when (currentUserId) {
        lostReport.ownerId -> lostReport
        foundReport.ownerId -> foundReport
        else -> null
    }

    fun counterpartReport(currentUserId: String): Report? = when (currentUserId) {
        lostReport.ownerId -> foundReport
        foundReport.ownerId -> lostReport
        else -> null
    }
}

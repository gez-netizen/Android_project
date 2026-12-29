package com.findit.app.presentation.matches

import com.findit.app.domain.model.MatchLevel
import com.findit.app.domain.model.RecoveryRequest
import com.findit.app.domain.model.Report
import com.findit.app.domain.model.ReportMatchCandidate
import com.findit.app.domain.model.ReportStatus

enum class MatchFilter(val label: String) {
    ALL("All"),
    STRONG("Strong"),
    POSSIBLE("Possible"),
}

data class PotentialMatchItem(
    val match: ReportMatchCandidate,
    val isCurrentUserLostOwner: Boolean,
    val userReport: Report,
    val counterpartReport: Report,
    val activeRecoveryRequest: RecoveryRequest? = null,
) {
    val canRequestRecovery: Boolean
        get() = counterpartReport.status == ReportStatus.OPEN &&
            counterpartReport.ownerId != userReport.ownerId &&
            activeRecoveryRequest == null
}

data class PotentialMatchesUiState(
    val items: List<PotentialMatchItem> = emptyList(),
    val selectedFilter: MatchFilter = MatchFilter.ALL,
    val highlightedMatchId: Long? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
) {
    val filteredItems: List<PotentialMatchItem>
        get() = when (selectedFilter) {
            MatchFilter.ALL -> items
            MatchFilter.STRONG -> items.filter { it.match.level == MatchLevel.STRONG }
            MatchFilter.POSSIBLE -> items.filter { it.match.level == MatchLevel.POSSIBLE }
        }

    val strongCount: Int
        get() = items.count { it.match.level == MatchLevel.STRONG }

    val possibleCount: Int
        get() = items.count { it.match.level == MatchLevel.POSSIBLE }
}

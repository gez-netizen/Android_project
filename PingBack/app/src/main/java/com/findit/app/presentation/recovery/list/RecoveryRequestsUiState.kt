package com.findit.app.presentation.recovery.list

import com.findit.app.domain.model.RecoveryRequestWithItem

enum class RecoveryRequestsTab(val label: String) {
    SUBMITTED("Submitted"),
    INCOMING("Incoming"),
}

data class RecoveryRequestsUiState(
    val selectedTab: RecoveryRequestsTab = RecoveryRequestsTab.SUBMITTED,
    val submittedRequests: List<RecoveryRequestWithItem> = emptyList(),
    val incomingRequests: List<RecoveryRequestWithItem> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
) {
    val activeList: List<RecoveryRequestWithItem>
        get() = when (selectedTab) {
            RecoveryRequestsTab.SUBMITTED -> submittedRequests
            RecoveryRequestsTab.INCOMING -> incomingRequests
        }
}

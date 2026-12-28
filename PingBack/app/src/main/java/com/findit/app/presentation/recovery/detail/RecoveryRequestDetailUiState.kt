package com.findit.app.presentation.recovery.detail

import com.findit.app.domain.model.RecoveryRequestWithItem

data class RecoveryRequestDetailUiState(
    val detail: RecoveryRequestWithItem? = null,
    val activeUserId: String = "",
    val isLoading: Boolean = true,
    val isMutating: Boolean = false,
    val actionError: String? = null,
    val statusMessage: String? = null,
) {
    val isReporter: Boolean
        get() = detail?.request?.reporterId == activeUserId

    val isRequester: Boolean
        get() = detail?.request?.requesterId == activeUserId

    val isAuthorizedParticipant: Boolean
        get() = isReporter || isRequester
}

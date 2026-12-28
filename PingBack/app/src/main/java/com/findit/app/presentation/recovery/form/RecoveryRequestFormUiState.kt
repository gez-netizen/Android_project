package com.findit.app.presentation.recovery.form

import com.findit.app.domain.model.Report

data class RecoveryRequestFormUiState(
    val report: Report? = null,
    val explanation: String = "",
    val privateVerificationDetails: String = "",
    val additionalNote: String = "",
    val explanationError: String? = null,
    val verificationError: String? = null,
    val isLoading: Boolean = true,
    val isSubmitting: Boolean = false,
    val eligibilityError: String? = null,
    val submitError: String? = null,
    val successMessage: String? = null,
)

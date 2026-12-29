package com.findit.app.presentation.reportform

import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.ReportKind
import com.findit.app.presentation.util.todayStartEpochMillis

data class ReportFormUiState(
    val isEditMode: Boolean = false,
    val editingReportId: Long? = null,
    val kind: ReportKind = ReportKind.LOST,
    val title: String = "",
    val category: ItemCategory = ItemCategory.ELECTRONICS,
    val description: String = "",
    val location: String = "",
    val eventDateEpochMillis: Long = todayStartEpochMillis(),
    val identifyingCharacteristics: String = "",
    val imageUri: String? = null,
    val reward: String = "",
    val titleError: String? = null,
    val descriptionError: String? = null,
    val locationError: String? = null,
    val eventDateError: String? = null,
    val isLoadingReport: Boolean = false,
    val isSubmitting: Boolean = false,
    val authorizationError: String? = null,
    val submitError: String? = null,
    val submissionSuccessMessage: String? = null,
)

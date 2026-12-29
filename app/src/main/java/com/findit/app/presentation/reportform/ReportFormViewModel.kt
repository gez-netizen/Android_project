package com.findit.app.presentation.reportform

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.Report
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.ReportStatus
import com.findit.app.domain.repository.MatchRepository
import com.findit.app.domain.repository.ReportImageStorage
import com.findit.app.domain.repository.ReportRepository
import com.findit.app.domain.repository.SyncCoordinator
import com.findit.app.domain.repository.UserPreferencesRepository
import com.findit.app.presentation.util.todayStartEpochMillis
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ReportFormViewModel(
    initialKind: ReportKind,
    private val editReportId: Long?,
    private val reportRepository: ReportRepository,
    private val reportImageStorage: ReportImageStorage,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val matchRepository: MatchRepository? = null,
    private val syncCoordinator: SyncCoordinator? = null,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

    private var originalReport: Report? = null

    private val _uiState = MutableStateFlow(
        ReportFormUiState(
            isEditMode = editReportId != null,
            editingReportId = editReportId,
            kind = initialKind,
            isLoadingReport = editReportId != null,
        ),
    )
    val uiState: StateFlow<ReportFormUiState> = _uiState.asStateFlow()

    init {
        if (editReportId != null) {
            loadReportForEditing(editReportId)
        }
    }

    private fun loadReportForEditing(reportId: Long) {
        viewModelScope.launch {
            try {
                val currentUserId = userPreferencesRepository.preferences.value.activeUserId
                val report = reportRepository.getReportById(reportId)
                when {
                    report == null -> {
                        _uiState.update {
                            it.copy(
                                isLoadingReport = false,
                                authorizationError = "This report could not be found.",
                            )
                        }
                    }
                    currentUserId.isBlank() || report.ownerId != currentUserId -> {
                        _uiState.update {
                            it.copy(
                                isLoadingReport = false,
                                authorizationError = "You do not have permission to edit another user's report.",
                            )
                        }
                    }
                    else -> {
                        originalReport = report
                        _uiState.update {
                            it.copy(
                                isEditMode = true,
                                editingReportId = report.id,
                                kind = report.kind,
                                title = report.title,
                                category = report.category,
                                description = report.description,
                                location = report.location,
                                eventDateEpochMillis = report.eventDateEpochMillis,
                                identifyingCharacteristics = report.identifyingCharacteristics.orEmpty(),
                                imageUri = report.imageUri,
                                reward = report.reward.orEmpty(),
                                isLoadingReport = false,
                                authorizationError = null,
                                submitError = null,
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingReport = false,
                        submitError = e.message ?: "Failed to load report details.",
                    )
                }
            }
        }
    }

    fun onTitleChange(value: String) {
        _uiState.update { it.copy(title = value, titleError = null, submitError = null) }
    }

    fun onCategoryChange(category: ItemCategory) {
        _uiState.update { it.copy(category = category, submitError = null) }
    }

    fun onDescriptionChange(value: String) {
        _uiState.update { it.copy(description = value, descriptionError = null, submitError = null) }
    }

    fun onLocationChange(value: String) {
        _uiState.update { it.copy(location = value, locationError = null, submitError = null) }
    }

    fun onEventDateChange(epochMillis: Long) {
        _uiState.update { it.copy(eventDateEpochMillis = epochMillis, eventDateError = null, submitError = null) }
    }

    fun onCharacteristicsChange(value: String) {
        _uiState.update { it.copy(identifyingCharacteristics = value, submitError = null) }
    }

    fun onRewardChange(value: String) {
        _uiState.update { it.copy(reward = value, submitError = null) }
    }

    fun onImageSelected(uriString: String?) {
        _uiState.update { it.copy(imageUri = uriString, submitError = null) }
    }

    fun onRemoveImage() {
        _uiState.update { it.copy(imageUri = null, submitError = null) }
    }

    fun dismissError() {
        _uiState.update { it.copy(submitError = null) }
    }

    fun submit() {
        val current = _uiState.value
        if (current.isSubmitting || current.isLoadingReport || current.authorizationError != null) return

        val activeUserId = userPreferencesRepository.preferences.value.activeUserId
        if (activeUserId.isBlank()) {
            _uiState.update { it.copy(submitError = "Please sign in to submit a report.") }
            return
        }

        val trimmedTitle = current.title.trim()
        val trimmedDescription = current.description.trim()
        val trimmedLocation = current.location.trim()

        val titleError = when {
            trimmedTitle.isEmpty() -> "Item title is required."
            trimmedTitle.length < 3 -> "Title must be at least 3 characters."
            else -> null
        }
        val descriptionError = when {
            trimmedDescription.isEmpty() -> "Description is required."
            trimmedDescription.length < 10 -> "Please add at least 10 characters describing the item."
            else -> null
        }
        val locationError = when {
            trimmedLocation.isEmpty() -> "Location is required."
            trimmedLocation.length < 2 -> "Please enter a valid location."
            else -> null
        }
        val eventDateError = if (current.eventDateEpochMillis > todayStartEpochMillis() + ONE_DAY_MILLIS - 1L) {
            "Event date cannot be in the future."
        } else {
            null
        }

        if (titleError != null || descriptionError != null || locationError != null || eventDateError != null) {
            _uiState.update {
                it.copy(
                    titleError = titleError,
                    descriptionError = descriptionError,
                    locationError = locationError,
                    eventDateError = eventDateError,
                )
            }
            return
        }

        _uiState.update { it.copy(isSubmitting = true, submitError = null) }

        viewModelScope.launch {
            try {
                val previousImage = originalReport?.imageUri
                val selectedImage = current.imageUri
                val persistedImage = when {
                    selectedImage.isNullOrBlank() -> null
                    selectedImage == previousImage -> previousImage
                    else -> {
                        val imageResult = reportImageStorage.persistImage(selectedImage)
                        if (imageResult.isFailure) {
                            _uiState.update {
                                it.copy(
                                    isSubmitting = false,
                                    submitError = imageResult.exceptionOrNull()?.message
                                        ?: "Could not save the selected photo. Please try another image or remove it.",
                                )
                            }
                            return@launch
                        }
                        imageResult.getOrNull()
                    }
                }

                val now = nowProvider()
                val cleanedCharacteristics = current.identifyingCharacteristics.trim().ifEmpty { null }
                val cleanedReward = if (current.kind == ReportKind.LOST) {
                    current.reward.trim().ifEmpty { null }
                } else {
                    null
                }

                val existing = originalReport
                if (existing != null) {
                    val updated = existing.copy(
                        title = trimmedTitle,
                        description = trimmedDescription,
                        category = current.category,
                        location = trimmedLocation,
                        eventDateEpochMillis = current.eventDateEpochMillis,
                        identifyingCharacteristics = cleanedCharacteristics,
                        imageUri = persistedImage,
                        reward = cleanedReward,
                        updatedAtEpochMillis = now,
                    )
                    val updateResult = reportRepository.updateReportForOwner(updated, activeUserId)
                    if (updateResult.isFailure) {
                        _uiState.update {
                            it.copy(
                                isSubmitting = false,
                                submitError = updateResult.exceptionOrNull()?.message
                                    ?: "Could not update this report.",
                            )
                        }
                        return@launch
                    }
                    if (!previousImage.isNullOrBlank() && previousImage != persistedImage) {
                        reportImageStorage.deleteImage(previousImage)
                    }
                    matchRepository?.recomputeMatchesForReport(updated.id, activeUserId)
                    syncCoordinator?.requestSync()
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            submissionSuccessMessage = "Report updated successfully",
                        )
                    }
                } else {
                    val newReport = Report(
                        title = trimmedTitle,
                        description = trimmedDescription,
                        category = current.category,
                        kind = current.kind,
                        status = ReportStatus.OPEN,
                        location = trimmedLocation,
                        eventDateEpochMillis = current.eventDateEpochMillis,
                        identifyingCharacteristics = cleanedCharacteristics,
                        imageUri = persistedImage,
                        reward = cleanedReward,
                        ownerId = activeUserId,
                        reportedAtEpochMillis = now,
                        updatedAtEpochMillis = now,
                    )
                    val newReportId = reportRepository.addReport(newReport)
                    matchRepository?.recomputeMatchesForReport(newReportId, activeUserId)
                    syncCoordinator?.requestSync()
                    val kindLabel = if (current.kind == ReportKind.LOST) "Lost" else "Found"
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            submissionSuccessMessage = "$kindLabel item report saved",
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        submitError = e.message ?: "Unable to save report to local database.",
                    )
                }
            }
        }
    }

    companion object {
        private const val ONE_DAY_MILLIS = 86_400_000L

        fun factory(
            initialKind: ReportKind,
            editReportId: Long?,
            reportRepository: ReportRepository,
            reportImageStorage: ReportImageStorage,
            userPreferencesRepository: UserPreferencesRepository,
            matchRepository: MatchRepository? = null,
            syncCoordinator: SyncCoordinator? = null,
        ): ViewModelProvider.Factory {
            return viewModelFactory {
                initializer {
                    ReportFormViewModel(
                        initialKind = initialKind,
                        editReportId = editReportId,
                        reportRepository = reportRepository,
                        reportImageStorage = reportImageStorage,
                        userPreferencesRepository = userPreferencesRepository,
                        matchRepository = matchRepository,
                        syncCoordinator = syncCoordinator,
                    )
                }
            }
        }
    }
}

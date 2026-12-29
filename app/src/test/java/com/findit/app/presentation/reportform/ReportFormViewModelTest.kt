package com.findit.app.presentation.reportform

import com.findit.app.data.repository.ReportRepositoryImpl
import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.ReportKind
import com.findit.app.fakes.FakeReportDao
import com.findit.app.fakes.FakeReportImageStorage
import com.findit.app.fakes.FakeUserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReportFormViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var repository: ReportRepositoryImpl
    private lateinit var imageStorage: FakeReportImageStorage
    private lateinit var prefsRepository: FakeUserPreferencesRepository

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        repository = ReportRepositoryImpl(FakeReportDao())
        imageStorage = FakeReportImageStorage()
        prefsRepository = FakeUserPreferencesRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun submitWithInvalidInputsPopulatesValidationErrorsAndDoesNotInsert() = runTest {
        val viewModel = ReportFormViewModel(
            initialKind = ReportKind.LOST,
            editReportId = null,
            reportRepository = repository,
            reportImageStorage = imageStorage,
            userPreferencesRepository = prefsRepository,
        )

        viewModel.onTitleChange("ab")
        viewModel.onDescriptionChange("short")
        viewModel.onLocationChange("")
        viewModel.onEventDateChange(System.currentTimeMillis() + 5 * 86_400_000L)

        viewModel.submit()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNotNull(state.titleError)
        assertNotNull(state.descriptionError)
        assertNotNull(state.locationError)
        assertNotNull(state.eventDateError)
        assertNull(state.submissionSuccessMessage)
        assertEquals(0, repository.observeReports().first().size)
    }

    @Test
    fun createLostAndEditReportPersistAndAvoidDuplicates() = runTest {
        val createVm = ReportFormViewModel(
            initialKind = ReportKind.LOST,
            editReportId = null,
            reportRepository = repository,
            reportImageStorage = imageStorage,
            userPreferencesRepository = prefsRepository,
            nowProvider = { 10_000L },
        )

        createVm.onTitleChange("Leather Wallet")
        createVm.onCategoryChange(ItemCategory.WALLET)
        createVm.onDescriptionChange("Brown bifold wallet with two transit cards inside.")
        createVm.onLocationChange("Shuttle Stop B")
        createVm.onRewardChange("$20")
        createVm.onImageSelected("content://media/picker/1")
        createVm.submit()
        advanceUntilIdle()

        assertNotNull(createVm.uiState.value.submissionSuccessMessage)
        val saved = repository.observeReports().first()
        assertEquals(1, saved.size)
        val savedId = saved.first().id
        val firstImagePath = saved.first().imageUri
        assertNotNull(firstImagePath)

        val editVm = ReportFormViewModel(
            initialKind = ReportKind.LOST,
            editReportId = savedId,
            reportRepository = repository,
            reportImageStorage = imageStorage,
            userPreferencesRepository = prefsRepository,
            nowProvider = { 20_000L },
        )
        advanceUntilIdle()

        assertEquals("Leather Wallet", editVm.uiState.value.title)
        editVm.onTitleChange("Brown Leather Wallet")
        editVm.onImageSelected("content://media/picker/2")
        editVm.submit()
        advanceUntilIdle()

        val updatedList = repository.observeReports().first()
        assertEquals(1, updatedList.size)
        assertEquals("Brown Leather Wallet", updatedList.first().title)
        assertEquals(listOf(firstImagePath), imageStorage.deletedPaths)
    }

    @Test
    fun imagePersistenceErrorSurfacesGracefullyWithoutSavingReport() = runTest {
        imageStorage.shouldFailPersist = true
        val viewModel = ReportFormViewModel(
            initialKind = ReportKind.FOUND,
            editReportId = null,
            reportRepository = repository,
            reportImageStorage = imageStorage,
            userPreferencesRepository = prefsRepository,
        )

        viewModel.onTitleChange("Student ID Card")
        viewModel.onCategoryChange(ItemCategory.STUDENT_ID)
        viewModel.onDescriptionChange("Found near the Student Union main entrance.")
        viewModel.onLocationChange("Student Union")
        viewModel.onImageSelected("content://media/broken")
        viewModel.submit()
        advanceUntilIdle()

        assertNotNull(viewModel.uiState.value.submitError)
        assertNull(viewModel.uiState.value.submissionSuccessMessage)
        assertEquals(0, repository.observeReports().first().size)
    }
}

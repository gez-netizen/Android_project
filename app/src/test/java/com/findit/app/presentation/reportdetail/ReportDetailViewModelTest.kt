package com.findit.app.presentation.reportdetail

import com.findit.app.data.repository.RecoveryRequestRepositoryImpl
import com.findit.app.data.repository.ReportRepositoryImpl
import com.findit.app.domain.model.GUEST_DEMO_USER_ID
import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.Report
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.ReportStatus
import com.findit.app.fakes.FakeNotificationDao
import com.findit.app.fakes.FakeRecoveryRequestDao
import com.findit.app.fakes.FakeReportDao
import com.findit.app.fakes.FakeReportImageStorage
import com.findit.app.fakes.FakeUserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReportDetailViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var reportDao: FakeReportDao
    private lateinit var reportRepository: ReportRepositoryImpl
    private lateinit var recoveryRequestRepository: RecoveryRequestRepositoryImpl
    private lateinit var imageStorage: FakeReportImageStorage
    private lateinit var prefsRepository: FakeUserPreferencesRepository

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        reportDao = FakeReportDao()
        reportRepository = ReportRepositoryImpl(reportDao)
        recoveryRequestRepository = RecoveryRequestRepositoryImpl(
            recoveryRequestDao = FakeRecoveryRequestDao(),
            reportDao = reportDao,
            notificationDao = FakeNotificationDao(),
        )
        imageStorage = FakeReportImageStorage()
        prefsRepository = FakeUserPreferencesRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun toggleResolvedReopenAndDeleteUpdateRepositoryAndImageStorage() = runTest {
        val id = reportRepository.addReport(
            Report(
                title = "Wireless Earbuds",
                description = "White charging case found on bench",
                category = ItemCategory.ELECTRONICS,
                kind = ReportKind.FOUND,
                status = ReportStatus.OPEN,
                location = "Quad Bench",
                eventDateEpochMillis = 1_000L,
                imageUri = "/local/earbuds.jpg",
                ownerId = GUEST_DEMO_USER_ID,
                reportedAtEpochMillis = 1_000L,
            ),
        )

        val viewModel = ReportDetailViewModel(
            reportId = id,
            reportRepository = reportRepository,
            recoveryRequestRepository = recoveryRequestRepository,
            reportImageStorage = imageStorage,
            userPreferencesRepository = prefsRepository,
        )
        val collectJob = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        assertEquals(ReportStatus.OPEN, viewModel.uiState.value.report?.status)

        viewModel.toggleResolvedStatus()
        advanceUntilIdle()
        assertEquals(ReportStatus.RESOLVED, viewModel.uiState.value.report?.status)

        viewModel.toggleResolvedStatus()
        advanceUntilIdle()
        assertEquals(ReportStatus.OPEN, viewModel.uiState.value.report?.status)

        viewModel.deleteReport()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isDeleted)
        assertTrue(reportRepository.observeReports().first().isEmpty())
        assertEquals(listOf("/local/earbuds.jpg"), imageStorage.deletedPaths)

        collectJob.cancel()
    }
}

package com.findit.app.presentation

import com.findit.app.data.repository.ReportRepositoryImpl
import com.findit.app.domain.model.GUEST_DEMO_USER_ID
import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.Report
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.ReportStatus
import com.findit.app.fakes.FakeReportDao
import com.findit.app.fakes.FakeUserPreferencesRepository
import com.findit.app.presentation.explore.ExploreViewModel
import com.findit.app.presentation.home.HomeViewModel
import com.findit.app.presentation.reports.MyReportsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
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
class IntegrationViewModelsTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var repository: ReportRepositoryImpl
    private lateinit var prefsRepository: FakeUserPreferencesRepository

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        repository = ReportRepositoryImpl(FakeReportDao())
        prefsRepository = FakeUserPreferencesRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun homeExploreAndMyReportsReactToDatabaseChangesAndFilters() = runTest {
        val homeVm = HomeViewModel(repository)
        val exploreVm = ExploreViewModel(repository)
        val myReportsVm = MyReportsViewModel(repository, prefsRepository)

        val homeJob = launch { homeVm.uiState.collect() }
        val exploreJob = launch { exploreVm.uiState.collect() }
        val reportsJob = launch { myReportsVm.uiState.collect() }
        advanceUntilIdle()

        // Empty state initially
        assertEquals(0, homeVm.uiState.value.openReportCount)
        assertTrue(homeVm.uiState.value.recentItems.isEmpty())
        assertTrue(exploreVm.uiState.value.items.isEmpty())
        assertTrue(myReportsVm.uiState.value.activeReports.isEmpty())

        // Insert reports
        repository.addReport(
            Report(
                title = "Blue Backpack",
                description = "Canvas backpack with laptop pocket",
                category = ItemCategory.BAGS,
                kind = ReportKind.LOST,
                status = ReportStatus.OPEN,
                location = "Library",
                eventDateEpochMillis = 1_000L,
                ownerId = GUEST_DEMO_USER_ID,
                reportedAtEpochMillis = 1_000L,
            ),
        )
        repository.addReport(
            Report(
                title = "Campus ID",
                description = "Student ID card found near cafeteria",
                category = ItemCategory.STUDENT_ID,
                kind = ReportKind.FOUND,
                status = ReportStatus.RESOLVED,
                location = "Cafeteria",
                eventDateEpochMillis = 2_000L,
                ownerId = "other_user",
                reportedAtEpochMillis = 2_000L,
            ),
        )
        advanceUntilIdle()

        // Home shows newest first and counts only OPEN reports
        assertEquals(1, homeVm.uiState.value.openReportCount)
        assertEquals(listOf("Campus ID", "Blue Backpack"), homeVm.uiState.value.recentItems.map { it.title })

        // Explore search & filters
        exploreVm.onSearchQueryChange("laptop")
        advanceUntilIdle()
        assertEquals(listOf("Blue Backpack"), exploreVm.uiState.value.items.map { it.title })

        exploreVm.clearFilters()
        exploreVm.onKindSelected(ReportKind.FOUND)
        exploreVm.onStatusSelected(ReportStatus.RESOLVED)
        exploreVm.onCategorySelected(ItemCategory.STUDENT_ID)
        advanceUntilIdle()
        assertEquals(listOf("Campus ID"), exploreVm.uiState.value.items.map { it.title })

        // My Reports shows only GUEST_DEMO_USER_ID reports
        assertEquals(1, myReportsVm.uiState.value.lostReports.size)
        assertEquals(0, myReportsVm.uiState.value.foundReports.size)
        assertEquals("Blue Backpack", myReportsVm.uiState.value.activeReports.first().title)

        homeJob.cancel()
        exploreJob.cancel()
        reportsJob.cancel()
    }
}

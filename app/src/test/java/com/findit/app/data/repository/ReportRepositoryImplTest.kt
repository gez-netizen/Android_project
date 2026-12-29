package com.findit.app.data.repository

import com.findit.app.data.local.entity.ReportEntity
import com.findit.app.data.mapper.toDomain
import com.findit.app.domain.model.GUEST_DEMO_USER_ID
import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.Report
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.ReportStatus
import com.findit.app.fakes.FakeReportDao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportRepositoryImplTest {

    private val dao = FakeReportDao()
    private val repository = ReportRepositoryImpl(dao)

    @Test
    fun insertObserveUpdateStatusAndDeleteWorkEndToEnd() = runTest {
        val insertedId = repository.addReport(
            Report(
                title = "Silver MacBook Pro",
                description = "Left in library study room 2B",
                category = ItemCategory.ELECTRONICS,
                kind = ReportKind.LOST,
                status = ReportStatus.OPEN,
                location = "Central Library",
                eventDateEpochMillis = 1_000L,
                identifyingCharacteristics = "Blue case",
                imageUri = "/local/img1.jpg",
                reward = "$25",
                ownerId = GUEST_DEMO_USER_ID,
                reportedAtEpochMillis = 2_000L,
            ),
        )

        val allAfterInsert = repository.observeReports().first()
        assertEquals(1, allAfterInsert.size)
        assertEquals(insertedId, allAfterInsert.first().id)

        val updated = allAfterInsert.first().copy(
            title = "Silver MacBook Pro 14",
            location = "Central Library Floor 2",
        )
        assertTrue(repository.updateReport(updated))

        val afterUpdate = repository.observeReports().first()
        assertEquals(1, afterUpdate.size)
        assertEquals("Silver MacBook Pro 14", afterUpdate.first().title)

        assertTrue(repository.updateReportStatus(insertedId, ReportStatus.RESOLVED))
        val resolved = repository.observeReportById(insertedId).first()
        assertNotNull(resolved)
        assertEquals(ReportStatus.RESOLVED, resolved?.status)

        assertTrue(repository.updateReportStatus(insertedId, ReportStatus.OPEN))
        val reopened = repository.observeReportById(insertedId).first()
        assertEquals(ReportStatus.OPEN, reopened?.status)

        assertTrue(repository.deleteReport(insertedId))
        assertNull(repository.observeReportById(insertedId).first())
        assertTrue(repository.observeReports().first().isEmpty())
    }

    @Test
    fun observeReportsByOwnerFiltersOutOtherUsers() = runTest {
        repository.addReport(
            Report(
                title = "My Keys",
                description = "Brass keys on blue ring",
                category = ItemCategory.KEYS,
                kind = ReportKind.LOST,
                location = "Gym",
                eventDateEpochMillis = 1_000L,
                ownerId = GUEST_DEMO_USER_ID,
                reportedAtEpochMillis = 1_000L,
            ),
        )
        repository.addReport(
            Report(
                title = "Someone Else Jacket",
                description = "Black winter jacket",
                category = ItemCategory.CLOTHING,
                kind = ReportKind.FOUND,
                location = "Cafeteria",
                eventDateEpochMillis = 2_000L,
                ownerId = "other_user",
                reportedAtEpochMillis = 2_000L,
            ),
        )

        val ownReports = repository.observeReportsByOwner(GUEST_DEMO_USER_ID).first()
        assertEquals(1, ownReports.size)
        assertEquals("My Keys", ownReports.first().title)
    }

    @Test
    fun mapperFallsBackToOtherForUnknownCategory() {
        val entity = ReportEntity(
            id = 5L,
            title = "Mystery Box",
            description = "Small cardboard box",
            category = "UNKNOWN_FUTURE_CATEGORY",
            kind = ReportKind.FOUND.name,
            status = ReportStatus.OPEN.name,
            location = "Lobby",
            eventDateEpochMillis = 1_000L,
            identifyingCharacteristics = null,
            imageUri = null,
            reward = null,
            ownerId = GUEST_DEMO_USER_ID,
            reportedAtEpochMillis = 1_000L,
            updatedAtEpochMillis = 1_000L,
        )

        assertEquals(ItemCategory.OTHER, entity.toDomain().category)
    }
}

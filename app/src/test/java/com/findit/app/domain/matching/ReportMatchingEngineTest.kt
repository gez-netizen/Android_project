package com.findit.app.domain.matching

import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.MatchLevel
import com.findit.app.domain.model.Report
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.ReportStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportMatchingEngineTest {

    private val engine = ReportMatchingEngine()
    private val dayMillis = 86_400_000L
    private val baseTime = 1_700_000_000_000L

    private fun report(
        id: Long,
        kind: ReportKind,
        title: String,
        description: String,
        category: ItemCategory = ItemCategory.ELECTRONICS,
        status: ReportStatus = ReportStatus.OPEN,
        location: String = "Central Library",
        eventDate: Long = baseTime,
        characteristics: String? = null,
        ownerId: String = if (kind == ReportKind.LOST) "user_lost" else "user_found",
    ): Report = Report(
        id = id,
        title = title,
        description = description,
        category = category,
        kind = kind,
        status = status,
        location = location,
        eventDateEpochMillis = eventDate,
        identifyingCharacteristics = characteristics,
        ownerId = ownerId,
        reportedAtEpochMillis = eventDate,
    )

    @Test
    fun strongMatchWithCategoryTitleTraitsColorBrandLocationAndDateProximity() {
        val lost = report(
            id = 1L,
            kind = ReportKind.LOST,
            title = "Silver MacBook Air 13",
            description = "Apple laptop in charcoal padded sleeve with USB adapter.",
            category = ItemCategory.ELECTRONICS,
            location = "Central Library 2nd Floor",
            eventDate = baseTime,
            characteristics = "Blue mountain sticker near hinge",
        )
        val found = report(
            id = 2L,
            kind = ReportKind.FOUND,
            title = "Apple MacBook Air Silver",
            description = "Found laptop inside charcoal sleeve near study tables.",
            category = ItemCategory.ELECTRONICS,
            location = "Library Desk",
            eventDate = baseTime + dayMillis,
            characteristics = "Mountain sticker on hinge",
        )

        val match = engine.scorePair(lost, found)
        assertNotNull(match)
        assertEquals(MatchLevel.STRONG, match!!.level)
        assertTrue("Expected >= 70 but was ${match.score}", match.score >= 70)
        assertTrue(match.reasons.any { it.contains("Same category", ignoreCase = true) })
        assertTrue(match.reasons.any { it.contains("title", ignoreCase = true) })
        assertTrue(match.reasons.any { it.contains("identifying", ignoreCase = true) })
    }

    @Test
    fun sameCategoryAndSimilarDescriptionProducePossibleOrStrongMatch() {
        val lost = report(
            id = 1L,
            kind = ReportKind.LOST,
            title = "Leather Bifold Wallet",
            description = "Brown leather wallet containing metro card and receipts.",
            category = ItemCategory.WALLET,
            location = "Student Union",
            eventDate = baseTime,
        )
        val found = report(
            id = 2L,
            kind = ReportKind.FOUND,
            title = "Found Card Holder",
            description = "Brown leather wallet turned in with transit metro card.",
            category = ItemCategory.WALLET,
            location = "Cafeteria",
            eventDate = baseTime + 2 * dayMillis,
        )

        val match = engine.scorePair(lost, found)
        assertNotNull(match)
        assertTrue(match!!.level == MatchLevel.POSSIBLE || match.level == MatchLevel.STRONG)
    }

    @Test
    fun unrelatedDifferentCategoriesAreFilteredOut() {
        val lost = report(
            id = 1L,
            kind = ReportKind.LOST,
            title = "Calculus Textbook",
            description = "Hardcover math book with yellow sticky notes.",
            category = ItemCategory.BOOKS,
            location = "Math Building",
            eventDate = baseTime,
        )
        val found = report(
            id = 2L,
            kind = ReportKind.FOUND,
            title = "Black Winter Umbrella",
            description = "Foldable umbrella left near entrance.",
            category = ItemCategory.ACCESSORIES,
            location = "Gym",
            eventDate = baseTime + 20 * dayMillis,
        )

        assertNull(engine.scorePair(lost, found))
    }

    @Test
    fun lowConfidenceMatchIsScoredWhenModerateOverlapMeetsDisplayThreshold() {
        val lost = report(
            id = 1L,
            kind = ReportKind.LOST,
            title = "Black Wireless Mouse",
            description = "Compact office device left after evening lab.",
            category = ItemCategory.ELECTRONICS,
            location = "North Lab",
            eventDate = baseTime,
        )
        val found = report(
            id = 2L,
            kind = ReportKind.FOUND,
            title = "Black Phone Charger",
            description = "Small adapter found on hallway bench.",
            category = ItemCategory.ELECTRONICS,
            location = "South Hall",
            eventDate = baseTime + dayMillis,
        )

        val match = engine.scorePair(lost, found)
        assertNotNull(match)
        assertEquals(MatchLevel.LOW, match!!.level)
        assertTrue(match.score in 30..44)
    }

    @Test
    fun dateProximityImprovesScoreComparedToDistantDates() {
        val lost = report(
            id = 1L,
            kind = ReportKind.LOST,
            title = "Blue HydroFlask Bottle",
            description = "Insulated metal bottle.",
            category = ItemCategory.ACCESSORIES,
            location = "Gym",
            eventDate = baseTime,
        )
        val nearFound = report(
            id = 2L,
            kind = ReportKind.FOUND,
            title = "Blue Bottle",
            description = "Metal water bottle.",
            category = ItemCategory.ACCESSORIES,
            location = "Track",
            eventDate = baseTime + dayMillis,
        )
        val farFound = nearFound.copy(id = 3L, eventDateEpochMillis = baseTime + 45 * dayMillis)

        val nearMatch = engine.scorePair(lost, nearFound)!!
        val farMatch = engine.scorePair(lost, farFound)!!
        assertTrue(nearMatch.score > farMatch.score)
    }

    @Test
    fun missingOptionalFieldsDoNotCrashAndStillAllowMatching() {
        val lost = report(
            id = 1L,
            kind = ReportKind.LOST,
            title = "Sony Headphones",
            description = "Black noise cancelling headphones in fabric pouch.",
            category = ItemCategory.ELECTRONICS,
            characteristics = null,
        )
        val found = report(
            id = 2L,
            kind = ReportKind.FOUND,
            title = "Sony Headphones",
            description = "Black headphones with fabric pouch.",
            category = ItemCategory.ELECTRONICS,
            characteristics = null,
        )

        val match = engine.scorePair(lost, found)
        assertNotNull(match)
        assertTrue(match!!.score >= 45)
    }

    @Test
    fun excludesSameOwnerSameKindAndResolvedReportsAndPreventsDuplicates() {
        val ownLost = report(
            id = 1L,
            kind = ReportKind.LOST,
            title = "AirPods Pro",
            description = "White wireless earbuds case.",
            ownerId = "same_user",
        )
        val ownFound = report(
            id = 2L,
            kind = ReportKind.FOUND,
            title = "AirPods Pro",
            description = "White wireless earbuds case.",
            ownerId = "same_user",
        )
        assertNull(engine.scorePair(ownLost, ownFound))

        val otherLost = ownLost.copy(id = 3L, ownerId = "user_a")
        val otherFound = ownFound.copy(id = 4L, ownerId = "user_b")
        val resolvedFound = otherFound.copy(id = 5L, status = ReportStatus.RESOLVED)

        assertNull(engine.scorePair(otherLost, resolvedFound))
        assertNull(engine.scorePair(ownLost, otherLost))

        val allMatches = engine.findAllMatches(listOf(otherLost, otherFound, resolvedFound))
        assertEquals(1, allMatches.size)
        assertEquals("3:4", allMatches.first().pairKey)
    }
}

package com.findit.app.domain.matching

import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.MatchLevel
import com.findit.app.domain.model.MatchScoringConfig
import com.findit.app.domain.model.Report
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.ReportMatchCandidate
import com.findit.app.domain.model.ReportStatus
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure Kotlin, deterministic matching engine that scores [ReportKind.LOST] and [ReportKind.FOUND]
 * reports using weighted, explainable criteria without external APIs or private user data.
 */
class ReportMatchingEngine(
    private val config: MatchScoringConfig = MatchScoringConfig(),
) {

    fun scorePair(
        first: Report,
        second: Report,
        nowEpochMillis: Long = System.currentTimeMillis(),
    ): ReportMatchCandidate? {
        if (first.id == second.id && first.id != 0L) return null
        if (first.status != ReportStatus.OPEN || second.status != ReportStatus.OPEN) return null
        if (first.ownerId.isBlank() || second.ownerId.isBlank()) return null
        if (first.ownerId == second.ownerId) return null

        val lostReport: Report
        val foundReport: Report
        when {
            first.kind == ReportKind.LOST && second.kind == ReportKind.FOUND -> {
                lostReport = first
                foundReport = second
            }
            first.kind == ReportKind.FOUND && second.kind == ReportKind.LOST -> {
                lostReport = second
                foundReport = first
            }
            else -> return null
        }

        val reasons = mutableListOf<String>()
        var totalScore = 0

        // 1. Category compatibility (up to 24 pts)
        val categoryScore = scoreCategory(lostReport.category, foundReport.category, reasons)
        totalScore += categoryScore

        // 2. Title keyword similarity + cross-title/description support (up to 28 pts)
        val lostTitleTokens = tokenize(lostReport.title)
        val foundTitleTokens = tokenize(foundReport.title)
        val lostDescTokens = tokenize(lostReport.description)
        val foundDescTokens = tokenize(foundReport.description)

        val directTitleOverlap = overlapSimilarity(lostTitleTokens, foundTitleTokens)
        val matchedTitleKeywords = lostTitleTokens.intersect(foundTitleTokens)
        var titleScore = (directTitleOverlap * 28.0).roundToInt()

        // Allow partial credit when title terms appear in the counterpart's description
        if (titleScore < 20) {
            val crossHits = (lostTitleTokens.intersect(foundDescTokens) + foundTitleTokens.intersect(lostDescTokens))
            if (crossHits.isNotEmpty()) {
                val crossBonus = min(8, crossHits.size * 4)
                titleScore = min(28, titleScore + crossBonus)
                if (matchedTitleKeywords.isEmpty()) {
                    reasons += "Item keywords appear in description: ${crossHits.take(3).joinToString(", ")}"
                }
            }
        }
        if (matchedTitleKeywords.isNotEmpty()) {
            reasons += "Matching title keywords: ${matchedTitleKeywords.take(3).joinToString(", ")}"
        }
        totalScore += titleScore

        // 3. Identifying characteristics similarity (up to 20 pts)
        val lostTraitsTokens = tokenize(lostReport.identifyingCharacteristics.orEmpty())
        val foundTraitsTokens = tokenize(foundReport.identifyingCharacteristics.orEmpty())
        val traitsScore = scoreIdentifyingTraits(
            lostTraits = lostTraitsTokens,
            foundTraits = foundTraitsTokens,
            lostPublicTextTokens = lostTitleTokens + lostDescTokens,
            foundPublicTextTokens = foundTitleTokens + foundDescTokens,
            reasons = reasons,
        )
        totalScore += traitsScore

        // 4. Description similarity + color / brand / model overlap (up to 16 pts)
        val descScore = scoreDescriptionAndAttributes(
            lostReport = lostReport,
            foundReport = foundReport,
            lostDescTokens = lostDescTokens,
            foundDescTokens = foundDescTokens,
            reasons = reasons,
        )
        totalScore += descScore

        // 5. Event date proximity & location overlap (up to 12 pts)
        val contextScore = scoreDateAndLocation(lostReport, foundReport, reasons)
        totalScore += contextScore

        val boundedScore = totalScore.coerceIn(0, 100)
        if (boundedScore < config.minimumDisplayScore) {
            return null
        }

        val level = when {
            boundedScore >= config.strongMatchMinScore -> MatchLevel.STRONG
            boundedScore >= config.possibleMatchMinScore -> MatchLevel.POSSIBLE
            else -> MatchLevel.LOW
        }

        return ReportMatchCandidate(
            lostReport = lostReport,
            foundReport = foundReport,
            score = boundedScore,
            level = level,
            reasons = reasons.distinct().ifEmpty { listOf("General similarity in report details") },
            createdAtEpochMillis = nowEpochMillis,
            updatedAtEpochMillis = nowEpochMillis,
        )
    }

    fun findMatchesForReport(
        target: Report,
        candidates: List<Report>,
        nowEpochMillis: Long = System.currentTimeMillis(),
    ): List<ReportMatchCandidate> {
        if (target.status != ReportStatus.OPEN) return emptyList()
        return candidates
            .asSequence()
            .filter { it.id != target.id && it.kind != target.kind }
            .mapNotNull { candidate -> scorePair(target, candidate, nowEpochMillis) }
            .sortedWith(compareByDescending<ReportMatchCandidate> { it.score }.thenByDescending { it.foundReport.reportedAtEpochMillis })
            .toList()
    }

    fun findAllMatches(
        reports: List<Report>,
        nowEpochMillis: Long = System.currentTimeMillis(),
    ): List<ReportMatchCandidate> {
        val openLost = reports.filter { it.kind == ReportKind.LOST && it.status == ReportStatus.OPEN }
        val openFound = reports.filter { it.kind == ReportKind.FOUND && it.status == ReportStatus.OPEN }

        val seenPairs = HashSet<String>()
        val results = mutableListOf<ReportMatchCandidate>()

        for (lost in openLost) {
            for (found in openFound) {
                val pairKey = "${lost.id}:${found.id}"
                if (!seenPairs.add(pairKey)) continue
                scorePair(lost, found, nowEpochMillis)?.let(results::add)
            }
        }
        return results.sortedByDescending { it.score }
    }

    private fun scoreCategory(
        lostCategory: ItemCategory,
        foundCategory: ItemCategory,
        reasons: MutableList<String>,
    ): Int {
        return when {
            lostCategory == foundCategory && lostCategory != ItemCategory.OTHER -> {
                reasons += "Same category (${lostCategory.label})"
                24
            }
            lostCategory == foundCategory -> {
                reasons += "Both listed under Other"
                14
            }
            areRelatedCategories(lostCategory, foundCategory) -> {
                reasons += "Related categories (${lostCategory.label} & ${foundCategory.label})"
                10
            }
            else -> 0
        }
    }

    private fun areRelatedCategories(a: ItemCategory, b: ItemCategory): Boolean {
        val pair = setOf(a, b)
        return pair == setOf(ItemCategory.WALLET, ItemCategory.STUDENT_ID) ||
            pair == setOf(ItemCategory.WALLET, ItemCategory.BAGS) ||
            pair == setOf(ItemCategory.ELECTRONICS, ItemCategory.ACCESSORIES) ||
            pair == setOf(ItemCategory.KEYS, ItemCategory.ACCESSORIES) ||
            pair == setOf(ItemCategory.BAGS, ItemCategory.ACCESSORIES)
    }

    private fun scoreIdentifyingTraits(
        lostTraits: Set<String>,
        foundTraits: Set<String>,
        lostPublicTextTokens: Set<String>,
        foundPublicTextTokens: Set<String>,
        reasons: MutableList<String>,
    ): Int {
        if (lostTraits.isEmpty() && foundTraits.isEmpty()) return 0

        if (lostTraits.isNotEmpty() && foundTraits.isNotEmpty()) {
            val shared = lostTraits.intersect(foundTraits)
            val similarity = overlapSimilarity(lostTraits, foundTraits)
            val score = (similarity * 20.0).roundToInt()
            if (shared.isNotEmpty()) {
                reasons += "Matching identifying details: ${shared.take(3).joinToString(", ")}"
            }
            return score
        }

        // If only one report has identifyingCharacteristics, check against the other's title/description
        val singleTraits = if (lostTraits.isNotEmpty()) lostTraits else foundTraits
        val counterpartText = if (lostTraits.isNotEmpty()) foundPublicTextTokens else lostPublicTextTokens
        val crossShared = singleTraits.intersect(counterpartText)
        if (crossShared.isNotEmpty()) {
            reasons += "Shared detail mentioned: ${crossShared.take(3).joinToString(", ")}"
        }
        return min(10, crossShared.size * 5)
    }

    private fun scoreDescriptionAndAttributes(
        lostReport: Report,
        foundReport: Report,
        lostDescTokens: Set<String>,
        foundDescTokens: Set<String>,
        reasons: MutableList<String>,
    ): Int {
        val descOverlap = overlapSimilarity(lostDescTokens, foundDescTokens)
        val descPoints = (descOverlap * 10.0).roundToInt()
        val sharedDesc = lostDescTokens.intersect(foundDescTokens)
        if (sharedDesc.size >= 2 || (sharedDesc.isNotEmpty() && descPoints >= 4)) {
            reasons += "Similar description details: ${sharedDesc.take(3).joinToString(", ")}"
        }

        val lostAllTokens = tokenize(
            "${lostReport.title} ${lostReport.description} ${lostReport.identifyingCharacteristics.orEmpty()}",
        )
        val foundAllTokens = tokenize(
            "${foundReport.title} ${foundReport.description} ${foundReport.identifyingCharacteristics.orEmpty()}",
        )
        val sharedAll = lostAllTokens.intersect(foundAllTokens)

        val sharedColors = sharedAll.intersect(COLOR_KEYWORDS)
        val sharedBrands = sharedAll.intersect(BRAND_MODEL_KEYWORDS)
        var attributeBonus = 0
        if (sharedColors.isNotEmpty()) {
            attributeBonus += 3
            reasons += "Matching color: ${sharedColors.take(2).joinToString(", ")}"
        }
        if (sharedBrands.isNotEmpty()) {
            attributeBonus += 3
            reasons += "Matching brand/model: ${sharedBrands.take(2).joinToString(", ")}"
        }

        return min(16, descPoints + attributeBonus)
    }

    private fun scoreDateAndLocation(
        lostReport: Report,
        foundReport: Report,
        reasons: MutableList<String>,
    ): Int {
        val lostTime = lostReport.eventDateEpochMillis.takeIf { it > 0L } ?: lostReport.reportedAtEpochMillis
        val foundTime = foundReport.eventDateEpochMillis.takeIf { it > 0L } ?: foundReport.reportedAtEpochMillis
        val diffMillis = abs(foundTime - lostTime)
        val diffDays = diffMillis / ONE_DAY_MILLIS

        // Slight sanity guard: if found date is more than 7 days before lost date, do not award date bonus.
        val foundWayBeforeLost = foundTime < lostTime - (7L * ONE_DAY_MILLIS)
        val datePoints = if (foundWayBeforeLost) {
            0
        } else {
            when {
                diffDays <= 1L -> {
                    reasons += "Occurred within 1 day of each other"
                    7
                }
                diffDays <= 3L -> {
                    reasons += "Occurred within 3 days of each other"
                    5
                }
                diffDays <= 7L -> {
                    reasons += "Occurred within 7 days of each other"
                    3
                }
                diffDays <= 14L -> 1
                else -> 0
            }
        }

        val lostLocTokens = tokenize(lostReport.location)
        val foundLocTokens = tokenize(foundReport.location)
        val sharedLoc = lostLocTokens.intersect(foundLocTokens)
        val locationPoints = if (sharedLoc.isNotEmpty()) {
            reasons += "Nearby location: ${sharedLoc.take(2).joinToString(", ")}"
            min(5, 3 + sharedLoc.size)
        } else {
            0
        }

        return min(12, datePoints + locationPoints)
    }

    private fun overlapSimilarity(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val intersection = a.intersect(b).size.toDouble()
        if (intersection == 0.0) return 0.0
        val minSize = min(a.size, b.size).toDouble()
        val unionSize = max(1, a.union(b).size).toDouble()
        return 0.65 * (intersection / minSize) + 0.35 * (intersection / unionSize)
    }

    internal fun tokenize(text: String): Set<String> {
        if (text.isBlank()) return emptySet()
        return text
            .lowercase()
            .split(NON_ALNUM_REGEX)
            .asSequence()
            .map { normalizeToken(it) }
            .filter { it.length >= 2 && it !in STOP_WORDS }
            .toSet()
    }

    private fun normalizeToken(token: String): String {
        return when {
            token.length > 4 && token.endsWith("ies") -> token.dropLast(3) + "y"
            token.length > 3 &&
                token.endsWith("s") &&
                !token.endsWith("ss") &&
                !token.endsWith("us") &&
                !token.endsWith("is") &&
                !token.endsWith("as") -> token.dropLast(1)
            else -> token
        }
    }

    companion object {
        private const val ONE_DAY_MILLIS = 86_400_000L
        private val NON_ALNUM_REGEX = Regex("[^a-z0-9]+")

        private val STOP_WORDS = setOf(
            "the", "and", "for", "with", "that", "this", "from", "near", "into",
            "lost", "found", "item", "missing", "was", "were", "have", "has",
            "had", "are", "its", "inside", "outside", "floor", "room", "building",
            "left", "dropped", "around", "area", "some", "very", "small", "large",
        )

        private val COLOR_KEYWORDS = setOf(
            "black", "white", "silver", "gray", "grey", "blue", "navy", "red",
            "green", "brown", "tan", "beige", "gold", "pink", "purple", "orange",
            "yellow", "charcoal", "dark", "light",
        )

        private val BRAND_MODEL_KEYWORDS = setOf(
            "apple", "macbook", "iphone", "ipad", "airpod", "samsung", "galaxy",
            "sony", "dell", "lenovo", "asus", "acer", "nike", "adida", "hydroflask",
            "yeti", "anker", "logitech", "casio", "honda", "toyota", "bose", "jbl",
            "kindle", "garmin", "pro", "air", "ultra",
        )
    }
}

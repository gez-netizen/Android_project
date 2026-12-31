package com.findit.app.data.remote.firebase

import com.findit.app.data.remote.CloudRecoveryRequestDto
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FirestoreRecoveryRequestDataSourceTest {

    private fun sampleRequest(
        cloudId: String,
        requesterId: String,
        reporterId: String,
        updatedAtEpochMillis: Long,
        status: String = "PENDING",
    ): CloudRecoveryRequestDto = CloudRecoveryRequestDto(
        cloudId = cloudId,
        itemCloudId = "item_$cloudId",
        requesterId = requesterId,
        reporterId = reporterId,
        message = "This item belongs to me ($cloudId)",
        privateVerificationDetails = "Serial verification $cloudId",
        additionalNote = null,
        status = status,
        reporterConfirmedRecovery = false,
        requesterAcknowledgedRecovery = false,
        createdAtEpochMillis = 1_000L,
        updatedAtEpochMillis = updatedAtEpochMillis,
    )

    @Test
    fun requesterAndReporterSeeTheirOwnRequestsAndExcludeUnrelatedRequests() = runTest {
        val allCloudRequests = MutableStateFlow(
            mapOf(
                "req_outgoing" to sampleRequest("req_outgoing", requesterId = "uid_alice", reporterId = "uid_bob", updatedAtEpochMillis = 2_000L),
                "req_incoming" to sampleRequest("req_incoming", requesterId = "uid_carol", reporterId = "uid_alice", updatedAtEpochMillis = 3_000L),
                "req_unrelated" to sampleRequest("req_unrelated", requesterId = "uid_bob", reporterId = "uid_carol", updatedAtEpochMillis = 4_000L),
            ),
        )

        fun queryForUser(uid: String) = combineRecoveryRequestStreams(
            requesterStream = allCloudRequests.map { docs -> docs.filterValues { it.requesterId == uid } },
            reporterStream = allCloudRequests.map { docs -> docs.filterValues { it.reporterId == uid } },
        )

        val aliceValues = mutableListOf<List<CloudRecoveryRequestDto>>()
        val aliceJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            queryForUser("uid_alice").collect { aliceValues.add(it) }
        }
        val daveValues = mutableListOf<List<CloudRecoveryRequestDto>>()
        val daveJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            queryForUser("uid_dave").collect { daveValues.add(it) }
        }

        val aliceLatest = aliceValues.last()
        assertEquals(listOf("req_incoming", "req_outgoing"), aliceLatest.map { it.cloudId })
        assertTrue(aliceLatest.none { it.cloudId == "req_unrelated" })
        assertTrue(daveValues.last().isEmpty())

        aliceJob.cancel()
        daveJob.cancel()
    }

    @Test
    fun requestVisibleThroughBothSourcesAppearsOnlyOnceAndKeepsNewestVersion() = runTest {
        val olderVersion = sampleRequest(
            cloudId = "req_shared",
            requesterId = "uid_alice",
            reporterId = "uid_alice",
            updatedAtEpochMillis = 5_000L,
            status = "PENDING",
        )
        val newerVersion = olderVersion.copy(
            status = "APPROVED",
            updatedAtEpochMillis = 6_000L,
        )

        val merged = mergeRecoveryRequestMaps(
            requesterByDocId = mapOf("req_shared" to olderVersion),
            reporterByDocId = mapOf("req_shared" to newerVersion),
        )

        assertEquals(1, merged.size)
        assertEquals("req_shared", merged.single().cloudId)
        assertEquals("APPROVED", merged.single().status)
        assertEquals(6_000L, merged.single().updatedAtEpochMillis)
    }

    @Test
    fun updatesFromEitherQueryRefreshCombinedResultWithoutDuplicates() = runTest {
        val requesterFlow = MutableStateFlow(
            mapOf(
                "req_out_1" to sampleRequest("req_out_1", requesterId = "uid_alice", reporterId = "uid_bob", updatedAtEpochMillis = 1_000L),
            ),
        )
        val reporterFlow = MutableStateFlow(
            mapOf(
                "req_in_1" to sampleRequest("req_in_1", requesterId = "uid_carol", reporterId = "uid_alice", updatedAtEpochMillis = 2_000L),
            ),
        )

        val emissions = mutableListOf<List<CloudRecoveryRequestDto>>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            combineRecoveryRequestStreams(requesterFlow, reporterFlow).collect { emissions.add(it) }
        }

        assertEquals(1, emissions.size)
        assertEquals(listOf("req_in_1", "req_out_1"), emissions.last().map { it.cloudId })

        // Update outgoing request from requester query
        requesterFlow.value = mapOf(
            "req_out_1" to sampleRequest("req_out_1", requesterId = "uid_alice", reporterId = "uid_bob", updatedAtEpochMillis = 5_000L, status = "APPROVED"),
        )
        assertEquals(2, emissions.size)
        assertEquals(listOf("req_out_1", "req_in_1"), emissions.last().map { it.cloudId })
        assertEquals("APPROVED", emissions.last().first().status)

        // Add overlapping + new request in reporter query -> no duplicates
        reporterFlow.value = reporterFlow.value + mapOf(
            "req_out_1" to sampleRequest("req_out_1", requesterId = "uid_alice", reporterId = "uid_bob", updatedAtEpochMillis = 5_000L, status = "APPROVED"),
            "req_in_2" to sampleRequest("req_in_2", requesterId = "uid_dan", reporterId = "uid_alice", updatedAtEpochMillis = 6_000L),
        )
        assertEquals(3, emissions.size)
        assertEquals(listOf("req_in_2", "req_out_1", "req_in_1"), emissions.last().map { it.cloudId })
        assertEquals(3, emissions.last().distinctBy { it.cloudId }.size)

        job.cancel()
    }

    @Test
    fun errorFromEitherQueryPropagatesDownstream() = runTest {
        val requesterFlow = MutableStateFlow<Map<String, CloudRecoveryRequestDto>>(emptyMap())
        val failingReporterFlow = flow<Map<String, CloudRecoveryRequestDto>> {
            throw IllegalStateException("Simulated Firestore permission error")
        }

        var caughtError: Throwable? = null
        combineRecoveryRequestStreams(requesterFlow, failingReporterFlow)
            .catch { caughtError = it }
            .collect {}

        assertEquals("Simulated Firestore permission error", caughtError?.message)
    }
}

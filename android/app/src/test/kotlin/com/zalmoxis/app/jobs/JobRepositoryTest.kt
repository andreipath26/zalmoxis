package com.zalmoxis.app.jobs

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class JobRepositoryTest {
    private val store = InMemoryJobStore()
    private val repository = JobRepository(store, ZoneId.of("UTC"), sequenceOf("job-1", "run-1", "run-2").iterator()::next)

    @Test fun createsScopedJobAndComputesNextRun() {
        val job = repository.createJob(
            title = "Weekly review", instruction = "Review the open commitments",
            schedule = IntervalSchedule(86_400_000L, 1_000L),
            dataScopes = setOf("commitments", "memory"), toolScopes = setOf("local.search"),
            approvalPolicy = ApprovalPolicy.REQUIRED, nowMillis = 1_000L,
        )
        assertEquals(JobStatus.ACTIVE, job.status)
        assertEquals(1_000L, job.nextRunAtMillis)
        assertEquals(setOf("commitments", "memory"), job.dataScopes)
        assertEquals(ApprovalPolicy.REQUIRED, job.approvalPolicy)
    }

    @Test fun requiredApprovalRunCannotStartUntilApproved() {
        repository.createJob("One shot", "Do the thing", OneTimeSchedule(1_000L), nowMillis = 0L)
        val run = repository.enqueueDueRuns(1_000L).single()
        assertEquals(JobRunStatus.WAITING_APPROVAL, run.status)
        assertThrows(IllegalStateException::class.java) { repository.start(run.id, 1_001L) }
        val approved = repository.approve(run.id, "approval-1", 1_002L)
        assertEquals(JobRunStatus.QUEUED, approved.status)
        assertEquals(JobRunStatus.RUNNING, repository.start(run.id, 1_003L).status)
        assertEquals(JobRunStatus.SUCCEEDED, repository.succeed(run.id, "done", 1_004L).status)
        assertEquals("done", repository.history("job-1").single().outputSummary)
    }

    @Test fun optionalRunsQueueAndOneTimeJobCompletesAfterEnqueue() {
        repository.createJob("One shot", "Do it", OneTimeSchedule(5_000L), approvalPolicy = ApprovalPolicy.OPTIONAL, nowMillis = 0L)
        val run = repository.enqueueDueRuns(5_000L).single()
        assertEquals(JobRunStatus.QUEUED, run.status)
        assertEquals(JobStatus.COMPLETED, store.getJob("job-1")!!.status)
        assertNull(store.getJob("job-1")!!.nextRunAtMillis)
    }

    @Test fun pauseResumeCancelEnforceTerminalState() {
        repository.createJob("Interval", "Run it", IntervalSchedule(10_000L, 10_000L), nowMillis = 0L)
        assertEquals(JobStatus.PAUSED, repository.pause("job-1", 2L).status)
        assertEquals(JobStatus.ACTIVE, repository.resume("job-1", 3L).status)
        assertEquals(JobStatus.CANCELLED, repository.cancel("job-1", 4L).status)
        assertThrows(IllegalStateException::class.java) { repository.resume("job-1", 5L) }
    }

    @Test fun cancellingJobAlsoCancelsPendingRuns() {
        repository.createJob("Pending", "Run it", OneTimeSchedule(1_000L), nowMillis = 0L)
        val run = repository.enqueueDueRuns(1_000L).single()
        repository.cancel("job-1", 1_001L)
        assertEquals(JobRunStatus.CANCELLED, store.getRun(run.id)!!.status)
        assertEquals(1_001L, store.getRun(run.id)!!.finishedAtMillis)
    }

    @Test fun runHistoryIsNewestFirstAndFailureIsRecorded() {
        repository.createJob("Repeating", "Run it", IntervalSchedule(10_000L, 1_000L), approvalPolicy = ApprovalPolicy.NEVER, nowMillis = 0L)
        val first = repository.enqueueDueRuns(1_000L).single()
        repository.start(first.id, 1_001L)
        repository.fail(first.id, "network unavailable", 1_002L)
        val second = repository.enqueueDueRuns(11_000L).single()
        assertEquals(listOf(second.id, first.id), repository.history("job-1").map { it.id })
        assertEquals("network unavailable", repository.history("job-1").last().errorMessage)
        assertNotNull(repository.snapshot("job-1").job)
        assertTrue(repository.snapshot("job-1").runs.isNotEmpty())
    }
}

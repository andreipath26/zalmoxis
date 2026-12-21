package com.zalmoxis.app.jobs

import java.time.ZoneId
import java.util.UUID

/** Transactional domain service for job lifecycle and durable run history. */
class JobRepository(
    private val store: JobStore,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val idFactory: () -> String = { UUID.randomUUID().toString() },
) {
    fun createJob(
        title: String,
        instruction: String,
        schedule: JobSchedule,
        dataScopes: Set<String> = emptySet(),
        toolScopes: Set<String> = emptySet(),
        approvalPolicy: ApprovalPolicy = ApprovalPolicy.REQUIRED,
        nowMillis: Long = System.currentTimeMillis(),
        id: String = idFactory(),
    ): JobRecord {
        requireJobText(title, "title", 160)
        requireJobText(instruction, "instruction", 4_000)
        validateScopes(dataScopes, "dataScopes")
        validateScopes(toolScopes, "toolScopes")
        require(id.isNotBlank()) { "id must not be blank" }
        check(store.getJob(id) == null) { "Job already exists: $id" }
        val job = JobRecord(
            id = id,
            title = title.trim(),
            instruction = instruction.trim(),
            schedule = schedule,
            status = JobStatus.ACTIVE,
            dataScopes = dataScopes.toSortedSet(),
            toolScopes = toolScopes.toSortedSet(),
            approvalPolicy = approvalPolicy,
            createdAtMillis = nowMillis,
            updatedAtMillis = nowMillis,
            nextRunAtMillis = JobScheduleCalculator.initialNextRun(schedule, nowMillis, zone),
        )
        store.putJob(job)
        return job
    }

    fun pause(jobId: String, nowMillis: Long = System.currentTimeMillis()): JobRecord = transition(jobId, JobStatus.PAUSED, nowMillis)
    fun resume(jobId: String, nowMillis: Long = System.currentTimeMillis()): JobRecord {
        val job = requireJob(jobId)
        check(job.status == JobStatus.PAUSED) { "Only paused jobs can be resumed" }
        return save(job.copy(status = JobStatus.ACTIVE, updatedAtMillis = nowMillis,
            nextRunAtMillis = JobScheduleCalculator.initialNextRun(job.schedule, nowMillis, zone)))
    }
    fun cancel(jobId: String, nowMillis: Long = System.currentTimeMillis()): JobRecord {
        val cancelled = transition(jobId, JobStatus.CANCELLED, nowMillis)
        store.transaction {
            listRuns(jobId, Int.MAX_VALUE).filter { it.status !in TERMINAL_RUN_STATUSES }.forEach {
                putRun(it.copy(status = JobRunStatus.CANCELLED, finishedAtMillis = nowMillis))
            }
        }
        return cancelled
    }

    fun updateJob(
        jobId: String,
        title: String,
        instruction: String,
        schedule: JobSchedule,
        dataScopes: Set<String>,
        toolScopes: Set<String>,
        approvalPolicy: ApprovalPolicy,
        nowMillis: Long = System.currentTimeMillis(),
    ): JobRecord {
        requireJobText(title, "title", 160)
        requireJobText(instruction, "instruction", 4_000)
        validateScopes(dataScopes, "dataScopes")
        validateScopes(toolScopes, "toolScopes")
        val existing = requireJob(jobId)
        check(existing.status != JobStatus.CANCELLED) { "Cancelled jobs are terminal" }
        return save(existing.copy(
            title = title.trim(), instruction = instruction.trim(), schedule = schedule,
            dataScopes = dataScopes.toSortedSet(), toolScopes = toolScopes.toSortedSet(), approvalPolicy = approvalPolicy,
            updatedAtMillis = nowMillis,
            nextRunAtMillis = if (existing.status == JobStatus.ACTIVE) JobScheduleCalculator.initialNextRun(schedule, nowMillis, zone) else null,
            revision = existing.revision + 1,
        ))
    }

    fun dueJobs(nowMillis: Long = System.currentTimeMillis()): List<JobRecord> = store.listJobs().filter {
        it.status == JobStatus.ACTIVE && it.nextRunAtMillis != null && it.nextRunAtMillis <= nowMillis
    }

    fun enqueueDueRuns(nowMillis: Long = System.currentTimeMillis()): List<JobRunRecord> {
        val created = mutableListOf<JobRunRecord>()
        store.transaction {
            dueJobs(nowMillis).forEach { job ->
                val runStatus = if (job.approvalPolicy == ApprovalPolicy.REQUIRED) JobRunStatus.WAITING_APPROVAL else JobRunStatus.QUEUED
                val run = JobRunRecord(idFactory(), job.id, runStatus, nowMillis, approvalId = null)
                putRun(run)
                val next = JobScheduleCalculator.nextRunAfter(job.schedule, nowMillis, zone)
                putJob(job.copy(nextRunAtMillis = next, lastRunAtMillis = nowMillis, runCount = job.runCount + 1,
                    status = if (job.schedule is OneTimeSchedule) JobStatus.COMPLETED else job.status,
                    updatedAtMillis = nowMillis, revision = job.revision + 1))
                created += run
            }
        }
        return created
    }

    fun approve(runId: String, approvalId: String, nowMillis: Long = System.currentTimeMillis()): JobRunRecord {
        requireJobText(approvalId, "approvalId", 200)
        val run = requireRun(runId)
        check(run.status == JobRunStatus.WAITING_APPROVAL) { "Run is not waiting for approval" }
        return saveRun(run.copy(status = JobRunStatus.QUEUED, approvalId = approvalId, metadata = run.metadata + ("approvedAt" to nowMillis.toString())))
    }

    fun start(runId: String, nowMillis: Long = System.currentTimeMillis()): JobRunRecord {
        val run = requireRun(runId)
        check(run.status == JobRunStatus.QUEUED) { "Only queued runs can start" }
        check(requireJob(run.jobId).status != JobStatus.CANCELLED) { "Cancelled job cannot run" }
        return saveRun(run.copy(status = JobRunStatus.RUNNING, startedAtMillis = nowMillis))
    }

    fun succeed(runId: String, outputSummary: String? = null, nowMillis: Long = System.currentTimeMillis()): JobRunRecord = finish(runId, JobRunStatus.SUCCEEDED, outputSummary, null, nowMillis)
    fun fail(runId: String, errorMessage: String, nowMillis: Long = System.currentTimeMillis()): JobRunRecord {
        requireJobText(errorMessage, "errorMessage", 2_000)
        return finish(runId, JobRunStatus.FAILED, null, errorMessage, nowMillis)
    }
    fun cancelRun(runId: String, nowMillis: Long = System.currentTimeMillis()): JobRunRecord {
        val run = requireRun(runId)
        check(run.status !in setOf(JobRunStatus.SUCCEEDED, JobRunStatus.FAILED, JobRunStatus.CANCELLED)) { "Run is already terminal" }
        return saveRun(run.copy(status = JobRunStatus.CANCELLED, finishedAtMillis = nowMillis))
    }

    fun snapshot(jobId: String, limit: Int = 100): JobSnapshot = JobSnapshot(requireJob(jobId), store.listRuns(jobId, limit))
    fun history(jobId: String? = null, limit: Int = 100): List<JobRunRecord> = store.listRuns(jobId, limit)

    private fun finish(runId: String, status: JobRunStatus, output: String?, error: String?, nowMillis: Long): JobRunRecord {
        val run = requireRun(runId)
        check(run.status == JobRunStatus.RUNNING) { "Only running runs can finish" }
        return saveRun(run.copy(status = status, outputSummary = output?.take(4_000), errorMessage = error, finishedAtMillis = nowMillis))
    }
    private fun transition(jobId: String, status: JobStatus, nowMillis: Long): JobRecord {
        val job = requireJob(jobId)
        check(job.status != JobStatus.CANCELLED) { "Cancelled jobs are terminal" }
        return save(job.copy(status = status, updatedAtMillis = nowMillis,
            nextRunAtMillis = if (status == JobStatus.PAUSED || status == JobStatus.CANCELLED) null else job.nextRunAtMillis,
            revision = job.revision + 1))
    }
    private fun save(job: JobRecord): JobRecord { store.putJob(job); return job }
    private fun saveRun(run: JobRunRecord): JobRunRecord { store.putRun(run); return run }
    private fun requireJob(id: String): JobRecord = store.getJob(id) ?: error("Unknown job: $id")
    private fun requireRun(id: String): JobRunRecord = store.getRun(id) ?: error("Unknown run: $id")
    private fun validateScopes(scopes: Set<String>, field: String) {
        scopes.forEach { requireJobText(it, field, 160); require(!it.contains('\n')) { "$field contains an invalid scope" } }
    }

    private companion object {
        val TERMINAL_RUN_STATUSES = setOf(JobRunStatus.SUCCEEDED, JobRunStatus.FAILED, JobRunStatus.CANCELLED)
    }
}

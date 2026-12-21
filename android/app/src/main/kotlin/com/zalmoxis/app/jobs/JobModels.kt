package com.zalmoxis.app.jobs

/** Lifecycle of a persistent job. A cancelled job is terminal and cannot be resumed. */
enum class JobStatus { ACTIVE, PAUSED, CANCELLED, COMPLETED }

/** Lifecycle of one concrete execution of a job. */
enum class JobRunStatus { QUEUED, WAITING_APPROVAL, RUNNING, SUCCEEDED, FAILED, CANCELLED }

/** Controls whether a run may execute immediately or must be approved first. */
enum class ApprovalPolicy { REQUIRED, OPTIONAL, NEVER }

data class JobRecord(
    val id: String,
    val title: String,
    val instruction: String,
    val schedule: JobSchedule,
    val status: JobStatus = JobStatus.ACTIVE,
    val dataScopes: Set<String> = emptySet(),
    val toolScopes: Set<String> = emptySet(),
    val approvalPolicy: ApprovalPolicy = ApprovalPolicy.REQUIRED,
    val createdAtMillis: Long,
    val updatedAtMillis: Long = createdAtMillis,
    val nextRunAtMillis: Long? = null,
    val lastRunAtMillis: Long? = null,
    val runCount: Int = 0,
    val revision: Int = 1,
)

data class JobRunRecord(
    val id: String,
    val jobId: String,
    val status: JobRunStatus,
    val requestedAtMillis: Long,
    val startedAtMillis: Long? = null,
    val finishedAtMillis: Long? = null,
    val outputSummary: String? = null,
    val errorMessage: String? = null,
    val approvalId: String? = null,
    val attempt: Int = 1,
    val metadata: Map<String, String> = emptyMap(),
)

data class JobSnapshot(val job: JobRecord, val runs: List<JobRunRecord>)

data class JobRunRequest(
    val jobId: String,
    val requestedAtMillis: Long,
    val approvalId: String? = null,
    val metadata: Map<String, String> = emptyMap(),
)

class JobValidationException(message: String) : IllegalArgumentException(message)

internal fun requireJobText(value: String, field: String, maxLength: Int) {
    require(value.isNotBlank()) { "$field must not be blank" }
    require(value.length <= maxLength) { "$field exceeds $maxLength characters" }
    require(value.none { it.isISOControl() }) { "$field contains control characters" }
}

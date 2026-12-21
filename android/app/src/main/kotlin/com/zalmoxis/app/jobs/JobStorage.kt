package com.zalmoxis.app.jobs

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

interface JobStore {
    fun putJob(job: JobRecord)
    fun getJob(jobId: String): JobRecord?
    fun listJobs(includeCancelled: Boolean = false): List<JobRecord>
    fun deleteJob(jobId: String)
    fun putRun(run: JobRunRecord)
    fun getRun(runId: String): JobRunRecord?
    fun listRuns(jobId: String? = null, limit: Int = 100): List<JobRunRecord>
    fun transaction(block: JobStore.() -> Unit)
}

/** Small, app-private persistent store. The whole state is committed as one JSON value. */
class SharedPreferencesJobStore(context: Context) : JobStore {
    private val preferences = context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
    private val lock = Any()
    private var transactionState: MutableState? = null

    override fun putJob(job: JobRecord) = synchronized(lock) { write { jobs[job.id] = job } }
    override fun getJob(jobId: String): JobRecord? = synchronized(lock) { currentState().jobs[jobId] }
    override fun listJobs(includeCancelled: Boolean): List<JobRecord> = synchronized(lock) {
        currentState().jobs.values.filter { includeCancelled || it.status != JobStatus.CANCELLED }.sortedBy { it.createdAtMillis }
    }
    override fun deleteJob(jobId: String) = synchronized(lock) { write { jobs.remove(jobId); runs.values.removeAll { it.jobId == jobId } } }
    override fun putRun(run: JobRunRecord) = synchronized(lock) { write { runs[run.id] = run } }
    override fun getRun(runId: String): JobRunRecord? = synchronized(lock) { currentState().runs[runId] }
    override fun listRuns(jobId: String?, limit: Int): List<JobRunRecord> = synchronized(lock) {
        require(limit > 0) { "limit must be positive" }
        currentState().runs.values.filter { jobId == null || it.jobId == jobId }
            .sortedByDescending { it.requestedAtMillis }.take(limit)
    }
    override fun transaction(block: JobStore.() -> Unit) = synchronized(lock) {
        check(transactionState == null) { "Nested job transactions are not supported" }
        transactionState = state()
        try {
            block(this@SharedPreferencesJobStore)
            persist(transactionState!!)
        } finally {
            transactionState = null
        }
    }

    private fun state(): MutableState = decode(preferences.getString(KEY, null))
    private fun currentState(): MutableState = transactionState ?: state()
    private fun write(block: MutableState.() -> Unit) {
        val current = currentState()
        current.block()
        if (transactionState == null) persist(current)
    }
    private fun persist(current: MutableState) {
        check(preferences.edit().putString(KEY, encode(current)).commit()) { "Unable to persist jobs" }
    }

    private data class MutableState(val jobs: MutableMap<String, JobRecord> = linkedMapOf(), val runs: MutableMap<String, JobRunRecord> = linkedMapOf())

    companion object {
        private const val FILE_NAME = "zalmoxis_jobs_v1"
        private const val KEY = "state"
        private fun encode(state: MutableState): String = JSONObject().apply {
            put("jobs", JSONArray().apply { state.jobs.values.forEach { put(encodeJob(it)) } })
            put("runs", JSONArray().apply { state.runs.values.forEach { put(encodeRun(it)) } })
        }.toString()

        private fun decode(raw: String?): MutableState {
            if (raw.isNullOrBlank()) return MutableState()
            val root = JSONObject(raw)
            val jobs = linkedMapOf<String, JobRecord>()
            val runs = linkedMapOf<String, JobRunRecord>()
            val jobArray = root.optJSONArray("jobs") ?: JSONArray()
            for (i in 0 until jobArray.length()) encodeJob(jobArray.getJSONObject(i)).let { jobs[it.id] = it }
            val runArray = root.optJSONArray("runs") ?: JSONArray()
            for (i in 0 until runArray.length()) encodeRun(runArray.getJSONObject(i)).let { runs[it.id] = it }
            return MutableState(jobs, runs)
        }

        private fun encodeJob(job: JobRecord): JSONObject = JSONObject().apply {
            put("id", job.id); put("title", job.title); put("instruction", job.instruction)
            put("schedule", encodeSchedule(job.schedule)); put("status", job.status.name)
            put("dataScopes", JSONArray(job.dataScopes.toList().sorted())); put("toolScopes", JSONArray(job.toolScopes.toList().sorted()))
            put("approvalPolicy", job.approvalPolicy.name); put("createdAt", job.createdAtMillis); put("updatedAt", job.updatedAtMillis)
            put("nextRunAt", job.nextRunAtMillis ?: JSONObject.NULL); put("lastRunAt", job.lastRunAtMillis ?: JSONObject.NULL)
            put("runCount", job.runCount); put("revision", job.revision)
        }

        private fun encodeSchedule(schedule: JobSchedule): JSONObject = JSONObject().apply {
            put("kind", schedule.kind)
            when (schedule) {
                is OneTimeSchedule -> put("at", schedule.atMillis)
                is IntervalSchedule -> { put("every", schedule.everyMillis); put("startAt", schedule.startAtMillis) }
                is CronSchedule -> { put("expression", schedule.expression); put("zoneId", schedule.zoneId) }
            }
        }

        private fun encodeRun(run: JobRunRecord): JSONObject = JSONObject().apply {
            put("id", run.id); put("jobId", run.jobId); put("status", run.status.name); put("requestedAt", run.requestedAtMillis)
            put("startedAt", run.startedAtMillis ?: JSONObject.NULL); put("finishedAt", run.finishedAtMillis ?: JSONObject.NULL)
            put("outputSummary", run.outputSummary ?: JSONObject.NULL); put("errorMessage", run.errorMessage ?: JSONObject.NULL)
            put("approvalId", run.approvalId ?: JSONObject.NULL); put("attempt", run.attempt)
            put("metadata", JSONObject(run.metadata))
        }

        private fun decodeSchedule(json: JSONObject): JobSchedule = when (json.getString("kind")) {
            "one_time" -> OneTimeSchedule(json.getLong("at"))
            "interval" -> IntervalSchedule(json.getLong("every"), json.getLong("startAt"))
            "cron" -> CronSchedule(json.getString("expression"), json.optString("zoneId").ifBlank { "UTC" })
            else -> error("Unknown job schedule")
        }

        private fun encodeJob(json: JSONObject): JobRecord = JobRecord(
            id = json.getString("id"), title = json.getString("title"), instruction = json.getString("instruction"),
            schedule = decodeSchedule(json.getJSONObject("schedule")), status = runCatching { JobStatus.valueOf(json.getString("status")) }.getOrDefault(JobStatus.PAUSED),
            dataScopes = json.optStringSet("dataScopes"), toolScopes = json.optStringSet("toolScopes"),
            approvalPolicy = runCatching { ApprovalPolicy.valueOf(json.getString("approvalPolicy")) }.getOrDefault(ApprovalPolicy.REQUIRED),
            createdAtMillis = json.getLong("createdAt"), updatedAtMillis = json.getLong("updatedAt"),
            nextRunAtMillis = json.optNullableLong("nextRunAt"), lastRunAtMillis = json.optNullableLong("lastRunAt"),
            runCount = json.optInt("runCount", 0), revision = json.optInt("revision", 1),
        )

        private fun encodeRun(json: JSONObject): JobRunRecord = JobRunRecord(
            id = json.getString("id"), jobId = json.getString("jobId"),
            status = runCatching { JobRunStatus.valueOf(json.getString("status")) }.getOrDefault(JobRunStatus.FAILED),
            requestedAtMillis = json.getLong("requestedAt"), startedAtMillis = json.optNullableLong("startedAt"),
            finishedAtMillis = json.optNullableLong("finishedAt"), outputSummary = json.optNullableString("outputSummary"),
            errorMessage = json.optNullableString("errorMessage"), approvalId = json.optNullableString("approvalId"),
            attempt = json.optInt("attempt", 1), metadata = json.optJSONObject("metadata")?.toMap() ?: emptyMap(),
        )

        private fun JSONObject.optNullableLong(key: String): Long? = if (isNull(key)) null else optLong(key).takeIf { has(key) }
        private fun JSONObject.optNullableString(key: String): String? = if (isNull(key)) null else optString(key).takeIf { has(key) }
        private fun JSONObject.optStringSet(key: String): Set<String> = buildSet {
            val array = optJSONArray(key) ?: return@buildSet
            for (i in 0 until array.length()) add(array.getString(i))
        }
        private fun JSONObject.toMap(): Map<String, String> = keys().asSequence().associateWith { optString(it) }
    }
}

/** Deterministic store useful for domain tests and callers that provide their own persistence. */
class InMemoryJobStore : JobStore {
    private val jobs = linkedMapOf<String, JobRecord>()
    private val runs = linkedMapOf<String, JobRunRecord>()
    override fun putJob(job: JobRecord) { jobs[job.id] = job }
    override fun getJob(jobId: String): JobRecord? = jobs[jobId]
    override fun listJobs(includeCancelled: Boolean): List<JobRecord> = jobs.values.filter { includeCancelled || it.status != JobStatus.CANCELLED }.sortedBy { it.createdAtMillis }
    override fun deleteJob(jobId: String) { jobs.remove(jobId); runs.values.removeAll { it.jobId == jobId } }
    override fun putRun(run: JobRunRecord) { runs[run.id] = run }
    override fun getRun(runId: String): JobRunRecord? = runs[runId]
    override fun listRuns(jobId: String?, limit: Int): List<JobRunRecord> = runs.values.filter { jobId == null || it.jobId == jobId }.sortedByDescending { it.requestedAtMillis }.take(limit)
    override fun transaction(block: JobStore.() -> Unit) { block(this) }
}

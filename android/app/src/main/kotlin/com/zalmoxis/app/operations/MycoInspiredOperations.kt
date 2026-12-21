package com.zalmoxis.app.operations

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.security.MessageDigest
import java.util.UUID

/** Local-first operations layer inspired by MyCo's notice -> prepare -> approve -> execute loop. */
enum class OperationsJobStatus { ACTIVE, PAUSED, COMPLETED, FAILED, CANCELLED }
enum class OperationsRunStatus { RUNNING, SUCCEEDED, FAILED, CANCELLED }
enum class OperationsApprovalStatus { PENDING, APPROVED, REJECTED, EXPIRED, CANCELLED }

data class OperationsJob(
    val id: String,
    val title: String,
    val instruction: String,
    val schedule: String,
    val status: OperationsJobStatus,
    val dataScopes: List<String>,
    val toolScopes: List<String>,
    val approvalRequired: Boolean,
    val lastRunAt: Long?,
    val nextRunAt: Long?,
    val createdAt: Long,
    val updatedAt: Long,
)

data class OperationsRun(
    val id: String,
    val jobId: String?,
    val status: OperationsRunStatus,
    val summary: String,
    val error: String?,
    val startedAt: Long,
    val finishedAt: Long?,
)

data class OperationsEvent(
    val id: String,
    val type: String,
    val title: String,
    val detail: String,
    val source: String?,
    val entityId: String?,
    val severity: String,
    val createdAt: Long,
)

data class OperationsApproval(
    val id: String,
    val actionType: String,
    val title: String,
    val destination: String,
    val payloadSummary: String,
    val sourceEvidence: String,
    val payloadDigest: String,
    val status: OperationsApprovalStatus,
    val expiresAt: Long,
    val createdAt: Long,
)

data class OperationsSpace(
    val id: String,
    val title: String,
    val description: String,
    val instructions: String,
    val memoryScope: String,
    val archived: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
)

data class ConnectorManifest(
    val id: String,
    val name: String,
    val reads: List<String>,
    val changes: List<String>,
    val approvalRequired: Boolean,
    val networkDomains: List<String>,
    val offlineAvailable: Boolean,
    val revoked: Boolean = false,
    val lastError: String? = null,
)

data class TaskInput(
    val id: String,
    val taskId: String,
    val kind: String,
    val content: String,
    val provenance: String?,
    val createdAt: Long,
)

data class OperationsBriefSection(
    val title: String,
    val detail: String,
    val severity: String = "info",
    val source: String? = null,
)

object OperationsBriefBuilder {
    fun build(
        commitments: Int,
        events: List<OperationsEvent>,
        pendingApprovals: Int,
        failedJobs: Int,
    ): List<OperationsBriefSection> = buildList {
        if (pendingApprovals > 0) add(OperationsBriefSection("Needs your approval", "$pendingApprovals consequential action${if (pendingApprovals == 1) "" else "s"} waiting for review.", "warning", "approvals"))
        if (failedJobs > 0) add(OperationsBriefSection("Jobs need attention", "$failedJobs scheduled job${if (failedJobs == 1) "" else "s"} failed and has not been silently retried.", "error", "jobs"))
        if (commitments > 0) add(OperationsBriefSection("Open commitments", "$commitments commitment${if (commitments == 1) "" else "s"} remain open in Today.", "info", "commitments"))
        events.take(5).forEach { add(OperationsBriefSection(it.title, it.detail, it.severity, it.source)) }
        if (isEmpty()) add(OperationsBriefSection("All clear", "No pending approvals, failed jobs, or open commitments were detected.", "success", "local"))
    }
}

internal class OperationsStore(context: Context) : SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE jobs (id TEXT PRIMARY KEY, title TEXT NOT NULL, instruction TEXT NOT NULL, schedule TEXT NOT NULL, status TEXT NOT NULL, data_scopes TEXT NOT NULL, tool_scopes TEXT NOT NULL, approval_required INTEGER NOT NULL, last_run INTEGER, next_run INTEGER, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE runs (id TEXT PRIMARY KEY, job_id TEXT, status TEXT NOT NULL, summary TEXT NOT NULL, error TEXT, started_at INTEGER NOT NULL, finished_at INTEGER)")
        db.execSQL("CREATE TABLE events (id TEXT PRIMARY KEY, type TEXT NOT NULL, title TEXT NOT NULL, detail TEXT NOT NULL, source TEXT, entity_id TEXT, severity TEXT NOT NULL, created_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE approvals (id TEXT PRIMARY KEY, action_type TEXT NOT NULL, title TEXT NOT NULL, destination TEXT NOT NULL, payload_summary TEXT NOT NULL, source_evidence TEXT NOT NULL, payload_digest TEXT NOT NULL, status TEXT NOT NULL, expires_at INTEGER NOT NULL, created_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE spaces (id TEXT PRIMARY KEY, title TEXT NOT NULL, description TEXT NOT NULL, instructions TEXT NOT NULL, memory_scope TEXT NOT NULL, archived INTEGER NOT NULL, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE task_inputs (id TEXT PRIMARY KEY, task_id TEXT NOT NULL, kind TEXT NOT NULL, content TEXT NOT NULL, provenance TEXT, created_at INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX idx_events_time ON events(created_at DESC)")
        db.execSQL("CREATE INDEX idx_approvals_status ON approvals(status, expires_at)")
        seedConnectors(db)
    }

    private fun seedConnectors(db: SQLiteDatabase) {
        val defaults = listOf(
            ConnectorManifest("memory", "Local memory", listOf("confirmed facts", "provenance"), emptyList(), false, emptyList(), true),
            ConnectorManifest("commitments", "Today & commitments", listOf("open commitments"), listOf("create or update commitments"), true, emptyList(), true),
            ConnectorManifest("knowledge", "Knowledge library", listOf("imported documents", "saved research"), listOf("save or delete local items"), true, emptyList(), true),
            ConnectorManifest("research", "Public research", listOf("public web sources"), listOf("save cited findings"), true, listOf("user-selected hosts"), false),
            ConnectorManifest("notifications", "Android notifications", emptyList(), listOf("show local notifications"), true, emptyList(), true),
            ConnectorManifest("mcp", "Local MCP bridge", listOf("registered tool metadata"), listOf("registered tool calls"), true, listOf("localhost"), true),
        )
        defaults.forEach { c ->
            val v = ContentValues().apply { put("id", c.id); put("name", c.name) }
            // Connector catalog is kept in memory until schema v2 adds a dedicated table.
            // The seeded manifests are exposed through defaultConnectors() and remain deterministic.
            db.execSQL("SELECT 1")
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun saveJob(job: OperationsJob): OperationsJob {
        validateText(job.title, 120); validateText(job.instruction, 4000); validateText(job.schedule, 120)
        val v = ContentValues().apply { put("id", job.id); put("title", job.title.trim()); put("instruction", job.instruction.trim()); put("schedule", job.schedule.trim()); put("status", job.status.name); put("data_scopes", job.dataScopes.joinToString("\u001f")); put("tool_scopes", job.toolScopes.joinToString("\u001f")); put("approval_required", if (job.approvalRequired) 1 else 0); putOrNull("last_run", job.lastRunAt); putOrNull("next_run", job.nextRunAt); put("created_at", job.createdAt); put("updated_at", job.updatedAt) }
        writableDatabase.insertWithOnConflict("jobs", null, v, SQLiteDatabase.CONFLICT_REPLACE)
        return job
    }

    fun listJobs(includeInactive: Boolean = true): List<OperationsJob> = readableDatabase.query("jobs", null, if (includeInactive) null else "status='ACTIVE'", null, null, null, "updated_at DESC").use { c -> buildList { while (c.moveToNext()) add(jobFrom(c)) } }
    fun saveRun(run: OperationsRun): OperationsRun { val v=ContentValues().apply { put("id",run.id);putOrNull("job_id",run.jobId);put("status",run.status.name);put("summary",run.summary);putOrNull("error",run.error);put("started_at",run.startedAt);putOrNull("finished_at",run.finishedAt)}; writableDatabase.insertWithOnConflict("runs",null,v,SQLiteDatabase.CONFLICT_REPLACE); return run }
    fun listRuns(jobId: String? = null, limit: Int = 50): List<OperationsRun> = readableDatabase.query("runs",null,jobId?.let{"job_id=?"},jobId?.let{arrayOf(it)},null,null,"started_at DESC",limit.toString()).use{c->buildList{while(c.moveToNext())add(runFrom(c))}}
    fun saveEvent(event: OperationsEvent): OperationsEvent { val v=ContentValues().apply{put("id",event.id);put("type",event.type);put("title",event.title);put("detail",event.detail);putOrNull("source",event.source);putOrNull("entity_id",event.entityId);put("severity",event.severity);put("created_at",event.createdAt)};writableDatabase.insertWithOnConflict("events",null,v,SQLiteDatabase.CONFLICT_REPLACE);return event }
    fun listEvents(limit: Int = 50): List<OperationsEvent> = readableDatabase.query("events",null,null,null,null,null,"created_at DESC",limit.toString()).use{c->buildList{while(c.moveToNext())add(eventFrom(c))}}
    fun saveApproval(approval: OperationsApproval): OperationsApproval { val v=ContentValues().apply{put("id",approval.id);put("action_type",approval.actionType);put("title",approval.title);put("destination",approval.destination);put("payload_summary",approval.payloadSummary);put("source_evidence",approval.sourceEvidence);put("payload_digest",approval.payloadDigest);put("status",approval.status.name);put("expires_at",approval.expiresAt);put("created_at",approval.createdAt)};writableDatabase.insertWithOnConflict("approvals",null,v,SQLiteDatabase.CONFLICT_REPLACE);return approval }
    fun listApprovals(status: OperationsApprovalStatus? = null): List<OperationsApproval> = readableDatabase.query("approvals",null,status?.let{"status=?"},status?.let{arrayOf(it.name)},null,null,"created_at DESC").use{c->buildList{while(c.moveToNext())add(approvalFrom(c))}}
    fun transitionApproval(id: String, expectedDigest: String, next: OperationsApprovalStatus): Boolean { val cv=ContentValues().apply{put("status",next.name)}; return writableDatabase.update("approvals",cv,"id=? AND payload_digest=? AND status=?",arrayOf(id,expectedDigest,OperationsApprovalStatus.PENDING.name))==1 }
    fun saveSpace(space: OperationsSpace): OperationsSpace { validateText(space.title,100);validateText(space.description,1000);validateText(space.instructions,4000);val v=ContentValues().apply{put("id",space.id);put("title",space.title.trim());put("description",space.description.trim());put("instructions",space.instructions.trim());put("memory_scope",space.memoryScope);put("archived",if(space.archived)1 else 0);put("created_at",space.createdAt);put("updated_at",space.updatedAt)};writableDatabase.insertWithOnConflict("spaces",null,v,SQLiteDatabase.CONFLICT_REPLACE);return space }
    fun listSpaces(includeArchived: Boolean=false):List<OperationsSpace> = readableDatabase.query("spaces",null,if(includeArchived)null else "archived=0",null,null,null,"updated_at DESC").use{c->buildList{while(c.moveToNext())add(spaceFrom(c))}}
    fun saveTaskInput(input: TaskInput): TaskInput { val v=ContentValues().apply{put("id",input.id);put("task_id",input.taskId);put("kind",input.kind);put("content",input.content);putOrNull("provenance",input.provenance);put("created_at",input.createdAt)};writableDatabase.insertWithOnConflict("task_inputs",null,v,SQLiteDatabase.CONFLICT_REPLACE);return input }
    fun listTaskInputs(taskId:String):List<TaskInput> = readableDatabase.query("task_inputs",null,"task_id=?",arrayOf(taskId),null,null,"created_at ASC").use{c->buildList{while(c.moveToNext())add(TaskInput(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4),c.getLong(5)))}}

    private fun jobFrom(c: android.database.Cursor)=OperationsJob(c.getString(0),c.getString(1),c.getString(2),c.getString(3),runCatching{OperationsJobStatus.valueOf(c.getString(4))}.getOrDefault(OperationsJobStatus.FAILED),c.getString(5).split("\u001f").filter(String::isNotBlank),c.getString(6).split("\u001f").filter(String::isNotBlank),c.getInt(7)==1,c.getLongOrNull(8),c.getLongOrNull(9),c.getLong(10),c.getLong(11))
    private fun runFrom(c: android.database.Cursor)=OperationsRun(c.getString(0),c.getStringOrNull(1),runCatching{OperationsRunStatus.valueOf(c.getString(2))}.getOrDefault(OperationsRunStatus.FAILED),c.getString(3),c.getStringOrNull(4),c.getLong(5),c.getLongOrNull(6))
    private fun eventFrom(c: android.database.Cursor)=OperationsEvent(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getStringOrNull(4),c.getStringOrNull(5),c.getString(6),c.getLong(7))
    private fun approvalFrom(c: android.database.Cursor)=OperationsApproval(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4),c.getString(5),c.getString(6),runCatching{OperationsApprovalStatus.valueOf(c.getString(7))}.getOrDefault(OperationsApprovalStatus.EXPIRED),c.getLong(8),c.getLong(9))
    private fun spaceFrom(c: android.database.Cursor)=OperationsSpace(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4),c.getInt(5)==1,c.getLong(6),c.getLong(7))
    private fun validateText(value:String,max:Int){require(value.trim().isNotEmpty()&&value.length<=max){"Text must be non-empty and at most $max characters."}}
    private fun ContentValues.putOrNull(key:String,value:String?){if(value==null)putNull(key)else put(key,value)}
    private fun ContentValues.putOrNull(key:String,value:Long?){if(value==null)putNull(key)else put(key,value)}
    private fun android.database.Cursor.getStringOrNull(i:Int):String?=if(isNull(i))null else getString(i)
    private fun android.database.Cursor.getLongOrNull(i:Int):Long?=if(isNull(i))null else getLong(i)
    companion object {
        private const val DB_NAME="zalmoxis_operations.db"; private const val DB_VERSION=1
        fun newJob(title:String,instruction:String,schedule:String,approvalRequired:Boolean=true,now:Long=System.currentTimeMillis())=OperationsJob(UUID.randomUUID().toString(),title,instruction,schedule,OperationsJobStatus.ACTIVE,emptyList(),emptyList(),approvalRequired,null,now,now,now)
        fun newEvent(type:String,title:String,detail:String,source:String?=null,entityId:String?=null,severity:String="info",now:Long=System.currentTimeMillis())=OperationsEvent(UUID.randomUUID().toString(),type,title,detail,source,entityId,severity,now)
        fun newSpace(title:String,description:String,instructions:String="",memoryScope:String="personal",now:Long=System.currentTimeMillis())=OperationsSpace(UUID.randomUUID().toString(),title,description,instructions,memoryScope,false,now,now)
        fun newApproval(actionType:String,title:String,destination:String,payloadSummary:String,evidence:String,expiresAt:Long,now:Long=System.currentTimeMillis()):OperationsApproval { val digest=sha256(listOf(actionType,title,destination,payloadSummary,evidence).joinToString("\n"));return OperationsApproval(UUID.randomUUID().toString(),actionType,title,destination,payloadSummary,evidence,digest,OperationsApprovalStatus.PENDING,expiresAt,now) }
        fun defaultConnectors()=listOf(ConnectorManifest("memory","Local memory",listOf("confirmed facts","provenance"),emptyList(),false,emptyList(),true),ConnectorManifest("commitments","Today & commitments",listOf("open commitments"),listOf("create or update commitments"),true,emptyList(),true),ConnectorManifest("knowledge","Knowledge library",listOf("imported documents","saved research"),listOf("save or delete local items"),true,emptyList(),true),ConnectorManifest("research","Public research",listOf("public web sources"),listOf("save cited findings"),true,listOf("user-selected hosts"),false),ConnectorManifest("notifications","Android notifications",emptyList(),listOf("show local notifications"),true,emptyList(),true),ConnectorManifest("mcp","Local MCP bridge",listOf("registered tool metadata"),listOf("registered tool calls"),true,listOf("localhost"),true))
        private fun sha256(value:String)=MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString(""){"%02x".format(it)}
    }
}

package com.zalmoxis.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.TimeUnit

internal data class WorkspaceProject(
    val id: String,
    val title: String,
    val description: String,
    val instructions: String,
    val createdAt: Long,
    val updatedAt: Long,
    val archived: Boolean,
)

internal enum class WorkspaceReminderStatus(val label: String) {
    SCHEDULED("Scheduled"),
    RUNNING("Sending reminder"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    PAUSED("Paused"),
    CANCELLED("Cancelled");

    companion object {
        fun fromStored(value: String): WorkspaceReminderStatus =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: FAILED
    }
}

internal enum class WorkspaceAutomationTrigger(val label: String) {
    ONE_TIME("One time"),
    INTERVAL("Repeating interval"),
    UNSUPPORTED("Unsupported trigger");

    companion object {
        fun fromStored(value: String): WorkspaceAutomationTrigger =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: UNSUPPORTED
    }
}

internal enum class WorkspaceAutomationAction(val label: String) {
    LOCAL_NOTIFICATION("Local Android notification"),
    UNSUPPORTED("Unsupported action");

    companion object {
        fun fromStored(value: String): WorkspaceAutomationAction =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: UNSUPPORTED
    }
}

internal data class WorkspaceReminderAutomation(
    val id: String,
    val title: String,
    val message: String,
    val triggerAtMillis: Long,
    val enabled: Boolean,
    val status: WorkspaceReminderStatus,
    val lastRunAtMillis: Long?,
    val lastError: String?,
    val workId: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val trigger: WorkspaceAutomationTrigger = WorkspaceAutomationTrigger.ONE_TIME,
    val action: WorkspaceAutomationAction = WorkspaceAutomationAction.LOCAL_NOTIFICATION,
    val intervalMinutes: Int? = null,
    val approved: Boolean = true,
)

internal data class WorkspaceAutomationRun(
    val id: Long,
    val automationId: String,
    val ranAtMillis: Long,
    val status: WorkspaceReminderStatus,
    val error: String?,
)

internal fun isValidWorkspaceProject(title: String, description: String, instructions: String): Boolean =
    title.trim().isNotEmpty() &&
        title.trim().length <= 100 &&
        description.length <= 1000 &&
        instructions.length <= 2000

internal fun reminderDelayMillis(minutesText: String): Long? {
    val minutes = minutesText.trim().toLongOrNull() ?: return null
    if (minutes !in 1..525_600) return null
    return minutes * 60_000L
}

internal fun isValidReminder(title: String, message: String, triggerAtMillis: Long, nowMillis: Long): Boolean =
    title.trim().isNotEmpty() &&
        title.trim().length <= 100 &&
        message.trim().isNotEmpty() &&
        message.trim().length <= 1000 &&
        triggerAtMillis > nowMillis

internal fun isValidAutomationConfiguration(
    trigger: WorkspaceAutomationTrigger,
    action: WorkspaceAutomationAction,
    intervalMinutes: Int?,
    approved: Boolean,
): Boolean {
    if (action != WorkspaceAutomationAction.LOCAL_NOTIFICATION || !approved) return false
    return when (trigger) {
        WorkspaceAutomationTrigger.ONE_TIME -> intervalMinutes == null
        WorkspaceAutomationTrigger.INTERVAL -> intervalMinutes != null && intervalMinutes in 15..43_200
        WorkspaceAutomationTrigger.UNSUPPORTED -> false
    }
}

internal fun isRecurringReminder(reminder: WorkspaceReminderAutomation): Boolean =
    reminder.trigger == WorkspaceAutomationTrigger.INTERVAL && reminder.intervalMinutes != null

internal fun reminderStatusAfterSuccess(recurring: Boolean): WorkspaceReminderStatus =
    if (recurring) WorkspaceReminderStatus.SCHEDULED else WorkspaceReminderStatus.COMPLETED

/**
 * App-private store for Workspace project metadata and scheduled reminder automations.
 * Existing commitments, Knowledge documents, audit events and agent requests stay in their
 * authoritative stores; this database only owns project records and reminder schedules.
 */
internal class WorkspaceOperationsStore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE projects (
                id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL,
                description TEXT NOT NULL DEFAULT '',
                instructions TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                archived INTEGER NOT NULL DEFAULT 0
            )"""
        )
        db.execSQL("CREATE INDEX idx_projects_updated ON projects(archived, updated_at DESC)")
        db.execSQL(
            """CREATE TABLE reminder_automations (
                id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL,
                message TEXT NOT NULL,
                trigger_at INTEGER NOT NULL,
                enabled INTEGER NOT NULL,
                status TEXT NOT NULL,
                last_run_at INTEGER,
                last_error TEXT,
                work_id TEXT,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                trigger_type TEXT NOT NULL DEFAULT 'ONE_TIME',
                action_type TEXT NOT NULL DEFAULT 'LOCAL_NOTIFICATION',
                interval_minutes INTEGER,
                approved INTEGER NOT NULL DEFAULT 1
            )"""
        )
        db.execSQL("CREATE INDEX idx_reminders_status_time ON reminder_automations(enabled, status, trigger_at)")
        createRunHistoryTable(db)
    }

    private fun createRunHistoryTable(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE automation_runs (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                automation_id TEXT NOT NULL,
                ran_at INTEGER NOT NULL,
                status TEXT NOT NULL,
                error TEXT
            )"""
        )
        db.execSQL("CREATE INDEX idx_automation_runs_history ON automation_runs(automation_id, ran_at DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE reminder_automations ADD COLUMN trigger_type TEXT NOT NULL DEFAULT 'ONE_TIME'")
            db.execSQL("ALTER TABLE reminder_automations ADD COLUMN action_type TEXT NOT NULL DEFAULT 'LOCAL_NOTIFICATION'")
            db.execSQL("ALTER TABLE reminder_automations ADD COLUMN interval_minutes INTEGER")
            db.execSQL("ALTER TABLE reminder_automations ADD COLUMN approved INTEGER NOT NULL DEFAULT 1")
            createRunHistoryTable(db)
        }
    }

    fun listProjects(includeArchived: Boolean = false): List<WorkspaceProject> =
        readableDatabase.query(
            "projects",
            arrayOf("id", "title", "description", "instructions", "created_at", "updated_at", "archived"),
            if (includeArchived) null else "archived=0",
            null, null, null,
            "archived ASC, updated_at DESC",
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(
                    WorkspaceProject(
                        id = cursor.getString(0),
                        title = cursor.getString(1),
                        description = cursor.getString(2),
                        instructions = cursor.getString(3),
                        createdAt = cursor.getLong(4),
                        updatedAt = cursor.getLong(5),
                        archived = cursor.getInt(6) == 1,
                    )
                )
            }
        }

    fun saveProject(
        id: String?,
        title: String,
        description: String,
        instructions: String,
        archived: Boolean = false,
    ): WorkspaceProject {
        require(isValidWorkspaceProject(title, description, instructions)) {
            "Enter a project name (up to 100 characters); descriptions and instructions have size limits."
        }
        val now = System.currentTimeMillis()
        val existing = id?.let(::getProject)
        val project = WorkspaceProject(
            id = existing?.id ?: (id?.takeIf(String::isNotBlank) ?: UUID.randomUUID().toString()),
            title = title.trim(),
            description = description.trim(),
            instructions = instructions.trim(),
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            archived = archived,
        )
        val values = ContentValues().apply {
            put("id", project.id)
            put("title", project.title)
            put("description", project.description)
            put("instructions", project.instructions)
            put("created_at", project.createdAt)
            put("updated_at", project.updatedAt)
            put("archived", if (project.archived) 1 else 0)
        }
        writableDatabase.insertWithOnConflict("projects", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        return project
    }

    fun getProject(id: String): WorkspaceProject? =
        readableDatabase.query(
            "projects",
            arrayOf("id", "title", "description", "instructions", "created_at", "updated_at", "archived"),
            "id=?",
            arrayOf(id), null, null, null, "1",
        ).use { cursor ->
            if (!cursor.moveToFirst()) null else WorkspaceProject(
                id = cursor.getString(0),
                title = cursor.getString(1),
                description = cursor.getString(2),
                instructions = cursor.getString(3),
                createdAt = cursor.getLong(4),
                updatedAt = cursor.getLong(5),
                archived = cursor.getInt(6) == 1,
            )
        }

    fun deleteProject(id: String): Boolean =
        writableDatabase.delete("projects", "id=?", arrayOf(id)) > 0

    fun listReminders(): List<WorkspaceReminderAutomation> =
        readableDatabase.query(
            "reminder_automations",
            arrayOf("id", "title", "message", "trigger_at", "enabled", "status", "last_run_at", "last_error", "work_id", "created_at", "updated_at", "trigger_type", "action_type", "interval_minutes", "approved"),
            null, null, null, null, "trigger_at ASC, updated_at DESC",
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(
                    WorkspaceReminderAutomation(
                        id = cursor.getString(0),
                        title = cursor.getString(1),
                        message = cursor.getString(2),
                        triggerAtMillis = cursor.getLong(3),
                        enabled = cursor.getInt(4) == 1,
                        status = WorkspaceReminderStatus.fromStored(cursor.getString(5)),
                        lastRunAtMillis = if (cursor.isNull(6)) null else cursor.getLong(6),
                        lastError = if (cursor.isNull(7)) null else cursor.getString(7),
                        workId = if (cursor.isNull(8)) null else cursor.getString(8),
                        createdAt = cursor.getLong(9),
                        updatedAt = cursor.getLong(10),
                        trigger = WorkspaceAutomationTrigger.fromStored(cursor.getString(11)),
                        action = WorkspaceAutomationAction.fromStored(cursor.getString(12)),
                        intervalMinutes = if (cursor.isNull(13)) null else cursor.getInt(13),
                        approved = cursor.getInt(14) == 1,
                    )
                )
            }
        }

    fun getReminder(id: String): WorkspaceReminderAutomation? =
        listReminders().firstOrNull { it.id == id }

    fun claimScheduledReminder(id: String): WorkspaceReminderAutomation? {
        val values = ContentValues().apply {
            put("status", WorkspaceReminderStatus.RUNNING.name)
            putNull("last_error")
            put("updated_at", System.currentTimeMillis())
        }
        val changed = writableDatabase.update(
            "reminder_automations",
            values,
            "id=? AND enabled=1 AND status=?",
            arrayOf(id, WorkspaceReminderStatus.SCHEDULED.name),
        )
        return if (changed == 1) getReminder(id) else null
    }

    fun finishRunningReminder(reminder: WorkspaceReminderAutomation): Boolean {
        require(reminder.status != WorkspaceReminderStatus.RUNNING)
        val values = ContentValues().apply {
            put("trigger_at", reminder.triggerAtMillis)
            put("enabled", if (reminder.enabled) 1 else 0)
            put("status", reminder.status.name)
            reminder.lastRunAtMillis?.let { put("last_run_at", it) } ?: putNull("last_run_at")
            reminder.lastError?.let { put("last_error", it) } ?: putNull("last_error")
            reminder.workId?.let { put("work_id", it) } ?: putNull("work_id")
            put("updated_at", System.currentTimeMillis())
        }
        return writableDatabase.update(
            "reminder_automations",
            values,
            "id=? AND status=?",
            arrayOf(reminder.id, WorkspaceReminderStatus.RUNNING.name),
        ) == 1
    }

    fun saveReminder(reminder: WorkspaceReminderAutomation): WorkspaceReminderAutomation {
        require(isValidReminder(reminder.title, reminder.message, reminder.triggerAtMillis, 0L))
        require(isValidAutomationConfiguration(reminder.trigger, reminder.action, reminder.intervalMinutes, reminder.approved)) {
            "Automation trigger, action or approval is invalid."
        }
        val values = ContentValues().apply {
            put("id", reminder.id)
            put("title", reminder.title.trim())
            put("message", reminder.message.trim())
            put("trigger_at", reminder.triggerAtMillis)
            put("enabled", if (reminder.enabled) 1 else 0)
            put("status", reminder.status.name)
            reminder.lastRunAtMillis?.let { put("last_run_at", it) } ?: putNull("last_run_at")
            reminder.lastError?.let { put("last_error", it) } ?: putNull("last_error")
            reminder.workId?.let { put("work_id", it) } ?: putNull("work_id")
            put("created_at", reminder.createdAt)
            put("updated_at", System.currentTimeMillis())
            put("trigger_type", reminder.trigger.name)
            put("action_type", reminder.action.name)
            reminder.intervalMinutes?.let { put("interval_minutes", it) } ?: putNull("interval_minutes")
            put("approved", if (reminder.approved) 1 else 0)
        }
        writableDatabase.insertWithOnConflict("reminder_automations", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        return reminder.copy(updatedAt = System.currentTimeMillis())
    }

    fun listRuns(automationId: String, limit: Int = 50): List<WorkspaceAutomationRun> =
        readableDatabase.query(
            "automation_runs",
            arrayOf("id", "automation_id", "ran_at", "status", "error"),
            "automation_id=?",
            arrayOf(automationId),
            null, null,
            "ran_at DESC",
            limit.coerceIn(1, 200).toString(),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(
                    WorkspaceAutomationRun(
                        id = cursor.getLong(0),
                        automationId = cursor.getString(1),
                        ranAtMillis = cursor.getLong(2),
                        status = WorkspaceReminderStatus.fromStored(cursor.getString(3)),
                        error = if (cursor.isNull(4)) null else cursor.getString(4),
                    )
                )
            }
        }

    fun recordRun(automationId: String, ranAtMillis: Long, status: WorkspaceReminderStatus, error: String?) {
        val values = ContentValues().apply {
            put("automation_id", automationId)
            put("ran_at", ranAtMillis)
            put("status", status.name)
            error?.let { put("error", it) } ?: putNull("error")
        }
        writableDatabase.insert("automation_runs", null, values)
    }

    fun deleteReminder(id: String): Boolean {
        val db = writableDatabase
        db.beginTransaction()
        return try {
            db.delete("automation_runs", "automation_id=?", arrayOf(id))
            val removed = db.delete("reminder_automations", "id=?", arrayOf(id)) > 0
            db.setTransactionSuccessful()
            removed
        } finally {
            db.endTransaction()
        }
    }

    fun cancelPendingReminders(): Int {
        val pending = listReminders().filter {
            it.status == WorkspaceReminderStatus.SCHEDULED || it.status == WorkspaceReminderStatus.RUNNING
        }
        pending.forEach {
            saveReminder(it.copy(enabled = false, status = WorkspaceReminderStatus.CANCELLED, lastError = null, workId = null))
        }
        return pending.size
    }

    companion object {
        private const val DATABASE_NAME = "zalmoxis_workspace_operations.db"
        private const val DATABASE_VERSION = 2
    }
}

internal object WorkspaceReminderScheduler {
    const val ALL_REMINDERS_TAG = "workspace-user-reminder"

    private fun uniqueName(id: String) = "workspace-user-reminder-$id"

    fun schedule(context: Context, reminder: WorkspaceReminderAutomation): String {
        require(isValidAutomationConfiguration(reminder.trigger, reminder.action, reminder.intervalMinutes, reminder.approved)) {
            "Approve a supported automation trigger and action before scheduling it."
        }
        val manager = WorkManager.getInstance(context.applicationContext)
        if (isRecurringReminder(reminder)) {
            val interval = requireNotNull(reminder.intervalMinutes)
            require(interval >= 15) { "WorkManager requires recurring intervals of at least 15 minutes." }
            val request = PeriodicWorkRequestBuilder<WorkspaceReminderWorker>(interval.toLong(), TimeUnit.MINUTES)
                .setInitialDelay(interval.toLong(), TimeUnit.MINUTES)
                .setInputData(workDataOf(WorkspaceReminderWorker.KEY_REMINDER_ID to reminder.id))
                .addTag(ALL_REMINDERS_TAG)
                .build()
            manager.enqueueUniquePeriodicWork(uniqueName(reminder.id), ExistingPeriodicWorkPolicy.REPLACE, request)
            return request.id.toString()
        }
        val request = OneTimeWorkRequestBuilder<WorkspaceReminderWorker>()
            .setInputData(workDataOf(WorkspaceReminderWorker.KEY_REMINDER_ID to reminder.id))
            .setInitialDelay((reminder.triggerAtMillis - System.currentTimeMillis()).coerceAtLeast(0L), TimeUnit.MILLISECONDS)
            .addTag(ALL_REMINDERS_TAG)
            .build()
        manager.enqueueUniqueWork(uniqueName(reminder.id), ExistingWorkPolicy.REPLACE, request)
        return request.id.toString()
    }

    fun cancel(context: Context, id: String) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(uniqueName(id))
    }

    fun cancelAll(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelAllWorkByTag(ALL_REMINDERS_TAG)
    }

    fun openNotificationSettings(context: Context) {
        val intent = android.content.Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

internal class WorkspaceReminderWorker(
    appContext: Context,
    params: androidx.work.WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val reminderId = inputData.getString(KEY_REMINDER_ID) ?: return@withContext Result.failure()
        val store = WorkspaceOperationsStore(applicationContext)
        try {
            val reminder = store.getReminder(reminderId) ?: return@withContext Result.success()
            if (!reminder.enabled || reminder.status != WorkspaceReminderStatus.SCHEDULED) return@withContext Result.success()
            val running = store.claimScheduledReminder(reminderId) ?: return@withContext Result.success()
            val runAt = System.currentTimeMillis()
            if (!isValidAutomationConfiguration(running.trigger, running.action, running.intervalMinutes, running.approved)) {
                val reason = "This automation is not approved or uses an unsupported trigger or action."
                store.recordRun(reminder.id, runAt, WorkspaceReminderStatus.FAILED, reason)
                store.finishRunningReminder(running.copy(enabled = false, status = WorkspaceReminderStatus.FAILED, lastRunAtMillis = runAt, lastError = reason))
                return@withContext Result.failure(workDataOf("error" to reason))
            }
            try {
                val permissionGranted = Build.VERSION.SDK_INT < 33 ||
                    ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
                val manager = NotificationManagerCompat.from(applicationContext)
                if (!permissionGranted || !manager.areNotificationsEnabled()) {
                    val reason = "Notifications are disabled. Enable Zalmoxis notifications in Android settings, then reschedule."
                    store.recordRun(reminder.id, runAt, WorkspaceReminderStatus.FAILED, reason)
                    store.finishRunningReminder(running.copy(enabled = false, status = WorkspaceReminderStatus.FAILED, lastRunAtMillis = runAt, lastError = reason))
                    return@withContext Result.failure(workDataOf("error" to reason))
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val system = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    system.createNotificationChannel(
                        NotificationChannel(CHANNEL_ID, "Scheduled reminders", NotificationManager.IMPORTANCE_DEFAULT),
                    )
                }
                val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle(reminder.title)
                    .setContentText(reminder.message)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(reminder.message))
                    .setAutoCancel(true)
                    .build()
                if (isStopped) {
                    store.recordRun(reminder.id, runAt, WorkspaceReminderStatus.CANCELLED, null)
                    val current = store.getReminder(reminder.id)
                    if (current?.status == WorkspaceReminderStatus.RUNNING) {
                        store.finishRunningReminder(current.copy(status = WorkspaceReminderStatus.SCHEDULED))
                    }
                    return@withContext Result.retry()
                }
                manager.notify(reminder.id.hashCode().and(Int.MAX_VALUE).coerceAtLeast(1), notification)
                val completedAt = System.currentTimeMillis()
                val recurring = isRecurringReminder(reminder)
                val nextTriggerAt = if (recurring) {
                    completedAt + requireNotNull(reminder.intervalMinutes) * 60_000L
                } else {
                    reminder.triggerAtMillis
                }
                store.recordRun(reminder.id, completedAt, WorkspaceReminderStatus.COMPLETED, null)
                store.finishRunningReminder(
                    running.copy(
                        triggerAtMillis = nextTriggerAt,
                        enabled = recurring,
                        status = reminderStatusAfterSuccess(recurring),
                        lastRunAtMillis = completedAt,
                        lastError = null,
                    ),
                )
                Result.success()
            } catch (cancelled: CancellationException) {
                store.recordRun(reminder.id, System.currentTimeMillis(), WorkspaceReminderStatus.CANCELLED, null)
                val current = store.getReminder(reminder.id)
                if (current?.status == WorkspaceReminderStatus.RUNNING) {
                    store.finishRunningReminder(current.copy(enabled = false, status = WorkspaceReminderStatus.CANCELLED, lastError = null))
                }
                throw cancelled
            } catch (error: Exception) {
                val failedAt = System.currentTimeMillis()
                val reason = error.message?.take(240) ?: "The reminder could not be delivered."
                store.recordRun(reminder.id, failedAt, WorkspaceReminderStatus.FAILED, reason)
                store.finishRunningReminder(running.copy(enabled = false, status = WorkspaceReminderStatus.FAILED, lastRunAtMillis = failedAt, lastError = reason))
                Result.failure(workDataOf("error" to reason))
            }
        } finally {
            store.close()
        }
    }

    companion object {
        const val KEY_REMINDER_ID = "workspace_reminder_id"
        const val CHANNEL_ID = "workspace_reminders"
    }
}

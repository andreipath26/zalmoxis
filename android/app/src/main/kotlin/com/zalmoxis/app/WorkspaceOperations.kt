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
                updated_at INTEGER NOT NULL
            )"""
        )
        db.execSQL("CREATE INDEX idx_reminders_status_time ON reminder_automations(enabled, status, trigger_at)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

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
            arrayOf("id", "title", "message", "trigger_at", "enabled", "status", "last_run_at", "last_error", "work_id", "created_at", "updated_at"),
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
                    )
                )
            }
        }

    fun getReminder(id: String): WorkspaceReminderAutomation? =
        listReminders().firstOrNull { it.id == id }

    fun saveReminder(reminder: WorkspaceReminderAutomation): WorkspaceReminderAutomation {
        require(isValidReminder(reminder.title, reminder.message, reminder.triggerAtMillis, 0L))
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
        }
        writableDatabase.insertWithOnConflict("reminder_automations", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        return reminder.copy(updatedAt = System.currentTimeMillis())
    }

    fun deleteReminder(id: String): Boolean =
        writableDatabase.delete("reminder_automations", "id=?", arrayOf(id)) > 0

    fun cancelPendingReminders(): Int {
        val pending = listReminders().filter {
            it.status == WorkspaceReminderStatus.SCHEDULED || it.status == WorkspaceReminderStatus.RUNNING
        }
        pending.forEach {
            saveReminder(it.copy(enabled = false, status = WorkspaceReminderStatus.CANCELLED, lastError = null))
        }
        return pending.size
    }

    companion object {
        private const val DATABASE_NAME = "zalmoxis_workspace_operations.db"
        private const val DATABASE_VERSION = 1
    }
}

internal object WorkspaceReminderScheduler {
    const val ALL_REMINDERS_TAG = "workspace-user-reminder"

    private fun uniqueName(id: String) = "workspace-user-reminder-$id"

    fun schedule(context: Context, reminder: WorkspaceReminderAutomation): String {
        val request = OneTimeWorkRequestBuilder<WorkspaceReminderWorker>()
            .setInputData(workDataOf(WorkspaceReminderWorker.KEY_REMINDER_ID to reminder.id))
            .setInitialDelay((reminder.triggerAtMillis - System.currentTimeMillis()).coerceAtLeast(0L), TimeUnit.MILLISECONDS)
            .addTag(ALL_REMINDERS_TAG)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(uniqueName(reminder.id), ExistingWorkPolicy.REPLACE, request)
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
            val running = store.saveReminder(reminder.copy(status = WorkspaceReminderStatus.RUNNING, lastError = null))
            try {
                val permissionGranted = Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            val manager = NotificationManagerCompat.from(applicationContext)
            if (!permissionGranted || !manager.areNotificationsEnabled()) {
                val reason = "Notifications are disabled. Enable Zalmoxis notifications in Android settings, then reschedule."
                store.saveReminder(running.copy(enabled = false, status = WorkspaceReminderStatus.FAILED, lastRunAtMillis = System.currentTimeMillis(), lastError = reason))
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
                    store.saveReminder(running.copy(enabled = false, status = WorkspaceReminderStatus.CANCELLED, lastError = null))
                    return@withContext Result.success()
                }
                manager.notify(reminder.id.hashCode().and(Int.MAX_VALUE).coerceAtLeast(1), notification)
                store.saveReminder(running.copy(enabled = false, status = WorkspaceReminderStatus.COMPLETED, lastRunAtMillis = System.currentTimeMillis(), lastError = null))
                Result.success()
            } catch (cancelled: CancellationException) {
                store.saveReminder(running.copy(enabled = false, status = WorkspaceReminderStatus.CANCELLED, lastError = null))
                throw cancelled
            } catch (error: Exception) {
                val reason = error.message?.take(240) ?: "The reminder could not be delivered."
                store.saveReminder(running.copy(enabled = false, status = WorkspaceReminderStatus.FAILED, lastRunAtMillis = System.currentTimeMillis(), lastError = reason))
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

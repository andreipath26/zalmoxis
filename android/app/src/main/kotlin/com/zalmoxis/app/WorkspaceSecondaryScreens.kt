package com.zalmoxis.app

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Composable
internal fun WorkspaceProjectsScreen(
    onBackToWorkspace: () -> Unit,
    onOpenTasks: () -> Unit,
    onOpenDocuments: () -> Unit,
    onOpenActivity: () -> Unit,
    onStatus: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { WorkspaceOperationsStore(context) }
    DisposableEffect(store) { onDispose { store.close() } }
    var projects by remember { mutableStateOf(emptyList<WorkspaceProject>()) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    var editorProject by remember { mutableStateOf<WorkspaceProject?>(null) }
    var editorOpen by rememberSaveable { mutableStateOf(false) }
    var deleteProject by remember { mutableStateOf<WorkspaceProject?>(null) }
    var revision by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(showArchived, revision) {
        projects = withContext(Dispatchers.IO) { store.listProjects(includeArchived = showArchived) }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            WorkspaceSecondaryHeader("Projects", onBackToWorkspace)
            Text(
                "Keep a project name, description and working instructions together on this device.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                editorProject = null
                editorOpen = true
            }, enabled = !busy) { Text("New project") }
            OutlinedButton(onClick = { showArchived = !showArchived }) {
                Text(if (showArchived) "Hide archived" else "Show archived")
            }
        }

        WorkspaceDestinationLink("Tasks", "Open your saved commitments and update their status.", onOpenTasks)
        WorkspaceDestinationLink("Documents", "Browse and import documents in the existing Knowledge library.", onOpenDocuments)
        WorkspaceDestinationLink("Activity", "Review recent local actions in the audit history.", onOpenActivity)

        if (projects.isEmpty()) {
            WorkspaceEmptyState(
                title = if (showArchived) "No archived projects" else "No projects yet",
                detail = if (showArchived) "Archived projects will appear here." else "Create a project to save its name, description and instructions.",
            )
        } else {
            projects.forEach { project ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(project.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            if (project.archived) Text("Archived", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (project.description.isNotBlank()) Text(project.description, style = MaterialTheme.typography.bodySmall)
                        if (project.instructions.isNotBlank()) {
                            Text("Project instructions", style = MaterialTheme.typography.labelMedium)
                            Text(project.instructions, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            "Updated ${workspaceTime(project.updatedAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                enabled = !busy,
                                onClick = {
                                    editorProject = project
                                    editorOpen = true
                                },
                            ) { Text("Edit") }
                            OutlinedButton(
                                enabled = !busy,
                                onClick = {
                                    scope.launch {
                                        busy = true
                                        val updated = withContext(Dispatchers.IO) {
                                            store.saveProject(
                                                id = project.id,
                                                title = project.title,
                                                description = project.description,
                                                instructions = project.instructions,
                                                archived = !project.archived,
                                            )
                                        }
                                        revision += 1
                                        busy = false
                                        onStatus(if (updated.archived) "Project archived." else "Project restored.")
                                    }
                                },
                            ) { Text(if (project.archived) "Restore" else "Archive") }
                            TextButton(enabled = !busy, onClick = { deleteProject = project }) { Text("Delete") }
                        }
                    }
                }
            }
        }
    }

    if (editorOpen) {
        WorkspaceProjectEditorDialog(
            initial = editorProject,
            busy = busy,
            onDismiss = { if (!busy) editorOpen = false },
            onSave = { title, description, instructions ->
                scope.launch {
                    busy = true
                    val result = runCatching {
                        withContext(Dispatchers.IO) {
                            store.saveProject(editorProject?.id, title, description, instructions, editorProject?.archived == true)
                        }
                    }
                    busy = false
                    result.onSuccess {
                        editorOpen = false
                        editorProject = null
                        revision += 1
                        onStatus("Project saved on this device.")
                    }.onFailure { onStatus(it.message ?: "Could not save this project.") }
                }
            },
        )
    }

    deleteProject?.let { project ->
        AlertDialog(
            onDismissRequest = { if (!busy) deleteProject = null },
            title = { Text("Delete project?") },
            text = { Text("“${project.title}” and its saved project instructions will be removed from this device.") },
            confirmButton = {
                Button(enabled = !busy, onClick = {
                    scope.launch {
                        busy = true
                        val removed = withContext(Dispatchers.IO) { store.deleteProject(project.id) }
                        busy = false
                        deleteProject = null
                        revision += 1
                        onStatus(if (removed) "Project deleted." else "Project was already removed.")
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { deleteProject = null }) { Text("Keep project") } },
        )
    }
}

@Composable
private fun WorkspaceProjectEditorDialog(
    initial: WorkspaceProject?,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit,
) {
    var title by remember(initial?.id) { mutableStateOf(initial?.title.orEmpty()) }
    var description by remember(initial?.id) { mutableStateOf(initial?.description.orEmpty()) }
    var instructions by remember(initial?.id) { mutableStateOf(initial?.instructions.orEmpty()) }
    var validation by remember(initial?.id) { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New project" else "Edit project") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it.take(140) }, label = { Text("Project name") }, singleLine = true)
                OutlinedTextField(description, { description = it.take(1000) }, label = { Text("Description") }, minLines = 2)
                OutlinedTextField(instructions, { instructions = it.take(2000) }, label = { Text("Working instructions") }, minLines = 2)
                validation?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(enabled = !busy, onClick = {
                if (!isValidWorkspaceProject(title, description, instructions)) {
                    validation = "Enter a project name and keep each field within its character limit."
                } else onSave(title, description, instructions)
            }) { Text(if (busy) "Saving…" else "Save project") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun WorkspaceTasksScreen(
    onBackToWorkspace: () -> Unit,
    onOpenToday: () -> Unit,
    onStatus: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { LocalMemoryCore(context) }
    var tasks by remember { mutableStateOf(emptyList<CommitmentRecord>()) }
    var showCompleted by rememberSaveable { mutableStateOf(false) }
    var refreshKey by remember { mutableStateOf(0) }
    var busyId by remember { mutableStateOf<String?>(null) }

    suspend fun refresh() {
        tasks = store.listCommitments(
            MemoryScopePolicy.PERSONAL_USER,
            MemoryScopePolicy.PERSONAL_CLIENT,
            includeClosed = true,
            limit = 500,
        )
    }
    LaunchedEffect(refreshKey) { runCatching { refresh() } }

    val visible = tasks.filter { it.status.isOpen != showCompleted }
    val sections = visible.groupBy {
        when {
            it.status == CommitmentStatus.PROPOSED || it.conflictWithId != null -> "Needs review"
            it.status == CommitmentStatus.WAITING -> "Waiting"
            it.status == CommitmentStatus.BLOCKED -> "Blocked"
            it.status == CommitmentStatus.SNOOZED -> "Snoozed"
            it.status == CommitmentStatus.COMPLETED -> "Done"
            it.status == CommitmentStatus.CANCELLED -> "Dismissed"
            else -> "Active"
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        WorkspaceSecondaryHeader("Tasks", onBackToWorkspace)
        Text(
            "Tasks here are the commitments saved in Today. Status changes are written to the same local store.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onOpenToday) { Text("Add or edit in Today") }
            OutlinedButton(onClick = { showCompleted = !showCompleted }) {
                Text(if (showCompleted) "Show open tasks" else "Show completed")
            }
            TextButton(onClick = { refreshKey += 1 }) { Text("Refresh") }
        }
        if (visible.isEmpty()) {
            WorkspaceEmptyState(
                title = if (showCompleted) "No completed tasks" else "No open tasks",
                detail = if (showCompleted) "Completed items from Today will appear here." else "Add a task or reminder in Today to see it here.",
            )
        } else {
            sections.forEach { (section, sectionTasks) ->
                Text(section, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                sectionTasks.forEach { task ->
                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(modifier = Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(task.title, style = MaterialTheme.typography.titleSmall)
                            val due = task.dueLabel ?: task.dueAtMillis?.let(::workspaceTime)
                            if (!due.isNullOrBlank()) Text("Due $due", style = MaterialTheme.typography.bodySmall)
                            Text(
                                "${task.status.label} · ${task.priority.value.replaceFirstChar { it.uppercase() }} · ${task.sourceType.displayLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (!task.userConfirmed) Text("Awaiting your confirmation", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (task.status == CommitmentStatus.PROPOSED || task.conflictWithId != null) {
                                    OutlinedButton(onClick = onOpenToday) { Text("Review in Today") }
                                } else {
                                    val nextStatus = if (task.status == CommitmentStatus.COMPLETED || task.status == CommitmentStatus.CANCELLED) {
                                        CommitmentStatus.ACTIVE
                                    } else CommitmentStatus.COMPLETED
                                    Button(
                                        enabled = busyId != task.id,
                                        onClick = {
                                            scope.launch {
                                                busyId = task.id
                                                val updated = runCatching {
                                                    store.updateCommitmentStatus(
                                                        MemoryScopePolicy.PERSONAL_USER,
                                                        MemoryScopePolicy.PERSONAL_CLIENT,
                                                        task.id,
                                                        nextStatus,
                                                    )
                                                }.getOrDefault(false)
                                                busyId = null
                                                if (updated) {
                                                    refreshKey += 1
                                                    onStatus(if (nextStatus == CommitmentStatus.COMPLETED) "Task marked done." else "Task reopened.")
                                                } else onStatus("Task could not be updated. Refresh and retry.")
                                            }
                                        },
                                    ) { Text(if (nextStatus == CommitmentStatus.COMPLETED) "Mark done" else "Reopen") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun WorkspaceActivityScreen(
    onBackToWorkspace: () -> Unit,
    onStatus: (String) -> Unit = {}, 
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val store = remember(context) { LocalMemoryCore(context) }
    var entries by remember { mutableStateOf(emptyList<AuditLedgerEntry>()) }
    var expandedSequence by rememberSaveable { mutableStateOf<Long?>(null) }
    var revision by remember { mutableStateOf(0) }
    LaunchedEffect(revision) {
        entries = runCatching { store.listAuditEntries(limit = 100) }.getOrDefault(emptyList())
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        WorkspaceSecondaryHeader("Activity", onBackToWorkspace)
        Text(
            "Recent local actions recorded in Zalmoxis’s audit ledger. This list reflects stored events; it does not imply that every background operation is independently monitored.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = { revision += 1 }) { Text("Refresh") }
        if (entries.isEmpty()) {
            WorkspaceEmptyState("No activity recorded", "Actions will appear here when the app writes them to its local audit ledger.")
        } else {
            entries.forEach { entry ->
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(entry.action.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(entry.timestamp))} · item ${entry.nodeId}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = {
                            expandedSequence = if (expandedSequence == entry.sequence) null else entry.sequence
                        }) { Text(if (expandedSequence == entry.sequence) "Hide integrity details" else "View integrity details") }
                        if (expandedSequence == entry.sequence) {
                            Text("Sequence ${entry.sequence}\nEntry hash: ${entry.entryHash}\nPrevious hash: ${entry.previousHash}", style = MaterialTheme.typography.labelSmall)
                            if (entry.details.isNotBlank()) Text(entry.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun WorkspaceAutomationsScreen(
    onBackToWorkspace: () -> Unit,
    onStatus: (String) -> Unit = {}, 
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { WorkspaceOperationsStore(context) }
    DisposableEffect(store) { onDispose { store.close() } }
    var automations by remember { mutableStateOf(emptyList<WorkspaceReminderAutomation>()) }
    var title by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    var minutes by rememberSaveable { mutableStateOf("60") }
    var trigger by rememberSaveable { mutableStateOf(WorkspaceAutomationTrigger.ONE_TIME) }
    var approveRecurring by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var revision by remember { mutableStateOf(0) }
    var deleteTarget by remember { mutableStateOf<WorkspaceReminderAutomation?>(null) }
    var confirmCancelAll by rememberSaveable { mutableStateOf(false) }
    var confirmSchedule by rememberSaveable { mutableStateOf(false) }
    var runHistory by remember { mutableStateOf(emptyMap<String, List<WorkspaceAutomationRun>>()) }

    suspend fun refresh() {
        val result = withContext(Dispatchers.IO) {
            val items = store.listReminders()
            items to items.associate { it.id to store.listRuns(it.id, limit = 5) }
        }
        automations = result.first
        runHistory = result.second
    }
    LaunchedEffect(revision) { runCatching { refresh() } }

    fun clearForm() {
        title = ""
        message = ""
        minutes = "60"
        trigger = WorkspaceAutomationTrigger.ONE_TIME
        approveRecurring = false
        editingId = null
        error = null
    }

    fun beginEdit(automation: WorkspaceReminderAutomation) {
        editingId = automation.id
        title = automation.title
        message = automation.message
        trigger = automation.trigger
        approveRecurring = automation.approved
        val remaining = ((automation.triggerAtMillis - System.currentTimeMillis()).coerceAtLeast(60_000L) / 60_000L)
        minutes = if (automation.trigger == WorkspaceAutomationTrigger.INTERVAL) {
            automation.intervalMinutes?.toString() ?: "15"
        } else remaining.toString()
        error = null
    }

    fun persistAutomation() {
        val now = System.currentTimeMillis()
        val intervalMinutes = if (trigger == WorkspaceAutomationTrigger.INTERVAL) minutes.trim().toIntOrNull() else null
        if (trigger == WorkspaceAutomationTrigger.ONE_TIME && reminderDelayMillis(minutes) == null) {
            error = "Choose a whole number of minutes from 1 to 525,600."
            return
        }
        if (trigger == WorkspaceAutomationTrigger.INTERVAL && (intervalMinutes == null || intervalMinutes !in 15..43_200)) {
            error = "Repeating reminders must use a whole interval from 15 to 43,200 minutes."
            return
        }
        val runAt = now + if (trigger == WorkspaceAutomationTrigger.INTERVAL) {
            requireNotNull(intervalMinutes).toLong() * 60_000L
        } else {
            requireNotNull(reminderDelayMillis(minutes))
        }
        val approved = trigger == WorkspaceAutomationTrigger.ONE_TIME || approveRecurring
        if (!isValidReminder(title, message, runAt, now) ||
            !isValidAutomationConfiguration(trigger, WorkspaceAutomationAction.LOCAL_NOTIFICATION, intervalMinutes, approved)
        ) {
            error = "Enter valid reminder details and approve the supported local notification action."
            return
        }
        val old = automations.firstOrNull { it.id == editingId }
        val nowRecord = System.currentTimeMillis()
        val record = WorkspaceReminderAutomation(
            id = editingId ?: UUID.randomUUID().toString(),
            title = title.trim(),
            message = message.trim(),
            triggerAtMillis = runAt,
            enabled = true,
            status = WorkspaceReminderStatus.SCHEDULED,
            lastRunAtMillis = null,
            lastError = null,
            workId = null,
            createdAt = old?.createdAt ?: nowRecord,
            updatedAt = nowRecord,
            trigger = trigger,
            action = WorkspaceAutomationAction.LOCAL_NOTIFICATION,
            intervalMinutes = intervalMinutes,
            approved = approved,
        )
        scope.launch {
            busy = true
            val result = runCatching {
                if (old != null) {
                    withContext(Dispatchers.IO) {
                        store.saveReminder(old.copy(enabled = false, status = WorkspaceReminderStatus.CANCELLED, workId = null))
                    }
                    WorkspaceReminderScheduler.cancel(context, old.id)
                }
                val saved = withContext(Dispatchers.IO) { store.saveReminder(record) }
                val workId = WorkspaceReminderScheduler.schedule(context, saved)
                withContext(Dispatchers.IO) { store.saveReminder(saved.copy(workId = workId)) }
            }
            busy = false
            result.onSuccess {
                confirmSchedule = false
                clearForm()
                revision += 1
                onStatus(if (old == null) "Automation approved and scheduled." else "Automation approved, updated and rescheduled.")
            }.onFailure {
                error = it.message ?: "Could not schedule this automation."
                onStatus(error.orEmpty())
            }
        }
    }

    fun requestSchedule() {
        if (trigger == WorkspaceAutomationTrigger.INTERVAL) {
            if (!approveRecurring) {
                error = "Approve recurring local notifications before scheduling."
                return
            }
            confirmSchedule = true
        } else {
            persistAutomation()
        }
    }

    fun pause(automation: WorkspaceReminderAutomation) {
        scope.launch {
            busy = true
            withContext(Dispatchers.IO) {
                store.saveReminder(automation.copy(enabled = false, status = WorkspaceReminderStatus.PAUSED, workId = null))
            }
            WorkspaceReminderScheduler.cancel(context, automation.id)
            revision += 1
            busy = false
            onStatus("Reminder paused.")
        }
    }

    fun resume(automation: WorkspaceReminderAutomation) {
        if (automation.trigger == WorkspaceAutomationTrigger.ONE_TIME && automation.triggerAtMillis <= System.currentTimeMillis()) {
            error = "This scheduled time has passed. Edit the reminder to choose a future time."
            return
        }
        scope.launch {
            busy = true
            val recurring = isRecurringReminder(automation)
            val nextTriggerAt = if (recurring) {
                System.currentTimeMillis() + requireNotNull(automation.intervalMinutes) * 60_000L
            } else automation.triggerAtMillis
            val scheduled = automation.copy(
                triggerAtMillis = nextTriggerAt,
                enabled = true,
                status = WorkspaceReminderStatus.SCHEDULED,
                lastError = null,
            )
            val saved = withContext(Dispatchers.IO) { store.saveReminder(scheduled) }
            val workId = WorkspaceReminderScheduler.schedule(context, saved)
            withContext(Dispatchers.IO) { store.saveReminder(saved.copy(workId = workId)) }
            revision += 1
            busy = false
            error = null
            onStatus(if (recurring) "Recurring automation resumed." else "Reminder resumed.")
        }
    }

    fun cancel(automation: WorkspaceReminderAutomation) {
        scope.launch {
            busy = true
            withContext(Dispatchers.IO) {
                store.saveReminder(automation.copy(enabled = false, status = WorkspaceReminderStatus.CANCELLED, workId = null))
            }
            WorkspaceReminderScheduler.cancel(context, automation.id)
            revision += 1
            busy = false
            onStatus("Reminder cancelled.")
        }
    }

    fun delete(automation: WorkspaceReminderAutomation) {
        scope.launch {
            busy = true
            withContext(Dispatchers.IO) {
                store.saveReminder(automation.copy(enabled = false, status = WorkspaceReminderStatus.CANCELLED, workId = null))
                store.deleteReminder(automation.id)
            }
            WorkspaceReminderScheduler.cancel(context, automation.id)
            deleteTarget = null
            revision += 1
            busy = false
            onStatus("Automation deleted.")
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        WorkspaceSecondaryHeader("Automations", onBackToWorkspace)
        Text(
            "Automations support one-time or repeating time triggers and the approved local notification action only. They do not use internet access or run device actions.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = title,
            onValueChange = { title = it.take(140) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Reminder title") },
            singleLine = true,
            enabled = !busy,
        )
        OutlinedTextField(
            value = message,
            onValueChange = { message = it.take(1100) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Message") },
            minLines = 2,
            enabled = !busy,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                enabled = !busy,
                onClick = {
                    trigger = WorkspaceAutomationTrigger.ONE_TIME
                    approveRecurring = false
                    error = null
                },
            ) { Text(if (trigger == WorkspaceAutomationTrigger.ONE_TIME) "✓ One time" else "One time") }
            OutlinedButton(
                enabled = !busy,
                onClick = {
                    trigger = WorkspaceAutomationTrigger.INTERVAL
                    error = null
                },
            ) { Text(if (trigger == WorkspaceAutomationTrigger.INTERVAL) "✓ Repeat" else "Repeat") }
        }
        OutlinedTextField(
            value = minutes,
            onValueChange = { minutes = it.filter(Char::isDigit).take(7) },
            modifier = Modifier.fillMaxWidth(),
            label = {
                Text(
                    if (trigger == WorkspaceAutomationTrigger.ONE_TIME) {
                        "Run in how many minutes? (1–525,600)"
                    } else {
                        "Repeat every how many minutes? (15–43,200)"
                    },
                )
            },
            singleLine = true,
            enabled = !busy,
        )
        Text("Action: ${WorkspaceAutomationAction.LOCAL_NOTIFICATION.label}", style = MaterialTheme.typography.labelMedium)
        if (trigger == WorkspaceAutomationTrigger.INTERVAL) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = approveRecurring,
                    onCheckedChange = { approveRecurring = it },
                    enabled = !busy,
                )
                Text("I approve recurring local notifications for this message.")
            }
            Text(
                "WorkManager timing is approximate and battery-aware. The first run is scheduled after one interval; Android notification permission is required at delivery.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                "Android notifications must be enabled when the reminder is due. A delivery failure is recorded here.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        TextButton(onClick = { revision += 1 }, enabled = !busy) { Text("Refresh status and run history") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = ::requestSchedule,
                enabled = !busy && (trigger == WorkspaceAutomationTrigger.ONE_TIME || approveRecurring),
            ) {
                Text(
                    if (busy) "Saving…"
                    else if (trigger == WorkspaceAutomationTrigger.INTERVAL) "Approve and schedule repeat"
                    else if (editingId == null) "Schedule reminder"
                    else "Save changes",
                )
            }
            if (editingId != null) TextButton(onClick = ::clearForm, enabled = !busy) { Text("Discard edit") }
            OutlinedButton(onClick = {
                runCatching { WorkspaceReminderScheduler.openNotificationSettings(context) }
                    .onFailure { error = "Could not open Android notification settings." }
            }) { Text("Notification settings") }
        }

        if (automations.isEmpty()) {
            WorkspaceEmptyState("No automations yet", "Create a one-time or repeating local notification above.")
        } else {
            Text("Scheduled and past runs", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            automations.forEach { automation ->
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(automation.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(automation.message, style = MaterialTheme.typography.bodySmall)
                        Text(
                            if (isRecurringReminder(automation)) {
                                "${automation.status.label} · ${if (automation.enabled) "enabled" else "disabled"} · every ${automation.intervalMinutes} min · next eligible about ${workspaceTime(automation.triggerAtMillis)}"
                            } else {
                                "${automation.status.label} · ${if (automation.enabled) "enabled" else "disabled"} · ${workspaceTime(automation.triggerAtMillis)}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        automation.lastRunAtMillis?.let { Text("Last run: ${workspaceTime(it)}", style = MaterialTheme.typography.labelSmall) }
                        automation.lastError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                        val runs = runHistory[automation.id].orEmpty()
                        if (runs.isNotEmpty()) {
                            Text("Recent run history", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            runs.forEach { run ->
                                Text(
                                    "${workspaceTime(run.ranAtMillis)} · ${run.status.label}${run.error?.let { " · $it" }.orEmpty()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (run.status == WorkspaceReminderStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            Text("No runs recorded yet.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (automation.status == WorkspaceReminderStatus.SCHEDULED || automation.status == WorkspaceReminderStatus.RUNNING) {
                                OutlinedButton(enabled = !busy, onClick = { pause(automation) }) { Text("Pause") }
                                OutlinedButton(enabled = !busy, onClick = { cancel(automation) }) { Text("Cancel") }
                            } else if (automation.status == WorkspaceReminderStatus.PAUSED) {
                                Button(enabled = !busy, onClick = { resume(automation) }) { Text("Resume") }
                            }
                            OutlinedButton(enabled = !busy, onClick = { beginEdit(automation) }) { Text("Edit") }
                            TextButton(enabled = !busy, onClick = { deleteTarget = automation }) { Text("Delete") }
                        }
                    }
                }
            }
            TextButton(enabled = !busy, onClick = { confirmCancelAll = true }) { Text("Cancel all scheduled reminders") }
        }
    }

    if (confirmSchedule) {
        AlertDialog(
            onDismissRequest = { if (!busy) confirmSchedule = false },
            title = { Text("Approve recurring automation?") },
            text = {
                Text(
                    "Zalmoxis will post “${title.trim()}” as a local Android notification every $minutes minutes. " +
                        "This uses WorkManager’s approximate, battery-aware timing. It will not connect to a service or perform device actions. " +
                        "You can pause or cancel it at any time.",
                )
            },
            confirmButton = {
                Button(enabled = !busy && approveRecurring, onClick = ::persistAutomation) {
                    Text("Approve and schedule")
                }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { confirmSchedule = false }) { Text("Go back") } },
        )
    }

    if (confirmCancelAll) {
        AlertDialog(
            onDismissRequest = { confirmCancelAll = false },
            title = { Text("Cancel all scheduled reminders?") },
            text = { Text("All scheduled one-time and repeating automations will be cancelled. Run history will be kept.") },
            confirmButton = {
                Button(enabled = !busy, onClick = {
                    scope.launch {
                        busy = true
                        val count = withContext(Dispatchers.IO) { store.cancelPendingReminders() }
                        WorkspaceReminderScheduler.cancelAll(context)
                        busy = false
                        confirmCancelAll = false
                        revision += 1
                        onStatus("$count scheduled reminder(s) cancelled.")
                    }
                }) { Text("Cancel all") }
            },
            dismissButton = { TextButton(onClick = { confirmCancelAll = false }) { Text("Keep reminders") } },
        )
    }
    deleteTarget?.let { automation ->
        AlertDialog(
            onDismissRequest = { if (!busy) deleteTarget = null },
            title = { Text("Delete automation?") },
            text = { Text("“${automation.title}” and its run details will be removed from this device.") },
            confirmButton = { Button(enabled = !busy, onClick = { delete(automation) }) { Text("Delete") } },
            dismissButton = { TextButton(enabled = !busy, onClick = { deleteTarget = null }) { Text("Keep") } },
        )
    }
}


@Composable
private fun WorkspaceSecondaryHeader(title: String, onBackToWorkspace: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        TextButton(onClick = onBackToWorkspace) { Text("Workspace") }
    }
}

@Composable
private fun WorkspaceDestinationLink(title: String, description: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(modifier = Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun WorkspaceEmptyState(title: String, detail: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun workspaceTime(millis: Long): String =
    SimpleDateFormat("EEE, d MMM yyyy · HH:mm", Locale.getDefault()).format(Date(millis))

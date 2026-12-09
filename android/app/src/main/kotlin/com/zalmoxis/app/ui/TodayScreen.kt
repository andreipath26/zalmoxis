package com.zalmoxis.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import android.content.Intent
import android.net.Uri
import android.util.Patterns
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.zalmoxis.app.CommitmentCaptureProposal
import com.zalmoxis.app.CommitmentEngine
import com.zalmoxis.app.CommitmentPriority
import com.zalmoxis.app.CommitmentRecord
import com.zalmoxis.app.CommitmentSourceType
import com.zalmoxis.app.CommitmentStatus
import com.zalmoxis.app.LocalMemoryCore
import com.zalmoxis.app.MemoryScopePolicy
import com.zalmoxis.app.RankedTodayItem
import com.zalmoxis.app.ZalmoxisV2
import kotlinx.coroutines.launch

/**
 * Local-first Today brief & commitment lifecycle screen.
 * Works immediately on fresh install with zero model setup, cloud account, or configuration.
 */
@Composable
internal fun TodayScreen(
    refreshSignal: Int = 0,
    onStatus: (String) -> Unit = {},
    onOpenKnowledge: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { LocalMemoryCore(context) }

    var allCommitments by remember { mutableStateOf(emptyList<CommitmentRecord>()) }
    var selectedFilter by rememberSaveable { mutableStateOf("today") }
    var quickInput by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<CommitmentRecord?>(null) }
    var editTitle by remember { mutableStateOf("") }
    var editDue by remember { mutableStateOf("") }
    var editNotes by remember { mutableStateOf("") }
    var editCounterparty by remember { mutableStateOf("") }
    var editResponsible by remember { mutableStateOf("") }
    var editRecurrence by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<CommitmentRecord?>(null) }
    val approvalInbox = remember(context) { TodayApprovalInbox(context) }
    var pendingApprovals by remember { mutableStateOf(approvalInbox.listPending()) }
    var pendingActionPreview by remember { mutableStateOf<TodayPendingApproval?>(null) }
    var followUpRecipientTarget by remember { mutableStateOf<CommitmentRecord?>(null) }
    var followUpRecipient by rememberSaveable { mutableStateOf("") }

    fun queueApproval(
        record: CommitmentRecord,
        request: com.zalmoxis.app.security.ActionPreviewRequest,
        triggerAtMillis: Long? = null,
        recipientEmail: String? = null,
    ): TodayPendingApproval? =
        runCatching {
            val item = approvalInbox.enqueue(record.id, request, triggerAtMillis, recipientEmail)
            pendingApprovals = approvalInbox.listPending()
            pendingActionPreview = item
            item
        }.onFailure { onStatus(it.message ?: "Could not save approval request.") }.getOrNull()

    fun requestReminderApproval(record: CommitmentRecord) {
        val triggerAt = record.dueAtMillis ?: (System.currentTimeMillis() + 3_600_000L)
        val preview = com.zalmoxis.app.security.ActionPreviewRequest(
            actionType = com.zalmoxis.app.security.ConsequentialActionType.SET_REMINDER,
            title = record.title,
            destination = "Local Zalmoxis Reminder Store",
            payloadSummary = "Reminder for '${record.title}' at ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(triggerAt))}",
            scopeDescription = "Local reminder only (no cloud sync or external messages).",
            expectedEffect = "Schedules a local reminder and audit entry.",
            undoOrCompensatingAction = "Dismiss or delete the commitment in Today.",
            sourceRef = record.sourceRef,
        )
        if (queueApproval(record, preview, triggerAt) != null) {
            onStatus("Reminder request saved to Approvals for review.")
        }
    }

    suspend fun refresh() {
        try {
            allCommitments = store.listCommitments(
                MemoryScopePolicy.PERSONAL_USER,
                MemoryScopePolicy.PERSONAL_CLIENT,
                includeClosed = true,
            )
        } catch (err: Exception) {
            onStatus(err.message ?: "Could not load Today commitments.")
        }
    }

    LaunchedEffect(store, refreshSignal) { refresh() }
    LaunchedEffect(approvalInbox, refreshSignal) { pendingApprovals = approvalInbox.listPending() }

    val now = System.currentTimeMillis()
    val rankedToday = remember(allCommitments, now) {
        CommitmentEngine.rankForToday(allCommitments, now)
    }
    val needsReviewCount = remember(allCommitments) {
        allCommitments.count { it.status == CommitmentStatus.PROPOSED || it.conflictWithId != null }
    }
    val snoozedItems = remember(allCommitments, now) {
        allCommitments.filter {
            it.status == CommitmentStatus.SNOOZED && (it.snoozedUntilMillis ?: 0L) > now
        }
    }
    val closedItems = remember(allCommitments) {
        allCommitments.filter { !it.status.isOpen }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TodayFocusSummary(
            attentionCount = rankedToday.size,
            needsReviewCount = needsReviewCount,
            modifier = Modifier.padding(bottom = 2.dp),
        )

        TodayPersonalDashboard(
            commitments = allCommitments,
            pendingApprovals = pendingApprovals,
            refreshSignal = refreshSignal,
            onEditCommitment = { record ->
                editing = record
                editTitle = record.title
                editDue = record.dueLabel.orEmpty()
                editNotes = record.notes.orEmpty()
                editCounterparty = record.counterparty.orEmpty()
                editResponsible = record.responsiblePerson.orEmpty()
                editRecurrence = record.recurrenceRule.orEmpty()
            },
            onCompleteCommitment = { record ->
                scope.launch {
                    busy = true
                    try {
                        val nextRecurring = store.completeAndScheduleRecurrence(
                            MemoryScopePolicy.PERSONAL_USER,
                            MemoryScopePolicy.PERSONAL_CLIENT,
                            record,
                        )
                        refresh()
                        onStatus(
                            if (nextRecurring != null) {
                                "Completed '${record.title}' and scheduled next ${nextRecurring.recurrenceRule} occurrence."
                            } else {
                                "Marked '${record.title}' complete."
                            }
                        )
                    } catch (error: Exception) {
                        onStatus(error.message ?: "Could not complete task.")
                    } finally {
                        busy = false
                    }
                }
            },
            onRequestReminder = ::requestReminderApproval,
            onRequestFollowUp = { record ->
                followUpRecipientTarget = record
                followUpRecipient = ""
            },
            onReviewApproval = { pendingActionPreview = it },
            onDismissApproval = {
                approvalInbox.remove(it.id)
                pendingApprovals = approvalInbox.listPending()
            },
            onRevokeDelegation = { onStatus("Standing delegation revoked.") },
        )

        // Quick Capture Card — works offline on first launch
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = ZalmoxisV2.panel,
            border = BorderStroke(1.dp, ZalmoxisV2.stroke),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = quickInput,
                    onValueChange = { quickInput = it.take(240) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Capture a commitment") },
                    placeholder = { Text("Capture tasks, deadlines, or follow-ups. One item per line.") },
                    minLines = 2,
                    maxLines = 4,
                    enabled = !busy,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        enabled = !busy && quickInput.isNotBlank(),
                        onClick = {
                            val raw = quickInput.trim()
                            scope.launch {
                                busy = true
                                try {
                                    val parsedItems = CommitmentEngine.parseBrainDump(raw)
                                    val proposals = parsedItems.ifEmpty {
                                        listOf(
                                            CommitmentEngine.parseFromChat("remind me to $raw")
                                                ?: CommitmentCaptureProposal(
                                                    title = raw.replaceFirstChar { it.uppercaseChar() },
                                                    priority = CommitmentPriority.NORMAL,
                                                    sourceType = CommitmentSourceType.MANUAL_TODAY,
                                                    sourceRef = "Today",
                                                    sourceExcerpt = raw,
                                                    explicitCapture = true,
                                                )
                                        )
                                    }.map { proposal ->
                                        proposal.copy(
                                            sourceType = CommitmentSourceType.MANUAL_TODAY,
                                            sourceRef = "Today",
                                            sourceExcerpt = raw,
                                            explicitCapture = true,
                                        )
                                    }
                                    var savedCount = 0
                                    var reviewCount = 0
                                    for (proposal in proposals) {
                                        val conflict = CommitmentEngine.detectDuplicateOrConflict(proposal, allCommitments)
                                        store.saveCommitment(
                                            MemoryScopePolicy.PERSONAL_USER,
                                            MemoryScopePolicy.PERSONAL_CLIENT,
                                            proposal = if (conflict != null) proposal.copy(uncertaintyNote = conflict.reason) else proposal,
                                            conflictWithId = conflict?.existingId,
                                        )
                                        savedCount++
                                        if (conflict != null) reviewCount++
                                    }
                                    quickInput = ""
                                    refresh()
                                    onStatus(
                                        if (reviewCount > 0) "Saved $savedCount items locally; $reviewCount need review."
                                        else "Saved $savedCount items locally to Today."
                                    )
                                } catch (error: Exception) {
                                    onStatus(error.message ?: "Could not save commitment.")
                                } finally {
                                    busy = false
                                }
                            }
                        },
                    ) { Text("Add to Today") }
                    TextButton(onClick = onOpenKnowledge, enabled = !busy) {
                        Text("Import document")
                    }
                }
            }
        }

        // Filter Chips
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = selectedFilter == "today",
                onClick = { selectedFilter = "today" },
                label = { Text("Today (${rankedToday.size})") },
            )
            FilterChip(
                selected = selectedFilter == "review",
                onClick = { selectedFilter = "review" },
                label = { Text("Needs review ($needsReviewCount)") },
            )
            FilterChip(
                selected = selectedFilter == "snoozed",
                onClick = { selectedFilter = "snoozed" },
                label = { Text("Snoozed (${snoozedItems.size})") },
            )
            FilterChip(
                selected = selectedFilter == "closed",
                onClick = { selectedFilter = "closed" },
                label = { Text("History (${closedItems.size})") },
            )
        }

        when (selectedFilter) {
            "today" -> {
                if (rankedToday.isEmpty()) {
                    EmptyTodayCard()
                } else {
                    rankedToday.forEach { ranked ->
                        TodayCommitmentCard(
                            ranked = ranked,
                            busy = busy,
                            onConfirm = {
                                scope.launch {
                                    busy = true
                                    try {
                                        store.confirmCommitment(MemoryScopePolicy.PERSONAL_USER, MemoryScopePolicy.PERSONAL_CLIENT, ranked.record.id)
                                        refresh()
                                        onStatus("Commitment confirmed and moved to Active.")
                                    } finally { busy = false }
                                }
                            },
                            onComplete = {
                                scope.launch {
                                    busy = true
                                    try {
                                        val nextRecurring = store.completeAndScheduleRecurrence(
                                            MemoryScopePolicy.PERSONAL_USER,
                                            MemoryScopePolicy.PERSONAL_CLIENT,
                                            ranked.record,
                                        )
                                        refresh()
                                        onStatus(
                                            if (nextRecurring != null) {
                                                "Completed '${ranked.record.title}' and scheduled next ${nextRecurring.recurrenceRule} occurrence."
                                            } else {
                                                "Marked '${ranked.record.title}' complete."
                                            }
                                        )
                                    } finally { busy = false }
                                }
                            },
                            onSetStatus = { nextStatus ->
                                scope.launch {
                                    busy = true
                                    try {
                                        store.updateCommitmentStatus(
                                            MemoryScopePolicy.PERSONAL_USER,
                                            MemoryScopePolicy.PERSONAL_CLIENT,
                                            ranked.record.id,
                                            nextStatus,
                                        )
                                        refresh()
                                        onStatus("Updated '${ranked.record.title}' to ${nextStatus.label}.")
                                    } finally { busy = false }
                                }
                            },
                            onSnooze = {
                                scope.launch {
                                    busy = true
                                    try {
                                        val until = System.currentTimeMillis() + 24L * 60L * 60L * 1000L
                                        store.updateCommitmentStatus(
                                            MemoryScopePolicy.PERSONAL_USER,
                                            MemoryScopePolicy.PERSONAL_CLIENT,
                                            ranked.record.id,
                                            CommitmentStatus.SNOOZED,
                                            snoozedUntilMillis = until,
                                        )
                                        refresh()
                                        onStatus("Snoozed '${ranked.record.title}' for 24 hours.")
                                    } finally { busy = false }
                                }
                            },
                            onDismiss = {
                                scope.launch {
                                    busy = true
                                    try {
                                        store.updateCommitmentStatus(
                                            MemoryScopePolicy.PERSONAL_USER,
                                            MemoryScopePolicy.PERSONAL_CLIENT,
                                            ranked.record.id,
                                            CommitmentStatus.CANCELLED,
                                        )
                                        refresh()
                                        onStatus("Dismissed '${ranked.record.title}'.")
                                    } finally { busy = false }
                                }
                            },
                            onEdit = {
                                editing = ranked.record
                                editTitle = ranked.record.title
                                editDue = ranked.record.dueLabel.orEmpty()
                                editNotes = ranked.record.notes.orEmpty()
                                editCounterparty = ranked.record.counterparty.orEmpty()
                                editResponsible = ranked.record.responsiblePerson.orEmpty()
                                editRecurrence = ranked.record.recurrenceRule.orEmpty()
                            },
                            onScheduleReminder = { requestReminderApproval(ranked.record) },
                            onDraftFollowUp = {
                                followUpRecipientTarget = ranked.record
                                followUpRecipient = ""
                            },
                            onDelete = { deleting = ranked.record },
                        )
                    }
                    var afternoonOnly by remember { mutableStateOf(false) }
                    val focusBlocks = remember(rankedToday, afternoonOnly) {
                        if (afternoonOnly) {
                            com.zalmoxis.app.expansion.GentleAfternoonReplanner.replanAfternoon(rankedToday)
                        } else {
                            com.zalmoxis.app.FocusTimePlanner.planDay(rankedToday)
                        }
                    }
                    if (focusBlocks.isNotEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        if (afternoonOnly) "Focus Plan (Afternoon)" else "Focus Time-Block Plan",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    TextButton(
                                        onClick = { afternoonOnly = !afternoonOnly },
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    ) {
                                        Text(if (afternoonOnly) "Full Day" else "Re-Plan Afternoon")
                                    }
                                }
                                focusBlocks.take(5).forEach { blk ->
                                    Text(
                                        "${blk.timeRangeLabel} · ${blk.title} (${blk.priority.name})",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            "review" -> {
                val reviewItems = rankedToday.filter {
                    it.record.status == CommitmentStatus.PROPOSED || it.record.conflictWithId != null
                }
                if (reviewItems.isEmpty()) {
                    Text(
                        "No pending suggestions or conflicts to review.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ZalmoxisV2.muted,
                    )
                } else {
                    reviewItems.forEach { ranked ->
                        TodayCommitmentCard(
                            ranked = ranked,
                            busy = busy,
                            onConfirm = {
                                scope.launch {
                                    busy = true
                                    try {
                                        store.confirmCommitment(MemoryScopePolicy.PERSONAL_USER, MemoryScopePolicy.PERSONAL_CLIENT, ranked.record.id)
                                        refresh()
                                        onStatus("Confirmed '${ranked.record.title}'.")
                                    } finally { busy = false }
                                }
                            },
                            onComplete = {
                                scope.launch {
                                    busy = true
                                    try {
                                        store.updateCommitmentStatus(
                                            MemoryScopePolicy.PERSONAL_USER,
                                            MemoryScopePolicy.PERSONAL_CLIENT,
                                            ranked.record.id,
                                            CommitmentStatus.COMPLETED,
                                        )
                                        refresh()
                                        onStatus("Marked complete.")
                                    } finally { busy = false }
                                }
                            },
                            onSnooze = {},
                            onDismiss = {
                                scope.launch {
                                    busy = true
                                    try {
                                        store.updateCommitmentStatus(
                                            MemoryScopePolicy.PERSONAL_USER,
                                            MemoryScopePolicy.PERSONAL_CLIENT,
                                            ranked.record.id,
                                            CommitmentStatus.CANCELLED,
                                        )
                                        refresh()
                                        onStatus("Dismissed suggestion.")
                                    } finally { busy = false }
                                }
                            },
                            onEdit = {
                                editing = ranked.record
                                editTitle = ranked.record.title
                                editDue = ranked.record.dueLabel.orEmpty()
                                editNotes = ranked.record.notes.orEmpty()
                                editCounterparty = ranked.record.counterparty.orEmpty()
                                editResponsible = ranked.record.responsiblePerson.orEmpty()
                                editRecurrence = ranked.record.recurrenceRule.orEmpty()
                            },
                            onDelete = { deleting = ranked.record },
                        )
                    }
                }
            }
            "snoozed" -> {
                if (snoozedItems.isEmpty()) {
                    Text("No snoozed commitments.", style = MaterialTheme.typography.bodyMedium, color = ZalmoxisV2.muted)
                } else {
                    snoozedItems.forEach { item ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = ZalmoxisV2.panel,
                            border = BorderStroke(1.dp, ZalmoxisV2.stroke),
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Snoozed · wakes ${item.snoozedUntilMillis?.let { CommitmentEngine.formatIsoDate(it) } ?: "later"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ZalmoxisV2.muted,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(enabled = !busy, onClick = {
                                        scope.launch {
                                            busy = true
                                            try {
                                                store.updateCommitmentStatus(
                                                    MemoryScopePolicy.PERSONAL_USER,
                                                    MemoryScopePolicy.PERSONAL_CLIENT,
                                                    item.id,
                                                    CommitmentStatus.ACTIVE,
                                                )
                                                refresh()
                                                onStatus("Moved '${item.title}' back to Today.")
                                            } finally { busy = false }
                                        }
                                    }) { Text("Resume now") }
                                    TextButton(enabled = !busy, onClick = { deleting = item }) { Text("Delete") }
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                if (closedItems.isEmpty()) {
                    Text("No completed or dismissed commitments yet.", style = MaterialTheme.typography.bodyMedium, color = ZalmoxisV2.muted)
                } else {
                    closedItems.forEach { item ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = ZalmoxisV2.panel,
                            border = BorderStroke(1.dp, ZalmoxisV2.stroke),
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(item.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    Text(item.status.label, style = MaterialTheme.typography.labelSmall, color = ZalmoxisV2.muted)
                                }
                                Text(
                                    "Source: ${item.sourceRef ?: item.sourceType.displayLabel} · rev ${item.revision}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ZalmoxisV2.muted,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(enabled = !busy, onClick = {
                                        scope.launch {
                                            busy = true
                                            try {
                                                store.updateCommitmentStatus(
                                                    MemoryScopePolicy.PERSONAL_USER,
                                                    MemoryScopePolicy.PERSONAL_CLIENT,
                                                    item.id,
                                                    CommitmentStatus.ACTIVE,
                                                )
                                                refresh()
                                                onStatus("Reopened '${item.title}'.")
                                            } finally { busy = false }
                                        }
                                    }) { Text("Reopen") }
                                    TextButton(enabled = !busy, onClick = { deleting = item }) { Text("Delete permanently") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editing?.let { item ->
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Edit commitment") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editTitle,
                        onValueChange = { editTitle = it.take(240) },
                        label = { Text("Title") },
                        singleLine = false,
                        maxLines = 3,
                    )
                    OutlinedTextField(
                        value = editDue,
                        onValueChange = { editDue = it.take(60) },
                        label = { Text("Due date (e.g. tomorrow, Friday, 2026-12-15)") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = editCounterparty,
                        onValueChange = { editCounterparty = it.take(120) },
                        label = { Text("Counterparty (optional)") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = editResponsible,
                        onValueChange = { editResponsible = it.take(120) },
                        label = { Text("Responsible person (optional)") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = editRecurrence,
                        onValueChange = { editRecurrence = it.take(24) },
                        label = { Text("Recurrence (DAILY, WEEKLY, MONTHLY, or blank)") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = editNotes,
                        onValueChange = { editNotes = it.take(500) },
                        label = { Text("Notes (optional)") },
                        maxLines = 3,
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = !busy && editTitle.isNotBlank(), onClick = {
                    scope.launch {
                        busy = true
                        try {
                            val parsedDue = if (editDue.isNotBlank()) {
                                CommitmentEngine.parseFromChat("remind me to task $editDue")
                            } else null
                            val updated = store.editCommitment(
                                MemoryScopePolicy.PERSONAL_USER,
                                MemoryScopePolicy.PERSONAL_CLIENT,
                                id = item.id,
                                expectedRevision = item.revision,
                                newTitle = editTitle,
                                newDueLabel = parsedDue?.dueLabel ?: editDue.takeIf { it.isNotBlank() },
                                newDueAtMillis = parsedDue?.dueAtMillis ?: item.dueAtMillis.takeIf { editDue == (item.dueLabel ?: "") },
                                newNotes = editNotes,
                                newCounterparty = editCounterparty,
                                newResponsiblePerson = editResponsible,
                                newRecurrenceRule = editRecurrence,
                            )
                            refresh()
                            editing = null
                            onStatus(if (updated) "Commitment updated." else "Commitment changed elsewhere; reload and retry.")
                        } catch (error: Exception) {
                            onStatus(error.message ?: "Could not update commitment.")
                        } finally { busy = false }
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editing = null }) { Text("Cancel") }
            },
        )
    }

    deleting?.let { item ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete commitment permanently?") },
            text = {
                Text("This permanently deletes '${item.title}' from local SQLite storage and records a cryptographic deletion certificate in the audit ledger.")
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    scope.launch {
                        busy = true
                        try {
                            val cert = store.hardDeleteCommitmentWithCertificate(
                                MemoryScopePolicy.PERSONAL_USER,
                                MemoryScopePolicy.PERSONAL_CLIENT,
                                item.id,
                            )
                            refresh()
                            deleting = null
                            onStatus("Deleted permanently · Cert ${cert.certificateId.take(18)} · SHA ${cert.certificateSha256.take(12)}…")
                        } catch (error: Exception) {
                            onStatus(error.message ?: "Could not delete commitment.")
                        } finally { busy = false }
                    }
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("Cancel") }
            },
        )
    }

    followUpRecipientTarget?.let { record ->
        AlertDialog(
            onDismissRequest = { followUpRecipientTarget = null },
            title = { Text("Choose follow-up recipient") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter the recipient address. Zalmoxis will open your email app for review; it will not send anything.")
                    OutlinedTextField(
                        value = followUpRecipient,
                        onValueChange = { followUpRecipient = it.take(254) },
                        label = { Text("Email address") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = Patterns.EMAIL_ADDRESS.matcher(followUpRecipient.trim()).matches(),
                    onClick = {
                        val recipient = followUpRecipient.trim()
                        val preview = com.zalmoxis.app.security.ActionPreviewRequest(
                            actionType = com.zalmoxis.app.security.ConsequentialActionType.CREATE_EMAIL_DRAFT,
                            title = "Follow-up: ${record.title}",
                            destination = "Email app compose window for $recipient",
                            payloadSummary = "To: $recipient\\nSubject: Follow-up: ${record.title}",
                            scopeDescription = "Opens a draft addressed to the recipient you chose; no message is sent by Zalmoxis.",
                            expectedEffect = "Opens your email app with this follow-up for your review.",
                            undoOrCompensatingAction = "Close or discard the draft in your email app.",
                            sourceRef = record.sourceRef,
                        )
                        if (queueApproval(record, preview, recipientEmail = recipient) != null) {
                            followUpRecipientTarget = null
                            onStatus("Follow-up request saved to Approvals for review.")
                        }
                    },
                ) { Text("Continue to review") }
            },
            dismissButton = { TextButton(onClick = { followUpRecipientTarget = null }) { Text("Cancel") } },
        )
    }

    pendingActionPreview?.let { pending ->
        ActionPreviewDialog(
            request = pending.request,
            onApproveAndExecute = { approval ->
                val (verified, reason) = com.zalmoxis.app.security.ActionApprovalPolicy.verifyApproval(pending.request, approval)
                if (!verified) {
                    onStatus(reason)
                } else {
                    runCatching {
                        when (pending.request.actionType) {
                            com.zalmoxis.app.security.ConsequentialActionType.CREATE_EMAIL_DRAFT -> {
                                val recipient = pending.recipientEmail?.takeIf { Patterns.EMAIL_ADDRESS.matcher(it).matches() }
                                    ?: error("Choose a valid email address before creating this draft.")
                                val intent = Intent(Intent.ACTION_SENDTO).apply {
                                    data = Uri.parse("mailto:${Uri.encode(recipient)}")
                                    putExtra(Intent.EXTRA_SUBJECT, pending.request.title)
                                    putExtra(Intent.EXTRA_TEXT, "Following up on: ${pending.request.title.removePrefix("Follow-up: ")}")
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(Intent.createChooser(intent, "Review follow-up draft"))
                                "Opened email composer for $recipient. Nothing was sent."
                            }
                            com.zalmoxis.app.security.ConsequentialActionType.SET_REMINDER -> {
                                val triggerAt = pending.triggerAtMillis ?: error("Reminder time is missing.")
                                val result = com.zalmoxis.app.skills.AlarmReminderSkill.setReminder(pending.request.title, triggerAt)
                                com.zalmoxis.app.proactive.BackgroundCommitmentWorker.ensureScheduled(context)
                                "${result.message} (Audit ${result.auditHash.take(12)}…)"
                            }
                            else -> error("This action is not supported from Today.")
                        }
                    }.onSuccess { message ->
                        approvalInbox.remove(pending.id)
                        pendingApprovals = approvalInbox.listPending()
                        pendingActionPreview = null
                        onStatus(message)
                    }.onFailure { error ->
                        onStatus(error.message ?: "Could not complete approved action.")
                    }
                }
            },
            onDismiss = { pendingActionPreview = null },
        )
    }
}

@Composable
private fun EmptyTodayCard() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = ZalmoxisV2.panel,
        border = BorderStroke(1.dp, ZalmoxisV2.stroke),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Nothing pending for Today", style = MaterialTheme.typography.titleMedium)
            Text(
                "Capture one above, type \"Remind me to ...\" in Chat, share a message from another app, or import a note/invoice in Knowledge.",
                style = MaterialTheme.typography.bodySmall,
                color = ZalmoxisV2.muted,
            )
        }
    }
}

@Composable
private fun TodayCommitmentCard(
    ranked: RankedTodayItem,
    busy: Boolean,
    onConfirm: () -> Unit,
    onComplete: () -> Unit,
    onSetStatus: (CommitmentStatus) -> Unit = {},
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onScheduleReminder: () -> Unit = {},
    onDraftFollowUp: () -> Unit = {},
    onDelete: () -> Unit,
) {
    val item = ranked.record
    val borderColor = when {
        item.conflictWithId != null || ranked.isOverdue -> MaterialTheme.colorScheme.error
        item.status == CommitmentStatus.PROPOSED -> ZalmoxisV2.accent
        else -> ZalmoxisV2.stroke
    }
    val statusBadge = when {
        item.conflictWithId != null -> "CONFLICT"
        item.status == CommitmentStatus.PROPOSED -> "NEEDS REVIEW"
        ranked.isOverdue -> "OVERDUE"
        ranked.isDueToday -> "DUE TODAY"
        else -> item.status.label.uppercase()
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = ZalmoxisV2.panel,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    statusBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (ranked.isOverdue || item.conflictWithId != null) MaterialTheme.colorScheme.error else ZalmoxisV2.accent,
                    fontWeight = FontWeight.SemiBold,
                )
                item.dueLabel?.let { due ->
                    Text(
                        "Due $due",
                        style = MaterialTheme.typography.labelSmall,
                        color = ZalmoxisV2.muted,
                    )
                }
            }
            Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
            Text(
                "Why surfaced: ${ranked.whySurfaced}",
                style = MaterialTheme.typography.bodySmall,
                color = ZalmoxisV2.muted,
            )
            val metaLine = listOfNotNull(
                item.counterparty?.takeIf { it.isNotBlank() }?.let { "With: $it" },
                item.responsiblePerson?.takeIf { it.isNotBlank() }?.let { "Owner: $it" },
                item.recurrenceRule?.takeIf { it.isNotBlank() }?.let { "Repeats: $it" },
            ).joinToString(" · ")
            if (metaLine.isNotBlank()) {
                Text(metaLine, style = MaterialTheme.typography.labelSmall, color = ZalmoxisV2.muted)
            }
            item.uncertaintyNote?.let { note ->
                Text(
                    "Note: $note",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            item.notes?.let { notes ->
                Text(notes, style = MaterialTheme.typography.bodySmall)
            }
            item.sourceExcerpt?.takeIf { it != item.title }?.let { excerpt ->
                Text(
                    "Evidence (${item.sourceRef ?: item.sourceType.displayLabel}): \"${excerpt.take(140)}\"",
                    style = MaterialTheme.typography.labelSmall,
                    color = ZalmoxisV2.muted,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (item.status == CommitmentStatus.PROPOSED || item.conflictWithId != null) {
                    Button(onClick = onConfirm, enabled = !busy) { Text("Confirm") }
                    OutlinedButton(onClick = onEdit, enabled = !busy) { Text("Edit") }
                    TextButton(onClick = onDismiss, enabled = !busy) { Text("Dismiss") }
                } else {
                    Button(onClick = onComplete, enabled = !busy) { Text("Done") }
                    OutlinedButton(onClick = { onSetStatus(CommitmentStatus.WAITING) }, enabled = !busy && item.status != CommitmentStatus.WAITING) {
                        Text("Wait")
                    }
                    OutlinedButton(onClick = { onSetStatus(CommitmentStatus.BLOCKED) }, enabled = !busy && item.status != CommitmentStatus.BLOCKED) {
                        Text("Block")
                    }
                    OutlinedButton(onClick = onSnooze, enabled = !busy) { Text("Snooze 24h") }
                    OutlinedButton(onClick = onScheduleReminder, enabled = !busy) { Text("Remind") }
                    OutlinedButton(onClick = onDraftFollowUp, enabled = !busy) { Text("Follow-Up") }
                    TextButton(onClick = onEdit, enabled = !busy) { Text("Edit") }
                    TextButton(onClick = onDelete, enabled = !busy) { Text("Delete") }
                }
            }
        }
    }
}

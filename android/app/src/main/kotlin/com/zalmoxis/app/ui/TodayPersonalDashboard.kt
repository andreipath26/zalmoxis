package com.zalmoxis.app.ui

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.provider.Settings
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.zalmoxis.app.CommitmentRecord
import com.zalmoxis.app.CommitmentStatus
import com.zalmoxis.app.ZalmoxisV2
import com.zalmoxis.app.proactive.KnowledgeGapPrompt
import com.zalmoxis.app.proactive.ProperKnowledgeGapDetector
import com.zalmoxis.app.proactive.ActiveFocusTracker
import com.zalmoxis.app.security.ScopedDelegationStore
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal data class TodayCalendarEvent(
    val id: Long,
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val location: String?,
    val allDay: Boolean,
)

/** Only reads Android CalendarContract after READ_CALENDAR is granted. */
internal object TodayCalendarReader {
    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun dayWindow(nowMillis: Long, timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()): Pair<Long, Long> {
        val start = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val end = start.clone() as Calendar
        end.add(Calendar.DAY_OF_YEAR, 1)
        return start.timeInMillis to end.timeInMillis
    }

    suspend fun readToday(context: Context, nowMillis: Long = System.currentTimeMillis()): List<TodayCalendarEvent> =
        withContext(Dispatchers.IO) {
            if (!hasPermission(context)) return@withContext emptyList()
            val (start, end) = dayWindow(nowMillis)
            val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
                ContentUris.appendId(it, start)
                ContentUris.appendId(it, end)
            }.build()
            val columns = arrayOf(
                CalendarContract.Instances._ID,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.EVENT_LOCATION,
                CalendarContract.Instances.ALL_DAY,
            )
            runCatching {
                val events = mutableListOf<TodayCalendarEvent>()
                context.contentResolver.query(
                    uri,
                    columns,
                    null,
                    null,
                    "${CalendarContract.Instances.BEGIN} ASC",
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances._ID)
                    val beginCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
                    val endCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.END)
                    val titleCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
                    val locationCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_LOCATION)
                    val allDayCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
                    while (cursor.moveToNext()) {
                        val begin = cursor.getLong(beginCol)
                        val finish = cursor.getLong(endCol)
                        if (finish <= begin) continue
                        events += TodayCalendarEvent(
                            id = cursor.getLong(idCol),
                            title = cursor.getString(titleCol)?.takeIf(String::isNotBlank) ?: "Busy",
                            startMillis = begin,
                            endMillis = finish,
                            location = if (cursor.isNull(locationCol)) null else cursor.getString(locationCol)?.takeIf(String::isNotBlank),
                            allDay = cursor.getInt(allDayCol) != 0,
                        )
                    }
                }
                events
            }.getOrDefault(emptyList())
        }
}

internal data class TodayDashboardProjection(
    val openTasks: List<CommitmentRecord>,
    val upcomingDeadlines: List<CommitmentRecord>,
    val waitingFollowUps: List<CommitmentRecord>,
    val delegatedWork: List<CommitmentRecord>,
    val knowledgeGaps: List<KnowledgeGapPrompt>,
    val blockedWork: List<CommitmentRecord>,
)

internal object TodayDashboardPolicy {
    private const val WEEK_MS = 7L * 24 * 60 * 60 * 1000

    fun project(records: List<CommitmentRecord>, nowMillis: Long): TodayDashboardProjection {
        val open = records.filter { it.status.isOpen && it.status != CommitmentStatus.SNOOZED }
        return TodayDashboardProjection(
            openTasks = open.filter { it.status != CommitmentStatus.WAITING }
                .sortedWith(compareByDescending<CommitmentRecord> { it.priority.weight }.thenBy { it.dueAtMillis ?: Long.MAX_VALUE }),
            upcomingDeadlines = open.filter { it.dueAtMillis != null && it.dueAtMillis!! <= nowMillis + WEEK_MS }
                .sortedBy { it.dueAtMillis },
            waitingFollowUps = open.filter { it.status == CommitmentStatus.WAITING }
                .sortedBy { it.createdAt },
            delegatedWork = open.filter { !it.responsiblePerson.isNullOrBlank() }
                .sortedBy { it.dueAtMillis ?: Long.MAX_VALUE },
            knowledgeGaps = ProperKnowledgeGapDetector.detectGaps(open).take(6),
            blockedWork = ActiveFocusTracker.analyzeObstacles(open)
                .filter { it.status == CommitmentStatus.BLOCKED }
                .mapNotNull { item -> open.firstOrNull { it.id == item.commitmentId } }
                .take(6),
        )
    }
}

@Composable
internal fun TodayPersonalDashboard(
    commitments: List<CommitmentRecord>,
    pendingApprovals: List<TodayPendingApproval>,
    refreshSignal: Int,
    onEditCommitment: (CommitmentRecord) -> Unit,
    onCompleteCommitment: (CommitmentRecord) -> Unit,
    onRequestReminder: (CommitmentRecord) -> Unit,
    onRequestFollowUp: (CommitmentRecord) -> Unit,
    onReviewApproval: (TodayPendingApproval) -> Unit,
    onDismissApproval: (TodayPendingApproval) -> Unit,
    onRevokeDelegation: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val now = System.currentTimeMillis()
    val projection = remember(commitments, now) { TodayDashboardPolicy.project(commitments, now) }
    val context = LocalContext.current
    var calendarPermission by remember(context) { mutableStateOf(TodayCalendarReader.hasPermission(context)) }
    var calendarPermissionDenied by remember { mutableStateOf(false) }
    var calendarEvents by remember { mutableStateOf(emptyList<TodayCalendarEvent>()) }
    var calendarLoading by remember { mutableStateOf(false) }
    var calendarReadRevision by remember { mutableStateOf(0) }
    val calendarLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        calendarPermission = granted
        calendarPermissionDenied = !granted
        if (granted) calendarReadRevision++
    }
    val delegationStore = remember(context) { ScopedDelegationStore(context) }
    var activeGrants by remember(context) {
        mutableStateOf(delegationStore.listGrants().filter { it.isActive(now) })
    }

    LaunchedEffect(refreshSignal) {
        calendarPermission = TodayCalendarReader.hasPermission(context)
        activeGrants = delegationStore.listGrants().filter { it.isActive() }
    }

    LaunchedEffect(calendarPermission, refreshSignal, calendarReadRevision) {
        if (calendarPermission) {
            calendarLoading = true
            calendarEvents = TodayCalendarReader.readToday(context)
            calendarLoading = false
        } else {
            calendarEvents = emptyList()
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        DashboardPanel(title = "Appointments") {
            if (!calendarPermission) {
                Text(
                    "Connect your device calendar to show real appointments. Nothing is read until you grant permission.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Button(onClick = { calendarLauncher.launch(Manifest.permission.READ_CALENDAR) }) {
                    Text("Connect calendar")
                }
                if (calendarPermissionDenied) {
                    Text("Calendar permission was denied. You can enable it in app settings.", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(intent)
                    }) { Text("Open app settings") }
                }
            } else if (calendarLoading) {
                Text("Loading today's calendar…", style = MaterialTheme.typography.bodySmall)
            } else if (calendarEvents.isEmpty()) {
                Text("No appointments found in your device calendar today.", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { calendarReadRevision++ }) { Text("Refresh calendar") }
            } else {
                calendarEvents.take(6).forEach { event ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(event.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            buildString {
                                append(if (event.allDay) "All day" else "${timeLabel(event.startMillis)}–${timeLabel(event.endMillis)}")
                                event.location?.let { append(" · $it") }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = ZalmoxisV2.muted,
                        )
                    }
                }
                TextButton(onClick = { calendarReadRevision++ }) { Text("Refresh calendar") }
            }
        }

        DashboardPanel(title = "Tasks · ${projection.openTasks.size}") {
            if (projection.openTasks.isEmpty()) {
                Text("No open tasks right now.", style = MaterialTheme.typography.bodySmall)
            } else {
                projection.openTasks.take(7).forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(item.title, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                listOfNotNull(item.status.label, item.dueLabel ?: item.dueAtMillis?.let { dateLabel(it) }).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = ZalmoxisV2.muted,
                            )
                        }
                        Column {
                            TextButton(onClick = { onEditCommitment(item) }) { Text("Edit") }
                            TextButton(onClick = { onCompleteCommitment(item) }) { Text("Done") }
                        }
                    }
                }
            }
        }

        DashboardPanel(title = "Deadlines · ${projection.upcomingDeadlines.size}") {
            if (projection.upcomingDeadlines.isEmpty()) {
                Text("No open commitment deadlines in the next 7 days.", style = MaterialTheme.typography.bodySmall)
            } else {
                projection.upcomingDeadlines.take(7).forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(item.title, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                item.dueLabel ?: item.dueAtMillis?.let { dateLabel(it) }.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error.takeIf { item.dueAtMillis!! < now } ?: ZalmoxisV2.muted,
                            )
                        }
                        Column {
                            TextButton(onClick = { onEditCommitment(item) }) { Text("Edit") }
                            TextButton(onClick = { onRequestReminder(item) }) { Text("Remind") }
                        }
                    }
                }
            }
        }

        if (projection.waitingFollowUps.isNotEmpty()) {
            DashboardPanel(title = "Follow-ups · ${projection.waitingFollowUps.size}") {
                projection.waitingFollowUps.take(6).forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(item.title, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Waiting ${((now - item.createdAt).coerceAtLeast(0L) / 86_400_000L)} days",
                                style = MaterialTheme.typography.bodySmall,
                                color = ZalmoxisV2.muted,
                            )
                        }
                        TextButton(onClick = { onRequestFollowUp(item) }) { Text("Prepare draft") }
                    }
                }
            }
        }

        if (projection.knowledgeGaps.isNotEmpty() || projection.blockedWork.isNotEmpty()) {
            DashboardPanel(title = "Proactive check-ins") {
                projection.knowledgeGaps.forEach { gap ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(gap.question, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = {
                            commitments.firstOrNull { it.id == gap.commitmentId }?.let(onEditCommitment)
                        }) { Text("Update commitment") }
                    }
                }
                projection.blockedWork.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(item.title, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { onEditCommitment(item) }) { Text("Review blocker") }
                    }
                }
            }
        }

        DashboardPanel(title = "Delegated work · ${projection.delegatedWork.size + activeGrants.size}") {
            if (projection.delegatedWork.isEmpty() && activeGrants.isEmpty()) {
                Text("No work assigned to others and no active standing delegation scopes.", style = MaterialTheme.typography.bodySmall)
            }
            projection.delegatedWork.take(6).forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(item.title, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${item.responsiblePerson} · ${item.status.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = ZalmoxisV2.muted,
                        )
                    }
                    TextButton(onClick = { onEditCommitment(item) }) { Text("Edit") }
                }
            }
            activeGrants.forEach { grant ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(grant.capability.label, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "${grant.scopeLabel} · until ${dateLabel(grant.expiresAtMillis)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ZalmoxisV2.muted,
                        )
                    }
                    TextButton(onClick = {
                        activeGrants = delegationStore.revokeGrant(grant.grantId).filter { it.isActive() }
                        onRevokeDelegation(grant.grantId)
                    }) { Text("Revoke") }
                }
            }
        }

        DashboardPanel(title = "Approvals · ${pendingApprovals.size}") {
            if (pendingApprovals.isEmpty()) {
                Text("No actions are waiting for approval.", style = MaterialTheme.typography.bodySmall)
            } else {
                pendingApprovals.forEach { pending ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(pending.request.title, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${pending.request.actionType.label} · ${dateLabel(pending.createdAtMillis)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = ZalmoxisV2.muted,
                            )
                        }
                        TextButton(onClick = { onReviewApproval(pending) }) { Text("Review") }
                        TextButton(onClick = { onDismissApproval(pending) }) { Text("Dismiss") }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardPanel(title: String, content: @Composable () -> Unit) {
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
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

private fun dateLabel(millis: Long): String =
    SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(millis))

private fun timeLabel(millis: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))

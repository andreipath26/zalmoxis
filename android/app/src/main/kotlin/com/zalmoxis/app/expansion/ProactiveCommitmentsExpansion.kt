package com.zalmoxis.app.expansion

import com.zalmoxis.app.CommitmentCaptureProposal
import com.zalmoxis.app.CommitmentEngine
import com.zalmoxis.app.CommitmentPriority
import com.zalmoxis.app.CommitmentRecord
import com.zalmoxis.app.CommitmentSourceType
import java.util.Calendar
import java.util.Locale

/**
 * 50-Point Expansion — Batch 3 (#21–#30): Proactive Agency, Commitments & Daily Briefs.
 */

// #21: Opt-in local-only NotificationListener commitment extractor
object NotificationCommitmentExtractor {
    private val allowedPackages = setOf(
        "com.whatsapp",
        "com.Slack",
        "com.google.android.gm",
        "com.google.android.apps.messaging",
    )

    fun extractFromNotification(
        packageName: String,
        sender: String,
        text: String,
        consentGranted: Boolean,
    ): CommitmentCaptureProposal? {
        if (!consentGranted || !allowedPackages.contains(packageName)) return null
        val normalized = text.trim()
        if (normalized.length < 8) return null
        val looksActionable = listOf("please", "can you", "need to", "send", "review", "by ", "tomorrow", "eod")
            .any { normalized.contains(it, ignoreCase = true) }
        if (!looksActionable) return null
        return CommitmentCaptureProposal(
            title = "${sender.ifBlank { packageName }}: ${normalized.take(80)}",
            notes = normalized,
            priority = if (normalized.contains("urgent", ignoreCase = true) || normalized.contains("asap", ignoreCase = true)) {
                CommitmentPriority.HIGH
            } else {
                CommitmentPriority.NORMAL
            },
            sourceType = CommitmentSourceType.NOTIFICATION_CAPTURE,
            sourceRef = "notification://$packageName",
            sourceExcerpt = normalized,
            explicitCapture = false,
        )
    }
}

// #22: Two-way Android CalendarContract busy-window conflict checker
data class CalendarBusyWindow(val startMs: Long, val endMs: Long, val title: String)

object CalendarContractSyncAdapter {
    fun hasConflict(slotStartMs: Long, slotEndMs: Long, busyWindows: List<CalendarBusyWindow>): Boolean =
        busyWindows.any { slotStartMs < it.endMs && slotEndMs > it.startMs }
}

// #23: Natural-language recurring commitment rule parser
data class RecurrenceRule(val patternLabel: String, val intervalDays: Int, val weekdaysOnly: Boolean = false)

object RecurrenceRuleEngine {
    fun parse(text: String): RecurrenceRule? {
        val lower = text.lowercase(Locale.US)
        return when {
            lower.contains("weekdays") || lower.contains("every weekday") -> RecurrenceRule("WEEKDAYS", 1, weekdaysOnly = true)
            lower.contains("every monday") || lower.contains("weekly") -> RecurrenceRule("WEEKLY", 7)
            lower.contains("every day") || lower.contains("daily") -> RecurrenceRule("DAILY", 1)
            lower.contains("monthly") || lower.contains("last friday of the month") -> RecurrenceRule("MONTHLY", 30)
            else -> null
        }
    }

    fun nextOccurrenceMs(fromMs: Long, rule: RecurrenceRule): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = fromMs }
        cal.add(Calendar.DAY_OF_YEAR, rule.intervalDays.coerceAtLeast(1))
        if (rule.weekdaysOnly) {
            while (cal.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY || cal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return cal.timeInMillis
    }
}

// #24: "Waiting On" tracker for obligations owed by others
data class WaitingOnItem(val commitmentId: String, val title: String, val ageDays: Int, val followUpDraft: String)

object WaitingOnTracker {
    fun findStaleWaitingItems(records: List<CommitmentRecord>, nowMs: Long, staleAfterDays: Int = 2): List<WaitingOnItem> {
        val dayMs = 24L * 60L * 60L * 1000L
        return records.filter { rec ->
            rec.status.isOpen && (
                rec.title.contains("waiting on", ignoreCase = true) ||
                    rec.title.contains("follow up", ignoreCase = true)
                )
        }.mapNotNull { rec ->
            val ageDays = ((nowMs - rec.createdAt) / dayMs).toInt()
            if (ageDays >= staleAfterDays) {
                WaitingOnItem(
                    commitmentId = rec.id,
                    title = rec.title,
                    ageDays = ageDays,
                    followUpDraft = "Hi — circling back on: ${rec.title}. Let me know if you need anything from my side.",
                )
            } else {
                null
            }
        }
    }
}

// #25: Location & context trigger evaluator (geofence / Wi-Fi SSID / Bluetooth)
data class ContextTriggerRule(val id: String, val kind: String, val matchValue: String, val reminderText: String)

object ContextTriggerEngine {
    fun evaluate(
        rules: List<ContextTriggerRule>,
        currentSsid: String?,
        connectedBluetoothDevices: Set<String>,
        activeGeofences: Set<String>,
    ): List<ContextTriggerRule> = rules.filter { rule ->
        when (rule.kind.lowercase(Locale.US)) {
            "wifi" -> currentSsid != null && currentSsid.equals(rule.matchValue, ignoreCase = true)
            "bluetooth" -> connectedBluetoothDevices.any { it.equals(rule.matchValue, ignoreCase = true) }
            "geofence" -> activeGeofences.any { it.equals(rule.matchValue, ignoreCase = true) }
            else -> false
        }
    }
}

// #26: Morning Brief / Evening Wrap-up interactive notification action handler
enum class BriefNotificationAction { DONE, SNOOZE_1D, DRAFT_FOLLOW_UP }

object BriefNotificationActionHandler {
    fun describeAction(action: BriefNotificationAction, commitmentTitle: String): String = when (action) {
        BriefNotificationAction.DONE -> "Marked '$commitmentTitle' complete from Brief notification."
        BriefNotificationAction.SNOOZE_1D -> "Snoozed '$commitmentTitle' for 24 hours from Brief notification."
        BriefNotificationAction.DRAFT_FOLLOW_UP -> "Prepared local follow-up draft for '$commitmentTitle'."
    }
}

// #27: Focus Timer / Pomodoro countdown + DND state
data class FocusTimerState(
    val activeCommitmentTitle: String,
    val remainingSeconds: Int,
    val dndRecommended: Boolean,
    val running: Boolean,
)

object FocusTimerController {
    fun start(title: String, minutes: Int = 25): FocusTimerState =
        FocusTimerState(title, minutes.coerceAtLeast(1) * 60, dndRecommended = true, running = true)

    fun tick(state: FocusTimerState, elapsedSeconds: Int): FocusTimerState {
        if (!state.running) return state
        val rem = (state.remainingSeconds - elapsedSeconds).coerceAtLeast(0)
        return state.copy(remainingSeconds = rem, running = rem > 0, dndRecommended = rem > 0)
    }
}

// #28: Meeting Prep card generator
data class MeetingPrepCard(val eventTitle: String, val attendees: List<String>, val relatedCommitments: List<String>)

object MeetingPrepGenerator {
    fun generate(eventTitle: String, attendees: List<String>, openCommitments: List<CommitmentRecord>): MeetingPrepCard {
        val related = openCommitments.filter { rec ->
            attendees.any { att -> rec.title.contains(att, ignoreCase = true) || (rec.notes?.contains(att, ignoreCase = true) == true) } ||
                rec.title.contains(eventTitle.split(" ").firstOrNull().orEmpty(), ignoreCase = true)
        }.map { it.title }.take(5)
        return MeetingPrepCard(eventTitle, attendees, related)
    }
}

// #29: Glance-compatible Home Screen Widget snapshot
data class TodayWidgetSnapshot(
    val topTitles: List<String>,
    val focusBanner: String?,
    val updatedAtMs: Long,
)

object TodayWidgetSnapshotProvider {
    fun buildSnapshot(openCommitments: List<CommitmentRecord>, focusTitle: String?, nowMs: Long): TodayWidgetSnapshot =
        TodayWidgetSnapshot(
            topTitles = openCommitments.take(3).map { it.title },
            focusBanner = focusTitle?.let { "Focus: $it" },
            updatedAtMs = nowMs,
        )
}

// #30: Share-Sheet (ACTION_SEND) router
enum class ShareTargetRoute { RESEARCH_ARTICLE, BRAIN_DUMP, KNOWLEDGE_VAULT }

object ShareSheetRouter {
    fun route(mimeType: String?, sharedText: String?): ShareTargetRoute {
        val text = sharedText?.trim().orEmpty()
        return when {
            text.startsWith("http://", ignoreCase = true) || text.startsWith("https://", ignoreCase = true) -> ShareTargetRoute.RESEARCH_ARTICLE
            mimeType?.startsWith("application/pdf") == true || mimeType?.startsWith("image/") == true -> ShareTargetRoute.KNOWLEDGE_VAULT
            else -> ShareTargetRoute.BRAIN_DUMP
        }
    }
}

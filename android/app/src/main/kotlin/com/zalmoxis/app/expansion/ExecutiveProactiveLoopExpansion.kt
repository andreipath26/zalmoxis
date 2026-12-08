package com.zalmoxis.app.expansion

import com.zalmoxis.app.CommitmentRecord
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * 100-Point Competitor Superiority — Batch 7 (#61–#70):
 * Proactive Executive Loops, Scheduling & Inbox Triage (vs. ReadyWhen, Poke, Lindy, Motion, Reclaim, Slashy).
 */

// #61: Pre-send Tone, Clarity & Commitment Check
data class PreSendAuditResult(val warnings: List<String>, val safeToExport: Boolean)

object PreSendCommitmentAuditor {
    fun audit(draftText: String, hasAttachment: Boolean): PreSendAuditResult {
        val warnings = mutableListOf<String>()
        val lower = draftText.lowercase(Locale.US)
        if ((lower.contains("attached") || lower.contains("attachment")) && !hasAttachment) {
            warnings.add("Mentions an attachment, but no file is attached.")
        }
        if (lower.contains("soon") || lower.contains("shortly")) {
            warnings.add("Contains vague deadline ('soon'/'shortly'); consider specifying a date.")
        }
        if (lower.contains("i promise") || lower.contains("i'll send")) {
            warnings.add("Contains an explicit commitment; will add to Today on export.")
        }
        return PreSendAuditResult(warnings, warnings.none { it.contains("no file is attached") })
    }
}

// #62: Automatic "Open Loop" Detection in Sent Messages
object SentMessageOpenLoopDetector {
    private val promisePhrases = listOf("i'll send", "i will send", "let me check", "i'll follow up", "i will get back")

    fun detect(sentText: String): List<String> =
        sentText.split('.', '\n')
            .map { it.trim() }
            .filter { sentence -> promisePhrases.any { sentence.contains(it, ignoreCase = true) } }
}

// #63: Zero-Timezone-Drift Calendar Normalizer
object TimezoneNormalizer {
    fun toUserZonedDateTime(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): ZonedDateTime =
        Instant.ofEpochMilli(epochMillis).atZone(zoneId)
}

// #64: Priority-Only Noise-Free Email Digest
data class EmailSummaryItem(val id: String, val sender: String, val subject: String, val isNewsletterOrAutomated: Boolean)

object NoiseFreeEmailDigest {
    private val noiseKeywords = listOf("unsubscribe", "no-reply", "noreply", "receipt", "newsletter", "digest")

    fun filterPriorityHumans(emails: List<EmailSummaryItem>): List<EmailSummaryItem> =
        emails.filterNot { item ->
            item.isNewsletterOrAutomated ||
                noiseKeywords.any { item.sender.contains(it, ignoreCase = true) || item.subject.contains(it, ignoreCase = true) }
        }
}

// #65: Protected Focus Habit Scheduler
data class FocusHabit(val id: String, val title: String, val dailyMinutes: Int, val autoRescheduleOnConflict: Boolean = true)

// #66: Deadline-Risk & Capacity Overload Early Warning
data class CapacityReport(val openHours: Double, val availableHours: Double, val overloaded: Boolean)

object CapacityOverloadMonitor {
    fun evaluate(openCommitmentCount: Int, avgHoursPerItem: Double, freeCalendarHours: Double): CapacityReport {
        val needed = openCommitmentCount * avgHoursPerItem
        return CapacityReport(needed, freeCalendarHours, needed > freeCalendarHours)
    }
}

// #67: Dependency-Aware Task Chaining
data class DependentTask(val id: String, val title: String, val blockedById: String? = null)

object TaskDependencyScheduler {
    fun orderExecutable(tasks: List<DependentTask>, completedIds: Set<String>): List<DependentTask> {
        val ready = tasks.filter { it.blockedById == null || completedIds.contains(it.blockedById) }
        val blocked = tasks.filter { it.blockedById != null && !completedIds.contains(it.blockedById) }
        return ready + blocked
    }
}

// #68: Bot-Free Meeting Brief Builder
data class BotFreeMeetingBrief(val bullets: List<String>, val actionItems: List<String>)

object BotFreeMeetingBriefBuilder {
    fun build(transcriptLines: List<String>): BotFreeMeetingBrief {
        val clean = transcriptLines.map { it.trim() }.filter { it.isNotEmpty() }
        val actions = clean.filter {
            it.contains("action:", ignoreCase = true) ||
                it.contains("will ", ignoreCase = true) ||
                it.contains("todo", ignoreCase = true)
        }
        return BotFreeMeetingBrief(bullets = clean.take(5), actionItems = actions)
    }
}

// #69: Thread-Aware 3-Variant Reply Suggester
data class ReplyVariants(val accept: String, val defer: String, val delegate: String)

object ThreadReplySuggester {
    fun suggest(topic: String, nextFreeSlotLabel: String): ReplyVariants = ReplyVariants(
        accept = "Sounds good — I'll handle $topic and confirm once done.",
        defer = "I'm at capacity right now; can we target $nextFreeSlotLabel for $topic?",
        delegate = "Looping in the team to take ownership of $topic.",
    )
}

// #70: Delegation & Follow-Up Cadence Tracker
data class DelegatedItem(val id: String, val owner: String, val title: String, val delegatedAtMs: Long, val cadenceDays: Int = 3)

object DelegationCadenceTracker {
    fun dueForFollowUp(items: List<DelegatedItem>, nowMs: Long): List<DelegatedItem> {
        val dayMs = 24L * 60L * 60L * 1000L
        return items.filter { nowMs - it.delegatedAtMs >= it.cadenceDays * dayMs }
    }
}

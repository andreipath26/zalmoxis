package com.zalmoxis.app.expansion

import java.util.Locale

/**
 * 60-Point Mega Expansion — Section 3 (#25–#36): Proactive Executive & Life-OS Features.
 */

// #25: Travel Itinerary & Boarding Pass parser
data class TravelItineraryItem(val kind: String, val referenceCode: String, val detail: String)

object TravelItineraryParser {
    private val pnrRegex = Regex("""\b(?:Confirmation|PNR|Booking)\s*[:#]?\s*([A-Z0-9]{5,8})\b""", RegexOption.IGNORE_CASE)

    fun parse(text: String): List<TravelItineraryItem> {
        val code = pnrRegex.find(text)?.groupValues?.get(1) ?: return emptyList()
        val kind = if (text.contains("flight", ignoreCase = true)) "flight" else "lodging_or_trip"
        return listOf(TravelItineraryItem(kind, code.uppercase(Locale.US), text.trim().take(120)))
    }
}

// #26: Subscription & Renewal Radar
data class SubscriptionRenewal(val serviceName: String, val amountLabel: String, val daysUntilRenewal: Int)

object SubscriptionRenewalRadar {
    fun dueSoon(items: List<SubscriptionRenewal>, windowDays: Int = 14): List<SubscriptionRenewal> =
        items.filter { it.daysUntilRenewal in 0..windowDays }
}

// #27: Personal Relationship CRM
data class ContactTouchpoint(val name: String, val daysSinceLastContact: Int, val thresholdDays: Int = 60)

object RelationshipCrmNudger {
    fun needsCheckIn(contacts: List<ContactTouchpoint>): List<ContactTouchpoint> =
        contacts.filter { it.daysSinceLastContact >= it.thresholdDays }
}

// #28: Commute & Transit Buffer insertion
data class TimeRangeBlock(val startMinute: Int, val endMinute: Int, val label: String)

object CommuteBufferPlanner {
    fun withTransitBuffer(meetingStartMin: Int, meetingEndMin: Int, transitMinutes: Int): TimeRangeBlock =
        TimeRangeBlock((meetingStartMin - transitMinutes).coerceAtLeast(0), meetingEndMin, "Meeting + ${transitMinutes}m transit")
}

// #29: Energy-Aware Task Scheduling
enum class EnergyLevel { HIGH_FOCUS, LOW_ENERGY, QUICK_WIN }

object EnergyAwareScheduler {
    fun matchTasksForEnergy(tasks: List<Pair<String, EnergyLevel>>, currentEnergy: EnergyLevel): List<String> =
        tasks.filter { it.second == currentEnergy }.map { it.first }
}

// #30: Weekly Retrospective & Burn-Down Digest
data class WeeklyRetrospective(val completedCount: Int, val slippedCount: Int, val focusHours: Double)

// #31: Goal-to-Milestone (OKR) Decomposition
data class OkrProgress(val goalTitle: String, val completedMilestones: Int, val totalMilestones: Int) {
    val percentComplete: Int get() = if (totalMilestones <= 0) 0 else (completedMilestones * 100) / totalMilestones
}

// #32: Shared Family / Team Handoff Packet
object HandoffPacketBuilder {
    fun buildMarkdown(recipient: String, tasks: List<String>): String =
        buildString {
            append("# Handoff for $recipient\n")
            tasks.forEach { append("- [ ] $it\n") }
        }
}

// #33: Birthday & Anniversary Reminder Filter
data class SpecialDateEntry(val personName: String, val daysUntil: Int)

object SpecialDateTracker {
    fun upcoming(entries: List<SpecialDateEntry>, windowDays: Int = 7): List<SpecialDateEntry> =
        entries.filter { it.daysUntil in 0..windowDays }
}

// #34: Bill & Tax Document Vault Tagger
object TaxDocumentTagger {
    fun classifyTaxYear(text: String, defaultYear: Int = 2026): Int =
        Regex("""\b(202[0-9])\b""").find(text)?.groupValues?.get(1)?.toIntOrNull() ?: defaultYear
}

// #35: Habit Streak & Recovery Mode ("never miss twice")
data class HabitStreakState(val title: String, val streakDays: Int, val missedYesterday: Boolean) {
    fun recordToday(completed: Boolean): HabitStreakState = when {
        completed -> copy(streakDays = streakDays + 1, missedYesterday = false)
        !missedYesterday -> copy(missedYesterday = true) // grace day
        else -> copy(streakDays = 0, missedYesterday = false)
    }
}

// #36: Pre-Trip Offline Packager
data class PreTripOfflineBundle(val destination: String, val cachedItems: List<String>, val offlineReady: Boolean)

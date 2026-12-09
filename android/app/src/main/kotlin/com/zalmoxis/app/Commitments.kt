package com.zalmoxis.app

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.regex.Pattern

/**
 * Canonical commitment lifecycle, provenance-backed capture parser, conservative conflict detector,
 * and explainable Today ranking engine.
 *
 * Works 100% offline with zero model or cloud setup required.
 */
enum class CommitmentStatus(val value: String, val label: String) {
    PROPOSED("proposed", "Needs review"),
    ACTIVE("active", "Active"),
    WAITING("waiting", "Waiting"),
    BLOCKED("blocked", "Blocked"),
    SNOOZED("snoozed", "Snoozed"),
    COMPLETED("completed", "Done"),
    CANCELLED("cancelled", "Dismissed");

    val isOpen: Boolean
        get() = this != COMPLETED && this != CANCELLED

    companion object {
        fun fromValue(raw: String): CommitmentStatus =
            values().firstOrNull { it.value.equals(raw, ignoreCase = true) } ?: PROPOSED
    }
}

enum class CommitmentPriority(val value: String, val weight: Int) {
    CRITICAL("critical", 4),
    HIGH("high", 3),
    NORMAL("normal", 2),
    LOW("low", 1);

    companion object {
        fun fromValue(raw: String): CommitmentPriority =
            values().firstOrNull { it.value.equals(raw, ignoreCase = true) } ?: NORMAL
    }
}

enum class CommitmentSourceType(val value: String, val displayLabel: String) {
    EXPLICIT_CHAT("explicit_chat", "Chat"),
    ANDROID_SHARE_IN("android_share_in", "Shared into Zalmoxis"),
    KNOWLEDGE_IMPORT("knowledge_import", "Imported document"),
    VOICE_NOTE("voice_note", "Voice"),
    NOTIFICATION_CAPTURE("notification_capture", "Notification (opt-in)"),
    MANUAL_TODAY("manual_today", "Added in Today");

    companion object {
        fun fromValue(raw: String): CommitmentSourceType =
            values().firstOrNull { it.value.equals(raw, ignoreCase = true) } ?: EXPLICIT_CHAT
    }
}

data class CommitmentRecord(
    val id: String,
    val scopeUser: String,
    val scopeClient: String,
    val title: String,
    val notes: String?,
    val status: CommitmentStatus,
    val priority: CommitmentPriority,
    val dueAtMillis: Long?,
    val dueLabel: String?,
    val snoozedUntilMillis: Long?,
    val sourceType: CommitmentSourceType,
    val sourceRef: String?,
    val sourceExcerpt: String?,
    val provenanceSha256: String,
    val uncertaintyNote: String?,
    val conflictWithId: String?,
    val userConfirmed: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val completedAt: Long?,
    val revision: Int,
    val counterparty: String? = null,
    val responsiblePerson: String? = null,
    val recurrenceRule: String? = null,
)

data class CommitmentCaptureProposal(
    val title: String,
    val notes: String? = null,
    val priority: CommitmentPriority = CommitmentPriority.NORMAL,
    val dueAtMillis: Long? = null,
    val dueLabel: String? = null,
    val sourceType: CommitmentSourceType,
    val sourceRef: String? = null,
    val sourceExcerpt: String? = null,
    val uncertaintyNote: String? = null,
    val explicitCapture: Boolean = false,
    val counterparty: String? = null,
    val responsiblePerson: String? = null,
    val recurrenceRule: String? = null,
)

data class CommitmentConflictMatch(
    val existingId: String,
    val existingTitle: String,
    val reason: String,
    val isDuplicate: Boolean,
)

data class RankedTodayItem(
    val record: CommitmentRecord,
    val rankScore: Int,
    val whySurfaced: String,
    val recommendedAction: String,
    val isOverdue: Boolean,
    val isDueToday: Boolean,
)

object CommitmentEngine {

    private const val DAY_MS = 24L * 60L * 60L * 1000L

    private val EXPLICIT_PREFIXES = listOf(
        Pattern.compile("^(?:please\\s+)?remind\\s+me\\s+to\\s+(.+)$", Pattern.CASE_INSENSITIVE),
        Pattern.compile("^(?:add\\s+)?(?:a\\s+)?(?:task|todo|to-do|commitment|reminder)\\s*[:\\-]\\s*(.+)$", Pattern.CASE_INSENSITIVE),
        Pattern.compile("^(?:add\\s+)?(?:a\\s+)?(?:task|todo|to-do|commitment|reminder)\\s+to\\s+(.+)$", Pattern.CASE_INSENSITIVE),
        Pattern.compile("^don['’]?t\\s+(?:let\\s+me\\s+)?forget\\s+to\\s+(.+)$", Pattern.CASE_INSENSITIVE),
        Pattern.compile("^i\\s+(?:need|have|must|ought)\\s+to\\s+(.+)$", Pattern.CASE_INSENSITIVE),
        Pattern.compile("^follow\\s+up\\s+(?:on|with)\\s+(.+)$", Pattern.CASE_INSENSITIVE),
    )

    private val ISO_DATE_PATTERN = Pattern.compile("\\b(20\\d{2}-\\d{2}-\\d{2})\\b")
    private val IN_DAYS_PATTERN = Pattern.compile("\\bin\\s+(\\d{1,3})\\s+days?\\b", Pattern.CASE_INSENSITIVE)
    private val IN_HOURS_PATTERN = Pattern.compile("\\bin\\s+(\\d{1,2})\\s+hours?\\b", Pattern.CASE_INSENSITIVE)
    private val WEEKDAY_PATTERN = Pattern.compile(
        "\\b(?:by|on|next)\\s+(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b",
        Pattern.CASE_INSENSITIVE,
    )
    private val MONTH_DAY_PATTERN = Pattern.compile(
        "\\b(?:by|on|due)\\s+(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\\s+(\\d{1,2})(?:st|nd|rd|th)?(?:,?\\s*(20\\d{2}))?\\b",
        Pattern.CASE_INSENSITIVE,
    )
    private val AMBIGUOUS_TIME_PATTERN = Pattern.compile(
        "\\b(soon|later|sometime|eventually|asap|next\\s+month)\\b",
        Pattern.CASE_INSENSITIVE,
    )

    private val STOP_WORDS = setOf(
        "the", "and", "for", "with", "that", "this", "from", "your", "have", "need",
        "will", "must", "should", "remind", "please", "about", "into", "onto", "before",
        "after", "today", "tomorrow", "friday", "monday", "tuesday", "wednesday", "thursday",
        "saturday", "sunday", "week", "days", "hours",
    )

    /**
     * Parses a user chat message into a deterministic commitment capture proposal if the user
     * expressed a task, reminder, or follow-up. Returns null for ordinary chat, math, or questions.
     */
    fun parseFromChat(
        message: String,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): CommitmentCaptureProposal? {
        val trimmed = message.trim()
        if (trimmed.length < 6 || trimmed.length > 500) return null
        // Never hijack questions (e.g. "what do I need to know about Kotlin?")
        if (trimmed.endsWith("?") && !trimmed.lowercase().startsWith("remind me")) return null

        var body: String? = null
        var keepPrefix = false
        for (pattern in EXPLICIT_PREFIXES) {
            val matcher = pattern.matcher(trimmed)
            if (matcher.matches()) {
                body = matcher.group(1)?.trim()
                if (pattern.pattern().startsWith("^follow")) keepPrefix = true
                break
            }
        }
        if (body.isNullOrBlank()) return null

        val rawTitle = if (keepPrefix) trimmed else body
        val parsedDue = extractDueDate(rawTitle, nowMillis, timeZone)
        val cleanTitle = cleanCommitmentTitle(rawTitle, parsedDue.matchedSpan)
        if (cleanTitle.length < 3) return null

        val priority = inferPriority(trimmed, parsedDue.dueAtMillis, nowMillis)
        val uncertainty = buildUncertaintyNote(trimmed, parsedDue)

        return CommitmentCaptureProposal(
            title = cleanTitle.replaceFirstChar { it.uppercaseChar() },
            priority = priority,
            dueAtMillis = parsedDue.dueAtMillis,
            dueLabel = parsedDue.dueLabel,
            sourceType = CommitmentSourceType.EXPLICIT_CHAT,
            sourceRef = "chat",
            sourceExcerpt = trimmed.take(240),
            uncertaintyNote = uncertainty,
            explicitCapture = true,
        )
    }

    /**
     * Extracts unconfirmed candidate commitments from an ingested document result.
     * Preserves exact source filename and excerpt so every proposed item is inspectable.
     */
    fun extractFromDocument(
        result: IngestionResult,
        sourceRef: String = result.filename,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): List<CommitmentCaptureProposal> {
        if (result.obligations.isEmpty()) return emptyList()
        val proposals = mutableListOf<CommitmentCaptureProposal>()
        val seenTitles = mutableSetOf<String>()

        for (obligation in result.obligations.take(8)) {
            val raw = obligation.obligationText.trim()
            if (raw.length < 8) continue
            val parsedDue = obligation.deadlineIso?.let { iso ->
                parseIsoDate(iso, timeZone)?.let { ParsedDue(it, iso, null, false) }
            } ?: extractDueDate(raw, nowMillis, timeZone)

            val title = raw.replace(Regex("\\s+"), " ").take(160)
            val normKey = normalizeTokens(title).sorted().joinToString(" ")
            if (normKey.isBlank() || !seenTitles.add(normKey)) continue

            val priority = when {
                obligation.obligationType == "PAYMENT" -> CommitmentPriority.HIGH
                obligation.obligationType == "COMPLIANCE" -> CommitmentPriority.HIGH
                parsedDue.dueAtMillis != null && (parsedDue.dueAtMillis - nowMillis) <= 2 * DAY_MS -> CommitmentPriority.HIGH
                else -> CommitmentPriority.NORMAL
            }
            val uncertainty = when {
                parsedDue.dueAtMillis == null -> "No explicit deadline found in ${result.filename}; confirm if a due date applies."
                parsedDue.isAmbiguous -> "Deadline wording in ${result.filename} is approximate; verify exact date."
                else -> "Extracted from ${result.filename}; confirm owner and date before treating as active."
            }
            val amountSummary = result.amounts.firstOrNull()?.let { "Mentioned amount: ${it.rawText}" }

            proposals += CommitmentCaptureProposal(
                title = title,
                notes = amountSummary,
                priority = priority,
                dueAtMillis = parsedDue.dueAtMillis,
                dueLabel = parsedDue.dueLabel ?: obligation.deadlineText,
                sourceType = CommitmentSourceType.KNOWLEDGE_IMPORT,
                sourceRef = sourceRef,
                sourceExcerpt = raw.take(280),
                uncertaintyNote = uncertainty,
                explicitCapture = false,
            )
        }
        return proposals
    }

    /**
     * Extracts candidate commitments from Android share-in text.
     * Shared content is always unconfirmed (PROPOSED) because sender identity is unverified.
     */
    fun extractFromSharedText(
        sharedText: String,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): List<CommitmentCaptureProposal> {
        val trimmed = sharedText.trim()
        if (trimmed.isBlank()) return emptyList()

        val ingestion = DocumentIngestionPolicy.parsePlainTextOrMarkdown(trimmed, "shared-message.txt")
        val fromDoc = extractFromDocument(ingestion, sourceRef = "Android share sheet", nowMillis = nowMillis, timeZone = timeZone)
            .map {
                it.copy(
                    sourceType = CommitmentSourceType.ANDROID_SHARE_IN,
                    sourceRef = "Android share sheet",
                    explicitCapture = false,
                    uncertaintyNote = "Shared text (unverified sender) — review and confirm before acting.",
                )
            }
        if (fromDoc.isNotEmpty()) return fromDoc

        val single = parseFromChat(trimmed, nowMillis, timeZone)
        if (single != null) {
            return listOf(
                single.copy(
                    sourceType = CommitmentSourceType.ANDROID_SHARE_IN,
                    sourceRef = "Android share sheet",
                    explicitCapture = false,
                    uncertaintyNote = "Shared text (unverified sender) — review and confirm before acting.",
                )
            )
        }

        // Fallback single proposed follow-up referencing the shared note
        val firstLine = trimmed.lines().firstOrNull { it.isNotBlank() }?.trim()?.take(120) ?: trimmed.take(120)
        val parsedDue = extractDueDate(trimmed, nowMillis, timeZone)
        return listOf(
            CommitmentCaptureProposal(
                title = "Review shared note: $firstLine",
                priority = CommitmentPriority.NORMAL,
                dueAtMillis = parsedDue.dueAtMillis,
                dueLabel = parsedDue.dueLabel,
                sourceType = CommitmentSourceType.ANDROID_SHARE_IN,
                sourceRef = "Android share sheet",
                sourceExcerpt = trimmed.take(280),
                uncertaintyNote = "Shared text did not contain an explicit deadline; confirm or dismiss.",
                explicitCapture = false,
            )
        )
    }

    /**
     * Conservatively checks whether a candidate commitment duplicates or conflicts with an open commitment.
     */
    fun detectDuplicateOrConflict(
        candidate: CommitmentCaptureProposal,
        existing: List<CommitmentRecord>,
    ): CommitmentConflictMatch? {
        val candidateTokens = normalizeTokens(candidate.title)
        if (candidateTokens.isEmpty()) return null

        for (record in existing) {
            if (!record.status.isOpen) continue
            val existingTokens = normalizeTokens(record.title)
            if (existingTokens.isEmpty()) continue

            val intersection = candidateTokens.intersect(existingTokens).size
            val minSize = minOf(candidateTokens.size, existingTokens.size).coerceAtLeast(1)
            val overlap = intersection.toDouble() / minSize.toDouble()

            if (overlap >= 0.65 && intersection >= 2) {
                val differentDue = candidate.dueLabel != null &&
                    record.dueLabel != null &&
                    !candidate.dueLabel.equals(record.dueLabel, ignoreCase = true)

                return if (differentDue) {
                    CommitmentConflictMatch(
                        existingId = record.id,
                        existingTitle = record.title,
                        reason = "Conflicts with existing '${record.title}' (due ${record.dueLabel} vs ${candidate.dueLabel}).",
                        isDuplicate = false,
                    )
                } else {
                    CommitmentConflictMatch(
                        existingId = record.id,
                        existingTitle = record.title,
                        reason = "Possible duplicate of existing '${record.title}'.",
                        isDuplicate = true,
                    )
                }
            }
        }
        return null
    }

    /**
     * Ranks open commitments for the Today view with plain-language explanations and next actions.
     */
    fun rankForToday(
        items: List<CommitmentRecord>,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): List<RankedTodayItem> {
        val endOfToday = endOfDayMillis(nowMillis, timeZone)
        val startOfToday = startOfDayMillis(nowMillis, timeZone)
        val ranked = mutableListOf<RankedTodayItem>()

        for (item in items) {
            if (!item.status.isOpen) continue
            if (item.status == CommitmentStatus.SNOOZED &&
                item.snoozedUntilMillis != null &&
                item.snoozedUntilMillis > nowMillis
            ) {
                continue
            }

            val due = item.dueAtMillis
            val isOverdue = due != null && due < startOfToday
            val isDueToday = due != null && due in startOfToday..endOfToday
            val isDueSoon = due != null && due > endOfToday && due <= endOfToday + 2 * DAY_MS
            val wokeFromSnooze = item.status == CommitmentStatus.SNOOZED

            var score = item.priority.weight * 10
            if (isOverdue) score += 100
            else if (isDueToday) score += 80
            else if (isDueSoon) score += 45

            if (item.status == CommitmentStatus.PROPOSED) score += 30
            if (item.conflictWithId != null) score += 25
            if (wokeFromSnooze) score += 20
            if (item.status == CommitmentStatus.BLOCKED) score += 15
            if (item.status == CommitmentStatus.WAITING) score -= 5

            val sourceTag = item.sourceRef?.takeIf { it.isNotBlank() && it != "chat" }
                ?.let { "from $it" }
                ?: "from ${item.sourceType.displayLabel.lowercase()}"

            val why = buildString {
                when {
                    item.conflictWithId != null -> append("Conflict detected — review alongside existing commitment")
                    isOverdue -> append("Overdue (due ${item.dueLabel ?: formatIsoDate(due, timeZone)})")
                    isDueToday -> append("Due today (${item.dueLabel ?: formatIsoDate(due, timeZone)})")
                    wokeFromSnooze -> append("Snooze window ended")
                    item.status == CommitmentStatus.PROPOSED -> append("Suggested $sourceTag — awaiting your confirmation")
                    isDueSoon -> append("Coming up soon (${item.dueLabel ?: formatIsoDate(due, timeZone)})")
                    item.status == CommitmentStatus.BLOCKED -> append("Marked blocked — needs unblock decision")
                    item.status == CommitmentStatus.WAITING -> append("Waiting on follow-up")
                    else -> append("Confirmed active commitment")
                }
                if (item.status != CommitmentStatus.PROPOSED) {
                    append(" · ")
                    append(sourceTag)
                }
            }

            val recommendedAction = when {
                item.conflictWithId != null -> "Compare dates and confirm or dismiss"
                item.status == CommitmentStatus.PROPOSED -> "Confirm or dismiss"
                isOverdue -> "Complete now or reschedule"
                isDueToday -> "Complete today"
                item.status == CommitmentStatus.BLOCKED -> "Review blocker or edit"
                else -> "Mark done or snooze"
            }

            ranked += RankedTodayItem(
                record = item,
                rankScore = score,
                whySurfaced = why,
                recommendedAction = recommendedAction,
                isOverdue = isOverdue,
                isDueToday = isDueToday,
            )
        }

        return ranked.sortedWith(
            compareByDescending<RankedTodayItem> { it.rankScore }
                .thenBy { it.record.dueAtMillis ?: Long.MAX_VALUE }
                .thenByDescending { it.record.updatedAt }
        )
    }

    fun validateTransition(from: CommitmentStatus, to: CommitmentStatus): Boolean {
        if (from == to) return true
        return when (from) {
            CommitmentStatus.PROPOSED -> to in setOf(
                CommitmentStatus.ACTIVE,
                CommitmentStatus.CANCELLED,
                CommitmentStatus.COMPLETED,
            )
            CommitmentStatus.ACTIVE,
            CommitmentStatus.WAITING,
            CommitmentStatus.BLOCKED,
            CommitmentStatus.SNOOZED -> to != CommitmentStatus.PROPOSED
            CommitmentStatus.COMPLETED,
            CommitmentStatus.CANCELLED -> to == CommitmentStatus.ACTIVE // Allow reopening
        }
    }

    fun nextRecurrenceMillis(
        baseDueAtMillis: Long?,
        recurrenceRule: String?,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Long? {
        val rule = recurrenceRule?.trim()?.uppercase(Locale.US) ?: return null
        val anchor = baseDueAtMillis ?: endOfDayMillis(nowMillis, timeZone)
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = anchor }
        when (rule) {
            "DAILY" -> cal.add(Calendar.DAY_OF_YEAR, 1)
            "WEEKLY" -> cal.add(Calendar.WEEK_OF_YEAR, 1)
            "MONTHLY" -> cal.add(Calendar.MONTH, 1)
            else -> return null
        }
        return cal.timeInMillis
    }

    fun formatIsoDate(millis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        sdf.timeZone = timeZone
        return sdf.format(Date(millis))
    }

    // --- Internal date & text helpers ---

    private data class ParsedDue(
        val dueAtMillis: Long?,
        val dueLabel: String?,
        val matchedSpan: String?,
        val isAmbiguous: Boolean,
    )

    private fun extractDueDate(text: String, nowMillis: Long, timeZone: TimeZone): ParsedDue {
        val lower = text.lowercase(Locale.US)

        // 1. Explicit ISO date YYYY-MM-DD
        val isoMatcher = ISO_DATE_PATTERN.matcher(text)
        if (isoMatcher.find()) {
            val iso = isoMatcher.group(1)!!
            val parsed = parseIsoDate(iso, timeZone)
            if (parsed != null) {
                val span = Regex("(?:by|on|due|before)?\\s*${Regex.escape(iso)}", RegexOption.IGNORE_CASE)
                    .find(text)?.value
                return ParsedDue(parsed, iso, span, false)
            }
        }

        // 2. "in N days"
        val inDays = IN_DAYS_PATTERN.matcher(text)
        if (inDays.find()) {
            val days = inDays.group(1)?.toIntOrNull()
            if (days != null && days in 1..365) {
                val target = endOfDayMillis(nowMillis + days * DAY_MS, timeZone)
                return ParsedDue(target, formatIsoDate(target, timeZone), inDays.group(0), false)
            }
        }

        // 3. "in N hours"
        val inHours = IN_HOURS_PATTERN.matcher(text)
        if (inHours.find()) {
            val hours = inHours.group(1)?.toIntOrNull()
            if (hours != null && hours in 1..72) {
                val target = nowMillis + hours * 3600_000L
                return ParsedDue(target, "in $hours hr", inHours.group(0), false)
            }
        }

        // 4. "today" / "tonight"
        val todayMatch = Regex("\\b(?:by\\s+)?(today|tonight)\\b", RegexOption.IGNORE_CASE).find(text)
        if (todayMatch != null) {
            val target = endOfDayMillis(nowMillis, timeZone)
            return ParsedDue(target, "Today (${formatIsoDate(target, timeZone)})", todayMatch.value, false)
        }

        // 5. "tomorrow"
        val tomorrowMatch = Regex("\\b(?:by\\s+)?tomorrow\\b", RegexOption.IGNORE_CASE).find(text)
        if (tomorrowMatch != null) {
            val target = endOfDayMillis(nowMillis + DAY_MS, timeZone)
            return ParsedDue(target, "Tomorrow (${formatIsoDate(target, timeZone)})", tomorrowMatch.value, false)
        }

        // 6. "next week"
        val nextWeekMatch = Regex("\\b(?:by\\s+)?next\\s+week\\b", RegexOption.IGNORE_CASE).find(text)
        if (nextWeekMatch != null) {
            val target = endOfDayMillis(nowMillis + 7 * DAY_MS, timeZone)
            return ParsedDue(target, "Next week (${formatIsoDate(target, timeZone)})", nextWeekMatch.value, true)
        }

        // 7. Weekday: "by Friday", "on Monday"
        val weekdayMatcher = WEEKDAY_PATTERN.matcher(text)
        if (weekdayMatcher.find()) {
            val dayName = weekdayMatcher.group(1)!!.lowercase(Locale.US)
            val targetCalDay = when (dayName) {
                "sunday" -> Calendar.SUNDAY
                "monday" -> Calendar.MONDAY
                "tuesday" -> Calendar.TUESDAY
                "wednesday" -> Calendar.WEDNESDAY
                "thursday" -> Calendar.THURSDAY
                "friday" -> Calendar.FRIDAY
                "saturday" -> Calendar.SATURDAY
                else -> null
            }
            if (targetCalDay != null) {
                val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
                var delta = (targetCalDay - cal.get(Calendar.DAY_OF_WEEK) + 7) % 7
                if (delta == 0) delta = 7
                val target = endOfDayMillis(nowMillis + delta * DAY_MS, timeZone)
                val cap = dayName.replaceFirstChar { it.uppercaseChar() }
                return ParsedDue(target, "$cap (${formatIsoDate(target, timeZone)})", weekdayMatcher.group(0), false)
            }
        }

        // 8. Month Day: "by Dec 15", "due January 5, 2027"
        val monthDay = MONTH_DAY_PATTERN.matcher(text)
        if (monthDay.find()) {
            val monthToken = monthDay.group(1)!!.lowercase(Locale.US).take(3)
            val day = monthDay.group(2)!!.toIntOrNull()
            val explicitYear = monthDay.group(3)?.toIntOrNull()
            val monthIndex = when (monthToken) {
                "jan" -> Calendar.JANUARY
                "feb" -> Calendar.FEBRUARY
                "mar" -> Calendar.MARCH
                "apr" -> Calendar.APRIL
                "may" -> Calendar.MAY
                "jun" -> Calendar.JUNE
                "jul" -> Calendar.JULY
                "aug" -> Calendar.AUGUST
                "sep" -> Calendar.SEPTEMBER
                "oct" -> Calendar.OCTOBER
                "nov" -> Calendar.NOVEMBER
                "dec" -> Calendar.DECEMBER
                else -> null
            }
            if (monthIndex != null && day != null && day in 1..31) {
                val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
                val year = explicitYear ?: cal.get(Calendar.YEAR)
                cal.set(year, monthIndex, day, 18, 0, 0)
                cal.set(Calendar.MILLISECOND, 0)
                if (explicitYear == null && cal.timeInMillis < startOfDayMillis(nowMillis, timeZone)) {
                    cal.add(Calendar.YEAR, 1)
                }
                val target = cal.timeInMillis
                return ParsedDue(target, formatIsoDate(target, timeZone), monthDay.group(0), false)
            }
        }

        // 9. Ambiguous timing ("soon", "later", etc.)
        val ambiguous = AMBIGUOUS_TIME_PATTERN.matcher(lower).find()
        return ParsedDue(null, null, null, ambiguous)
    }

    private fun parseIsoDate(iso: String, timeZone: TimeZone): Long? {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            sdf.isLenient = false
            sdf.timeZone = timeZone
            val date = sdf.parse(iso) ?: return null
            endOfDayMillis(date.time, timeZone)
        } catch (_: Exception) {
            null
        }
    }

    private fun startOfDayMillis(millis: Long, timeZone: TimeZone): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    private fun endOfDayMillis(millis: Long, timeZone: TimeZone): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 18)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    private fun cleanCommitmentTitle(raw: String, matchedDateSpan: String?): String {
        var result = raw.trim().trimEnd('.', '!')
        if (!matchedDateSpan.isNullOrBlank()) {
            val stripped = result.replace(matchedDateSpan, "", ignoreCase = true)
                .replace(Regex("\\s+"), " ")
                .trim()
                .trimEnd(',', '-', ':')
            if (stripped.length >= 4) {
                result = stripped
            }
        }
        return result.take(180)
    }

    private fun inferPriority(text: String, dueAtMillis: Long?, nowMillis: Long): CommitmentPriority {
        val lower = text.lowercase(Locale.US)
        if (listOf("urgent", "critical", "immediately", "overdue", "tax", "mortgage", "rent").any { lower.contains(it) }) {
            return CommitmentPriority.HIGH
        }
        if (dueAtMillis != null && (dueAtMillis - nowMillis) <= DAY_MS) {
            return CommitmentPriority.HIGH
        }
        return CommitmentPriority.NORMAL
    }

    private fun buildUncertaintyNote(text: String, parsedDue: ParsedDue): String? {
        return when {
            parsedDue.isAmbiguous && parsedDue.dueAtMillis == null ->
                "Timing was vague (e.g. 'soon'/'later'); add an exact due date in Today if needed."
            parsedDue.isAmbiguous ->
                "Approximate due date inferred from wording — edit in Today if exact date differs."
            else -> null
        }
    }

    internal fun normalizeTokens(text: String): Set<String> =
        text.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 3 && it !in STOP_WORDS }
            .toSet()

    /**
     * Saner.ai parity: splits a messy multi-line / comma / semicolon brain dump into
     * multiple structured Today commitment proposals.
     */
    fun parseBrainDump(
        rawDump: String,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): List<CommitmentCaptureProposal> {
        val parts = rawDump
            .replace(Regex("""^(?:brain\s*dump|tasks|todo)\s*:\s*""", RegexOption.IGNORE_CASE), "")
            .split(Regex("""[\r\n;]+|,\s+(?=(?:call|email|pay|send|review|buy|book|submit|schedule|finish|check|fix)\b)|\s+and\s+also\s+""", RegexOption.IGNORE_CASE))
            .map { it.trim().trimStart('-', '*', '•').trim() }
            .filter { it.length >= 3 }

        val out = mutableListOf<CommitmentCaptureProposal>()
        for (part in parts) {
            val parsed = parseFromChat("remind me to $part", nowMillis, timeZone)
                ?: CommitmentCaptureProposal(
                    title = part.take(180),
                    sourceType = CommitmentSourceType.EXPLICIT_CHAT,
                    explicitCapture = true,
                )
            if (out.none { it.title.equals(parsed.title, ignoreCase = true) }) {
                out.add(parsed)
            }
        }
        return out
    }
}

data class FocusBlock(
    val startHour: Int,
    val startMinute: Int,
    val durationMinutes: Int,
    val commitmentId: String,
    val title: String,
    val priority: CommitmentPriority,
) {
    val timeRangeLabel: String
        get() {
            val endTotal = startHour * 60 + startMinute + durationMinutes
            return "%02d:%02d–%02d:%02d".format(Locale.US, startHour, startMinute, endTotal / 60, endTotal % 60)
        }
}

/**
 * Motion / Reclaim.ai parity: auto-allocates top-ranked Today commitments into non-overlapping focus blocks.
 */
object FocusTimePlanner {
    fun planDay(
        rankedCommitments: List<RankedTodayItem>,
        startHour: Int = 9,
        endHour: Int = 17,
        blockMinutes: Int = 45,
        breakMinutes: Int = 15,
    ): List<FocusBlock> {
        val blocks = mutableListOf<FocusBlock>()
        var cursorMinutes = startHour.coerceIn(0, 22) * 60
        val endMinutes = endHour.coerceIn(startHour + 1, 24) * 60
        for (item in rankedCommitments) {
            if (!item.record.status.isOpen) continue
            if (cursorMinutes + blockMinutes > endMinutes) break
            blocks.add(
                FocusBlock(
                    startHour = cursorMinutes / 60,
                    startMinute = cursorMinutes % 60,
                    durationMinutes = blockMinutes,
                    commitmentId = item.record.id,
                    title = item.record.title,
                    priority = item.record.priority,
                )
            )
            cursorMinutes += blockMinutes + breakMinutes
        }
        return blocks
    }
}

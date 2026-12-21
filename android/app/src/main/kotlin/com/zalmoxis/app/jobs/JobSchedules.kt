package com.zalmoxis.app.jobs

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** Persistable schedules supported by the Jobs domain. */
sealed interface JobSchedule {
    val kind: String
    fun nextOccurrenceAtOrAfter(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long?
}

data class OneTimeSchedule(val atMillis: Long) : JobSchedule {
    override val kind: String = "one_time"
    override fun nextOccurrenceAtOrAfter(epochMillis: Long, zone: ZoneId): Long? =
        atMillis.takeIf { it >= epochMillis }
}

data class IntervalSchedule(val everyMillis: Long, val startAtMillis: Long) : JobSchedule {
    override val kind: String = "interval"

    init {
        require(everyMillis >= 1_000L) { "Interval must be at least one second" }
    }

    override fun nextOccurrenceAtOrAfter(epochMillis: Long, zone: ZoneId): Long {
        if (epochMillis <= startAtMillis) return startAtMillis
        val elapsed = epochMillis - startAtMillis
        val steps = (elapsed + everyMillis - 1L) / everyMillis
        return Math.addExact(startAtMillis, Math.multiplyExact(steps, everyMillis))
    }
}

/** Five-field cron-like schedule: minute hour day-of-month month day-of-week. */
data class CronSchedule(val expression: String, val zoneId: String = ZoneId.systemDefault().id) : JobSchedule {
    override val kind: String = "cron"
    private val parsed = CronExpression.parse(expression)

    override fun nextOccurrenceAtOrAfter(epochMillis: Long, zone: ZoneId): Long? =
        parsed.nextAtOrAfter(epochMillis, ZoneId.of(zoneId))
}

private class CronExpression private constructor(
    private val minutes: CronField,
    private val hours: CronField,
    private val days: CronField,
    private val months: CronField,
    private val weekdays: CronField,
) {
    fun nextAtOrAfter(epochMillis: Long, zone: ZoneId): Long? {
        var cursor = Instant.ofEpochMilli(epochMillis).atZone(zone).truncatedTo(ChronoUnit.MINUTES)
        if (cursor.toInstant().toEpochMilli() < epochMillis) cursor = cursor.plusMinutes(1)
        val limit = cursor.plusYears(2)
        while (cursor.isBefore(limit)) {
            if (matches(cursor)) return cursor.toInstant().toEpochMilli()
            cursor = cursor.plusMinutes(1)
        }
        return null
    }

    private fun matches(value: ZonedDateTime): Boolean {
        if (!minutes.contains(value.minute) || !hours.contains(value.hour) || !months.contains(value.monthValue)) return false
        val dayOfMonthMatches = days.contains(value.dayOfMonth)
        val dayOfWeekMatches = weekdays.contains(value.dayOfWeek.value % 7) // cron: Sunday is 0
        return when {
            days.isWildcard && weekdays.isWildcard -> true
            days.isWildcard -> dayOfWeekMatches
            weekdays.isWildcard -> dayOfMonthMatches
            else -> dayOfMonthMatches || dayOfWeekMatches
        }
    }

    companion object {
        fun parse(expression: String): CronExpression {
            val fields = expression.trim().split(Regex("\\s+"))
            require(fields.size == 5) { "Cron expression must have five fields" }
            return CronExpression(
                CronField.parse(fields[0], 0, 59), CronField.parse(fields[1], 0, 23),
                CronField.parse(fields[2], 1, 31), CronField.parse(fields[3], 1, 12),
                CronField.parse(fields[4], 0, 6),
            )
        }
    }
}

private class CronField private constructor(val values: Set<Int>, val isWildcard: Boolean) {
    fun contains(value: Int): Boolean = value in values

    companion object {
        fun parse(raw: String, min: Int, max: Int): CronField {
            require(raw.isNotBlank()) { "Cron field must not be blank" }
            val values = mutableSetOf<Int>()
            var wildcard = false
            for (part in raw.split(',')) {
                require(part.isNotBlank()) { "Invalid cron list" }
                val pieces = part.split('/')
                require(pieces.size <= 2) { "Invalid cron step" }
                val base = pieces[0]
                val step = pieces.getOrNull(1)?.toIntOrNull() ?: 1
                require(step > 0) { "Cron step must be positive" }
                val range = when {
                    base == "*" -> { wildcard = true; min..max }
                    base.contains('-') -> {
                        val ends = base.split('-')
                        require(ends.size == 2) { "Invalid cron range" }
                        val start = ends[0].toIntOrNull() ?: error("Invalid cron value")
                        val end = ends[1].toIntOrNull() ?: error("Invalid cron value")
                        require(start in min..max && end in min..max && start <= end) { "Cron range out of bounds" }
                        start..end
                    }
                    else -> {
                        require(pieces.size == 1) { "A stepped cron value must use * or a range" }
                        val value = base.toIntOrNull() ?: error("Invalid cron value")
                        require(value in min..max) { "Cron value out of bounds" }
                        value..value
                    }
                }
                range.filterIndexed { index, _ -> index % step == 0 }.forEach(values::add)
            }
            return CronField(values, wildcard)
        }
    }
}

object JobScheduleCalculator {
    fun initialNextRun(schedule: JobSchedule, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long? =
        schedule.nextOccurrenceAtOrAfter(nowMillis, zone)

    fun nextRunAfter(schedule: JobSchedule, completedAtMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long? = when (schedule) {
        is OneTimeSchedule -> null
        else -> schedule.nextOccurrenceAtOrAfter(completedAtMillis + 1L, zone)
    }
}

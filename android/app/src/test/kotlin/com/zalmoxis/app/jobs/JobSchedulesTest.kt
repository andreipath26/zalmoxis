package com.zalmoxis.app.jobs

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JobSchedulesTest {
    private val utc = ZoneId.of("UTC")
    private val anchor = ZonedDateTime.of(2026, 12, 21, 10, 0, 0, 0, utc).toInstant().toEpochMilli()

    @Test fun oneTimeOnlyFiresAtOrAfterItsTime() {
        val schedule = OneTimeSchedule(anchor + 60_000)
        assertEquals(anchor + 60_000, schedule.nextOccurrenceAtOrAfter(anchor, utc))
        assertNull(schedule.nextOccurrenceAtOrAfter(anchor + 60_001, utc))
    }

    @Test fun intervalFindsNextBoundaryWithoutDrift() {
        val schedule = IntervalSchedule(15 * 60_000L, anchor)
        assertEquals(anchor + 30 * 60_000L, schedule.nextOccurrenceAtOrAfter(anchor + 16 * 60_000L, utc))
    }

    @Test fun cronSupportsListsRangesStepsAndSunday() {
        val monday = ZonedDateTime.of(2026, 12, 21, 10, 0, 0, 0, utc).toInstant().toEpochMilli()
        val schedule = CronSchedule("*/15 9-11 * * 1-5", "UTC")
        val next = schedule.nextOccurrenceAtOrAfter(monday, utc)
        assertEquals(ZonedDateTime.of(2026, 12, 21, 10, 0, 0, 0, utc).toInstant().toEpochMilli(), next)
        assertTrue(CronSchedule("0 8 * * 0", "UTC").nextOccurrenceAtOrAfter(monday, utc)!! > monday)
    }

    @Test(expected = IllegalArgumentException::class)
    fun cronRejectsWrongFieldCount() {
        CronSchedule("0 8 * *", "UTC")
    }
}

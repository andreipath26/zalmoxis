package com.zalmoxis.app

import com.zalmoxis.app.proactive.AlertPriority
import com.zalmoxis.app.proactive.SentinelWatchWorker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SentinelWatchTest {

    @Test
    fun testRelevanceFilteringForUpcomingDeadlines() {
        val deadlines = listOf(
            "Pay electricity invoice" to "2026-12-01",
            "Submit project proposal" to "2026-12-03",
            "Contract renewal" to "2027-06-15", // Far future -> excluded
        )
        val today = "2026-11-30"
        val alerts = SentinelWatchWorker.filterRelevantObligations(deadlines, today)

        assertEquals(2, alerts.size)

        // 2026-12-01 is 1 day away -> CRITICAL priority
        val alert1 = alerts.first { it.deadlineIso == "2026-12-01" }
        assertEquals(AlertPriority.CRITICAL, alert1.priority)
        assertTrue(alert1.title.contains("Urgent Deadline"))

        // 2026-12-03 is 3 days away -> HIGH priority
        val alert2 = alerts.first { it.deadlineIso == "2026-12-03" }
        assertEquals(AlertPriority.HIGH, alert2.priority)
    }

    @Test
    fun testFarFutureObligationsFilteredOut() {
        val deadlines = listOf(
            "Passport renewal" to "2028-01-01"
        )
        val today = "2026-11-30"
        val alerts = SentinelWatchWorker.filterRelevantObligations(deadlines, today)
        assertTrue(alerts.isEmpty())
    }
}

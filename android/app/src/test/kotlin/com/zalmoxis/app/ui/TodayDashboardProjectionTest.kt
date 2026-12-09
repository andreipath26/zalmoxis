package com.zalmoxis.app.ui

import com.zalmoxis.app.CommitmentPriority
import com.zalmoxis.app.CommitmentRecord
import com.zalmoxis.app.CommitmentSourceType
import com.zalmoxis.app.CommitmentStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class TodayDashboardProjectionTest {
    @Test
    fun dashboardSectionsOnlyProjectOpenRealCommitments() {
        val now = 1_800_000_000_000L
        val overdue = record("overdue", due = now - 1_000L)
        val dueSoon = record("soon", due = now + 2 * 24 * 60 * 60 * 1000L)
        val later = record("later", due = now + 9 * 24 * 60 * 60 * 1000L)
        val waiting = record("waiting", status = CommitmentStatus.WAITING, owner = "Mina", created = now - 4 * 86_400_000L)
        val delegated = record("delegated", owner = "Alex")
        val closed = record("closed", status = CommitmentStatus.COMPLETED, due = now + 2_000L, owner = "Pat")
        val snoozed = record("snoozed", status = CommitmentStatus.SNOOZED, due = now + 2_000L, owner = "Pat")

        val result = TodayDashboardPolicy.project(
            listOf(overdue, dueSoon, later, waiting, delegated, closed, snoozed),
            now,
        )

        assertEquals(listOf("overdue", "soon"), result.upcomingDeadlines.map { it.id })
        assertEquals(listOf("waiting"), result.waitingFollowUps.map { it.id })
        assertEquals(listOf("waiting", "delegated"), result.delegatedWork.map { it.id })
        assertTrue(result.blockedWork.isEmpty())
    }

    @Test
    fun calendarWindowUsesLocalMidnightAndNextLocalDay() {
        val zone = TimeZone.getTimeZone("Europe/Paris")
        val instant = Calendar.getInstance(zone).apply {
            set(2026, Calendar.MARCH, 29, 15, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val (start, end) = TodayCalendarReader.dayWindow(instant, zone)
        val startCalendar = Calendar.getInstance(zone).apply { timeInMillis = start }
        val endCalendar = Calendar.getInstance(zone).apply { timeInMillis = end }

        assertEquals(0, startCalendar.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, startCalendar.get(Calendar.MINUTE))
        assertEquals(29, startCalendar.get(Calendar.DAY_OF_MONTH))
        assertEquals(0, endCalendar.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, endCalendar.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun quickCaptureBrainDumpKeepsMultipleItemsSeparate() {
        val proposals = com.zalmoxis.app.CommitmentEngine.parseBrainDump(
            "Pay invoice by Friday\nFollow up with Mina tomorrow",
            nowMillis = 1_800_000_000_000L,
        )

        assertEquals(2, proposals.size)
        assertTrue(proposals.all { it.title.isNotBlank() })
    }

    private fun record(
        id: String,
        status: CommitmentStatus = CommitmentStatus.ACTIVE,
        due: Long? = null,
        owner: String? = null,
        created: Long = 1_800_000_000_000L,
    ) = CommitmentRecord(
        id = id,
        scopeUser = "personal",
        scopeClient = "local",
        title = "Task $id",
        notes = null,
        status = status,
        priority = CommitmentPriority.NORMAL,
        dueAtMillis = due,
        dueLabel = null,
        snoozedUntilMillis = null,
        sourceType = CommitmentSourceType.MANUAL_TODAY,
        sourceRef = "test",
        sourceExcerpt = "test",
        provenanceSha256 = "digest",
        uncertaintyNote = null,
        conflictWithId = null,
        userConfirmed = true,
        createdAt = created,
        updatedAt = created,
        completedAt = null,
        revision = 0,
        responsiblePerson = owner,
    )
}

package com.zalmoxis.app

import com.zalmoxis.app.expansion.GentleAfternoonReplanner
import com.zalmoxis.app.expansion.PreFlightFileChecker
import com.zalmoxis.app.expansion.ThreadCompactor
import com.zalmoxis.app.expansion.ToolFailureDiagnostic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompetitorComplaintPolishTest {

    @Test
    fun toolDiagnosticsAndPreFlightFileCheck() {
        val diag = ToolFailureDiagnostic("web_fetch", "Airplane mode active", "Search local Knowledge Vault")
        assertTrue(diag.formatUserMessage().contains("web_fetch"))
        assertTrue(diag.formatUserMessage().contains("Search local Knowledge Vault"))

        val okPdf = PreFlightFileChecker.check("contract.pdf", 2048L)
        assertTrue(okPdf.supported)
        assertEquals("✓ Local", okPdf.badge)

        val okImg = PreFlightFileChecker.check("receipt.png", 4096L)
        assertTrue(okImg.supported)
        assertEquals("✓ OCR", okImg.badge)

        val badExe = PreFlightFileChecker.check("malware.exe", 1024L)
        assertFalse(badExe.supported)
        assertEquals("✗ Unsupported", badExe.badge)
    }

    @Test
    fun threadCompactionAndGentleAfternoonReplan() {
        val compacted = ThreadCompactor.compactForNewThread(
            listOf("Q1" to "A1", "Q2" to "A2", "Q3" to "A3"),
            maxTurnsToKeep = 2,
        )
        assertTrue(compacted.contains("3 prior turns"))
        assertFalse(compacted.contains("Q1"))
        assertTrue(compacted.contains("Q2"))
        assertTrue(compacted.contains("Q3"))

        val record = CommitmentRecord(
            id = "c1", scopeUser = "personal", scopeClient = "android",
            title = "Review PR #25", notes = null,
            status = CommitmentStatus.ACTIVE, priority = CommitmentPriority.HIGH,
            dueAtMillis = null, dueLabel = null, snoozedUntilMillis = null,
            sourceType = CommitmentSourceType.EXPLICIT_CHAT, sourceRef = null, sourceExcerpt = null,
            provenanceSha256 = "sha", uncertaintyNote = null, conflictWithId = null,
            userConfirmed = true, createdAt = 0L, updatedAt = 0L, completedAt = null, revision = 1,
        )
        val afternoon = GentleAfternoonReplanner.replanAfternoon(
            listOf(RankedTodayItem(record, 95, "High priority", "Focus", false, true)),
            startHour = 14,
            endHour = 17,
        )
        assertEquals(1, afternoon.size)
        assertEquals(14, afternoon.first().startHour)
    }
}

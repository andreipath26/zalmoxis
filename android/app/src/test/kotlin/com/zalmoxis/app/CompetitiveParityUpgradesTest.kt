package com.zalmoxis.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompetitiveParityUpgradesTest {

    @Test
    fun `meeting capture engine parses webvtt speakers and extracts today commitments`() {
        val vtt = """
            WEBVTT

            1
            00:00:01.000 --> 00:00:04.000
            Alice: Client shall pay $800.00 by 2026-12-18.

            2
            00:00:05.000 --> 00:00:09.000
            Bob: Remind me to send the signed NDA tomorrow.
        """.trimIndent()

        val summary = MeetingCaptureEngine.summarizeAndExtract(vtt, "Q4 Sync")
        assertEquals(2, summary.speakerCount)
        assertTrue(summary.markdownTranscript.contains("**Alice:**"))
        assertTrue(summary.markdownTranscript.contains("**Bob:**"))
        assertTrue(summary.extractedCommitments.isNotEmpty())
    }
}

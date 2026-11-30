package com.zalmoxis.app

import com.zalmoxis.app.security.AletheiaTruthCompiler
import com.zalmoxis.app.security.SubAgentDivergenceMonitor
import org.junit.Assert.*
import org.junit.Test

class TruthAndSecurityTest {

    @Test
    fun testAletheiaTruthVerificationWithGroundTruth() {
        val groundTruth = listOf(
            "Flight AA120 departs at 14:00 from Gate B12",
            "Customer agreed to 12-month service contract",
        )

        val supportedText = "Flight AA120 departs at 14:00."
        val resSupported = AletheiaTruthCompiler.compileAndVerifyTruth(supportedText, groundTruth)
        assertTrue(resSupported.verified)
        assertEquals(0, resSupported.ungroundedClaims.size)

        val hallucinatedText = "Flight AA120 was canceled due to blizzard and redirected to Tokyo."
        val resHallucinated = AletheiaTruthCompiler.compileAndVerifyTruth(hallucinatedText, groundTruth)
        assertFalse(resHallucinated.verified)
        assertTrue(resHallucinated.ungroundedClaims.isNotEmpty())
        assertTrue(resHallucinated.sanitizedText.contains("ALETHEIA WARNING"))
    }

    @Test
    fun testSubAgentDivergenceMonitorBlocksUnauthorizedTool() {
        SubAgentDivergenceMonitor.clearForTesting()
        val subAgentId = "subagent-researcher-1"
        val allowed = setOf("search_local_docs", "read_text")

        // Allowed action
        val allowedPass = SubAgentDivergenceMonitor.checkAndEnforceBoundary(subAgentId, allowed, "search_local_docs")
        assertTrue(allowedPass)

        // Rogue attempt to execute network delete
        val rogueBlocked = SubAgentDivergenceMonitor.checkAndEnforceBoundary(subAgentId, allowed, "delete_remote_database")
        assertFalse(rogueBlocked)

        val divergences = SubAgentDivergenceMonitor.getBlockedDivergences()
        assertEquals(1, divergences.size)
        assertEquals("delete_remote_database", divergences[0].unauthorizedActionAttempted)
        assertTrue(divergences[0].blocked)
    }
}

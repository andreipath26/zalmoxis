package com.zalmoxis.app

import com.zalmoxis.app.expansion.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpansionUiIntegrationTest {

    @Test
    fun dashboardScorecardAndAuditCsvExportWorkEndToEnd() {
        val scorecard = PrivacyScorecard(
            localStorageEncrypted = true,
            ssrfGuardEnabled = true,
            promptInjectionSanitizerEnabled = true,
            zeroCloudTelemetry = true,
        )
        assertEquals(100, scorecard.scorePercent)

        val airplane = AirplaneModeVerifier.verify(localOnlyMode = true, activeOutboundSockets = 0)
        assertTrue(airplane.verifiedOffline)

        val log = OfflineAuditLog()
        log.record(AuditLogEntry(1L, "security_audit", "ALLOW", true, "Verified"))
        val csv = log.exportCsv()
        assertTrue(csv.contains("timestampMs,category,target,allowed,detail"))
        assertTrue(csv.contains("security_audit"))
    }

    @Test
    fun shareSheetAndClipperRouteSafely() {
        assertEquals(ShareTargetRoute.RESEARCH_ARTICLE, ShareSheetRouter.route("text/plain", "https://example.com"))
        assertEquals(ShareTargetRoute.KNOWLEDGE_VAULT, ShareSheetRouter.route("application/pdf", null))
        assertEquals(ShareTargetRoute.BRAIN_DUMP, ShareSheetRouter.route("text/plain", "Call Alice tomorrow"))
    }
}

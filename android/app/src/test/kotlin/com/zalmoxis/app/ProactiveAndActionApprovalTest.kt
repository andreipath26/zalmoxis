package com.zalmoxis.app

import com.zalmoxis.app.proactive.ProactivePolicy
import com.zalmoxis.app.proactive.ProactiveSettings
import com.zalmoxis.app.security.ActionApprovalPolicy
import com.zalmoxis.app.security.ActionPreviewRequest
import com.zalmoxis.app.security.ConsequentialActionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ProactiveAndActionApprovalTest {

    @Test
    fun quietHoursHandlesOvernightAndSameDayWindows() {
        // Overnight 22:00 -> 07:00
        assertTrue(ProactivePolicy.isWithinQuietHours(22, 22, 7))
        assertTrue(ProactivePolicy.isWithinQuietHours(2, 22, 7))
        assertTrue(ProactivePolicy.isWithinQuietHours(6, 22, 7))
        assertFalse(ProactivePolicy.isWithinQuietHours(7, 22, 7))
        assertFalse(ProactivePolicy.isWithinQuietHours(14, 22, 7))
        assertFalse(ProactivePolicy.isWithinQuietHours(21, 22, 7))

        // Same-day 13:00 -> 15:00
        assertTrue(ProactivePolicy.isWithinQuietHours(13, 13, 15))
        assertTrue(ProactivePolicy.isWithinQuietHours(14, 13, 15))
        assertFalse(ProactivePolicy.isWithinQuietHours(15, 13, 15))
        assertFalse(ProactivePolicy.isWithinQuietHours(12, 13, 15))
    }

    @Test
    fun proactivePolicyEnforcesPauseQuietHoursAndDailyCap() {
        val paused = ProactiveSettings(notificationsEnabled = false)
        assertFalse(ProactivePolicy.shouldDispatchNotification(paused, 10, "2026-12-08").first)

        val quiet = ProactiveSettings(notificationsEnabled = true, quietHoursEnabled = true, quietStartHour = 22, quietEndHour = 7)
        assertFalse(ProactivePolicy.shouldDispatchNotification(quiet, 23, "2026-12-08").first)
        assertTrue(ProactivePolicy.shouldDispatchNotification(quiet, 10, "2026-12-08").first)

        val capped = ProactiveSettings(
            notificationsEnabled = true,
            quietHoursEnabled = false,
            maxNotificationsPerDay = 3,
            sentTodayCount = 3,
            sentTodayDateIso = "2026-12-08",
        )
        assertFalse(ProactivePolicy.shouldDispatchNotification(capped, 10, "2026-12-08").first)
        // Next day resets budget
        assertTrue(ProactivePolicy.shouldDispatchNotification(capped, 10, "2026-12-09").first)
    }

    @Test
    fun actionApprovalBindsCryptographicallyToExactPayloadAndDestination() {
        val original = ActionPreviewRequest(
            actionType = ConsequentialActionType.SET_REMINDER,
            title = "Pay quarterly tax",
            destination = "Local Zalmoxis Reminder Store",
            payloadSummary = "Reminder for Pay quarterly tax on 2026-12-15",
            scopeDescription = "Local reminder only",
            expectedEffect = "Schedules a local reminder",
            undoOrCompensatingAction = "Dismiss in Today",
        )
        val approval = ActionApprovalPolicy.issueApproval(original, biometricVerified = false)
        assertTrue(ActionApprovalPolicy.verifyApproval(original, approval).first)

        // Mutating payload or destination invalidates prior approval
        val tamperedPayload = original.copy(payloadSummary = "Reminder for Pay quarterly tax on 2026-12-30")
        val (valid1, msg1) = ActionApprovalPolicy.verifyApproval(tamperedPayload, approval)
        assertFalse(valid1)
        assertTrue(msg1.contains("changed", ignoreCase = true))

        val tamperedDest = original.copy(destination = "External Cloud Calendar")
        assertFalse(ActionApprovalPolicy.verifyApproval(tamperedDest, approval).first)
    }

    @Test
    fun consequentialExternalActionsRequireBiometricOrCredentialVerification() {
        val sendEmail = ActionPreviewRequest(
            actionType = ConsequentialActionType.SEND_EMAIL_DRAFT,
            title = "Send invoice follow-up",
            destination = "billing@example.com",
            payloadSummary = "Following up on invoice #104",
            scopeDescription = "External email send",
            expectedEffect = "Transmits email externally",
            undoOrCompensatingAction = "Send follow-up correction",
        )
        assertTrue(sendEmail.requiresBiometric)
        assertThrows(IllegalArgumentException::class.java) {
            ActionApprovalPolicy.issueApproval(sendEmail, biometricVerified = false)
        }

        val approved = ActionApprovalPolicy.issueApproval(sendEmail, biometricVerified = true)
        assertTrue(ActionApprovalPolicy.verifyApproval(sendEmail, approved).first)
    }

    @Test
    fun voiceSourceCommitmentsParseAndPreserveVoiceProvenance() {
        val parsed = CommitmentEngine.parseFromChat("Remind me to call the accountant tomorrow")
        assertNotNull(parsed)
        val voiceProposal = parsed!!.copy(
            sourceType = CommitmentSourceType.VOICE_NOTE,
            sourceRef = "Voice",
        )
        assertEquals(CommitmentSourceType.VOICE_NOTE, voiceProposal.sourceType)
        assertEquals("Voice", voiceProposal.sourceRef)
        assertEquals("Call the accountant", voiceProposal.title)
    }
}

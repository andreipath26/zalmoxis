package com.zalmoxis.app

import com.zalmoxis.app.proactive.ProjectSueHeartbeat
import com.zalmoxis.app.proactive.ProactivePosture
import org.junit.Assert.*
import org.junit.Test

class ProjectSueTest {

    @Test
    fun testFastPulseTransitionsToMonitoringWhenContextActive() {
        val sue = ProjectSueHeartbeat()
        assertEquals(ProactivePosture.PASSIVE, sue.currentPosture)

        val pulse1 = sue.triggerFastPulse(hasActiveContext = false)
        assertEquals(ProactivePosture.PASSIVE, pulse1.posture)

        val pulse2 = sue.triggerFastPulse(hasActiveContext = true)
        assertEquals(ProactivePosture.MONITORING, pulse2.posture)
    }

    @Test
    fun testSlowPulseVeronicaEscalationOnCriticalDeadline() {
        var actionReceived: String? = null
        val sue = ProjectSueHeartbeat(onActionTriggered = { actionReceived = it })

        val pulse = sue.triggerSlowPulse(
            imminentDeadlinesCount = 2,
            unresolvedObligationsCount = 1,
        )

        assertEquals(ProactivePosture.ESCALATED, pulse.posture)
        assertNotNull(actionReceived)
        assertTrue(actionReceived!!.contains("ESCALATE_VERONICA"))
    }

    @Test
    fun testSlowPulseProactiveInitiativeOnObligations() {
        val sue = ProjectSueHeartbeat()
        val pulse = sue.triggerSlowPulse(
            imminentDeadlinesCount = 0,
            unresolvedObligationsCount = 3,
        )

        assertEquals(ProactivePosture.ACTIVE, pulse.posture)
        assertNotNull(pulse.pendingAction)
        assertTrue(pulse.pendingAction!!.contains("PROACTIVE_INITIATIVE"))
    }
}

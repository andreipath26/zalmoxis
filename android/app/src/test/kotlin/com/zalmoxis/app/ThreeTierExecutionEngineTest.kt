package com.zalmoxis.app

import com.zalmoxis.app.execution.AgentReasoningLoop
import com.zalmoxis.app.execution.AuthorizationDecision
import com.zalmoxis.app.execution.AutonomyTier
import com.zalmoxis.app.execution.DeterministicWorkflowCatalog
import com.zalmoxis.app.execution.DeterministicWorkflowIntent
import com.zalmoxis.app.execution.DeterministicWorkflowRunner
import com.zalmoxis.app.execution.FunctionGemmaToolParser
import com.zalmoxis.app.execution.ProposedToolAction
import com.zalmoxis.app.execution.StepExecutionResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreeTierExecutionEngineTest {

    @Test
    fun `functiongemma parser validates registered tools and rejects missing params or unknown tools`() {
        val output = """
            Let me check that for you.
            call:save_commitment{"title": "Pay electric bill", "due": "Friday"}
            call:create_calendar_event{"title": "Missing when"}
            call:hack_system{"cmd": "rm -rf"}
        """.trimIndent()

        val parsed = FunctionGemmaToolParser.parse(output)
        assertEquals(3, parsed.size)

        assertTrue(parsed[0].valid)
        assertEquals("save_commitment", parsed[0].toolName)
        assertEquals("Pay electric bill", parsed[0].parameters["title"])

        assertFalse(parsed[1].valid)
        assertTrue(parsed[1].validationError!!.contains("Missing required parameter 'when'"))

        assertFalse(parsed[2].valid)
        assertTrue(parsed[2].validationError!!.contains("not in the registered tools list"))
    }

    @Test
    fun `delegate tool proposal cannot self-authorize without explicit user grant`() {
        val loop = AgentReasoningLoop(emergencyStopActive = { false })
        val proposal = ProposedToolAction(
            toolName = "create_calendar_event",
            tier = AutonomyTier.DELEGATE,
            parameters = mapOf("title" to "Dentist", "when" to "Tuesday 10:00"),
            explanation = "Model proposed calendar event",
        )
        val decision = loop.authorizeAction(
            proposal = proposal,
            grantedTiers = AutonomyTier.entries.toSet(),
            userApprovalGrants = emptySet(),
        )
        assertTrue(decision is AuthorizationDecision.RequiresUserGrant)
    }

    @Test
    fun `deterministic workflow catalog matches intents and gates approval steps`() {
        assertEquals(
            DeterministicWorkflowIntent.DailyBriefDigest,
            DeterministicWorkflowCatalog.matchIntent("run daily brief"),
        )
        val wf = DeterministicWorkflowCatalog.buildMemoryBackupWorkflow()
        val runner = DeterministicWorkflowRunner()
        val blockedReport = runner.execute(wf, userApprovedSteps = emptySet()) { step ->
            StepExecutionResult.Success(step.stepId, "ok")
        }
        assertEquals("FAILED", blockedReport.status)
        assertTrue(blockedReport.stepResults.first() is StepExecutionResult.Blocked)
    }
}

package com.zalmoxis.app

import com.zalmoxis.app.execution.AgentReasoningLoop
import com.zalmoxis.app.execution.AuthorizationDecision
import com.zalmoxis.app.execution.AutonomyTier
import com.zalmoxis.app.execution.DeterministicWorkflowRunner
import com.zalmoxis.app.execution.InstantSkills
import com.zalmoxis.app.execution.ProposedToolAction
import com.zalmoxis.app.execution.StepExecutionResult
import com.zalmoxis.app.execution.WorkflowDefinition
import com.zalmoxis.app.execution.WorkflowStep
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExecutionEnginesTest {

    @Test
    fun testInstantSkillsMathAndTip() {
        val tip = InstantSkills.tryExecute("calculate 18% tip on $100")
        assertNotNull(tip)
        assertTrue(tip!!.matched)
        assertEquals("math_calculator", tip.skillName)
        assertTrue(tip.resultText.contains("18.00"))

        val math = InstantSkills.tryExecute("what is 25 * 4")
        assertNotNull(math)
        assertTrue(math!!.resultText.contains("100"))

        val divZero = InstantSkills.tryExecute("what is 10 / 0")
        assertNotNull(divZero)
        assertTrue(divZero!!.resultText.contains("Division by zero"))
    }

    @Test
    fun testInstantSkillsUnitConversions() {
        val km = InstantSkills.tryExecute("10 km to miles")
        assertNotNull(km)
        assertTrue(km!!.resultText.contains("6.21 miles"))

        val temp = InstantSkills.tryExecute("100 c to f")
        assertNotNull(temp)
        assertTrue(temp!!.resultText.contains("212.0°F"))
    }

    @Test
    fun testInstantSkillsUnmatchedPassThrough() {
        val generic = InstantSkills.tryExecute("Write a poem about the sunrise")
        assertNull(generic)
    }

    @Test
    fun testDeterministicWorkflowRunnerGating() {
        val runner = DeterministicWorkflowRunner()
        val step1 = WorkflowStep("step-1", "SEARCH_VAULT", mapOf("query" to "tax 2026"), requiresApproval = false)
        val step2 = WorkflowStep("step-2", "DELETE_SOURCE", mapOf("id" to "src-123"), requiresApproval = true)
        val workflow = WorkflowDefinition("wf-1", "Audit Workflow", "Clean vault", 1, listOf(step1, step2))

        // Run without user approval for step-2 -> MUST block step 2
        val report = runner.execute(workflow, userApprovedSteps = emptySet()) { step ->
            StepExecutionResult.Success(step.stepId, "Executed ${step.actionType}")
        }
        assertEquals("FAILED", report.status)
        assertEquals(2, report.stepResults.size)
        assertTrue(report.stepResults[1] is StepExecutionResult.Blocked)
        assertEquals(64, report.auditHash.length)

        // Run WITH user approval for step-2 -> MUST complete
        val reportApproved = runner.execute(workflow, userApprovedSteps = setOf("step-2")) { step ->
            StepExecutionResult.Success(step.stepId, "Executed ${step.actionType}")
        }
        assertEquals("COMPLETED", reportApproved.status)
        assertEquals(2, reportApproved.stepResults.size)
        assertTrue(reportApproved.stepResults[1] is StepExecutionResult.Success)
    }

    @Test
    fun testAgentReasoningLoopAutonomyAndEmergencyStop() = runBlocking {
        var emergencyStop = false
        val loop = AgentReasoningLoop(emergencyStopActive = { emergencyStop })

        // 1. ASSIST tier action with ASSIST granted -> Allowed
        val readProposal = ProposedToolAction(
            toolName = "search_memory",
            tier = AutonomyTier.ASSIST,
            parameters = mapOf("query" to "preferences"),
            explanation = "Retrieve user coffee preference"
        )
        val readAuth = loop.authorizeAction(readProposal, grantedTiers = setOf(AutonomyTier.ASSIST))
        assertTrue(readAuth is AuthorizationDecision.Allowed)

        // 2. DELEGATE tier action without user grant -> RequiresUserGrant
        val deleteProposal = ProposedToolAction(
            toolName = "hard_delete_memory",
            tier = AutonomyTier.DELEGATE,
            parameters = mapOf("id" to "mem-456"),
            explanation = "Delete sensitive contact record"
        )
        val deleteAuth = loop.authorizeAction(deleteProposal, grantedTiers = setOf(AutonomyTier.ASSIST, AutonomyTier.DELEGATE))
        assertTrue(deleteAuth is AuthorizationDecision.RequiresUserGrant)

        // 3. Path traversal attack blocked
        val exploitProposal = ProposedToolAction(
            toolName = "read_file",
            tier = AutonomyTier.ASSIST,
            parameters = mapOf("path" to "../../../etc/passwd"),
            explanation = "Read configuration"
        )
        val exploitAuth = loop.authorizeAction(exploitProposal, grantedTiers = setOf(AutonomyTier.ASSIST))
        assertTrue(exploitAuth is AuthorizationDecision.Denied)

        // 4. Activate emergency kill switch -> all actions denied
        emergencyStop = true
        val stoppedAuth = loop.authorizeAction(readProposal, grantedTiers = setOf(AutonomyTier.ASSIST))
        assertTrue(stoppedAuth is AuthorizationDecision.Denied)
        val stoppedExec = loop.dispatchProposal(readProposal, grantedTiers = setOf(AutonomyTier.ASSIST)) { "ok" }
        assertFalse(stoppedExec.success)
        assertTrue(stoppedExec.output.contains("Emergency stop is currently active"))
    }
}

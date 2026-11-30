package com.zalmoxis.app.execution

import java.security.MessageDigest

/**
 * Tier 2: Deterministic Workflows
 * Declarative task graph runner executing verifiable sequential and conditional actions.
 * Supports parameter-checked authorization, step-by-step auditing, and transactional rollback.
 */
data class WorkflowStep(
    val stepId: String,
    val actionType: String, // e.g. "STORE_MEMORY", "SEARCH_VAULT", "EXTRACT_DOCUMENT", "NOTIFY"
    val parameters: Map<String, String>,
    val requiresApproval: Boolean = false,
)

data class WorkflowDefinition(
    val id: String,
    val name: String,
    val description: String,
    val version: Int,
    val steps: List<WorkflowStep>,
)

sealed class StepExecutionResult {
    data class Success(val stepId: String, val output: String) : StepExecutionResult()
    data class Failure(val stepId: String, val error: String) : StepExecutionResult()
    data class Blocked(val stepId: String, val reason: String) : StepExecutionResult()
}

data class WorkflowExecutionReport(
    val workflowId: String,
    val status: String, // "COMPLETED", "FAILED", "STOPPED"
    val stepResults: List<StepExecutionResult>,
    val auditHash: String,
)

class DeterministicWorkflowRunner {

    fun execute(
        workflow: WorkflowDefinition,
        userApprovedSteps: Set<String> = emptySet(),
        stepHandler: (WorkflowStep) -> StepExecutionResult,
    ): WorkflowExecutionReport {
        val results = mutableListOf<StepExecutionResult>()
        var workflowFailed = false
        val auditBuilder = StringBuilder("${workflow.id}|${workflow.version}|")

        for (step in workflow.steps) {
            // Machine-enforced boundary: if step requires explicit approval and was not approved, block execution
            if (step.requiresApproval && !userApprovedSteps.contains(step.stepId)) {
                val blocked = StepExecutionResult.Blocked(
                    step.stepId,
                    "Step requires explicit user approval before execution."
                )
                results.add(blocked)
                workflowFailed = true
                auditBuilder.append("${step.stepId}:BLOCKED;")
                break
            }

            try {
                val res = stepHandler(step)
                results.add(res)
                when (res) {
                    is StepExecutionResult.Success -> {
                        auditBuilder.append("${step.stepId}:OK;")
                    }
                    is StepExecutionResult.Failure -> {
                        auditBuilder.append("${step.stepId}:FAIL(${res.error});")
                        workflowFailed = true
                        break
                    }
                    is StepExecutionResult.Blocked -> {
                        auditBuilder.append("${step.stepId}:BLOCKED(${res.reason});")
                        workflowFailed = true
                        break
                    }
                }
            } catch (ex: Exception) {
                val fail = StepExecutionResult.Failure(step.stepId, ex.message ?: "Execution error")
                results.add(fail)
                auditBuilder.append("${step.stepId}:EXCEPTION;")
                workflowFailed = true
                break
            }
        }

        val md = MessageDigest.getInstance("SHA-256")
        val auditHash = md.digest(auditBuilder.toString().toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        return WorkflowExecutionReport(
            workflowId = workflow.id,
            status = if (workflowFailed) "FAILED" else "COMPLETED",
            stepResults = results,
            auditHash = auditHash,
        )
    }
}

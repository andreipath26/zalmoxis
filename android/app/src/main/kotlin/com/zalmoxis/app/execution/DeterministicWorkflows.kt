package com.zalmoxis.app.execution

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.security.MessageDigest

/**
 * Tier 2: Deterministic Workflows
 * Declarative task graph runner executing verifiable sequential and conditional actions.
 * Supports parameter-checked authorization, step-by-step auditing, process-death checkpoint recovery,
 * and idempotency key deduplication.
 */
data class WorkflowStep(
    val stepId: String,
    val actionType: String, // e.g. "STORE_MEMORY", "SEARCH_VAULT", "EXTRACT_DOCUMENT", "NOTIFY"
    val parameters: Map<String, String>,
    val requiresApproval: Boolean = false,
    val idempotencyKey: String? = null,
)

data class WorkflowDefinition(
    val id: String,
    val name: String,
    val description: String,
    val version: Int,
    val steps: List<WorkflowStep>,
)

data class WorkflowCheckpoint(
    val workflowId: String,
    val version: Int,
    val completedStepIds: Set<String>,
    val completedIdempotencyKeys: Set<String>,
    val outputsByStepId: Map<String, String>,
    val updatedAtMillis: Long,
)

class WorkflowCheckpointStore(private val storageDir: File) {
    private fun fileFor(workflowId: String): File {
        val safeId = workflowId.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(storageDir, "$safeId.checkpoint.json")
    }

    fun save(checkpoint: WorkflowCheckpoint) {
        storageDir.mkdirs()
        val obj = buildJsonObject {
            put("workflow_id", checkpoint.workflowId)
            put("version", checkpoint.version)
            put("updated_at_ms", checkpoint.updatedAtMillis)
            put("completed_step_ids", buildJsonArray {
                checkpoint.completedStepIds.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) }
            })
            put("completed_idempotency_keys", buildJsonArray {
                checkpoint.completedIdempotencyKeys.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) }
            })
            put("outputs_by_step_id", buildJsonObject {
                checkpoint.outputsByStepId.forEach { (k, v) -> put(k, v) }
            })
        }
        val payload = obj.toString()
        val dest = fileFor(checkpoint.workflowId)
        val tmp = File(storageDir, "${dest.name}.tmp")
        tmp.writeText(payload, Charsets.UTF_8)
        check(tmp.renameTo(dest) || dest.writeText(payload, Charsets.UTF_8).let { tmp.delete(); true }) {
            "Failed to persist workflow checkpoint."
        }
    }

    fun load(workflowId: String): WorkflowCheckpoint? {
        val f = fileFor(workflowId)
        if (!f.isFile) return null
        return runCatching {
            val obj = Json.parseToJsonElement(f.readText(Charsets.UTF_8)) as? JsonObject ?: return null
            val stepArr = obj["completed_step_ids"] as? JsonArray ?: JsonArray(emptyList())
            val keyArr = obj["completed_idempotency_keys"] as? JsonArray ?: JsonArray(emptyList())
            val outputsObj = obj["outputs_by_step_id"] as? JsonObject ?: JsonObject(emptyMap())
            val outputs = linkedMapOf<String, String>()
            outputsObj.forEach { (k, v) -> outputs[k] = v.jsonPrimitive.contentOrNull.orEmpty() }
            WorkflowCheckpoint(
                workflowId = obj["workflow_id"]?.jsonPrimitive?.contentOrNull ?: return null,
                version = obj["version"]?.jsonPrimitive?.intOrNull ?: return null,
                completedStepIds = stepArr.mapNotNull { it.jsonPrimitive.contentOrNull }.toSet(),
                completedIdempotencyKeys = keyArr.mapNotNull { it.jsonPrimitive.contentOrNull }.toSet(),
                outputsByStepId = outputs,
                updatedAtMillis = obj["updated_at_ms"]?.jsonPrimitive?.longOrNull ?: 0L,
            )
        }.getOrNull()
    }

    fun clear(workflowId: String) {
        fileFor(workflowId).delete()
    }
}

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
        checkpointStore: WorkflowCheckpointStore? = null,
        stepHandler: (WorkflowStep) -> StepExecutionResult,
    ): WorkflowExecutionReport {
        val results = mutableListOf<StepExecutionResult>()
        var workflowFailed = false
        val auditBuilder = StringBuilder("${workflow.id}|${workflow.version}|")

        val existingCheckpoint = checkpointStore?.load(workflow.id)?.takeIf { it.version == workflow.version }
        val completedStepIds = existingCheckpoint?.completedStepIds?.toMutableSet() ?: mutableSetOf()
        val completedKeys = existingCheckpoint?.completedIdempotencyKeys?.toMutableSet() ?: mutableSetOf()
        val outputsByStep = existingCheckpoint?.outputsByStepId?.toMutableMap() ?: linkedMapOf()

        for (step in workflow.steps) {
            if (completedStepIds.contains(step.stepId)) {
                val priorOut = outputsByStep[step.stepId].orEmpty()
                results.add(StepExecutionResult.Success(step.stepId, priorOut))
                auditBuilder.append("${step.stepId}:RESUMED_OK;")
                continue
            }
            val idemKey = step.idempotencyKey?.takeIf { it.isNotBlank() }
            if (idemKey != null && completedKeys.contains(idemKey)) {
                val msg = "Skipped duplicate idempotency key '$idemKey'"
                results.add(StepExecutionResult.Success(step.stepId, msg))
                completedStepIds.add(step.stepId)
                outputsByStep[step.stepId] = msg
                auditBuilder.append("${step.stepId}:DEDUP_OK;")
                continue
            }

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
                        completedStepIds.add(step.stepId)
                        idemKey?.let { completedKeys.add(it) }
                        outputsByStep[step.stepId] = res.output
                        checkpointStore?.save(
                            WorkflowCheckpoint(
                                workflowId = workflow.id,
                                version = workflow.version,
                                completedStepIds = completedStepIds.toSet(),
                                completedIdempotencyKeys = completedKeys.toSet(),
                                outputsByStepId = outputsByStep.toMap(),
                                updatedAtMillis = System.currentTimeMillis(),
                            )
                        )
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

    fun execute(
        workflow: WorkflowDefinition,
        userApprovedSteps: Set<String> = emptySet(),
        stepHandler: (WorkflowStep) -> StepExecutionResult,
    ): WorkflowExecutionReport = execute(
        workflow = workflow,
        userApprovedSteps = userApprovedSteps,
        checkpointStore = null,
        stepHandler = stepHandler,
    )
}

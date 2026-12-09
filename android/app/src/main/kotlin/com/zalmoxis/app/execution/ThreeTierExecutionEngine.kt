package com.zalmoxis.app.execution

import java.util.Locale

data class RegisteredTool(
    val name: String,
    val tier: AutonomyTier,
    val requiredParams: List<String>,
    val description: String,
)

data class ParsedToolCall(
    val toolName: String,
    val parameters: Map<String, String>,
    val rawText: String,
    val valid: Boolean,
    val validationError: String? = null,
)

/**
 * Kotlin parity implementation of FunctionGemmaEvaluator (`call:toolName{...}`)
 * paired with AgentReasoningLoop parameter-checked authorization.
 */
object FunctionGemmaToolParser {
    private val CALL_REGEX = Regex("""call:(\w+)\s*(\{[^}]*\})""")

    val defaultTools: List<RegisteredTool> = listOf(
        RegisteredTool(name = "search_web", tier = AutonomyTier.ASSIST, requiredParams = listOf("query"), description = "Public web research; requires user-authorized query."),
        RegisteredTool(
            name = "search_memory",
            tier = AutonomyTier.ASSIST,
            requiredParams = listOf("query"),
            description = "Search local SQLite memory and commitments.",
        ),
        RegisteredTool(
            name = "run_instant_skill",
            tier = AutonomyTier.ASSIST,
            requiredParams = listOf("expression"),
            description = "Run deterministic math, unit conversion, or date calculation.",
        ),
        RegisteredTool(
            name = "save_commitment",
            tier = AutonomyTier.ACT,
            requiredParams = listOf("title"),
            description = "Save a commitment or reminder to Today.",
        ),
        RegisteredTool(
            name = "create_calendar_event",
            tier = AutonomyTier.DELEGATE,
            requiredParams = listOf("title", "when"),
            description = "Create a calendar event (requires user confirmation).",
        ),
        RegisteredTool(
            name = "draft_email",
            tier = AutonomyTier.DELEGATE,
            requiredParams = listOf("to", "subject"),
            description = "Draft an email message (requires user confirmation).",
        ),
    )

    fun parse(
        modelOutput: String,
        registeredTools: List<RegisteredTool> = defaultTools,
    ): List<ParsedToolCall> {
        val toolMap = registeredTools.associateBy { it.name }
        return CALL_REGEX.findAll(modelOutput).map { match ->
            val name = match.groupValues[1]
            val jsonBody = match.groupValues[2]
            val tool = toolMap[name]
            if (tool == null) {
                ParsedToolCall(
                    toolName = name,
                    parameters = emptyMap(),
                    rawText = match.value,
                    valid = false,
                    validationError = "Tool '$name' is not in the registered tools list.",
                )
            } else {
                val parsedParams = parseFlatJsonObject(jsonBody)
                if (parsedParams == null) {
                    ParsedToolCall(
                        toolName = name,
                        parameters = emptyMap(),
                        rawText = match.value,
                        valid = false,
                        validationError = "Malformed JSON arguments in tool call '$name'.",
                    )
                } else {
                    val missing = tool.requiredParams.firstOrNull { parsedParams[it].isNullOrBlank() }
                    if (missing != null) {
                        ParsedToolCall(
                            toolName = name,
                            parameters = parsedParams,
                            rawText = match.value,
                            valid = false,
                            validationError = "Missing required parameter '$missing' for tool '$name'.",
                        )
                    } else {
                        ParsedToolCall(
                            toolName = name,
                            parameters = parsedParams,
                            rawText = match.value,
                            valid = true,
                        )
                    }
                }
            }
        }.toList()
    }

    internal fun parseFlatJsonObject(raw: String): Map<String, String>? {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return null
        val inner = trimmed.substring(1, trimmed.length - 1).trim()
        if (inner.isEmpty()) return emptyMap()

        val result = linkedMapOf<String, String>()
        var idx = 0
        while (idx < inner.length) {
            while (idx < inner.length && (inner[idx].isWhitespace() || inner[idx] == ',')) idx++
            if (idx >= inner.length) break
            if (inner[idx] != '"') return null
            val keyEnd = findClosingQuote(inner, idx + 1) ?: return null
            val key = inner.substring(idx + 1, keyEnd)
            idx = keyEnd + 1
            while (idx < inner.length && inner[idx].isWhitespace()) idx++
            if (idx >= inner.length || inner[idx] != ':') return null
            idx++
            while (idx < inner.length && inner[idx].isWhitespace()) idx++
            if (idx >= inner.length) return null

            val value: String
            if (inner[idx] == '"') {
                val valEnd = findClosingQuote(inner, idx + 1) ?: return null
                value = inner.substring(idx + 1, valEnd)
                idx = valEnd + 1
            } else {
                val start = idx
                while (idx < inner.length && inner[idx] != ',') idx++
                value = inner.substring(start, idx).trim()
                if (value.isEmpty()) return null
            }
            result[key] = value
        }
        return result
    }

    private fun findClosingQuote(text: String, startIndex: Int): Int? {
        var i = startIndex
        while (i < text.length) {
            if (text[i] == '\\') {
                i += 2
                continue
            }
            if (text[i] == '"') return i
            i++
        }
        return null
    }
}

sealed class DeterministicWorkflowIntent {
    data object DailyBriefDigest : DeterministicWorkflowIntent()
    data object MemoryBackupExport : DeterministicWorkflowIntent()
    data object OfflineContractCheck : DeterministicWorkflowIntent()
}

object DeterministicWorkflowCatalog {
    fun matchIntent(input: String): DeterministicWorkflowIntent? {
        val normalized = input.trim().lowercase(Locale.US)
        return when {
            normalized == "run daily brief" ||
                normalized == "workflow: daily brief" ||
                normalized == "daily brief workflow" -> DeterministicWorkflowIntent.DailyBriefDigest
            normalized == "run memory backup" ||
                normalized == "workflow: memory export" ||
                normalized == "export memory workflow" -> DeterministicWorkflowIntent.MemoryBackupExport
            normalized == "offline status" ||
                normalized == "offline contract" ||
                normalized == "check offline status" -> DeterministicWorkflowIntent.OfflineContractCheck
            else -> null
        }
    }

    fun buildDailyBriefWorkflow(): WorkflowDefinition = WorkflowDefinition(
        id = "wf-daily-brief",
        name = "Daily Brief Digest",
        description = "Read active commitments and rules locally without LLM tokens.",
        version = 1,
        steps = listOf(
            WorkflowStep(
                stepId = "load-commitments",
                actionType = "LOAD_COMMITMENTS",
                parameters = mapOf("scope" to "personal"),
                requiresApproval = false,
            ),
            WorkflowStep(
                stepId = "format-digest",
                actionType = "FORMAT_TODAY_DIGEST",
                parameters = mapOf("format" to "markdown"),
                requiresApproval = false,
            ),
        ),
    )

    fun buildMemoryBackupWorkflow(): WorkflowDefinition = WorkflowDefinition(
        id = "wf-memory-backup",
        name = "Portable Memory Export",
        description = "Create a local JSON snapshot of active memory nodes and commitments.",
        version = 1,
        steps = listOf(
            WorkflowStep(
                stepId = "export-snapshot",
                actionType = "EXPORT_MEMORY_JSON",
                parameters = mapOf("includeHistory" to "true"),
                requiresApproval = true,
            ),
        ),
    )
}

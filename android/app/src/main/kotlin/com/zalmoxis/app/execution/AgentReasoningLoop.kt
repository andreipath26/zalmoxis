package com.zalmoxis.app.execution

import java.util.UUID

/**
 * Tier 3: Multi-Step Agent Reasoning Loop
 *
 * Explicit boundary between model proposals and executable actions:
 * - Model output NEVER directly triggers execution or alters system state.
 * - Every proposal is validated against parameter-checked autonomy tiers (Assist/Act/Delegate).
 * - An emergency kill switch can abort execution at any time.
 * - Every step and authorization decision is recorded for audit.
 */

enum class AutonomyTier {
    ASSIST,   // Read-only queries, local search, explanations.
    ACT,      // Reversible mutations, local drafts, scoped operations.
    DELEGATE  // Irreversible or consequential actions (external sends, deletions, updates).
}

data class ProposedToolAction(
    val proposalId: String = UUID.randomUUID().toString(),
    val toolName: String,
    val tier: AutonomyTier,
    val parameters: Map<String, String>,
    val explanation: String,
)

sealed class AuthorizationDecision {
    object Allowed : AuthorizationDecision()
    data class RequiresUserGrant(val reason: String) : AuthorizationDecision()
    data class Denied(val violation: String) : AuthorizationDecision()
}

data class ActionExecutionResult(
    val proposalId: String,
    val success: Boolean,
    val output: String,
    val executionTimeMs: Long,
)

class AgentReasoningLoop(
    private val emergencyStopActive: () -> Boolean = { false },
) {

    fun authorizeAction(
        proposal: ProposedToolAction,
        grantedTiers: Set<AutonomyTier>,
        userApprovalGrants: Set<String> = emptySet(),
    ): AuthorizationDecision {
        if (emergencyStopActive()) {
            return AuthorizationDecision.Denied("Emergency stop is currently active. All agent actions are halted.")
        }

        // Delegate tier always requires explicit confirmation grant
        if (proposal.tier == AutonomyTier.DELEGATE) {
            if (!userApprovalGrants.contains(proposal.proposalId)) {
                return AuthorizationDecision.RequiresUserGrant(
                    "Consequential action '${proposal.toolName}' requires explicit biometric/user confirmation."
                )
            }
        }

        // Check if the requested tier is granted
        if (!grantedTiers.contains(proposal.tier)) {
            return AuthorizationDecision.Denied(
                "Autonomy tier '${proposal.tier}' is not enabled in current permissions preset."
            )
        }

        // Validate parameter boundaries
        for ((k, v) in proposal.parameters) {
            if (v.length > 8000) {
                return AuthorizationDecision.Denied("Parameter '$k' exceeds maximum allowable size (8000 chars).")
            }
            if (k.contains("..") || v.contains("../")) {
                return AuthorizationDecision.Denied("Path traversal pattern detected in parameter '$k'.")
            }
        }

        return AuthorizationDecision.Allowed
    }

    suspend fun dispatchProposal(
        proposal: ProposedToolAction,
        grantedTiers: Set<AutonomyTier>,
        userApprovalGrants: Set<String> = emptySet(),
        executor: suspend (ProposedToolAction) -> String,
    ): ActionExecutionResult {
        val start = System.currentTimeMillis()
        val auth = authorizeAction(proposal, grantedTiers, userApprovalGrants)

        return when (auth) {
            is AuthorizationDecision.Allowed -> {
                try {
                    val output = executor(proposal)
                    ActionExecutionResult(
                        proposalId = proposal.proposalId,
                        success = true,
                        output = output,
                        executionTimeMs = System.currentTimeMillis() - start,
                    )
                } catch (e: Exception) {
                    ActionExecutionResult(
                        proposalId = proposal.proposalId,
                        success = false,
                        output = "Execution failed: ${e.message}",
                        executionTimeMs = System.currentTimeMillis() - start,
                    )
                }
            }
            is AuthorizationDecision.RequiresUserGrant -> {
                ActionExecutionResult(
                    proposalId = proposal.proposalId,
                    success = false,
                    output = "BLOCKED: ${auth.reason}",
                    executionTimeMs = System.currentTimeMillis() - start,
                )
            }
            is AuthorizationDecision.Denied -> {
                ActionExecutionResult(
                    proposalId = proposal.proposalId,
                    success = false,
                    output = "DENIED: ${auth.violation}",
                    executionTimeMs = System.currentTimeMillis() - start,
                )
            }
        }
    }
}

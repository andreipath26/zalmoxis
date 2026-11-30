package com.zalmoxis.app.bridge

/**
 * Phase 4: EcoAgent Local Execution / Cloud Planning Split & Token Budgeting
 */

data class ExecutionPlan(
    val route: String, // "LOCAL_ONLY", "HYBRID_CLOUD_PLAN_LOCAL_EXEC"
    val reason: String,
    val plannedSteps: List<String>,
    val tokenCostEstimate: Int,
)

object EcoAgentPlanner {

    private val SENSITIVE_KEYWORDS = setOf(
        "password", "ssn", "secret", "private_key", "pin", "credential",
        "medical", "bank_account", "health", "biometric"
    )

    fun planExecution(taskDescription: String, isOffline: Boolean = false): ExecutionPlan {
        val lower = taskDescription.lowercase()
        val hasSensitiveData = SENSITIVE_KEYWORDS.any { lower.contains(it) }

        if (isOffline || hasSensitiveData) {
            return ExecutionPlan(
                route = "LOCAL_ONLY",
                reason = if (isOffline) "Device is offline" else "Task contains sensitive personal credentials/data",
                plannedSteps = listOf("Local Pipelock filter", "On-device model reasoning", "Native device tool execution"),
                tokenCostEstimate = 0,
            )
        }

        return ExecutionPlan(
            route = "HYBRID_CLOUD_PLAN_LOCAL_EXEC",
            reason = "High-complexity non-sensitive task eligible for abstract cloud planning with local-only action execution.",
            plannedSteps = listOf("Abstract cloud plan synthesis", "Local policy and parameter verification", "Local execution on device"),
            tokenCostEstimate = 450,
        )
    }
}

class TokenBudgetManager(
    private val maxDailyTokens: Int = 100_000,
) {
    private var tokensUsedToday: Int = 0
    private var cacheHits: Int = 0
    private var cacheMisses: Int = 0

    fun requestAllocation(estimatedTokens: Int, promptPrefix: String? = null): Boolean {
        // Simulated prompt caching: repeated prefixes yield cache hits (50% token discount)
        val actualCost = if (promptPrefix != null && promptPrefix.length > 50) {
            cacheHits++
            estimatedTokens / 2
        } else {
            cacheMisses++
            estimatedTokens
        }

        if (tokensUsedToday + actualCost > maxDailyTokens) {
            return false
        }

        tokensUsedToday += actualCost
        return true
    }

    fun getUsageStats(): Map<String, Any> = mapOf(
        "tokensUsed" to tokensUsedToday,
        "tokensRemaining" to (maxDailyTokens - tokensUsedToday),
        "cacheHits" to cacheHits,
        "cacheMisses" to cacheMisses,
        "budgetExhausted" to (tokensUsedToday >= maxDailyTokens),
    )

    fun resetDaily() {
        tokensUsedToday = 0
        cacheHits = 0
        cacheMisses = 0
    }
}

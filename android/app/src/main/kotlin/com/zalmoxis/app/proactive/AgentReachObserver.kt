package com.zalmoxis.app.proactive

/**
 * Phase 3: Agent Reach & External Research Observation.
 * Records adapter health, sources reached, failures, latency, and policy denials
 * WITHOUT logging fetched private content.
 */
data class AdapterHealthSnapshot(
    val adapterName: String,
    val successCount: Int = 0,
    val failureCount: Int = 0,
    val policyDeniedCount: Int = 0,
    val lastLatencyMs: Long = 0L,
    val lastStatus: String = "Idle",
)

object AgentReachObserver {
    private val stats = linkedMapOf<String, AdapterHealthSnapshot>()

    @Synchronized
    fun recordSuccess(adapterName: String, latencyMs: Long) {
        val prev = stats[adapterName] ?: AdapterHealthSnapshot(adapterName)
        stats[adapterName] = prev.copy(
            successCount = prev.successCount + 1,
            lastLatencyMs = latencyMs,
            lastStatus = "OK (${latencyMs} ms)",
        )
    }

    @Synchronized
    fun recordFailure(adapterName: String, latencyMs: Long, reasonCode: String) {
        val prev = stats[adapterName] ?: AdapterHealthSnapshot(adapterName)
        stats[adapterName] = prev.copy(
            failureCount = prev.failureCount + 1,
            lastLatencyMs = latencyMs,
            lastStatus = "Failed ($reasonCode)",
        )
    }

    @Synchronized
    fun recordPolicyDenial(adapterName: String, policyReason: String) {
        val prev = stats[adapterName] ?: AdapterHealthSnapshot(adapterName)
        stats[adapterName] = prev.copy(
            policyDeniedCount = prev.policyDeniedCount + 1,
            lastStatus = "Policy denied: $policyReason",
        )
    }

    @Synchronized
    fun snapshotAll(): List<AdapterHealthSnapshot> = stats.values.toList()

    @Synchronized
    fun clearForTesting() {
        stats.clear()
    }
}

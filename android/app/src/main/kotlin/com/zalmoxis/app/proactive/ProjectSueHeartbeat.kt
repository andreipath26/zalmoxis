package com.zalmoxis.app.proactive

/**
 * Phase 3: Project Sue Heartbeat & Dual-Pulse Proactivity
 */

enum class ProactivePosture {
    PASSIVE,     // App in background, sleeping, minimal battery drain
    MONITORING,  // Fast/slow scheduled heartbeat checking deadlines & incoming events
    ACTIVE,      // Prompting user with context-aware initiative
    ESCALATED,   // Veronica protocol: critical obligation deadline requiring immediate user confirmation
}

data class PulseEvent(
    val pulseType: String, // "FAST_REACTIVE" (5-15s) or "SLOW_STRATEGIC" (15-60m)
    val epochMillis: Long,
    val posture: ProactivePosture,
    val pendingAction: String?,
)

class ProjectSueHeartbeat(
    private val onActionTriggered: (String) -> Unit = {},
) {
    var currentPosture: ProactivePosture = ProactivePosture.PASSIVE
        private set

    private var lastFastPulse: Long = 0L
    private var lastSlowPulse: Long = 0L

    fun triggerFastPulse(currentTimeMillis: Long = System.currentTimeMillis(), hasActiveContext: Boolean): PulseEvent {
        lastFastPulse = currentTimeMillis
        currentPosture = if (hasActiveContext) ProactivePosture.MONITORING else ProactivePosture.PASSIVE
        return PulseEvent("FAST_REACTIVE", currentTimeMillis, currentPosture, null)
    }

    fun triggerSlowPulse(
        currentTimeMillis: Long = System.currentTimeMillis(),
        imminentDeadlinesCount: Int = 0,
        unresolvedObligationsCount: Int = 0,
    ): PulseEvent {
        lastSlowPulse = currentTimeMillis
        var action: String? = null

        currentPosture = when {
            imminentDeadlinesCount > 0 -> {
                action = "ESCALATE_VERONICA: $imminentDeadlinesCount critical deadline(s) approaching"
                onActionTriggered(action)
                ProactivePosture.ESCALATED
            }
            unresolvedObligationsCount > 0 -> {
                action = "PROACTIVE_INITIATIVE: $unresolvedObligationsCount unresolved obligation(s)"
                onActionTriggered(action)
                ProactivePosture.ACTIVE
            }
            else -> ProactivePosture.MONITORING
        }

        return PulseEvent("SLOW_STRATEGIC", currentTimeMillis, currentPosture, action)
    }

    fun resetPosture() {
        currentPosture = ProactivePosture.PASSIVE
    }
}

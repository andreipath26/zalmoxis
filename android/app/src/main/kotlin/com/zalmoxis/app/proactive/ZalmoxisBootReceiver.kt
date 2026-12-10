package com.zalmoxis.app.proactive

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.zalmoxis.app.LocalMemoryCore
import java.util.concurrent.CopyOnWriteArrayList

data class ProactiveHistoryRecord(
    val timestampMs: Long,
    val posture: ProactivePosture,
    val decision: SuePulseDecision,
    val reason: String,
    val suppressedDuplicate: Boolean = false,
)

/**
 * Unifies ProjectSueHeartbeat, ProactivePolicy, VeronicaEscalationPolicy,
 * duplicate suppression, and persistent activity history.
 */
object UnifiedProactiveCoordinator {
    private const val PREFS = "zalmoxis_proactive_history"
    private val history = CopyOnWriteArrayList<ProactiveHistoryRecord>()
    private var lastAlertKey: String? = null
    private var lastAlertAtMs: Long = 0L

    @Synchronized
    fun evaluatePulse(
        context: Context?,
        settings: ProactiveSettings,
        currentPosture: ProactivePosture,
        alerts: List<ProactiveAlert>,
        currentHourOfDay: Int,
        currentDateIso: String,
        batteryPercent: Int?,
        isCharging: Boolean,
        powerSaveMode: Boolean,
        thermalTier: com.zalmoxis.app.ThermalTier,
        emergencyStopActive: Boolean,
        nowMs: Long = System.currentTimeMillis(),
        dedupeWindowMs: Long = 3_600_000L,
    ): PostureTransition {
        if (emergencyStopActive) {
            val res = PostureTransition(
                from = currentPosture,
                to = ProactivePosture.PASSIVE,
                decision = SuePulseDecision.NON_ACTION,
                reason = "Emergency Stop is active; proactive pulses suppressed.",
            )
            record(context, ProactiveHistoryRecord(nowMs, res.to, res.decision, res.reason))
            return res
        }

        val transition = VeronicaEscalationPolicy.evaluate(
            currentPosture = currentPosture,
            relevantAlerts = alerts,
            settings = settings,
            currentHourOfDay = currentHourOfDay,
            currentDateIso = currentDateIso,
            batteryPercent = batteryPercent,
            isCharging = isCharging,
            powerSaveMode = powerSaveMode,
            thermalTier = thermalTier,
        )

        if (transition.decision == SuePulseDecision.ACT && alerts.isNotEmpty()) {
            val alertKey = alerts.joinToString("|") { it.id }
            if (alertKey == lastAlertKey && (nowMs - lastAlertAtMs) < dedupeWindowMs) {
                val suppressed = transition.copy(
                    decision = SuePulseDecision.DELAY,
                    reason = "Duplicate alert suppressed within ${dedupeWindowMs / 60_000L}m window.",
                )
                record(context, ProactiveHistoryRecord(nowMs, suppressed.to, suppressed.decision, suppressed.reason, suppressedDuplicate = true))
                return suppressed
            }
            lastAlertKey = alertKey
            lastAlertAtMs = nowMs
        }

        record(context, ProactiveHistoryRecord(nowMs, transition.to, transition.decision, transition.reason))
        return transition
    }

    @Synchronized
    fun record(context: Context?, entry: ProactiveHistoryRecord) {
        history.add(0, entry)
        while (history.size > 40) history.removeAt(history.lastIndex)
        if (context != null) {
            val summary = history.take(20).joinToString("\n") {
                "${it.timestampMs}|${it.posture.name}|${it.decision.name}|${it.suppressedDuplicate}|${it.reason.take(160)}"
            }
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString("entries", summary).apply()
        }
    }

    @Synchronized
    fun recentHistory(context: Context? = null): List<ProactiveHistoryRecord> {
        if (history.isNotEmpty() || context == null) return history.toList()
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("entries", "")
            .orEmpty()
        raw.lines().filter { it.isNotBlank() }.forEach { line ->
            val p = line.split('|', limit = 5)
            if (p.size == 5) {
                val ts = p[0].toLongOrNull() ?: return@forEach
                val posture = runCatching { ProactivePosture.valueOf(p[1]) }.getOrDefault(ProactivePosture.PASSIVE)
                val decision = runCatching { SuePulseDecision.valueOf(p[2]) }.getOrDefault(SuePulseDecision.NON_ACTION)
                val dup = p[3].toBooleanStrictOrNull() ?: false
                history.add(ProactiveHistoryRecord(ts, posture, decision, p[4], dup))
            }
        }
        return history.toList()
    }

    @Synchronized
    fun resetForTesting() {
        history.clear()
        lastAlertKey = null
        lastAlertAtMs = 0L
    }
}

/**
 * Restores user-enabled background schedules after device reboot or package replacement.
 * Strictly gated: does NOTHING if background assistance is disabled OR Emergency Stop is active.
 */
class ZalmoxisBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        val ctx = context?.applicationContext ?: return
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (!shouldRescheduleOnBoot(ctx)) return
        BackgroundCommitmentWorker.ensureScheduled(ctx)
        SentinelWatchScheduler.cancel(ctx)
        UnifiedProactiveCoordinator.record(
            ctx,
            ProactiveHistoryRecord(
                timestampMs = System.currentTimeMillis(),
                posture = ProactivePosture.MONITORING,
                decision = SuePulseDecision.NON_ACTION,
                reason = "Rescheduled opt-in commitment reminders after $action.",
            ),
        )
    }

    companion object {
        fun shouldRescheduleOnBoot(context: Context): Boolean {
            if (!BackgroundCommitmentWorker.enabled(context)) return false
            val emergencyStop = runCatching {
                LocalMemoryCore(context).use { kotlinx.coroutines.runBlocking { it.getAutonomySettings() }.emergencyStopActive }
            }.getOrDefault(false)
            return !emergencyStop
        }
    }
}

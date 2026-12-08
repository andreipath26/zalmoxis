package com.zalmoxis.app.proactive

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Phase 3: Sentinel Watch Proactive Engine
 *
 * Battery-budgeted, relevance-filtered on-device background monitor.
 * Scans local memory, document obligations, and deadlines to surface timely,
 * actionable notifications without waking cloud servers or draining battery.
 */

data class ProactiveAlert(
    val id: String,
    val title: String,
    val description: String,
    val priority: AlertPriority,
    val deadlineIso: String?,
    val sourceRef: String?,
)

enum class AlertPriority {
    LOW,
    MEDIUM,
    HIGH,
    CRITICAL
}

enum class WatchCadence(val repeatIntervalHours: Long) {
    BATTERY_SAVER(12),
    BALANCED(6),
    ACTIVE(2)
}

object SentinelWatchScheduler {
    private const val WORK_NAME = "zalmoxis_sentinel_watch"

    fun schedule(context: Context, cadence: WatchCadence = WatchCadence.BALANCED) {
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .build()

        val request = PeriodicWorkRequestBuilder<SentinelWatchWorker>(
            cadence.repeatIntervalHours, TimeUnit.HOURS
        )
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}

class SentinelWatchWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val currentDateIso = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        val currentHour = ProactivePolicy.currentHour()
        val settings = ProactivePreferences.load(applicationContext)
        val device = com.zalmoxis.app.DeviceQualificationInspector.capture(applicationContext)

        val currentPosture = runCatching {
            ProactivePosture.valueOf(settings.lastPosture)
        }.getOrDefault(ProactivePosture.PASSIVE)

        val alerts = evaluateProactiveObligations(currentDateIso)
        val transition = VeronicaEscalationPolicy.evaluate(
            currentPosture = currentPosture,
            relevantAlerts = alerts,
            settings = settings,
            currentHourOfDay = currentHour,
            currentDateIso = currentDateIso,
            batteryPercent = device.batteryPercent,
            isCharging = device.isCharging,
            powerSaveMode = device.powerSaveMode,
            thermalTier = device.thermalTier,
        )

        val heartbeat = ProjectSueHeartbeat()
        heartbeat.triggerSlowPulse(
            imminentDeadlinesCount = alerts.count { it.priority == AlertPriority.CRITICAL },
            unresolvedObligationsCount = alerts.size,
        )
        ProactivePreferences.recordPulseState(
            applicationContext,
            transition.to,
            "${transition.decision.name}: ${transition.reason}",
        )

        if (transition.decision != SuePulseDecision.ACT) {
            return Result.success()
        }

        var sentThisRun = 0
        val remainingBudget = (settings.maxNotificationsPerDay -
            if (settings.sentTodayDateIso == currentDateIso) settings.sentTodayCount else 0).coerceAtLeast(0)

        for (alert in alerts) {
            if (sentThisRun >= remainingBudget) break
            if (alert.priority == AlertPriority.CRITICAL || alert.priority == AlertPriority.HIGH) {
                dispatchNotification(alert)
                ProactivePreferences.recordNotificationSent(applicationContext, currentDateIso)
                sentThisRun += 1
            }
        }
        return Result.success()
    }

    private fun dispatchNotification(alert: ProactiveAlert) {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager ?: return
        val channelId = "zalmoxis_sentinel_channel"
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val channel = android.app.NotificationChannel(
                channelId,
                "Sentinel Watch Deadlines",
                android.app.NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Proactive alerts for upcoming obligations and deadlines."
            }
            manager.createNotificationChannel(channel)
        }

        val notif = androidx.core.app.NotificationCompat.Builder(applicationContext, channelId)
            .setContentTitle(alert.title)
            .setContentText(alert.description)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        manager.notify(alert.id.hashCode(), notif)
    }

    private suspend fun evaluateProactiveObligations(currentDateIso: String): List<ProactiveAlert> {
        val store = com.zalmoxis.app.LocalMemoryCore(applicationContext)
        val openCommitments = store.use {
            it.listCommitments(
                com.zalmoxis.app.MemoryScopePolicy.PERSONAL_USER,
                com.zalmoxis.app.MemoryScopePolicy.PERSONAL_CLIENT,
                includeClosed = false,
            )
        }
        val ranked = com.zalmoxis.app.CommitmentEngine.rankForToday(openCommitments)
        val urgent = ranked.filter { it.isOverdue || it.isDueToday }
        if (urgent.isNotEmpty()) {
            return urgent.map { item ->
                ProactiveAlert(
                    id = item.record.id,
                    title = if (item.isOverdue) "Overdue commitment" else "Due today",
                    description = "${item.record.title} — ${item.whySurfaced}",
                    priority = if (item.isOverdue) AlertPriority.CRITICAL else AlertPriority.HIGH,
                    deadlineIso = item.record.dueLabel,
                    sourceRef = item.record.sourceRef,
                )
            }
        }
        val datedPairs = openCommitments.mapNotNull { c ->
            val dueMs = c.dueAtMillis ?: return@mapNotNull null
            c.title to com.zalmoxis.app.CommitmentEngine.formatIsoDate(dueMs)
        }
        return filterRelevantObligations(datedPairs, currentDateIso)
    }

    companion object {
        fun filterRelevantObligations(
            deadlines: List<Pair<String, String>>, // (description, dateIso "YYYY-MM-DD")
            currentDateIso: String,
        ): List<ProactiveAlert> {
            val alerts = mutableListOf<ProactiveAlert>()
            for ((desc, date) in deadlines) {
                val diffDays = computeDayDiff(currentDateIso, date)
                if (diffDays in 0..7) {
                    val priority = when {
                        diffDays <= 1 -> AlertPriority.CRITICAL
                        diffDays <= 3 -> AlertPriority.HIGH
                        else -> AlertPriority.MEDIUM
                    }
                    alerts.add(
                        ProactiveAlert(
                            id = "ALERT-${desc.hashCode()}-$date",
                            title = if (diffDays <= 1) "Urgent Deadline: Tomorrow or Today" else "Upcoming Deadline in $diffDays days",
                            description = desc,
                            priority = priority,
                            deadlineIso = date,
                            sourceRef = "vault_extraction"
                        )
                    )
                }
            }
            return alerts
        }

        private fun computeDayDiff(currentDateIso: String, targetDateIso: String): Int {
            return try {
                val curParts = currentDateIso.split("-").map { it.toInt() }
                val targetParts = targetDateIso.split("-").map { it.toInt() }
                val curDay = curParts[0] * 365 + curParts[1] * 30 + curParts[2]
                val targetDay = targetParts[0] * 365 + targetParts[1] * 30 + targetParts[2]
                targetDay - curDay
            } catch (_: Exception) {
                999
            }
        }
    }
}

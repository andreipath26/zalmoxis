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
        val alerts = evaluateProactiveObligations()
        for (alert in alerts) {
            if (alert.priority == AlertPriority.CRITICAL || alert.priority == AlertPriority.HIGH) {
                dispatchNotification(alert)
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

    private fun evaluateProactiveObligations(): List<ProactiveAlert> {
        val currentDateIso = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())
        val mockObligations = listOf(
            "Review verified contract obligations" to "2026-12-01"
        )
        return filterRelevantObligations(mockObligations, currentDateIso)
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

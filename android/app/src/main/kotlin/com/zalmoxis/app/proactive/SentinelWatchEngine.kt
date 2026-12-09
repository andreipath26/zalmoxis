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
        // All scheduling is owned by the explicit opt-in reminder worker.
        BackgroundCommitmentWorker.ensureScheduled(context)
        cancel(context)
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
        // Legacy scheduled work migrates to the single permission-controlled worker.
        BackgroundCommitmentWorker.ensureScheduled(applicationContext)
        SentinelWatchScheduler.cancel(applicationContext)
        return Result.success()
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
                java.time.temporal.ChronoUnit.DAYS.between(
                    java.time.LocalDate.parse(currentDateIso), java.time.LocalDate.parse(targetDateIso)
                ).coerceIn(-999L, 999L).toInt()
            } catch (_: Exception) {
                999
            }
        }
    }
}

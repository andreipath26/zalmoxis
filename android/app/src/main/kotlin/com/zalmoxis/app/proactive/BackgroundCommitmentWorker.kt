package com.zalmoxis.app.proactive

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.zalmoxis.app.CommitmentEngine
import com.zalmoxis.app.DeviceQualificationInspector
import com.zalmoxis.app.LocalMemoryCore
import com.zalmoxis.app.MainActivity
import com.zalmoxis.app.MemoryScopePolicy
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

class BackgroundCommitmentWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        try {
            val settings = ProactivePreferences.load(ctx)
            if (!settings.notificationsEnabled || !enabled(ctx)) return Result.success()
            val now = System.currentTimeMillis()
            val date = CommitmentEngine.formatIsoDate(now)
            val snapshot = DeviceQualificationInspector.capture(ctx)
            if (!BatteryBudgetGate.canRunProactivePulse(snapshot.batteryPercent, snapshot.isCharging,
                    snapshot.powerSaveMode, snapshot.thermalTier).first) return Result.success()
            if (!ProactivePolicy.shouldDispatchNotification(settings, ProactivePolicy.currentHour(now), date).first)
                return Result.success()
            val manager = ctx.getSystemService(NotificationManager::class.java)
            if (!manager.areNotificationsEnabled()) return Result.success()
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx,
                    Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return Result.success()
            val db = LocalMemoryCore(ctx)
            val records = try {
                if (db.getAutonomySettings().emergencyStopActive) return Result.success()
                db.listCommitments(MemoryScopePolicy.PERSONAL_USER, MemoryScopePolicy.PERSONAL_CLIENT)
            } finally { db.close() }
            val candidates = BackgroundCommitmentPolicy.eligible(records, now, settings.relevanceThreshold)
            val alerts = candidates.map {
                ProactiveAlert(it.id, "Commitment", "", if ((it.dueAtMillis ?: Long.MAX_VALUE) <= now)
                    AlertPriority.CRITICAL else AlertPriority.HIGH, null, null)
            }
            val transition = UnifiedProactiveCoordinator.evaluatePulse(
                context = ctx,
                settings = settings,
                currentPosture = runCatching { ProactivePosture.valueOf(settings.lastPosture) }.getOrDefault(ProactivePosture.PASSIVE),
                alerts = alerts,
                currentHourOfDay = ProactivePolicy.currentHour(now),
                currentDateIso = date,
                batteryPercent = snapshot.batteryPercent,
                isCharging = snapshot.isCharging,
                powerSaveMode = snapshot.powerSaveMode,
                thermalTier = snapshot.thermalTier,
                emergencyStopActive = false,
                nowMs = now,
            )
            ProactivePreferences.recordPulseState(ctx, transition.to, transition.decision.name + ": " + transition.reason)
            if (transition.decision != SuePulseDecision.ACT) return Result.success()
            val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (prefs.getString("last_reminder_day", "") == date) return Result.success()
            if (!enabled(ctx) || !ProactivePolicy.shouldDispatchNotification(ProactivePreferences.load(ctx),
                    ProactivePolicy.currentHour(), CommitmentEngine.formatIsoDate(System.currentTimeMillis())).first)
                return Result.success()
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Commitment reminders", NotificationManager.IMPORTANCE_DEFAULT))
            if (manager.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) return Result.success()
            val intent = PendingIntent.getActivity(ctx, 32842, Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val stopCheck = LocalMemoryCore(ctx)
            try { if (stopCheck.getAutonomySettings().emergencyStopActive) return Result.success() }
            finally { stopCheck.close() }
            if (!enabled(ctx)) return Result.success()
            manager.notify(32842, NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Zalmoxis Today")
                .setContentText("You have commitments requiring attention. Open Today to review.")
                .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                .setContentIntent(intent).setAutoCancel(true).build())
            prefs.edit().putString("last_reminder_day", date).apply()
            ProactivePreferences.recordNotificationSent(ctx, date)
            return Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            return if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val PREFS = "zalmoxis_background_assistance"
        private const val CHANNEL = "commitment-reminders"
        private const val WORK = "zalmoxis-commitment-reminders"
        fun enabled(context: Context): Boolean =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("enabled", false)

        fun setEnabled(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("enabled", enabled).apply()
            if (enabled) ensureScheduled(context)
            else {
                SentinelWatchScheduler.cancel(context)
                WorkManager.getInstance(context).cancelUniqueWork(WORK)
                context.getSystemService(NotificationManager::class.java).cancel(32842)
            }
        }

        fun ensureScheduled(context: Context) {
            if (!enabled(context)) return
            val request = PeriodicWorkRequestBuilder<BackgroundCommitmentWorker>(30, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build()).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}

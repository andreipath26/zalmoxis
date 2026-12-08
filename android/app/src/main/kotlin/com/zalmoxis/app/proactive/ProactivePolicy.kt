package com.zalmoxis.app.proactive

import android.content.Context
import java.util.Calendar
import java.util.TimeZone

/**
 * Calm, explainable proactive notification policy:
 * - Quiet hours (including overnight wrap such as 22:00 -> 07:00)
 * - Daily notification cap
 * - Explicit pause switch (keeps Today brief useful even when notifications are paused)
 */
data class ProactiveSettings(
    val notificationsEnabled: Boolean = true,
    val quietHoursEnabled: Boolean = true,
    val quietStartHour: Int = 22,
    val quietEndHour: Int = 7,
    val maxNotificationsPerDay: Int = 3,
    val sentTodayCount: Int = 0,
    val sentTodayDateIso: String = "",
    val relevanceThreshold: Double = 0.6,
    val lastPosture: String = "PASSIVE",
    val lastPulseSummary: String = "",
)

object ProactivePolicy {

    fun isWithinQuietHours(
        hourOfDay: Int,
        quietStartHour: Int,
        quietEndHour: Int,
    ): Boolean {
        val h = hourOfDay.coerceIn(0, 23)
        val start = quietStartHour.coerceIn(0, 23)
        val end = quietEndHour.coerceIn(0, 23)
        if (start == end) return false
        return if (start < end) {
            h in start until end
        } else {
            // Overnight window e.g. 22 -> 7
            h >= start || h < end
        }
    }

    fun shouldDispatchNotification(
        settings: ProactiveSettings,
        currentHourOfDay: Int,
        currentDateIso: String,
    ): Pair<Boolean, String> {
        if (!settings.notificationsEnabled) {
            return false to "Proactive notifications are paused."
        }
        if (settings.quietHoursEnabled && isWithinQuietHours(currentHourOfDay, settings.quietStartHour, settings.quietEndHour)) {
            return false to "Quiet hours active (${settings.quietStartHour}:00–${settings.quietEndHour}:00)."
        }
        val sentToday = if (settings.sentTodayDateIso == currentDateIso) settings.sentTodayCount else 0
        if (sentToday >= settings.maxNotificationsPerDay) {
            return false to "Daily notification limit (${settings.maxNotificationsPerDay}) reached."
        }
        return true to "Allowed"
    }

    fun currentHour(nowMillis: Long = System.currentTimeMillis(), timeZone: TimeZone = TimeZone.getDefault()): Int {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        return cal.get(Calendar.HOUR_OF_DAY)
    }
}

object ProactivePreferences {
    private const val PREF_NAME = "zalmoxis_proactive"

    fun load(context: Context): ProactiveSettings {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return ProactiveSettings(
            notificationsEnabled = prefs.getBoolean("notifications_enabled", true),
            quietHoursEnabled = prefs.getBoolean("quiet_hours_enabled", true),
            quietStartHour = prefs.getInt("quiet_start_hour", 22),
            quietEndHour = prefs.getInt("quiet_end_hour", 7),
            maxNotificationsPerDay = prefs.getInt("max_per_day", 3),
            sentTodayCount = prefs.getInt("sent_today_count", 0),
            sentTodayDateIso = prefs.getString("sent_today_date", "") ?: "",
            relevanceThreshold = prefs.getFloat("relevance_threshold", 0.6f).toDouble(),
            lastPosture = prefs.getString("last_posture", "PASSIVE") ?: "PASSIVE",
            lastPulseSummary = prefs.getString("last_pulse_summary", "") ?: "",
        )
    }

    fun save(context: Context, settings: ProactiveSettings) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean("notifications_enabled", settings.notificationsEnabled)
            .putBoolean("quiet_hours_enabled", settings.quietHoursEnabled)
            .putInt("quiet_start_hour", settings.quietStartHour)
            .putInt("quiet_end_hour", settings.quietEndHour)
            .putInt("max_per_day", settings.maxNotificationsPerDay)
            .putInt("sent_today_count", settings.sentTodayCount)
            .putString("sent_today_date", settings.sentTodayDateIso)
            .putFloat("relevance_threshold", settings.relevanceThreshold.toFloat())
            .putString("last_posture", settings.lastPosture)
            .putString("last_pulse_summary", settings.lastPulseSummary)
            .apply()
    }

    fun recordNotificationSent(context: Context, currentDateIso: String) {
        val current = load(context)
        val nextCount = if (current.sentTodayDateIso == currentDateIso) current.sentTodayCount + 1 else 1
        save(
            context,
            current.copy(
                sentTodayCount = nextCount,
                sentTodayDateIso = currentDateIso,
            ),
        )
    }

    fun recordPulseState(context: Context, posture: ProactivePosture, summary: String) {
        val current = load(context)
        save(
            context,
            current.copy(
                lastPosture = posture.name,
                lastPulseSummary = summary,
            ),
        )
    }
}

package com.zalmoxis.app.ui

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.zalmoxis.app.MainActivity
import com.zalmoxis.app.R

/**
 * Lightweight Android Home Screen Widget for Today brief & 1-tap Voice capture.
 */
class ZalmoxisTodayWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            val openToday = PendingIntent.getActivity(
                context,
                appWidgetId,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val openVoice = PendingIntent.getActivity(
                context,
                appWidgetId + 10_000,
                Intent(context, MainActivity::class.java).apply {
                    putExtra("zalmoxis_quick_action", "voice_capture")
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val views = RemoteViews(context.packageName, R.layout.zalmoxis_today_widget).apply {
                setOnClickPendingIntent(R.id.widget_root, openToday)
                setOnClickPendingIntent(R.id.widget_voice_btn, openVoice)
            }
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}

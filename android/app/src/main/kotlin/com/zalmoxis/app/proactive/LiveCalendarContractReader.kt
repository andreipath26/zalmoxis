package com.zalmoxis.app.proactive

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.zalmoxis.app.expansion.CalendarBusyWindow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Live Android CalendarContract reader (opt-in via READ_CALENDAR).
 * Fails closed to an empty list when permission is not granted.
 */
object LiveCalendarContractReader {

    fun hasCalendarPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    suspend fun readBusyWindows(
        context: Context,
        startMs: Long,
        endMs: Long,
    ): List<CalendarBusyWindow> = withContext(Dispatchers.IO) {
        if (!hasCalendarPermission(context)) return@withContext emptyList()
        val windows = mutableListOf<CalendarBusyWindow>()
        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, startMs)
        ContentUris.appendId(builder, endMs)
        val projection = arrayOf(
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.TITLE,
        )
        runCatching {
            context.contentResolver.query(builder.build(), projection, null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
                while (c.moveToNext()) {
                    val begin = c.getLong(0)
                    val end = c.getLong(1)
                    val title = if (c.isNull(2)) "Busy" else c.getString(2)
                    if (end > begin) windows.add(CalendarBusyWindow(begin, end, title))
                }
            }
        }
        windows
    }
}

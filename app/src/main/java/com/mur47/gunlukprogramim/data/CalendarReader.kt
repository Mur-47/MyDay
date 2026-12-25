package com.mur47.gunlukprogramim.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import com.mur47.gunlukprogramim.core.DAY_MIN
import com.mur47.gunlukprogramim.core.DayTask
import com.mur47.gunlukprogramim.core.epochMinute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

data class CalendarEvent(val title: String, val startEpochMin: Long, val endEpochMin: Long)

fun List<CalendarEvent>.conflicting(date: LocalDate, startMin: Int, durationMin: Int): List<CalendarEvent> {
    val start = epochMinute(date, startMin)
    return filter { it.startEpochMin < start + durationMin && it.endEpochMin > start && durationMin > 0 }
}

fun List<CalendarEvent>.conflicting(task: DayTask) = conflicting(task.date, task.startMin, task.durationMin)

/** Takvimi yalnızca okur (tek işlem: sorgu). İzin yoksa boş liste döner. */
class CalendarReader(private val context: Context) {
    fun hasPermission() =
        context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    suspend fun events(date: LocalDate): List<CalendarEvent> = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext emptyList()
        val uri = Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, epochMinute(date, 0) * 60_000)
            ContentUris.appendId(it, epochMinute(date, DAY_MIN) * 60_000)
        }.build()
        try {
            context.contentResolver.query(
                uri,
                arrayOf(Instances.TITLE, Instances.BEGIN, Instances.END),
                "${Instances.ALL_DAY} = 0 AND ${Instances.VISIBLE} = 1" +
                    " AND (${Instances.STATUS} IS NULL OR ${Instances.STATUS} != ${Events.STATUS_CANCELED})" +
                    " AND (${Instances.AVAILABILITY} IS NULL OR ${Instances.AVAILABILITY} != ${Events.AVAILABILITY_FREE})" +
                    " AND (${Instances.SELF_ATTENDEE_STATUS} IS NULL OR ${Instances.SELF_ATTENDEE_STATUS} != ${Attendees.ATTENDEE_STATUS_DECLINED})",
                null,
                "${Instances.BEGIN} ASC",
            )?.use { c ->
                buildList {
                    while (c.moveToNext()) {
                        val title = c.getString(0)?.takeIf { it.isNotBlank() } ?: "Adsız etkinlik"
                        add(CalendarEvent(title, c.getLong(1) / 60_000, c.getLong(2) / 60_000))
                    }
                }
            }.orEmpty()
        } catch (e: RuntimeException) {
            emptyList() // Takvim sağlayıcısı olmayan/bozuk cihazda uygulama çalışmayı sürdürür.
        }
    }
}

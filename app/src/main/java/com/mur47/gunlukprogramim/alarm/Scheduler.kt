package com.mur47.gunlukprogramim.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.mur47.gunlukprogramim.core.AlarmKind
import com.mur47.gunlukprogramim.core.AlarmPlanner
import com.mur47.gunlukprogramim.core.DayTask
import com.mur47.gunlukprogramim.core.PlannedAlarm
import java.time.LocalDate

/** Kurulu alarmları her değişiklikte görevlerle eşitler: fazlası iptal edilir, eksiği kurulur. */
class Scheduler(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val prefs = context.getSharedPreferences("alarmlar", Context.MODE_PRIVATE)

    fun canBeExact() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    @Synchronized
    fun sync(tasks: List<DayTask>, nowEpochMin: Long, today: LocalDate) {
        val until = today.plusDays(HORIZON_DAYS)
        val planned = AlarmPlanner.plan(tasks.filter { it.date <= until }, nowEpochMin)
        val keys = planned.map { key(it.taskId, it.kind) }.toSet()

        (prefs.getStringSet(KEYS, emptySet()).orEmpty() - keys).forEach { old ->
            pendingIntent(old, null, PendingIntent.FLAG_NO_CREATE)?.let { alarms.cancel(it); it.cancel() }
        }
        planned.forEach(::set)
        prefs.edit().putStringSet(KEYS, keys).apply()
    }

    private fun set(alarm: PlannedAlarm) {
        val intent = pendingIntent(key(alarm.taskId, alarm.kind), alarm, PendingIntent.FLAG_UPDATE_CURRENT)!!
        val at = alarm.triggerEpochMin * 60_000
        try {
            if (canBeExact()) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
                return
            }
        } catch (e: SecurityException) {
            // İzin tam bu sırada kaldırıldı: aşağıda yaklaşık alarm kurulur.
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
    }

    private fun pendingIntent(key: String, alarm: PlannedAlarm?, flag: Int): PendingIntent? {
        val intent = Intent(context, AlarmReceiver::class.java).setData(Uri.parse("gorev://$key"))
        if (alarm != null) {
            intent.putExtra(EXTRA_TASK, alarm.taskId)
                .putExtra(EXTRA_KIND, alarm.kind.name)
                .putExtra(EXTRA_TARGET, alarm.targetEpochMin)
        }
        return PendingIntent.getBroadcast(context, 0, intent, flag or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun key(id: Long, kind: AlarmKind) = "$id/${kind.name}"

    companion object {
        const val EXTRA_TASK = "gorev"
        const val EXTRA_KIND = "tur"
        const val EXTRA_TARGET = "hedef"
        private const val KEYS = "kurulu"
        private const val HORIZON_DAYS = 14L
    }
}

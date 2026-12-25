package com.mur47.gunlukprogramim.alarm

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationCompat
import com.mur47.gunlukprogramim.MainActivity
import com.mur47.gunlukprogramim.R
import com.mur47.gunlukprogramim.core.AlarmKind
import com.mur47.gunlukprogramim.core.AlarmPlanner
import com.mur47.gunlukprogramim.core.Category
import com.mur47.gunlukprogramim.core.DayTask
import com.mur47.gunlukprogramim.core.DEFAULT_CATEGORIES
import com.mur47.gunlukprogramim.core.Status
import com.mur47.gunlukprogramim.core.formatMin
import com.mur47.gunlukprogramim.core.formatRange
import com.mur47.gunlukprogramim.data.CalendarEvent

class Notifier(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    init {
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(CH_REMIND, "Görev hatırlatmaları", NotificationManager.IMPORTANCE_HIGH)
                    .apply { description = "Görevden önce, seçtiğin süre kala" },
                NotificationChannel(CH_ASK, "Yaptın mı? soruları", NotificationManager.IMPORTANCE_HIGH)
                    .apply { description = "Görev bitince" },
            ),
        )
    }

    fun allowed() = manager.areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    @SuppressLint("MissingPermission")
    fun show(task: DayTask, category: Category?, kind: AlarmKind, conflicts: List<CalendarEvent>) {
        if (!allowed()) return
        val target = if (kind == AlarmKind.HATIRLATMA) task.startEpochMin else task.endEpochMin
        val builder = NotificationCompat.Builder(context, if (kind == AlarmKind.HATIRLATMA) CH_REMIND else CH_ASK)
            .setSmallIcon(R.drawable.ic_bugun)
            .setColor((category ?: DEFAULT_CATEGORIES[0]).color.toInt())
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open(task.id, postpone = false))
            .addExtras(Bundle().apply { putString(X_KIND, kind.name); putLong(X_TARGET, target) })
        if (kind == AlarmKind.HATIRLATMA) {
            val warning = conflicts.firstOrNull()?.let { "\nTakviminde çakışma: ${it.title}" }.orEmpty()
            val text = if (task.isReminder) "Saat ${formatMin(task.startMin)}"
            else "${formatMin(task.startMin)} başlıyor · ${formatRange(task.startMin, task.durationMin)}$warning"
            builder.setContentTitle(task.title).setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        } else {
            // Süresiz hatırlatıcıda bu bildirim, saati geldiğinde çıkan asıl hatırlatmadır.
            if (task.isReminder) builder.setContentTitle(task.title).setContentText("Saati geldi · ${formatMin(task.startMin)}")
            else builder.setContentTitle("Yaptın mı?")
                .setContentText("${task.title} · ${formatRange(task.startMin, task.durationMin)}")
            builder
                .addAction(0, Status.YAPILDI.label, choose(task.id, Status.YAPILDI))
                .addAction(0, Status.ERTELENDI.label, open(task.id, postpone = true))
                .addAction(0, Status.PASS.label, choose(task.id, Status.PASS))
        }
        manager.notify(TAG, task.id.toInt(), builder.build())
    }

    fun cancel(taskId: Long) = manager.cancel(TAG, taskId.toInt())

    /** Seçimi yapılmış, kaymış ya da silinmiş görevlerin ekranda kalan bildirimlerini kaldırır. */
    fun removeStale(tasks: List<DayTask>) {
        val byId = tasks.associateBy { it.id.toInt() }
        manager.activeNotifications.filter { it.tag == TAG }.forEach { shown ->
            val extras: Bundle = shown.notification.let { n: Notification -> n.extras }
            val kind = extras.getString(X_KIND)?.let(AlarmKind::valueOf) ?: return@forEach
            if (!AlarmPlanner.isStillValid(byId[shown.id], kind, extras.getLong(X_TARGET))) manager.cancel(TAG, shown.id)
        }
    }

    private fun open(taskId: Long, postpone: Boolean): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java)
            .setData(Uri.parse("gorev://$taskId/${if (postpone) "ertele" else "ac"}"))
            .putExtra(MainActivity.EXTRA_TASK, taskId)
            .putExtra(MainActivity.EXTRA_POSTPONE, postpone),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun choose(taskId: Long, status: Status): PendingIntent = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, ActionReceiver::class.java)
            .setData(Uri.parse("gorev://$taskId/${status.name}"))
            .putExtra(Scheduler.EXTRA_TASK, taskId)
            .putExtra(ActionReceiver.EXTRA_STATUS, status.name),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val TAG = "gorev"
        private const val CH_REMIND = "hatirlatma"
        private const val CH_ASK = "soru"
        private const val X_KIND = "gp.tur"
        private const val X_TARGET = "gp.hedef"
    }
}

package com.mur47.gunlukprogramim.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.mur47.gunlukprogramim.App
import com.mur47.gunlukprogramim.core.AlarmKind
import com.mur47.gunlukprogramim.core.AlarmPlanner
import com.mur47.gunlukprogramim.core.Status
import com.mur47.gunlukprogramim.data.conflicting
import kotlinx.coroutines.launch

private fun BroadcastReceiver.run(context: Context, block: suspend (App) -> Unit) {
    val app = context.applicationContext as App
    val pending = goAsync()
    app.scope.launch {
        try {
            block(app)
        } finally {
            pending?.finish()
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = run(context) { app ->
        val kind = intent.getStringExtra(Scheduler.EXTRA_KIND)?.let(AlarmKind::valueOf) ?: return@run
        val task = app.repository.task(intent.getLongExtra(Scheduler.EXTRA_TASK, -1))
        if (task != null && AlarmPlanner.isStillValid(task, kind, intent.getLongExtra(Scheduler.EXTRA_TARGET, -1))) {
            // Önce işaretle: bildirim izni kapalıyken de aynı alarm tekrar tekrar kurulmasın.
            app.repository.markNotified(task, reminded = kind == AlarmKind.HATIRLATMA)
            val conflicts =
                if (kind == AlarmKind.HATIRLATMA) app.calendar.events(task.date).conflicting(task) else emptyList()
            app.notifier.show(task, app.repository.category(task.type), kind, conflicts)
        }
        app.repository.ensureDays()
        app.syncAlarms()
    }
}

/** Bildirimdeki Yapıldı ve Pass düğmeleri. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = run(context) { app ->
        val id = intent.getLongExtra(Scheduler.EXTRA_TASK, -1)
        val status = intent.getStringExtra(EXTRA_STATUS)?.let(Status::valueOf) ?: return@run
        app.repository.setStatus(id, status)
        app.notifier.cancel(id)
    }

    companion object { const val EXTRA_STATUS = "secim" }
}

/** Yeniden başlatma, güncelleme, saat ya da izin değişikliği: alarmlar baştan kurulur. */
class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = run(context) { app ->
        app.repository.ensureDays()
        app.syncAlarms()
    }
}

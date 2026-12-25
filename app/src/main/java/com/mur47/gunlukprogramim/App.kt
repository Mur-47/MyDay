package com.mur47.gunlukprogramim

import android.app.Application
import androidx.room.Room
import com.mur47.gunlukprogramim.alarm.Notifier
import com.mur47.gunlukprogramim.alarm.Scheduler
import com.mur47.gunlukprogramim.core.epochMinute
import com.mur47.gunlukprogramim.core.nowIstanbul
import com.mur47.gunlukprogramim.core.toMin
import com.mur47.gunlukprogramim.data.AppDatabase
import com.mur47.gunlukprogramim.data.CalendarReader
import com.mur47.gunlukprogramim.data.MIGRATION_1_2
import com.mur47.gunlukprogramim.data.Repository
import com.mur47.gunlukprogramim.update.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.FileNotFoundException
import java.time.LocalDateTime
import java.util.Locale

class App : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Testlerde değiştirilebilir. */
    var clock: () -> LocalDateTime = ::nowIstanbul
    var seed: () -> String? = ::readSeed
    var newUpdater: () -> Updater = { Updater(this) }

    val calendar by lazy { CalendarReader(this) }
    val notifier by lazy { Notifier(this) }
    val updater by lazy { newUpdater() }
    val scheduler by lazy { Scheduler(this) }
    val repository by lazy {
        Repository(
            db = Room.databaseBuilder(this, AppDatabase::class.java, "program.db").addMigrations(MIGRATION_1_2).build(),
            seed = { seed() },
            now = { clock() },
            onChanged = ::syncAlarms,
        )
    }

    override fun onCreate() {
        super.onCreate()
        Locale.setDefault(TURKISH)
    }

    suspend fun syncAlarms() {
        val now = clock()
        val tasks = repository.allTasks()
        scheduler.sync(tasks, epochMinute(now.toLocalDate(), now.toLocalTime().toMin()), now.toLocalDate())
        notifier.removeStale(tasks)
    }

    /** Yerelde isteğe bağlı eklenen başlangıç programı; yoksa program boş başlar. */
    private fun readSeed(): String? = try {
        assets.open("baslangic_programi.json").bufferedReader().use { it.readText() }
    } catch (e: FileNotFoundException) {
        null
    }

    companion object { val TURKISH: Locale = Locale.forLanguageTag("tr-TR") }
}

package com.mur47.gunlukprogramim

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.mur47.gunlukprogramim.alarm.ActionReceiver
import com.mur47.gunlukprogramim.alarm.AlarmReceiver
import com.mur47.gunlukprogramim.alarm.Scheduler
import com.mur47.gunlukprogramim.alarm.SystemReceiver
import com.mur47.gunlukprogramim.core.AlarmKind
import com.mur47.gunlukprogramim.core.TemplateTask
import com.mur47.gunlukprogramim.core.PALETTE
import com.mur47.gunlukprogramim.core.NO_REMINDER
import com.mur47.gunlukprogramim.core.DAY_MIN
import com.mur47.gunlukprogramim.core.Countdown
import com.mur47.gunlukprogramim.core.Category
import com.mur47.gunlukprogramim.core.Backup
import com.mur47.gunlukprogramim.core.AppSettings
import com.mur47.gunlukprogramim.core.BackupException
import com.mur47.gunlukprogramim.core.DayTask
import com.mur47.gunlukprogramim.core.MoveRequest
import com.mur47.gunlukprogramim.core.PlanResult
import com.mur47.gunlukprogramim.core.Status
import com.mur47.gunlukprogramim.core.epochMinute
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager
import java.time.LocalDate

/** Gerçek Room veritabanı, alarm ve bildirim servisleriyle uçtan uca. */
@RunWith(RobolectricTestRunner::class)
class IntegrationTest {
    private lateinit var app: App
    private val alarmManager get() = app.getSystemService(AlarmManager::class.java)
    private val notifications get() = app.getSystemService(NotificationManager::class.java)
    private val next = DAY.plusDays(1)

    @Before fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.clock = { at(DAY, 8) }
        app.seed = { DEMO_PROGRAM }
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        runBlocking { app.repository.ensureDays() }
    }

    private suspend fun day(date: LocalDate = DAY) = app.repository.allTasks().filter { it.date == date }
    private suspend fun postpone(t: DayTask, vararg r: MoveRequest): Long =
        app.repository.applyPlan((app.repository.plan(t.id, r.toList()) as PlanResult.Ready).moves)

    /** Görevin kurulu alarmlarının dakikaları. */
    private fun alarms(id: Long): List<Long> = shadowOf(alarmManager).scheduledAlarms
        .filter { shadowOf(it.operation!!).savedIntent.getLongExtra(Scheduler.EXTRA_TASK, -1) == id }
        .map { it.triggerAtMs / 60_000 }.sorted()

    private suspend fun until(what: String, check: suspend () -> Boolean) = try {
        withTimeout(10_000) { while (!check()) delay(20) }
    } catch (e: kotlinx.coroutines.TimeoutCancellationException) { throw AssertionError("Olmadı: $what") }

    private fun fire(task: DayTask, kind: AlarmKind, target: Long) = AlarmReceiver().onReceive(
        app, Intent().putExtra(Scheduler.EXTRA_TASK, task.id).putExtra(Scheduler.EXTRA_KIND, kind.name)
            .putExtra(Scheduler.EXTRA_TARGET, target),
    )

    @Test fun `izinler - takvime yazma ve internet yok`() {
        val requested = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions!!.toSet()
        assertTrue(Manifest.permission.READ_CALENDAR in requested)
        assertTrue(Manifest.permission.WRITE_CALENDAR !in requested)
        assertTrue(Manifest.permission.INTERNET !in requested)
    }

    @Test fun `gun olusur ve her gorevin iki alarmi kurulur`() = runBlocking {
        val (a, b) = day()
        assertEquals(listOf(epochMinute(DAY, 535), epochMinute(DAY, 630)), alarms(a.id))
        assertEquals(listOf(epochMinute(DAY, 655), epochMinute(DAY, 720)), alarms(b.id))
        assertEquals(15 * 2, app.repository.allTasks().size)
    }

    @Test fun `ayni gun erteleme kaydirir, alarmlari tasir, tek adimda geri alinir`() = runBlocking {
        val before = app.repository.allTasks()
        val (a, b) = day()
        val op = postpone(a, MoveRequest(a.id, DAY, 600)) // 1 saat ileri
        val after = day()
        assertEquals(Status.ERTELENDI, after.first { it.id == a.id }.status)
        val new = after.first { it.carried }
        assertEquals(600 to 90, new.startMin to new.durationMin)
        assertEquals(720, after.first { it.id == b.id }.startMin)
        assertTrue(alarms(a.id).isEmpty())
        assertEquals(listOf(epochMinute(DAY, 595), epochMinute(DAY, 690)), alarms(new.id))
        assertEquals(listOf(epochMinute(DAY, 715), epochMinute(DAY, 780)), alarms(b.id))

        assertNull(app.repository.undo(op))
        assertEquals(before, app.repository.allTasks())
        assertTrue(alarms(new.id).isEmpty())
        assertEquals(listOf(epochMinute(DAY, 655), epochMinute(DAY, 720)), alarms(b.id))
    }

    @Test fun `baska gune erteleme 5 dk arayla kaydirir ve programi degistirmez`() = runBlocking {
        val template = app.repository.exportJson().substringBefore("\"gunler\"")
        val (a, _) = day()
        postpone(a, MoveRequest(a.id, next, 540))
        val pending = day(next)
        assertEquals(3, pending.size) 
        assertEquals(listOf(540, 635, 730), pending.map { it.startMin }.sorted())
        assertEquals(template, app.repository.exportJson().substringBefore("\"gunler\""))
        assertEquals(listOf(540, 660), day(next.plusDays(7)).map { it.startMin })
    }

    @Test fun `ertelenen gorevde yapildi secilince kaydirma da geri alinir`() = runBlocking {
        val (a, b) = day()
        postpone(a, MoveRequest(a.id, DAY, 600))
        assertNull(app.repository.setStatus(a.id, Status.YAPILDI))
        assertEquals(listOf(Status.YAPILDI, Status.BEKLIYOR), day().map { it.status })
        assertEquals(660, app.repository.task(b.id)!!.startMin)
    }

    @Test fun `yapildi secimi erteleme olarak degistirilebilir ve geri alininca yapildi kalir`() = runBlocking {
        val (a, _) = day()
        app.repository.setStatus(a.id, Status.YAPILDI)
        val op = postpone(a, MoveRequest(a.id, next, 780))
        assertEquals(Status.ERTELENDI, app.repository.task(a.id)!!.status)
        app.repository.undo(op)
        assertEquals(Status.YAPILDI, app.repository.task(a.id)!!.status)
    }

    @Test fun `ic ice ertelemeler sondan basa geri alinir`() = runBlocking {
        val before = app.repository.allTasks()
        val (a, b) = day()
        val op1 = postpone(a, MoveRequest(a.id, DAY, 600))
        val op2 = postpone(app.repository.task(b.id)!!, MoveRequest(b.id, DAY, 800))
        assertNotNull(app.repository.undo(op1))
        assertNull(app.repository.undo(op2))
        assertNull(app.repository.undo(op1))
        assertEquals(before, app.repository.allTasks())
    }

    @Test fun `hatirlatma ve bitis bildirimi gelir, eski alarm yok sayilir, pass dugmesi calisir`() = runBlocking {
        val (a, _) = day()
        fire(a, AlarmKind.HATIRLATMA, a.startEpochMin + 10) // kaymış görevin eski alarmı
        app.clock = { at(DAY, 8, 55) }
        fire(a, AlarmKind.HATIRLATMA, a.startEpochMin)
        until("hatırlatma") { notifications.activeNotifications.size == 1 }
        until("işaret") { app.repository.task(a.id)!!.remindedFor == a.startEpochMin && alarms(a.id).size == 1 }

        app.clock = { at(DAY, 10, 30) }
        fire(a, AlarmKind.BITIS, a.endEpochMin)
        until("soru") {
            notifications.activeNotifications.singleOrNull()?.notification?.extras?.getString("android.title") == "Yaptın mı?"
        }
        val shown = notifications.activeNotifications.single().notification
        assertEquals(listOf("Yapıldı", "Ertelendi", "Pass"), shown.actions.map { it.title.toString() })
        assertTrue(shadowOf(shown.actions[1].actionIntent).isActivity)
        until("tekrar kurulmadı") { alarms(a.id).isEmpty() }

        ActionReceiver().onReceive(app, shadowOf(shown.actions[2].actionIntent).savedIntent)
        until("pass") { app.repository.task(a.id)!!.status == Status.PASS && notifications.activeNotifications.isEmpty() }
    }

    @Test fun `yeniden baslatinca alarmlar yeniden kurulur`() = runBlocking {
        val (a, _) = day()
        shadowOf(alarmManager).scheduledAlarms.toList().forEach { alarmManager.cancel(it.operation!!) }
        assertTrue(alarms(a.id).isEmpty())
        SystemReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        until("alarmlar") { alarms(a.id).size == 2 }
    }

    @Test fun `tam alarm izni yoksa da alarm kurulur`() = runBlocking {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        app.syncAlarms()
        assertEquals(2, alarms(day()[0].id).size)
    }

    @Test fun `program degisince gelecek degisir, yapilan ve gecmis degismez`() = runBlocking {
        val template = Backup.decode(app.repository.exportJson()).program[0]
        app.repository.setStatus(day()[0].id, Status.YAPILDI)
        val t = TemplateTask(template.id, 1, "IS", "Yeni ad", 480, 520, fixed = true)
        assertNull(app.repository.saveProgram(listOf(t)))
        assertEquals("Proje çalışması", day()[0].title)
        assertEquals("Yeni ad" to true, day(DAY.plusDays(7))[0].let { it.title to it.fixed })
    }

    @Test fun `bir gune istenen kadar gorev, birden fazla gune tek seferde eklenir`() = runBlocking {
        val new = (1..5).flatMap { d -> (0..3).map { TemplateTask(0, d, "EV", "Ek $it", 800 + it * 60, 850 + it * 60) } }
        assertNull(app.repository.saveProgram(new))
        assertEquals(6, day().size)
        assertEquals(6, day(DAY.plusDays(4)).size)
        assertEquals(2, day(DAY.plusDays(5)).size)
    }

    @Test fun `tek seferlik gorev ve hatirlatici eklenir, duzenlenir, silinir, program degisince kalir`() = runBlocking {
        val later = DAY.plusDays(30)
        assertNull(app.repository.saveOneOff(DayTask(0, later, 600, 0, "EV", " Faturayı öde ", remindBefore = 30)))
        val saved = day(later).single { it.isOneOff }
        assertEquals("Faturayı öde", saved.title)
        assertNull(app.repository.saveOneOff(saved.copy(date = DAY, startMin = 700)))
        assertEquals(listOf(epochMinute(DAY, 670), epochMinute(DAY, 700)), alarms(saved.id))
        app.repository.deleteProgram(Backup.decode(app.repository.exportJson()).program[0].id)
        assertEquals(2, day().size)
        assertNotNull(app.repository.saveOneOff(saved.copy(id = 0, date = DAY.minusDays(1))))
        app.repository.deleteOneOff(saved.id)
        assertTrue(alarms(saved.id).isEmpty() && day().none { it.isOneOff })
    }

    @Test fun `hatirlaticinin bildirimi gorev adiyla gelir`() = runBlocking {
        app.repository.saveOneOff(DayTask(0, DAY, 600, 0, "EV", "Su iç", remindBefore = NO_REMINDER))
        val task = day().single { it.isOneOff }
        assertEquals(listOf(epochMinute(DAY, 600)), alarms(task.id))
        app.clock = { at(DAY, 10) }
        fire(task, AlarmKind.BITIS, task.endEpochMin)
        until("bildirim") { notifications.activeNotifications.singleOrNull()?.notification?.extras?.getString("android.title") == "Su iç" }
        assertEquals(3, notifications.activeNotifications.single().notification.actions.size)
    }

    @Test fun `kategori eklenir, kullanilan silinemez, gecmiste kullanilan gizlenir`() = runBlocking {
        val repo = app.repository
        assertNull(repo.saveCategory(Category("", "Mesai", PALETTE[5])))
        assertNotNull(repo.saveCategory(Category("", "mesai", PALETTE[6])))
        val mesai = repo.categories.first().single { it.name == "Mesai" }
        assertNotNull(repo.deleteCategory("IS")) // programda var
        repo.saveOneOff(DayTask(0, DAY, 800, 30, mesai.key, "x"))
        assertNull(repo.deleteCategory(mesai.key))
        assertTrue(repo.category(mesai.key)!!.archived)
        assertNull(repo.deleteCategory("SPOR")) // hiç kullanılmadı
        assertNull(repo.category("SPOR"))
    }

    @Test fun `ayarlar yedekle tasinir`() = runBlocking {
        app.repository.setCountdown(Countdown("Düğün", DAY.plusDays(9)))
        app.repository.setDayEnd(DAY_MIN)
        val json = app.repository.exportJson()
        app.repository.setCountdown(null)
        assertNull(app.repository.settings.first().countdown)
        app.repository.importJson(json)
        assertEquals(AppSettings(Countdown("Düğün", DAY.plusDays(9)), DAY_MIN), app.repository.settings.first())
    }

    @Test fun `uygulama gunlerce acilmasa da gecmis gunler olusur`() = runBlocking {
        app.clock = { at(DAY.plusDays(40), 8) }
        app.repository.ensureDays()
        assertEquals((40 + 15) * 2, app.repository.allTasks().size)
    }

    @Test fun `yedek ve geri yukleme`() = runBlocking {
        val (a, _) = day()
        val op = postpone(a, MoveRequest(a.id, DAY, 600))
        val json = app.repository.exportJson()
        val saved = app.repository.allTasks()
        app.repository.undo(op)
        assertThrows(BackupException::class.java) { runBlocking { app.repository.importJson("bozuk") } }
        app.repository.importJson(json)
        assertEquals(saved, app.repository.allTasks())
        assertNull(app.repository.undo(op)) // geri alma, yedekten sonra da çalışır
    }

    @Test fun `takvim izni yokken bos doner`() = runBlocking {
        assertTrue(app.calendar.events(DAY).isEmpty())
    }
}

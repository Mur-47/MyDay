package com.mur47.gunlukprogramim.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class RulesTest {
    private val monday: LocalDate = LocalDate.of(2027, 3, 1)

    private fun t(id: Long, date: LocalDate, status: Status, start: Int = 600, dur: Int = 60) =
        DayTask(id, date, start, dur, "IS", "Görev $id", status, templateId = id)

    private fun tpl(id: Long, day: Int, start: Int, end: Int) = TemplateTask(id, day, "SPOR", "Ders $id", start, end)

    // --- Program ---

    @Test fun `gorev kurallari`() {
        assertNull(ProgramRules.validate(tpl(1, 1, 600, 660)))
        assertNull(ProgramRules.validate(tpl(1, 1, 600, 600))) // süresiz hatırlatıcı
        assertNull(ProgramRules.validate(tpl(1, 1, 1380, DAY_MIN)))
        assertNotNull(ProgramRules.validate(tpl(1, 1, 700, 600)))
        assertNotNull(ProgramRules.validate(tpl(1, 1, 700, 760).copy(title = " ")))
    }

    @Test fun `program degisince dokunulmamis gorevler guncellenir`() {
        val template = listOf(tpl(1, 1, 600, 660), tpl(2, 1, 700, 760))
        val carried = t(9, monday, Status.BEKLIYOR, 900).copy(templateId = null, carried = true)
        val sync = ProgramRules.syncDay(monday, template, listOf(carried))
        assertEquals(2, sync.insert.size)
        assertTrue(sync.delete.isEmpty())

        val rows = listOf(
            t(11, monday, Status.YAPILDI).copy(templateId = 1),
            t(12, monday, Status.BEKLIYOR, 700).copy(templateId = 2),
            t(13, monday, Status.BEKLIYOR).copy(templateId = 3),
            t(14, monday, Status.BEKLIYOR).copy(templateId = 4, shifted = true),
            carried,
        )
        val s2 = ProgramRules.syncDay(monday, listOf(tpl(1, 1, 500, 560), tpl(2, 1, 800, 860)), rows)
        assertTrue(s2.insert.isEmpty())
        assertEquals(listOf(12L), s2.update.map { it.id })
        assertEquals(listOf(13L), s2.delete.map { it.id })
    }

    // --- Performans ---

    @Test fun `gun renkleri`() {
        fun lvl(vararg s: Status) = Stats.level(s.mapIndexed { i, x -> t(i + 1L, monday, x) })
        assertEquals(DayLevel.BOS, Stats.level(emptyList()))
        assertEquals(DayLevel.BOS, lvl(Status.BEKLIYOR, Status.BEKLIYOR))
        assertEquals(DayLevel.KISMEN, lvl(Status.YAPILDI, Status.BEKLIYOR))
        assertEquals(DayLevel.TAMAM, lvl(Status.YAPILDI, Status.YAPILDI))
        assertEquals(DayLevel.KIRMIZI, lvl(Status.YAPILDI, Status.PASS))
        assertEquals(DayLevel.KIRMIZI, lvl(Status.YAPILDI, Status.ERTELENDI))
    }

    @Test fun `ertelenen gorev yapilinca ilk gun kirmizi, yapildigi gun yesil`() {
        val tue = monday.plusDays(1)
        val all = listOf(
            t(1, monday, Status.ERTELENDI).copy(movedToDate = tue, movedToStart = 600),
            t(2, tue, Status.YAPILDI).copy(carried = true),
        )
        assertEquals(DayLevel.KIRMIZI, Stats.level(all.filter { it.date == monday }))
        assertEquals(DayLevel.TAMAM, Stats.level(all.filter { it.date == tue }))
        // Hafta içinde iki kez sayılmaz.
        assertEquals(Completion(1, 1), Stats.completion(all, monday, monday.plusDays(6)))
        // Yalnız pazartesiye bakınca yapılmamış sayılır.
        assertEquals(Completion(0, 1), Stats.completion(all, monday, monday))
    }

    @Test fun `gelecek gunler yuzdeyi dusurmez`() {
        val all = listOf(t(1, monday, Status.YAPILDI), t(2, monday.plusDays(3), Status.BEKLIYOR))
        val p = Stats.period(all, monday, monday.plusDays(6), monday)
        assertEquals(100, p.completion.percent)
        assertEquals(60, p.minutesByType["IS"])
    }

    @Test fun `seri gorevsiz gunu atlar, bugun bitmediyse bozulmaz, kirmizida sifirlanir`() {
        val d = { i: Long -> monday.plusDays(i) }
        val base = listOf(t(1, d(0), Status.YAPILDI), t(2, d(1), Status.YAPILDI), t(3, d(3), Status.YAPILDI))
        assertEquals(Stats.Streak(3, 3), Stats.streak(base + t(4, d(4), Status.BEKLIYOR), d(4)))
        assertEquals(Stats.Streak(0, 3), Stats.streak(base + t(4, d(4), Status.PASS), d(4)))
        assertEquals(Stats.Streak(0, 3), Stats.streak(base + t(4, d(4), Status.BEKLIYOR), d(5)))
    }

    @Test fun `hafta pazartesi baslar ve harita 12 ayi kapsar`() {
        val sunday = LocalDate.of(2027, 3, 7)
        assertEquals(monday to sunday, Stats.week(sunday))
        val weeks = Stats.heatmapWeeks(sunday)
        assertTrue(weeks.all { w -> w.size == 7 && w[0]!!.dayOfWeek == DayOfWeek.MONDAY })
        assertTrue(weeks.first()[0]!! <= sunday.minusMonths(12))
        assertEquals(sunday, weeks.last().last())
        assertNull(Stats.heatmapWeeks(monday).last()[1])
    }

    @Test fun sayac() = assertEquals(1L, daysUntil(monday, monday.plusDays(1)))

    // --- Alarmlar ---

    @Test fun `5 dk once ve bitiste alarm kurulur, kayinca hedef degisir`() {
        val task = t(1, monday, Status.BEKLIYOR)
        val now = epochMinute(monday, 480)
        val a = AlarmPlanner.plan(listOf(task), now)
        assertEquals(listOf(epochMinute(monday, 595), epochMinute(monday, 660)), a.map { it.triggerEpochMin })
        val moved = task.copy(startMin = 700)
        assertFalse(AlarmPlanner.isStillValid(moved, AlarmKind.HATIRLATMA, a[0].targetEpochMin))
        assertFalse(AlarmPlanner.isStillValid(moved, AlarmKind.BITIS, a[1].targetEpochMin))
        assertTrue(AlarmPlanner.isStillValid(task, AlarmKind.BITIS, a[1].targetEpochMin))
    }

    @Test fun `gonderilen bildirim tekrarlanmaz, secim yapilan gorevin alarmi olmaz`() {
        val task = t(1, monday, Status.BEKLIYOR)
        val sent = task.copy(remindedFor = task.startEpochMin, askedFor = task.endEpochMin)
        assertTrue(AlarmPlanner.plan(listOf(sent), epochMinute(monday, 597)).isEmpty())
        assertTrue(AlarmPlanner.plan(listOf(task.copy(status = Status.PASS)), epochMinute(monday, 0)).isEmpty())
        // Aynı görev kaydıysa yeniden kurulur.
        assertEquals(2, AlarmPlanner.plan(listOf(sent.copy(startMin = 800)), epochMinute(monday, 597)).size)
    }

    @Test fun `telefon kapaliyken kacan soru telafi edilir ama gec kalan hatirlatma gonderilmez`() {
        val now = epochMinute(monday, 900)
        assertEquals(
            listOf(PlannedAlarm(1, AlarmKind.BITIS, now, epochMinute(monday, 660))),
            AlarmPlanner.plan(listOf(t(1, monday, Status.BEKLIYOR)), now),
        )
        assertTrue(AlarmPlanner.plan(listOf(t(1, monday, Status.BEKLIYOR)), now + 3000).isEmpty())
    }

    @Test fun `hatirlatma suresi goreve gore, hatirlatici tek bildirim`() {
        val now = epochMinute(monday, 480)
        fun triggers(t: DayTask) = AlarmPlanner.plan(listOf(t), now).map { it.triggerEpochMin - epochMinute(monday, 0) }
        val task = t(1, monday, Status.BEKLIYOR)
        assertEquals(listOf(570L, 660L), triggers(task.copy(remindBefore = 30)))
        assertEquals(listOf(600L, 660L), triggers(task.copy(remindBefore = 0)))
        assertEquals(listOf(660L), triggers(task.copy(remindBefore = NO_REMINDER)))
        assertEquals(listOf(600L), triggers(task.copy(durationMin = 0, remindBefore = 0)))
        assertEquals(listOf(585L, 600L), triggers(task.copy(durationMin = 0, remindBefore = 15)))
    }

    @Test fun `alarm sayisi android sinirini asmaz, en yakinlar kurulur`() {
        val many = (1L..400L).map { t(it, monday.plusDays(it / 30), Status.BEKLIYOR) }
        val plan = AlarmPlanner.plan(many.reversed(), epochMinute(monday, 0))
        assertEquals(AlarmPlanner.MAX_ALARMS, plan.size)
        assertEquals(plan.minOf { it.triggerEpochMin }, epochMinute(monday, 595))
    }

    // --- Geri alma ---

    private fun log(): Triple<DayTask, DayTask, OperationLog> {
        val a = t(1, monday, Status.BEKLIYOR, 600)
        val b = t(2, monday, Status.BEKLIYOR, 700)
        return Triple(
            a, b,
            OperationLog(
                listOf(
                    RowChange(a.toDto(), a.copy(status = Status.ERTELENDI).toDto()),
                    RowChange(null, a.copy(id = 3, startMin = 660, carried = true).toDto()),
                    RowChange(b.toDto(), b.copy(startMin = 760, shifted = true).toDto()),
                ),
            ),
        )
    }

    private fun OperationLog.rows() = changes.map { it.after!!.toTask() }.associateBy { it.id }

    @Test fun `tum kaydirma geri alinir`() {
        val (a, b, log) = log()
        val r = Undo.plan(log, log.rows()::get) as Undo.Result.Ok
        assertEquals(listOf(a, b), r.restore)
        assertEquals(listOf(3L), r.deleteIds)
    }

    @Test fun `geri alirken yapilmis gorev yerinden oynamaz`() {
        val (a, _, log) = log()
        val rows = log.rows().toMutableMap().also { it[2] = it[2]!!.copy(status = Status.YAPILDI) }
        assertEquals(listOf(a), (Undo.plan(log, rows::get) as Undo.Result.Ok).restore)
    }

    @Test fun `yeni saatinde yapilan ya da yeniden kayan erteleme geri alinamaz`() {
        val (_, _, log) = log()
        val done = log.rows().toMutableMap().also { it[3] = it[3]!!.copy(status = Status.YAPILDI) }
        assertTrue(Undo.plan(log, done::get) is Undo.Result.Refused)
        val moved = log.rows().toMutableMap().also { it[2] = it[2]!!.copy(startMin = 800) }
        assertTrue(Undo.plan(log, moved::get) is Undo.Result.Refused)
    }

    // --- Yedek ---

    @Test fun `yedek gidis donus`() {
        val (_, _, log) = log()
        val dto = BackupDto(
            kategoriler = DEFAULT_CATEGORIES.map { it.toDto() }, sayac = CountdownDto("Sınav", "2027-06-01"),
            program = listOf(tpl(1, 1, 600, 660).toDto()), gunler = listOf(monday.toString()),
            gorevler = log.rows().values.map { it.toDto(operationId = 5) }, islemler = listOf(OperationDto(5, log)),
        )
        assertEquals(dto, Backup.decode(Backup.encode(dto)))
        assertEquals(tpl(1, 1, 600, 660), dto.program[0].toTemplate())
    }

    @Test fun `eski surum yedegi eski kategorilerle acilir`() {
        val dto = Backup.decode("""{"surum":1,"program":[{"gun":1,"tur":"PROJE","ad":"x","baslangic":"09:00","bitis":"10:00"}]}""")
        assertEquals(LEGACY_CATEGORIES, dto.kategoriler.map { it.toCategory() })
        assertEquals(LEGACY_COUNTDOWN, dto.settings().countdown)
    }

    @Test fun `gece yarisi biten gorev yedekte korunur`() {
        val t = tpl(1, 1, 0, DAY_MIN)
        assertEquals(t, t.toDto().toTemplate())
        assertEquals(tpl(1, 1, 0, 0), tpl(1, 1, 0, 0).toDto().toTemplate())
    }

    @Test fun `bozuk yedek reddedilir`() {
        val good = BackupDto(kategoriler = DEFAULT_CATEGORIES.map { it.toDto() }, program = listOf(tpl(1, 1, 600, 660).toDto()))
        listOf(
            "merhaba", "{}", Backup.encode(good.copy(surum = 3)),
            Backup.encode(good.copy(program = listOf(tpl(1, 1, 700, 600).toDto()))),
            Backup.encode(good.copy(program = listOf(tpl(1, 1, 600, 700).copy(type = "YOK").toDto()))),
            Backup.encode(good.copy(gorevler = listOf(t(1, monday, Status.BEKLIYOR).toDto()))),
            Backup.encode(good.copy(gunler = listOf("dün"))),
        ).forEach { assertThrows(it, BackupException::class.java) { Backup.decode(it) } }
    }
}

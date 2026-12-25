package com.mur47.gunlukprogramim.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Örnek görevler uydurmadır. */
class PlannerTest {
    private val day: LocalDate = LocalDate.of(2027, 3, 1)
    private val next = day.plusDays(1)
    private val third = day.plusDays(2)

    private fun t(id: Long, date: LocalDate, start: String, dur: Int, status: Status = Status.BEKLIYOR, carried: Boolean = false) =
        DayTask(id, date, m(start), dur, "IS", "Görev $id", status, templateId = id, carried = carried)

    private fun m(s: String) = s.split(":").let { it[0].toInt() * 60 + it[1].toInt() }

    private fun plan(all: List<DayTask>, vararg req: MoveRequest, now: String = "08:00", dayEnd: Int = DEFAULT_DAY_END_MIN): PlanResult =
        PostponePlanner(day.atStartOfDay().plusMinutes(m(now).toLong()), dayEnd) { d -> all.filter { it.date == d } }
            .plan(all.first { it.id == req[0].taskId }, req.toList())

    private fun req(id: Long, date: LocalDate, start: String) = MoveRequest(id, date, m(start))

    private fun PlanResult.at(id: Long): Pair<LocalDate, String>? =
        moves.firstOrNull { it.task.id == id }?.let { it.newDate to formatMin(it.newStart) }

    // --- Aynı gün ---

    @Test fun `ayni gun sonraki gorevler ayni sure kadar kayar`() {
        val r = plan(listOf(t(1, day, "10:00", 60), t(2, day, "14:00", 30), t(3, day, "16:00", 30)), req(1, day, "11:30"))
        assertTrue(r is PlanResult.Ready)
        assertEquals(day to "11:30", r.at(1))
        assertEquals(day to "15:30", r.at(2))
        assertEquals(day to "17:30", r.at(3))
        assertEquals(listOf(MoveKind.ERTELENDI, MoveKind.KAYDI, MoveKind.KAYDI), r.moves.map { it.kind })
    }

    @Test fun `sure ayni kalir`() {
        val r = plan(listOf(t(1, day, "10:00", 75)), req(1, day, "12:00"))
        assertEquals(75, r.moves.single().task.durationMin)
    }

    @Test fun `ayni gun onceki gorev kaymaz`() {
        val r = plan(listOf(t(1, day, "09:00", 60), t(2, day, "14:00", 30)), req(2, day, "15:00"))
        assertEquals(listOf(2L), r.moves.map { it.task.id })
    }

    @Test fun `yapilmis ve pass gecilmis gorevler asla kaymaz`() {
        val r = plan(
            listOf(
                t(1, day, "10:00", 60), t(2, day, "12:00", 30, Status.YAPILDI),
                t(3, day, "13:00", 30, Status.PASS), t(4, day, "14:00", 30, Status.ERTELENDI), t(5, day, "15:00", 30),
            ),
            req(1, day, "11:00"),
        )
        assertEquals(setOf(1L, 5L), r.moves.map { it.task.id }.toSet())
    }

    @Test fun `yapilmis gorev ertelenemez`() {
        val r = plan(listOf(t(1, day, "10:00", 60, Status.YAPILDI)), req(1, day, "11:00"))
        assertTrue(r is PlanResult.Invalid)
    }

    @Test fun `ayni gun ertelemede ertesi gunun gorevleri degismez`() {
        val r = plan(listOf(t(1, day, "10:00", 60), t(2, next, "10:00", 60)), req(1, day, "11:00"))
        assertEquals(listOf(1L), r.moves.map { it.task.id })
    }

    // --- Başka gün ---

    @Test fun `baska gunde cakisma yoksa kimse kaymaz`() {
        val r = plan(listOf(t(1, day, "10:00", 60), t(2, next, "14:00", 60)), req(1, next, "10:00"))
        assertEquals(listOf(1L), r.moves.map { it.task.id })
        assertEquals(next to "10:00", r.at(1))
    }

    @Test fun `baska gunde cakisanlar sirayla ve 5 dk arayla kayar`() {
        val r = plan(
            listOf(t(1, day, "10:00", 60), t(2, next, "10:30", 60), t(3, next, "11:35", 30)),
            req(1, next, "10:00"),
        )
        assertEquals(next to "11:05", r.at(2)) // 11:00 + 5
        assertEquals(next to "12:10", r.at(3)) // 12:05 + 5
    }

    @Test fun `gelen gorevden once baslamis ama cakisan gorev de ileri kayar`() {
        val r = plan(listOf(t(1, day, "10:00", 60), t(2, next, "09:30", 60)), req(1, next, "10:00"))
        assertEquals(next to "11:05", r.at(2))
    }

    @Test fun `hedef saatten once biten gorev kaymaz`() {
        val r = plan(listOf(t(1, day, "10:00", 60), t(2, next, "09:00", 60)), req(1, next, "10:00"))
        assertEquals(null, r.at(2))
    }

    @Test fun `bitisik gorev 5 dk ara icin kayar, yeterince uzaktaki kaymaz`() {
        val r = plan(
            listOf(t(1, day, "10:00", 60), t(2, next, "11:00", 30), t(3, next, "15:00", 30)),
            req(1, next, "10:00"),
        )
        assertEquals(next to "11:05", r.at(2))
        assertEquals(null, r.at(3))
    }

    @Test fun `baska gunde yapilmis gorev kaymaz`() {
        val r = plan(listOf(t(1, day, "10:00", 60), t(2, next, "10:00", 60, Status.YAPILDI)), req(1, next, "10:00"))
        assertEquals(listOf(1L), r.moves.map { it.task.id })
    }

    @Test fun `eski gundeki diger gorevler baska gune ertelemede yerinde kalir`() {
        val r = plan(listOf(t(1, day, "10:00", 60), t(2, day, "12:00", 60)), req(1, next, "10:00"))
        assertEquals(listOf(1L), r.moves.map { it.task.id })
    }

    // --- 23:00 sınırı ---

    @Test fun `tam 23 00 da biten gorev kabul edilir`() {
        assertTrue(plan(listOf(t(1, day, "10:00", 60)), req(1, day, "22:00")) is PlanResult.Ready)
    }

    @Test fun `ertelenen gorevin kendisi 23 00 u asarsa gecersiz`() {
        val r = plan(listOf(t(1, day, "10:00", 60)), req(1, day, "22:01"))
        assertEquals(0, (r as PlanResult.Invalid).requestIndex)
    }

    @Test fun `kayan gorev 23 00 u asarsa yeni saat istenir ve cevapla plan tamamlanir`() {
        val all = listOf(t(1, day, "18:00", 60), t(2, day, "20:00", 90), t(3, next, "10:00", 60))
        val first = req(1, day, "20:00")
        val r = plan(all, first)
        assertEquals(2L, (r as PlanResult.NeedsNewTime).task.id)
        assertEquals(listOf(1L), r.moves.map { it.task.id }) // aşan görev listede gösterilmez

        val done = plan(all, first, req(2, next, "09:30"))
        assertTrue(done is PlanResult.Ready)
        assertEquals(next to "09:30", done.at(2))
        assertEquals(next to "11:05", done.at(3))
        assertEquals(MoveKind.ERTELENDI, done.moves.first { it.task.id == 2L }.kind)
        assertEquals(MoveKind.KAYDI, done.moves.first { it.task.id == 3L }.kind)
    }

    @Test fun `zincirleme tasma sirayla sorulur`() {
        val all = listOf(t(1, day, "18:00", 60), t(2, day, "20:00", 120), t(3, next, "20:30", 120))
        val a = req(1, day, "20:00")
        assertEquals(2L, (plan(all, a) as PlanResult.NeedsNewTime).task.id)
        val b = req(2, next, "20:00")
        assertEquals(3L, (plan(all, a, b) as PlanResult.NeedsNewTime).task.id)
        assertTrue(plan(all, a, b, req(3, third, "20:00")) is PlanResult.Ready)
    }

    @Test fun `tasan gorev ayni gunde bos bir saate alinabilir`() {
        val all = listOf(t(1, day, "18:00", 60), t(2, day, "20:00", 90))
        val r = plan(all, req(1, day, "20:00"), req(2, day, "18:00"))
        assertTrue(r is PlanResult.Ready)
        assertEquals(MoveKind.KAYDI, r.moves.first { it.task.id == 2L }.kind) // gün değişmedi
    }

    @Test fun `tasan gorev yeni secilen gorevin ustune konamaz`() {
        val all = listOf(t(1, day, "18:00", 60), t(2, day, "20:00", 90))
        val r = plan(all, req(1, day, "20:00"), req(2, day, "20:30"))
        assertEquals(1, (r as PlanResult.Invalid).requestIndex)
    }

    @Test fun `kayan gorev, elle yerlestirilen gorevin uzerinden atlar`() {
        // 2 ve 3 taşar; 2 yarın 10:00'a, 3 yarın 09:00'a konur. Yarınki 4, ikisinin de ardına geçer.
        val all = listOf(
            t(1, day, "17:00", 60), t(2, day, "20:00", 60), t(3, day, "21:30", 55), t(4, next, "09:30", 25),
        )
        val r = plan(all, req(1, day, "20:00"), req(2, next, "10:00"), req(3, next, "09:00"))
        assertTrue(r is PlanResult.Ready)
        assertEquals(next to "11:05", r.at(4))
    }

    // --- Sabit saatli görevler ve hatırlatıcılar ---

    private fun fixed(id: Long, date: LocalDate, start: String, dur: Int) = t(id, date, start, dur).copy(fixed = true)

    @Test fun `sabit saatli gorev kaymaz, kayanlar ardina gecer`() {
        val all = listOf(t(1, day, "09:00", 60), t(2, day, "11:00", 60), fixed(3, day, "13:00", 240), t(4, day, "17:30", 30))
        val r = plan(all, req(1, day, "10:30")) // 90 dk; 2 → 12:30 mesaiye çarpar
        assertTrue(r is PlanResult.Ready)
        assertEquals(null, r.at(3))
        assertEquals(day to "17:05", r.at(2))
        assertEquals(day to "19:00", r.at(4)) // kendi kaymasıyla zaten uygun
    }

    @Test fun `sabitin ardina atlayan gorevin ustune binilmez`() {
        val all = listOf(t(1, day, "09:00", 60), t(2, day, "11:00", 90), fixed(3, day, "13:00", 240), t(4, day, "17:10", 30))
        val r = plan(all, req(1, day, "10:00"))
        assertEquals(day to "17:05", r.at(2)) // 12:00–13:30 çakışırdı
        assertEquals(day to "18:40", r.at(4)) // 18:10 yerine, 18:35 + 5
    }

    @Test fun `baska gunde de sabitin etrafindan gecilir, ustune konamaz`() {
        val all = listOf(t(1, day, "09:00", 60), t(2, next, "10:00", 60), fixed(3, next, "11:30", 60))
        assertEquals(next to "12:35", plan(all, req(1, next, "10:00")).at(2))
        assertEquals(0, (plan(all, req(1, next, "12:00")) as PlanResult.Invalid).requestIndex)
    }

    @Test fun `hatirlatici kaymaz ve kimseyi kaydirmaz`() {
        val all = listOf(t(1, day, "09:00", 60), t(2, day, "10:30", 0), t(3, day, "11:00", 60))
        assertEquals(setOf(1L, 3L), plan(all, req(1, day, "09:30")).moves.map { it.task.id }.toSet())
        assertEquals(listOf(2L), plan(all, req(2, day, "11:15")).moves.map { it.task.id })
    }

    @Test fun `gun sonu ayarlanabilir`() {
        val all = listOf(t(1, day, "18:00", 60))
        assertTrue(plan(all, req(1, day, "20:30"), dayEnd = 21 * 60) is PlanResult.Invalid)
        assertTrue(plan(all, req(1, day, "23:00"), dayEnd = DAY_MIN) is PlanResult.Ready)
    }

    // --- Geçersiz istekler ---

    @Test fun `gecmis saat ve eski saatten onceki saat secilemez`() {
        val all = listOf(t(1, day, "10:00", 60))
        assertTrue(plan(all, req(1, day, "11:00"), now = "12:00") is PlanResult.Invalid)
        assertTrue(plan(all, req(1, day, "09:00")) is PlanResult.Invalid)
        assertTrue(plan(all, req(1, day, "10:00")) is PlanResult.Invalid)
    }

    @Test fun `hicbir planda gorevler cakismaz ve 23 00 asilmaz`() {
        val rnd = java.util.Random(47)
        var ready = 0
        repeat(5000) {
            var id = 1L
            // Çakışmayan rastgele günler
            val all = listOf(day, next, third).flatMap { d ->
                var cursor = 8 * 60
                buildList {
                    while (size < 4) {
                        val start = cursor + rnd.nextInt(120)
                        val dur = 15 + rnd.nextInt(150)
                        if (start + dur > DEFAULT_DAY_END_MIN) break
                        val done = rnd.nextInt(5) == 0
                        add(DayTask(id++, d, start, dur, "IS", "x", if (done) Status.YAPILDI else Status.BEKLIYOR, fixed = rnd.nextInt(5) == 0))
                        cursor = start + dur
                    }
                }
            }
            val first = all.firstOrNull { it.status == Status.BEKLIYOR } ?: return@repeat
            val requests = mutableListOf(MoveRequest(first.id, day.plusDays(rnd.nextInt(3).toLong()), 480 + rnd.nextInt(800)))
            var result: PlanResult
            while (true) {
                result = PostponePlanner(day.atStartOfDay()) { d -> all.filter { it.date == d } }.plan(first, requests)
                val r = result as? PlanResult.NeedsNewTime ?: break
                if (requests.size > 20) break
                requests += MoveRequest(r.task.id, day.plusDays(rnd.nextInt(6).toLong()), 480 + rnd.nextInt(700))
            }
            if (result !is PlanResult.Ready) return@repeat
            ready++
            val moved = result.moves.associateBy { it.task.id }
            assertTrue(result.moves.none { it.task.status == Status.YAPILDI || (it.task.fixed && it.task.id != first.id) })
            val finalDays = all.filter { it.status == Status.BEKLIYOR }.map { t ->
                val mv = moved[t.id]
                Triple(mv?.newDate ?: t.date, mv?.newStart ?: t.startMin, t.durationMin)
            }.groupBy { it.first }
            finalDays.values.forEach { list ->
                val s = list.sortedBy { it.second }
                assertTrue(s.all { it.second + it.third <= DEFAULT_DAY_END_MIN })
                s.zipWithNext { a, b -> assertTrue("$a $b", a.second + a.third <= b.second) }
            }
        }
        assertTrue("yeterli örnek yok: $ready", ready > 1000)
    }
}

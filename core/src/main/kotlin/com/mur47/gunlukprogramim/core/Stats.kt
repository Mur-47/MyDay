package com.mur47.gunlukprogramim.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

enum class DayLevel(val label: String) {
    BOS("Yapılan görev yok"),
    KISMEN("Bir kısmı yapıldı"),
    TAMAM("Tüm görevler yapıldı"),
    KIRMIZI("Ertelenen veya pass geçilen görev var"),
}

data class Completion(val done: Int, val total: Int) {
    val fraction: Float get() = if (total == 0) 0f else done.toFloat() / total
    val percent: Int get() = if (total == 0) 0 else Math.round(done * 100f / total)
}

data class PeriodStats(
    val completion: Completion,
    val postponed: Int,
    val passed: Int,
    val minutesByType: Map<TaskType, Int>,
)

object Stats {
    /** Kırmızı her zaman önceliklidir. */
    fun level(tasks: List<DayTask>): DayLevel = when {
        tasks.any { it.status == Status.ERTELENDI || it.status == Status.PASS } -> DayLevel.KIRMIZI
        tasks.none { it.status == Status.YAPILDI } -> DayLevel.BOS
        tasks.all { it.status == Status.YAPILDI } -> DayLevel.TAMAM
        else -> DayLevel.KISMEN
    }

    /**
     * Aynı dönem içinde ertelenen görev iki kez sayılmaz: yeni satırı sayılır.
     * Dönem dışına ertelenen görev, yapılmamış sayılır.
     */
    fun completion(tasks: List<DayTask>, from: LocalDate, to: LocalDate): Completion {
        val counted = tasks.filter { t ->
            t.date in from..to &&
                !(t.status == Status.ERTELENDI && t.movedToDate != null && t.movedToDate in from..to)
        }
        return Completion(counted.count { it.status == Status.YAPILDI }, counted.size)
    }

    /** [from]–[to] dönemi. Yüzdeye [today] sonrasındaki, henüz gelmemiş günler katılmaz. */
    fun period(tasks: List<DayTask>, from: LocalDate, to: LocalDate, today: LocalDate): PeriodStats {
        val inRange = tasks.filter { it.date in from..to }
        // Dönem içinde ileri bir güne ertelenen görev, günü gelene kadar yapılmamış sayılmaz.
        val counted = inRange.filter {
            it.date <= today || it.status != Status.BEKLIYOR
        }
        return PeriodStats(
            completion = completion(counted, from, to),
            postponed = inRange.count { it.status == Status.ERTELENDI },
            passed = inRange.count { it.status == Status.PASS },
            minutesByType = TaskType.entries.associateWith { type ->
                inRange.filter { it.type == type && it.status == Status.YAPILDI }.sumOf { it.durationMin }
            },
        )
    }

    fun week(today: LocalDate): Pair<LocalDate, LocalDate> {
        val start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return start to start.plusDays(6)
    }

    fun month(today: LocalDate): Pair<LocalDate, LocalDate> =
        today.withDayOfMonth(1) to today.with(TemporalAdjusters.lastDayOfMonth())

    data class Streak(val current: Int, val longest: Int)

    /**
     * Üst üste tüm görevlerin yapıldığı günler. Görevsiz günler seriyi bozmaz ve saymaz;
     * bugün henüz bitmemişse (kırmızı değilse) seriyi bozmaz.
     */
    fun streak(tasks: List<DayTask>, today: LocalDate): Streak {
        var run = 0
        var longest = 0
        tasks.filter { it.date <= today }.groupBy { it.date }.toSortedMap().forEach { (date, list) ->
            when (level(list)) {
                DayLevel.TAMAM -> { run++; longest = maxOf(longest, run) }
                DayLevel.KIRMIZI -> run = 0
                else -> if (date != today) run = 0
            }
        }
        return Streak(run, longest)
    }

    /** Pazartesi başlayan haftalar; son 12 ayı kapsar, bugünden sonrası null. */
    fun heatmapWeeks(today: LocalDate): List<List<LocalDate?>> {
        val first = today.minusMonths(12).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return generateSequence(first) { it.plusWeeks(1) }
            .takeWhile { it <= today }
            .map { monday -> (0L..6L).map { monday.plusDays(it).takeIf { d -> d <= today } } }
            .toList()
    }
}

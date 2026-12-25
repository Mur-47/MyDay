package com.mur47.gunlukprogramim.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

val ISTANBUL: ZoneId = ZoneId.of("Europe/Istanbul")

/** Hiçbir görev bu saati aşamaz (23:00). */
const val DAY_LIMIT_MIN = 23 * 60
const val GAP_MIN = 5
const val MAX_TASKS_PER_DAY = 2
val DGS_DATE: LocalDate = LocalDate.of(2027, 7, 18)

enum class TaskType(val label: String) {
    DGS("DGS"), INGILIZCE("İngilizce"), PROJE("Proje"), GITAR("Gitar")
}

enum class Status(val label: String) {
    BEKLIYOR("Bekliyor"), YAPILDI("Yapıldı"), ERTELENDI("Ertelendi"), PASS("Pass")
}

/** Haftalık ana programdaki görev. [dayOfWeek]: 1 = pazartesi … 7 = pazar. */
data class TemplateTask(
    val id: Long,
    val dayOfWeek: Int,
    val type: TaskType,
    val title: String,
    val startMin: Int,
    val endMin: Int,
)

/**
 * Belirli bir güne ait görev. Ertelenen görevin satırı eski gününde [Status.ERTELENDI] olarak
 * kalır, yeni gününde [carried] işaretli ayrı bir satır açılır.
 */
data class DayTask(
    val id: Long,
    val date: LocalDate,
    val startMin: Int,
    val durationMin: Int,
    val type: TaskType,
    val title: String,
    val status: Status = Status.BEKLIYOR,
    val templateId: Long? = null,
    val carried: Boolean = false,
    val shifted: Boolean = false,
    val movedToDate: LocalDate? = null,
    val movedToStart: Int? = null,
    /** Hatırlatması/sorusu gönderilmiş başlangıç ve bitiş anları (epoch dakika). */
    val remindedFor: Long? = null,
    val askedFor: Long? = null,
) {
    val endMin: Int get() = startMin + durationMin
    val startEpochMin: Long get() = epochMinute(date, startMin)
    val endEpochMin: Long get() = epochMinute(date, endMin)
}

fun epochMinute(date: LocalDate, minute: Int): Long =
    date.atStartOfDay(ISTANBUL).plusMinutes(minute.toLong()).toEpochSecond() / 60

fun nowIstanbul(): LocalDateTime = LocalDateTime.ofInstant(Instant.now(), ISTANBUL)

fun LocalTime.toMin(): Int = hour * 60 + minute

fun formatMin(min: Int): String {
    val m = Math.floorMod(min, 24 * 60)
    return "%02d:%02d".format(java.util.Locale.ROOT, m / 60, m % 60)
}

fun formatRange(startMin: Int, durationMin: Int) =
    "${formatMin(startMin)}–${formatMin(startMin + durationMin)}"

fun formatDuration(min: Int): String = when {
    min < 60 -> "$min dk"
    min % 60 == 0 -> "${min / 60} sa"
    else -> "${min / 60} sa ${min % 60} dk"
}

fun daysToDgs(today: LocalDate): Long = ChronoUnit.DAYS.between(today, DGS_DATE)

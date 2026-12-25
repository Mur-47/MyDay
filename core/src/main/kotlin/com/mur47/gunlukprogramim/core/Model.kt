package com.mur47.gunlukprogramim.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

val ISTANBUL: ZoneId = ZoneId.of("Europe/Istanbul")

const val DAY_MIN = 24 * 60

/** Kaydırmada varsayılan gün sonu (23:00); ayarlardan değiştirilebilir. */
const val DEFAULT_DAY_END_MIN = 23 * 60
const val GAP_MIN = 5
const val DEFAULT_REMIND_MIN = 5

/** Hatırlatma istenmiyor. */
const val NO_REMINDER = -1

/** Kullanıcının tanımladığı görev kategorisi. [color]: 0xAARRGGBB. */
data class Category(val key: String, val name: String, val color: Long, val archived: Boolean = false)

data class Countdown(val name: String, val date: LocalDate)

data class AppSettings(val countdown: Countdown? = null, val dayEndMin: Int = DEFAULT_DAY_END_MIN)

/** Kategoriler için neon renkler. Yeşil ve kırmızı, görev durumlarına ayrılmıştır. */
val PALETTE = listOf(
    0xFF00E5FF, 0xFFB388FF, 0xFFFF9100, 0xFFFF4FD8, 0xFFFFE03D,
    0xFF4D8DFF, 0xFF1DE9B6, 0xFFFFAB91, 0xFF8C9EFF, 0xFFC6FF00,
)

val DEFAULT_CATEGORIES = listOf(
    Category("IS", "İş", PALETTE[0]), Category("DERS", "Ders", PALETTE[1]), Category("SPOR", "Spor", PALETTE[2]),
    Category("EV", "Ev", PALETTE[4]), Category("KISISEL", "Kişisel", PALETTE[3]),
)

/** 1.x sürümlerindeki sabit türler; eski veri ve yedekler için. */
val LEGACY_CATEGORIES = listOf(
    Category("DGS", "DGS", PALETTE[0]), Category("INGILIZCE", "İngilizce", PALETTE[1]),
    Category("PROJE", "Proje", PALETTE[2]), Category("GITAR", "Gitar", PALETTE[3]),
)
val LEGACY_COUNTDOWN = Countdown("DGS", LocalDate.of(2027, 7, 18))

enum class Status(val label: String) {
    BEKLIYOR("Bekliyor"), YAPILDI("Yapıldı"), ERTELENDI("Ertelendi"), PASS("Pass")
}

/**
 * Haftalık ana programdaki görev. [dayOfWeek]: 1 = pazartesi … 7 = pazar.
 * Bitişi başlangıcına eşitse süresiz hatırlatıcıdır.
 */
data class TemplateTask(
    val id: Long,
    val dayOfWeek: Int,
    val type: String,
    val title: String,
    val startMin: Int,
    val endMin: Int,
    val remindBefore: Int = DEFAULT_REMIND_MIN,
    val fixed: Boolean = false,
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
    val type: String,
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
    /** Kaç dakika önce hatırlatılacağı; [NO_REMINDER] ise hatırlatılmaz. */
    val remindBefore: Int = DEFAULT_REMIND_MIN,
    /** Saati sabit (ör. mesai): başka görev ertelenince kendiliğinden kaymaz. */
    val fixed: Boolean = false,
) {
    /** Süresiz hatırlatıcı. */
    val isReminder: Boolean get() = durationMin == 0

    /** Haftalık programdan gelmeyen, elle eklenmiş görev. */
    val isOneOff: Boolean get() = templateId == null && !carried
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
    if (durationMin == 0) formatMin(startMin) else "${formatMin(startMin)}–${formatMin(startMin + durationMin)}"

fun formatDuration(min: Int): String = when {
    min < 60 -> "$min dk"
    min % 60 == 0 -> "${min / 60} sa"
    else -> "${min / 60} sa ${min % 60} dk"
}

fun daysUntil(today: LocalDate, date: LocalDate): Long = ChronoUnit.DAYS.between(today, date)

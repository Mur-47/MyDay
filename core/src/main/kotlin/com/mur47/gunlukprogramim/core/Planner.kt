package com.mur47.gunlukprogramim.core

import java.time.LocalDate
import java.time.LocalDateTime

/** [taskId] görevinin [date] günü [startMin] saatine alınması isteği. */
data class MoveRequest(val taskId: Long, val date: LocalDate, val startMin: Int)

enum class MoveKind { ERTELENDI, KAYDI }

data class Move(
    val task: DayTask,
    val newDate: LocalDate,
    val newStart: Int,
    val kind: MoveKind,
)

sealed interface PlanResult {
    val moves: List<Move>

    /** Onaya hazır. */
    data class Ready(override val moves: List<Move>) : PlanResult

    /** [task] gün sonunu aşıyor, kullanıcıdan yeni tarih ve saat istenmeli. */
    data class NeedsNewTime(val task: DayTask, override val moves: List<Move>) : PlanResult

    /** [requestIndex] numaralı istek geçersiz. */
    data class Invalid(val requestIndex: Int, val reason: String) : PlanResult {
        override val moves: List<Move> get() = emptyList()
    }
}

/**
 * Erteleme ve kaydırma hesabı. Veriyi değiştirmez, yalnızca ne olacağını söyler.
 *
 * İlk istek ertelenen görevdir. Sonraki istekler, gün sonunu ([dayEndMin]) aşan görevler için
 * kullanıcının sırayla verdiği yeni tarih ve saatlerdir.
 *
 * Sabit saatli görevler ve süresiz hatırlatıcılar kendiliğinden kaymaz; kayan görevler
 * sabit saatlilerin ardına geçer.
 */
class PostponePlanner(
    private val now: LocalDateTime,
    private val dayEndMin: Int = DEFAULT_DAY_END_MIN,
    private val tasksOn: (LocalDate) -> List<DayTask>,
) {
    private class Slot(val original: DayTask, var date: LocalDate, var start: Int) {
        val end get() = start + original.durationMin
        val movable get() = !original.fixed && !original.isReminder
        fun overlaps(from: Int, to: Int) = !original.isReminder && from < end && to > start
    }

    private val slots = LinkedHashMap<Long, Slot>()
    private val loadedDays = HashSet<LocalDate>()
    private val pinned = LinkedHashSet<Long>()

    fun plan(first: DayTask, requests: List<MoveRequest>): PlanResult {
        require(requests.isNotEmpty() && requests[0].taskId == first.id)
        slots.clear(); loadedDays.clear(); pinned.clear()
        load(first.date)
        if (first.status == Status.YAPILDI) {
            return PlanResult.Invalid(0, "Yapılmış görev ertelenemez.")
        }
        slots.getOrPut(first.id) { Slot(first, first.date, first.startMin) }

        requests.forEachIndexed { index, request ->
            val slot = if (index == 0) slots.getValue(first.id) else {
                // Yalnızca sıradaki gün sonunu ([dayEndMin]) aşan görev için istek kabul edilir.
                val next = nextOverflow()
                if (next == null || next.original.id != request.taskId) {
                    return PlanResult.Invalid(index, "Bu görev için yeni saat gerekmiyor.")
                }
                next
            }
            validate(slot, request, isFirst = index == 0)?.let {
                return PlanResult.Invalid(index, it)
            }
            load(request.date)
            conflict(slot, request)?.let {
                val which = if (it.original.id in pinned) "Az önce yerleştirdiğin" else "Saati sabit olan"
                return PlanResult.Invalid(
                    index,
                    "$which \"${it.original.title}\" ile çakışıyor " +
                        "(${formatRange(it.start, it.original.durationMin)}). Başka bir saat seç.",
                )
            }
            if (index == 0 && request.date == first.date) shiftSameDay(slot, request)
            else insert(slot, request)
        }

        val overflow = nextOverflow()
        val moves = moves()
        return if (overflow == null) PlanResult.Ready(moves)
        else PlanResult.NeedsNewTime(
            overflow.original,
            moves.filter { it.newStart + it.task.durationMin <= dayEndMin },
        )
    }

    private fun load(date: LocalDate) {
        if (!loadedDays.add(date)) return
        tasksOn(date)
            .filter { it.status == Status.BEKLIYOR && it.id !in slots }
            .forEach { slots[it.id] = Slot(it, it.date, it.startMin) }
    }

    private fun validate(slot: Slot, request: MoveRequest, isFirst: Boolean): String? {
        val task = slot.original
        val target = request.date.atStartOfDay().plusMinutes(request.startMin.toLong())
        return when {
            request.startMin !in 0 until 24 * 60 -> "Geçersiz saat."
            target.isBefore(now.withSecond(0).withNano(0)) -> "Geçmiş bir saat seçilemez."
            isFirst && !target.isAfter(task.date.atStartOfDay().plusMinutes(task.startMin.toLong())) ->
                "Yeni saat, görevin şimdiki saatinden sonra olmalı."
            request.startMin + task.durationMin > dayEndMin ->
                "Görev ${formatMin(request.startMin + task.durationMin)} saatinde biterdi. " +
                    "En geç ${formatMin(dayEndMin)} saatinde bitecek bir saat seç."
            else -> null
        }
    }

    private fun conflict(slot: Slot, request: MoveRequest): Slot? {
        if (slot.original.isReminder) return null
        return obstacles(request.date, slot).firstOrNull {
            it.overlaps(request.startMin, request.startMin + slot.original.durationMin)
        }
    }

    /** Aynı gün: sonraki yapılmamış görevlerin hepsi aynı süre kadar kayar. */
    private fun shiftSameDay(slot: Slot, request: MoveRequest) {
        val oldStart = slot.start
        val delta = request.startMin - oldStart
        slot.start = request.startMin
        pinned += slot.original.id
        if (slot.original.isReminder) return

        val fixed = obstacles(request.date, slot)
        // Biri sabit bir görevin ardına atlarsa sonrakiler onun üstüne binmesin.
        var cursor: Int? = null
        slots.values
            .filter { it !== slot && it.movable && it.date == request.date && it.start >= oldStart }
            .sortedWith(compareBy({ it.start }, { it.original.id }))
            .forEach { other ->
                val target = other.start + delta
                other.start = skip(maxOf(target, cursor ?: target), other.original.durationMin, fixed)
                if (cursor != null || other.start != target) cursor = maxOf(cursor ?: 0, other.end + GAP_MIN)
            }
    }

    /** Başka gün: çakışan ve sonrasındaki görevler, 5 dk arayla gerektiği kadar ileri kayar. */
    private fun insert(slot: Slot, request: MoveRequest) {
        slot.date = request.date
        slot.start = request.startMin
        pinned += slot.original.id

        if (slot.original.isReminder) return

        val fixed = obstacles(request.date, slot)
        var cursor = slot.end + GAP_MIN
        slots.values
            .filter { it.movable && it.date == request.date && it.original.id !in pinned && it.end > slot.start }
            .sortedWith(compareBy({ it.start }, { it.original.id }))
            .forEach { other ->
                if (other.start < cursor) {
                    other.start = skip(cursor, other.original.durationMin, fixed)
                }
                cursor = other.end + GAP_MIN
            }
    }

    /** [start] saatinden başlayıp engellerin ardındaki ilk uygun saat. */
    private fun skip(start: Int, duration: Int, obstacles: List<Slot>): Int = obstacles.fold(start) { s, o ->
        val gap = if (o.original.id in pinned) GAP_MIN else 0
        if (o.overlaps(s - gap, s + duration + gap)) o.end + GAP_MIN else s
    }

    /** Yerinden oynatılamayanlar: elle yerleştirilenler ve sabit saatliler. */
    private fun obstacles(date: LocalDate, except: Slot) = slots.values
        .filter { it !== except && it.date == date && (it.original.id in pinned || it.original.fixed) }
        .filter { !it.original.isReminder }
        .sortedBy { it.start }

    private fun nextOverflow(): Slot? = slots.values
        .filter { it.isMoved && it.end > dayEndMin }
        .minWithOrNull(compareBy({ it.date }, { it.start }, { it.original.id }))

    private val Slot.isMoved get() = date != original.date || start != original.startMin

    private fun moves(): List<Move> = slots.values
        .filter { it.isMoved }
        .map {
            val postponed = it.original.id == pinned.first() || it.date != it.original.date
            Move(it.original, it.date, it.start, if (postponed) MoveKind.ERTELENDI else MoveKind.KAYDI)
        }
        .sortedWith(compareBy({ it.newDate }, { it.newStart }))
}

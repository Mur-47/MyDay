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

    /** [task] 23:00'ü aşıyor, kullanıcıdan yeni tarih ve saat istenmeli. */
    data class NeedsNewTime(val task: DayTask, override val moves: List<Move>) : PlanResult

    /** [requestIndex] numaralı istek geçersiz. */
    data class Invalid(val requestIndex: Int, val reason: String) : PlanResult {
        override val moves: List<Move> get() = emptyList()
    }
}

/**
 * Erteleme ve kaydırma hesabı. Veriyi değiştirmez, yalnızca ne olacağını söyler.
 *
 * İlk istek ertelenen görevdir. Sonraki istekler, 23:00'ü aşan görevler için
 * kullanıcının sırayla verdiği yeni tarih ve saatlerdir.
 */
class PostponePlanner(
    private val now: LocalDateTime,
    private val tasksOn: (LocalDate) -> List<DayTask>,
) {
    private class Slot(val original: DayTask, var date: LocalDate, var start: Int) {
        val end get() = start + original.durationMin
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
                // Yalnızca sıradaki 23:00'ü aşan görev için istek kabul edilir.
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
            pinnedConflict(slot, request)?.let {
                return PlanResult.Invalid(
                    index,
                    "Az önce yerleştirdiğin \"${it.original.title}\" ile çakışıyor " +
                        "(${formatRange(it.start, it.original.durationMin)}).",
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
            moves.filter { it.newStart + it.task.durationMin <= DAY_LIMIT_MIN },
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
            request.startMin + task.durationMin > DAY_LIMIT_MIN ->
                "Görev ${formatMin(request.startMin + task.durationMin)} saatinde biterdi. " +
                    "En geç 23:00'te bitecek bir saat seç."
            else -> null
        }
    }

    private fun pinnedConflict(slot: Slot, request: MoveRequest): Slot? {
        val end = request.startMin + slot.original.durationMin
        return pinnedOn(request.date).firstOrNull {
            it !== slot && request.startMin < it.end && end > it.start
        }
    }

    /** Aynı gün: sonraki yapılmamış görevlerin hepsi aynı süre kadar kayar. */
    private fun shiftSameDay(slot: Slot, request: MoveRequest) {
        val oldStart = slot.start
        val delta = request.startMin - oldStart
        slots.values
            .filter { it !== slot && it.date == request.date && it.start >= oldStart }
            .forEach { it.start += delta }
        slot.start = request.startMin
        pinned += slot.original.id
    }

    /** Başka gün: çakışan ve sonrasındaki görevler, 5 dk arayla gerektiği kadar ileri kayar. */
    private fun insert(slot: Slot, request: MoveRequest) {
        slot.date = request.date
        slot.start = request.startMin
        pinned += slot.original.id

        val fixed = pinnedOn(request.date).sortedBy { it.start }
        var cursor = slot.end + GAP_MIN
        slots.values
            .filter { it.date == request.date && it.original.id !in pinned && it.end > slot.start }
            .sortedWith(compareBy({ it.start }, { it.original.id }))
            .forEach { other ->
                if (other.start < cursor) {
                    var start = cursor
                    for (f in fixed) {
                        val clashes = start < f.end + GAP_MIN &&
                            start + other.original.durationMin + GAP_MIN > f.start
                        if (clashes) start = f.end + GAP_MIN
                    }
                    other.start = start
                }
                cursor = other.end + GAP_MIN
            }
    }

    private fun pinnedOn(date: LocalDate) =
        slots.values.filter { it.original.id in pinned && it.date == date }

    private fun nextOverflow(): Slot? = slots.values
        .filter { it.isMoved && it.end > DAY_LIMIT_MIN }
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

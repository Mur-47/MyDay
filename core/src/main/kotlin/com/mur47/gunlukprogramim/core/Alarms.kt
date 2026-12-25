package com.mur47.gunlukprogramim.core

enum class AlarmKind { HATIRLATMA, BITIS }

/** [targetEpochMin]: alarmın ait olduğu başlangıç/bitiş anı; görev kaydıysa eski alarm böyle ayıklanır. */
data class PlannedAlarm(
    val taskId: Long,
    val kind: AlarmKind,
    val triggerEpochMin: Long,
    val targetEpochMin: Long,
)

object AlarmPlanner {
    const val REMIND_BEFORE_MIN = 5
    private const val CATCH_UP_MIN = 24 * 60

    /**
     * Kurulu olması gereken alarmların tamamı. Telefon kapalıyken kaçan "Yaptın mı?" sorusu
     * 24 saat içinde telafi edilir.
     */
    fun plan(tasks: List<DayTask>, nowEpochMin: Long): List<PlannedAlarm> =
        tasks.filter { it.status == Status.BEKLIYOR }.flatMap { t ->
            buildList {
                val start = t.startEpochMin
                val end = t.endEpochMin
                if (t.remindedFor != start && start > nowEpochMin) {
                    add(PlannedAlarm(t.id, AlarmKind.HATIRLATMA, maxOf(start - REMIND_BEFORE_MIN, nowEpochMin), start))
                }
                if (t.askedFor != end && end > nowEpochMin - CATCH_UP_MIN) {
                    add(PlannedAlarm(t.id, AlarmKind.BITIS, maxOf(end, nowEpochMin), end))
                }
            }
        }

    /** Alarm çaldığında görev hâlâ bekliyor ve saati değişmemiş mi? */
    fun isStillValid(task: DayTask?, kind: AlarmKind, targetEpochMin: Long): Boolean {
        if (task == null || task.status != Status.BEKLIYOR) return false
        return targetEpochMin == when (kind) {
            AlarmKind.HATIRLATMA -> task.startEpochMin
            AlarmKind.BITIS -> task.endEpochMin
        }
    }
}

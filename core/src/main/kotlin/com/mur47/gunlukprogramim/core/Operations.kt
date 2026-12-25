package com.mur47.gunlukprogramim.core

import kotlinx.serialization.Serializable
import java.time.LocalDate

/** Bir satırın kaydırmadan önceki ve sonraki hâli. [after] null ise [before] yoktur ve tersi. */
@Serializable
data class RowChange(val before: TaskDto? = null, val after: TaskDto? = null)

/** Tek dokunuşla geri alınabilen erteleme işlemi. */
@Serializable
data class OperationLog(val changes: List<RowChange>)

object Undo {
    sealed interface Result {
        data class Ok(val restore: List<DayTask>, val deleteIds: List<Long>) : Result
        data class Refused(val reason: String) : Result
    }

    /**
     * Yapılmış görevlere dokunmaz. Daha yeni bir işlem aynı görevleri değiştirdiyse reddeder.
     */
    fun plan(log: OperationLog, current: (Long) -> DayTask?): Result {
        val restore = mutableListOf<DayTask>()
        val deletes = mutableListOf<Long>()
        for (change in log.changes) {
            val after = change.after ?: continue
            val row = current(after.id)
            if (change.before == null) {
                when {
                    row == null -> continue
                    row.status == Status.YAPILDI ->
                        return Result.Refused("\"${row.title}\" yeni saatinde yapıldı. Önce Yapıldı seçimini kaldır.")
                    row.status == Status.ERTELENDI ->
                        return Result.Refused("\"${row.title}\" yeniden ertelendi. Önce o ertelemeyi geri al.")
                    row.status == Status.PASS ->
                        return Result.Refused("\"${row.title}\" yeni saatinde pass geçildi. Önce Pass seçimini kaldır.")
                    row.date != LocalDate.parse(after.date) || row.startMin != after.startMin ->
                        return Result.Refused("\"${row.title}\" sonradan yeniden kaydı. Önce son ertelemeyi geri al.")
                    else -> deletes += row.id
                }
            } else {
                val before = change.before.toTask()
                if (row == null) return Result.Refused("\"${before.title}\" artık programda yok.")
                val wasPostponed = after.status == Status.ERTELENDI.name
                when {
                    // Kayan görev bu arada yapıldıysa yerinde kalır.
                    !wasPostponed && row.status == Status.YAPILDI -> continue
                    !wasPostponed && row.status == Status.ERTELENDI ->
                        return Result.Refused("\"${row.title}\" sonradan ertelendi. Önce o ertelemeyi geri al.")
                    row.startMin != after.startMin ->
                        return Result.Refused("\"${row.title}\" sonradan yeniden kaydı. Önce son ertelemeyi geri al.")
                    wasPostponed -> restore += before
                    else -> restore += row.copy(startMin = before.startMin, shifted = before.shifted)
                }
            }
        }
        return Result.Ok(restore, deletes)
    }
}

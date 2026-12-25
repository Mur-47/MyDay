package com.mur47.gunlukprogramim.core

import java.time.LocalDate

object ProgramRules {
    /** Haftalık programa [candidate] eklenebilir/güncellenebilir mi? Sorun yoksa null. */
    fun validate(candidate: TemplateTask, all: List<TemplateTask>): String? {
        val sameDay = all.filter { it.dayOfWeek == candidate.dayOfWeek && it.id != candidate.id }
        return when {
            candidate.dayOfWeek !in 1..7 -> "Geçersiz gün."
            candidate.title.isBlank() -> "Görev adı boş olamaz."
            candidate.startMin !in 0 until 24 * 60 -> "Geçersiz saat."
            candidate.endMin <= candidate.startMin -> "Bitiş, başlangıçtan sonra olmalı."
            candidate.endMin > DAY_LIMIT_MIN -> "Görev en geç 23:00'te bitmeli."
            sameDay.size >= MAX_TASKS_PER_DAY -> "Bir günde en fazla $MAX_TASKS_PER_DAY görev olabilir."
            else -> sameDay.firstOrNull {
                candidate.startMin < it.endMin && candidate.endMin > it.startMin
            }?.let { "\"${it.title}\" ile çakışıyor (${formatMin(it.startMin)}–${formatMin(it.endMin)})." }
        }
    }

    data class DaySync(
        val insert: List<DayTask>,
        val update: List<DayTask>,
        val delete: List<DayTask>,
    )

    /**
     * Ana program değişince oluşturulmuş bir günü günceller. Yalnızca dokunulmamış (bekleyen,
     * kaymamış, ertelenip gelmemiş) görevler değişir. Eklenen görevlerin id'si 0'dır.
     */
    fun syncDay(date: LocalDate, template: List<TemplateTask>, existing: List<DayTask>): DaySync {
        val today = template.filter { it.dayOfWeek == date.dayOfWeek.value }
        fun untouched(t: DayTask) = t.status == Status.BEKLIYOR && !t.shifted && !t.carried
        val insert = mutableListOf<DayTask>()
        val update = mutableListOf<DayTask>()
        for (t in today) {
            val row = existing.firstOrNull { it.templateId == t.id }
            if (row == null) {
                insert += DayTask(0, date, t.startMin, t.endMin - t.startMin, t.type, t.title, templateId = t.id)
            } else if (untouched(row)) {
                val new = row.copy(
                    startMin = t.startMin, durationMin = t.endMin - t.startMin, type = t.type, title = t.title,
                )
                if (new != row) update += new
            }
        }
        val ids = today.map { it.id }.toSet()
        val delete = existing.filter { it.templateId != null && it.templateId !in ids && untouched(it) }
        return DaySync(insert, update, delete)
    }
}

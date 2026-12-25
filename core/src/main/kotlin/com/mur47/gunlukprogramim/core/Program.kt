package com.mur47.gunlukprogramim.core

import java.time.LocalDate

object ProgramRules {
    /** Kaydedilebilir mi? Sorun yoksa null. Bitiş = başlangıç, süresiz hatırlatıcı demektir. */
    fun validate(title: String, startMin: Int, endMin: Int): String? = when {
        title.isBlank() -> "Görev adı boş olamaz."
        startMin !in 0 until DAY_MIN -> "Geçersiz saat."
        endMin < startMin -> "Bitiş, başlangıçtan sonra olmalı. Gece yarısını aşan görevi iki ayrı görev olarak ekle."
        endMin > DAY_MIN -> "Görev en geç gece yarısı bitmeli."
        else -> null
    }

    fun validate(t: TemplateTask): String? =
        if (t.dayOfWeek !in 1..7) "Geçersiz gün." else validate(t.title, t.startMin, t.endMin)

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
                insert += DayTask(0, date, t.startMin, t.endMin - t.startMin, t.type, t.title,
                    templateId = t.id, remindBefore = t.remindBefore, fixed = t.fixed)
            } else if (untouched(row)) {
                val new = row.copy(
                    startMin = t.startMin, durationMin = t.endMin - t.startMin, type = t.type, title = t.title,
                    remindBefore = t.remindBefore, fixed = t.fixed,
                )
                if (new != row) update += new
            }
        }
        val ids = today.map { it.id }.toSet()
        val delete = existing.filter { it.templateId != null && it.templateId !in ids && untouched(it) }
        return DaySync(insert, update, delete)
    }
}

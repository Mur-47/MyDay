package com.mur47.gunlukprogramim

import java.time.LocalDate
import java.time.LocalDateTime

/** Uydurma program: gerçek bir kişinin takvimi değildir. */
val DEMO_PROGRAM: String = buildString {
    append("{\"program\":[")
    append(
        (1..7).joinToString(",") { day ->
            val (type, title) = listOf(
                "INGILIZCE" to "Örnek kelime tekrarı", "PROJE" to "Örnek proje", "GITAR" to "Örnek gitar çalışması",
            )[day % 3]
            """{"gun":$day,"tur":"DGS","ad":"Örnek konu tekrarı","baslangic":"09:00","bitis":"10:30"},""" +
                """{"gun":$day,"tur":"$type","ad":"$title","baslangic":"11:00","bitis":"12:00"}"""
        },
    )
    append("]}")
}
val DAY: LocalDate = LocalDate.of(2027, 3, 1) // pazartesi

fun at(date: LocalDate, hour: Int, minute: Int = 0): LocalDateTime = date.atTime(hour, minute)

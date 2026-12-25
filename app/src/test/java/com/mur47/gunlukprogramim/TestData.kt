package com.mur47.gunlukprogramim

import com.mur47.gunlukprogramim.core.Backup
import com.mur47.gunlukprogramim.core.BackupDto
import com.mur47.gunlukprogramim.core.CountdownDto
import com.mur47.gunlukprogramim.core.DEFAULT_CATEGORIES
import com.mur47.gunlukprogramim.core.TemplateDto
import com.mur47.gunlukprogramim.core.toDto
import java.time.LocalDate
import java.time.LocalDateTime

/** Uydurma program: gerçek bir kişinin takvimi değildir. Her gün iki görev. */
val DEMO_PROGRAM: String = Backup.encode(
    BackupDto(
        kategoriler = DEFAULT_CATEGORIES.map { it.toDto() },
        sayac = CountdownDto("Tatil", "2027-07-01"),
        program = (1..7).flatMap { day ->
            val (type, title) = listOf("DERS" to "Kitap okuma", "EV" to "Market alışverişi", "KISISEL" to "Yürüyüş")[day % 3]
            listOf(
                TemplateDto(0, day, "IS", "Proje çalışması", "09:00", "10:30"),
                TemplateDto(0, day, type, title, "11:00", "12:00"),
            )
        },
    ),
)
val DAY: LocalDate = LocalDate.of(2027, 3, 1) // pazartesi

fun at(date: LocalDate, hour: Int, minute: Int = 0): LocalDateTime = date.atTime(hour, minute)

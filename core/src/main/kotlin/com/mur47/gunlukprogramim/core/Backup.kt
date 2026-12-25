package com.mur47.gunlukprogramim.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate

@Serializable
data class TemplateDto(
    val id: Long = 0,
    /** 1 = pazartesi … 7 = pazar */
    val gun: Int,
    val tur: String,
    val ad: String,
    /** "09:00" */
    val baslangic: String,
    val bitis: String,
)

@Serializable
data class TaskDto(
    val id: Long,
    val date: String,
    val startMin: Int,
    val durationMin: Int,
    val type: String,
    val title: String,
    val status: String,
    val templateId: Long? = null,
    val carried: Boolean = false,
    val shifted: Boolean = false,
    val movedToDate: String? = null,
    val movedToStart: Int? = null,
    val operationId: Long? = null,
    val remindedFor: Long? = null,
    val askedFor: Long? = null,
)

@Serializable
data class OperationDto(val id: Long, val log: OperationLog)

@Serializable
data class BackupDto(
    val surum: Int = 1,
    val uygulama: String = "Günlük Programım",
    val program: List<TemplateDto>,
    val gunler: List<String> = emptyList(),
    val gorevler: List<TaskDto> = emptyList(),
    val islemler: List<OperationDto> = emptyList(),
)

fun DayTask.toDto(operationId: Long? = null) = TaskDto(
    id, date.toString(), startMin, durationMin, type.name, title, status.name, templateId,
    carried, shifted, movedToDate?.toString(), movedToStart, operationId, remindedFor, askedFor,
)

fun TaskDto.toTask() = DayTask(
    id, LocalDate.parse(date), startMin, durationMin, TaskType.valueOf(type), title,
    Status.valueOf(status), templateId, carried, shifted, movedToDate?.let(LocalDate::parse),
    movedToStart, remindedFor, askedFor,
)

fun TemplateTask.toDto() = TemplateDto(id, dayOfWeek, type.name, title, formatMin(startMin), formatMin(endMin))

fun TemplateDto.toTemplate() =
    TemplateTask(id, gun, TaskType.valueOf(tur), ad, parseMin(baslangic), parseMin(bitis))

private fun parseMin(text: String): Int {
    val (h, m) = text.split(":").also { require(it.size == 2) }.map { it.toInt() }
    require(h in 0..23 && m in 0..59)
    return h * 60 + m
}

class BackupException(message: String) : Exception(message)

object Backup {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(backup: BackupDto): String = json.encodeToString(backup)

    /** Bozuk ya da kurallara uymayan dosyada [BackupException] fırlatır; hiçbir veri değişmeden durulur. */
    fun decode(text: String): BackupDto {
        val dto = try {
            json.decodeFromString<BackupDto>(text)
        } catch (e: IllegalArgumentException) {
            throw BackupException("Bu dosya bir Günlük Programım yedeği değil.")
        }
        if (dto.surum != 1) throw BackupException("Yedek, uygulamanın daha yeni bir sürümüyle alınmış.")
        try {
            val program = dto.program.map { it.toTemplate() }
            program.forEachIndexed { i, t ->
                // Aynı id'li kayıtlar (ör. id'siz program dosyası) da kontrol edilsin diye sıra numarası verilir.
                val indexed = program.mapIndexed { j, x -> x.copy(id = j.toLong()) }
                ProgramRules.validate(t.copy(id = i.toLong()), indexed)?.let {
                    throw BackupException("Yedekteki program hatalı: $it")
                }
            }
            val programIds = program.map { it.id }.filter { it != 0L }
            require(programIds.toSet().size == programIds.size)
            val days = dto.gunler.map(LocalDate::parse).toSet()
            val tasks = dto.gorevler.map { it.toTask() }
            require(tasks.map { it.id }.toSet().size == tasks.size)
            require(tasks.all { it.id > 0 && it.durationMin > 0 && it.startMin >= 0 && it.endMin <= DAY_LIMIT_MIN })
            require(tasks.all { it.date in days })
            val ops = dto.islemler.map { it.id }
            require(ops.toSet().size == ops.size)
            require(dto.gorevler.all { it.operationId == null || it.operationId in ops })
            dto.islemler.flatMap { it.log.changes }.forEach { it.before?.toTask(); it.after?.toTask() }
        } catch (e: BackupException) {
            throw e
        } catch (e: Exception) {
            throw BackupException("Yedek dosyası bozuk.")
        }
        return dto
    }
}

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
    val hatirlatma: Int = DEFAULT_REMIND_MIN,
    val sabit: Boolean = false,
)

@Serializable
data class CategoryDto(val anahtar: String, val ad: String, val renk: String, val arsiv: Boolean = false)

@Serializable
data class CountdownDto(val ad: String, val tarih: String)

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
    val remindBefore: Int = DEFAULT_REMIND_MIN,
    val fixed: Boolean = false,
)

@Serializable
data class OperationDto(val id: Long, val log: OperationLog)

@Serializable
data class BackupDto(
    val surum: Int = Backup.VERSION,
    val uygulama: String = "MyDay",
    val kategoriler: List<CategoryDto> = emptyList(),
    val sayac: CountdownDto? = null,
    val gunSonu: String = formatMin(DEFAULT_DAY_END_MIN),
    val program: List<TemplateDto>,
    val gunler: List<String> = emptyList(),
    val gorevler: List<TaskDto> = emptyList(),
    val islemler: List<OperationDto> = emptyList(),
)

fun DayTask.toDto(operationId: Long? = null) = TaskDto(
    id, date.toString(), startMin, durationMin, type, title, status.name, templateId,
    carried, shifted, movedToDate?.toString(), movedToStart, operationId, remindedFor, askedFor,
    remindBefore, fixed,
)

fun TaskDto.toTask() = DayTask(
    id, LocalDate.parse(date), startMin, durationMin, type, title,
    Status.valueOf(status), templateId, carried, shifted, movedToDate?.let(LocalDate::parse),
    movedToStart, remindedFor, askedFor, remindBefore, fixed,
)

fun TemplateTask.toDto() =
    TemplateDto(id, dayOfWeek, type, title, clockText(startMin), clockText(endMin), remindBefore, fixed)

fun TemplateDto.toTemplate() =
    TemplateTask(id, gun, tur, ad, parseMin(baslangic), parseMin(bitis), hatirlatma, sabit)

fun Category.toDto() = CategoryDto(key, name, "#%08X".format(java.util.Locale.ROOT, color), archived)
fun CategoryDto.toCategory() = Category(anahtar, ad, renk.removePrefix("#").toLong(16), arsiv)

fun BackupDto.settings() = AppSettings(
    sayac?.let { Countdown(it.ad, LocalDate.parse(it.tarih)) }, parseMin(gunSonu),
)

/** Gece yarısı bitişi "24:00" yazılır ki 00:00 ile karışmasın. */
fun clockText(min: Int) = if (min == DAY_MIN) "24:00" else formatMin(min)

private fun parseMin(text: String): Int {
    val (h, m) = text.split(":").also { require(it.size == 2) }.map { it.toInt() }
    require((h in 0..23 && m in 0..59) || (h == 24 && m == 0))
    return h * 60 + m
}

class BackupException(message: String) : Exception(message)

object Backup {
    const val VERSION = 2

    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(backup: BackupDto): String = json.encodeToString(backup)

    /** Bozuk ya da kurallara uymayan dosyada [BackupException] fırlatır; hiçbir veri değişmeden durulur. */
    fun decode(text: String): BackupDto {
        val raw = try {
            json.decodeFromString<BackupDto>(text)
        } catch (e: IllegalArgumentException) {
            throw BackupException("Bu dosya bir MyDay yedeği değil.")
        }
        if (raw.surum !in 1..VERSION) throw BackupException("Yedek, uygulamanın daha yeni bir sürümüyle alınmış.")
        // 1. sürüm dosyalarında surum alanı bulunmayabilir; kategorisiz dosya eski sabit türleri kullanır.
        val dto = if (raw.kategoriler.isNotEmpty()) raw else raw.copy(
            surum = VERSION,
            kategoriler = LEGACY_CATEGORIES.map { it.toDto() },
            sayac = raw.sayac ?: LEGACY_COUNTDOWN.let { CountdownDto(it.name, it.date.toString()) },
        )
        try {
            val keys = dto.kategoriler.map { it.toCategory().key }
            require(keys.toSet().size == keys.size)
            require(dto.settings().dayEndMin in 1..DAY_MIN)
            val program = dto.program.map { it.toTemplate() }
            program.forEach { t ->
                ProgramRules.validate(t)?.let { throw BackupException("Yedekteki program hatalı: $it") }
            }
            require((program.map { it.type } + dto.gorevler.map { it.type }).all { it in keys })
            val programIds = program.map { it.id }.filter { it != 0L }
            require(programIds.toSet().size == programIds.size)
            val days = dto.gunler.map(LocalDate::parse).toSet()
            val tasks = dto.gorevler.map { it.toTask() }
            require(tasks.map { it.id }.toSet().size == tasks.size)
            require(tasks.all { it.id > 0 && it.durationMin >= 0 && it.startMin >= 0 && it.endMin <= DAY_MIN })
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

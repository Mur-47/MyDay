package com.mur47.gunlukprogramim.data

import androidx.room.withTransaction
import com.mur47.gunlukprogramim.core.AppSettings
import com.mur47.gunlukprogramim.core.Backup
import com.mur47.gunlukprogramim.core.BackupDto
import com.mur47.gunlukprogramim.core.Category
import com.mur47.gunlukprogramim.core.Countdown
import com.mur47.gunlukprogramim.core.CountdownDto
import com.mur47.gunlukprogramim.core.DEFAULT_CATEGORIES
import com.mur47.gunlukprogramim.core.DEFAULT_DAY_END_MIN
import com.mur47.gunlukprogramim.core.DayTask
import com.mur47.gunlukprogramim.core.Move
import com.mur47.gunlukprogramim.core.MoveKind
import com.mur47.gunlukprogramim.core.MoveRequest
import com.mur47.gunlukprogramim.core.OperationDto
import com.mur47.gunlukprogramim.core.OperationLog
import com.mur47.gunlukprogramim.core.PlanResult
import com.mur47.gunlukprogramim.core.PostponePlanner
import com.mur47.gunlukprogramim.core.ProgramRules
import com.mur47.gunlukprogramim.core.RowChange
import com.mur47.gunlukprogramim.core.Status
import com.mur47.gunlukprogramim.core.TemplateTask
import com.mur47.gunlukprogramim.core.Undo
import com.mur47.gunlukprogramim.core.clockText
import com.mur47.gunlukprogramim.core.epochMinute
import com.mur47.gunlukprogramim.core.settings
import com.mur47.gunlukprogramim.core.toCategory
import com.mur47.gunlukprogramim.core.toDto
import com.mur47.gunlukprogramim.core.toMin
import com.mur47.gunlukprogramim.core.toTask
import com.mur47.gunlukprogramim.core.toTemplate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Tek veri kapısı. Görevleri değiştiren her işlemden sonra [onChanged] çağrılır;
 * alarmlar orada yeniden kurulur.
 */
class Repository(
    private val db: AppDatabase,
    private val seed: () -> String?,
    val now: () -> LocalDateTime,
    private val onChanged: suspend () -> Unit,
) {
    private val dao = db.dao()
    private val json = Json

    val tasks: Flow<List<DayTask>> =
        dao.observeTasks().distinctUntilChanged().map { list -> list.map { it.toModel() } }
    val program: Flow<List<TemplateTask>> = dao.observeProgram().map { list -> list.map { it.toModel() } }

    val categories: Flow<List<Category>> = dao.observeCategories().map { list -> list.map { it.toModel() } }
    val settings: Flow<AppSettings> = dao.observeSettings().map(::readSettings)

    private fun readSettings(rows: List<SettingEntity>): AppSettings {
        val map = rows.associate { it.key to it.value }
        val name = map[AppDao.COUNTDOWN_NAME].orEmpty()
        val date = map[AppDao.COUNTDOWN_DATE].orEmpty()
        return AppSettings(
            if (name.isEmpty() || date.isEmpty()) null else Countdown(name, LocalDate.parse(date)),
            map[AppDao.DAY_END]?.toIntOrNull() ?: DEFAULT_DAY_END_MIN,
        )
    }

    suspend fun category(key: String): Category? = dao.categories().firstOrNull { it.key == key }?.toModel()

    private fun nowMin(): Long = now().let { epochMinute(it.toLocalDate(), it.toLocalTime().toMin()) }

    suspend fun allTasks(): List<DayTask> = dao.tasks().map { it.toModel() }
    suspend fun task(id: Long): DayTask? = dao.task(id)?.toModel()

    /** İlk açılışta başlangıç programını yükler; bugüne kadarki ve önümüzdeki günleri oluşturur. */
    suspend fun ensureDays() {
        val created = db.withTransaction {
            val days = dao.days()
            val today = now().toLocalDate()
            if (days.isEmpty() && dao.program().isEmpty()) {
                val seeded = seed()?.let(Backup::decode)
                if (seeded != null) {
                    writeSetup(seeded)
                } else if (dao.categories().isEmpty()) {
                    DEFAULT_CATEGORIES.forEachIndexed { i, c -> dao.upsertCategory(c.toEntity(i)) }
                }
            }
            createDays(days.firstOrNull()?.let(LocalDate::ofEpochDay) ?: today, today.plusDays(HORIZON_DAYS), days.toSet())
        }
        if (created) onChanged()
    }

    /** İleri bir günün görevlerini oluşturur (o güne bakmak ya da ertelemek için). */
    suspend fun ensureDay(date: LocalDate) {
        val created = db.withTransaction {
            if (date < now().toLocalDate()) false else createDays(date, date, dao.days().toSet())
        }
        if (created) onChanged()
    }

    private suspend fun createDays(from: LocalDate, to: LocalDate, existing: Set<Long>): Boolean {
        val template = dao.program().map { it.toModel() }
        var created = false
        var date = from
        while (date <= to) {
            if (date.toEpochDay() !in existing) {
                dao.insertDay(DayEntity(date.toEpochDay()))
                ProgramRules.syncDay(date, template, emptyList()).insert.forEach { dao.insertTask(settle(it).toEntity()) }
                created = true
            }
            date = date.plusDays(1)
        }
        return created
    }

    /** Bitişi çoktan geçmiş bir görev yeniden "bekliyor" olunca hemen bildirim yağmasın. */
    private fun settle(t: DayTask): DayTask =
        if (t.status == Status.BEKLIYOR && t.endEpochMin <= nowMin()) t.copy(askedFor = t.endEpochMin) else t

    // --- Seçimler ---

    /** Ertelenmiş görevde önce erteleme geri alınır. Olmadıysa nedenini döndürür. */
    suspend fun setStatus(id: Long, status: Status): String? {
        require(status != Status.ERTELENDI)
        val error = db.withTransaction {
            val row = dao.task(id) ?: return@withTransaction "Görev bulunamadı."
            if (row.status == Status.ERTELENDI.name) {
                undoInside(row.operationId)?.let { return@withTransaction it }
            }
            val fresh = dao.task(id) ?: return@withTransaction "Görev bulunamadı."
            dao.updateTask(settle(fresh.toModel().copy(status = status)).toEntity(fresh.operationId))
            null
        }
        onChanged()
        return error
    }

    suspend fun markNotified(task: DayTask, reminded: Boolean) {
        db.withTransaction {
            val row = dao.task(task.id) ?: return@withTransaction
            dao.updateTask(
                if (reminded) row.copy(remindedFor = task.startEpochMin) else row.copy(askedFor = task.endEpochMin),
            )
        }
    }

    // --- Erteleme ---

    suspend fun plan(taskId: Long, requests: List<MoveRequest>): PlanResult {
        requests.forEach { ensureDay(it.date) }
        val all = allTasks()
        val task = all.firstOrNull { it.id == taskId } ?: return PlanResult.Invalid(0, "Görev bulunamadı.")
        // Kullanıcı Yapıldı/Pass seçimini Ertelendi'ye çevirebilir.
        return PostponePlanner(now(), readSettings(dao.settings()).dayEndMin) { d -> all.filter { it.date == d } }
            .plan(task.copy(status = Status.BEKLIYOR), requests)
    }

    suspend fun applyPlan(moves: List<Move>): Long {
        val opId = db.withTransaction {
            val opId = dao.insertOperation(OperationEntity(0, ""))
            val changes = mutableListOf<RowChange>()
            for (move in moves) {
                val row = dao.task(move.task.id) ?: error("Görev bulunamadı")
                val before = row.toModel()
                if (move.kind == MoveKind.ERTELENDI) {
                    val old = before.copy(
                        status = Status.ERTELENDI, movedToDate = move.newDate, movedToStart = move.newStart,
                    )
                    dao.updateTask(old.toEntity(opId))
                    changes += RowChange(before.toDto(row.operationId), old.toDto(opId))
                    val new = DayTask(
                        0, move.newDate, move.newStart, before.durationMin, before.type, before.title, carried = true,
                        remindBefore = before.remindBefore, fixed = before.fixed,
                    )
                    val newId = dao.insertTask(new.toEntity())
                    changes += RowChange(null, new.copy(id = newId).toDto())
                } else {
                    val shifted = before.copy(startMin = move.newStart, shifted = true)
                    dao.updateTask(shifted.toEntity(row.operationId))
                    changes += RowChange(before.toDto(row.operationId), shifted.toDto(row.operationId))
                }
            }
            dao.updateOperation(OperationEntity(opId, json.encodeToString(OperationLog(changes))))
            opId
        }
        onChanged()
        return opId
    }

    /** Ertelemeyi ve yol açtığı tüm kaydırmaları geri alır. Olmadıysa nedenini döndürür. */
    suspend fun undo(operationId: Long): String? {
        val error = db.withTransaction { undoInside(operationId) }
        onChanged()
        return error
    }

    suspend fun undoFor(taskId: Long): String? {
        val op = dao.task(taskId)?.operationId ?: return "Geri alınacak erteleme yok."
        return undo(op)
    }

    private suspend fun undoInside(operationId: Long?): String? {
        val op = operationId?.let { dao.operation(it) } ?: return "Bu erteleme artık geri alınamaz."
        val log = json.decodeFromString<OperationLog>(op.log)
        val rows = log.changes.mapNotNull { it.after?.id }.associateWith { dao.task(it) }
        return when (val r = Undo.plan(log) { rows[it]?.toModel() }) {
            is Undo.Result.Refused -> r.reason
            is Undo.Result.Ok -> {
                val previousOps = log.changes.mapNotNull { it.before }.associate { it.id to it.operationId }
                r.restore.forEach { dao.updateTask(settle(it).toEntity(previousOps[it.id])) }
                r.deleteIds.forEach { dao.deleteTask(it) }
                dao.deleteOperation(op.id)
                null
            }
        }
    }

    // --- Haftalık program ---

    suspend fun saveProgram(tasks: List<TemplateTask>): String? = changeProgram {
        val error = tasks.firstNotNullOfOrNull(ProgramRules::validate)
        if (error == null) tasks.forEach { dao.upsertProgram(it.copy(title = it.title.trim()).toEntity()) }
        error
    }

    suspend fun deleteProgram(id: Long) {
        changeProgram { dao.deleteProgram(id); null }
    }

    private suspend fun changeProgram(change: suspend () -> String?): String? {
        ensureDays() // geçmiş günler eski programla oluşsun
        val error = db.withTransaction {
            change() ?: run {
                val template = dao.program().map { it.toModel() }
                val today = now().toLocalDate().toEpochDay()
                dao.days().filter { it >= today }.forEach { day ->
                    val rows = dao.tasksBetween(day, day)
                    val ops = rows.associate { it.id to it.operationId }
                    val sync = ProgramRules.syncDay(LocalDate.ofEpochDay(day), template, rows.map { it.toModel() })
                    sync.insert.forEach { dao.insertTask(settle(it).toEntity()) }
                    sync.update.forEach { dao.updateTask(settle(it).toEntity(ops[it.id])) }
                    sync.delete.forEach { dao.deleteTask(it.id) }
                }
                null
            }
        }
        onChanged()
        return error
    }

    // --- Tek seferlik görevler ---

    /** Yeni ([DayTask.id] = 0) ya da elle eklenmiş, henüz bekleyen bir görevi kaydeder. */
    suspend fun saveOneOff(task: DayTask): String? {
        ProgramRules.validate(task.title, task.startMin, task.endMin)?.let { return it }
        if (task.date < now().toLocalDate()) return "Geçmiş bir gün seçilemez."
        ensureDay(task.date)
        val error = db.withTransaction {
            val clean = task.copy(title = task.title.trim())
            if (task.id == 0L) {
                dao.insertTask(settle(clean).toEntity())
                return@withTransaction null
            }
            val row = dao.task(task.id)
            if (row == null || !row.toModel().isOneOff || row.status != Status.BEKLIYOR.name) {
                return@withTransaction "Bu görev artık düzenlenemez."
            }
            dao.updateTask(settle(clean).toEntity(row.operationId))
            null
        }
        onChanged()
        return error
    }

    suspend fun deleteOneOff(id: Long) {
        db.withTransaction { if (dao.task(id)?.toModel()?.isOneOff == true) dao.deleteTask(id) }
        onChanged()
    }

    // --- Kategoriler ve ayarlar ---

    /** [Category.key] boşsa yeni kategori oluşturur. */
    suspend fun saveCategory(category: Category): String? = db.withTransaction {
        val all = dao.categories()
        val name = category.name.trim()
        val old = all.firstOrNull { it.key == category.key }
        when {
            name.isEmpty() -> "Kategori adı boş olamaz."
            all.any { !it.archived && it.key != category.key && it.name.equals(name, ignoreCase = true) } ->
                "Bu adda bir kategori zaten var."
            else -> {
                val key = category.key.ifEmpty { java.util.UUID.randomUUID().toString() }
                val position = old?.position ?: ((all.maxOfOrNull { it.position } ?: -1) + 1)
                dao.upsertCategory(category.copy(key = key, name = name).toEntity(position))
                null
            }
        }
    }

    /** Geçmişte kullanılan kategori gizlenir ki eski kayıtlar ve istatistikler bozulmasın. */
    suspend fun deleteCategory(key: String): String? = db.withTransaction {
        val row = dao.categories().firstOrNull { it.key == key } ?: return@withTransaction null
        when {
            dao.categories().count { !it.archived } <= 1 -> "En az bir kategori kalmalı."
            dao.program().any { it.type == key } -> "Bu kategori haftalık programda kullanılıyor. Önce o görevlerin kategorisini değiştir."
            dao.categoryUses(key) > 0 -> { dao.upsertCategory(row.copy(archived = true)); null }
            else -> { dao.deleteCategory(key); null }
        }
    }

    suspend fun setCountdown(countdown: Countdown?) = db.withTransaction {
        dao.putSetting(SettingEntity(AppDao.COUNTDOWN_NAME, countdown?.name?.trim().orEmpty()))
        dao.putSetting(SettingEntity(AppDao.COUNTDOWN_DATE, countdown?.date?.toString().orEmpty()))
    }

    suspend fun setDayEnd(min: Int) = dao.putSetting(SettingEntity(AppDao.DAY_END, min.toString()))

    /** Yedekteki kategorileri, ayarları ve haftalık programı yazar. */
    private suspend fun writeSetup(backup: BackupDto) {
        backup.kategoriler.forEachIndexed { i, c -> dao.upsertCategory(c.toCategory().toEntity(i)) }
        val settings = backup.settings()
        setCountdown(settings.countdown)
        setDayEnd(settings.dayEndMin)
        backup.program.forEach { dao.upsertProgram(it.toTemplate().toEntity()) }
    }

    // --- Yedek ---

    suspend fun exportJson(): String = db.withTransaction {
        val settings = readSettings(dao.settings())
        Backup.encode(
            BackupDto(
                kategoriler = dao.categories().map { it.toModel().toDto() },
                sayac = settings.countdown?.let { CountdownDto(it.name, it.date.toString()) },
                gunSonu = clockText(settings.dayEndMin),
                program = dao.program().map { it.toModel().toDto() },
                gunler = dao.days().map { LocalDate.ofEpochDay(it).toString() },
                gorevler = dao.tasks().map { it.toModel().toDto(it.operationId) },
                islemler = dao.operations().map { OperationDto(it.id, json.decodeFromString(it.log)) },
            ),
        )
    }

    /** Mevcut verinin yerine yedeği koyar. Dosya hatalıysa hiçbir şey değişmez. */
    suspend fun importJson(text: String) {
        val backup = Backup.decode(text)
        db.withTransaction {
            dao.clearProgram(); dao.clearTasks(); dao.clearDays(); dao.clearOperations()
            dao.clearCategories(); dao.clearSettings()
            writeSetup(backup)
            backup.gunler.forEach { dao.insertDay(DayEntity(LocalDate.parse(it).toEpochDay())) }
            backup.gorevler.forEach { dao.insertTask(it.toTask().toEntity(it.operationId)) }
            backup.islemler.forEach { dao.insertOperation(OperationEntity(it.id, json.encodeToString(it.log))) }
        }
        ensureDays()
        onChanged()
    }

    companion object {
        /** Önceden oluşturulup alarmı kurulan gün sayısı. */
        const val HORIZON_DAYS = 14L
    }
}

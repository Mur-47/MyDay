package com.mur47.gunlukprogramim.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import com.mur47.gunlukprogramim.core.DayTask
import com.mur47.gunlukprogramim.core.Status
import com.mur47.gunlukprogramim.core.TaskType
import com.mur47.gunlukprogramim.core.TemplateTask
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Entity(tableName = "program")
data class ProgramEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val dayOfWeek: Int,
    val type: String,
    val title: String,
    val startMin: Int,
    val endMin: Int,
) {
    fun toModel() = TemplateTask(id, dayOfWeek, TaskType.valueOf(type), title, startMin, endMin)
}

fun TemplateTask.toEntity() = ProgramEntity(id, dayOfWeek, type.name, title, startMin, endMin)

@Entity(tableName = "gorevler", indices = [Index("epochDay")])
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val epochDay: Long,
    val startMin: Int,
    val durationMin: Int,
    val type: String,
    val title: String,
    val status: String,
    val templateId: Long?,
    val carried: Boolean,
    val shifted: Boolean,
    val movedToDay: Long?,
    val movedToStart: Int?,
    val operationId: Long?,
    val remindedFor: Long?,
    val askedFor: Long?,
) {
    fun toModel() = DayTask(
        id, LocalDate.ofEpochDay(epochDay), startMin, durationMin, TaskType.valueOf(type), title,
        Status.valueOf(status), templateId, carried, shifted, movedToDay?.let(LocalDate::ofEpochDay),
        movedToStart, remindedFor, askedFor,
    )
}

fun DayTask.toEntity(operationId: Long? = null) = TaskEntity(
    id, date.toEpochDay(), startMin, durationMin, type.name, title, status.name, templateId, carried,
    shifted, movedToDate?.toEpochDay(), movedToStart, operationId, remindedFor, askedFor,
)

/** Görevleri oluşturulmuş günler. Program sonradan değişse de geçmiş günler bozulmaz. */
@Entity(tableName = "gunler")
data class DayEntity(@PrimaryKey val epochDay: Long)

/** Geri alınabilir ertelemeler (OperationLog, JSON). */
@Entity(tableName = "islemler")
data class OperationEntity(@PrimaryKey(autoGenerate = true) val id: Long, val log: String)

@Dao
interface AppDao {
    @Query("SELECT * FROM program ORDER BY dayOfWeek, startMin") fun observeProgram(): Flow<List<ProgramEntity>>
    @Query("SELECT * FROM program ORDER BY dayOfWeek, startMin") suspend fun program(): List<ProgramEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertProgram(p: ProgramEntity)
    @Query("DELETE FROM program WHERE id = :id") suspend fun deleteProgram(id: Long)

    @Query("SELECT * FROM gorevler ORDER BY epochDay, startMin, id") fun observeTasks(): Flow<List<TaskEntity>>
    @Query("SELECT * FROM gorevler ORDER BY epochDay, startMin, id") suspend fun tasks(): List<TaskEntity>
    @Query("SELECT * FROM gorevler WHERE epochDay BETWEEN :from AND :to") suspend fun tasksBetween(from: Long, to: Long): List<TaskEntity>
    @Query("SELECT * FROM gorevler WHERE id = :id") suspend fun task(id: Long): TaskEntity?
    @Insert suspend fun insertTask(t: TaskEntity): Long
    @Update suspend fun updateTask(t: TaskEntity)
    @Query("DELETE FROM gorevler WHERE id = :id") suspend fun deleteTask(id: Long)

    @Query("SELECT epochDay FROM gunler ORDER BY epochDay") suspend fun days(): List<Long>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertDay(d: DayEntity)

    @Query("SELECT * FROM islemler WHERE id = :id") suspend fun operation(id: Long): OperationEntity?
    @Query("SELECT * FROM islemler") suspend fun operations(): List<OperationEntity>
    @Insert suspend fun insertOperation(o: OperationEntity): Long
    @Update suspend fun updateOperation(o: OperationEntity)
    @Query("DELETE FROM islemler WHERE id = :id") suspend fun deleteOperation(id: Long)

    @Query("DELETE FROM program") suspend fun clearProgram()
    @Query("DELETE FROM gorevler") suspend fun clearTasks()
    @Query("DELETE FROM gunler") suspend fun clearDays()
    @Query("DELETE FROM islemler") suspend fun clearOperations()
}

@Database(
    entities = [ProgramEntity::class, TaskEntity::class, DayEntity::class, OperationEntity::class],
    version = 1,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao
}

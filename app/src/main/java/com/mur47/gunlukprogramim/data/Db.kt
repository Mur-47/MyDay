package com.mur47.gunlukprogramim.data

import androidx.room.ColumnInfo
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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.mur47.gunlukprogramim.core.Category
import com.mur47.gunlukprogramim.core.DayTask
import com.mur47.gunlukprogramim.core.LEGACY_CATEGORIES
import com.mur47.gunlukprogramim.core.LEGACY_COUNTDOWN
import com.mur47.gunlukprogramim.core.Status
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
    @ColumnInfo(defaultValue = "5") val remindBefore: Int,
    @ColumnInfo(defaultValue = "0") val fixed: Boolean,
) {
    fun toModel() = TemplateTask(id, dayOfWeek, type, title, startMin, endMin, remindBefore, fixed)
}

fun TemplateTask.toEntity() = ProgramEntity(id, dayOfWeek, type, title, startMin, endMin, remindBefore, fixed)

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
    @ColumnInfo(defaultValue = "5") val remindBefore: Int,
    @ColumnInfo(defaultValue = "0") val fixed: Boolean,
) {
    fun toModel() = DayTask(
        id, LocalDate.ofEpochDay(epochDay), startMin, durationMin, type, title,
        Status.valueOf(status), templateId, carried, shifted, movedToDay?.let(LocalDate::ofEpochDay),
        movedToStart, remindedFor, askedFor, remindBefore, fixed,
    )
}

fun DayTask.toEntity(operationId: Long? = null) = TaskEntity(
    id, date.toEpochDay(), startMin, durationMin, type, title, status.name, templateId, carried,
    shifted, movedToDate?.toEpochDay(), movedToStart, operationId, remindedFor, askedFor,
    remindBefore, fixed,
)

/** Görevleri oluşturulmuş günler. Program sonradan değişse de geçmiş günler bozulmaz. */
@Entity(tableName = "gunler")
data class DayEntity(@PrimaryKey val epochDay: Long)

/** Geri alınabilir ertelemeler (OperationLog, JSON). */
@Entity(tableName = "islemler")
data class OperationEntity(@PrimaryKey(autoGenerate = true) val id: Long, val log: String)

@Entity(tableName = "kategoriler")
data class CategoryEntity(
    @PrimaryKey val key: String, val name: String, val color: Long, val archived: Boolean, val position: Int,
) {
    fun toModel() = Category(key, name, color, archived)
}

fun Category.toEntity(position: Int) = CategoryEntity(key, name, color, archived, position)

@Entity(tableName = "ayarlar")
data class SettingEntity(@PrimaryKey val key: String, val value: String)

/** 1.x: sabit türler kategoriye, sabit sayaç ayara dönüşür. Görevler olduğu gibi kalır. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        for (table in listOf("program", "gorevler")) {
            db.execSQL("ALTER TABLE $table ADD COLUMN remindBefore INTEGER NOT NULL DEFAULT 5")
            db.execSQL("ALTER TABLE $table ADD COLUMN fixed INTEGER NOT NULL DEFAULT 0")
        }
        db.execSQL("CREATE TABLE IF NOT EXISTS `kategoriler` (`key` TEXT NOT NULL, `name` TEXT NOT NULL, `color` INTEGER NOT NULL, `archived` INTEGER NOT NULL, `position` INTEGER NOT NULL, PRIMARY KEY(`key`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `ayarlar` (`key` TEXT NOT NULL, `value` TEXT NOT NULL, PRIMARY KEY(`key`))")
        LEGACY_CATEGORIES.forEachIndexed { i, c ->
            db.execSQL("INSERT INTO kategoriler VALUES (?, ?, ?, 0, ?)", arrayOf<Any>(c.key, c.name, c.color, i))
        }
        db.execSQL("INSERT INTO ayarlar VALUES (?, ?)", arrayOf<Any>(AppDao.COUNTDOWN_NAME, LEGACY_COUNTDOWN.name))
        db.execSQL("INSERT INTO ayarlar VALUES (?, ?)", arrayOf<Any>(AppDao.COUNTDOWN_DATE, LEGACY_COUNTDOWN.date.toString()))
    }
}

@Dao
interface AppDao {
    @Query("SELECT * FROM kategoriler ORDER BY position") fun observeCategories(): Flow<List<CategoryEntity>>
    @Query("SELECT * FROM kategoriler ORDER BY position") suspend fun categories(): List<CategoryEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertCategory(c: CategoryEntity)
    @Query("DELETE FROM kategoriler WHERE `key` = :key") suspend fun deleteCategory(key: String)
    @Query("SELECT (SELECT COUNT(*) FROM program WHERE type = :key) + (SELECT COUNT(*) FROM gorevler WHERE type = :key)")
    suspend fun categoryUses(key: String): Int

    @Query("SELECT * FROM ayarlar") fun observeSettings(): Flow<List<SettingEntity>>
    @Query("SELECT * FROM ayarlar") suspend fun settings(): List<SettingEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putSetting(s: SettingEntity)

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

    @Query("DELETE FROM kategoriler") suspend fun clearCategories()
    @Query("DELETE FROM ayarlar") suspend fun clearSettings()
    @Query("DELETE FROM program") suspend fun clearProgram()
    @Query("DELETE FROM gorevler") suspend fun clearTasks()
    @Query("DELETE FROM gunler") suspend fun clearDays()
    @Query("DELETE FROM islemler") suspend fun clearOperations()

    companion object {
        const val COUNTDOWN_NAME = "sayacAd"
        const val COUNTDOWN_DATE = "sayacTarih"
        const val DAY_END = "gunSonu"
    }
}

@Database(
    entities = [ProgramEntity::class, TaskEntity::class, DayEntity::class, OperationEntity::class,
        CategoryEntity::class, SettingEntity::class],
    version = 2,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao
}

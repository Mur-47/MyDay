package com.mur47.gunlukprogramim

import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.mur47.gunlukprogramim.core.LEGACY_CATEGORIES
import com.mur47.gunlukprogramim.core.LEGACY_COUNTDOWN
import com.mur47.gunlukprogramim.core.Status
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    /** 1.x veritabanı, dışa aktarılmış gerçek şemasından kurulur; Room geçişten sonra şemayı kendisi doğrular. */
    @Test fun `1 x verisi guncellemede korunur`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<App>()
        app.clock = { at(DAY, 8) }
        val schema = JSONObject(File("schemas/com.mur47.gunlukprogramim.data.AppDatabase/1.json").readText()).getJSONObject("database")
        val file = app.getDatabasePath("program.db").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val e = entities.getJSONObject(i)
                fun run(sql: String) = db.execSQL(sql.replace("\${TABLE_NAME}", e.getString("tableName")))
                run(e.getString("createSql"))
                e.optJSONArray("indices")?.let { for (j in 0 until it.length()) run(it.getJSONObject(j).getString("createSql")) }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL("INSERT INTO program VALUES (7, 1, 'PROJE', 'Eski görev', 600, 660)")
            db.execSQL("INSERT INTO gunler VALUES (${DAY.toEpochDay()})")
            db.execSQL("INSERT INTO gorevler VALUES (3, ${DAY.toEpochDay()}, 600, 60, 'PROJE', 'Eski görev', 'YAPILDI', 7, 0, 0, NULL, NULL, NULL, NULL, NULL)")
            db.version = 1
        }
        app.repository.ensureDays()
        val task = app.repository.task(3)!!
        assertEquals(Status.YAPILDI to "PROJE", task.status to task.type)
        assertEquals(LEGACY_CATEGORIES, app.repository.categories.first())
        assertEquals(LEGACY_COUNTDOWN, app.repository.settings.first().countdown)
        assertEquals("Eski görev", app.repository.program.first().single().title)
    }
}

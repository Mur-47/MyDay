package com.mur47.gunlukprogramim

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.mur47.gunlukprogramim.core.Backup
import com.mur47.gunlukprogramim.core.DayTask
import com.mur47.gunlukprogramim.core.MoveRequest
import com.mur47.gunlukprogramim.core.PlanResult
import com.mur47.gunlukprogramim.core.Status
import com.mur47.gunlukprogramim.core.TemplateTask
import kotlinx.coroutines.runBlocking
import com.mur47.gunlukprogramim.core.UpdateInfo
import com.mur47.gunlukprogramim.update.UpdateState
import com.mur47.gunlukprogramim.update.Updater
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager
import java.io.File

/** Uygulamayı açıp gezer; görüntüler build/ekranlar altına yazılır. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h852dp-xhdpi")
class ScreenshotTest {
    @get:Rule val rule = createEmptyComposeRule()
    private lateinit var app: App

    @Before fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.clock = { at(DAY, 9, 40) }
        app.seed = { DEMO_PROGRAM }
        app.newUpdater = { Updater(app, "http://127.0.0.1:1/") } // testler internete çıkmaz
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.READ_CALENDAR)
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun shot(name: String) {
        rule.waitForIdle()
        captureScreenRoboImage(
            "build/ekranlar/$name.png", roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    private fun waitText(text: String) = rule.waitUntil(10_000) {
        rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun launch(block: () -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { _ -> waitText("Proje çalışması"); block() }
    }

    @Test fun `bugun, erteleme ve geri alma`() = launch {
        shot("1-bugun")
        rule.onAllNodesWithText("Ertelendi")[0].performClick()
        waitText("Onaylarsan değişecekler")
        rule.onNodeWithText("+30 dk").performClick()
        rule.waitUntil(10_000) { runCatching { rule.onNodeWithText("Onayla").assertIsEnabled() }.isSuccess }
        shot("2-ertele")
        rule.onNodeWithText("Onayla").performClick()
        waitText("Ertelenip geldi")
        shot("3-ertelendi")
        rule.onAllNodesWithText("Geri al")[0].performScrollTo().performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Ertelenip geldi").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun `yapildi secimi`() = launch {
        rule.onAllNodesWithText("Yapıldı")[0].performClick()
        waitText("1/2 görev yapıldı")
        shot("4-yapildi")
        rule.onNodeWithText("Geri al").performClick()
        waitText("0/2 görev yapıldı")
        rule.onNodeWithContentDescription("Sonraki gün").performClick()
        waitText("Yarın")
    }

    @Test fun `23 00 asimi yeni saat sorar`() {
        app.clock = { at(DAY, 20) }
        launch {
            runBlocking {
                val (first, second) = Backup.decode(app.repository.exportJson()).program
                app.repository.saveProgram(
                    listOf(TemplateTask(second.id, 1, "EV", second.ad, 1305, 1365), TemplateTask(first.id, 1, "IS", first.ad, 1200, 1270)),
                )
            }
            waitText("20:00")
            rule.onAllNodesWithText("Ertelendi")[0].performClick()
            waitText("Bu görev gün sonunu (23:00) aşıyor")
            rule.onNodeWithText("Onayla").assertIsNotEnabled()
            shot("5-23-asimi")
            rule.onAllNodesWithText("Yarın aynı saat")[1].performScrollTo().performClick()
            rule.waitUntil(10_000) { runCatching { rule.onNodeWithText("Onayla").assertIsEnabled() }.isSuccess }
        }
    }

    @Test fun `program ve ayarlar`() = launch {
        rule.onNodeWithText("Program").performClick()
        waitText("Pazartesi")
        shot("6-program")
        rule.onAllNodesWithText("Proje çalışması")[0].performClick()
        waitText("Görevi düzenle")
        shot("7-duzenle")
        rule.onNodeWithText("Başlangıç", substring = true).performScrollTo().performClick()
        waitText("Başlangıç saati")
        shot("8-saat")
        rule.onNodeWithText("Tamam").performClick()
        rule.onNodeWithContentDescription("Kapat").performClick()
        rule.onNodeWithContentDescription("Ayarlar").performClick()
        shot("9-ayarlar")
    }

    @Test fun performans() {
        // 11 aylık uydurma geçmiş
        runBlocking {
            app.clock = { at(DAY.minusDays(330), 8) }
            app.repository.ensureDays()
            app.clock = { at(DAY, 9, 40) }
            app.repository.ensureDays()
            val random = java.util.Random(3)
            // Alarm eşitlemesi her seçimde çalışmasın diye yedek üzerinden doldurulur.
            val backup = Backup.decode(app.repository.exportJson())
            app.repository.importJson(
                Backup.encode(
                    backup.copy(gorevler = backup.gorevler.map {
                        val r = random.nextInt(100)
                        if (it.date >= DAY.toString()) it
                        else it.copy(status = (if (r < 80) Status.YAPILDI else if (r < 90) Status.BEKLIYOR else Status.PASS).name)
                    }),
                ),
            )
            val t = app.repository.allTasks().first { it.date == DAY.minusDays(2) }
            app.repository.setStatus(t.id, Status.BEKLIYOR)
            val plan = app.repository.plan(t.id, listOf(MoveRequest(t.id, DAY, 800))) as PlanResult.Ready
            app.repository.applyPlan(plan.moves)
        }
        launch {
            rule.onNodeWithText("Performans").performClick()
            waitText("Son 12 ay")
            shot("10-performans")
            rule.onNodeWithContentDescription("27 Şubat Cumartesi", substring = true).performClick()
            waitText("Yeni saati")
            shot("11-gun-ayrintisi")
        }
    }

    @Test fun `erteleme tarih secici`() = launch {
        rule.onAllNodesWithText("Ertelendi")[0].performClick()
        waitText("Onaylarsan değişecekler")
        rule.onAllNodesWithText("Bugün").let { it[it.fetchSemanticsNodes().lastIndex] }.performClick()
        waitText("Tamam")
        shot("12-tarih")
    }

    @Test fun `yogun gun, yeni gorev ve kategoriler`() = launch {
        runBlocking {
            app.repository.saveProgram((1..5).map { TemplateTask(0, it, "IS", "Mesai", 780, 1080, fixed = true) })
            app.repository.saveOneOff(DayTask(0, DAY, 1110, 0, "EV", "Faturayı öde"))
        }
        waitText("Sabit saat")
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Görev veya hatırlatıcı ekle"))
        shot("14-yogun-gun")
        rule.onNodeWithText("Görev veya hatırlatıcı ekle").performClick()
        waitText("Bir kez")
        shot("15-yeni-gorev")
        rule.onNodeWithText("Görev adı").performTextInput("Pazara git")
        rule.onNode(hasText("Hatırlatıcı") and hasClickAction()).performClick()
        rule.onNodeWithText("Kaydet").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Kaydet").fetchSemanticsNodes().isEmpty() }
        waitText("Pazara git")
        rule.onNodeWithContentDescription("Ayarlar").performClick()
        rule.onNodeWithText("Kategorileri düzenle").performClick()
        waitText("Kategori ekle")
        shot("16-kategoriler")
    }

    @Test fun `guncelle dugmesi yalnizca yeni surumde gorunur`() = launch {
        rule.onNodeWithText("Güncelle").assertDoesNotExist()
        app.updater.state.value = UpdateState.Available(UpdateInfo(99, "3.0", "MyDay-3.0.apk", "", listOf("Örnek yenilik")))
        waitText("MyDay 3.0 hazır")
        shot("18-guncelleme")
    }

    @Test fun `ilk acilis bos program`() {
        app.seed = { null }
        ActivityScenario.launch(MainActivity::class.java).use { _ ->
            waitText("Haftalık programı kur")
            shot("17-ilk-acilis")
        }
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.3f)
    fun `kucuk ekran buyuk yazi`() = launch { shot("13-kucuk-ekran") }

    @Test fun `uygulama simgesi ve adi`() {
        assertEquals("MyDay", app.packageManager.getApplicationLabel(app.applicationInfo).toString())
        val bitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        app.getDrawable(R.mipmap.ic_launcher)!!.apply { setBounds(0, 0, 512, 512) }.draw(Canvas(bitmap))
        File("build/ekranlar").mkdirs()
        File("build/ekranlar/simge.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

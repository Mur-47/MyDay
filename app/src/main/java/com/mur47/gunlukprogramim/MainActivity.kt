package com.mur47.gunlukprogramim

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mur47.gunlukprogramim.ui.AppRoot
import com.mur47.gunlukprogramim.ui.AppTheme
import com.mur47.gunlukprogramim.ui.AppViewModel
import com.mur47.gunlukprogramim.ui.PermissionActions

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels {
        viewModelFactory { initializer { AppViewModel(application) } }
    }

    private val notificationRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Kalıcı reddedildiyse sistem pencere göstermez; ayar ekranı açılır.
        if (!granted && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) openNotificationSettings()
        vm.onResume()
    }
    private val calendarRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted && !shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR)) openAppSettings()
        vm.onResume()
    }

    /** Bilinmeyen kaynak izni ekranından dönünce, izin verildiyse güncelleme kaldığı yerden sürer. */
    private val installPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (packageManager.canRequestPackageInstalls()) vm.installUpdate()
    }

    private fun update() {
        if (packageManager.canRequestPackageInstalls()) return vm.installUpdate()
        try {
            installPermission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
        } catch (e: android.content.ActivityNotFoundException) {
            (application as App).updater.failed("Telefonun ayarlarından MyDay'e uygulama yükleme izni ver, sonra yeniden dene.")
        }
    }

    /** Telefonun dili ne olursa olsun tarih ve saat seçiciler dahil her şey Türkçe. */
    override fun attachBaseContext(newBase: Context) {
        val config = Configuration(newBase.resources.configuration).apply { setLocale(App.TURKISH) }
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { vm.tasks.value == null }
        val dark = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(dark, dark)
        if (savedInstanceState == null) handle(intent)
        val actions = PermissionActions(
            ::requestNotifications, ::requestExactAlarms,
            { calendarRequest.launch(Manifest.permission.READ_CALENDAR) }, ::update,
        )
        setContent { AppTheme { AppRoot(vm, actions) } }
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        val task = intent.getLongExtra(EXTRA_TASK, -1)
        // Son uygulamalardan açılınca eski bildirim isteği yeniden işlenmesin.
        if (task < 0 || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        if (intent.getBooleanExtra(EXTRA_POSTPONE, false)) vm.openPostpone(task) else vm.openTask(task)
    }

    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) notificationRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
        else openNotificationSettings()
    }

    @SuppressLint("InlinedApi")
    private fun requestExactAlarms() {
        if (Build.VERSION.SDK_INT >= 31) {
            open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
        }
    }

    private fun openNotificationSettings() =
        open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))

    private fun openAppSettings() =
        open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: android.content.ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    companion object {
        const val EXTRA_TASK = "gorev_id"
        const val EXTRA_POSTPONE = "ertele"
    }
}

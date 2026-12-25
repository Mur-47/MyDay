package com.mur47.gunlukprogramim.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import com.mur47.gunlukprogramim.App
import com.mur47.gunlukprogramim.BuildConfig
import com.mur47.gunlukprogramim.core.UpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

sealed interface UpdateState {
    data object None : UpdateState
    data class Available(val info: UpdateInfo, val error: String? = null) : UpdateState
    data class Downloading(val info: UpdateInfo, val percent: Int) : UpdateState
    data class Installing(val info: UpdateInfo) : UpdateState
}

/**
 * Uygulamanın internete çıktığı tek yer. Yalnızca sürüm bilgisini ve APK'yı indirir, hiçbir veri göndermez.
 * APK, sürüm bilgisindeki özetle doğrulanır; Android ayrıca imzanın aynı olduğunu denetler.
 */
class Updater(
    private val context: Context,
    private val baseUrl: String = BuildConfig.UPDATE_URL,
    private val installed: Int = BuildConfig.VERSION_CODE,
    private val install: suspend (File) -> Unit = { installWithSystem(context, it) },
) {
    val state = MutableStateFlow<UpdateState>(UpdateState.None)
    private val prefs = context.getSharedPreferences("guncelleme", Context.MODE_PRIVATE)
    private val lock = Mutex()

    /** Yeni sürüm varsa true, yoksa false; bağlanılamadıysa null. [force] değilse en çok 6 saatte bir bakar. */
    suspend fun check(force: Boolean = false): Boolean? {
        val busy = state.value
        if (busy is UpdateState.Downloading || busy is UpdateState.Installing) return true
        if (!lock.tryLock()) return null
        try {
            val now = System.currentTimeMillis()
            val cached = prefs.getString(INFO, null)
            val text = if (!force && now - prefs.getLong(CHECKED, 0) in 0 until CHECK_EVERY_MS) cached else {
                try {
                    withContext(Dispatchers.IO) { open("surum.json").inputStream.bufferedReader().use { it.readText() } }
                        .also { prefs.edit().putLong(CHECKED, now).putString(INFO, it).apply() }
                } catch (e: IOException) {
                    if (force) return null
                    cached
                }
            }
            val info = text?.let(UpdateInfo::parse)?.takeIf { it.isNewerThan(installed) }
            state.value = info?.let { UpdateState.Available(it) } ?: UpdateState.None
            return info != null
        } finally {
            lock.unlock()
        }
    }

    suspend fun downloadAndInstall() {
        val info = (state.value as? UpdateState.Available)?.info ?: return
        state.value = UpdateState.Downloading(info, 0)
        try {
            val apk = withContext(Dispatchers.IO) { download(info) }
            state.value = UpdateState.Installing(info)
            install(apk)
        } catch (e: IOException) {
            failed(e.message?.takeIf { e is UpdateException } ?: "İndirilemedi. İnternet bağlantını kontrol edip yeniden dene.")
        } catch (e: SecurityException) {
            failed("Telefon kuruluma izin vermedi.")
        }
    }

    fun failed(message: String?) {
        val info = when (val s = state.value) {
            is UpdateState.Available -> s.info
            is UpdateState.Downloading -> s.info
            is UpdateState.Installing -> s.info
            UpdateState.None -> return
        }
        state.value = UpdateState.Available(info, message)
    }

    private fun open(file: String): HttpURLConnection {
        val connection = URL(baseUrl + file).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 20_000
        connection.useCaches = false
        if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
        return connection
    }

    private fun download(info: UpdateInfo): File {
        val target = File(context.cacheDir, "guncelleme.apk")
        val digest = MessageDigest.getInstance("SHA-256")
        val connection = open(info.dosya)
        val total = connection.contentLength
        connection.inputStream.use { input ->
            target.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var done = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    output.write(buffer, 0, n)
                    digest.update(buffer, 0, n)
                    done += n
                    if (done > MAX_BYTES) throw UpdateException("İndirilen dosya beklenenden büyük, kurulmadı.")
                    if (total > 0) state.value = UpdateState.Downloading(info, (done * 100 / total).toInt())
                }
            }
        }
        if (digest.digest().joinToString("") { "%02x".format(it) } != info.sha256) {
            target.delete()
            throw UpdateException("İndirilen dosya doğrulanamadı, kurulmadı. Biraz sonra yeniden dene.")
        }
        return target
    }

    private class UpdateException(message: String) : IOException(message)

    companion object {
        private const val INFO = "bilgi"
        private const val CHECKED = "bakildi"
        private const val CHECK_EVERY_MS = 6 * 60 * 60 * 1000L
        private const val MAX_BYTES = 100L * 1024 * 1024

        private suspend fun installWithSystem(context: Context, apk: File) = withContext(Dispatchers.IO) {
            val installer = context.packageManager.packageInstaller
            installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setAppPackageName(context.packageName)
            // Android 12+: uygulama kendini güncellerken sistem ayrıca onay sormayabilir.
            if (Build.VERSION.SDK_INT >= 31) {
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val id = installer.createSession(params)
            installer.openSession(id).use { session ->
                session.openWrite("myday", 0, apk.length()).use { out ->
                    apk.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                val result = PendingIntent.getBroadcast(context, id, Intent(context, InstallReceiver::class.java), flags)
                session.commit(result.intentSender)
            }
            apk.delete()
            Unit
        }
    }
}

/** Sistemin kurulum yanıtı: onay ekranını açar ya da hatayı gösterir. Başarıda uygulama zaten yeniden başlar. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val updater = (context.applicationContext as App).updater
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return updater.failed("Kurulum açılamadı.")
                context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_FAILURE_ABORTED -> updater.failed(null) // kullanıcı vazgeçti
            PackageInstaller.STATUS_FAILURE_STORAGE -> updater.failed("Telefonda yeterli boş yer yok.")
            PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                updater.failed("Bu sürüm telefonundakinin üstüne kurulamıyor.")
            PackageInstaller.STATUS_FAILURE_BLOCKED -> updater.failed("Telefonun güvenlik ayarı kurulumu engelledi.")
            else -> updater.failed("Kurulum tamamlanamadı. Yeniden dene.")
        }
    }
}

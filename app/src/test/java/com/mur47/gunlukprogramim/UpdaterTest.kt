package com.mur47.gunlukprogramim

import androidx.test.core.app.ApplicationProvider
import com.mur47.gunlukprogramim.update.UpdateState
import com.mur47.gunlukprogramim.update.Updater
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.security.MessageDigest
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
class UpdaterTest {
    private lateinit var server: ServerSocket
    private val apk = ByteArray(300_000) { (it % 251).toByte() }
    private val hash = MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) }
    private var info = ""
    @Volatile private var requests = 0
    private var installed: ByteArray? = null

    @Before fun start() {
        server = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            try {
                while (true) server.accept().use { socket ->
                    val reader = socket.getInputStream().bufferedReader()
                    val path = reader.readLine().orEmpty().split(' ').getOrNull(1)
                    while (!reader.readLine().isNullOrEmpty()) Unit
                    requests++
                    val body = if (path == "/surum.json") info.toByteArray() else apk
                    socket.getOutputStream().apply {
                        write("HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        write(body)
                        flush()
                    }
                }
            } catch (_: IOException) {
                // sunucu kapandı
            }
        }
    }

    @After fun stop() = server.close()

    private fun json(code: Int, sha: String = hash, file: String = "MyDay-9.apk") =
        """{"surumKodu":$code,"surum":"9","dosya":"$file","sha256":"$sha"}"""

    private fun updater() = Updater(
        ApplicationProvider.getApplicationContext(), "http://127.0.0.1:${server.localPort}/", installed = 5,
    ) { f: File -> installed = f.readBytes() }

    @Test fun `yeni surum bulunur, indirilir, dogrulanir ve kurulur`() = runBlocking {
        info = json(6)
        val u = updater()
        assertEquals(true, u.check())
        u.downloadAndInstall()
        assertArrayEquals(apk, installed)
        assertTrue(u.state.value is UpdateState.Installing)
    }

    @Test fun `ayni ya da eski surumde dugme cikmaz`() = runBlocking {
        info = json(5)
        val u = updater()
        assertEquals(false, u.check())
        assertEquals(UpdateState.None, u.state.value)
    }

    @Test fun `ozeti tutmayan dosya kurulmaz`() = runBlocking {
        info = json(6, sha = "0".repeat(64))
        val u = updater()
        u.check(); u.downloadAndInstall()
        assertNull(installed)
        assertNotNull((u.state.value as UpdateState.Available).error)
    }

    @Test fun `baska adrese yonlendiren bilgi yok sayilir`() = runBlocking {
        info = json(6, file = "../../kotu.apk")
        assertEquals(false, updater().check())
    }

    @Test fun `6 saatte bir bakilir, internetsiz calisir, elle denetlenir`() = runBlocking {
        info = json(6)
        updater().check()
        assertEquals(true, updater().check())
        assertEquals(1, requests)
        assertEquals(true, updater().check(force = true))
        assertEquals(2, requests)
        server.close()
        assertNull(updater().check(force = true))
        assertFalse(updater().state.value is UpdateState.Downloading)
    }
}

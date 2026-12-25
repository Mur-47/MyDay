package com.mur47.gunlukprogramim.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Depodaki indir/surum.json. */
@Serializable
data class UpdateInfo(
    val surumKodu: Int,
    val surum: String,
    /** Aynı klasördeki APK'nın adı. */
    val dosya: String,
    val sha256: String,
    val yenilikler: List<String> = emptyList(),
) {
    fun isNewerThan(installed: Int) = surumKodu > installed

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private val FILE = Regex("""MyDay-[0-9]+(\.[0-9]+)*\.apk""")
        private val HASH = Regex("[0-9a-f]{64}")

        /** Beklenen biçimde değilse null. Dosya adı yalnızca bilinen kalıpta olabilir, başka adrese gidemez. */
        fun parse(text: String): UpdateInfo? = try {
            json.decodeFromString<UpdateInfo>(text).takeIf { FILE.matches(it.dosya) && HASH.matches(it.sha256) }
        } catch (e: IllegalArgumentException) {
            null
        }
    }
}

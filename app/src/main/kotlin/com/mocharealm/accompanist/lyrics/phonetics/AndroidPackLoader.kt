package com.mocharealm.accompanist.lyrics.phonetics

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Looper
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

data class PhoneticPackInfo(
    val packName: String,
    val title: String,
    val subtitle: String,
    val approxBytes: Long,
)

/**
 * Loads phonetic packs from persistent app storage, downloading them on-demand
 * from GitHub when first needed so the base APK stays lightweight.
 */
class AndroidPackLoader(context: Context) : PackLoader {
    private val appContext = context.applicationContext
    private val assets = appContext.assets
    private val storageDir = storageDirectory(appContext)

    override fun load(packName: String): ByteSource {
        require(packName.matches(Regex("[a-zA-Z-]+\\.lpd")))
        val file = File(storageDir, packName)

        if (!file.isFile || file.length() == 0L) {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                Thread({
                    runCatching { ensureCached(packName, file, bypassWifiCheck = false) }
                }, "phonetic-pack-$packName").apply {
                    isDaemon = true
                    start()
                }
                throw IOException("Downloading phonetic pack in background: $packName")
            }
            ensureCached(packName, file, bypassWifiCheck = false)
        }

        val mapping = FileInputStream(file).use { stream ->
            stream.channel.map(FileChannel.MapMode.READ_ONLY, 0, file.length()).asReadOnlyBuffer()
        }
        return object : ByteSource {
            private val data: ByteBuffer = mapping
            override val size: Int get() = data.limit()
            override fun byteAt(offset: Int): Int = data.get(offset).toInt() and 255
        }
    }

    private fun ensureCached(packName: String, file: File, bypassWifiCheck: Boolean) {
        synchronized(file.absolutePath.intern()) {
            if (file.isFile && file.length() > 0L) return
            val temp = File(storageDir, "$packName.${Thread.currentThread().id}.tmp")
            var connection: HttpURLConnection? = null
            try {
                val bundled = runCatching { assets.open(packName) }.getOrNull()
                if (bundled != null) {
                    bundled.use { input ->
                        FileOutputStream(temp).use { output -> input.copyTo(output) }
                    }
                } else {
                    if (!bypassWifiCheck && isWifiOnly(appContext) && !isOnUnmeteredWifi(appContext)) {
                        throw IOException("Skipped phonetic pack download on mobile data (Wi-Fi only enabled): $packName")
                    }
                    val url = URL("https://raw.githubusercontent.com/JAY01-CYBER/M3-Play/New/phonetic-packs/$packName")
                    connection = (url.openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = true
                        connectTimeout = 15_000
                        readTimeout = 30_000
                        setRequestProperty("User-Agent", "M3-Play-Android")
                    }
                    val code = connection.responseCode
                    if (code !in 200..299) {
                        throw IOException("HTTP $code downloading phonetic pack: $packName")
                    }
                    connection.inputStream.use { input ->
                        FileOutputStream(temp).use { output -> input.copyTo(output) }
                    }
                }
                if (temp.length() == 0L) {
                    throw IOException("Downloaded empty phonetic pack: $packName")
                }
                if (file.exists()) file.delete()
                check(temp.renameTo(file)) { "Could not store phonetic pack: $packName" }
            } finally {
                if (temp.exists()) temp.delete()
                connection?.disconnect()
            }
        }
    }

    companion object {
        private const val PREFS_NAME = "phonetic_packs_prefs"
        private const val KEY_WIFI_ONLY = "wifi_only"

        val ALL_PACKS: List<PhoneticPackInfo> = listOf(
            PhoneticPackInfo(
                packName = "ja-JP.lpd",
                title = "Japanese (ja-JP)",
                subtitle = "Kanji & Kana phonetic reading dictionary",
                approxBytes = 16_337_510L,
            ),
            PhoneticPackInfo(
                packName = "zh-CN.lpd",
                title = "Mandarin Simplified (zh-CN)",
                subtitle = "Mainland Chinese Pinyin dictionary",
                approxBytes = 7_739_392L,
            ),
            PhoneticPackInfo(
                packName = "zh-TW.lpd",
                title = "Mandarin Traditional (zh-TW)",
                subtitle = "Taiwanese Mandarin Pinyin dictionary",
                approxBytes = 6_282_240L,
            ),
            PhoneticPackInfo(
                packName = "yue-HK.lpd",
                title = "Cantonese (yue-HK)",
                subtitle = "Hong Kong Jyutping reading dictionary",
                approxBytes = 5_682_176L,
            ),
        )

        fun storageDirectory(context: Context): File =
            File(context.applicationContext.filesDir, "accompanist-phonetic-packs").apply { mkdirs() }

        fun isPackCached(context: Context, packName: String): Boolean {
            val f = File(storageDirectory(context), packName)
            return f.isFile && f.length() > 0L
        }

        fun getCachedSizeBytes(context: Context, packName: String): Long {
            val f = File(storageDirectory(context), packName)
            return if (f.isFile) f.length() else 0L
        }

        fun getTotalCachedSizeBytes(context: Context): Long =
            ALL_PACKS.sumOf { getCachedSizeBytes(context, it.packName) }

        fun downloadPack(context: Context, packName: String, bypassWifiCheck: Boolean = true) {
            val appCtx = context.applicationContext
            val loader = AndroidPackLoader(appCtx)
            val file = File(storageDirectory(appCtx), packName)
            loader.ensureCached(packName, file, bypassWifiCheck = bypassWifiCheck)
        }

        fun deletePack(context: Context, packName: String): Boolean {
            val f = File(storageDirectory(context), packName)
            return !f.exists() || f.delete()
        }

        fun deleteAllPacks(context: Context) {
            ALL_PACKS.forEach { deletePack(context, it.packName) }
        }

        fun isWifiOnly(context: Context): Boolean =
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_WIFI_ONLY, false)

        fun setWifiOnly(context: Context, wifiOnly: Boolean) {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_WIFI_ONLY, wifiOnly)
                .apply()
        }

        private fun isOnUnmeteredWifi(context: Context): Boolean {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        }
    }
}

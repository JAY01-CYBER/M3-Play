package com.mocharealm.accompanist.lyrics.phonetics

import android.content.Context
import android.os.Looper
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * Loads phonetic packs from persistent app storage, downloading them on-demand
 * from GitHub when first needed so the base APK stays lightweight.
 */
class AndroidPackLoader(context: Context) : PackLoader {
    private val appContext = context.applicationContext
    private val assets = appContext.assets
    private val storageDir = File(appContext.filesDir, "accompanist-phonetic-packs").apply { mkdirs() }

    override fun load(packName: String): ByteSource {
        require(packName.matches(Regex("[a-zA-Z-]+\\.lpd")))
        val file = File(storageDir, packName)

        if (!file.isFile || file.length() == 0L) {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                Thread({
                    runCatching { ensureCached(packName, file) }
                }, "phonetic-pack-$packName").apply {
                    isDaemon = true
                    start()
                }
                throw IOException("Downloading phonetic pack in background: $packName")
            }
            ensureCached(packName, file)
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

    private fun ensureCached(packName: String, file: File) {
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
}

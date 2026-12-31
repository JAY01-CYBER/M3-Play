/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.backup

import android.content.Context
import com.j.m3play.R
import com.j.m3play.db.InternalDatabase
import com.j.m3play.db.MusicDatabase
import com.j.m3play.extensions.zipOutputStream
import com.j.m3play.utils.dataStore
import com.j.m3play.viewmodels.BackupRestoreViewModel
import kotlinx.coroutines.flow.first
import java.io.FileInputStream
import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import kotlin.math.roundToInt

object BackupArchiveHelper {
    private val filenameFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")

    fun defaultBackupFilename(prefix: String = "M3Play"): String =
        "${prefix}_${LocalDateTime.now().format(filenameFormatter)}.zip"

    suspend fun writeBackupZip(
        context: Context,
        database: MusicDatabase,
        outputStream: OutputStream,
        onProgress: ((step: String, percent: Int, indeterminate: Boolean) -> Unit)? = null,
    ) {
        val dbFile = context.getDatabasePath(InternalDatabase.DB_NAME)
        val dbFiles =
            listOf(
                dbFile,
                dbFile.resolveSibling("${InternalDatabase.DB_NAME}-wal"),
                dbFile.resolveSibling("${InternalDatabase.DB_NAME}-shm"),
                dbFile.resolveSibling("${InternalDatabase.DB_NAME}-journal"),
            ).filter { it.exists() }

        val totalUnits = 2 + dbFiles.size
        val unitSpan = 100f / totalUnits.coerceAtLeast(1)
        var completedUnits = 0
        var lastPercent = -1
        var lastStep = ""

        fun emit(step: String, unitFraction: Float = 0f, indeterminate: Boolean = false) {
            if (onProgress == null) return
            val p =
                ((completedUnits + unitFraction.coerceIn(0f, 1f)) * unitSpan)
                    .roundToInt()
                    .coerceIn(0, 100)
            if (p != lastPercent || step != lastStep) {
                lastPercent = p
                lastStep = step
                onProgress(step, p, indeterminate)
            }
        }

        outputStream.buffered().zipOutputStream().use { zipStream ->
            emit(context.getString(R.string.backup_step_export_settings), indeterminate = true)
            zipStream.putNextEntry(ZipEntry(BackupRestoreViewModel.SETTINGS_XML_FILENAME))
            writeSettingsToXml(context, zipStream)
            zipStream.closeEntry()
            completedUnits++

            emit(context.getString(R.string.backup_step_checkpoint_database), indeterminate = true)
            database.awaitIdle()
            database.checkpoint()
            completedUnits++

            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            dbFiles.forEach { file ->
                val fileSize = file.length().coerceAtLeast(1L)
                var bytesCopied = 0L
                emit(
                    context.getString(R.string.backup_step_copying_file, file.name),
                    unitFraction = 0f,
                    indeterminate = false,
                )
                zipStream.putNextEntry(ZipEntry(file.name))
                FileInputStream(file).use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        zipStream.write(buffer, 0, read)
                        bytesCopied += read
                        emit(
                            context.getString(R.string.backup_step_copying_file, file.name),
                            unitFraction = bytesCopied.toFloat() / fileSize.toFloat(),
                            indeterminate = false,
                        )
                    }
                }
                zipStream.closeEntry()
                completedUnits++
            }
        }
    }

    suspend fun writeSettingsToXml(context: Context, outputStream: OutputStream) {
        val prefs = context.dataStore.data.first().asMap()
        val serializer = android.util.Xml.newSerializer()
        serializer.setOutput(outputStream, "UTF-8")
        serializer.startDocument("UTF-8", true)
        serializer.startTag(null, "M3PlayBackup")
        serializer.startTag(null, "Settings")

        for ((key, value) in prefs) {
            val tagName = when (value) {
                is Boolean -> "boolean"
                is Int -> "int"
                is Long -> "long"
                is Float -> "float"
                is String -> "string"
                is Set<*> -> "string-set"
                else -> null
            }
            if (tagName != null) {
                serializer.startTag(null, tagName)
                serializer.attribute(null, "name", key.name)
                if (value is Set<*>) {
                    value.forEach { item ->
                        serializer.startTag(null, "item")
                        serializer.text(item.toString())
                        serializer.endTag(null, "item")
                    }
                } else {
                    serializer.attribute(null, "value", value.toString())
                }
                serializer.endTag(null, tagName)
            }
        }

        serializer.endTag(null, "Settings")
        serializer.endTag(null, "M3PlayBackup")
        serializer.endDocument()
        serializer.flush()
    }
}

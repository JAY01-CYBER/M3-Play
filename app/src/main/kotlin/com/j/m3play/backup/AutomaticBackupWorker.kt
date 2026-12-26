/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.backup

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.j.m3play.constants.AutoBackupEnabledKey
import com.j.m3play.constants.AutoBackupLastSuccessKey
import com.j.m3play.db.MusicDatabase
import com.j.m3play.utils.dataStore
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

class AutomaticBackupWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface AutomaticBackupEntryPoint {
        fun database(): MusicDatabase
    }

    override suspend fun doWork(): Result = backupMutex.withLock {
        val prefs = applicationContext.dataStore.data.first()
        if (prefs[AutoBackupEnabledKey] != true) return@withLock Result.success()

        val directory = backupDirectory(applicationContext)
        val destination = File(directory, BackupArchiveHelper.defaultBackupFilename(BACKUP_FILENAME_PREFIX))
        val tempFile = File(directory, "${destination.name}.tmp")

        val backupResult = runCatching {
            check(directory.isDirectory || directory.mkdirs()) {
                "Could not create automatic backup directory"
            }
            val database =
                EntryPointAccessors
                    .fromApplication(applicationContext, AutomaticBackupEntryPoint::class.java)
                    .database()

            FileOutputStream(tempFile).use { out ->
                BackupArchiveHelper.writeBackupZip(
                    context = applicationContext,
                    database = database,
                    outputStream = out,
                )
            }
            if (!tempFile.renameTo(destination)) {
                tempFile.copyTo(destination, overwrite = true)
                tempFile.delete()
            }
        }

        if (backupResult.isFailure) {
            tempFile.delete()
            return@withLock Result.retry()
        }

        applicationContext.dataStore.edit { settings ->
            settings[AutoBackupLastSuccessKey] = System.currentTimeMillis()
        }
        runCatching { pruneBackups(directory) }
        Result.success()
    }

    private fun pruneBackups(directory: File) {
        directory
            .listFiles { file -> file.isFile && (file.extension == "tmp" || file.name.endsWith(".tmp")) }
            ?.forEach { it.delete() }
        directory
            .listFiles { file -> file.isFile && file.extension == "zip" }
            .orEmpty()
            .sortedByDescending(File::lastModified)
            .drop(MAX_RETAINED_BACKUPS)
            .forEach { it.delete() }
    }

    companion object {
        private val backupMutex = Mutex()
        private const val BACKUP_DIRECTORY = "automatic-backups"
        private const val BACKUP_FILENAME_PREFIX = "M3Play-AutoBackup"
        private const val MAX_RETAINED_BACKUPS = 10
        private const val WORK_NAME = "m3play-automatic-backup"

        fun backupDirectory(context: Context): File = File(context.filesDir, BACKUP_DIRECTORY)

        fun listBackups(context: Context): List<File> =
            backupDirectory(context)
                .listFiles { file -> file.isFile && file.extension == "zip" }
                .orEmpty()
                .sortedByDescending(File::lastModified)

        fun schedule(
            context: Context,
            enabled: Boolean,
            frequency: AutoBackupFrequency,
            replaceExisting: Boolean = true,
        ) {
            val workManager = WorkManager.getInstance(context)
            if (!enabled) {
                workManager.cancelUniqueWork(WORK_NAME)
                return
            }
            val request =
                PeriodicWorkRequestBuilder<AutomaticBackupWorker>(
                    frequency.intervalMillis,
                    TimeUnit.MILLISECONDS,
                ).build()
            val policy =
                if (replaceExisting) {
                    ExistingPeriodicWorkPolicy.UPDATE
                } else {
                    ExistingPeriodicWorkPolicy.KEEP
                }
            workManager.enqueueUniquePeriodicWork(WORK_NAME, policy, request)
        }
    }
}

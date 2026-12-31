/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

/*
 * M3Play - Modern Music Player
 *
 * Copyright (c) 2026 JAY01-CYBER
 * Signature: M3PLAY::GENERAL::V1
 */

package com.j.m3play.viewmodels

import kotlinx.coroutines.sync.withPermit

import kotlinx.coroutines.sync.Semaphore

import kotlinx.coroutines.coroutineScope

import kotlinx.coroutines.awaitAll

import kotlinx.coroutines.async

import java.util.concurrent.atomic.AtomicInteger

import com.j.m3play.backup.PlaylistSourceStore

import kotlinx.serialization.json.Json

import kotlinx.serialization.encodeToString

import kotlinx.serialization.decodeFromString

import com.j.m3play.backup.ConnectedPlatformAccount

import com.j.m3play.backup.RemotePlaylistItem

import com.j.m3play.backup.PlatformSession

import com.j.m3play.backup.PlatformAccountImporter

import com.j.m3play.backup.ParsedExternalPlaylist

import com.j.m3play.backup.ImportPlatform

import android.webkit.CookieManager

import com.j.m3play.backup.UnifiedPlaylistImporter

import com.j.m3play.backup.PlaylistImportSummary

import com.j.m3play.backup.UnsupportedForeignLibraryException

import com.j.m3play.backup.ForeignImportSummary

import com.j.m3play.backup.ForeignBackupImporter

import java.io.File

import com.j.m3play.backup.BackupArchiveHelper

import androidx.core.content.FileProvider

import android.app.Activity

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.j.m3play.MainActivity
import com.j.m3play.R
import com.j.m3play.db.InternalDatabase
import com.j.m3play.db.MusicDatabase
import com.j.m3play.db.entities.ArtistEntity
import com.j.m3play.db.entities.Song
import com.j.m3play.db.entities.SongEntity
import com.j.m3play.extensions.div
import com.j.m3play.extensions.tryOrNull
import com.j.m3play.extensions.zipInputStream
import com.j.m3play.extensions.zipOutputStream
import com.j.m3play.playback.MusicService
import com.j.m3play.playback.MusicService.Companion.PERSISTENT_QUEUE_FILE
import com.j.m3play.utils.dataStore
import com.j.m3play.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.PushbackReader
import java.io.Reader
import java.io.StringReader
import java.util.zip.ZipEntry
import javax.inject.Inject
import kotlin.system.exitProcess
import kotlin.math.roundToInt
import org.xmlpull.v1.XmlPullParser

data class BackupRestoreProgressUi(
    val title: String,
    val step: String,
    val percent: Int,
    val indeterminate: Boolean,
)

internal fun readCsvRecords(reader: Reader): Sequence<List<String>> =
    sequence {
        val pushbackReader = if (reader is PushbackReader) reader else PushbackReader(reader, 1)
        val record = ArrayList<String>(8)
        val field = StringBuilder(64)
        var inQuotes = false

        fun endField() {
            record.add(field.toString())
            field.setLength(0)
        }

        suspend fun SequenceScope<List<String>>.endRecord() {
            endField()
            val anyContent = record.any { it.isNotBlank() }
            if (anyContent) {
                yield(record.toList())
            }
            record.clear()
        }

        while (true) {
            val value = pushbackReader.read()
            if (value == -1) {
                if (field.isNotEmpty() || record.isNotEmpty()) {
                    endRecord()
                }
                break
            }

            val ch = value.toChar()
            when (ch) {
                '"' -> {
                    if (inQuotes) {
                        val next = pushbackReader.read()
                        if (next == '"'.code) {
                            field.append('"')
                        } else {
                            inQuotes = false
                            if (next != -1) pushbackReader.unread(next)
                        }
                    } else {
                        if (field.isEmpty()) {
                            inQuotes = true
                        } else {
                            field.append('"')
                        }
                    }
                }
                ',' -> {
                    if (inQuotes) {
                        field.append(',')
                    } else {
                        endField()
                    }
                }
                '\n' -> {
                    if (inQuotes) {
                        field.append('\n')
                    } else {
                        endRecord()
                    }
                }
                '\r' -> {
                    if (inQuotes) {
                        field.append('\r')
                    } else {
                        val next = pushbackReader.read()
                        if (next != '\n'.code && next != -1) pushbackReader.unread(next)
                        endRecord()
                    }
                }
                else -> field.append(ch)
            }
        }
    }

typealias PlatformAccountsMap = Map<ImportPlatform, List<ConnectedPlatformAccount>>

data class PlatformPickerUiState(
    val platform: ImportPlatform,
    val account: ConnectedPlatformAccount? = null,
    val isLoading: Boolean = false,
    val playlists: List<RemotePlaylistItem> = emptyList(),
    val error: String? = null,
)

@HiltViewModel
class BackupRestoreViewModel @Inject constructor(
    val database: MusicDatabase,
) : ViewModel() {
    private val _backupRestoreProgress = MutableStateFlow<BackupRestoreProgressUi?>(null)
    val backupRestoreProgress: StateFlow<BackupRestoreProgressUi?> = _backupRestoreProgress.asStateFlow()

    private val _foreignImportResult = MutableStateFlow<ForeignImportSummary?>(null)
    val foreignImportResult: StateFlow<ForeignImportSummary?> = _foreignImportResult.asStateFlow()

    fun clearForeignImportResult() {
        _foreignImportResult.value = null
    }

    private val _playlistImportResult = MutableStateFlow<PlaylistImportSummary?>(null)
    val playlistImportResult: StateFlow<PlaylistImportSummary?> = _playlistImportResult.asStateFlow()

    fun clearPlaylistImportResult() {
        _playlistImportResult.value = null
    }

    private val accountsJson = Json { ignoreUnknownKeys = true; isLenient = true }
    private var accountsLoaded = false

    private val _connectedAccounts = MutableStateFlow<PlatformAccountsMap>(emptyMap())
    val connectedAccounts: StateFlow<PlatformAccountsMap> = _connectedAccounts.asStateFlow()

    private val _platformPickerState = MutableStateFlow<PlatformPickerUiState?>(null)
    val platformPickerState: StateFlow<PlatformPickerUiState?> = _platformPickerState.asStateFlow()

    fun loadSavedPlatformAccounts(context: Context) {
        PlaylistSourceStore.init(context)
        if (accountsLoaded) return
        accountsLoaded = true
        viewModelScope.launch(Dispatchers.IO) {
            val prefs = context.applicationContext.getSharedPreferences("m3play_platform_accounts_v1", Context.MODE_PRIVATE)
            val raw = prefs.getString("accounts_json", null) ?: return@launch
            val saved = runCatching {
                accountsJson.decodeFromString<List<ConnectedPlatformAccount>>(raw)
            }.getOrNull() ?: return@launch
            _connectedAccounts.value = saved.groupBy { it.platform }
        }
    }

    private fun persistAccounts(context: Context, map: PlatformAccountsMap) {
        val encoded = runCatching { accountsJson.encodeToString(map.values.flatten()) }.getOrNull() ?: return
        context.applicationContext
            .getSharedPreferences("m3play_platform_accounts_v1", Context.MODE_PRIVATE)
            .edit()
            .putString("accounts_json", encoded)
            .apply()
    }

    fun dismissPlatformPicker() {
        _platformPickerState.value = null
    }

    fun removeConnectedAccount(context: Context, account: ConnectedPlatformAccount) {
        val remaining = _connectedAccounts.value[account.platform].orEmpty().filterNot { it.id == account.id }
        val updated =
            if (remaining.isEmpty()) _connectedAccounts.value - account.platform
            else _connectedAccounts.value + (account.platform to remaining)
        _connectedAccounts.value = updated
        persistAccounts(context, updated)
        if (_platformPickerState.value?.account?.id == account.id) {
            _platformPickerState.value = null
        }
        if (remaining.isEmpty()) {
            runCatching {
                val cm = CookieManager.getInstance()
                val domainUrl = account.cookieDomainUrl
                cm.getCookie(domainUrl)?.split(';')?.forEach { cookie ->
                    val name = cookie.substringBefore('=').trim()
                    if (name.isNotBlank()) cm.setCookie(domainUrl, "$name=; Max-Age=0; Path=/")
                }
                cm.flush()
            }
        }
    }

    fun connectPlatformAccount(context: Context, session: PlatformSession) {
        val platform = session.platform
        _platformPickerState.value = PlatformPickerUiState(platform = platform, account = null, isLoading = true)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val resolved = PlatformAccountImporter.resolveAccountProfile(session)
                val existingList = _connectedAccounts.value[platform].orEmpty()
                val prev = existingList.firstOrNull { it.id == resolved.id }
                val merged = if (prev != null) resolved.copy(importedPlaylistIds = prev.importedPlaylistIds) else resolved
                val updatedMap = _connectedAccounts.value + (platform to (existingList.filterNot { it.id == merged.id } + merged))
                _connectedAccounts.value = updatedMap
                persistAccounts(context, updatedMap)

                _platformPickerState.value = PlatformPickerUiState(platform = platform, account = merged, isLoading = true)
                val playlists = PlatformAccountImporter.loadUserPlaylists(merged)
                _platformPickerState.value = PlatformPickerUiState(platform = platform, account = merged, isLoading = false, playlists = playlists)
            } catch (e: Exception) {
                reportException(e)
                _platformPickerState.value = PlatformPickerUiState(
                    platform = platform,
                    account = _platformPickerState.value?.account,
                    isLoading = false,
                    error = e.message ?: "Failed to load ${platform.displayName} playlists",
                )
            }
        }
    }

    fun openAccountPlaylists(context: Context, account: ConnectedPlatformAccount) {
        val latest = _connectedAccounts.value[account.platform]?.firstOrNull { it.id == account.id } ?: account
        _platformPickerState.value = PlatformPickerUiState(platform = latest.platform, account = latest, isLoading = true)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val playlists = PlatformAccountImporter.loadUserPlaylists(latest)
                _platformPickerState.value = PlatformPickerUiState(platform = latest.platform, account = latest, isLoading = false, playlists = playlists)
            } catch (e: Exception) {
                reportException(e)
                _platformPickerState.value = PlatformPickerUiState(
                    platform = latest.platform,
                    account = latest,
                    isLoading = false,
                    error = e.message ?: "Failed to load ${latest.platform.displayName} playlists",
                )
            }
        }
    }

    fun importSelectedPlatformPlaylists(
        context: Context,
        account: ConnectedPlatformAccount,
        selected: List<RemotePlaylistItem>,
    ) {
        if (selected.isEmpty()) return
        PlaylistSourceStore.init(context)
        _platformPickerState.value = null
        viewModelScope.launch(Dispatchers.IO) {
            val title = "Importing from ${account.platform.displayName}"
            try {
                val fetchSemaphore = Semaphore(4)
                val fetchedCount = AtomicInteger(0)
                emitProgress(
                    title = title,
                    step = "Fetching ${selected.size} playlists...",
                    percent = 5,
                    indeterminate = true,
                )
                val parsedList = coroutineScope {
                    selected.map { item ->
                        async(Dispatchers.IO) {
                            fetchSemaphore.withPermit {
                                val parsed = PlatformAccountImporter.loadPlaylistTracks(account, item)
                                val done = fetchedCount.incrementAndGet()
                                emitProgress(
                                    title = title,
                                    step = "Fetched $done/${selected.size}: ${item.name}",
                                    percent = ((done * 25) / selected.size.coerceAtLeast(1)).coerceIn(5, 25),
                                    indeterminate = false,
                                )
                                parsed
                            }
                        }
                    }.awaitAll()
                }
                val summary = UnifiedPlaylistImporter.importParsedPlaylists(
                    database = database,
                    playlists = parsedList,
                    onProgress = { step, percent, indeterminate ->
                        emitProgress(
                            title = title,
                            step = step,
                            percent = (25 + (percent * 75) / 100).coerceIn(25, 100),
                            indeterminate = indeterminate,
                        )
                    },
                )
                val importedIds = selected.map { it.id }.toSet()
                val existingList = _connectedAccounts.value[account.platform].orEmpty()
                if (existingList.isNotEmpty()) {
                    val updatedList = existingList.map { acc ->
                        if (acc.id == account.id) acc.copy(importedPlaylistIds = acc.importedPlaylistIds + importedIds) else acc
                    }
                    val updatedMap = _connectedAccounts.value + (account.platform to updatedList)
                    _connectedAccounts.value = updatedMap
                    persistAccounts(context, updatedMap)
                }
                _playlistImportResult.value = summary
            } catch (e: Exception) {
                reportException(e)
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, e.message ?: "Failed to import ${account.platform.displayName} playlists", Toast.LENGTH_LONG).show()
                }
            } finally {
                _backupRestoreProgress.value = null
            }
        }
    }

    fun importPlaylistFromLink(context: Context, url: String, customName: String? = null) {
        PlaylistSourceStore.init(context)
        viewModelScope.launch(Dispatchers.IO) {
            val title = "Importing playlist"
            try {
                val summary =
                    UnifiedPlaylistImporter.importFromLink(
                        database = database,
                        rawInput = url,
                        customName = customName,
                        onProgress = { step, percent, indeterminate ->
                            emitProgress(
                                title = title,
                                step = step,
                                percent = percent,
                                indeterminate = indeterminate,
                            )
                        },
                    )
                _playlistImportResult.value = summary
            } catch (exception: Exception) {
                reportException(exception)
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        context,
                        exception.message ?: "Failed to import playlist from link",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            } finally {
                _backupRestoreProgress.value = null
            }
        }
    }

    fun importPlaylistFromFile(context: Context, uri: Uri) {
        PlaylistSourceStore.init(context)
        viewModelScope.launch(Dispatchers.IO) {
            val title = "Importing playlist file"
            try {
                val summary =
                    UnifiedPlaylistImporter.importFromFile(
                        context = context,
                        database = database,
                        uri = uri,
                        onProgress = { step, percent, indeterminate ->
                            emitProgress(
                                title = title,
                                step = step,
                                percent = percent,
                                indeterminate = indeterminate,
                            )
                        },
                    )
                _playlistImportResult.value = summary
            } catch (exception: Exception) {
                reportException(exception)
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        context,
                        exception.message ?: "Failed to import playlist file",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            } finally {
                _backupRestoreProgress.value = null
            }
        }
    }

    fun importPlaylistFromText(context: Context, rawText: String, playlistName: String? = null) {
        PlaylistSourceStore.init(context)
        viewModelScope.launch(Dispatchers.IO) {
            val title = "Importing track list"
            try {
                val summary =
                    UnifiedPlaylistImporter.importFromText(
                        database = database,
                        rawText = rawText,
                        customName = playlistName,
                        onProgress = { step, percent, indeterminate ->
                            emitProgress(
                                title = title,
                                step = step,
                                percent = percent,
                                indeterminate = indeterminate,
                            )
                        },
                    )
                _playlistImportResult.value = summary
            } catch (exception: Exception) {
                reportException(exception)
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        context,
                        exception.message ?: "Failed to import track list",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            } finally {
                _backupRestoreProgress.value = null
            }
        }
    }

    fun importFromAnotherApp(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val title = "Importing library"
            try {
                val summary =
                    ForeignBackupImporter.importFromUri(
                        context = context,
                        database = database,
                        uri = uri,
                        onProgress = { step, percent, indeterminate ->
                            emitProgress(
                                title = title,
                                step = step,
                                percent = percent,
                                indeterminate = indeterminate,
                            )
                        },
                    )
                _foreignImportResult.value = summary
            } catch (exception: UnsupportedForeignLibraryException) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        context,
                        exception.message ?: "Unsupported backup format",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            } catch (exception: Exception) {
                reportException(exception)
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        context,
                        exception.message ?: "Failed to import from backup",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            } finally {
                _backupRestoreProgress.value = null
            }
        }
    }

    private fun emitProgress(
        title: String,
        step: String,
        percent: Int,
        indeterminate: Boolean,
    ) {
        _backupRestoreProgress.value =
            BackupRestoreProgressUi(
                title = title,
                step = step,
                percent = percent.coerceIn(0, 100),
                indeterminate = indeterminate,
            )
    }

    fun backup(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val title = context.getString(R.string.backup_in_progress)
            try {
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
                    val p =
                        ((completedUnits + unitFraction.coerceIn(0f, 1f)) * unitSpan)
                            .roundToInt()
                            .coerceIn(0, 100)
                    if (p != lastPercent || step != lastStep) {
                        lastPercent = p
                        lastStep = step
                        emitProgress(
                            title = title,
                            step = step,
                            percent = p,
                            indeterminate = indeterminate,
                        )
                    }
                }

                context.applicationContext.contentResolver.openOutputStream(uri)?.use { outputStream ->
                    outputStream.buffered().zipOutputStream().use { zipStream ->
                        emit(context.getString(R.string.backup_step_export_settings), indeterminate = true)
                        zipStream.putNextEntry(ZipEntry(SETTINGS_XML_FILENAME))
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
                } ?: throw IllegalStateException("Failed to open output stream")

                withContext(Dispatchers.Main) {
                    Toast.makeText(context, R.string.backup_create_success, Toast.LENGTH_SHORT).show()
                }
            } catch (exception: Exception) {
                reportException(exception)
                withContext(Dispatchers.Main) {
                    val msg = exception.message ?: context.getString(R.string.backup_create_failed)
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                }
            } finally {
                _backupRestoreProgress.value = null
            }
        }
    }

    fun shareBackup(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            val title = context.getString(R.string.backup_in_progress)
            try {
                val shareDir = File(context.cacheDir, "shared_backups")
                if (!shareDir.exists()) shareDir.mkdirs()
                shareDir.listFiles()?.forEach { it.delete() }

                val backupFile = File(shareDir, BackupArchiveHelper.defaultBackupFilename("M3Play"))
                FileOutputStream(backupFile).use { outputStream ->
                    BackupArchiveHelper.writeBackupZip(
                        context = context,
                        database = database,
                        outputStream = outputStream,
                        onProgress = { step, percent, indeterminate ->
                            emitProgress(
                                title = title,
                                step = step,
                                percent = percent,
                                indeterminate = indeterminate,
                            )
                        },
                    )
                }

                val contentUri =
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.FileProvider",
                        backupFile,
                    )
                val sendIntent =
                    Intent(Intent.ACTION_SEND).apply {
                        type = "application/zip"
                        putExtra(Intent.EXTRA_STREAM, contentUri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                val chooser = Intent.createChooser(sendIntent, "Share backup").apply {
                    if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                withContext(Dispatchers.Main) {
                    context.startActivity(chooser)
                }
            } catch (exception: Exception) {
                reportException(exception)
                withContext(Dispatchers.Main) {
                    val msg = exception.message ?: context.getString(R.string.backup_create_failed)
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                }
            } finally {
                _backupRestoreProgress.value = null
            }
        }
    }

    fun shareExistingBackupFile(context: Context, sourceFile: File) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val shareDir = File(context.cacheDir, "shared_backups")
                if (!shareDir.exists()) shareDir.mkdirs()
                shareDir.listFiles()?.forEach { it.delete() }

                val sharedCopy = File(shareDir, sourceFile.name)
                sourceFile.copyTo(sharedCopy, overwrite = true)

                val contentUri =
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.FileProvider",
                        sharedCopy,
                    )
                val sendIntent =
                    Intent(Intent.ACTION_SEND).apply {
                        type = "application/zip"
                        putExtra(Intent.EXTRA_STREAM, contentUri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                val chooser = Intent.createChooser(sendIntent, "Share backup").apply {
                    if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                withContext(Dispatchers.Main) {
                    context.startActivity(chooser)
                }
            } catch (exception: Exception) {
                reportException(exception)
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, exception.message ?: "Failed to share backup", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    fun restore(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val title = context.getString(R.string.restore_in_progress)
            try {
                emitProgress(
                    title = title,
                    step = context.getString(R.string.restore_step_verifying),
                    percent = 0,
                    indeterminate = true,
                )

                // If the selected file is a Metrolist or other music app backup, safely merge it
                // instead of overwriting M3Play's Room database with an incompatible schema.
                if (ForeignBackupImporter.isForeignBackupArchive(context, uri)) {
                    val summary =
                        ForeignBackupImporter.importFromUri(
                            context = context,
                            database = database,
                            uri = uri,
                            onProgress = { step, percent, indeterminate ->
                                emitProgress(
                                    title = "Importing from another app",
                                    step = step,
                                    percent = percent,
                                    indeterminate = indeterminate,
                                )
                            },
                        )
                    _foreignImportResult.value = summary
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            context,
                            "Detected ${summary.sourceName} backup — merged safely into M3Play.",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                    return@launch
                }

                val entryNames = ArrayList<String>()
                var hasDb = false
                context.applicationContext.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.zipInputStream().use { zip ->
                        var entry = zip.nextEntry
                        while (entry != null) {
                            entryNames.add(entry.name)
                            if (entry.name == InternalDatabase.DB_NAME) hasDb = true
                            entry = zip.nextEntry
                        }
                    }
                }
                if (!hasDb) throw IllegalStateException("Backup missing database")

                val restoreEntries =
                    entryNames.filter { name ->
                        name == SETTINGS_XML_FILENAME ||
                            name == SETTINGS_FILENAME ||
                            name == InternalDatabase.DB_NAME ||
                            name == "${InternalDatabase.DB_NAME}-wal" ||
                            name == "${InternalDatabase.DB_NAME}-shm" ||
                            name == "${InternalDatabase.DB_NAME}-journal"
                    }

                val totalUnits = 1 + 1 + restoreEntries.size
                val unitSpan = 100f / totalUnits.coerceAtLeast(1)
                var completedUnits = 0

                fun emit(step: String, indeterminate: Boolean) {
                    val p = (completedUnits * unitSpan).roundToInt().coerceIn(0, 100)
                    emitProgress(title = title, step = step, percent = p, indeterminate = indeterminate)
                }

                completedUnits++
                emit(context.getString(R.string.restore_step_stopping_playback), indeterminate = true)
                runCatching { context.stopService(Intent(context, MusicService::class.java)) }
                runCatching { database.awaitIdle() }
                runCatching { database.checkpoint() }
                runCatching { database.close() }
                listOf(
                    InternalDatabase.DB_NAME,
                    "${InternalDatabase.DB_NAME}-wal",
                    "${InternalDatabase.DB_NAME}-shm",
                    "${InternalDatabase.DB_NAME}-journal",
                ).forEach { dbPart ->
                    runCatching { context.getDatabasePath(dbPart).delete() }
                }
                completedUnits++

                context.applicationContext.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.zipInputStream().use { zip ->
                        var entry = zip.nextEntry
                        while (entry != null) {
                            val name = entry.name
                            if (name !in restoreEntries) {
                                entry = zip.nextEntry
                                continue
                            }
                            when (name) {
                                SETTINGS_XML_FILENAME -> {
                                    emit(context.getString(R.string.restore_step_restoring_settings), indeterminate = true)
                                    restoreSettingsFromXml(context, zip)
                                }
                                SETTINGS_FILENAME -> {
                                    emit(context.getString(R.string.restore_step_restoring_settings), indeterminate = true)
                                    val settingsDir = context.filesDir / "datastore"
                                    if (!settingsDir.exists()) settingsDir.mkdirs()
                                    (settingsDir / SETTINGS_FILENAME).outputStream().use { out ->
                                        zip.copyTo(out)
                                    }
                                }
                                InternalDatabase.DB_NAME,
                                "${InternalDatabase.DB_NAME}-wal",
                                "${InternalDatabase.DB_NAME}-shm",
                                "${InternalDatabase.DB_NAME}-journal" -> {
                                    emit(context.getString(R.string.restore_step_restoring_file, name), indeterminate = true)
                                    val dbFile = context.getDatabasePath(name)
                                    if (dbFile.exists()) {
                                        dbFile.delete()
                                    }
                                    FileOutputStream(dbFile).use { out ->
                                        zip.copyTo(out)
                                    }
                                }
                            }
                            completedUnits++
                            entry = zip.nextEntry
                        }
                    }
                }

                emitProgress(
                    title = title,
                    step = context.getString(R.string.restore_step_restarting),
                    percent = 100,
                    indeterminate = true,
                )

                withContext(Dispatchers.Main) {
                    Toast.makeText(context, R.string.restore_success, Toast.LENGTH_SHORT).show()
                }

                try { context.filesDir.resolve(PERSISTENT_QUEUE_FILE).delete() } catch (_: Exception) {}

                _backupRestoreProgress.value = null
                context.startActivity(Intent(context, MainActivity::class.java))
                exitProcess(0)
            } catch (e: Exception) {
                reportException(e)
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, e.message ?: context.getString(R.string.restore_failed), Toast.LENGTH_LONG).show()
                }
            } finally {
                _backupRestoreProgress.value = null
            }
        }
    }

    private suspend fun writeSettingsToXml(context: Context, outputStream: java.io.OutputStream) {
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

    private suspend fun restoreSettingsFromXml(context: Context, inputStream: java.io.InputStream) {
        val content = inputStream.readBytes().toString(Charsets.UTF_8)
        if (content.isBlank()) return

        val parser = android.util.Xml.newPullParser()
        parser.setInput(StringReader(content))

        var eventType = parser.eventType
        val booleans = LinkedHashMap<String, Boolean>()
        val ints = LinkedHashMap<String, Int>()
        val longs = LinkedHashMap<String, Long>()
        val floats = LinkedHashMap<String, Float>()
        val strings = LinkedHashMap<String, String>()
        val stringSets = LinkedHashMap<String, Set<String>>()

        while (eventType != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG) {
                val name = parser.name
                val keyName = parser.getAttributeValue(null, "name")

                if (keyName != null) {
                    when (name) {
                        "boolean" -> {
                            val value = parser.getAttributeValue(null, "value")?.toBoolean()
                            if (value != null) {
                                booleans[keyName] = value
                            }
                        }
                        "int" -> {
                            val value = parser.getAttributeValue(null, "value")?.toIntOrNull()
                            if (value != null) {
                                ints[keyName] = value
                            }
                        }
                        "long" -> {
                            val value = parser.getAttributeValue(null, "value")?.toLongOrNull()
                            if (value != null) {
                                longs[keyName] = value
                            }
                        }
                        "float" -> {
                            val value = parser.getAttributeValue(null, "value")?.toFloatOrNull()
                            if (value != null) {
                                floats[keyName] = value
                            }
                        }
                        "string" -> {
                            val value = parser.getAttributeValue(null, "value")
                            if (value != null) {
                                strings[keyName] = value
                            }
                        }
                        "string-set" -> {
                            val values = LinkedHashSet<String>()
                            while (true) {
                                val next = parser.next()
                                if (next == XmlPullParser.START_TAG && parser.name == "item") {
                                    values.add(parser.nextText())
                                    continue
                                }
                                if (next == XmlPullParser.END_TAG && parser.name == "string-set") {
                                    break
                                }
                                if (next == XmlPullParser.END_DOCUMENT) {
                                    break
                                }
                            }
                            stringSets[keyName] = values
                        }
                    }
                }
            }
            eventType = parser.next()
        }

        if (
            booleans.isEmpty() &&
            ints.isEmpty() &&
            longs.isEmpty() &&
            floats.isEmpty() &&
            strings.isEmpty() &&
            stringSets.isEmpty()
        ) {
            return
        }

        context.dataStore.edit { prefs ->
            booleans.forEach { (k, v) -> prefs[booleanPreferencesKey(k)] = v }
            ints.forEach { (k, v) -> prefs[intPreferencesKey(k)] = v }
            longs.forEach { (k, v) -> prefs[longPreferencesKey(k)] = v }
            floats.forEach { (k, v) -> prefs[floatPreferencesKey(k)] = v }
            strings.forEach { (k, v) -> prefs[stringPreferencesKey(k)] = v }
            stringSets.forEach { (k, v) -> prefs[stringSetPreferencesKey(k)] = v }
        }
    }
    private fun normalizeCsvHeaderCell(value: String): String =
        value
            .trim()
            .trimStart('\uFEFF')
            .lowercase()
            .replace(" ", "")
            .replace("_", "")
            .replace("-", "")

    suspend fun importPlaylistFromCsv(context: Context, uri: Uri): ArrayList<Song> {
        val songs =
            withContext(Dispatchers.IO) {
                val out = arrayListOf<Song>()

                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val reader = PushbackReader(InputStreamReader(stream, Charsets.UTF_8), 1)
                        val iterator = readCsvRecords(reader).iterator()
                        if (!iterator.hasNext()) return@use

                        val firstRecord = iterator.next()
                        val normalizedHeader = firstRecord.map(::normalizeCsvHeaderCell)

                        val titleIndex =
                            normalizedHeader.indexOfFirst { it == "title" || it == "tracktitle" || it == "songtitle" }
                        val artistIndex =
                            normalizedHeader.indexOfFirst { it == "artist" || it == "artists" || it == "artistname" }

                        val hasHeader = titleIndex >= 0 && artistIndex >= 0
                        val resolvedTitleIndex = if (hasHeader) titleIndex else 0
                        val resolvedArtistIndex = if (hasHeader) artistIndex else 1

                        fun addFromRecord(record: List<String>) {
                            val titleRaw = record.getOrNull(resolvedTitleIndex).orEmpty()
                            val artistRaw = record.getOrNull(resolvedArtistIndex).orEmpty()

                            val title = titleRaw.trim().trimStart('\uFEFF')
                            if (title.isBlank()) return

                            val artistStr = artistRaw.trim()
                            val artists =
                                artistStr
                                    .split(';', '|')
                                    .map { it.trim() }
                                    .filter { it.isNotEmpty() }
                                    .map { ArtistEntity(id = "", name = it) }

                            out.add(
                                Song(
                                    song = SongEntity(id = "", title = title),
                                    artists = if (artists.isEmpty()) listOf(ArtistEntity("", "")) else artists,
                                )
                            )
                        }

                        if (!hasHeader) {
                            addFromRecord(firstRecord)
                        }
                        while (iterator.hasNext()) {
                            addFromRecord(iterator.next())
                        }
                    }
                }.onFailure {
                    reportException(it)
                }

                out
            }

        if (songs.isEmpty()) {
            Toast.makeText(
                context,
                "No songs found. Invalid file, or perhaps no song matches were found.",
                Toast.LENGTH_SHORT
            ).show()
        }

        return songs
    }

    suspend fun loadM3UOnline(
        context: Context,
        uri: Uri,
    ): ArrayList<Song> {
        val songs =
            withContext(Dispatchers.IO) {
                val out = ArrayList<Song>()

                runCatching {
                    context.applicationContext.contentResolver.openInputStream(uri)?.use { stream ->
                        val lines = stream.bufferedReader().readLines()
                        if (lines.firstOrNull()?.startsWith("#EXTM3U") == true) {
                            lines.forEach { rawLine ->
                                if (rawLine.startsWith("#EXTINF:")) {
                                    val artists =
                                        rawLine
                                            .substringAfter("#EXTINF:")
                                            .substringAfter(',')
                                            .substringBefore(" - ")
                                            .split(';')
                                    val title =
                                        rawLine
                                            .substringAfter("#EXTINF:")
                                            .substringAfter(',')
                                            .substringAfter(" - ")

                                    out.add(
                                        Song(
                                            song = SongEntity(id = "", title = title),
                                            artists = artists.map { ArtistEntity("", it) },
                                        )
                                    )
                                }
                            }
                        }
                    }
                }.onFailure {
                    reportException(it)
                }

                out
            }

        if (songs.isEmpty()) {
            Toast.makeText(
                context,
                "No songs found. Invalid file, or perhaps no song matches were found.",
                Toast.LENGTH_SHORT
            ).show()
        }

        return songs
    }

    companion object {
        const val SETTINGS_FILENAME = "settings.preferences_pb"
        const val SETTINGS_XML_FILENAME = "settings.xml"
    }
}

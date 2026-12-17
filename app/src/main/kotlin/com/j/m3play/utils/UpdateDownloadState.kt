package com.j.m3play.utils

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState

    data class Downloading(
        val version: String,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = -1L,
        val progressPercent: Int = 0,
    ) : UpdateDownloadState

    data class ReadyToInstall(
        val version: String,
        val apkFilePath: String,
        val completedAtMs: Long = System.currentTimeMillis(),
    ) : UpdateDownloadState

    data class Failed(
        val version: String,
        val message: String,
        val downloadUrl: String? = null,
    ) : UpdateDownloadState

    data object Cancelled : UpdateDownloadState
}

object UpdateDownloadStateHolder {
    private val _state = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val state: StateFlow<UpdateDownloadState> = _state.asStateFlow()

    fun update(newState: UpdateDownloadState) {
        _state.value = newState
    }

    fun reset() {
        _state.value = UpdateDownloadState.Idle
    }
}

object UpdateInstaller {
    private const val UPDATES_DIR = "updates"
    private const val APK_FILE_NAME = "M3Play-update.apk"
    private const val PART_FILE_NAME = "M3Play-update.apk.part"
    private const val REQ_INSTALL = 1004

    fun updatesDir(context: Context): File =
        File(context.cacheDir, UPDATES_DIR).apply { mkdirs() }

    fun apkFile(context: Context): File =
        File(updatesDir(context), APK_FILE_NAME)

    fun partFile(context: Context): File =
        File(updatesDir(context), PART_FILE_NAME)

    fun canInstallPackages(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    fun createInstallIntent(context: Context, file: File): Intent {
        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.FileProvider",
            file,
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun createUnknownSourcesSettingsIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun createInstallPendingIntent(context: Context, file: File): PendingIntent =
        PendingIntent.getActivity(
            context,
            REQ_INSTALL,
            createInstallIntent(context, file),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun launchInstall(context: Context, file: File): Boolean {
        if (!file.exists()) return false
        return runCatching {
            context.startActivity(createInstallIntent(context, file))
            true
        }.getOrDefault(false)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) {
            String.format(Locale.US, "%.1f MB", mb)
        } else {
            String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        }
    }
}

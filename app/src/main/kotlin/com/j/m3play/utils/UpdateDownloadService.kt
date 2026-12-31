package com.j.m3play.utils

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.j.m3play.BuildConfig
import com.j.m3play.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

class UpdateDownloadService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var downloadJob: Job? = null
    @Volatile
    private var activeConnection: HttpURLConnection? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL_DOWNLOAD -> {
                cancelActiveDownload(updateCancelledState = true)
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                NotificationManagerCompat.from(this).cancel(NOTIFICATION_ID)
                stopSelf(startId)
            }

            ACTION_START_DOWNLOAD -> {
                if (!BuildConfig.UPDATER_AVAILABLE) {
                    stopSelf(startId)
                    return START_NOT_STICKY
                }
                val version = intent.getStringExtra(EXTRA_VERSION).orEmpty()
                val downloadUrl = intent.getStringExtra(EXTRA_URL)?.takeIf { it.isNotBlank() }

                if (downloadJob?.isActive == true) {
                    return START_NOT_STICKY
                }

                UpdateNotificationManager.createNotificationChannel(this)
                UpdateNotificationManager.cancelUpdateNotification(this)

                val initialLabel = version.ifBlank { getString(R.string.app_name) }
                UpdateDownloadStateHolder.update(
                    UpdateDownloadState.Downloading(
                        version = initialLabel,
                        downloadedBytes = 0L,
                        totalBytes = -1L,
                        progressPercent = 0,
                    ),
                )

                val startedForeground = promoteToForeground(
                    buildProgressNotification(
                        version = initialLabel,
                        downloadedBytes = 0L,
                        totalBytes = -1L,
                        percent = 0,
                    ),
                )
                if (!startedForeground) {
                    UpdateDownloadStateHolder.update(
                        UpdateDownloadState.Failed(
                            version = initialLabel,
                            message = "Unable to start download service.",
                            downloadUrl = downloadUrl,
                        ),
                    )
                    stopSelf(startId)
                    return START_NOT_STICKY
                }

                startDownloadJob(initialVersion = version, initialUrl = downloadUrl, startId = startId)
            }

            else -> stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    private fun promoteToForeground(notification: Notification): Boolean {
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        return runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
            true
        }.getOrDefault(false)
    }

    private fun startDownloadJob(
        initialVersion: String,
        initialUrl: String?,
        startId: Int,
    ) {
        downloadJob = serviceScope.launch {
            var resolvedVersion = initialVersion.ifBlank { getString(R.string.app_name) }
            var resolvedUrl = initialUrl
            val partFile = UpdateInstaller.partFile(this@UpdateDownloadService)
            val targetFile = UpdateInstaller.apkFile(this@UpdateDownloadService)

            try {
                if (resolvedUrl.isNullOrBlank()) {
                    val release = Updater.getLatestReleaseInfo().getOrThrow()
                    resolvedVersion = Updater.releaseVersionName(release)
                    if (!Updater.isUpdateAvailable(resolvedVersion, BuildConfig.VERSION_NAME)) {
                        UpdateDownloadStateHolder.reset()
                        return@launch
                    }
                    resolvedUrl = Updater.getDownloadUrl(release)
                        ?: error("No APK asset found for this device.")
                    UpdateDownloadStateHolder.update(
                        UpdateDownloadState.Downloading(
                            version = resolvedVersion,
                            downloadedBytes = 0L,
                            totalBytes = -1L,
                            progressPercent = 0,
                        ),
                    )
                    postProgressNotification(resolvedVersion, 0L, -1L, 0)
                }

                if (!resolvedUrl.startsWith("https://")) {
                    error("Insecure download URL blocked.")
                }

                if (partFile.exists()) partFile.delete()

                val connection = openWithRedirects(resolvedUrl)
                val statusCode = connection.responseCode
                if (statusCode !in 200..299) {
                    error("Download failed: HTTP $statusCode")
                }

                val totalBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    connection.contentLengthLong
                } else {
                    connection.contentLength.toLong()
                }

                var downloadedBytes = 0L
                var lastPercent = -1
                var lastNotifyMs = 0L
                val buffer = ByteArray(16 * 1024)

                connection.inputStream.use { input ->
                    FileOutputStream(partFile).use { output ->
                        while (isActive) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read

                            val percent = if (totalBytes > 0L) {
                                ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            } else {
                                0
                            }

                            val now = System.currentTimeMillis()
                            if (now - lastNotifyMs >= 280L || (totalBytes > 0L && percent != lastPercent)) {
                                lastNotifyMs = now
                                lastPercent = percent
                                UpdateDownloadStateHolder.update(
                                    UpdateDownloadState.Downloading(
                                        version = resolvedVersion,
                                        downloadedBytes = downloadedBytes,
                                        totalBytes = totalBytes,
                                        progressPercent = percent,
                                    ),
                                )
                                postProgressNotification(resolvedVersion, downloadedBytes, totalBytes, percent)
                            }
                        }
                        output.flush()
                    }
                }

                if (!isActive) {
                    partFile.delete()
                    return@launch
                }

                if (downloadedBytes <= 0L) {
                    error("Downloaded file is empty.")
                }
                if (totalBytes > 0L && downloadedBytes != totalBytes) {
                    error("Incomplete download received.")
                }

                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }

                ServiceCompat.stopForeground(
                    this@UpdateDownloadService,
                    ServiceCompat.STOP_FOREGROUND_REMOVE,
                )
                NotificationManagerCompat.from(this@UpdateDownloadService).cancel(NOTIFICATION_ID)

                UpdateDownloadStateHolder.update(
                    UpdateDownloadState.ReadyToInstall(
                        version = resolvedVersion,
                        apkFilePath = targetFile.absolutePath,
                    ),
                )
                UpdateNotificationManager.showDownloadReadyNotification(
                    context = this@UpdateDownloadService,
                    version = resolvedVersion,
                    apkFile = targetFile,
                )
            } catch (_: CancellationException) {
                partFile.delete()
                UpdateDownloadStateHolder.update(UpdateDownloadState.Cancelled)
            } catch (e: Exception) {
                partFile.delete()
                val msg = e.message?.takeIf { it.isNotBlank() } ?: "Download failed"
                UpdateDownloadStateHolder.update(
                    UpdateDownloadState.Failed(
                        version = resolvedVersion,
                        message = msg,
                        downloadUrl = resolvedUrl,
                    ),
                )
                UpdateNotificationManager.showDownloadFailedNotification(
                    context = this@UpdateDownloadService,
                    version = resolvedVersion,
                    downloadUrl = resolvedUrl,
                    errorText = msg,
                )
            } finally {
                runCatching { activeConnection?.disconnect() }
                activeConnection = null
                ServiceCompat.stopForeground(
                    this@UpdateDownloadService,
                    ServiceCompat.STOP_FOREGROUND_REMOVE,
                )
                stopSelf(startId)
            }
        }
    }

    private fun openWithRedirects(initialUrl: String): HttpURLConnection {
        var currentUrl = initialUrl
        for (hop in 0 until 6) {
            val parsed = URL(currentUrl)
            val conn = (parsed.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 30_000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "M3Play")
                setRequestProperty("Accept", "application/octet-stream")
            }
            activeConnection = conn
            conn.connect()
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                code == HttpURLConnection.HTTP_MOVED_TEMP ||
                code == HttpURLConnection.HTTP_SEE_OTHER ||
                code == 307 ||
                code == 308
            ) {
                val location = conn.getHeaderField("Location")
                    ?: error("Redirect missing Location header")
                val nextUrl = URL(parsed, location).toString()
                conn.disconnect()
                if (!nextUrl.startsWith("https://")) {
                    error("Insecure redirect blocked")
                }
                currentUrl = nextUrl
                continue
            }
            return conn
        }
        error("Too many redirects while downloading update")
    }

    private fun buildProgressNotification(
        version: String,
        downloadedBytes: Long,
        totalBytes: Long,
        percent: Int,
    ): Notification {
        val indeterminate = totalBytes <= 0L
        val statusText = if (indeterminate) {
            if (downloadedBytes > 0L) {
                UpdateInstaller.formatBytes(downloadedBytes)
            } else {
                getString(R.string.update_downloading_preparing)
            }
        } else {
            "${UpdateInstaller.formatBytes(downloadedBytes)} / ${UpdateInstaller.formatBytes(totalBytes)} ($percent%)"
        }

        return NotificationCompat.Builder(this, UpdateNotificationManager.DOWNLOAD_CHANNEL_ID)
            .setSmallIcon(R.drawable.small_icon)
            .setContentTitle(getString(R.string.update_downloading_title) + " • v$version")
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, percent, indeterminate)
            .setContentIntent(UpdateNotificationManager.openUpdateScreenPendingIntent(this))
            .addAction(
                R.drawable.close,
                getString(R.string.cancel_button),
                createCancelPendingIntent(this),
            )
            .build()
    }

    private fun postProgressNotification(
        version: String,
        downloadedBytes: Long,
        totalBytes: Long,
        percent: Int,
    ) {
        if (!UpdateNotificationManager.canPostNotifications(this)) return
        runCatching {
            NotificationManagerCompat.from(this).notify(
                NOTIFICATION_ID,
                buildProgressNotification(version, downloadedBytes, totalBytes, percent),
            )
        }
    }

    private fun cancelActiveDownload(updateCancelledState: Boolean) {
        downloadJob?.cancel()
        downloadJob = null
        runCatching { activeConnection?.disconnect() }
        activeConnection = null
        UpdateInstaller.partFile(this).delete()
        if (updateCancelledState) {
            UpdateDownloadStateHolder.update(UpdateDownloadState.Cancelled)
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        cancelActiveDownload(updateCancelledState = false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    override fun onDestroy() {
        cancelActiveDownload(updateCancelledState = false)
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START_DOWNLOAD = "com.j.m3play.action.START_UPDATE_DOWNLOAD"
        const val ACTION_CANCEL_DOWNLOAD = "com.j.m3play.action.CANCEL_UPDATE_DOWNLOAD"
        const val EXTRA_VERSION = "extra_version"
        const val EXTRA_URL = "extra_url"
        const val NOTIFICATION_ID = 9998
        private const val REQ_DOWNLOAD = 1002
        private const val REQ_CANCEL = 1003

        fun startDownload(
            context: Context,
            version: String,
            downloadUrl: String? = null,
        ) {
            val intent = Intent(context, UpdateDownloadService::class.java).apply {
                action = ACTION_START_DOWNLOAD
                putExtra(EXTRA_VERSION, version)
                if (!downloadUrl.isNullOrBlank()) {
                    putExtra(EXTRA_URL, downloadUrl)
                }
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun cancelDownload(context: Context) {
            val intent = Intent(context, UpdateDownloadService::class.java).apply {
                action = ACTION_CANCEL_DOWNLOAD
            }
            runCatching { context.startService(intent) }
        }

        fun createDownloadPendingIntent(
            context: Context,
            version: String,
            downloadUrl: String? = null,
        ): PendingIntent {
            val intent = Intent(context, UpdateDownloadService::class.java).apply {
                action = ACTION_START_DOWNLOAD
                putExtra(EXTRA_VERSION, version)
                if (!downloadUrl.isNullOrBlank()) {
                    putExtra(EXTRA_URL, downloadUrl)
                }
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                PendingIntent.getForegroundService(context, REQ_DOWNLOAD, intent, flags)
            } else {
                PendingIntent.getService(context, REQ_DOWNLOAD, intent, flags)
            }
        }

        fun createCancelPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, UpdateDownloadService::class.java).apply {
                action = ACTION_CANCEL_DOWNLOAD
            }
            return PendingIntent.getService(
                context,
                REQ_CANCEL,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}

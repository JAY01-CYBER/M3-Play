package com.j.m3play.utils

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class UpdateDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return

        val downloadId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
        if (downloadId == -1L) return

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val trackedId = prefs.getLong(KEY_PENDING_DOWNLOAD_ID, -1L)
        if (trackedId == -1L || downloadId != trackedId) return
        prefs.edit().remove(KEY_PENDING_DOWNLOAD_ID).apply()

        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            ?: return

        val query = DownloadManager.Query().setFilterById(downloadId)
        val isSuccess = manager.query(query)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use false
            val statusIndex = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
            if (statusIndex < 0) return@use false
            cursor.getInt(statusIndex) == DownloadManager.STATUS_SUCCESSFUL
        } ?: false
        if (!isSuccess) return

        val apkUri = manager.getUriForDownloadedFile(downloadId) ?: return

        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        runCatching {
            context.startActivity(installIntent)
        }
    }

    companion object {
        private const val PREFS_NAME = "m3play_updater"
        private const val KEY_PENDING_DOWNLOAD_ID = "pending_download_id"

        fun trackDownloadId(context: Context, downloadId: Long) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_PENDING_DOWNLOAD_ID, downloadId)
                .apply()
        }
    }
}

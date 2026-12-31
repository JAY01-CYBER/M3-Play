/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import com.j.m3play.playback.MusicService
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@EntryPoint
@InstallIn(SingletonComponent::class)
interface M3WidgetEntryPoint {
    fun widgetManager(): M3PlayWidgetManager
}

class M3PlayWidgetReceiver : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        refreshWidgetsDirectly(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        refreshWidgetsDirectly(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        refreshWidgetsDirectly(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_PLAY_PAUSE, ACTION_NEXT, ACTION_PREVIOUS, ACTION_LIKE -> {
                forwardWidgetActionToService(context, intent)
            }
            ACTION_UPDATE_WIDGET -> refreshWidgetsDirectly(context)
        }
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.j.m3play.widget.PLAY_PAUSE"
        const val ACTION_NEXT = "com.j.m3play.widget.NEXT"
        const val ACTION_PREVIOUS = "com.j.m3play.widget.PREVIOUS"
        const val ACTION_LIKE = "com.j.m3play.widget.LIKE"
        const val ACTION_UPDATE_WIDGET = "com.j.m3play.widget.UPDATE_WIDGET"
    }
}

private val widgetReceiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

internal fun BroadcastReceiver.refreshWidgetsDirectly(context: Context) {
    val pendingResult = runCatching { goAsync() }.getOrNull()
    val appCtx = context.applicationContext
    widgetReceiverScope.launch {
        try {
            val manager = EntryPointAccessors
                .fromApplication(appCtx, M3WidgetEntryPoint::class.java)
                .widgetManager()
            manager.refreshNowSuspend()
        } catch (_: Throwable) {
            // Keep receiver crash-safe
        } finally {
            runCatching { pendingResult?.finish() }
        }
    }
    triggerServiceUpdate(appCtx)
}

internal fun triggerServiceUpdate(context: Context) {
    val intent = Intent(context, MusicService::class.java).apply {
        action = M3PlayWidgetReceiver.ACTION_UPDATE_WIDGET
    }
    runCatching { context.startService(intent) }
}

internal fun forwardWidgetActionToService(context: Context, sourceIntent: Intent) {
    val serviceIntent = Intent(context, MusicService::class.java).apply {
        action = sourceIntent.action
        putExtras(sourceIntent)
    }
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(serviceIntent)
        } else {
            context.startService(serviceIntent)
        }
    }.onFailure {
        runCatching { context.startService(serviceIntent) }
    }
}

/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle

class M3PlaylistWidgetReceiver : AppWidgetProvider() {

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
            ACTION_PLAY_PLAYLIST,
            M3PlayWidgetReceiver.ACTION_PLAY_PAUSE,
            M3PlayWidgetReceiver.ACTION_NEXT,
            M3PlayWidgetReceiver.ACTION_PREVIOUS,
            -> forwardWidgetActionToService(context, intent)
        }
    }

    companion object {
        const val ACTION_PLAY_PLAYLIST = "com.j.m3play.widget.PLAY_PLAYLIST"
        const val EXTRA_TARGET_TYPE = "widget_target_type"
        const val EXTRA_PLAYLIST_ID = "widget_playlist_id"
        const val EXTRA_PLAYLIST_TITLE = "widget_playlist_title"

        const val TARGET_LIKED = "LIKED"
        const val TARGET_QUICK_MIX = "QUICK_MIX"
        const val TARGET_LOCAL_PLAYLIST = "LOCAL_PLAYLIST"
    }
}

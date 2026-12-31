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

class M3VinylWidgetReceiver : AppWidgetProvider() {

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
            ACTION_PLAY_PAUSE, ACTION_LIKE, ACTION_NEXT, ACTION_PREVIOUS -> {
                forwardWidgetActionToService(context, intent)
            }
        }
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.j.m3play.widget.ACTION_PLAY_PAUSE"
        const val ACTION_LIKE = "com.j.m3play.widget.ACTION_LIKE"
        const val ACTION_NEXT = M3PlayWidgetReceiver.ACTION_NEXT
        const val ACTION_PREVIOUS = M3PlayWidgetReceiver.ACTION_PREVIOUS
    }
}

/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.ui.player

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

@androidx.annotation.OptIn(UnstableApi::class)
object CanvasCacheManager {
    private const val CACHE_DIR_NAME = "canvas_video_cache_v2"
    private const val MAX_CACHE_BYTES = 64L * 1024L * 1024L

    @Volatile
    private var simpleCache: SimpleCache? = null

    private val defaultOkHttp by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    fun getVideoCache(context: Context): SimpleCache {
        simpleCache?.let { return it }
        return synchronized(this) {
            simpleCache ?: run {
                val appCtx = context.applicationContext
                val dir = File(appCtx.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }
                SimpleCache(
                    dir,
                    LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES),
                    StandaloneDatabaseProvider(appCtx),
                ).also { simpleCache = it }
            }
        }
    }

    fun getUpstreamDataSourceFactory(
        context: Context,
        okHttpClient: OkHttpClient = defaultOkHttp,
    ): DataSource.Factory {
        val okHttpFactory = OkHttpDataSource.Factory(okHttpClient)
        return DefaultDataSource.Factory(context.applicationContext, okHttpFactory)
    }

    fun getMediaSourceFactory(
        context: Context,
        okHttpClient: OkHttpClient = defaultOkHttp,
    ): DefaultMediaSourceFactory {
        val cache = getVideoCache(context)
        val cacheFactory = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(getUpstreamDataSourceFactory(context, okHttpClient))
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        return DefaultMediaSourceFactory(cacheFactory)
    }
}

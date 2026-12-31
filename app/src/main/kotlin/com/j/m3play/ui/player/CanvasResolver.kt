/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.ui.player

import android.content.Context
import com.j.m3play.canvas.CanvasArtwork
import com.j.m3play.canvas.TidalCanvasProvider
import com.j.m3play.constants.ArtworkSource
import com.j.m3play.spotify.CanvasLookupUnavailable
import com.j.m3play.spotify.SpotifyCanvasProvider
import com.j.m3play.spotify.SpotifySession
import com.j.m3play.utils.ArtworkFetchConfig
import com.j.m3play.utils.MetrolistArtworkService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Collections

object CanvasResolver {
    private const val DEFINITIVE_MISS_LIMIT = 512
    private const val DEFINITIVE_MISS_TTL_MS = 15L * 60L * 1000L

    private val definitiveMisses = Collections.synchronizedMap(LinkedHashMap<String, Long>())

    fun wasDefinitiveMiss(cacheKey: String): Boolean {
        val expiresAt = synchronized(definitiveMisses) { definitiveMisses[cacheKey] } ?: return false
        if (expiresAt > System.currentTimeMillis()) return true
        synchronized(definitiveMisses) { definitiveMisses.remove(cacheKey) }
        return false
    }

    private fun markDefinitiveMiss(cacheKey: String) {
        if (cacheKey.isBlank()) return
        synchronized(definitiveMisses) {
            if (definitiveMisses.size >= DEFINITIVE_MISS_LIMIT) definitiveMisses.clear()
            definitiveMisses[cacheKey] = System.currentTimeMillis() + DEFINITIVE_MISS_TTL_MS
        }
    }

    fun clearMissCache() {
        synchronized(definitiveMisses) { definitiveMisses.clear() }
    }

    private data class ProviderOutcome(
        val rank: Int,
        val artwork: CanvasArtwork?,
        val failed: Boolean,
    )

    suspend fun resolveNonYouTubeParallel(
        context: Context,
        mediaId: String,
        cleanTitle: String,
        cleanArtist: String,
        rawArtist: String,
        cleanAlbum: String,
        preferTall: Boolean,
        config: ArtworkFetchConfig,
    ): CanvasArtwork? = withContext(Dispatchers.IO) {
        if (cleanTitle.isBlank() || cleanArtist.isBlank()) return@withContext null

        val nonYtOrder = config.sourceOrder.filter {
            it in config.enabledSources && it != ArtworkSource.YOUTUBE_VIDEO
        }
        if (nonYtOrder.isEmpty()) return@withContext null

        val missKey = "$mediaId|${nonYtOrder.joinToString(",") { it.name }}|$preferTall"
        if (wasDefinitiveMiss(missKey)) return@withContext null

        val spotifyEnabled = ArtworkSource.SPOTIFY_CANVAS in nonYtOrder
        val appleEnabled = ArtworkSource.APPLE_MUSIC in nonYtOrder
        val spotifyFirst = nonYtOrder.firstOrNull() == ArtworkSource.SPOTIFY_CANVAS

        if (spotifyEnabled) {
            SpotifySession.warmUp(context)
        }

        val spotifyRank = if (spotifyFirst) 0 else 1
        val appleRank = if (spotifyFirst) 1 else 0
        val tidalRank = 2

        val tasks = mutableListOf<Pair<Int, suspend () -> CanvasArtwork?>>()

        if (spotifyEnabled) {
            tasks += spotifyRank to {
                val creds = SpotifySession.canvasCredentials(context, allowHarvest = false)
                if (creds == null) {
                    null
                } else {
                    SpotifyCanvasProvider.getBySongArtist(
                        song = cleanTitle,
                        artist = cleanArtist,
                        accessToken = creds.accessToken,
                        clientToken = creds.clientToken,
                    )
                }
            }
            tasks += spotifyRank to {
                MetrolistArtworkService.fetchExistingSpotifyCanvas(
                    title = cleanTitle,
                    artist = cleanArtist,
                    album = cleanAlbum,
                    rawArtist = rawArtist,
                )
            }
        }

        if (appleEnabled) {
            tasks += appleRank to {
                MetrolistArtworkService.fetchExistingAppleAndMonochromeCanvas(
                    song = cleanTitle,
                    artist = cleanArtist,
                    album = cleanAlbum,
                    preferTall = preferTall,
                    resolution = config.animatedCoverResolution,
                )
            }
        }

        if (appleEnabled || config.animatedCoversEnabled || spotifyEnabled) {
            tasks += tidalRank to {
                TidalCanvasProvider.getBySongArtist(
                    song = cleanTitle,
                    artist = cleanArtist,
                    album = cleanAlbum.ifBlank { null },
                )
            }
        }

        if (tasks.isEmpty()) return@withContext null

        val bestResult = coroutineScope {
            val channel = Channel<ProviderOutcome>(tasks.size)
            val jobs = tasks.map { (rank, fetcher) ->
                launch {
                    val outcome = try {
                        val raw = fetcher()
                        val accepted = verifyArtwork(raw, cleanTitle, cleanArtist, cleanAlbum)
                        ProviderOutcome(rank = rank, artwork = accepted, failed = false)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: CanvasLookupUnavailable) {
                        ProviderOutcome(rank = rank, artwork = null, failed = true)
                    } catch (_: Exception) {
                        ProviderOutcome(rank = rank, artwork = null, failed = true)
                    }
                    channel.send(outcome)
                }
            }

            val topRank = tasks.minOf { it.first }
            var topPending = tasks.count { it.first == topRank }
            var best: ProviderOutcome? = null
            var anyFailed = false

            try {
                repeat(tasks.size) {
                    val ans = channel.receive()
                    if (ans.failed) anyFailed = true
                    if (ans.rank == topRank) topPending--

                    if (ans.artwork != null) {
                        if (best == null || ans.rank < best!!.rank) {
                            best = ans
                        }
                        if (best!!.rank == topRank || topPending <= 0) {
                            return@coroutineScope best!!.artwork
                        }
                    } else if (topPending <= 0 && best != null) {
                        return@coroutineScope best!!.artwork
                    }
                }
            } finally {
                jobs.forEach { it.cancel() }
                channel.close()
            }

            if (best == null && !anyFailed) {
                markDefinitiveMiss(missKey)
            }
            best?.artwork
        }

        bestResult?.preferredAnimationUrl?.takeIf { it.isNotBlank() }?.let { url ->
            CanvasPrefetcher.warmUrl(context, url, allowMetered = !config.disableOnMobileData)
        }
        bestResult
    }

    private fun verifyArtwork(
        artwork: CanvasArtwork?,
        cleanTitle: String,
        cleanArtist: String,
        cleanAlbum: String,
    ): CanvasArtwork? {
        if (artwork == null) return null
        val url = artwork.preferredAnimationUrl?.takeIf { it.isNotBlank() } ?: return null
        if (CanvasVerifier.health(url) == CanvasUrlHealth.UNPLAYABLE) return null
        val match = CanvasVerifier.match(
            songTitle = cleanTitle,
            artistName = cleanArtist,
            answerTitle = artwork.name,
            answerArtist = artwork.artist,
            alternativeTitle = cleanAlbum.ifBlank { null },
        )
        return if (match == CanvasMatch.MISMATCH) null else artwork
    }
}

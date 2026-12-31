/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

/*
 * M3Play Utility Module
 *
 * Internal helper functions
 * Signature: M3PLAY::UTILITY::V1
 */

package com.j.m3play.utils

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Job

import com.j.m3play.constants.LastFMUseSendLikes
import com.j.m3play.lastfm.LastFM

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import com.j.m3play.constants.InnerTubeCookieKey
import com.j.m3play.constants.SelectedYtmPlaylistsKey
import com.j.m3play.constants.YtmSyncKey
import com.j.m3play.innertube.YouTube
import com.j.m3play.innertube.models.AlbumItem
import com.j.m3play.innertube.models.ArtistItem
import com.j.m3play.innertube.models.PlaylistItem
import com.j.m3play.innertube.models.SongItem
import com.j.m3play.innertube.utils.completed
import com.j.m3play.innertube.utils.parseCookieString
import com.j.m3play.db.MusicDatabase
import com.j.m3play.db.entities.ArtistEntity
import com.j.m3play.db.entities.PlaylistEntity
import com.j.m3play.db.entities.PlaylistSongMap
import com.j.m3play.db.entities.SongEntity
import com.j.m3play.models.toMediaMetadata
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import timber.log.Timber
import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SyncUtils @Inject constructor(
    private val database: MusicDatabase,
    @ApplicationContext private val context: Context,
) {
    private val syncScope = CoroutineScope(Dispatchers.IO)
    private val syncEnabled = MutableStateFlow(true)
    private val syncGeneration = AtomicLong(0L)
    
    private val syncMutex = Mutex()
    private val playlistSyncMutex = Mutex()
    private val perPlaylistMutexes = ConcurrentHashMap<String, Mutex>()
    private val playlistFetchSemaphore = Semaphore(4)
    private val dbWriteSemaphore = Semaphore(2)
    private val isSyncing = AtomicBoolean(false)

    init {
        syncScope.launch {
            context.dataStore.data
                .map { it[YtmSyncKey] ?: true }
                .distinctUntilChanged()
                .collect { enabled ->
                    syncEnabled.value = enabled
                    if (!enabled) {
                        syncGeneration.incrementAndGet()
                    }
                }
        }
    }
    
    suspend fun performFullSync() = withContext(Dispatchers.IO) {
        if (!isSyncing.compareAndSet(false, true)) {
            Timber.d("Sync already in progress, skipping")
            return@withContext
        }
        
        try {
            syncMutex.withLock {
                if (!isLoggedIn()) {
                    Timber.w("Skipping full sync - user not logged in")
                    return@withLock
                }
                if (!isYtmSyncEnabled()) {
                    Timber.w("Skipping full sync - sync disabled")
                    return@withLock
                }
                
                supervisorScope {
                    listOf(
                        async { syncSavedPlaylists() },
                        async { syncLikedSongs() },
                        async { syncLibrarySongs() },
                        async { syncLikedAlbums() },
                        async { syncArtistsSubscriptions() },
                    ).awaitAll()

                    syncAutoSyncPlaylists()
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Error during full sync")
        } finally {
            isSyncing.set(false)
        }
    }
    
    suspend fun cleanupDuplicatePlaylists() = withContext(Dispatchers.IO) {
        try {
            val allPlaylists = database.playlistsByNameAsc().first()
            val browseIdGroups = allPlaylists
                .filter { !it.playlist.browseId.isNullOrBlank() }
                .groupBy { it.playlist.browseId!!.removePrefix("VL") }
            
            for ((browseId, playlists) in browseIdGroups) {
                if (playlists.size > 1) {
                    Timber.w("Found ${playlists.size} duplicate playlists for browseId: $browseId")
                    val toKeep = playlists.maxByOrNull { it.songCount }
                        ?: playlists.first()
                    
                    playlists.filter { it.id != toKeep.id }.forEach { duplicate ->
                        Timber.d("Removing duplicate playlist: ${duplicate.playlist.name} (${duplicate.id})")
                        database.clearPlaylist(duplicate.id)
                        database.delete(duplicate.playlist)
                    }
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Error cleaning up duplicate playlists")
        }
    }
    
    /**
     * Check if user is properly logged in with a valid SAPISID cookie
     */
    private suspend fun isLoggedIn(): Boolean {
        val cookie = context.dataStore.data
            .map { it[InnerTubeCookieKey] }
            .first()
        return cookie?.let { "SAPISID" in parseCookieString(it) } ?: false
    }

    private suspend fun isYtmSyncEnabled(): Boolean {
        val enabled =
            context.dataStore.data
            .map { it[YtmSyncKey] ?: true }
            .first()
        syncEnabled.value = enabled
        if (!enabled) {
            syncGeneration.incrementAndGet()
        }
        return enabled
    }

    private fun isSyncStillEnabled(gen: Long): Boolean {
        return syncEnabled.value && syncGeneration.get() == gen
    }

    fun likeSong(s: SongEntity) {
        syncScope.launch {
            if (isLoggedIn() && isYtmSyncEnabled()) {
                val gen = syncGeneration.get()
                if (isSyncStillEnabled(gen)) {
                    YouTube.likeVideo(s.id, s.liked)
                }
            } else {
                Timber.w("Skipping YouTube likeSong - not logged in or sync disabled")
            }

            val lastfmSendLikes = context.dataStore.data
                .map { it[LastFMUseSendLikes] ?: false }
                .first()
            if (lastfmSendLikes && !LastFM.sessionKey.isNullOrBlank()) {
                try {
                    val dbSong = database.song(s.id).firstOrNull()
                    val artistName = dbSong?.artists?.joinToString { a -> a.name }.orEmpty()
                    if (artistName.isNotBlank()) {
                        LastFM.setLoveStatus(
                            artist = artistName,
                            track = s.title,
                            love = s.liked,
                        )
                    }
                } catch (e: Exception) {
                    Timber.e(e, "Failed to update LastFM love status")
                }
            }
        }
    }

    suspend fun syncLikedSongs() = coroutineScope {
        if (!isLoggedIn()) {
            Timber.w("Skipping syncLikedSongs - user not logged in")
            return@coroutineScope
        }
        if (!isYtmSyncEnabled()) {
            Timber.w("Skipping syncLikedSongs - sync disabled")
            return@coroutineScope
        }
        val gen = syncGeneration.get()
        YouTube.playlist("LM").completed().onSuccess { page ->
            if (!isSyncStillEnabled(gen)) return@onSuccess
            val remoteSongs = page.songs.orEmpty()
            if (remoteSongs.isEmpty()) {
                Timber.w("syncLikedSongs: Remote playlist is empty")
                return@onSuccess
            }
            val baseTimestamp = LocalDateTime.now()

            remoteSongs.forEachIndexed { index, song ->
                val timestamp = likedSongTimestamp(baseTimestamp, index)
                launch {
                    if (!isSyncStillEnabled(gen)) return@launch
                    dbWriteSemaphore.withPermit {
                        if (!isSyncStillEnabled(gen)) return@withPermit
                        val dbSong = database.song(song.id).firstOrNull()
                        database.withTransaction {
                            if (!isSyncStillEnabled(gen)) return@withTransaction
                            if (dbSong == null) {
                                insert(song.toMediaMetadata()) { it.copy(liked = true, likedDate = timestamp) }
                            } else if (!dbSong.song.liked || dbSong.song.likedDate != timestamp) {
                                update(dbSong.song.copy(liked = true, likedDate = timestamp))
                            }
                        }
                    }
                }
            }
        }.onFailure { e ->
            Timber.e(e, "syncLikedSongs: Failed to sync liked songs")
        }
    }

    suspend fun syncLibrarySongs() = coroutineScope {
        if (!isLoggedIn()) {
            Timber.w("Skipping syncLibrarySongs - user not logged in")
            return@coroutineScope
        }
        if (!isYtmSyncEnabled()) {
            Timber.w("Skipping syncLibrarySongs - sync disabled")
            return@coroutineScope
        }
        val gen = syncGeneration.get()
        YouTube.library("FEmusic_liked_videos").completed().onSuccess { page ->
            if (!isSyncStillEnabled(gen)) return@onSuccess
            val remoteSongs = page.items.filterIsInstance<SongItem>().reversed()
            if (remoteSongs.isEmpty()) {
                Timber.w("syncLibrarySongs: Remote library is empty")
                return@onSuccess
            }
            val remoteIds = remoteSongs.map { it.id }.toSet()
            val localSongs = database.songsByNameAsc().first()

            if (!isSyncStillEnabled(gen)) return@onSuccess
            localSongs.filterNot { it.id in remoteIds }
                .forEach { database.update(it.song.copy(inLibrary = null)) }

            remoteSongs.forEach { song ->
                launch {
                    if (!isSyncStillEnabled(gen)) return@launch
                    dbWriteSemaphore.withPermit {
                        if (!isSyncStillEnabled(gen)) return@withPermit
                        val dbSong = database.song(song.id).firstOrNull()
                        database.withTransaction {
                            if (!isSyncStillEnabled(gen)) return@withTransaction
                            if (dbSong == null) {
                                insert(song.toMediaMetadata()) { it.toggleLibrary() }
                            } else if (dbSong.song.inLibrary == null) {
                                update(dbSong.song.toggleLibrary())
                            }
                        }
                    }
                }
            }
        }.onFailure { e ->
            Timber.e(e, "syncLibrarySongs: Failed to sync library songs")
        }
    }

    suspend fun syncLikedAlbums() = coroutineScope {
        if (!isLoggedIn()) {
            Timber.w("Skipping syncLikedAlbums - user not logged in")
            return@coroutineScope
        }
        if (!isYtmSyncEnabled()) {
            Timber.w("Skipping syncLikedAlbums - sync disabled")
            return@coroutineScope
        }
        val gen = syncGeneration.get()
        YouTube.library("FEmusic_liked_albums").completed().onSuccess { page ->
            if (!isSyncStillEnabled(gen)) return@onSuccess
            val remoteAlbums = page.items.filterIsInstance<AlbumItem>().reversed()
            if (remoteAlbums.isEmpty()) {
                Timber.w("syncLikedAlbums: No liked albums found")
                return@onSuccess
            }
            val remoteIds = remoteAlbums.map { it.id }.toSet()
            val localAlbums = database.albumsLikedByNameAsc().first()

            if (!isSyncStillEnabled(gen)) return@onSuccess
            localAlbums.filterNot { it.id in remoteIds }
                .forEach { database.update(it.album.localToggleLike()) }

            remoteAlbums.forEach { album ->
                launch {
                    if (!isSyncStillEnabled(gen)) return@launch
                    dbWriteSemaphore.withPermit {
                        if (!isSyncStillEnabled(gen)) return@withPermit
                        val dbAlbum = database.album(album.id).firstOrNull()
                        YouTube.album(album.browseId).onSuccess { albumPage ->
                            if (!isSyncStillEnabled(gen)) return@onSuccess
                            if (dbAlbum == null) {
                                try {
                                    database.insert(albumPage)
                                    database.album(album.id).firstOrNull()?.let { newDbAlbum ->
                                        database.update(newDbAlbum.album.localToggleLike())
                                    }
                                } catch (e: Exception) {
                                    Timber.w("syncLikedAlbums: Failed to insert album ${album.id}", e)
                                }
                            } else if (dbAlbum.album.bookmarkedAt == null) {
                                database.update(dbAlbum.album.localToggleLike())
                            }
                        }.onFailure { e ->
                            Timber.w("syncLikedAlbums: Failed to fetch album ${album.id}", e)
                        }
                    }
                }
            }
        }.onFailure { e ->
            Timber.e(e, "syncLikedAlbums: Failed to sync liked albums")
        }
    }

    suspend fun syncArtistsSubscriptions() = coroutineScope {
        if (!isLoggedIn()) {
            Timber.w("Skipping syncArtistsSubscriptions - user not logged in")
            return@coroutineScope
        }
        if (!isYtmSyncEnabled()) {
            Timber.w("Skipping syncArtistsSubscriptions - sync disabled")
            return@coroutineScope
        }
        val gen = syncGeneration.get()
        YouTube.library("FEmusic_library_corpus_artists").completed().onSuccess { page ->
            if (!isSyncStillEnabled(gen)) return@onSuccess
            val remoteArtists = page.items.filterIsInstance<ArtistItem>()
            if (remoteArtists.isEmpty()) {
                Timber.w("syncArtistsSubscriptions: No artist subscriptions found")
                return@onSuccess
            }
            val remoteIds = remoteArtists.map { it.id }.toSet()
            val localArtists = database.artistsBookmarkedByNameAsc().first()

            if (!isSyncStillEnabled(gen)) return@onSuccess
            localArtists.filterNot { it.id in remoteIds }
                .forEach { database.update(it.artist.localToggleLike()) }

            remoteArtists.forEach { artist ->
                launch {
                    if (!isSyncStillEnabled(gen)) return@launch
                    dbWriteSemaphore.withPermit {
                        if (!isSyncStillEnabled(gen)) return@withPermit
                        val dbArtist = database.artist(artist.id).firstOrNull()
                        database.withTransaction {
                            if (!isSyncStillEnabled(gen)) return@withTransaction
                            if (dbArtist == null) {
                                insert(
                                    ArtistEntity(
                                        id = artist.id,
                                        name = artist.title,
                                        thumbnailUrl = artist.thumbnail,
                                        channelId = artist.channelId,
                                    )
                                )
                            } else {
                                val existing = dbArtist.artist
                                if (existing.name != artist.title || existing.thumbnailUrl != artist.thumbnail || existing.channelId != artist.channelId) {
                                    update(
                                        existing.copy(
                                            name = artist.title,
                                            thumbnailUrl = artist.thumbnail,
                                            channelId = artist.channelId,
                                            lastUpdateTime = java.time.LocalDateTime.now()
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }.onFailure { e ->
            Timber.e(e, "syncArtistsSubscriptions: Failed to sync artist subscriptions")
        }
    }

    suspend fun syncSavedPlaylists() = playlistSyncMutex.withLock {
        if (!isLoggedIn()) {
            Timber.w("Skipping syncSavedPlaylists - user not logged in")
            return@withLock
        }
        if (!isYtmSyncEnabled()) {
            Timber.w("Skipping syncSavedPlaylists - sync disabled")
            return@withLock
        }
        val gen = syncGeneration.get()
        
        YouTube.library("FEmusic_liked_playlists").completed().onSuccess { page ->
            if (!isSyncStillEnabled(gen)) return@onSuccess
            val remotePlaylists = page.items.filterIsInstance<PlaylistItem>()
                .filterNot { it.id == "LM" || it.id == "SE" }
                .reversed()

            if (remotePlaylists.isEmpty()) {
                Timber.w("syncSavedPlaylists: No playlists found")
                return@onSuccess
            }

            val selectedCsv = context.dataStore[SelectedYtmPlaylistsKey] ?: ""
            val selectedIds = selectedCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

            val localPlaylists = database.playlistsByNameAsc().first()
            if (!isSyncStillEnabled(gen)) return@onSuccess

            val now = LocalDateTime.now()
            val remoteLikedIds = remotePlaylists.map { it.id }.toSet()

            localPlaylists
                .asSequence()
                .map { it.playlist }
                .filter { it.browseId != null }
                .filter { it.browseId !in remoteLikedIds }
                .forEach { database.update(it.copy(bookmarkedAt = null, lastUpdateTime = now)) }

            val localByBrowseId = localPlaylists
                .filter { !it.playlist.browseId.isNullOrBlank() }
                .associateBy { it.playlist.browseId!!.removePrefix("VL") }

            val localPlaylistIdByBrowseId = HashMap<String, String>(remotePlaylists.size)
            database.withTransaction {
                for (playlist in remotePlaylists) {
                    if (!isSyncStillEnabled(gen)) return@withTransaction
                    try {
                        val existingPlaylist = localByBrowseId[playlist.id.removePrefix("VL")]
                        if (existingPlaylist == null) {
                            val playlistEntity = PlaylistEntity(
                                name = playlist.title,
                                browseId = playlist.id,
                                thumbnailUrl = playlist.thumbnail,
                                isEditable = playlist.isEditable,
                                bookmarkedAt = now,
                                remoteSongCount = playlist.songCountText?.let { Regex("""\d+""").find(it)?.value?.toIntOrNull() },
                                playEndpointParams = playlist.playEndpoint?.params,
                                shuffleEndpointParams = playlist.shuffleEndpoint?.params,
                                radioEndpointParams = playlist.radioEndpoint?.params
                            )
                            database.insert(playlistEntity)
                            localPlaylistIdByBrowseId[playlist.id] = playlistEntity.id
                        } else {
                            val baseEntity = existingPlaylist.playlist
                            val likedEntity = if (baseEntity.bookmarkedAt == null) {
                                baseEntity.copy(bookmarkedAt = now, lastUpdateTime = now)
                            } else {
                                baseEntity
                            }
                            database.update(likedEntity, playlist)
                            localPlaylistIdByBrowseId[playlist.id] = likedEntity.id
                        }
                    } catch (e: Exception) {
                        Timber.e(e, "syncSavedPlaylists: Failed to upsert playlist ${playlist.title}")
                    }
                }
            }

            val playlistsToSync =
                if (selectedIds.isNotEmpty()) remotePlaylists.filter { it.id in selectedIds } else remotePlaylists
            if (selectedIds.isNotEmpty() && playlistsToSync.isEmpty()) {
                Timber.w("syncSavedPlaylists: Selected playlists not found in remote library; skipping song sync (selected=${selectedIds.size}, remote=${remotePlaylists.size})")
            }

            coroutineScope {
                playlistsToSync.map { playlist ->
                    async {
                        if (!isSyncStillEnabled(gen)) return@async
                        playlistFetchSemaphore.withPermit {
                            if (!isSyncStillEnabled(gen)) return@withPermit
                            try {
                                val playlistId = localPlaylistIdByBrowseId[playlist.id]
                                    ?: database.playlistByBrowseId(playlist.id).firstOrNull()?.playlist?.id
                                    ?: return@withPermit
                                syncPlaylist(playlist.id, playlistId)
                            } catch (e: Exception) {
                                Timber.e(e, "Failed to sync playlist ${playlist.title}")
                            }
                        }
                    }
                }.awaitAll()
            }
        }.onFailure { e ->
            Timber.e(e, "syncSavedPlaylists: Failed to fetch playlists from YouTube")
        }
    }

    suspend fun syncAutoSyncPlaylists() = coroutineScope {
        if (!isLoggedIn()) {
            Timber.w("Skipping syncAutoSyncPlaylists - user not logged in")
            return@coroutineScope
        }
        if (!isYtmSyncEnabled()) {
            Timber.w("Skipping syncAutoSyncPlaylists - sync disabled")
            return@coroutineScope
        }
        val gen = syncGeneration.get()
        val autoSyncPlaylists = try {
            database.playlistsByNameAsc().first()
                .filter { it.playlist.isAutoSync && it.playlist.browseId != null }
        } catch (e: Exception) {
            Timber.e(e, "syncAutoSyncPlaylists: Failed to fetch auto-sync playlists")
            return@coroutineScope
        }

        Timber.d("syncAutoSyncPlaylists: Found ${autoSyncPlaylists.size} playlists to sync")

        autoSyncPlaylists.forEach { playlist ->
            launch {
                if (!isSyncStillEnabled(gen)) return@launch
                try {
                    playlistFetchSemaphore.withPermit {
                        if (!isSyncStillEnabled(gen)) return@withPermit
                        val browseId = playlist.playlist.browseId ?: run {
                            Timber.w("syncAutoSyncPlaylists: browseId is null for playlist ${playlist.playlist.name}")
                            return@withPermit
                        }
                        syncPlaylist(browseId, playlist.playlist.id)
                    }
                } catch (e: Exception) {
                    Timber.e(e, "Failed to sync playlist ${playlist.playlist.name}")
                }
            }
        }
    }

    suspend fun syncPlaylistNow(browseId: String, playlistId: String) {
        syncPlaylist(browseId, playlistId)
    }

    private suspend fun syncPlaylist(browseId: String, playlistId: String) {
        val playlistLock = perPlaylistMutexes.computeIfAbsent(playlistId) { Mutex() }
        playlistLock.withLock {
            syncPlaylistLocked(browseId, playlistId)
        }
    }

    private suspend fun syncPlaylistLocked(browseId: String, playlistId: String) = coroutineScope {
        if (!isYtmSyncEnabled()) {
            Timber.w("syncPlaylist: Skipping - sync disabled")
            return@coroutineScope
        }
        val gen = syncGeneration.get()
        if (!isSyncStillEnabled(gen)) return@coroutineScope
        PlaylistSyncCoordinator.awaitPendingSync(browseId)
        Timber.d("syncPlaylist: Starting sync for browseId=$browseId, playlistId=$playlistId")
        
        YouTube.playlist(browseId).completed().onSuccess { page ->
            if (!isSyncStillEnabled(gen)) return@onSuccess
            val songs = page.songs.orEmpty().map(SongItem::toMediaMetadata)
            Timber.d("syncPlaylist: Fetched ${songs.size} songs from remote")

            if (songs.isEmpty()) {
                Timber.w("syncPlaylist: Remote playlist is empty, skipping sync")
                return@onSuccess
            }

            val remoteIds = songs.mapNotNull { it.id }
            if (remoteIds.isEmpty()) {
                Timber.w("syncPlaylist: No valid song IDs found, skipping sync")
                return@onSuccess
            }

            val localIds = try {
                database.playlistSongs(playlistId).first()
                    .sortedBy { it.map.position }
                    .map { it.song.id }
            } catch (e: Exception) {
                Timber.w("syncPlaylist: Failed to fetch local songs", e)
                emptyList()
            }

            if (remoteIds == localIds) {
                Timber.d("syncPlaylist: Local and remote are in sync, no changes needed")
                return@onSuccess
            }

            Timber.d("syncPlaylist: Updating local playlist (remote: ${remoteIds.size}, local: ${localIds.size})")

            try {
                val existingSongIds = remoteIds
                    .distinct()
                    .chunked(400)
                    .flatMap { chunk -> database.getSongsByIds(chunk).map { it.song.id } }
                    .toHashSet()

                database.withTransaction {
                    if (!isSyncStillEnabled(gen)) return@withTransaction
                    database.clearPlaylist(playlistId)
                    songs.forEachIndexed { idx, song ->
                        if (!isSyncStillEnabled(gen)) return@withTransaction
                        if (song.id == null) return@forEachIndexed
                        if (song.id !in existingSongIds) {
                            database.insert(song)
                            existingSongIds.add(song.id)
                        }
                        database.insert(
                            PlaylistSongMap(
                                songId = song.id,
                                playlistId = playlistId,
                                position = idx,
                                setVideoId = song.setVideoId
                            )
                        )
                    }
                }
                Timber.d("syncPlaylist: Successfully synced playlist")
            } catch (e: Exception) {
                Timber.e(e, "syncPlaylist: Error during database transaction")
            }
        }.onFailure { e ->
            Timber.e(e, "syncPlaylist: Failed to fetch playlist from YouTube")
        }
    }
}

internal fun likedSongTimestamp(baseTimestamp: LocalDateTime, index: Int): LocalDateTime {
    return baseTimestamp.minusSeconds(index.toLong())
}

internal object PlaylistSyncCoordinator {
    private val pendingJobs = ConcurrentHashMap<String, MutableList<Job>>()

    fun registerPendingJob(browseId: String, job: Job) {
        val key = browseId.removePrefix("VL")
        val list = pendingJobs.computeIfAbsent(key) { mutableListOf() }
        synchronized(list) { list.add(job) }
        job.invokeOnCompletion {
            synchronized(list) {
                list.remove(job)
                if (list.isEmpty()) pendingJobs.remove(key, list)
            }
        }
    }

    suspend fun awaitPendingSync(browseId: String) {
        val key = browseId.removePrefix("VL")
        val jobs = pendingJobs[key]?.let { list ->
            synchronized(list) { list.toList() }
        }.orEmpty()
        jobs.forEach { it.join() }
    }
}


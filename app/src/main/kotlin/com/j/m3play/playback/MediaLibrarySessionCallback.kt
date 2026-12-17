/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

package com.j.m3play.playback

import com.j.m3play.ui.utils.resize

import kotlinx.coroutines.plus

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.annotation.DrawableRes
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.exoplayer.offline.Download
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import coil3.imageLoader
import coil3.request.ImageRequest
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.j.m3play.R
import com.j.m3play.constants.AndroidAutoSearchLocalLimitKey
import com.j.m3play.constants.AndroidAutoSectionsOrderKey
import com.j.m3play.constants.AndroidAutoYouTubePlaylistsKey
import com.j.m3play.constants.AutoRadioQueueKey
import com.j.m3play.constants.HideExplicitKey
import com.j.m3play.constants.HideVideoKey
import com.j.m3play.constants.MediaSessionConstants
import com.j.m3play.constants.SongSortType
import com.j.m3play.db.MusicDatabase
import com.j.m3play.db.entities.PlaylistEntity
import com.j.m3play.db.entities.Song
import com.j.m3play.extensions.toMediaItem
import com.j.m3play.extensions.toggleRepeatMode
import com.j.m3play.models.toMediaMetadata
import com.j.m3play.playback.queues.ListQueue
import com.j.m3play.playback.queues.YouTubeQueue
import com.j.m3play.ui.screens.settings.AndroidAutoSection
import com.j.m3play.ui.screens.settings.deserializeSections
import com.j.m3play.ui.screens.settings.serializeSections
import com.j.m3play.utils.dataStore
import com.j.m3play.utils.get
import com.j.m3play.utils.reportException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.withContext
import com.j.m3play.innertube.YouTube
import com.j.m3play.innertube.models.PlaylistItem
import com.j.m3play.innertube.models.SongItem
import com.j.m3play.innertube.pages.HomePage
import javax.inject.Inject

class MediaLibrarySessionCallback
@Inject
constructor(
    @ApplicationContext val context: Context,
    val database: MusicDatabase,
    val downloadUtil: DownloadUtil,
) : MediaLibrarySession.Callback {
    private val scope = CoroutineScope(Dispatchers.Main) + Job()
    lateinit var service: MusicService
    var toggleLike: () -> Unit = {}
    var toggleStartRadio: () -> Unit = {}
    var toggleLibrary: () -> Unit = {}
    var addToTargetPlaylist: () -> Unit = {}
    var resumePlayback: (suspend () -> MediaItemsWithStartPosition)? = null

    fun release() {
        scope.cancel()
    }

    private fun browsableExtras(
        browsableHint: Int = CONTENT_STYLE_GRID_ITEM,
        playableHint: Int = CONTENT_STYLE_LIST_ITEM,
    ) = Bundle().apply {
        putBoolean(EXTRA_CONTENT_STYLE_SUPPORTED, true)
        putInt(EXTRA_CONTENT_STYLE_BROWSABLE_HINT, browsableHint)
        putInt(EXTRA_CONTENT_STYLE_PLAYABLE_HINT, playableHint)
    }

    override fun onConnect(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
    ): MediaSession.ConnectionResult {
        val connectionResult = super.onConnect(session, controller)
        return MediaSession.ConnectionResult.accept(
            connectionResult.availableSessionCommands
                .buildUpon()
                .add(MediaSessionConstants.CommandToggleLike)
                .add(MediaSessionConstants.CommandToggleStartRadio)
                .add(MediaSessionConstants.CommandToggleLibrary)
                .add(MediaSessionConstants.CommandToggleShuffle)
                .add(MediaSessionConstants.CommandToggleRepeatMode)
                .add(MediaSessionConstants.CommandAddToTargetPlaylist)
                .build(),
            connectionResult.availablePlayerCommands,
        )
    }

    override fun onCustomCommand(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        customCommand: SessionCommand,
        args: Bundle,
    ): ListenableFuture<SessionResult> {
        when (customCommand.customAction) {
            MediaSessionConstants.ACTION_TOGGLE_LIKE -> toggleLike()
            MediaSessionConstants.ACTION_TOGGLE_START_RADIO -> toggleStartRadio()
            MediaSessionConstants.ACTION_TOGGLE_LIBRARY -> toggleLibrary()
            MediaSessionConstants.ACTION_TOGGLE_SHUFFLE -> session.player.shuffleModeEnabled =
                !session.player.shuffleModeEnabled

            MediaSessionConstants.ACTION_TOGGLE_REPEAT_MODE -> session.player.toggleRepeatMode()
            MediaSessionConstants.ACTION_ADD_TO_TARGET_PLAYLIST -> addToTargetPlaylist()
        }
        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    override fun onPlaybackResumption(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        isForPlayback: Boolean,
    ): ListenableFuture<MediaItemsWithStartPosition> =
        scope.future {
            resumePlayback?.invoke()
                ?: MediaItemsWithStartPosition(emptyList(), 0, C.TIME_UNSET)
        }

    override fun onGetLibraryRoot(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        params: MediaLibraryService.LibraryParams?,
    ): ListenableFuture<LibraryResult<MediaItem>> =
        Futures.immediateFuture(
            LibraryResult.ofItem(
                MediaItem
                    .Builder()
                    .setMediaId(MusicService.ROOT)
                    .setMediaMetadata(
                        MediaMetadata
                            .Builder()
                            .setIsPlayable(false)
                            .setIsBrowsable(true)
                            .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                            .setExtras(browsableExtras())
                            .build(),
                    ).build(),
                params,
            ),
        )

    override fun onGetChildren(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        parentId: String,
        page: Int,
        pageSize: Int,
        params: MediaLibraryService.LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
        scope.future(Dispatchers.IO) {
            try {
                LibraryResult.ofItemList(
                    when (parentId) {
                        MusicService.ROOT -> {
                            val sectionsRaw = context.dataStore.get(
                                AndroidAutoSectionsOrderKey,
                                serializeSections(AndroidAutoSection.values().map { it to true }),
                            )
                            val sections = deserializeSections(sectionsRaw)
                            val showYoutubePlaylists = context.dataStore.get(AndroidAutoYouTubePlaylistsKey, false)
                            val rootItems = sections
                                .filter { (_, enabled) -> enabled }
                                .ifEmpty { listOf(AndroidAutoSection.LIKED to true) }
                                .map { (section, _) ->
                                    when (section) {
                                        AndroidAutoSection.LIKED -> browsableMediaItem(
                                            "${MusicService.PLAYLIST}/${PlaylistEntity.LIKED_PLAYLIST_ID}",
                                            context.getString(R.string.liked_songs),
                                            null,
                                            drawableUri(R.drawable.favorite),
                                            MediaMetadata.MEDIA_TYPE_PLAYLIST,
                                        )
                                        AndroidAutoSection.SONGS -> browsableMediaItem(
                                            MusicService.SONG,
                                            context.getString(R.string.songs),
                                            null,
                                            drawableUri(R.drawable.music_note),
                                            MediaMetadata.MEDIA_TYPE_PLAYLIST,
                                        )
                                        AndroidAutoSection.ARTISTS -> browsableMediaItem(
                                            MusicService.ARTIST,
                                            context.getString(R.string.artists),
                                            null,
                                            drawableUri(R.drawable.artist),
                                            MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS,
                                        )
                                        AndroidAutoSection.ALBUMS -> browsableMediaItem(
                                            MusicService.ALBUM,
                                            context.getString(R.string.albums),
                                            null,
                                            drawableUri(R.drawable.album),
                                            MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS,
                                        )
                                        AndroidAutoSection.PLAYLISTS -> browsableMediaItem(
                                            MusicService.PLAYLIST,
                                            context.getString(R.string.playlists),
                                            null,
                                            drawableUri(R.drawable.queue_music),
                                            MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS,
                                        )
                                    }
                                }
                            if (showYoutubePlaylists) {
                                rootItems + browsableMediaItem(
                                    MusicService.YOUTUBE_PLAYLIST,
                                    context.getString(R.string.mixes),
                                    null,
                                    drawableUri(R.drawable.explore_outlined),
                                    MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS,
                                )
                            } else {
                                rootItems
                            }
                        }

                        MusicService.SONG -> database.songsByCreateDateAsc().first()
                            .map { it.toMediaItem(parentId) }

                        MusicService.ARTIST ->
                            database.artistsByCreateDateAsc().first().map { artist ->
                                browsableMediaItem(
                                    "${MusicService.ARTIST}/${artist.id}",
                                    artist.artist.name,
                                    context.resources.getQuantityString(
                                        R.plurals.n_song,
                                        artist.songCount,
                                        artist.songCount,
                                    ),
                                    artist.artist.thumbnailUrl?.toUri(),
                                    MediaMetadata.MEDIA_TYPE_ARTIST,
                                )
                            }

                        MusicService.ALBUM ->
                            database.albumsByCreateDateAsc().first().map { album ->
                                browsableMediaItem(
                                    "${MusicService.ALBUM}/${album.id}",
                                    album.album.title,
                                    album.artists.joinToString { it.name },
                                    album.album.thumbnailUrl?.toUri(),
                                    MediaMetadata.MEDIA_TYPE_ALBUM,
                                )
                            }

                        MusicService.PLAYLIST -> {
                            val likedSongCount = database.likedSongsCount().first()
                            val downloadedSongCount = downloadUtil.downloads.value.size

                            listOf(
                                browsableMediaItem(
                                    "${MusicService.PLAYLIST}/${PlaylistEntity.LIKED_PLAYLIST_ID}",
                                    context.getString(R.string.liked_songs),
                                    context.resources.getQuantityString(R.plurals.n_song, likedSongCount, likedSongCount),
                                    drawableUri(R.drawable.favorite),
                                    MediaMetadata.MEDIA_TYPE_PLAYLIST,
                                ),
                                browsableMediaItem(
                                    "${MusicService.PLAYLIST}/${PlaylistEntity.DOWNLOADED_PLAYLIST_ID}",
                                    context.getString(R.string.downloaded_songs),
                                    context.resources.getQuantityString(R.plurals.n_song, downloadedSongCount, downloadedSongCount),
                                    drawableUri(R.drawable.download),
                                    MediaMetadata.MEDIA_TYPE_PLAYLIST,
                                ),
                            ) + database.playlistsByCreateDateAsc().first().map { playlist ->
                                browsableMediaItem(
                                    "${MusicService.PLAYLIST}/${playlist.id}",
                                    playlist.playlist.name,
                                    context.resources.getQuantityString(R.plurals.n_song, playlist.songCount, playlist.songCount),
                                    playlist.thumbnails.firstOrNull()?.toUri(),
                                    MediaMetadata.MEDIA_TYPE_PLAYLIST,
                                )
                            }
                        }

                        MusicService.YOUTUBE_PLAYLIST -> {
                            if (!context.dataStore.get(AndroidAutoYouTubePlaylistsKey, false)) {
                                emptyList()
                            } else {
                                try {
                                    val allSections = mutableListOf<HomePage.Section>()
                                    var continuation: String? = null
                                    val maxPages = 4

                                    for (pageIndex in 0 until maxPages) {
                                        val result = YouTube.home(continuation)
                                            .onFailure { reportException(it) }
                                            .getOrNull() ?: break
                                        allSections.addAll(result.sections)
                                        continuation = result.continuation
                                        if (continuation == null) break
                                    }

                                    val savedBrowseIds = database.playlistsByCreateDateAsc()
                                        .first()
                                        .mapNotNullTo(mutableSetOf()) { it.playlist.browseId }

                                    val playlists = allSections
                                        .flatMap { it.items }
                                        .filterIsInstance<PlaylistItem>()
                                        .filterNot { it.id in savedBrowseIds }
                                        .distinctBy { it.id }

                                    playlists.map { playlist ->
                                        browsableMediaItem(
                                            "${MusicService.YOUTUBE_PLAYLIST}/${playlist.id}",
                                            playlist.title,
                                            playlist.author?.name,
                                            playlist.thumbnail?.toUri(),
                                            MediaMetadata.MEDIA_TYPE_PLAYLIST,
                                        )
                                    }
                                } catch (e: Exception) {
                                    reportException(e)
                                    emptyList()
                                }
                            }
                        }

                        else -> when {
                            parentId.startsWith("${MusicService.ARTIST}/") ->
                                database.artistSongsByCreateDateAsc(parentId.removePrefix("${MusicService.ARTIST}/"))
                                    .first().map { it.toMediaItem(parentId) }

                            parentId.startsWith("${MusicService.ALBUM}/") ->
                                database.albumSongs(parentId.removePrefix("${MusicService.ALBUM}/"))
                                    .first().map { it.toMediaItem(parentId) }

                            parentId.startsWith("${MusicService.PLAYLIST}/") -> {
                                val playlistId = parentId.removePrefix("${MusicService.PLAYLIST}/")
                                val songs = when (playlistId) {
                                    PlaylistEntity.LIKED_PLAYLIST_ID -> database.likedSongs(
                                        SongSortType.CREATE_DATE,
                                        true,
                                    )

                                    PlaylistEntity.DOWNLOADED_PLAYLIST_ID -> {
                                        val downloads = downloadUtil.downloads.value
                                        database
                                            .allSongs()
                                            .flowOn(Dispatchers.IO)
                                            .map { list ->
                                                list.filter {
                                                    downloads[it.id]?.state == Download.STATE_COMPLETED
                                                }
                                            }.map { list ->
                                                list
                                                    .map { it to downloads[it.id] }
                                                    .sortedBy { it.second?.updateTimeMs ?: 0L }
                                                    .map { it.first }
                                            }
                                    }

                                    else -> database.playlistSongs(playlistId).map { list ->
                                        list.map { it.song }
                                    }
                                }.first()

                                listOf(
                                    MediaItem.Builder()
                                        .setMediaId("$parentId/${MusicService.SHUFFLE_ACTION}")
                                        .setMediaMetadata(
                                            MediaMetadata.Builder()
                                                .setTitle(context.getString(R.string.shuffle))
                                                .setArtworkUri(drawableUri(R.drawable.shuffle))
                                                .setIsPlayable(true)
                                                .setIsBrowsable(false)
                                                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                                                .build(),
                                        ).build(),
                                ) + songs.map { it.toMediaItem(parentId) }
                            }

                            parentId.startsWith("${MusicService.YOUTUBE_PLAYLIST}/") -> {
                                val playlistId = parentId.removePrefix("${MusicService.YOUTUBE_PLAYLIST}/")
                                try {
                                    val songs = YouTube.playlist(playlistId).getOrNull()?.songs
                                        ?.take(100)
                                        ?.filterAutoSongs(
                                            hideExplicit = context.dataStore.get(HideExplicitKey, false),
                                            hideVideo = context.dataStore.get(HideVideoKey, false),
                                        )
                                        ?: emptyList()

                                    listOf(
                                        MediaItem.Builder()
                                            .setMediaId("$parentId/${MusicService.SHUFFLE_ACTION}")
                                            .setMediaMetadata(
                                                MediaMetadata.Builder()
                                                    .setTitle(context.getString(R.string.shuffle))
                                                    .setArtworkUri(drawableUri(R.drawable.shuffle))
                                                    .setIsPlayable(true)
                                                    .setIsBrowsable(false)
                                                    .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                                                    .build(),
                                            ).build(),
                                    ) + songs.map { songItem ->
                                        val artistText = songItem.artists.joinToString { it.name }
                                        MediaItem.Builder()
                                            .setMediaId("$parentId/${songItem.id}")
                                            .setMediaMetadata(
                                                MediaMetadata.Builder()
                                                    .setTitle(songItem.title)
                                                    .setSubtitle(artistText)
                                                    .setArtist(artistText)
                                                    .setArtworkUri(songItem.thumbnail.toUri())
                                                    .setIsPlayable(true)
                                                    .setIsBrowsable(false)
                                                    .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                                                    .build(),
                                            )
                                            .build()
                                    }
                                } catch (e: Exception) {
                                    reportException(e)
                                    emptyList()
                                }
                            }

                            else -> emptyList()
                        }
                    },
                    params,
                )
            } catch (e: Exception) {
                reportException(e)
                LibraryResult.ofItemList(emptyList(), params)
            }
        }

    override fun onGetItem(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        mediaId: String,
    ): ListenableFuture<LibraryResult<MediaItem>> =
        scope.future(Dispatchers.IO) {
            try {
                database.song(mediaId).first()?.toMediaItem()?.let {
                    LibraryResult.ofItem(it, null)
                } ?: LibraryResult.ofError(SessionError.ERROR_UNKNOWN)
            } catch (e: Exception) {
                reportException(e)
                LibraryResult.ofError(SessionError.ERROR_UNKNOWN)
            }
        }

    override fun onSearch(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        params: MediaLibraryService.LibraryParams?,
    ): ListenableFuture<LibraryResult<Void>> {
        session.notifySearchResultChanged(browser, query, 1, params)
        return Futures.immediateFuture(LibraryResult.ofVoid())
    }

    override fun onGetSearchResult(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        page: Int,
        pageSize: Int,
        params: MediaLibraryService.LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
        scope.future(Dispatchers.IO) {
            if (query.isEmpty()) {
                return@future LibraryResult.ofItemList(emptyList(), params)
            }

            try {
                val searchResults = mutableListOf<MediaItem>()
                val limit = context.dataStore.get(AndroidAutoSearchLocalLimitKey, 75)
                val queryLimit = if (limit <= 0) Int.MAX_VALUE else limit

                val allLocalSongs = database.searchSongs(query, queryLimit).first()
                allLocalSongs.forEach { song ->
                    searchResults.add(
                        song.toMediaItem(
                            path = "${MusicService.SEARCH}/$query",
                            isPlayable = true,
                            isBrowsable = true,
                        ),
                    )
                }

                try {
                    val onlineResults = YouTube.search(query, YouTube.SearchFilter.FILTER_SONG)
                        .getOrNull()
                        ?.items
                        ?.filterIsInstance<SongItem>()
                        ?.filterAutoSongs(
                            hideExplicit = context.dataStore.get(HideExplicitKey, false),
                            hideVideo = context.dataStore.get(HideVideoKey, false),
                        )
                        ?.filter { onlineSong ->
                            !allLocalSongs.any { localSong ->
                                localSong.id == onlineSong.id ||
                                    (localSong.song.title.equals(onlineSong.title, ignoreCase = true) &&
                                        localSong.artists.any { artist ->
                                            onlineSong.artists.any {
                                                it.name.equals(artist.name, ignoreCase = true)
                                            }
                                        })
                            }
                        } ?: emptyList()

                    onlineResults.forEach { songItem ->
                        try {
                            database.query { insert(songItem.toMediaMetadata()) }
                        } catch (_: Exception) {}

                        val artistText = songItem.artists.joinToString { it.name }
                        searchResults.add(
                            MediaItem.Builder()
                                .setMediaId("${MusicService.SEARCH}/$query/${songItem.id}")
                                .setMediaMetadata(
                                    MediaMetadata.Builder()
                                        .setTitle(songItem.title)
                                        .setSubtitle(artistText)
                                        .setArtist(artistText)
                                        .setArtworkUri(songItem.thumbnail.toUri())
                                        .setIsPlayable(true)
                                        .setIsBrowsable(true)
                                        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                                        .build(),
                                )
                                .build(),
                        )
                    }
                } catch (e: Exception) {
                    reportException(e)
                }

                LibraryResult.ofItemList(searchResults, params)
            } catch (e: Exception) {
                reportException(e)
                LibraryResult.ofItemList(emptyList(), params)
            }
        }

    override fun onSetMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: MutableList<MediaItem>,
        startIndex: Int,
        startPositionMs: Long,
    ): ListenableFuture<MediaItemsWithStartPosition> =
        scope.future(Dispatchers.IO) {
            val defaultResult = MediaItemsWithStartPosition(emptyList(), startIndex, startPositionMs)
            val voiceQuery = mediaItems.firstOrNull()?.requestMetadata?.searchQuery

            val path = if (!voiceQuery.isNullOrBlank()) {
                listOf(MusicService.SEARCH, voiceQuery, "")
            } else {
                mediaItems.firstOrNull()?.mediaId?.split("/")
            } ?: return@future defaultResult

            when (path.firstOrNull()) {
                MusicService.SONG -> {
                    val songId = path.getOrNull(1) ?: return@future defaultResult
                    val allSongs = database.songsByCreateDateAsc().first()
                    MediaItemsWithStartPosition(
                        allSongs.map { it.toMediaItem() },
                        allSongs.indexOfFirst { it.id == songId }.takeIf { it != -1 } ?: 0,
                        startPositionMs,
                    )
                }

                MusicService.ARTIST -> {
                    val songId = path.getOrNull(2) ?: return@future defaultResult
                    val artistId = path.getOrNull(1) ?: return@future defaultResult
                    val songs = database.artistSongsByCreateDateAsc(artistId).first()
                    MediaItemsWithStartPosition(
                        songs.map { it.toMediaItem() },
                        songs.indexOfFirst { it.id == songId }.takeIf { it != -1 } ?: 0,
                        startPositionMs,
                    )
                }

                MusicService.ALBUM -> {
                    val songId = path.getOrNull(2) ?: return@future defaultResult
                    val albumId = path.getOrNull(1) ?: return@future defaultResult
                    val albumWithSongs = database.albumWithSongs(albumId).first() ?: return@future defaultResult
                    MediaItemsWithStartPosition(
                        albumWithSongs.songs.map { it.toMediaItem() },
                        albumWithSongs.songs.indexOfFirst { it.id == songId }.takeIf { it != -1 } ?: 0,
                        startPositionMs,
                    )
                }

                MusicService.PLAYLIST -> {
                    val songId = path.getOrNull(2) ?: return@future defaultResult
                    val playlistId = path.getOrNull(1) ?: return@future defaultResult
                    val songs = when (playlistId) {
                        PlaylistEntity.LIKED_PLAYLIST_ID -> database.likedSongs(SongSortType.CREATE_DATE, descending = true)
                        PlaylistEntity.DOWNLOADED_PLAYLIST_ID -> {
                            val downloads = downloadUtil.downloads.value
                            database
                                .allSongs()
                                .flowOn(Dispatchers.IO)
                                .map { list ->
                                    list.filter {
                                        downloads[it.id]?.state == Download.STATE_COMPLETED
                                    }
                                }.map { list ->
                                    list
                                        .map { it to downloads[it.id] }
                                        .sortedBy { it.second?.updateTimeMs ?: 0L }
                                        .map { it.first }
                                }
                        }
                        else -> database.playlistSongs(playlistId).map { list ->
                            list.map { it.song }
                        }
                    }.first()

                    if (songId == MusicService.SHUFFLE_ACTION) {
                        MediaItemsWithStartPosition(
                            songs.shuffled().map { it.toMediaItem() },
                            0,
                            C.TIME_UNSET,
                        )
                    } else {
                        MediaItemsWithStartPosition(
                            songs.map { it.toMediaItem() },
                            songs.indexOfFirst { it.id == songId }.takeIf { it != -1 } ?: 0,
                            startPositionMs,
                        )
                    }
                }

                MusicService.YOUTUBE_PLAYLIST -> {
                    val songId = path.getOrNull(2) ?: return@future defaultResult
                    val playlistId = path.getOrNull(1) ?: return@future defaultResult

                    val songs = try {
                        YouTube.playlist(playlistId).getOrNull()?.songs?.map {
                            it.toMediaItem()
                        } ?: emptyList()
                    } catch (e: Exception) {
                        reportException(e)
                        return@future defaultResult
                    }

                    if (songId == MusicService.SHUFFLE_ACTION) {
                        MediaItemsWithStartPosition(
                            songs.shuffled(),
                            0,
                            C.TIME_UNSET,
                        )
                    } else {
                        MediaItemsWithStartPosition(
                            songs,
                            songs.indexOfFirst { it.mediaId.endsWith(songId) }.takeIf { it != -1 } ?: 0,
                            C.TIME_UNSET,
                        )
                    }
                }

                MusicService.SEARCH -> {
                    val songId = path.getOrNull(2) ?: return@future defaultResult
                    val searchQuery = path.getOrNull(1) ?: return@future defaultResult

                    val isVoiceSearch = songId.isBlank() && searchQuery.isNotBlank()

                    if (isVoiceSearch) {
                        val localPlaylists = database.searchPlaylists(searchQuery).first()
                        val exactLocalPlaylist = localPlaylists.firstOrNull {
                            it.playlist.name.equals(searchQuery, ignoreCase = true)
                        }
                        if (exactLocalPlaylist != null) {
                            val playlistSongs = database.playlistSongs(exactLocalPlaylist.playlist.id).first()
                            if (playlistSongs.isNotEmpty()) {
                                return@future MediaItemsWithStartPosition(
                                    playlistSongs.map { it.song.toMediaItem() },
                                    0,
                                    C.TIME_UNSET,
                                )
                            }
                        }
                    }

                    val searchResults = mutableListOf<Song>()
                    val limit = context.dataStore.get(AndroidAutoSearchLocalLimitKey, 75)
                    val queryLimit = if (limit <= 0) Int.MAX_VALUE else limit

                    val allLocalSongs = database.searchSongs(searchQuery, queryLimit).first()
                    searchResults.addAll(allLocalSongs)
                    if (!isVoiceSearch && songId.isNotBlank() && searchResults.indexOfFirst { it.id == songId } == -1) {
                        database.song(songId).first()?.let { searchResults.add(it) }
                    }

                    try {
                        val onlineResults = YouTube.search(searchQuery, YouTube.SearchFilter.FILTER_SONG)
                            .getOrNull()
                            ?.items
                            ?.filterIsInstance<SongItem>()
                            ?.filterAutoSongs(
                                hideExplicit = context.dataStore.get(HideExplicitKey, false),
                                hideVideo = context.dataStore.get(HideVideoKey, false),
                            )
                            ?.filter { onlineSong ->
                                !allLocalSongs.any { localSong ->
                                    localSong.id == onlineSong.id ||
                                        (localSong.song.title.equals(onlineSong.title, ignoreCase = true) &&
                                            localSong.artists.any { artist ->
                                                onlineSong.artists.any {
                                                    it.name.equals(artist.name, ignoreCase = true)
                                                }
                                            })
                                }
                            } ?: emptyList()

                        onlineResults.forEach { songItem ->
                            try {
                                database.query { insert(songItem.toMediaMetadata()) }
                                database.song(songItem.id).first()?.let { newSong ->
                                    searchResults.add(newSong)
                                }
                            } catch (_: Exception) {}
                        }
                    } catch (e: Exception) {
                        reportException(e)
                    }

                    if (searchResults.isEmpty()) {
                        return@future defaultResult
                    }

                    val selectedSong = if (isVoiceSearch) {
                        val snapshot = synchronized(searchResults) { searchResults.toList() }
                        VoiceSearchMatcher.findBest(searchQuery, snapshot)
                    } else {
                        searchResults.firstOrNull { it.id == songId }
                    } ?: return@future defaultResult

                    if (context.dataStore.get(AutoRadioQueueKey, true)) {
                        val radioQueue = YouTubeQueue.radio(selectedSong.toMediaMetadata())
                        val radioStatus = runCatching {
                            withContext(Dispatchers.IO) {
                                radioQueue
                                    .getInitialStatus()
                                    .filterExplicit(context.dataStore.get(HideExplicitKey, false))
                                    .filterVideo(context.dataStore.get(HideVideoKey, false))
                            }
                        }.getOrNull()

                        if (radioStatus != null && radioStatus.items.isNotEmpty()) {
                            if (::service.isInitialized) {
                                withContext(Dispatchers.Main) {
                                    service.adoptQueue(radioQueue, radioStatus.title, radioStatus.items.size)
                                }
                            }
                            return@future MediaItemsWithStartPosition(
                                radioStatus.items,
                                radioStatus.items.indexOfFirst { it.mediaId == selectedSong.id }.coerceAtLeast(0),
                                C.TIME_UNSET,
                            )
                        }
                    }

                    val items = listOf(selectedSong.toMediaItem())
                    if (::service.isInitialized) {
                        withContext(Dispatchers.Main) {
                            service.adoptQueue(
                                ListQueue(
                                    title = selectedSong.song.title,
                                    items = items,
                                ),
                                title = selectedSong.song.title,
                            )
                        }
                    }
                    MediaItemsWithStartPosition(
                        items,
                        0,
                        C.TIME_UNSET,
                    )
                }

                else -> defaultResult
            }
        }

    override fun onAddMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: MutableList<MediaItem>,
    ): ListenableFuture<MutableList<MediaItem>> =
        scope.future(Dispatchers.IO) {
            mediaItems.map { item ->
                if (item.localConfiguration != null) {
                    item
                } else {
                    val path = item.mediaId.split("/").filter { it.isNotBlank() }
                    val songId = when (path.firstOrNull()) {
                        MusicService.LIKED,
                        MusicService.RECENT,
                        MusicService.SONG,
                        -> path.getOrNull(1)

                        MusicService.ARTIST,
                        MusicService.ALBUM,
                        MusicService.PLAYLIST,
                        MusicService.YOUTUBE_PLAYLIST,
                        MusicService.SEARCH,
                        -> path.getOrNull(2)

                        else -> item.mediaId.takeIf { it.isNotBlank() }
                    }
                    if (!songId.isNullOrBlank()) {
                        database.song(songId).first()?.toMediaItem() ?: item
                    } else {
                        item
                    }
                }
            }.toMutableList()
        }

    private fun List<SongItem>.filterAutoSongs(
        hideExplicit: Boolean,
        hideVideo: Boolean,
    ): List<SongItem> {
        var out = this
        if (hideExplicit) out = out.filterNot { it.explicit }
        return out
    }

    private fun drawableUri(
        @DrawableRes id: Int,
    ) = Uri
        .Builder()
        .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
        .authority(context.resources.getResourcePackageName(id))
        .appendPath(context.resources.getResourceTypeName(id))
        .appendPath(context.resources.getResourceEntryName(id))
        .build()

    private fun browsableMediaItem(
        id: String,
        title: String,
        subtitle: String?,
        iconUri: Uri?,
        mediaType: Int = MediaMetadata.MEDIA_TYPE_MUSIC,
    ) = MediaItem
        .Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata
                .Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setArtist(subtitle)
                .setArtworkUri(iconUri)
                .setIsPlayable(false)
                .setIsBrowsable(true)
                .setMediaType(mediaType)
                .build(),
        ).build()

    private fun Song.toMediaItem(
        path: String,
        isPlayable: Boolean = true,
        isBrowsable: Boolean = false,
    ): MediaItem {
        val hdUrl = song.thumbnailUrl?.resize(1080, 1080)
        val artworkBytes = try {
            hdUrl?.let { url ->
                context.imageLoader.enqueue(
                    ImageRequest.Builder(context)
                        .data(url)
                        .build(),
                )
                context.imageLoader.diskCache?.openSnapshot(url)?.use { snapshot ->
                    val bytes = snapshot.data.toFile().readBytes()
                    bytes.takeIf { it.isNotEmpty() && it.size <= 350_000 }
                }
            }
        } catch (_: Exception) {
            null
        }

        val artistText = artists.joinToString { it.name }
        return MediaItem
            .Builder()
            .setMediaId("$path/$id")
            .setMediaMetadata(
                MediaMetadata
                    .Builder()
                    .setTitle(song.title)
                    .setSubtitle(artistText)
                    .setArtist(artistText)
                    .setArtworkUri(hdUrl?.toUri())
                    .apply {
                        if (artworkBytes != null) {
                            setArtworkData(artworkBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                        }
                    }
                    .setIsPlayable(isPlayable)
                    .setIsBrowsable(isBrowsable)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                    .build(),
            ).build()
    }

    private companion object {
        const val EXTRA_CONTENT_STYLE_SUPPORTED = "android.media.browse.CONTENT_STYLE_SUPPORTED"
        const val EXTRA_CONTENT_STYLE_BROWSABLE_HINT =
            "android.media.browse.CONTENT_STYLE_BROWSABLE_HINT"
        const val EXTRA_CONTENT_STYLE_PLAYABLE_HINT =
            "android.media.browse.CONTENT_STYLE_PLAYABLE_HINT"
        const val CONTENT_STYLE_LIST_ITEM = 1
        const val CONTENT_STYLE_GRID_ITEM = 2
    }
}

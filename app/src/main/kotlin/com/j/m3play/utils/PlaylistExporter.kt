/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.utils

import com.j.m3play.db.entities.Song

import android.content.Context
import android.net.Uri
import com.j.m3play.db.entities.PlaylistSong
import com.j.m3play.innertube.models.SongItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ExportTrack(
    val id: String,
    val title: String,
    val artists: String,
    val durationSeconds: Int,
)

object PlaylistExporter {
    fun sanitizeFileName(name: String, extension: String): String {
        val cleaned = name
            .trim()
            .replace(Regex("""[\\/:*?"<>|]+"""), "_")
            .replace(Regex("""\s+"""), " ")
            .take(80)
            .ifBlank { "playlist" }
        return "$cleaned.$extension"
    }

    fun fromDbSongs(songs: List<Song>): List<ExportTrack> =
        songs.map { s ->
            ExportTrack(
                id = s.id,
                title = s.song.title,
                artists = s.artists.joinToString(", ") { it.name },
                durationSeconds = s.song.duration,
            )
        }

    fun fromLocalSongs(songs: List<PlaylistSong>): List<ExportTrack> =
        songs.map { ps ->
            ExportTrack(
                id = ps.song.id,
                title = ps.song.song.title,
                artists = ps.song.artists.joinToString(", ") { it.name },
                durationSeconds = ps.song.song.duration,
            )
        }

    fun fromOnlineSongs(songs: List<SongItem>): List<ExportTrack> =
        songs.map { song ->
            ExportTrack(
                id = song.id,
                title = song.title,
                artists = song.artists.joinToString(", ") { it.name },
                durationSeconds = song.duration ?: -1,
            )
        }

    fun toM3u(tracks: List<ExportTrack>): String = buildString {
        appendLine("#EXTM3U")
        tracks.forEach { track ->
            val display = if (track.artists.isNotBlank()) "${track.artists} - ${track.title}" else track.title
            appendLine("#EXTINF:${track.durationSeconds},$display")
            appendLine("https://music.youtube.com/watch?v=${track.id}")
        }
    }

    private fun csvEscape(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    fun toCsv(tracks: List<ExportTrack>): String = buildString {
        appendLine("Title,Artists,Duration (s),YouTube Music URL")
        tracks.forEach { track ->
            appendLine(
                listOf(
                    csvEscape(track.title),
                    csvEscape(track.artists),
                    if (track.durationSeconds >= 0) track.durationSeconds.toString() else "",
                    csvEscape("https://music.youtube.com/watch?v=${track.id}"),
                ).joinToString(",")
            )
        }
    }

    suspend fun writeToUri(
        context: Context,
        uri: Uri,
        content: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("Could not open output stream")
        }
    }
}

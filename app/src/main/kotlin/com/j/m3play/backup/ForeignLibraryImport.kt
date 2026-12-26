/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.backup

import java.io.StringReader

import org.xmlpull.v1.XmlPullParser

import com.j.m3play.utils.dataStore

import com.j.m3play.innertube.YouTube

import com.j.m3play.constants.VisitorDataKey

import com.j.m3play.constants.InnerTubeCookieKey

import com.j.m3play.constants.DataSyncIdKey

import com.j.m3play.constants.AccountNameKey

import com.j.m3play.constants.AccountEmailKey

import com.j.m3play.constants.AccountChannelHandleKey

import androidx.datastore.preferences.core.edit

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.j.m3play.db.MusicDatabase
import com.j.m3play.db.entities.ArtistEntity
import com.j.m3play.db.entities.Event
import com.j.m3play.db.entities.PlaylistEntity
import com.j.m3play.db.entities.PlaylistSongMap
import com.j.m3play.db.entities.SongArtistMap
import com.j.m3play.db.entities.SongEntity
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID
import java.util.zip.ZipInputStream

enum class ForeignLibraryFamily(val displayName: String) {
    INNERTUNE("Metrolist / InnerTune / OuterTune / ArchiveTune / VIVI Music"),
    VIMUSIC("ViMusic / RiMusic"),
    KREATE("Kreate"),
    SIMPMUSIC("SimpMusic"),
    PRISM("Prism"),
    BITCHORD("BitChord / Replay JSON"),
}

data class ForeignArtist(
    val channelId: String?,
    val name: String,
)

data class ForeignSong(
    val id: String,
    val title: String,
    val artists: List<ForeignArtist> = emptyList(),
    val albumId: String? = null,
    val albumName: String? = null,
    val durationSeconds: Int? = null,
    val thumbnailUrl: String? = null,
    val explicit: Boolean = false,
    val liked: Boolean = false,
    val likedAtMs: Long? = null,
    val inLibraryAtMs: Long? = null,
    val totalPlayTimeMs: Long = 0L,
    val isLocal: Boolean = false,
)

data class ForeignPlaylist(
    val name: String,
    val browseId: String? = null,
    val songIds: List<String> = emptyList(),
    val isEditable: Boolean = true,
    val createdAtMs: Long? = null,
    val updatedAtMs: Long? = null,
    val bookmarkedAtMs: Long? = null,
    val thumbnailUrl: String? = null,
)

data class ForeignPlay(
    val songId: String,
    val timestampMs: Long,
    val playTimeMs: Long,
)

data class ForeignBookmark(
    val id: String,
    val name: String,
    val thumbnailUrl: String? = null,
    val bookmarkedAtMs: Long,
)

data class ForeignAccount(
    val innerTubeCookie: String,
    val accountName: String? = null,
    val accountEmail: String? = null,
    val accountChannelHandle: String? = null,
    val visitorData: String? = null,
    val dataSyncId: String? = null,
)

data class ForeignLibrary(
    val family: ForeignLibraryFamily,
    val songs: List<ForeignSong>,
    val playlists: List<ForeignPlaylist> = emptyList(),
    val plays: List<ForeignPlay> = emptyList(),
    val artists: List<ForeignBookmark> = emptyList(),
    val account: ForeignAccount? = null,
)

data class ForeignImportSummary(
    val sourceName: String,
    val songsMerged: Int,
    val likesMerged: Int,
    val playlistsMerged: Int,
    val playlistTracksAdded: Int,
    val historyEventsAdded: Int,
    val artistsBookmarked: Int,
    val totalSongsFound: Int = 0,
    val totalPlaylistsFound: Int = 0,
    val accountImportedName: String? = null,
)

class UnsupportedForeignLibraryException(
    message: String = "The selected file is not a supported music app backup.",
) : IllegalArgumentException(message)

@Serializable
private data class BitChordBackupDto(
    val app: String,
    val version: Int,
    val listening: List<MonthDto> = emptyList(),
    val favorites: List<SavedTrackDto> = emptyList(),
    val playlists: List<SavedPlaylistDto> = emptyList(),
    val localPlaylists: String? = null,
) {
    @Serializable
    data class SavedPlaylistDto(
        val id: String = "",
        val title: String = "",
        val songs: List<SavedTrackDto> = emptyList(),
    )

    @Serializable
    data class SavedTrackDto(
        val videoId: String = "",
        val title: String = "",
        val artist: String = "",
        val artistId: String? = null,
        val albumName: String? = null,
        val albumId: String? = null,
        val thumbnailUrl: String? = null,
        val durationText: String? = null,
    )

    @Serializable
    data class MonthDto(
        val month: String = "",
        val tracks: List<TrackDto> = emptyList(),
    )

    @Serializable
    data class TrackDto(
        val id: String = "",
        val title: String = "",
        val artist: String = "",
        val artistId: String? = null,
        val album: String? = null,
        val albumId: String? = null,
        val art: String? = null,
        val ms: Long = 0L,
        val last: Long = 0L,
    )
}

object ForeignBackupImporter {
    private val YOUTUBE_VIDEO_ID = Regex("^[A-Za-z0-9_-]{11}$")
    private val SQLITE_MAGIC = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
    private const val MAX_EXTRACT_BYTES = 256L * 1024 * 1024
    private const val MAX_JSON_BYTES = 32L * 1024 * 1024
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun isYouTubeVideoId(id: String): Boolean = YOUTUBE_VIDEO_ID.matches(id)

    fun isForeignBackupArchive(context: Context, uri: Uri): Boolean {
        val stagingRoot = File(context.cacheDir, "restore-inspect-staging")
        val stagingDir = File(stagingRoot, UUID.randomUUID().toString())
        if (!stagingDir.mkdirs()) return false
        return try {
            val sourceFile = File(stagingDir, "inspect_source")
            context.applicationContext.contentResolver.openInputStream(uri)?.use { input ->
                copyLimited(input, sourceFile, MAX_EXTRACT_BYTES)
            } ?: return false

            val header = ByteArray(16)
            val headerLen = sourceFile.inputStream().use { it.read(header) }
            if (headerLen <= 0) return false

            // Raw SQLite or JSON is always a foreign library import, never an M3Play zip backup
            if (headerLen >= SQLITE_MAGIC.size && header.copyOf(SQLITE_MAGIC.size).contentEquals(SQLITE_MAGIC)) {
                return true
            }
            val firstNonSpace =
                sourceFile.inputStream().buffered().use { stream ->
                    var b = stream.read()
                    while (b != -1 && b.toChar().isWhitespace()) b = stream.read()
                    b.takeIf { it != -1 }?.toChar()
                }
            if (firstNonSpace == '{') return true

            if (headerLen < 2 || header[0] != 'P'.code.toByte() || header[1] != 'K'.code.toByte()) {
                return false
            }

            val extractedDir = File(stagingDir, "unzipped").apply { mkdirs() }
            val files = extractZipArchive(sourceFile, extractedDir)
            val lowerNames = files.keys.map { it.lowercase() }.toSet()

            // Metrolist portable backup markers
            if ("backup.json" in lowerNames || "manifest.json" in lowerNames || "settings.json" in lowerNames) return true

            // M3Play native backup XML marker check
            val settingsXml = files.entries.firstOrNull { it.key.equals("settings.xml", ignoreCase = true) }?.value
            if (settingsXml != null) {
                val head = runCatching { settingsXml.readText(Charsets.UTF_8).take(512) }.getOrDefault("")
                if ("<M3PlayBackup" in head) return false
            }

            // Must have song.db at root to be a native M3Play backup; otherwise treat as foreign
            val songDb = files["song.db"] ?: return true

            // Compare SQLite user_version (bytes 60..63 big-endian) against M3Play's live DB version
            val currentDbVersion = readSqliteUserVersion(context.getDatabasePath("song.db")) ?: 29
            val stagedDbVersion = readSqliteUserVersion(songDb) ?: 0
            if (stagedDbVersion > currentDbVersion) return true

            // Inspect tables/columns inside staged song.db for foreign-only markers (e.g. Metrolist / OuterTune / VIVI)
            val isForeignSchema =
                runCatching {
                    val db =
                        SQLiteDatabase.openDatabase(
                            songDb.absolutePath,
                            null,
                            SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
                        )
                    db.use { sqlite ->
                        val tables = readTableColumns(sqlite)
                        val songCols = tables["song"].orEmpty()
                        val mapCols = tables["playlist_song_map"].orEmpty()
                        val eventCols = tables["event"].orEmpty()
                        "customtitle" in songCols ||
                            "customartist" in songCols ||
                            "pendingaccountkey" in mapCols ||
                            "playtimeknown" in eventCols ||
                            "import_track_match" in tables ||
                            "local_playlist" in tables ||
                            "songplaylistmap" in tables ||
                            "play_events" in tables ||
                            "user_song" in tables
                    }
                }.getOrDefault(false)

            isForeignSchema
        } catch (_: Exception) {
            false
        } finally {
            stagingDir.deleteRecursively()
        }
    }

    private fun readSqliteUserVersion(file: File): Int? {
        if (!file.isFile || file.length() < 64) return null
        return runCatching {
            file.inputStream().use { stream ->
                val header = ByteArray(64)
                if (stream.read(header) < 64) return@use null
                ((header[60].toInt() and 0xFF) shl 24) or
                    ((header[61].toInt() and 0xFF) shl 16) or
                    ((header[62].toInt() and 0xFF) shl 8) or
                    (header[63].toInt() and 0xFF)
            }
        }.getOrNull()
    }

    suspend fun importFromUri(
        context: Context,
        database: MusicDatabase,
        uri: Uri,
        onProgress: (step: String, percent: Int, indeterminate: Boolean) -> Unit,
    ): ForeignImportSummary {
        onProgress("Inspecting backup file...", 10, true)
        val library = readForeignLibraryFromUri(context, uri, onProgress)
        onProgress("Merging ${library.family.displayName} library...", 55, false)
        val mergedSummary = mergeIntoDatabase(database, library, onProgress)
        val importedAccountName =
            library.account?.let { acc ->
                onProgress("Importing account...", 95, true)
                applyImportedAccount(context, acc)
                acc.accountName?.takeIf(String::isNotBlank)
                    ?: acc.accountEmail?.takeIf(String::isNotBlank)
                    ?: acc.accountChannelHandle?.takeIf(String::isNotBlank)
                    ?: "YouTube Music account"
            }
        onProgress("Import complete", 100, false)
        return mergedSummary.copy(accountImportedName = importedAccountName)
    }

    private fun readForeignLibraryFromUri(
        context: Context,
        uri: Uri,
        onProgress: (step: String, percent: Int, indeterminate: Boolean) -> Unit,
    ): ForeignLibrary {
        val stagingRoot = File(context.cacheDir, "foreign-import-staging")
        val stagingDir = File(stagingRoot, UUID.randomUUID().toString())
        check(stagingDir.mkdirs()) { "Could not create staging directory" }
        try {
            val sourceFile = File(stagingDir, "source_backup")
            context.applicationContext.contentResolver.openInputStream(uri)?.use { input ->
                copyLimited(input, sourceFile, MAX_EXTRACT_BYTES)
            } ?: throw UnsupportedForeignLibraryException("Could not open the selected file.")

            val header = ByteArray(16)
            val headerLen = sourceFile.inputStream().use { it.read(header) }
            if (headerLen <= 0) throw UnsupportedForeignLibraryException("The selected file is empty.")

            // 1. Raw SQLite database file
            if (headerLen >= SQLITE_MAGIC.size && header.copyOf(SQLITE_MAGIC.size).contentEquals(SQLITE_MAGIC)) {
                onProgress("Reading SQLite database...", 30, true)
                return openAndReadSqlite(sourceFile, emptyMap())
                    ?: throw UnsupportedForeignLibraryException()
            }

            // 2. Raw JSON file (BitChord / Replay JSON)
            val firstNonSpace =
                sourceFile.inputStream().buffered().use { stream ->
                    var b = stream.read()
                    while (b != -1 && b.toChar().isWhitespace()) b = stream.read()
                    b.takeIf { it != -1 }?.toChar()
                }
            if (firstNonSpace == '{') {
                if (sourceFile.length() > MAX_JSON_BYTES) {
                    throw UnsupportedForeignLibraryException("JSON backup file is too large.")
                }
                onProgress("Reading JSON backup...", 30, true)
                return parseBitChordJson(sourceFile.readText(Charsets.UTF_8))
                    ?: throw UnsupportedForeignLibraryException()
            }

            // 3. ZIP archive (.zip / .backup)
            if (headerLen >= 2 && header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()) {
                onProgress("Extracting backup archive...", 25, true)
                val extractedDir = File(stagingDir, "unzipped").apply { mkdirs() }
                val extractedFiles = extractZipArchive(sourceFile, extractedDir)
                val companionEntries = LinkedHashMap<String, File>()
                val sqliteCandidates = mutableListOf<File>()
                val jsonCandidates = mutableListOf<File>()

                for ((entryName, file) in extractedFiles) {
                    companionEntries[entryName] = file
                    val lower = entryName.lowercase()
                    if (lower.endsWith(".json")) {
                        jsonCandidates += file
                    } else if (!lower.endsWith("-wal") && !lower.endsWith("-shm") && !lower.endsWith("-journal")) {
                        if (isSqliteFile(file)) {
                            sqliteCandidates += file
                        }
                    }
                }

                for (dbCandidate in sqliteCandidates) {
                    onProgress("Analyzing ${dbCandidate.name}...", 40, true)
                    val lib = runCatching { openAndReadSqlite(dbCandidate, companionEntries) }.getOrNull()
                    if (lib != null) return lib
                }

                for (jsonFile in jsonCandidates) {
                    if (jsonFile.length() <= MAX_JSON_BYTES) {
                        val lib = runCatching { parseBitChordJson(jsonFile.readText(Charsets.UTF_8)) }.getOrNull()
                        if (lib != null) return lib
                    }
                }
            }

            throw UnsupportedForeignLibraryException()
        } finally {
            stagingDir.deleteRecursively()
        }
    }

    private fun extractZipArchive(zipFile: File, targetDir: File): Map<String, File> {
        val out = LinkedHashMap<String, File>()
        val canonicalTarget = targetDir.canonicalFile
        var totalBytes = 0L

        ZipInputStream(BufferedInputStream(zipFile.inputStream())).use { zis ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.isDirectory) {
                    zis.closeEntry()
                    continue
                }
                val cleanName = entry.name.replace('\\', '/').trimStart('/')
                if (cleanName.isBlank() || cleanName.contains("..")) {
                    zis.closeEntry()
                    continue
                }
                val dest = File(canonicalTarget, cleanName).canonicalFile
                if (!dest.path.startsWith(canonicalTarget.path + File.separator)) {
                    zis.closeEntry()
                    continue
                }
                dest.parentFile?.mkdirs()
                FileOutputStream(dest).use { fos ->
                    while (true) {
                        val read = zis.read(buffer)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > MAX_EXTRACT_BYTES) {
                            throw UnsupportedForeignLibraryException("Backup archive exceeds size limit.")
                        }
                        fos.write(buffer, 0, read)
                    }
                }
                out[cleanName] = dest
                zis.closeEntry()
            }
        }
        return out
    }

    private fun copyLimited(input: InputStream, dest: File, maxBytes: Long) {
        var total = 0L
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        FileOutputStream(dest).use { out ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    throw UnsupportedForeignLibraryException("Backup file exceeds size limit.")
                }
                out.write(buffer, 0, read)
            }
        }
    }

    private fun isSqliteFile(file: File): Boolean {
        if (!file.isFile || file.length() < SQLITE_MAGIC.size) return false
        val buf = ByteArray(SQLITE_MAGIC.size)
        val n = file.inputStream().use { it.read(buf) }
        return n == SQLITE_MAGIC.size && buf.contentEquals(SQLITE_MAGIC)
    }

    private fun openAndReadSqlite(
        dbFile: File,
        companions: Map<String, File>,
    ): ForeignLibrary? {
        val db =
            runCatching {
                SQLiteDatabase.openDatabase(
                    dbFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
                )
            }.getOrElse {
                SQLiteDatabase.openDatabase(
                    dbFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
                )
            }

        return db.use { sqlite ->
            val tables = readTableColumns(sqlite)
            when (detectFamily(tables)) {
                ForeignLibraryFamily.INNERTUNE -> readInnerTune(sqlite, tables, companions)
                ForeignLibraryFamily.VIMUSIC -> readViMusic(sqlite, ViMusicSchema.VIMUSIC, tables)
                ForeignLibraryFamily.KREATE ->
                    if ("user_song" in tables) readKreate3(sqlite)
                    else readViMusic(sqlite, ViMusicSchema.KREATE, tables)
                ForeignLibraryFamily.SIMPMUSIC -> readSimpMusic(sqlite, tables)
                ForeignLibraryFamily.PRISM -> readPrism(sqlite, companions)
                ForeignLibraryFamily.BITCHORD, null -> null
            }
        }
    }

    private fun readTableColumns(db: SQLiteDatabase): Map<String, Set<String>> {
        val tableNames = mutableListOf<String>()
        db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { c ->
            while (c.moveToNext()) {
                val name = c.getString(0) ?: continue
                if (!name.startsWith("sqlite_")) tableNames += name
            }
        }
        val result = LinkedHashMap<String, Set<String>>()
        for (name in tableNames) {
            val cols = LinkedHashSet<String>()
            val escaped = name.replace("\"", "\"\"")
            runCatching {
                db.rawQuery("PRAGMA table_info(\"$escaped\")", null).use { c ->
                    val nameIdx = c.getColumnIndex("name")
                    while (c.moveToNext()) {
                        if (nameIdx >= 0) c.getString(nameIdx)?.lowercase()?.let(cols::add)
                    }
                }
            }
            result[name.lowercase()] = cols
        }
        return result
    }

    private fun detectFamily(tables: Map<String, Set<String>>): ForeignLibraryFamily? {
        fun has(table: String, vararg columns: String): Boolean =
            tables[table.lowercase()]?.containsAll(columns.map { it.lowercase() }) == true

        return when {
            has("song", "id", "title", "liked") &&
                has("playlist", "id", "name") &&
                has("playlist_song_map", "playlistId", "songId", "position") ->
                ForeignLibraryFamily.INNERTUNE

            has("song", "id", "title", "likedAt", "totalPlayTimeMs") &&
                has("playlist", "id", "name") &&
                has("songplaylistmap", "songId", "playlistId", "position") ->
                ForeignLibraryFamily.VIMUSIC

            has("song", "id", "name", "origin", "duration") &&
                has("user", "id", "active_since") &&
                has("user_song", "user_id", "song_id", "liked_at") &&
                has("user_playlist", "user_id", "playlist_id", "name") &&
                has("song_playlist_map", "song_id", "playlist_id", "position") ->
                ForeignLibraryFamily.KREATE

            has("songs", "id", "title", "liked_at", "total_playtime") &&
                has("playlists", "id", "name") &&
                has("song_playlist_map", "song_id", "playlist_id", "position") ->
                ForeignLibraryFamily.KREATE

            has("song", "videoId", "title", "liked") &&
                has("local_playlist", "id", "title") &&
                (
                    has("pair_song_local_playlist", "playlistId", "songId", "position") ||
                        (has("local_playlist", "tracks") && has("song", "artistName", "durationSeconds"))
                    ) ->
                ForeignLibraryFamily.SIMPMUSIC

            has("songs", "id", "title", "artistName", "durationSec", "liked", "likedAt", "lastPlayed") &&
                has("play_events", "id", "songId", "timestamp", "playedMs") ->
                ForeignLibraryFamily.PRISM

            else -> null
        }
    }

    // ------------------------------------------------------------------
    // InnerTune / OuterTune / ArchiveTune / VIVI Music / Metrolist
    // ------------------------------------------------------------------
    private fun readInnerTune(db: SQLiteDatabase, tables: Map<String, Set<String>>, companions: Map<String, File>): ForeignLibrary {
        val songArtists = mutableMapOf<String, MutableList<ForeignArtist>>()
        if ("song_artist_map" in tables && "artist" in tables) {
            queryRows(
                db,
                "SELECT m.songId AS songId, a.id AS id, a.name AS name " +
                    "FROM song_artist_map m JOIN artist a ON a.id = m.artistId " +
                    "ORDER BY m.songId, m.position",
            ) { row ->
                val songId = row.text("songId") ?: return@queryRows
                val name = row.text("name")?.takeIf(String::isNotBlank) ?: return@queryRows
                songArtists.getOrPut(songId) { mutableListOf() } +=
                    ForeignArtist(row.text("id")?.youtubeChannelId(), name)
            }
        }

        val songs = mutableListOf<ForeignSong>()
        queryRows(db, "SELECT * FROM song") { row ->
            val id = row.text("id") ?: return@queryRows
            songs += ForeignSong(
                id = id,
                title = row.text("title").orEmpty(),
                artists = songArtists[id].orEmpty(),
                albumId = row.text("albumId"),
                albumName = row.text("albumName"),
                durationSeconds = row.long("duration")?.toInt()?.takeIf { it > 0 },
                thumbnailUrl = row.text("thumbnailUrl").remoteArtwork(),
                explicit = row.long("explicit") == 1L,
                liked = row.long("liked") == 1L,
                likedAtMs = row.long("likedDate"),
                inLibraryAtMs = row.long("inLibrary"),
                totalPlayTimeMs = row.long("totalPlayTime") ?: 0L,
                isLocal = row.long("isLocal") == 1L,
            )
        }

        val members = mutableMapOf<String, MutableList<String>>()
        val tieBreaker = if (tables["playlist_song_map"]?.contains("id") == true) ", id" else ""
        queryRows(db, "SELECT playlistId, songId FROM playlist_song_map ORDER BY playlistId, position$tieBreaker") { row ->
            val pid = row.text("playlistId") ?: return@queryRows
            val sid = row.text("songId") ?: return@queryRows
            members.getOrPut(pid) { mutableListOf() } += sid
        }

        val playlists = mutableListOf<ForeignPlaylist>()
        queryRows(db, "SELECT * FROM playlist") { row ->
            val id = row.text("id") ?: return@queryRows
            val name = row.text("name").orEmpty().trim()
            if (name.isBlank()) return@queryRows
            val browseId = row.text("browseId").playlistBrowseId()?.takeIf { row.long("isLocal") != 1L }
            playlists += ForeignPlaylist(
                name = name,
                browseId = browseId,
                songIds = members[id].orEmpty(),
                isEditable = row.long("isEditable") != 0L,
                createdAtMs = row.long("createdAt") ?: row.long("createDate"),
                updatedAtMs = row.long("lastUpdateTime"),
                bookmarkedAtMs = row.long("bookmarkedAt"),
                thumbnailUrl = row.text("thumbnailUrl").remoteArtwork(),
            )
        }

        val plays = mutableListOf<ForeignPlay>()
        if ("event" in tables) {
            queryRows(db, "SELECT * FROM event ORDER BY timestamp, id") { row ->
                val sid = row.text("songId") ?: return@queryRows
                val ts = row.long("timestamp") ?: return@queryRows
                plays += ForeignPlay(sid, ts, row.long("playTime") ?: 0L)
            }
        }

        val artists = readBookmarks(db, tables, "artist", "name", "thumbnailUrl", "bookmarkedAt")
        val mergedSongs = mergeMetrolistLikedSongs(songs, companions)
        val account = extractAccountFromCompanions(companions)
        return ForeignLibrary(ForeignLibraryFamily.INNERTUNE, mergedSongs, playlists, plays, artists, account)
    }

    private fun mergeMetrolistLikedSongs(
        baseSongs: List<ForeignSong>,
        companions: Map<String, File>,
    ): List<ForeignSong> {
        val settingsFile =
            companions.entries
                .firstOrNull { it.key.substringAfterLast('/').equals("settings.json", ignoreCase = true) }
                ?.value
                ?: return baseSongs
        if (!settingsFile.isFile || settingsFile.length() > MAX_JSON_BYTES) return baseSongs

        val likedJsonStr =
            runCatching {
                val rootEl = json.parseToJsonElement(settingsFile.readText(Charsets.UTF_8))
                findJsonStringByKey(rootEl, "likedSongsJson")
            }.getOrNull()
                ?: return baseSongs

        val likedItems =
            runCatching { json.parseToJsonElement(likedJsonStr).jsonArray }.getOrNull()
                ?: return baseSongs
        if (likedItems.isEmpty()) return baseSongs

        val byId = LinkedHashMap<String, ForeignSong>(baseSongs.size + likedItems.size)
        for (s in baseSongs) byId[s.id] = s

        val now = System.currentTimeMillis()
        for (el in likedItems) {
            val obj = el as? JsonObject ?: continue
            val id = obj["id"]?.jsonPrimitive?.contentOrNull?.trim() ?: continue
            if (!isYouTubeVideoId(id)) continue

            val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val thumb = (obj["thumbnail"] ?: obj["thumbnailUrl"])?.jsonPrimitive?.contentOrNull.remoteArtwork()
            val duration = obj["duration"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()?.takeIf { it > 0 }
            val explicit = obj["explicit"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() == true
            val albumObj = obj["album"] as? JsonObject
            val albumName = albumObj?.get("name")?.jsonPrimitive?.contentOrNull
                ?: albumObj?.get("title")?.jsonPrimitive?.contentOrNull
            val albumId = albumObj?.get("id")?.jsonPrimitive?.contentOrNull
            val artists =
                (obj["artists"] as? JsonArray)?.mapNotNull { aEl ->
                    val aObj = aEl as? JsonObject ?: return@mapNotNull null
                    val aName = aObj["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank)
                        ?: return@mapNotNull null
                    val aId = aObj["id"]?.jsonPrimitive?.contentOrNull?.youtubeChannelId()
                    ForeignArtist(aId, aName)
                }.orEmpty()

            val prev = byId[id]
            byId[id] =
                if (prev == null) {
                    ForeignSong(
                        id = id,
                        title = title.ifBlank { id },
                        artists = artists,
                        albumId = albumId,
                        albumName = albumName,
                        durationSeconds = duration,
                        thumbnailUrl = thumb,
                        explicit = explicit,
                        liked = true,
                        likedAtMs = now,
                        inLibraryAtMs = now,
                    )
                } else {
                    prev.copy(
                        title = prev.title.ifBlank { title },
                        artists = prev.artists.ifEmpty { artists },
                        albumId = prev.albumId ?: albumId,
                        albumName = prev.albumName ?: albumName,
                        durationSeconds = prev.durationSeconds ?: duration,
                        thumbnailUrl = prev.thumbnailUrl ?: thumb,
                        explicit = prev.explicit || explicit,
                        liked = true,
                        likedAtMs = prev.likedAtMs ?: now,
                        inLibraryAtMs = prev.inLibraryAtMs ?: now,
                    )
                }
        }
        return byId.values.toList()
    }

    private fun findJsonStringByKey(element: JsonElement, targetKey: String): String? {
        when (element) {
            is JsonObject -> {
                val direct = element[targetKey]
                if (direct is JsonPrimitive && direct.isString) {
                    return direct.content
                }
                if (direct is JsonObject) {
                    val nestedVal = direct["value"]
                    if (nestedVal is JsonPrimitive && nestedVal.isString) return nestedVal.content
                }
                if (element["key"]?.jsonPrimitive?.contentOrNull == targetKey) {
                    val v = element["value"]
                    if (v is JsonPrimitive && v.isString) return v.content
                }
                for (child in element.values) {
                    val found = findJsonStringByKey(child, targetKey)
                    if (found != null) return found
                }
            }
            is JsonArray -> {
                for (child in element) {
                    val found = findJsonStringByKey(child, targetKey)
                    if (found != null) return found
                }
            }
            else -> Unit
        }
        return null
    }

    private fun extractAccountFromCompanions(companions: Map<String, File>): ForeignAccount? {
        val settingsJson =
            companions.entries
                .firstOrNull { it.key.substringAfterLast('/').equals("settings.json", ignoreCase = true) }
                ?.value
        if (settingsJson != null && settingsJson.isFile && settingsJson.length() <= MAX_JSON_BYTES) {
            val fromJson =
                runCatching {
                    val rootEl = json.parseToJsonElement(settingsJson.readText(Charsets.UTF_8))
                    val cookie = findJsonStringByKey(rootEl, "innerTubeCookie")?.trim()
                    if (!cookie.isNullOrBlank() && (cookie.contains("SAPISID=") || cookie.length > 20)) {
                        ForeignAccount(
                            innerTubeCookie = cookie,
                            accountName = findJsonStringByKey(rootEl, "accountName")?.trim()?.takeIf(String::isNotBlank),
                            accountEmail = findJsonStringByKey(rootEl, "accountEmail")?.trim()?.takeIf(String::isNotBlank),
                            accountChannelHandle = findJsonStringByKey(rootEl, "accountChannelHandle")?.trim()?.takeIf(String::isNotBlank),
                            visitorData = findJsonStringByKey(rootEl, "visitorData")?.trim()?.takeIf { it.isNotBlank() && it != "null" },
                            dataSyncId = findJsonStringByKey(rootEl, "dataSyncId")?.trim()?.takeIf { it.isNotBlank() && it != "null" },
                        )
                    } else null
                }.getOrNull()
            if (fromJson != null) return fromJson
        }

        val settingsXml =
            companions.entries
                .firstOrNull { it.key.substringAfterLast('/').equals("settings.xml", ignoreCase = true) }
                ?.value
        if (settingsXml != null && settingsXml.isFile && settingsXml.length() <= MAX_JSON_BYTES) {
            val fromXml =
                runCatching {
                    val map = LinkedHashMap<String, String>()
                    val parser = android.util.Xml.newPullParser()
                    parser.setInput(StringReader(settingsXml.readText(Charsets.UTF_8)))
                    var eventType = parser.eventType
                    while (eventType != XmlPullParser.END_DOCUMENT) {
                        if (eventType == XmlPullParser.START_TAG && parser.name == "string") {
                            val k = parser.getAttributeValue(null, "name")
                            val v = parser.getAttributeValue(null, "value")
                            if (k != null && v != null) map[k] = v
                        }
                        eventType = parser.next()
                    }
                    val cookie = map["innerTubeCookie"]?.trim()
                    if (!cookie.isNullOrBlank() && (cookie.contains("SAPISID=") || cookie.length > 20)) {
                        ForeignAccount(
                            innerTubeCookie = cookie,
                            accountName = map["accountName"]?.trim()?.takeIf(String::isNotBlank),
                            accountEmail = map["accountEmail"]?.trim()?.takeIf(String::isNotBlank),
                            accountChannelHandle = map["accountChannelHandle"]?.trim()?.takeIf(String::isNotBlank),
                            visitorData = map["visitorData"]?.trim()?.takeIf { it.isNotBlank() && it != "null" },
                            dataSyncId = map["dataSyncId"]?.trim()?.takeIf { it.isNotBlank() && it != "null" },
                        )
                    } else null
                }.getOrNull()
            if (fromXml != null) return fromXml
        }

        return null
    }

    private suspend fun applyImportedAccount(context: Context, account: ForeignAccount) {
        context.applicationContext.dataStore.edit { settings ->
            settings[InnerTubeCookieKey] = account.innerTubeCookie
            account.accountName?.let { settings[AccountNameKey] = it }
            account.accountEmail?.let { settings[AccountEmailKey] = it }
            account.accountChannelHandle?.let { settings[AccountChannelHandleKey] = it }
            account.visitorData?.let { settings[VisitorDataKey] = it }
            account.dataSyncId?.let { settings[DataSyncIdKey] = it }
        }
        YouTube.cookie = account.innerTubeCookie
        account.visitorData?.takeIf(String::isNotBlank)?.let { YouTube.visitorData = it }
        account.dataSyncId?.takeIf(String::isNotBlank)?.let { YouTube.dataSyncId = it }
    }

    // ------------------------------------------------------------------
    // ViMusic / RiMusic / Kreate v2
    // ------------------------------------------------------------------
    private enum class ViMusicSchema(
        val song: String,
        val playlist: String,
        val songPlaylistMap: String,
        val artist: String,
        val songArtistMap: String,
        val album: String,
        val songAlbumMap: String,
        val event: String,
        val songId: String,
        val playlistId: String,
        val artistId: String,
        val albumId: String,
        val likedAt: String,
        val totalPlayTime: String,
        val duration: String,
        val thumbnail: String,
        val browseId: String,
        val eventTimestamp: String,
        val eventPlayTime: String,
        val bookmarkedAt: String,
    ) {
        VIMUSIC(
            song = "Song",
            playlist = "Playlist",
            songPlaylistMap = "SongPlaylistMap",
            artist = "Artist",
            songArtistMap = "SongArtistMap",
            album = "Album",
            songAlbumMap = "SongAlbumMap",
            event = "Event",
            songId = "songId",
            playlistId = "playlistId",
            artistId = "artistId",
            albumId = "albumId",
            likedAt = "likedAt",
            totalPlayTime = "totalPlayTimeMs",
            duration = "durationText",
            thumbnail = "thumbnailUrl",
            browseId = "browseId",
            eventTimestamp = "timestamp",
            eventPlayTime = "playTime",
            bookmarkedAt = "bookmarkedAt",
        ),
        KREATE(
            song = "songs",
            playlist = "playlists",
            songPlaylistMap = "song_playlist_map",
            artist = "artists",
            songArtistMap = "song_artist_map",
            album = "albums",
            songAlbumMap = "song_album_map",
            event = "events",
            songId = "song_id",
            playlistId = "playlist_id",
            artistId = "artist_id",
            albumId = "album_id",
            likedAt = "liked_at",
            totalPlayTime = "total_playtime",
            duration = "duration",
            thumbnail = "thumbnail_url",
            browseId = "browse_id",
            eventTimestamp = "timestamp",
            eventPlayTime = "playtime",
            bookmarkedAt = "bookmarked_at",
        ),
    }

    private fun readViMusic(
        db: SQLiteDatabase,
        n: ViMusicSchema,
        tables: Map<String, Set<String>>,
    ): ForeignLibrary {
        val family = if (n == ViMusicSchema.KREATE) ForeignLibraryFamily.KREATE else ForeignLibraryFamily.VIMUSIC

        val songArtists = mutableMapOf<String, MutableList<ForeignArtist>>()
        if (n.songArtistMap.lowercase() in tables && n.artist.lowercase() in tables) {
            queryRows(
                db,
                "SELECT m.${n.songId} AS songId, a.id AS id, a.name AS name " +
                    "FROM ${n.songArtistMap} m JOIN ${n.artist} a ON a.id = m.${n.artistId} ORDER BY m.rowid",
            ) { row ->
                val sid = row.text("songId") ?: return@queryRows
                val name = row.text("name")?.takeIf(String::isNotBlank) ?: return@queryRows
                songArtists.getOrPut(sid) { mutableListOf() } +=
                    ForeignArtist(row.text("id")?.youtubeChannelId(), name)
            }
        }

        val songAlbums = mutableMapOf<String, Pair<String, String?>>()
        if (n.songAlbumMap.lowercase() in tables && n.album.lowercase() in tables) {
            queryRows(
                db,
                "SELECT m.${n.songId} AS songId, a.id AS id, a.title AS title " +
                    "FROM ${n.songAlbumMap} m JOIN ${n.album} a ON a.id = m.${n.albumId}",
            ) { row ->
                val sid = row.text("songId") ?: return@queryRows
                songAlbums[sid] = row.text("id").orEmpty() to row.text("title")
            }
        }

        val songs = mutableListOf<ForeignSong>()
        queryRows(db, "SELECT * FROM ${n.song}") { row ->
            val id = row.text("id") ?: return@queryRows
            val likedAt = row.long(n.likedAt)?.takeIf { it > 0L }
            val fallbackArtists =
                (row.text("artistsText") ?: row.text("artists_text"))
                    ?.split(",", "&")
                    ?.map(String::trim)
                    ?.filter(String::isNotBlank)
                    ?.map { ForeignArtist(null, it) }
                    .orEmpty()
            songs += ForeignSong(
                id = id,
                title = row.text("title").orEmpty(),
                artists = songArtists[id].orEmpty().ifEmpty { fallbackArtists },
                albumId = songAlbums[id]?.first,
                albumName = songAlbums[id]?.second ?: row.text("album")?.takeIf(String::isNotBlank),
                durationSeconds = row.text(n.duration)?.let(::parseDurationText),
                thumbnailUrl = row.text(n.thumbnail).remoteArtwork(),
                liked = likedAt != null,
                likedAtMs = likedAt,
                totalPlayTimeMs = row.long(n.totalPlayTime) ?: 0L,
                isLocal = row.long("is_local") == 1L || id.startsWith("LOCAL_"),
            )
        }

        val members = mutableMapOf<Long, MutableList<String>>()
        queryRows(
            db,
            "SELECT ${n.playlistId} AS playlistId, ${n.songId} AS songId FROM ${n.songPlaylistMap} ORDER BY ${n.playlistId}, position",
        ) { row ->
            val pid = row.long("playlistId") ?: return@queryRows
            val sid = row.text("songId") ?: return@queryRows
            members.getOrPut(pid) { mutableListOf() } += sid
        }

        val playlists = mutableListOf<ForeignPlaylist>()
        queryRows(db, "SELECT * FROM ${n.playlist}") { row ->
            val id = row.long("id") ?: return@queryRows
            val name = row.text("name").orEmpty().trim()
            if (name.isBlank()) return@queryRows
            val editable = (row.long("isEditable") ?: row.long("editable"))?.let { it == 1L }
            playlists += ForeignPlaylist(
                name = name,
                browseId = row.text(n.browseId).playlistBrowseId(),
                songIds = members[id].orEmpty(),
                isEditable = editable != false,
                thumbnailUrl = row.text("thumbnail").remoteArtwork(),
            )
        }

        val plays = mutableListOf<ForeignPlay>()
        if (n.event.lowercase() in tables) {
            queryRows(
                db,
                "SELECT ${n.songId} AS songId, ${n.eventTimestamp} AS ts, ${n.eventPlayTime} AS playTime " +
                    "FROM ${n.event} ORDER BY ${n.eventTimestamp}",
            ) { row ->
                val sid = row.text("songId") ?: return@queryRows
                val ts = row.long("ts") ?: return@queryRows
                plays += ForeignPlay(sid, ts, row.long("playTime") ?: 0L)
            }
        }

        val artists = readBookmarks(db, tables, n.artist, "name", n.thumbnail, n.bookmarkedAt)
        return ForeignLibrary(family, songs, playlists, plays, artists)
    }

    // ------------------------------------------------------------------
    // Kreate v3
    // ------------------------------------------------------------------
    private fun readKreate3(db: SQLiteDatabase): ForeignLibrary {
        var userId: String? = null
        queryRows(db, "SELECT id FROM user ORDER BY active_since DESC, last_seen DESC, id LIMIT 1") { row ->
            userId = row.text("id")
        }
        val uid = userId ?: return ForeignLibrary(ForeignLibraryFamily.KREATE, emptyList())

        val songArtists = mutableMapOf<String, MutableList<ForeignArtist>>()
        runCatching {
            queryRows(
                db,
                "SELECT m.song_id AS song_id, a.id AS id, COALESCE(u.name, a.name) AS name " +
                    "FROM song_artist_map m JOIN artist a ON a.id = m.artist_id " +
                    "LEFT JOIN user_artist u ON u.artist_id = a.id AND u.user_id = ?",
                arrayOf(uid),
            ) { row ->
                val sid = row.text("song_id") ?: return@queryRows
                val name = row.text("name")?.takeIf(String::isNotBlank) ?: return@queryRows
                songArtists.getOrPut(sid) { mutableListOf() } +=
                    ForeignArtist(row.text("id")?.youtubeChannelId(), name)
            }
        }

        val songs = mutableListOf<ForeignSong>()
        queryRows(
            db,
            "SELECT s.id AS id, COALESCE(u.name, s.name) AS title, u.artists AS artists, " +
                "u.liked_at AS liked_at, s.duration AS duration, s.is_explicit AS is_explicit, " +
                "s.album_id AS album_id, COALESCE(ua.name, a.name) AS album, " +
                "COALESCE(u.thumbnail, s.thumbnail) AS artwork, s.origin AS origin " +
                "FROM song s " +
                "LEFT JOIN user_song u ON u.song_id = s.id AND u.user_id = ? " +
                "LEFT JOIN album a ON a.id = s.album_id " +
                "LEFT JOIN user_album ua ON ua.album_id = a.id AND ua.user_id = ?",
            arrayOf(uid, uid),
        ) { row ->
            val id = row.text("id") ?: return@queryRows
            val likedAt = row.long("liked_at")?.takeIf { it > 0L }
            val fallbackArtists =
                parseJsonStringList(row.text("artists"))
                    .filterNotNull()
                    .filter(String::isNotBlank)
                    .map { ForeignArtist(null, it) }
            songs += ForeignSong(
                id = id,
                title = row.text("title").orEmpty(),
                artists = songArtists[id].orEmpty().ifEmpty { fallbackArtists },
                albumId = row.text("album_id"),
                albumName = row.text("album"),
                durationSeconds = row.long("duration")?.toInt()?.takeIf { it > 0 },
                thumbnailUrl = row.text("artwork").remoteArtwork(),
                explicit = row.long("is_explicit") == 1L,
                liked = likedAt != null,
                likedAtMs = likedAt,
                isLocal = row.text("origin")?.equals("LOCAL", ignoreCase = true) == true,
            )
        }

        val members = mutableMapOf<Long, MutableList<String>>()
        queryRows(
            db,
            "SELECT m.playlist_id AS playlist_id, m.song_id AS song_id " +
                "FROM song_playlist_map m JOIN user_playlist p ON p.playlist_id = m.playlist_id " +
                "WHERE p.user_id = ? ORDER BY m.playlist_id, m.position",
            arrayOf(uid),
        ) { row ->
            val pid = row.long("playlist_id") ?: return@queryRows
            val sid = row.text("song_id") ?: return@queryRows
            members.getOrPut(pid) { mutableListOf() } += sid
        }

        val playlists = mutableListOf<ForeignPlaylist>()
        queryRows(
            db,
            "SELECT * FROM user_playlist WHERE user_id = ? AND origin IN ('LOCAL', 'YOUTUBE')",
            arrayOf(uid),
        ) { row ->
            val pid = row.long("playlist_id") ?: return@queryRows
            val name = row.text("name").orEmpty().trim()
            if (name.isBlank()) return@queryRows
            val browseId = row.text("remote_id").playlistBrowseId()?.takeIf { row.text("origin") == "YOUTUBE" }
            playlists += ForeignPlaylist(
                name = name,
                browseId = browseId,
                songIds = members[pid].orEmpty(),
                createdAtMs = row.long("created_at"),
                updatedAtMs = row.long("updated_at"),
                thumbnailUrl = row.text("thumbnail").remoteArtwork(),
            )
        }

        val plays = mutableListOf<ForeignPlay>()
        runCatching {
            queryRows(
                db,
                "SELECT * FROM playback_history WHERE user_id = ? ORDER BY created_at, id",
                arrayOf(uid),
            ) { row ->
                val sid = row.text("song_id") ?: return@queryRows
                val ts = row.long("created_at") ?: return@queryRows
                plays += ForeignPlay(sid, ts, (row.long("time_spent") ?: 0L) * 1000L)
            }
        }

        val artists = mutableListOf<ForeignBookmark>()
        runCatching {
            queryRows(
                db,
                "SELECT a.id AS id, COALESCE(u.name, a.name) AS displayName, " +
                    "COALESCE(u.thumbnail, a.thumbnail) AS artwork, u.bookmarked_at AS savedAt " +
                    "FROM user_artist u JOIN artist a ON a.id = u.artist_id " +
                    "WHERE u.user_id = ? AND u.bookmarked_at IS NOT NULL",
                arrayOf(uid),
            ) { row ->
                val id = row.text("id") ?: return@queryRows
                val name = row.text("displayName").orEmpty()
                val savedAt = row.long("savedAt") ?: System.currentTimeMillis()
                artists += ForeignBookmark(id, name, row.text("artwork").remoteArtwork(), savedAt)
            }
        }

        return ForeignLibrary(ForeignLibraryFamily.KREATE, songs, playlists, plays, artists)
    }

    // ------------------------------------------------------------------
    // SimpMusic
    // ------------------------------------------------------------------
    private fun readSimpMusic(db: SQLiteDatabase, tables: Map<String, Set<String>>): ForeignLibrary {
        val now = System.currentTimeMillis()
        val songs = mutableListOf<ForeignSong>()
        queryRows(db, "SELECT * FROM song") { row ->
            val id = row.text("videoId") ?: return@queryRows
            val artistIds = parseJsonStringList(row.text("artistId"))
            val artistNames = parseJsonStringList(row.text("artistName"))
            val artists =
                artistNames.mapIndexedNotNull { idx, rawName ->
                    val name = rawName?.trim()?.takeIf(String::isNotBlank) ?: return@mapIndexedNotNull null
                    ForeignArtist(artistIds.getOrNull(idx)?.youtubeChannelId(), name)
                }
            val liked = row.long("liked") == 1L
            songs += ForeignSong(
                id = id,
                title = row.text("title").orEmpty(),
                artists = artists,
                albumId = row.text("albumId"),
                albumName = row.text("albumName"),
                durationSeconds = row.long("durationSeconds")?.toInt()?.takeIf { it > 0 }
                    ?: row.text("duration")?.let(::parseDurationText),
                thumbnailUrl = row.text("thumbnails").remoteArtwork(),
                explicit = row.long("isExplicit") == 1L,
                liked = liked,
                likedAtMs = row.long("favoriteAt").takeIf { liked },
                inLibraryAtMs = row.long("inLibrary"),
                totalPlayTimeMs = (row.long("totalPlayTime") ?: 0L) * 1000L,
            )
        }

        val members = mutableMapOf<Long, MutableList<String>>()
        val hasPlaylistMap = "pair_song_local_playlist" in tables
        if (hasPlaylistMap) {
            queryRows(db, "SELECT playlistId, songId FROM pair_song_local_playlist ORDER BY playlistId, position, id") { row ->
                val pid = row.long("playlistId") ?: return@queryRows
                val sid = row.text("songId") ?: return@queryRows
                members.getOrPut(pid) { mutableListOf() } += sid
            }
        }

        val playlists = mutableListOf<ForeignPlaylist>()
        queryRows(db, "SELECT * FROM local_playlist") { row ->
            val id = row.long("id") ?: return@queryRows
            val name = row.text("title").orEmpty().trim()
            if (name.isBlank()) return@queryRows
            val trackIds =
                if (hasPlaylistMap && !members[id].isNullOrEmpty()) {
                    members[id].orEmpty()
                } else {
                    parseJsonStringList(row.text("tracks")).filterNotNull()
                }
            playlists += ForeignPlaylist(
                name = name,
                browseId = row.text("youtubePlaylistId").playlistBrowseId(),
                songIds = trackIds,
                isEditable = true,
                thumbnailUrl = row.text("thumbnail").remoteArtwork(),
            )
        }

        if ("playlist" in tables) {
            runCatching {
                queryRows(db, "SELECT * FROM playlist WHERE liked = 1") { row ->
                    val name = row.text("title").orEmpty().trim()
                    if (name.isBlank()) return@queryRows
                    playlists += ForeignPlaylist(
                        name = name,
                        browseId = row.text("id").playlistBrowseId(),
                        songIds = parseJsonStringList(row.text("tracks")).filterNotNull(),
                        isEditable = false,
                        thumbnailUrl = row.text("thumbnails").remoteArtwork(),
                    )
                }
            }
        }

        val plays = mutableListOf<ForeignPlay>()
        if ("playback_event" in tables) {
            runCatching {
                queryRows(db, "SELECT videoId, timestamp, listenedSecond FROM playback_event ORDER BY timestamp, eventId") { row ->
                    val sid = row.text("videoId") ?: return@queryRows
                    val ts = row.long("timestamp") ?: return@queryRows
                    plays += ForeignPlay(sid, ts, (row.long("listenedSecond") ?: 0L) * 1000L)
                }
            }
        }

        val artists = mutableListOf<ForeignBookmark>()
        if ("artist" in tables) {
            runCatching {
                queryRows(db, "SELECT * FROM artist WHERE followed = 1") { row ->
                    val cid = row.text("channelId") ?: return@queryRows
                    val name = row.text("name").orEmpty()
                    artists += ForeignBookmark(
                        id = cid,
                        name = name,
                        thumbnailUrl = row.text("thumbnails").remoteArtwork(),
                        bookmarkedAtMs = row.long("followedAt") ?: now,
                    )
                }
            }
        }

        return ForeignLibrary(ForeignLibraryFamily.SIMPMUSIC, songs, playlists, plays, artists)
    }

    // ------------------------------------------------------------------
    // Prism (+ optional companion JSON playlists from zip)
    // ------------------------------------------------------------------
    private fun readPrism(
        db: SQLiteDatabase,
        companions: Map<String, File>,
    ): ForeignLibrary {
        val plays = mutableListOf<ForeignPlay>()
        queryRows(db, "SELECT songId, timestamp, playedMs FROM play_events ORDER BY timestamp, id") { row ->
            val sid = row.text("songId") ?: return@queryRows
            val ts = row.long("timestamp") ?: return@queryRows
            plays += ForeignPlay(sid, ts, row.long("playedMs") ?: 0L)
        }
        val playTimeBySong = plays.groupBy { it.songId }.mapValues { (_, list) -> list.sumOf { it.playTimeMs } }

        val songsById = LinkedHashMap<String, ForeignSong>()
        queryRows(db, "SELECT * FROM songs") { row ->
            val id = row.text("id") ?: return@queryRows
            val artists =
                row.text("artistsJson")?.let(::parsePrismArtistsJson).orEmpty().ifEmpty {
                    val artistName = row.text("artistName")?.trim()
                    if (!artistName.isNullOrBlank() && artistName != "Unknown artist") {
                        artistName.split(",", "&").mapIndexedNotNull { idx, part ->
                            val clean = part.trim().takeIf(String::isNotBlank) ?: return@mapIndexedNotNull null
                            ForeignArtist(row.text("artistId")?.youtubeChannelId().takeIf { idx == 0 }, clean)
                        }
                    } else {
                        emptyList()
                    }
                }
            songsById[id] = ForeignSong(
                id = id,
                title = row.text("title").orEmpty(),
                artists = artists,
                albumId = row.text("albumId"),
                albumName = row.text("albumTitle"),
                durationSeconds = row.long("durationSec")?.toInt()?.takeIf { it > 0 },
                thumbnailUrl = row.text("thumbnail").remoteArtwork(),
                liked = row.long("liked") == 1L,
                likedAtMs = row.long("likedAt")?.takeIf { it > 0L },
                totalPlayTimeMs = playTimeBySong[id] ?: 0L,
            )
        }

        val playlists = mutableListOf<ForeignPlaylist>()
        for ((entryName, file) in companions) {
            if (!entryName.lowercase().endsWith(".json") || file.length() > MAX_JSON_BYTES) continue
            runCatching {
                val rootEl = json.parseToJsonElement(file.readText(Charsets.UTF_8))
                val arr = when (rootEl) {
                    is JsonArray -> rootEl
                    is JsonObject -> rootEl["playlists"] as? JsonArray
                    else -> null
                } ?: return@runCatching
                for (el in arr) {
                    val obj = el as? JsonObject ?: continue
                    val name = (obj["name"] ?: obj["title"])?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    if (name.isBlank()) continue
                    val tracks =
                        (obj["songIds"] ?: obj["songs"] ?: obj["tracks"])?.let { field ->
                            (field as? JsonArray)?.mapNotNull { item ->
                                when (item) {
                                    is JsonPrimitive -> item.contentOrNull
                                    is JsonObject -> {
                                        val sid = (item["id"] ?: item["videoId"])?.jsonPrimitive?.contentOrNull
                                        if (sid != null && sid !in songsById && isYouTubeVideoId(sid)) {
                                            songsById[sid] = ForeignSong(
                                                id = sid,
                                                title = item["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                                                thumbnailUrl = (item["thumbnail"] ?: item["thumbnailUrl"])?.jsonPrimitive?.contentOrNull.remoteArtwork(),
                                            )
                                        }
                                        sid
                                    }
                                    else -> null
                                }
                            }
                        }.orEmpty()
                    if (tracks.isNotEmpty()) {
                        playlists += ForeignPlaylist(
                            name = name,
                            browseId = obj["browseId"]?.jsonPrimitive?.contentOrNull.playlistBrowseId(),
                            songIds = tracks,
                            thumbnailUrl = (obj["thumbnail"] ?: obj["thumbnailUrl"])?.jsonPrimitive?.contentOrNull.remoteArtwork(),
                        )
                    }
                }
            }
        }

        return ForeignLibrary(
            family = ForeignLibraryFamily.PRISM,
            songs = songsById.values.toList(),
            playlists = playlists,
            plays = plays,
        )
    }

    private fun parsePrismArtistsJson(raw: String): List<ForeignArtist> =
        runCatching {
            json.parseToJsonElement(raw).jsonArray.mapNotNull { el ->
                val obj = el.jsonObject
                val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank)
                    ?: return@mapNotNull null
                val id = obj["id"]?.jsonPrimitive?.contentOrNull?.youtubeChannelId()
                ForeignArtist(id, name)
            }
        }.getOrDefault(emptyList())

    // ------------------------------------------------------------------
    // BitChord / compatible Replay JSON
    // ------------------------------------------------------------------
    private fun parseBitChordJson(text: String): ForeignLibrary? {
        val dto = runCatching { json.decodeFromString<BitChordBackupDto>(text) }.getOrNull() ?: return null
        val supported =
            when (dto.app.lowercase()) {
                "bitchord", "bitchard", "chordplay", "laya", "rechord", "tunetable", "zenith" -> dto.version == 1
                "auden" -> dto.version == 2
                else -> false
            }
        if (!supported) return null

        val songs = LinkedHashMap<String, ForeignSong>()
        val plays = mutableListOf<ForeignPlay>()

        for (bucket in dto.listening.sortedBy { it.month }) {
            for (track in bucket.tracks) {
                if (!isYouTubeVideoId(track.id)) continue
                val prev = songs[track.id]
                val total = (prev?.totalPlayTimeMs ?: 0L) + track.ms.coerceAtLeast(0L)
                val artist = track.artist.takeIf(String::isNotBlank)?.let {
                    ForeignArtist(track.artistId?.youtubeChannelId(), it)
                }
                songs[track.id] = ForeignSong(
                    id = track.id,
                    title = track.title.ifBlank { prev?.title.orEmpty() },
                    artists = artist?.let(::listOf) ?: prev?.artists.orEmpty(),
                    albumId = track.albumId ?: prev?.albumId,
                    albumName = track.album ?: prev?.albumName,
                    thumbnailUrl = track.art.remoteArtwork() ?: prev?.thumbnailUrl,
                    totalPlayTimeMs = total,
                )
                if (track.last > 0L) {
                    plays += ForeignPlay(track.id, track.last, 0L)
                }
            }
        }

        fun mergeTrack(track: BitChordBackupDto.SavedTrackDto, liked: Boolean = false): String? {
            val id = track.videoId.takeIf(::isYouTubeVideoId) ?: return null
            val prev = songs[id] ?: ForeignSong(id = id, title = track.title)
            songs[id] = prev.copy(
                title = prev.title.ifBlank { track.title },
                artists = prev.artists.ifEmpty {
                    listOfNotNull(
                        track.artist.takeIf(String::isNotBlank)?.let {
                            ForeignArtist(track.artistId?.youtubeChannelId(), it)
                        },
                    )
                },
                albumId = prev.albumId ?: track.albumId,
                albumName = prev.albumName ?: track.albumName,
                thumbnailUrl = prev.thumbnailUrl ?: track.thumbnailUrl.remoteArtwork(),
                durationSeconds = prev.durationSeconds ?: track.durationText?.let(::parseDurationText),
                liked = prev.liked || liked,
            )
            return id
        }

        dto.favorites.forEach { mergeTrack(it, liked = true) }

        val playlists = mutableListOf<ForeignPlaylist>()
        for (pl in dto.playlists) {
            val ids = pl.songs.mapNotNull { mergeTrack(it) }
            if (pl.title.isNotBlank() && ids.isNotEmpty()) {
                playlists += ForeignPlaylist(name = pl.title.trim(), songIds = ids)
            }
        }

        if (!dto.localPlaylists.isNullOrBlank()) {
            runCatching {
                val parsed = json.decodeFromString<List<BitChordBackupDto.SavedPlaylistDto>>(dto.localPlaylists)
                for (pl in parsed) {
                    val ids = pl.songs.mapNotNull { mergeTrack(it) }
                    if (pl.title.isNotBlank() && ids.isNotEmpty()) {
                        playlists += ForeignPlaylist(name = pl.title.trim(), songIds = ids)
                    }
                }
            }
        }

        return ForeignLibrary(
            family = ForeignLibraryFamily.BITCHORD,
            songs = songs.values.toList(),
            playlists = playlists,
            plays = plays,
        )
    }

    // ------------------------------------------------------------------
    // Non-destructive merge into M3-Play MusicDatabase
    // ------------------------------------------------------------------
    private suspend fun mergeIntoDatabase(
        database: MusicDatabase,
        library: ForeignLibrary,
        onProgress: (step: String, percent: Int, indeterminate: Boolean) -> Unit,
    ): ForeignImportSummary {
        // Read ALL playlists including any previously imported rows where bookmarkedAt was NULL
        val allExistingPlaylists = mutableListOf<PlaylistEntity>()
        val existingPlaylistSongIds = mutableMapOf<String, MutableSet<String>>()
        val existingPlaylistMaxPos = mutableMapOf<String, Int>()
        runCatching {
            val rdb = database.openHelper.readableDatabase
            rdb.query("SELECT id FROM playlist").use { c ->
                while (c.moveToNext()) {
                    val pid = c.getString(0) ?: continue
                    database.getPlaylistByIdBlocking(pid)?.playlist?.let(allExistingPlaylists::add)
                }
            }
        }
        if (allExistingPlaylists.isEmpty()) {
            allExistingPlaylists.addAll(database.playlistsByCreateDateAsc().first().map { it.playlist })
        }

        val existingByBrowseId =
            allExistingPlaylists
                .mapNotNull { pl -> pl.browseId?.let { it to pl } }
                .toMap()
                .toMutableMap()
        val existingByName =
            allExistingPlaylists
                .associate { it.name.lowercase() to it }
                .toMutableMap()

        for (pl in allExistingPlaylists) {
            val rows = database.playlistSongs(pl.id).first()
            existingPlaylistSongIds[pl.id] = rows.mapTo(mutableSetOf()) { it.map.songId }
            existingPlaylistMaxPos[pl.id] = rows.maxOfOrNull { it.map.position } ?: -1
        }

        val existingEventKeys =
            database.events().first()
                .mapTo(HashSet()) { eventKey(it.event.songId, it.event.timestamp) }

        val validSongs = library.songs.filter { !it.isLocal && isYouTubeVideoId(it.id) }
        val knownSongIds = HashSet<String>()

        var songsMerged = 0
        var likesMerged = 0
        var playlistsMerged = 0
        var playlistTracksAdded = 0
        var historyEventsAdded = 0
        var artistsBookmarked = 0

        onProgress("Merging ${validSongs.size} songs...", 65, false)

        database.withTransaction {
            for (song in validSongs) {
                val existing = getSongByIdBlocking(song.id)
                val importedLikedDate = song.likedAtMs?.let(::epochToLocalDateTime)
                val importedInLibrary = song.inLibraryAtMs?.let(::epochToLocalDateTime)

                if (existing == null) {
                    val now = LocalDateTime.now()
                    val entity = SongEntity(
                        id = song.id,
                        title = song.title.ifBlank { song.id },
                        duration = song.durationSeconds ?: -1,
                        thumbnailUrl = song.thumbnailUrl,
                        albumId = null,
                        albumName = song.albumName,
                        explicit = song.explicit,
                        liked = song.liked,
                        likedDate = if (song.liked) importedLikedDate ?: now else null,
                        totalPlayTime = song.totalPlayTimeMs.coerceAtLeast(0L),
                        inLibrary = importedInLibrary ?: if (song.liked) now else null,
                        dateDownload = null,
                        isLocal = false,
                    )
                    insert(entity)
                    songsMerged++
                    if (song.liked) likesMerged++
                } else {
                    val cur = existing.song
                    val newLiked = cur.liked || song.liked
                    val newlyLiked = !cur.liked && song.liked
                    val updated = cur.copy(
                        title = cur.title.ifBlank { song.title.ifBlank { cur.id } },
                        duration = if (cur.duration > 0) cur.duration else (song.durationSeconds ?: cur.duration),
                        thumbnailUrl = cur.thumbnailUrl ?: song.thumbnailUrl,
                        albumName = cur.albumName ?: song.albumName,
                        explicit = cur.explicit || song.explicit,
                        liked = newLiked,
                        likedDate = cur.likedDate ?: if (newLiked) importedLikedDate ?: LocalDateTime.now() else null,
                        totalPlayTime = maxOf(cur.totalPlayTime, song.totalPlayTimeMs.coerceAtLeast(0L)),
                        inLibrary = cur.inLibrary ?: importedInLibrary ?: if (newLiked) LocalDateTime.now() else null,
                    )
                    if (updated != cur) {
                        update(updated)
                        songsMerged++
                    }
                    if (newlyLiked) likesMerged++
                }
                knownSongIds += song.id

                if (song.artists.isNotEmpty() && songArtistMap(song.id).isEmpty()) {
                    val linkedArtistIds = HashSet<String>()
                    song.artists.forEachIndexed { idx, fa ->
                        val artistId = ensureArtist(this, fa.channelId, fa.name, null, null)
                        if (artistId != null && linkedArtistIds.add(artistId)) {
                            runCatching { insert(SongArtistMap(songId = song.id, artistId = artistId, position = idx)) }
                        }
                    }
                }
            }

            for (bookmark in library.artists) {
                val bmTime = epochToLocalDateTime(bookmark.bookmarkedAtMs)
                val existing =
                    bookmark.id.takeIf(String::isNotBlank)?.let(::getArtistById)
                        ?: bookmark.name.takeIf(String::isNotBlank)?.let(::artistByName)
                if (existing == null) {
                    if (bookmark.name.isNotBlank()) {
                        val id = bookmark.id.takeIf { it.startsWith("UC") } ?: ArtistEntity.generateArtistId()
                        insert(
                            ArtistEntity(
                                id = id,
                                name = bookmark.name,
                                thumbnailUrl = bookmark.thumbnailUrl,
                                channelId = id.takeIf { it.startsWith("UC") },
                                bookmarkedAt = bmTime,
                            ),
                        )
                        artistsBookmarked++
                    }
                } else if (existing.bookmarkedAt == null) {
                    update(
                        existing.copy(
                            thumbnailUrl = existing.thumbnailUrl ?: bookmark.thumbnailUrl,
                            bookmarkedAt = bmTime,
                        ),
                    )
                    artistsBookmarked++
                }
            }

            for (pl in library.playlists) {
                val validTrackIds = pl.songIds.filter(::isYouTubeVideoId)
                if (pl.name.isBlank() || validTrackIds.isEmpty()) continue

                for (sid in validTrackIds) {
                    if (sid !in knownSongIds && getSongByIdBlocking(sid) == null) {
                        insert(
                            SongEntity(
                                id = sid,
                                title = sid,
                                dateDownload = null,
                                isLocal = false,
                            ),
                        )
                    }
                    knownSongIds += sid
                }

                val existingPl =
                    pl.browseId?.let { existingByBrowseId[it] }
                        ?: existingByName[pl.name.lowercase()]

                val importedBookmarkedAt =
                    pl.bookmarkedAtMs?.let(::epochToLocalDateTime)
                        ?: pl.createdAtMs?.let(::epochToLocalDateTime)
                        ?: LocalDateTime.now()

                val targetPlaylistId: String
                val isNewPlaylist: Boolean
                var unhiddenExisting = false
                if (existingPl != null) {
                    targetPlaylistId = existingPl.id
                    isNewPlaylist = false
                    if (existingPl.bookmarkedAt == null) {
                        val updatedPl = existingPl.copy(
                            bookmarkedAt = importedBookmarkedAt,
                            thumbnailUrl = existingPl.thumbnailUrl ?: pl.thumbnailUrl,
                        )
                        update(updatedPl)
                        existingByName[updatedPl.name.lowercase()] = updatedPl
                        updatedPl.browseId?.let { existingByBrowseId[it] = updatedPl }
                        unhiddenExisting = true
                    }
                } else {
                    val safeBrowseId = pl.browseId?.takeIf { it !in existingByBrowseId }
                    var created = PlaylistEntity(
                        id = PlaylistEntity.generatePlaylistId(),
                        name = pl.name,
                        browseId = safeBrowseId,
                        createdAt = pl.createdAtMs?.let(::epochToLocalDateTime) ?: LocalDateTime.now(),
                        lastUpdateTime = pl.updatedAtMs?.let(::epochToLocalDateTime) ?: LocalDateTime.now(),
                        isEditable = pl.isEditable,
                        bookmarkedAt = importedBookmarkedAt,
                        thumbnailUrl = pl.thumbnailUrl,
                    )
                    insert(created)
                    if (getPlaylistByIdBlocking(created.id) == null) {
                        // Retry as local playlist if a browseId unique index collision ignored the insert
                        created = created.copy(id = PlaylistEntity.generatePlaylistId(), browseId = null)
                        insert(created)
                    }
                    if (getPlaylistByIdBlocking(created.id) == null) continue
                    targetPlaylistId = created.id
                    existingByName[created.name.lowercase()] = created
                    created.browseId?.let { existingByBrowseId[it] = created }
                    existingPlaylistSongIds[targetPlaylistId] = mutableSetOf()
                    existingPlaylistMaxPos[targetPlaylistId] = -1
                    playlistsMerged++
                    isNewPlaylist = true
                }

                val presentSet = existingPlaylistSongIds.getOrPut(targetPlaylistId) { mutableSetOf() }
                var nextPos = (existingPlaylistMaxPos[targetPlaylistId] ?: -1) + 1
                var addedHere = 0
                for (sid in validTrackIds) {
                    if (isNewPlaylist || presentSet.add(sid)) {
                        runCatching {
                            insert(
                                PlaylistSongMap(
                                    playlistId = targetPlaylistId,
                                    songId = sid,
                                    position = nextPos++,
                                ),
                            )
                            presentSet.add(sid)
                            addedHere++
                        }
                    }
                }
                existingPlaylistMaxPos[targetPlaylistId] = nextPos - 1
                playlistTracksAdded += addedHere
                if (!isNewPlaylist && (addedHere > 0 || unhiddenExisting)) playlistsMerged++
            }

            for (play in library.plays) {
                if (!isYouTubeVideoId(play.songId) || play.timestampMs <= 0L) continue
                if (play.songId !in knownSongIds && getSongByIdBlocking(play.songId) == null) {
                    insert(
                        SongEntity(
                            id = play.songId,
                            title = play.songId,
                            dateDownload = null,
                            isLocal = false,
                        ),
                    )
                    knownSongIds += play.songId
                }
                val ts = epochToLocalDateTime(play.timestampMs)
                val key = eventKey(play.songId, ts)
                if (existingEventKeys.add(key)) {
                    runCatching {
                        insert(
                            Event(
                                songId = play.songId,
                                timestamp = ts,
                                playTime = play.playTimeMs.coerceAtLeast(0L),
                            ),
                        )
                        historyEventsAdded++
                    }
                }
            }
        }

        onProgress("Import complete", 100, false)
        return ForeignImportSummary(
            sourceName = library.family.displayName,
            songsMerged = songsMerged,
            likesMerged = likesMerged,
            playlistsMerged = playlistsMerged,
            playlistTracksAdded = playlistTracksAdded,
            historyEventsAdded = historyEventsAdded,
            artistsBookmarked = artistsBookmarked,
            totalSongsFound = validSongs.size,
            totalPlaylistsFound = library.playlists.size,
        )
    }

    private fun ensureArtist(
        db: MusicDatabase,
        channelId: String?,
        name: String,
        thumbnailUrl: String?,
        bookmarkedAt: LocalDateTime?,
    ): String? {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return null
        val byId = channelId?.let { db.getArtistById(it) }
        if (byId != null) return byId.id
        val byName = db.artistByName(cleanName)
        if (byName != null) return byName.id

        val id = channelId?.takeIf { it.startsWith("UC") } ?: ArtistEntity.generateArtistId()
        db.insert(
            ArtistEntity(
                id = id,
                name = cleanName,
                thumbnailUrl = thumbnailUrl,
                channelId = id.takeIf { it.startsWith("UC") },
                bookmarkedAt = bookmarkedAt,
            ),
        )
        return id
    }

    private fun readBookmarks(
        db: SQLiteDatabase,
        tables: Map<String, Set<String>>,
        table: String,
        nameColumn: String,
        thumbnailColumn: String,
        bookmarkColumn: String,
    ): List<ForeignBookmark> {
        if (tables[table.lowercase()]?.contains(bookmarkColumn.lowercase()) != true) return emptyList()
        val out = mutableListOf<ForeignBookmark>()
        runCatching {
            queryRows(db, "SELECT * FROM $table WHERE $bookmarkColumn IS NOT NULL") { row ->
                val id = row.text("id") ?: return@queryRows
                val name = row.text(nameColumn).orEmpty()
                val bm = row.long(bookmarkColumn) ?: return@queryRows
                if (bm > 0L) {
                    out += ForeignBookmark(id, name, row.text(thumbnailColumn).remoteArtwork(), bm)
                }
            }
        }
        return out
    }

    private class RowCursor(private val cursor: Cursor) {
        private val indexMap: Map<String, Int> =
            (0 until cursor.columnCount).associate { cursor.getColumnName(it).lowercase() to it }

        fun text(col: String): String? {
            val idx = indexMap[col.lowercase()] ?: return null
            if (cursor.isNull(idx)) return null
            return cursor.getString(idx)
        }

        fun long(col: String): Long? {
            val idx = indexMap[col.lowercase()] ?: return null
            if (cursor.isNull(idx)) return null
            return runCatching { cursor.getLong(idx) }
                .getOrElse { cursor.getString(idx)?.toLongOrNull() }
        }
    }

    private fun queryRows(
        db: SQLiteDatabase,
        sql: String,
        args: Array<String>? = null,
        block: (RowCursor) -> Unit,
    ) {
        db.rawQuery(sql, args).use { cursor ->
            val row = RowCursor(cursor)
            while (cursor.moveToNext()) {
                block(row)
            }
        }
    }

    private fun parseJsonStringList(raw: String?): List<String?> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            json.parseToJsonElement(raw).jsonArray.map { (it as? JsonPrimitive)?.contentOrNull }
        }.getOrDefault(emptyList())
    }

    private fun parseDurationText(text: String): Int? {
        val parts = text.trim().split(':').mapNotNull { it.trim().toIntOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> text.trim().toIntOrNull()?.takeIf { it > 0 }
        }
    }

    private fun epochToLocalDateTime(raw: Long): LocalDateTime {
        val millis = if (raw in 1L..9_999_999_999L) raw * 1000L else raw
        return Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDateTime()
    }

    private fun eventKey(songId: String, ts: LocalDateTime): String =
        "$songId@${ts.atZone(ZoneOffset.UTC).toEpochSecond()}"

    private fun String?.playlistBrowseId(): String? =
        this?.removePrefix("VL")?.trim()?.takeIf(String::isNotBlank)

    private fun String?.remoteArtwork(): String? =
        this?.trim()?.takeIf { it.startsWith("https://") || it.startsWith("http://") }

    private fun String.youtubeChannelId(): String? =
        trim().takeIf { it.startsWith("UC") }
}

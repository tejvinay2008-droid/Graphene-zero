package com.echo.musicplayer.scanner

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.ui.graphics.Color
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.data.ScanningStatus
import com.echo.musicplayer.model.Album
import com.echo.musicplayer.model.Artist
import com.echo.musicplayer.model.DirectoryFolder
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.settings.EchoPreferencesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Android MediaStore implementation of MusicScanner.
 * Scans offline local music directly from Android MediaStore.
 */
class AndroidMediaStoreScanner(
    private val context: Context,
    private val repository: MusicRepository = MusicRepository.instance
) : MusicScanner {

    private val albumArtUriBase = Uri.parse("content://media/external/audio/albumart")

    override suspend fun scanMusic(isManualRescan: Boolean): ScanResult = withContext(Dispatchers.IO) {
        if (isManualRescan) {
            repository.setScanningStatus(ScanningStatus.Scanning(0f, 0))
        }

        val tracks = mutableListOf<Track>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.SIZE
        )

        val prefs = EchoPreferencesManager.instance
        val minDurationMs = if (prefs.filterShortTracks.value) 30_000 else 10_000
        val scanHidden = prefs.scanHiddenFolders.value
        val excluded = prefs.excludedFolders.value.map { it.lowercase() }
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= $minDurationMs"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"

        try {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                val trackCol = cursor.getColumnIndex(MediaStore.Audio.Media.TRACK)
                val yearCol = cursor.getColumnIndex(MediaStore.Audio.Media.YEAR)

                val totalCount = cursor.count
                var processed = 0

                while (cursor.moveToNext()) {
                    if (idCol < 0) continue
                    val id = cursor.getLong(idCol)
                    val title = if (titleCol >= 0) cursor.getString(titleCol) ?: "Unknown Track" else "Unknown Track"
                    val artist = if (artistCol >= 0) cursor.getString(artistCol) ?: "Unknown Artist" else "Unknown Artist"
                    val album = if (albumCol >= 0) cursor.getString(albumCol) ?: "Unknown Album" else "Unknown Album"
                    val albumId = if (albumIdCol >= 0) cursor.getLong(albumIdCol) else 0L
                    val durationMs = if (durationCol >= 0) cursor.getInt(durationCol) else 0
                    val dataPath = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else ""
                    val lowerPath = dataPath.lowercase()
                    if (!scanHidden && lowerPath.contains("/.")) continue
                    if (excluded.any { ex -> ex.isNotBlank() && lowerPath.contains(ex) }) continue
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "audio/*" else "audio/*"
                    val trackNum = if (trackCol >= 0) cursor.getInt(trackCol) else 0
                    val year = if (yearCol >= 0) cursor.getInt(yearCol) else 0

                    val contentUri = ContentUris.withAppendedId(collection, id).toString()
                    val artworkUri = ContentUris.withAppendedId(albumArtUriBase, albumId).toString()

                    val formatLabel = when {
                        mime.contains("flac", ignoreCase = true) -> "FLAC Lossless"
                        mime.contains("wav", ignoreCase = true) -> "WAV PCM"
                        mime.contains("ogg", ignoreCase = true) -> "OGG Vorbis"
                        mime.contains("mp4", ignoreCase = true) || mime.contains("m4a", ignoreCase = true) -> "AAC 256kbps"
                        else -> "MP3 320kbps"
                    }

                    // Consistent color seeds for albums
                    val hue = (albumId % 360).toFloat()
                    val track = Track(
                        id = "local_$id",
                        title = title,
                        artist = artist,
                        album = album,
                        durationSeconds = (durationMs / 1000).coerceAtLeast(1),
                        audioFormat = formatLabel,
                        filePath = dataPath,
                        primaryColor = Color(0xFF2D2328),
                        secondaryColor = Color(0xFF4C4B4D),
                        isFavorite = false,
                        isExplicit = false,
                        artworkType = "local",
                        contentUri = contentUri,
                        albumId = albumId,
                        artistId = 0L,
                        trackNumber = trackNum,
                        year = year,
                        mimeType = mime,
                        artworkUri = artworkUri
                    )
                    tracks.add(track)

                    processed++
                    if (isManualRescan && (processed % 10 == 0 || processed == totalCount)) {
                        repository.setScanningStatus(
                            ScanningStatus.Scanning(
                                progress = if (totalCount > 0) processed.toFloat() / totalCount else 1f,
                                foundCount = processed
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            if (isManualRescan) {
                repository.setScanningStatus(ScanningStatus.Error(e.message ?: "Failed to scan MediaStore"))
            }
            return@withContext ScanResult(emptyList(), emptyList(), emptyList(), emptyList())
        }

        // Group into Albums
        val albums = tracks.groupBy { it.albumId }.map { (albumId, albumTracks) ->
            val first = albumTracks.first()
            Album(
                id = "album_$albumId",
                title = first.album,
                artist = first.artist,
                releaseYear = if (first.year > 0) first.year else 2024,
                trackCount = albumTracks.size,
                primaryColor = Color(0xFF3B2835),
                secondaryColor = Color(0xFF1E161C)
            )
        }

        // Group into Artists
        val artists = tracks.groupBy { it.artist }.map { (artistName, artistTracks) ->
            Artist(
                id = "artist_${artistName.hashCode()}",
                name = artistName,
                genre = "Local Audio",
                monthlyListeners = "${artistTracks.size} tracks",
                followers = "Local",
                bio = "Local library artist with ${artistTracks.size} indexed songs.",
                songCount = artistTracks.size
            )
        }

        // Group into Directory Folders
        val folders = tracks.groupBy {
            val file = File(it.filePath)
            file.parent ?: "/storage/emulated/0/Music"
        }.map { (dirPath, dirTracks) ->
            val dirName = File(dirPath).name.ifEmpty { "Music" }
            DirectoryFolder(
                id = "dir_${dirPath.hashCode()}",
                path = dirPath,
                displayName = dirName,
                trackCount = dirTracks.size,
                sizeText = "${dirTracks.size} tracks"
            )
        }

        val result = ScanResult(tracks, albums, artists, folders)
        repository.updateScannedLibrary(tracks, albums, artists, folders, isManualRescan = isManualRescan)
        result
    }
}

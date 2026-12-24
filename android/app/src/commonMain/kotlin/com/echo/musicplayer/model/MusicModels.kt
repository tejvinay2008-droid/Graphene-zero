package com.echo.musicplayer.model

import androidx.compose.ui.graphics.Color

fun formatSeconds(totalSeconds: Int): String {
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    val secStr = if (seconds < 10) "0$seconds" else "$seconds"
    return "$minutes:$secStr"
}

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationSeconds: Int,
    val audioFormat: String = "FLAC 24-bit",
    val filePath: String = "/storage/emulated/0/Music",
    val primaryColor: Color = Color(0xFFC084FC),
    val secondaryColor: Color = Color(0xFF4C1D95),
    val isFavorite: Boolean = false,
    val isExplicit: Boolean = false,
    val artworkType: String = "",
    val contentUri: String = "",
    val albumId: Long = 0L,
    val artistId: Long = 0L,
    val trackNumber: Int = 0,
    val year: Int = 0,
    val mimeType: String = "audio/*",
    val artworkUri: String = "",
    val genre: String = "Electronic",
    val artistBrowseId: String = ""
) {
    val durationFormatted: String
        get() = formatSeconds(durationSeconds)
}

data class Album(
    val id: String,
    val title: String,
    val artist: String,
    val releaseYear: Int,
    val trackCount: Int,
    val primaryColor: Color = Color(0xFF3B82F6),
    val secondaryColor: Color = Color(0xFF1E3A8A),
    val coverUri: String = "",
    val trackIds: List<String> = emptyList(),
    val isUserCreated: Boolean = false
)

data class Artist(
    val id: String,
    val name: String,
    val genre: String,
    val monthlyListeners: String,
    val followers: String,
    val bio: String,
    val primaryColor: Color = Color(0xFFEC4899),
    val secondaryColor: Color = Color(0xFF831843),
    val imageType: String = "",
    val songCount: Int = 12,
    val photoUri: String = "",
    val originalName: String = "",
    val originalPhotoUri: String = ""
)

data class Playlist(
    val id: String,
    val title: String,
    val trackCount: Int,
    val coverArtworkType: String = "",
    val tracks: List<Track> = emptyList(),
    val isLikedSongs: Boolean = false,
    val isUserCreated: Boolean = false,
    val description: String = ""
)

data class DirectoryFolder(
    val id: String,
    val path: String,
    val displayName: String,
    val trackCount: Int,
    val sizeText: String
)

data class HistoryItem(
    val id: String,
    val track: Track,
    val timeLabel: String,
    val dateCategory: String,
    val playCount: Int = 1,
    val playedAtMs: Long = 0L
)

data class LyricLine(
    val timestampSeconds: Int,
    val text: String,
    val isHighlighted: Boolean = false
)

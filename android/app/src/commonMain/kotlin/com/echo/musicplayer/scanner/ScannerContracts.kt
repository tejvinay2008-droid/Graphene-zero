package com.echo.musicplayer.scanner

import com.echo.musicplayer.model.Album
import com.echo.musicplayer.model.Artist
import com.echo.musicplayer.model.DirectoryFolder
import com.echo.musicplayer.model.Track

data class ScanResult(
    val tracks: List<Track>,
    val albums: List<Album>,
    val artists: List<Artist>,
    val folders: List<DirectoryFolder>
)

/**
 * Platform scanner contract for discovering local audio files.
 */
interface MusicScanner {
    suspend fun scanMusic(isManualRescan: Boolean = false): ScanResult
}

object ScannerRegistry {
    var platformScanner: MusicScanner? = null
}

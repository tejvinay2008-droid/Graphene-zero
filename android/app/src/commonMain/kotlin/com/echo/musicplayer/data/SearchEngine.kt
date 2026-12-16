package com.echo.musicplayer.data

import com.echo.musicplayer.model.Album
import com.echo.musicplayer.model.Artist
import com.echo.musicplayer.model.Playlist
import com.echo.musicplayer.model.Track

/**
 * Filter Categories for the ECHO Search UI.
 */
enum class SearchCategory(val label: String) {
    ALL("All"),
    SONGS("Songs"),
    ARTISTS("Artists"),
    ALBUMS("Albums"),
    PLAYLISTS("Playlists")
}

/**
 * Search results model grouping all matching library entities.
 */
data class SearchResults(
    val query: String,
    val songs: List<Track> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val albums: List<Album> = emptyList(),
    val playlists: List<Playlist> = emptyList()
) {
    val isEmpty: Boolean get() = songs.isEmpty() && artists.isEmpty() && albums.isEmpty() && playlists.isEmpty()
    val totalCount: Int get() = songs.size + artists.size + albums.size + playlists.size
}

/**
 * High-performance, offline-first local library search engine.
 * Supports partial title, artist, album, genre, and playlist queries.
 * Fully Unicode-compliant for original language Japanese, Cyrillic, and international text.
 */
object SearchEngine {

    fun search(
        query: String,
        tracks: List<Track>,
        artists: List<Artist>,
        albums: List<Album>,
        playlists: List<Playlist>
    ): SearchResults {
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            return SearchResults(query = "")
        }

        // Match songs by partial title, artist, album, or genre
        val matchedSongs = tracks.filter { trk ->
            trk.title.lowercase().contains(q) ||
            trk.artist.lowercase().contains(q) ||
            trk.album.lowercase().contains(q) ||
            trk.genre.lowercase().contains(q)
        }

        // Match artists by partial name or genre
        val matchedArtists = artists.filter { art ->
            art.name.lowercase().contains(q) ||
            art.genre.lowercase().contains(q)
        }

        // Match albums by partial album title or artist
        val matchedAlbums = albums.filter { alb ->
            alb.title.lowercase().contains(q) ||
            alb.artist.lowercase().contains(q)
        }

        // Match playlists by partial playlist title or description
        val matchedPlaylists = playlists.filter { pl ->
            pl.title.lowercase().contains(q) ||
            pl.description.lowercase().contains(q)
        }

        return SearchResults(
            query = query,
            songs = matchedSongs,
            artists = matchedArtists,
            albums = matchedAlbums,
            playlists = matchedPlaylists
        )
    }
}

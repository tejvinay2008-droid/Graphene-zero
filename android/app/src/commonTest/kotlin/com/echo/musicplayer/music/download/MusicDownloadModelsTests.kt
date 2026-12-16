package com.echo.musicplayer.music.download

import com.echo.musicplayer.music.domain.ProviderSource
import kotlin.test.Test
import kotlin.test.assertEquals

class MusicDownloadModelsTests {

    @Test
    fun downloadIdAndFilenameHelpersNormalizeCleanly() {
        assertEquals(
            "jamendo:99124",
            DownloadHelpers.buildDownloadId(ProviderSource.JAMENDO, " 99124 ")
        )
        assertEquals(
            "Artist _ One - Song_ Name",
            DownloadHelpers.sanitizeFileBaseName("Artist / One", "Song: Name", "fallback")
        )
        assertEquals(
            "fallback",
            DownloadHelpers.sanitizeFileBaseName("  ", "", "fallback")
        )
    }

    @Test
    fun progressSpeedAndAudioFormatDetectionAreAccurate() {
        assertEquals(0, DownloadHelpers.computeProgressPercent(500L, -1L))
        assertEquals(50, DownloadHelpers.computeProgressPercent(512L, 1024L))
        assertEquals(100, DownloadHelpers.computeProgressPercent(2048L, 1024L))

        assertEquals("", DownloadHelpers.formatSpeedBytesPerSec(0L))
        assertEquals("512 B/s", DownloadHelpers.formatSpeedBytesPerSec(512L))
        assertEquals("250 KB/s", DownloadHelpers.formatSpeedBytesPerSec(250L * 1024L))
        assertEquals("1.5 MB/s", DownloadHelpers.formatSpeedBytesPerSec((1.5 * 1024 * 1024).toLong()))

        assertEquals(AudioFormat.MP3, DownloadHelpers.inferAudioFormat("audio/mpeg", "https://ex.com/a.mp3"))
        assertEquals(AudioFormat.MP4, DownloadHelpers.inferAudioFormat("video/mp4", "https://ex.com/v.mp4", isVideoSong = true))
        assertEquals(AudioFormat.MKV, DownloadHelpers.inferAudioFormat("video/x-matroska", "https://ex.com/v.mkv", isVideoSong = true))
        assertEquals(AudioFormat.MKV, DownloadHelpers.inferAudioFormat("video/webm", "https://ex.com/v.webm", isVideoSong = true))
        assertEquals(AudioFormat.MKV, DownloadHelpers.inferAudioFormat(null, "https://rr1.googlevideo.com/videoplayback?itag=244&mime=video%2Fwebm", isVideoSong = true))
        assertEquals(AudioFormat.M4A, DownloadHelpers.inferAudioFormat(null, "https://ex.com/track.m4a?token=1"))
        assertEquals(AudioFormat.M4A, DownloadHelpers.inferAudioFormat(null, "https://rr1.googlevideo.com/videoplayback?itag=140&mime=audio%2Fmp4&expire=999"))
        assertEquals(AudioFormat.OGG, DownloadHelpers.inferAudioFormat("audio/ogg", "https://ex.com/stream"))
        assertEquals(AudioFormat.OPUS, DownloadHelpers.inferAudioFormat("audio/opus", "https://ex.com/stream"))
        assertEquals(AudioFormat.OPUS, DownloadHelpers.inferAudioFormat(null, "https://rr1.googlevideo.com/videoplayback?itag=251&mime=audio%2Fwebm"))
    }
}

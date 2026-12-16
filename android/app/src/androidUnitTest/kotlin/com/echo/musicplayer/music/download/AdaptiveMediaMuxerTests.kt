package com.echo.musicplayer.music.download

import org.junit.Assert.assertEquals
import org.junit.Test

class AdaptiveMediaMuxerTests {

    @Test
    fun resolveContainerFormatMatchesCompatibleMuxContainers() {
        assertEquals(
            AudioFormat.MP4,
            AdaptiveMediaMuxer.resolveContainerFormat("video/avc", "audio/mp4a-latm")
        )
        assertEquals(
            AudioFormat.MP4,
            AdaptiveMediaMuxer.resolveContainerFormat("video/mp4", "audio/mp4")
        )
        assertEquals(
            AudioFormat.MKV,
            AdaptiveMediaMuxer.resolveContainerFormat("video/x-vnd.on2.vp9", "audio/opus")
        )
        assertEquals(
            AudioFormat.MKV,
            AdaptiveMediaMuxer.resolveContainerFormat("video/webm", "audio/webm")
        )
        assertEquals(
            AudioFormat.MKV,
            AdaptiveMediaMuxer.resolveContainerFormat("video/x-matroska", "audio/vorbis")
        )
    }
}

package com.echo.musicplayer.music.download

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

/**
 * Muxes separate adaptive video and audio elementary streams into a single playable
 * `.mp4` or `.mkv` (WebM) container without re-encoding.
 */
object AdaptiveMediaMuxer {

    private const val DEFAULT_BUFFER_SIZE = 1024 * 1024
    private const val MAX_BUFFER_SIZE = 8 * 1024 * 1024

    fun resolveContainerFormat(videoMime: String?, audioMime: String?): AudioFormat {
        val v = videoMime?.lowercase().orEmpty()
        val a = audioMime?.lowercase().orEmpty()
        val isWebmOrMkv = v.contains("webm") ||
            v.contains("matroska") ||
            v.contains("vp8") ||
            v.contains("vp9") ||
            a.contains("webm") ||
            a.contains("opus") ||
            a.contains("vorbis")
        return if (isWebmOrMkv) AudioFormat.MKV else AudioFormat.MP4
    }

    fun muxVideoAndAudio(
        videoFile: File,
        audioFile: File,
        outputFile: File,
        videoMimeHint: String? = null,
        audioMimeHint: String? = null
    ): AudioFormat {
        require(videoFile.exists() && videoFile.length() > 0L) {
            "Video staging file is missing or empty"
        }
        require(audioFile.exists() && audioFile.length() > 0L) {
            "Audio staging file is missing or empty"
        }

        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor.setDataSource(audioFile.absolutePath)

            val (vTrackIndex, vFormat) = findFirstTrack(videoExtractor, "video/")
                ?: throw IllegalStateException("No video track found in ${videoFile.name}")
            val (aTrackIndex, aFormat) = findFirstTrack(audioExtractor, "audio/")
                ?: throw IllegalStateException("No audio track found in ${audioFile.name}")

            val detectedVideoMime = vFormat.getString(MediaFormat.KEY_MIME) ?: videoMimeHint
            val detectedAudioMime = aFormat.getString(MediaFormat.KEY_MIME) ?: audioMimeHint
            val containerFormat = resolveContainerFormat(detectedVideoMime, detectedAudioMime)
            val muxerOutputFormat = if (containerFormat == AudioFormat.MKV) {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
            } else {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            }

            outputFile.parentFile?.let { if (!it.exists()) it.mkdirs() }
            if (outputFile.exists()) outputFile.delete()

            val activeMuxer = MediaMuxer(outputFile.absolutePath, muxerOutputFormat)
            muxer = activeMuxer

            videoExtractor.selectTrack(vTrackIndex)
            audioExtractor.selectTrack(aTrackIndex)

            val muxVideoTrack = activeMuxer.addTrack(vFormat)
            val muxAudioTrack = activeMuxer.addTrack(aFormat)
            activeMuxer.start()
            muxerStarted = true

            val vMax = runCatching { vFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) }.getOrDefault(0)
            val aMax = runCatching { aFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) }.getOrDefault(0)
            var buffer = ByteBuffer.allocateDirect(
                maxOf(vMax, aMax, DEFAULT_BUFFER_SIZE).coerceAtMost(MAX_BUFFER_SIZE)
            )
            val bufferInfo = MediaCodec.BufferInfo()

            buffer = copyTracksInterleaved(
                videoExtractor = videoExtractor,
                audioExtractor = audioExtractor,
                muxer = activeMuxer,
                muxVideoTrack = muxVideoTrack,
                muxAudioTrack = muxAudioTrack,
                initialBuffer = buffer,
                info = bufferInfo
            )

            if (!outputFile.exists() || outputFile.length() <= 0L) {
                throw IllegalStateException("Muxed output file is empty")
            }
            return containerFormat
        } catch (t: Throwable) {
            runCatching { if (outputFile.exists()) outputFile.delete() }
            throw t
        } finally {
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
        }
    }

    private fun findFirstTrack(extractor: MediaExtractor, mimePrefix: String): Pair<Int, MediaFormat>? {
        val count = extractor.trackCount
        for (i in 0 until count) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME)?.lowercase().orEmpty()
            if (mime.startsWith(mimePrefix)) {
                return i to format
            }
        }
        return null
    }

    private fun copyTracksInterleaved(
        videoExtractor: MediaExtractor,
        audioExtractor: MediaExtractor,
        muxer: MediaMuxer,
        muxVideoTrack: Int,
        muxAudioTrack: Int,
        initialBuffer: ByteBuffer,
        info: MediaCodec.BufferInfo
    ): ByteBuffer {
        var buffer = initialBuffer
        var hasVideo = videoExtractor.sampleTrackIndex >= 0
        var hasAudio = audioExtractor.sampleTrackIndex >= 0

        while (hasVideo || hasAudio) {
            val pickVideo = when {
                hasVideo && hasAudio -> videoExtractor.sampleTime <= audioExtractor.sampleTime
                hasVideo -> true
                else -> false
            }
            val extractor = if (pickVideo) videoExtractor else audioExtractor
            val targetTrack = if (pickVideo) muxVideoTrack else muxAudioTrack

            buffer.clear()
            val sampleSize = try {
                extractor.readSampleData(buffer, 0)
            } catch (_: IllegalArgumentException) {
                if (buffer.capacity() >= MAX_BUFFER_SIZE) {
                    throw IllegalStateException("Sample exceeds max mux buffer")
                }
                buffer = ByteBuffer.allocateDirect((buffer.capacity() * 2).coerceAtMost(MAX_BUFFER_SIZE))
                extractor.readSampleData(buffer, 0)
            }

            if (sampleSize < 0) {
                if (pickVideo) hasVideo = false else hasAudio = false
                continue
            }

            val pts = extractor.sampleTime
            info.offset = 0
            info.size = sampleSize
            info.presentationTimeUs = if (pts >= 0L) pts else 0L
            info.flags = mapSampleFlags(extractor.sampleFlags)
            muxer.writeSampleData(targetTrack, buffer, info)

            val advanced = extractor.advance()
            if (!advanced || extractor.sampleTrackIndex < 0) {
                if (pickVideo) hasVideo = false else hasAudio = false
            }
        }
        return buffer
    }

    private fun mapSampleFlags(extractorFlags: Int): Int {
        var codecFlags = 0
        if ((extractorFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
            codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
        }
        if ((extractorFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0) {
            codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
        }
        return codecFlags
    }
}

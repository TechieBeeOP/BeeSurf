package com.example.downloads

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

/**
 * Lightweight Android-native MP4/H.264 video + M4A/AAC audio muxer using
 * MediaExtractor + MediaMuxer (no FFmpeg/Python runtime, zero APK bloat).
 */
object VideoAudioMuxer {

    data class MuxResult(
        val success: Boolean,
        val outputFile: File? = null,
        val error: String? = null
    )

    fun muxToMp4(
        videoFile: File,
        audioFile: File,
        outputFile: File,
        onProgress: ((Float) -> Unit)? = null
    ): MuxResult {
        if (!videoFile.exists() || videoFile.length() == 0L) {
            return MuxResult(false, error = "Video stream file missing or empty")
        }
        if (!audioFile.exists() || audioFile.length() == 0L) {
            return MuxResult(false, error = "Audio stream file missing or empty")
        }

        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null

        return try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor.setDataSource(audioFile.absolutePath)

            val videoTrackIdx = findTrackIndex(videoExtractor, "video/")
            val audioTrackIdx = findTrackIndex(audioExtractor, "audio/")
            if (videoTrackIdx < 0) {
                return MuxResult(false, error = "No video track found in stream")
            }
            if (audioTrackIdx < 0) {
                return MuxResult(false, error = "No audio track found in stream")
            }

            videoExtractor.selectTrack(videoTrackIdx)
            audioExtractor.selectTrack(audioTrackIdx)

            val videoFormat = videoExtractor.getTrackFormat(videoTrackIdx)
            val audioFormat = audioExtractor.getTrackFormat(audioTrackIdx)

            val videoDurationUs = if (videoFormat.containsKey(MediaFormat.KEY_DURATION)) {
                videoFormat.getLong(MediaFormat.KEY_DURATION)
            } else 0L

            if (outputFile.exists()) outputFile.delete()
            outputFile.parentFile?.mkdirs()

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxVideoTrack = muxer.addTrack(videoFormat)
            val muxAudioTrack = muxer.addTrack(audioFormat)
            muxer.start()

            val bufferSize = maxOf(
                1024 * 1024,
                if (videoFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) videoFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0,
                if (audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0
            )
            val buffer = ByteBuffer.allocate(bufferSize)
            val bufferInfo = MediaCodec.BufferInfo()

            // Copy video samples (0% -> 75%)
            copyTrack(videoExtractor, muxer, muxVideoTrack, buffer, bufferInfo) { ptsUs ->
                if (videoDurationUs > 0L) {
                    onProgress?.invoke(((ptsUs.toFloat() / videoDurationUs.toFloat()) * 0.75f).coerceIn(0f, 0.75f))
                }
            }

            // Copy audio samples (75% -> 100%)
            copyTrack(audioExtractor, muxer, muxAudioTrack, buffer, bufferInfo) { ptsUs ->
                if (videoDurationUs > 0L) {
                    onProgress?.invoke((0.75f + (ptsUs.toFloat() / videoDurationUs.toFloat()) * 0.25f).coerceIn(0.75f, 0.99f))
                }
            }

            muxer.stop()
            muxer.release()
            muxer = null
            onProgress?.invoke(1f)
            MuxResult(true, outputFile = outputFile)
        } catch (t: Throwable) {
            runCatching { outputFile.delete() }
            MuxResult(false, error = t.message ?: "MediaMuxer failed")
        } finally {
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
            runCatching { muxer?.release() }
        }
    }

    private fun findTrackIndex(extractor: MediaExtractor, mimePrefix: String): Int {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith(mimePrefix)) return i
        }
        return -1
    }

    private fun copyTrack(
        extractor: MediaExtractor,
        muxer: MediaMuxer,
        muxTrackIndex: Int,
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo,
        onPts: (Long) -> Unit
    ) {
        while (true) {
            buffer.clear()
            val sampleSize = extractor.readSampleData(buffer, 0)
            if (sampleSize < 0) break
            info.offset = 0
            info.size = sampleSize
            info.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
            info.flags = extractor.sampleFlags
            muxer.writeSampleData(muxTrackIndex, buffer, info)
            onPts(info.presentationTimeUs)
            extractor.advance()
        }
    }
}

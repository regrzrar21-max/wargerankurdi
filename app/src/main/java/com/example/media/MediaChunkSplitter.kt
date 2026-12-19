package com.aistudio.zhernus.krdstq.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import com.aistudio.zhernus.krdstq.ai.MediaChunkInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

suspend fun splitMediaIntoTimeChunks(
    context: Context,
    uri: Uri,
    chunkDurationMs: Long = 120_000L,
    mimeTypeHint: String = "audio/mp4"
): List<MediaChunkInput> = withContext(Dispatchers.IO) {
    val chunkUs = chunkDurationMs.coerceAtLeast(15_000L) * 1000L
    val extractor = MediaExtractor()
    val tempDir = File(context.cacheDir, "ai_chunks").apply { mkdirs() }
    val chunks = mutableListOf<MediaChunkInput>()

    try {
        extractor.setDataSource(context, uri, null)
        val trackIndices = (0 until extractor.trackCount).filter { idx ->
            val mime = extractor.getTrackFormat(idx).getString(MediaFormat.KEY_MIME).orEmpty()
            mime.startsWith("audio/") || mime.startsWith("video/")
        }
        if (trackIndices.isEmpty()) return@withContext emptyList()

        val formats = trackIndices.map { extractor.getTrackFormat(it) }
        val maxDurationUs = formats.maxOfOrNull { fmt ->
            if (fmt.containsKey(MediaFormat.KEY_DURATION)) fmt.getLong(MediaFormat.KEY_DURATION) else 0L
        } ?: 0L

        var windowStartUs = 0L
        var index = 0

        while (true) {
            val windowEndUs = windowStartUs + chunkUs
            val outFile = File(tempDir, "chunk_${index}_${System.currentTimeMillis()}.mp4")
            val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val trackMap = mutableMapOf<Int, Int>()
            extractor.unselectAllTracks()
            for (srcTrack in trackIndices) {
                extractor.selectTrack(srcTrack)
                trackMap[srcTrack] = muxer.addTrack(extractor.getTrackFormat(srcTrack))
            }
            muxer.start()

            extractor.seekTo(windowStartUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val buffer = ByteBuffer.allocate(1024 * 1024)
            val info = MediaCodec.BufferInfo()
            var wroteAnySample = false
            var reachedEnd = true

            while (true) {
                buffer.clear()
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) {
                    reachedEnd = true
                    break
                }
                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs >= windowEndUs) {
                    reachedEnd = false
                    break
                }
                if (sampleTimeUs >= windowStartUs) {
                    val srcTrack = extractor.sampleTrackIndex
                    val dstTrack = trackMap[srcTrack]
                    if (dstTrack != null) {
                        info.offset = 0
                        info.size = sampleSize
                        info.presentationTimeUs = (sampleTimeUs - windowStartUs).coerceAtLeast(0L)
                        info.flags = extractor.sampleFlags
                        muxer.writeSampleData(dstTrack, buffer, info)
                        wroteAnySample = true
                    }
                }
                extractor.advance()
            }

            try {
                muxer.stop()
            } catch (_: Exception) {
                // ئەگەر هیچ سمپڵێک نەنووسرابێت
            }
            muxer.release()

            if (wroteAnySample && outFile.exists() && outFile.length() > 0L) {
                val actualDurationMs = ((windowEndUs - windowStartUs) / 1000L).coerceAtLeast(1000L)
                chunks.add(
                    MediaChunkInput(
                        bytes = outFile.readBytes(),
                        mimeType = mimeTypeHint.ifBlank { "video/mp4" },
                        offsetMs = windowStartUs / 1000L,
                        durationMs = actualDurationMs
                    )
                )
            }
            outFile.delete()

            index++
            windowStartUs = windowEndUs
            if (reachedEnd || (maxDurationUs > 0L && windowStartUs >= maxDurationUs)) {
                break
            }
        }
    } finally {
        extractor.release()
    }

    chunks
}

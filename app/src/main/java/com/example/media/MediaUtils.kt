package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.example.model.MediaKind
import com.example.model.MediaSource
import com.example.model.YouTubeMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val TAG = "MediaUtils"

object MediaUtils {
    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    fun queryDisplayName(context: Context, uri: Uri): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull() ?: uri.lastPathSegment ?: "media_file"
    }

    suspend fun inspectMediaSource(
        context: Context,
        uri: Uri,
        kind: MediaKind
    ): MediaSource = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(context, uri)
        val mimeType = context.contentResolver.getType(uri)
            ?: if (kind == MediaKind.VIDEO) "video/mp4" else "audio/mpeg"
        var durationMs = 0L
        var width = 1280
        var height = 720

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            if (kind == MediaKind.VIDEO) {
                val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull() ?: 1280
                val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull() ?: 720
                val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                    ?.toIntOrNull() ?: 0
                if (rot == 90 || rot == 270) {
                    width = rawH
                    height = rawW
                } else {
                    width = rawW
                    height = rawH
                }
            } else {
                width = 1280
                height = 720
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to inspect media metadata", e)
        } finally {
            runCatching { retriever.release() }
        }

        MediaSource(
            kind = kind,
            uri = uri,
            displayName = displayName,
            mimeType = mimeType,
            durationMs = durationMs,
            naturalWidth = width,
            naturalHeight = height
        )
    }

    suspend fun extractVideoFrame(
        context: Context,
        uri: Uri,
        positionMs: Long,
        maxDimension: Int = 1080
    ): Bitmap? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val raw = retriever.getFrameAtTime(
                positionMs.coerceAtLeast(0L) * 1000L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            ) ?: retriever.getFrameAtTime(0L) ?: return@withContext null

            val longest = max(raw.width, raw.height)
            if (longest <= maxDimension) {
                raw
            } else {
                val scale = maxDimension.toFloat() / longest.toFloat()
                val scaled = Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * scale).roundToInt().coerceAtLeast(1),
                    (raw.height * scale).roundToInt().coerceAtLeast(1),
                    true
                )
                if (scaled !== raw) raw.recycle()
                scaled
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to extract frame at $positionMs ms", e)
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Extracts real audio track bytes (remuxing video -> audio-only m4a when needed)
     * keeping payload under maxBytes (default 15 MB) for Gemini inline multimodal input.
     */
    suspend fun readAudioBytesForAi(
        context: Context,
        source: MediaSource,
        maxBytes: Int = 15 * 1024 * 1024
    ): Result<Pair<ByteArray, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = source.uri ?: error("هیچ فایلی هەڵنەبژێردراوە")
            if (source.kind == MediaKind.AUDIO) {
                val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    var total = 0
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        if (total + read > maxBytes) break
                        out.write(buf, 0, read)
                        total += read
                    }
                    out.toByteArray()
                } ?: error("نەتوانرا فایلی دەنگ بخوێندرێتەوە")

                require(bytes.isNotEmpty()) { "فایلەکە بەتاڵە" }
                val mime = normalizeAudioMime(source.mimeType, source.displayName)
                return@runCatching bytes to mime
            }

            // Video: extract audio track into temporary M4A so it stays tiny for AI transcription
            val tempAudio = File(context.cacheDir, "ai_audio_${System.currentTimeMillis()}.m4a")
            val extractor = MediaExtractor()
            var muxer: MediaMuxer? = null
            try {
                extractor.setDataSource(context, uri, null)
                var audioTrackIndex = -1
                var audioFormat: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("audio/")) {
                        audioTrackIndex = i
                        audioFormat = format
                        break
                    }
                }
                if (audioTrackIndex == -1 || audioFormat == null) {
                    error("ئەم ڤیدیۆیە هیچ دەنگێکی تێدا نییە")
                }

                extractor.selectTrack(audioTrackIndex)
                muxer = MediaMuxer(tempAudio.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                val outTrack = muxer.addTrack(audioFormat)
                muxer.start()

                val buffer = ByteBuffer.allocate(512 * 1024)
                val info = MediaCodec.BufferInfo()
                var totalBytes = 0
                while (totalBytes < maxBytes) {
                    val sampleSize = extractor.readSampleData(buffer, 0)
                    if (sampleSize < 0) break
                    info.offset = 0
                    info.size = sampleSize
                    info.presentationTimeUs = extractor.sampleTime
                    info.flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        MediaCodec.BUFFER_FLAG_KEY_FRAME
                    } else 0
                    muxer.writeSampleData(outTrack, buffer, info)
                    totalBytes += sampleSize
                    extractor.advance()
                }
                muxer.stop()
                muxer.release()
                muxer = null

                val bytes = tempAudio.readBytes()
                require(bytes.isNotEmpty()) { "نەتوانرا دەنگ لە ڤیدیۆکە دەربهێندرێت" }
                bytes to "audio/mp4"
            } finally {
                runCatching { muxer?.stop() }
                runCatching { muxer?.release() }
                runCatching { extractor.release() }
                runCatching { tempAudio.delete() }
            }
        }
    }

    private fun normalizeAudioMime(mime: String, name: String): String {
        val lowerName = name.lowercase()
        return when {
            mime.contains("wav") || lowerName.endsWith(".wav") -> "audio/wav"
            mime.contains("mp4") || mime.contains("m4a") || lowerName.endsWith(".m4a") -> "audio/mp4"
            mime.contains("ogg") || lowerName.endsWith(".ogg") -> "audio/ogg"
            mime.contains("aac") || lowerName.endsWith(".aac") -> "audio/aac"
            mime.contains("flac") || lowerName.endsWith(".flac") -> "audio/flac"
            else -> "audio/mpeg"
        }
    }

    /**
     * Extracts normalized waveform peaks (0.08..1.0) directly from compressed audio samples.
     */
    suspend fun extractWaveformPeaks(
        context: Context,
        uri: Uri,
        barCount: Int = 72
    ): List<Float> = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            var audioTrack = -1
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    break
                }
            }
            if (audioTrack == -1) return@withContext emptyList()
            extractor.selectTrack(audioTrack)

            val buf = ByteBuffer.allocate(256 * 1024)
            val energies = mutableListOf<Float>()
            var steps = 0
            while (steps < 900) {
                val read = extractor.readSampleData(buf, 0)
                if (read <= 0) break
                var sum = 0L
                val stride = max(1, read / 64)
                var pos = 0
                var count = 0
                while (pos < read) {
                    sum += abs(buf.get(pos).toInt())
                    pos += stride
                    count++
                }
                if (count > 0) energies.add(sum.toFloat() / count)
                extractor.advance()
                steps++
            }
            if (energies.isEmpty()) return@withContext emptyList()

            val bucketSize = max(1, energies.size / barCount)
            val rawBuckets = (0 until barCount).map { idx ->
                val start = idx * bucketSize
                if (start >= energies.size) 0.1f
                else {
                    val end = min(energies.size, start + bucketSize)
                    energies.subList(start, end).average().toFloat()
                }
            }
            val maxPeak = rawBuckets.maxOrNull()?.coerceAtLeast(1f) ?: 1f
            rawBuckets.map { (it / maxPeak).coerceIn(0.12f, 1.0f) }
        } catch (e: Exception) {
            Log.e(TAG, "Waveform extraction failed", e)
            emptyList()
        } finally {
            runCatching { extractor.release() }
        }
    }

    fun parseYouTubeVideoId(url: String): String? {
        val trimmed = url.trim()
        val patterns = listOf(
            Regex("youtu\\.be/([A-Za-z0-9_-]{11})"),
            Regex("youtube\\.com/watch\\?.*v=([A-Za-z0-9_-]{11})"),
            Regex("youtube\\.com/shorts/([A-Za-z0-9_-]{11})"),
            Regex("youtube\\.com/embed/([A-Za-z0-9_-]{11})")
        )
        for (p in patterns) {
            val match = p.find(trimmed)
            if (match != null) return match.groupValues[1]
        }
        return null
    }

    suspend fun fetchYouTubeMetadata(url: String): Result<YouTubeMetadata> = withContext(Dispatchers.IO) {
        runCatching {
            val videoId = parseYouTubeVideoId(url)
                ?: error("بەستەری یوتیوب دروست نییە")
            val normalizedUrl = "https://www.youtube.com/watch?v=$videoId"
            val encoded = URLEncoder.encode(normalizedUrl, "UTF-8")
            val oembedUrl = "https://www.youtube.com/oembed?url=$encoded&format=json"
            val request = Request.Builder().url(oembedUrl).build()
            val response = httpClient.newCall(request).execute()
            response.use { res ->
                if (!res.isSuccessful) {
                    error("نەتوانرا زانیاری ڤیدیۆی یوتیوب بهێندرێت (${res.code})")
                }
                val json = JSONObject(res.body?.string().orEmpty())
                YouTubeMetadata(
                    videoId = videoId,
                    url = normalizedUrl,
                    title = json.optString("title", "ڤیدیۆی یوتیوب"),
                    authorName = json.optString("author_name", "یوتیوب"),
                    thumbnailUrl = json.optString(
                        "thumbnail_url",
                        "https://img.youtube.com/vi/$videoId/hqdefault.jpg"
                    )
                )
            }
        }
    }

    suspend fun fetchBitmap(url: String): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder().url(url).build()
            httpClient.newCall(request).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val bytes = res.body?.bytes() ?: return@use null
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
        }.getOrNull()
    }
}

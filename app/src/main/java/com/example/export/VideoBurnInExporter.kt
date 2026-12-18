package com.example.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import com.example.model.FitMode
import com.example.model.KaraokeAnimation
import com.example.model.MaskStyle
import com.example.model.MediaKind
import com.example.model.MediaSource
import com.example.model.OcrOverlayMask
import com.example.model.SubtitleSegment
import com.example.model.SubtitleStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val TAG = "VideoBurnInExporter"

/**
 * Genuine on-device MP4 burn-in exporter using MediaCodec (H.264) + MediaMuxer + Canvas.
 * Renders scaled video frames (or animated audio waveform backdrop for audio-only projects),
 * OCR replacement masks, custom Kurdish Typeface, background box, stroke, and karaoke word highlight.
 */
object VideoBurnInExporter {

    suspend fun exportMp4(
        context: Context,
        outputUri: Uri,
        source: MediaSource,
        segments: List<SubtitleSegment>,
        masks: List<OcrOverlayMask>,
        style: SubtitleStyle,
        typeface: Typeface,
        waveformPeaks: List<Float>,
        onProgress: (Float) -> Unit
    ): Result<Unit> = withContext(Dispatchers.Default) {
        runCatching {
            val targetRatio = style.aspectRatio.ratio ?: source.naturalAspectRatio
            val (outW, outH) = computeEvenDimensions(targetRatio, shortEdge = 720)
            val fps = 12
            val durationMs = source.durationMs.takeIf { it > 0L }
                ?: segments.maxOfOrNull { it.endMs }
                ?: 10_000L
            val cappedDurationMs = durationMs.coerceIn(1_500L, 120_000L)
            val totalFrames = ((cappedDurationMs / 1000.0) * fps).roundToInt().coerceAtLeast(12)

            val tempFile = File(context.cacheDir, "zhernus_export_${System.currentTimeMillis()}.mp4")
            val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            var retriever: MediaMetadataRetriever? = null
            var audioExtractor: MediaExtractor? = null
            var encoder: MediaCodec? = null
            var muxer: MediaMuxer? = null
            var muxerStarted = false

            try {
                if (source.kind == MediaKind.VIDEO && source.uri != null) {
                    retriever = MediaMetadataRetriever().apply {
                        setDataSource(context, source.uri)
                    }
                }

                // Configure H.264 Video Encoder using flexible YUV420 byte buffer input
                val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outW, outH).apply {
                    setInteger(
                        MediaFormat.KEY_COLOR_FORMAT,
                        MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible
                    )
                    setInteger(MediaFormat.KEY_BIT_RATE, 2_800_000)
                    setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                }

                encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
                val caps = encoder.codecInfo.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
                val chosenColorFormat = pickYuvColorFormat(caps.colorFormats)
                videoFormat.setInteger(MediaFormat.KEY_COLOR_FORMAT, chosenColorFormat)
                encoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                encoder.start()

                muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                var videoTrackIdx = -1
                var audioTrackIdx = -1
                var sourceAudioTrack = -1

                // Prepare original audio track pass-through if present
                if (source.uri != null && (source.kind == MediaKind.VIDEO || source.kind == MediaKind.AUDIO)) {
                    audioExtractor = MediaExtractor()
                    runCatching {
                        audioExtractor.setDataSource(context, source.uri, null)
                        for (i in 0 until audioExtractor.trackCount) {
                            val fmt = audioExtractor.getTrackFormat(i)
                            val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                            if (mime.startsWith("audio/mp4a-latm")) {
                                sourceAudioTrack = i
                                audioExtractor.selectTrack(i)
                                break
                            }
                        }
                    }.onFailure {
                        Log.w(TAG, "Audio track pass-through unavailable", it)
                    }
                }

                val bufferInfo = MediaCodec.BufferInfo()
                val argbPixels = IntArray(outW * outH)
                val yuvBuffer = ByteArray(outW * outH * 3 / 2)
                var lastVideoFrame: Bitmap? = null
                var lastVideoFrameTimeUs = -1_000_000L

                val activeEncoder = encoder
                val activeMuxer = muxer
                val activeAudioExtractor = audioExtractor

                fun drainEncoder(endOfStream: Boolean) {
                    if (endOfStream) {
                        val inIdx = activeEncoder.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            activeEncoder.queueInputBuffer(
                                inIdx, 0, 0,
                                (totalFrames * 1_000_000L) / fps,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                        }
                    }
                    while (true) {
                        val outIdx = activeEncoder.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000 else 0)
                        when {
                            outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                                if (!endOfStream) return
                            }
                            outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                if (!muxerStarted) {
                                    videoTrackIdx = activeMuxer.addTrack(activeEncoder.outputFormat)
                                    if (sourceAudioTrack >= 0 && activeAudioExtractor != null) {
                                        audioTrackIdx = runCatching {
                                            activeMuxer.addTrack(activeAudioExtractor.getTrackFormat(sourceAudioTrack))
                                        }.getOrDefault(-1)
                                    }
                                    activeMuxer.start()
                                    muxerStarted = true
                                }
                            }
                            outIdx >= 0 -> {
                                val encoded = activeEncoder.getOutputBuffer(outIdx)
                                if (encoded != null && bufferInfo.size > 0 &&
                                    (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                                    muxerStarted
                                ) {
                                    encoded.position(bufferInfo.offset)
                                    encoded.limit(bufferInfo.offset + bufferInfo.size)
                                    activeMuxer.writeSampleData(videoTrackIdx, encoded, bufferInfo)
                                }
                                activeEncoder.releaseOutputBuffer(outIdx, false)
                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                    return
                                }
                            }
                        }
                    }
                }

                for (frameIdx in 0 until totalFrames) {
                    coroutineContext.ensureActive()
                    val timeUs = (frameIdx * 1_000_000L) / fps
                    val timeMs = timeUs / 1_000L

                    // 1. Background frame
                    canvas.drawColor(Color.parseColor("#06090F"))
                    if (retriever != null) {
                        if (lastVideoFrame == null || abs(timeUs - lastVideoFrameTimeUs) >= 200_000L) {
                            val fetched = runCatching {
                                retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            }.getOrNull()
                            if (fetched != null) {
                                lastVideoFrame?.recycle()
                                lastVideoFrame = fetched
                                lastVideoFrameTimeUs = timeUs
                            }
                        }
                        lastVideoFrame?.let { frame ->
                            drawBitmapWithFitMode(canvas, frame, outW, outH, style.fitMode)
                        }
                    } else {
                        drawAudioWaveformBackdrop(canvas, outW, outH, timeMs, cappedDurationMs, waveformPeaks, source.displayName, typeface)
                    }

                    // 2. OCR Replacement Masks
                    val activeMasks = masks.filter { timeMs in it.startMs..it.endMs }
                    for (mask in activeMasks) {
                        drawOcrMask(canvas, outW, outH, mask, typeface)
                    }

                    // 3. Active Subtitle + Karaoke Word-by-Word Highlight
                    val activeSeg = segments.firstOrNull { timeMs in it.startMs..it.endMs }
                    if (activeSeg != null) {
                        drawSubtitleWithKaraoke(canvas, outW, outH, activeSeg, timeMs, style, typeface)
                    }

                    // 4. Convert ARGB -> YUV420 and feed encoder
                    bitmap.getPixels(argbPixels, 0, outW, 0, 0, outW, outH)
                    val isSemiPlanar = chosenColorFormat == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar
                    encodeArgbToYuv420(argbPixels, yuvBuffer, outW, outH, isSemiPlanar)

                    val inputIdx = encoder.dequeueInputBuffer(20_000)
                    if (inputIdx >= 0) {
                        val inBuf = encoder.getInputBuffer(inputIdx)
                        if (inBuf != null) {
                            inBuf.clear()
                            inBuf.put(yuvBuffer, 0, min(inBuf.capacity(), yuvBuffer.size))
                            encoder.queueInputBuffer(inputIdx, 0, yuvBuffer.size, timeUs, 0)
                        }
                    }
                    drainEncoder(false)

                    if (frameIdx % 4 == 0 || frameIdx == totalFrames - 1) {
                        onProgress((frameIdx + 1).toFloat() / totalFrames.toFloat() * 0.9f)
                    }
                }

                drainEncoder(true)
                lastVideoFrame?.recycle()

                // 5. Copy AAC audio samples when available
                if (muxerStarted && audioTrackIdx >= 0 && audioExtractor != null) {
                    val buf = ByteBuffer.allocate(256 * 1024)
                    val audioInfo = MediaCodec.BufferInfo()
                    val maxAudioUs = cappedDurationMs * 1000L
                    while (true) {
                        val size = audioExtractor.readSampleData(buf, 0)
                        if (size < 0) break
                        val pts = audioExtractor.sampleTime
                        if (pts > maxAudioUs) break
                        audioInfo.offset = 0
                        audioInfo.size = size
                        audioInfo.presentationTimeUs = pts
                        audioInfo.flags = if ((audioExtractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                            MediaCodec.BUFFER_FLAG_KEY_FRAME
                        } else 0
                        runCatching { muxer.writeSampleData(audioTrackIdx, buf, audioInfo) }
                        audioExtractor.advance()
                    }
                }

                onProgress(0.95f)

                if (muxerStarted) {
                    muxer.stop()
                }
                muxer.release()
                muxer = null

                // 6. Write final MP4 to user's SAF destination URI
                context.contentResolver.openOutputStream(outputUri, "w")?.use { out ->
                    FileInputStream(tempFile).use { input ->
                        input.copyTo(out)
                    }
                } ?: error("نەتوانرا فایلی ڤیدیۆکە پاشەکەوت بکرێت")

                onProgress(1f)
            } finally {
                bitmap.recycle()
                runCatching { encoder?.stop() }
                runCatching { encoder?.release() }
                runCatching { if (muxerStarted) muxer?.stop() }
                runCatching { muxer?.release() }
                runCatching { retriever?.release() }
                runCatching { audioExtractor?.release() }
                runCatching { tempFile.delete() }
            }
        }
    }

    private fun computeEvenDimensions(ratio: Float, shortEdge: Int): Pair<Int, Int> {
        val safeRatio = ratio.coerceIn(0.45f, 2.2f)
        val rawW: Int
        val rawH: Int
        if (safeRatio >= 1f) {
            rawH = shortEdge
            rawW = (shortEdge * safeRatio).roundToInt()
        } else {
            rawW = shortEdge
            rawH = (shortEdge / safeRatio).roundToInt()
        }
        val evenW = ((rawW / 16) * 16).coerceAtLeast(320)
        val evenH = ((rawH / 16) * 16).coerceAtLeast(320)
        return evenW to evenH
    }

    private fun pickYuvColorFormat(formats: IntArray): Int {
        val preferred = listOf(
            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar,
            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar
        )
        return preferred.firstOrNull { it in formats }
            ?: MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar
    }

    private fun drawBitmapWithFitMode(
        canvas: Canvas,
        bitmap: Bitmap,
        outW: Int,
        outH: Int,
        fitMode: FitMode
    ) {
        val srcRatio = bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1)
        val dstRatio = outW.toFloat() / outH.coerceAtLeast(1)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        if (fitMode == FitMode.FILL) {
            val srcRect = if (srcRatio > dstRatio) {
                val cropW = (bitmap.height * dstRatio).roundToInt()
                val left = (bitmap.width - cropW) / 2
                Rect(left, 0, left + cropW, bitmap.height)
            } else {
                val cropH = (bitmap.width / dstRatio).roundToInt()
                val top = (bitmap.height - cropH) / 2
                Rect(0, top, bitmap.width, top + cropH)
            }
            canvas.drawBitmap(bitmap, srcRect, Rect(0, 0, outW, outH), paint)
        } else {
            val dstRect = if (srcRatio > dstRatio) {
                val h = (outW / srcRatio).roundToInt()
                val top = (outH - h) / 2
                Rect(0, top, outW, top + h)
            } else {
                val w = (outH * srcRatio).roundToInt()
                val left = (outW - w) / 2
                Rect(left, 0, left + w, outH)
            }
            canvas.drawBitmap(bitmap, null, dstRect, paint)
        }
    }

    private fun drawAudioWaveformBackdrop(
        canvas: Canvas,
        outW: Int,
        outH: Int,
        timeMs: Long,
        durationMs: Long,
        peaks: List<Float>,
        title: String,
        typeface: Typeface
    ) {
        val bgPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, outW.toFloat(), outH.toFloat(),
                intArrayOf(
                    Color.parseColor("#06090F"),
                    Color.parseColor("#0C1928"),
                    Color.parseColor("#09111E")
                ),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), bgPaint)

        val bars = if (peaks.size >= 16) peaks else List(48) { idx ->
            (0.28f + 0.55f * abs(sin(idx * 0.45))).toFloat()
        }
        val progress = (timeMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
        val centerY = outH * 0.44f
        val maxBarH = outH * 0.24f
        val gap = (outW * 0.78f) / bars.size
        val startX = outW * 0.11f
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        bars.forEachIndexed { i, amp ->
            val ratio = i.toFloat() / bars.size
            val pulse = 0.85f + 0.25f * sin((timeMs / 160.0) + i * 0.5).toFloat()
            val barH = max(8f, maxBarH * amp * pulse)
            val x = startX + i * gap
            barPaint.color = if (ratio <= progress) Color.parseColor("#22D3EE") else Color.parseColor("#334155")
            canvas.drawRoundRect(
                RectF(x, centerY - barH / 2f, x + gap * 0.62f, centerY + barH / 2f),
                6f, 6f, barPaint
            )
        }

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            color = Color.parseColor("#94A3B8")
            textSize = outH * 0.036f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(title.take(36), outW / 2f, outH * 0.18f, titlePaint)
    }

    private fun drawOcrMask(
        canvas: Canvas,
        outW: Int,
        outH: Int,
        mask: OcrOverlayMask,
        typeface: Typeface
    ) {
        val left = mask.x * outW
        val top = mask.y * outH
        val right = (mask.x + mask.width) * outW
        val bottom = (mask.y + mask.height) * outH
        val rect = RectF(left, top, right, bottom)
        val bgColor = mask.backgroundColorArgb.toInt()
        val alpha = (mask.opacity.coerceIn(0.15f, 1f) * 255).roundToInt()

        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(alpha, Color.red(bgColor), Color.green(bgColor), Color.blue(bgColor))
        }
        canvas.drawRoundRect(rect, 14f, 14f, boxPaint)

        if (mask.maskStyle == MaskStyle.BLUR) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = Color.argb(90, 255, 255, 255)
            }
            canvas.drawRoundRect(rect, 14f, 14f, borderPaint)
        }

        val textSize = (rect.height() * 0.48f * mask.fontScale).coerceIn(14f, 52f)
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            color = mask.textColorArgb.toInt()
            this.textSize = textSize
        }
        val layoutWidth = (rect.width() - 16f).roundToInt().coerceAtLeast(24)
        val layout = StaticLayout.Builder.obtain(
            mask.translatedTextKu, 0, mask.translatedTextKu.length, textPaint, layoutWidth
        ).setAlignment(Layout.Alignment.ALIGN_CENTER).build()
        canvas.save()
        canvas.translate(rect.left + 8f, rect.centerY() - layout.height / 2f)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawSubtitleWithKaraoke(
        canvas: Canvas,
        outW: Int,
        outH: Int,
        segment: SubtitleSegment,
        timeMs: Long,
        style: SubtitleStyle,
        typeface: Typeface
    ) {
        val words = segment.resolvedWords()
        if (words.isEmpty()) return

        val baseSize = (style.fontSizeSp / 420f) * outH.coerceAtLeast(480)
        val clampedSize = baseSize.coerceIn(22f, outH * 0.085f)
        val activeIndex = words.indexOfFirst { timeMs in it.startMs..it.endMs }
            .takeIf { it >= 0 }
            ?: if (timeMs >= words.last().endMs) words.lastIndex else 0

        val measurePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = clampedSize
        }
        val pad = style.boxPaddingDp * 1.4f
        val maxLineW = outW * 0.86f
        val spaceW = measurePaint.measureText(" ")

        // Wrap words into RTL lines
        val lines = mutableListOf<MutableList<Pair<Int, String>>>()
        var currentLine = mutableListOf<Pair<Int, String>>()
        var currentW = 0f
        words.forEachIndexed { idx, w ->
            val ww = measurePaint.measureText(w.word)
            if (currentLine.isNotEmpty() && currentW + spaceW + ww > maxLineW) {
                lines.add(currentLine)
                currentLine = mutableListOf()
                currentW = 0f
            }
            if (currentLine.isNotEmpty()) currentW += spaceW
            currentLine.add(idx to w.word)
            currentW += ww
        }
        if (currentLine.isNotEmpty()) lines.add(currentLine)

        val lineHeight = clampedSize * 1.42f
        val totalTextH = lines.size * lineHeight
        val maxActualW = lines.maxOfOrNull { line ->
            line.sumOf { measurePaint.measureText(it.second).toDouble() }.toFloat() +
                spaceW * (line.size - 1).coerceAtLeast(0)
        } ?: 0f

        val centerY = outH * style.verticalPosition.coerceIn(0.15f, 0.90f)
        val boxRect = RectF(
            outW / 2f - maxActualW / 2f - pad,
            centerY - totalTextH / 2f - pad * 0.65f,
            outW / 2f + maxActualW / 2f + pad,
            centerY + totalTextH / 2f + pad * 0.65f
        )

        if (style.backgroundEnabled && style.backgroundOpacity > 0.01f) {
            val bgCol = style.backgroundColorArgb.toInt()
            val alpha = (style.backgroundOpacity.coerceIn(0f, 1f) * 255).roundToInt()
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(alpha, Color.red(bgCol), Color.green(bgCol), Color.blue(bgCol))
            }
            val r = style.boxCornerRadiusDp * 1.5f
            canvas.drawRoundRect(boxRect, r, r, bgPaint)
        }

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textAlign = Paint.Align.RIGHT
            this.style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            color = style.strokeColorArgb.toInt()
            strokeWidth = style.strokeWidthPx * 1.2f
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textAlign = Paint.Align.RIGHT
            this.style = Paint.Style.FILL
        }

        val startTop = centerY - totalTextH / 2f + clampedSize * 0.92f
        lines.forEachIndexed { lineIdx, lineWords ->
            val lineW = lineWords.sumOf { measurePaint.measureText(it.second).toDouble() }.toFloat() +
                spaceW * (lineWords.size - 1).coerceAtLeast(0)
            // Start from right edge for RTL Kurdish order
            var cursorRight = outW / 2f + lineW / 2f
            val baseLineY = startTop + lineIdx * lineHeight

            lineWords.forEach { (wordIdx, wordText) ->
                val isActive = wordIdx == activeIndex
                val wWidth = measurePaint.measureText(wordText)
                val sizeScale = if (isActive && style.animation == KaraokeAnimation.POP_SCALE) {
                    style.popScaleFactor.coerceIn(1.05f, 1.35f)
                } else 1f
                val drawSize = clampedSize * sizeScale
                val drawY = if (isActive && style.animation == KaraokeAnimation.FADE_SLIDE) {
                    baseLineY - clampedSize * 0.14f
                } else baseLineY

                fillPaint.textSize = drawSize
                strokePaint.textSize = drawSize
                fillPaint.color = if (isActive) style.activeWordColorArgb.toInt() else style.textColorArgb.toInt()
                if (isActive && style.animation == KaraokeAnimation.GLOW_EFFECT) {
                    fillPaint.setShadowLayer(style.glowIntensity, 0f, 0f, style.activeWordColorArgb.toInt())
                } else {
                    fillPaint.clearShadowLayer()
                }

                if (style.strokeEnabled && style.strokeWidthPx > 0.5f) {
                    canvas.drawText(wordText, cursorRight, drawY, strokePaint)
                }
                canvas.drawText(wordText, cursorRight, drawY, fillPaint)
                cursorRight -= (wWidth + spaceW)
            }
        }
    }

    private fun encodeArgbToYuv420(
        argb: IntArray,
        yuv: ByteArray,
        width: Int,
        height: Int,
        semiPlanar: Boolean
    ) {
        val frameSize = width * height
        var yIndex = 0
        var uvIndex = frameSize
        var uIndex = frameSize
        var vIndex = frameSize + frameSize / 4

        for (j in 0 until height) {
            val rowOffset = j * width
            for (i in 0 until width) {
                val c = argb[rowOffset + i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF

                val y = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).coerceIn(0, 255)
                yuv[yIndex++] = y.toByte()

                if ((j and 1) == 0 && (i and 1) == 0) {
                    val u = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    val v = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    if (semiPlanar) {
                        yuv[uvIndex++] = u.toByte()
                        yuv[uvIndex++] = v.toByte()
                    } else {
                        yuv[uIndex++] = u.toByte()
                        yuv[vIndex++] = v.toByte()
                    }
                }
            }
        }
    }
}

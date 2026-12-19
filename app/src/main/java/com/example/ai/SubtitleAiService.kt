package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.model.GeminiModelOption
import com.example.model.MaskStyle
import com.example.model.OcrOverlayMask
import com.example.model.SubtitleSegment
import com.example.model.WordTiming
import com.example.model.YouTubeMetadata
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "SubtitleAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class SubtitleAiService {

    private val subtitleResponseSchema = Schema.obj(
        properties = mapOf(
            "detectedLanguage" to Schema.string(description = "Detected source language name"),
            "segments" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "startMs" to Schema.integer(description = "Start time in milliseconds"),
                        "endMs" to Schema.integer(description = "End time in milliseconds"),
                        "originalText" to Schema.string(description = "Original spoken text"),
                        "kurdishText" to Schema.string(
                            description = "Natural, accurate Kurdish Sorani translation in Arabic script"
                        ),
                        "words" to Schema.array(
                            items = Schema.obj(
                                properties = mapOf(
                                    "word" to Schema.string(description = "Single Kurdish Sorani word"),
                                    "startMs" to Schema.integer(description = "Word start time in ms"),
                                    "endMs" to Schema.integer(description = "Word end time in ms")
                                )
                            ),
                            description = "Word-level karaoke timing breakdown"
                        )
                    ),
                    optionalProperties = listOf("originalText", "words")
                ),
                description = "Ordered list of subtitle segments"
            )
        ),
        optionalProperties = listOf("detectedLanguage")
    )

    private val ocrResponseSchema = Schema.obj(
        properties = mapOf(
            "items" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "x" to Schema.double(description = "Normalized left coordinate 0.0 to 1.0"),
                        "y" to Schema.double(description = "Normalized top coordinate 0.0 to 1.0"),
                        "width" to Schema.double(description = "Normalized box width 0.0 to 1.0"),
                        "height" to Schema.double(description = "Normalized box height 0.0 to 1.0"),
                        "detectedText" to Schema.string(description = "Original visible foreign text"),
                        "detectedLanguage" to Schema.string(description = "Language of detected text"),
                        "kurdishTranslation" to Schema.string(
                            description = "Natural Kurdish Sorani replacement text"
                        )
                    ),
                    optionalProperties = listOf("detectedLanguage")
                ),
                description = "Visible on-screen text blocks requiring translation"
            )
        )
    )

    private fun subtitleModel(modelId: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelId,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = subtitleResponseSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    """
                    You are an expert Kurdish Sorani (کوردی سۆرانی) broadcast subtitler and translator.
                    Always write natural, fluent, properly spelled Central Kurdish (Sorani) in standard Unicode Kurdish Arabic script (including ڕ، ڵ، ۆ، ێ، ە، چ، پ، ژ، گ، ڤ).
                    Keep each subtitle concise (ideally 4 to 10 words per line) for easy reading on mobile screens.
                    Ensure timestamps (startMs, endMs) are strictly ascending, non-overlapping, and accurate in milliseconds.
                    Provide accurate word-level timings inside each segment's `words` array so karaoke highlighting tracks smoothly.
                    """.trimIndent()
                )
            }
        )

    private fun ocrModel(modelId: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelId,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = ocrResponseSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    """
                    You are a computer-vision OCR and Kurdish Sorani localization specialist.
                    Find all prominent visible text overlays, signs, captions, titles, and banners in the video frame.
                    Return normalized coordinates x, y, width, height strictly in range [0.0, 1.0] relative to the image width and height, where (x, y) is the top-left corner.
                    Translate each detected foreign text block accurately into concise Central Kurdish (Sorani) using proper Kurdish letters (ڕ، ڵ، ۆ، ێ، ە، چ، پ، ژ، گ، ڤ).
                    If there is no readable foreign text in the frame, return an empty items array.
                    """.trimIndent()
                )
            }
        )

    private val primarySubtitleHydrogen by lazy {
        subtitleModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }
    private val fallbackSubtitleFlashLite by lazy {
        subtitleModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }
    private val primaryOcrHydrogen by lazy {
        ocrModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }
    private val fallbackOcrFlashLite by lazy {
        ocrModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun streamJsonWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        useFastOnly: Boolean,
        promptContent: Content
    ): String {
        if (useFastOnly) {
            return withTimeout(FALLBACK_TIMEOUT_MS) {
                val buffer = StringBuilder()
                fallback.generateContentStream(promptContent).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
        }
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                val buffer = StringBuilder()
                primary.generateContentStream(promptContent).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if ("app check" in e.message.orEmpty().lowercase()) {
                Log.e(TAG, "App Check rejected AI request", e)
                throw e
            }
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; failing over to gemini-3.5-flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) {
            val buffer = StringBuilder()
            fallback.generateContentStream(promptContent).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
    }

    suspend fun transcribeAndTranslateMedia(
        mediaBytes: ByteArray,
        mimeType: String,
        durationMs: Long,
        preferredModel: GeminiModelOption
    ): Result<List<SubtitleSegment>> = runCatching {
        val safeMime = mimeType.ifBlank { "audio/mp4" }
        val durationHint = if (durationMs > 0) "${durationMs}ms" else "unknown length"
        val prompt = content {
            inlineData(mediaBytes, safeMime)
            text(
                """
                Listen carefully to the spoken speech in this media (duration: $durationHint).
                Transcribe every spoken phrase accurately, translate it into natural Kurdish Sorani, and produce timed subtitle segments with exact startMs and endMs timestamps.
                Keep segments strictly ordered and include word-level timings in Kurdish Sorani inside `words`.
                If the media has no speech, return an empty segments list.
                """.trimIndent()
            )
        }

        val jsonText = streamJsonWithFallback(
            primary = primarySubtitleHydrogen,
            fallback = fallbackSubtitleFlashLite,
            useFastOnly = preferredModel == GeminiModelOption.FLASH_LITE,
            promptContent = prompt
        )
        parseSegmentsJson(jsonText, durationMs)
    }

    suspend fun translateTranscriptOrYouTube(
        transcriptOrTopic: String,
        youTube: YouTubeMetadata?,
        durationMs: Long,
        preferredModel: GeminiModelOption
    ): Result<List<SubtitleSegment>> = runCatching {
        val targetDuration = if (durationMs > 0L) durationMs else 24_000L
        val contextSection = buildString {
            if (youTube != null) {
                appendLine("YouTube Video URL: ${youTube.url}")
                appendLine("Video Title: ${youTube.title}")
                appendLine("Channel/Author: ${youTube.authorName}")
            }
            appendLine("Target approximate timeline duration: ${targetDuration}ms")
        }
        val promptText = if (transcriptOrTopic.isNotBlank()) {
            """
            $contextSection

            Convert and translate the following transcript, subtitles, or notes into timed Kurdish Sorani subtitle segments (with word-level karaoke timings).
            Preserve existing timestamps if SRT/VTT timestamps are provided; otherwise distribute timestamps naturally from 0ms to ${targetDuration}ms.

            Input text:
            $transcriptOrTopic
            """.trimIndent()
        } else if (youTube != null) {
            """
            $contextSection

            Create an accurate Kurdish Sorani narration/subtitle draft introducing and explaining this YouTube video based on its title and author metadata, timed naturally between 0ms and ${targetDuration}ms with word-level karaoke timings.
            Keep clearly aligned with the video topic without inventing unrelated facts.
            """.trimIndent()
        } else {
            error("تکایە دەق یان بەستەری یوتیوب دابنێ")
        }

        val jsonText = streamJsonWithFallback(
            primary = primarySubtitleHydrogen,
            fallback = fallbackSubtitleFlashLite,
            useFastOnly = preferredModel == GeminiModelOption.FLASH_LITE,
            promptContent = content { text(promptText) }
        )
        parseSegmentsJson(jsonText, targetDuration)
    }

    suspend fun detectAndTranslateFrameText(
        frameBitmap: Bitmap,
        currentTimeMs: Long,
        durationMs: Long,
        preferredModel: GeminiModelOption
    ): Result<List<OcrOverlayMask>> = runCatching {
        val prompt = content {
            image(frameBitmap)
            text(
                """
                Detect all readable foreign text overlays, titles, subtitles, captions, or signs visible in this video frame.
                Return normalized bounding boxes (x, y, width, height from 0.0 to 1.0) and translate each block to concise Kurdish Sorani so it can cleanly replace the original text on screen.
                """.trimIndent()
            )
        }
        val jsonText = streamJsonWithFallback(
            primary = primaryOcrHydrogen,
            fallback = fallbackOcrFlashLite,
            useFastOnly = preferredModel == GeminiModelOption.FLASH_LITE,
            promptContent = prompt
        )
        parseOcrJson(jsonText, currentTimeMs, durationMs)
    }

    private fun parseSegmentsJson(jsonString: String, maxDurationMs: Long): List<SubtitleSegment> {
        if (jsonString.isBlank()) error("مۆدێل هیچ وەڵامێکی نەگەڕاندەوە")
        val root = JSONObject(jsonString)
        val arr = root.optJSONArray("segments") ?: return emptyList()
        val parsed = buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val textKu = obj.optString("kurdishText").trim()
                if (textKu.isEmpty()) continue
                val start = obj.optLong("startMs", i * 3000L).coerceAtLeast(0L)
                val rawEnd = obj.optLong("endMs", start + 2500L)
                val end = rawEnd.coerceAtLeast(start + 400L).let {
                    if (maxDurationMs > 0L) it.coerceAtMost(maxDurationMs.coerceAtLeast(start + 400L)) else it
                }
                val wordsArr = obj.optJSONArray("words")
                val words = if (wordsArr != null && wordsArr.length() > 0) {
                    buildList {
                        for (j in 0 until wordsArr.length()) {
                            val w = wordsArr.getJSONObject(j)
                            val token = w.optString("word").trim()
                            if (token.isNotEmpty()) {
                                val ws = w.optLong("startMs", start).coerceIn(start, end)
                                val we = w.optLong("endMs", end).coerceIn(ws, end)
                                add(WordTiming(token, ws, we.coerceAtLeast(ws + 30L)))
                            }
                        }
                    }
                } else emptyList()

                add(
                    SubtitleSegment(
                        startMs = start,
                        endMs = end,
                        textKu = textKu,
                        originalText = obj.optString("originalText").trim(),
                        customWords = words
                    )
                )
            }
        }
        return parsed.sortedBy { it.startMs }
    }

    private fun parseOcrJson(
        jsonString: String,
        currentTimeMs: Long,
        durationMs: Long
    ): List<OcrOverlayMask> {
        if (jsonString.isBlank()) return emptyList()
        val root = JSONObject(jsonString)
        val arr = root.optJSONArray("items") ?: return emptyList()
        val start = (currentTimeMs - 1500L).coerceAtLeast(0L)
        val end = if (durationMs > 0L) {
            (currentTimeMs + 4500L).coerceAtMost(durationMs).coerceAtLeast(start + 1500L)
        } else {
            currentTimeMs + 6000L
        }

        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val translated = o.optString("kurdishTranslation").trim()
                if (translated.isEmpty()) continue
                val x = o.optDouble("x", 0.1).toFloat().coerceIn(0f, 0.9f)
                val y = o.optDouble("y", 0.1).toFloat().coerceIn(0f, 0.9f)
                val w = o.optDouble("width", 0.35).toFloat().coerceIn(0.08f, 1f - x)
                val h = o.optDouble("height", 0.10).toFloat().coerceIn(0.05f, 1f - y)
                add(
                    OcrOverlayMask(
                        x = x,
                        y = y,
                        width = w,
                        height = h,
                        detectedText = o.optString("detectedText").trim(),
                        detectedLanguage = o.optString("detectedLanguage").trim(),
                        translatedTextKu = translated,
                        maskStyle = MaskStyle.BLUR,
                        backgroundColorArgb = 0xFF06090FL,
                        textColorArgb = 0xFFFFFFFFL,
                        opacity = 0.88f,
                        blurRadius = 14f,
                        startMs = start,
                        endMs = end
                    )
                )
            }
        }
    }
}

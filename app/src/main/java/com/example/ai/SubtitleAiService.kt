package com.example.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import kotlin.math.abs

private const val TAG = "SubtitleAiService"
private const val SINGLE_TIMEOUT_MS = 35_000L
private const val CHUNK_TIMEOUT_MS = 90_000L
private const val MAX_CHUNK_RETRIES = 2

enum class GeminiModelOption {
    HYDROGEN,
    FLASH_LITE
}

data class WordTiming(
    val word: String,
    val startMs: Long,
    val endMs: Long
)

data class SubtitleSegment(
    val startMs: Long,
    val endMs: Long,
    val textKu: String,
    val customWords: List<WordTiming> = emptyList()
)

data class MediaChunkInput(
    val bytes: ByteArray,
    val mimeType: String,
    val offsetMs: Long,
    val durationMs: Long
)

class SubtitleAiService {

    private val subtitleResponseSchema: Schema = Schema.obj(
        properties = mapOf(
            "segments" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "startMs" to Schema.integer(),
                        "endMs" to Schema.integer(),
                        "textKu" to Schema.string(),
                        "words" to Schema.array(
                            items = Schema.obj(
                                properties = mapOf(
                                    "word" to Schema.string(),
                                    "startMs" to Schema.integer(),
                                    "endMs" to Schema.integer()
                                ),
                                optionalProperties = listOf("word", "startMs", "endMs")
                            )
                        )
                    ),
                    optionalProperties = listOf("words")
                )
            )
        )
    )

    private val primarySubtitleStandard by lazy {
        subtitleModel(
            modelId = "gemini-4-hydrogen",
            level = ThinkingLevel.LOW,
            maxTokens = 8192
        )
    }

    private val primarySubtitleLongForm by lazy {
        subtitleModel(
            modelId = "gemini-4-hydrogen",
            level = ThinkingLevel.LOW,
            maxTokens = 16384
        )
    }

    private val fallbackSubtitleFlashLite by lazy {
        subtitleModel(
            modelId = "gemini-3-flash-lite",
            level = ThinkingLevel.MINIMAL,
            maxTokens = 16384
        )
    }

    private fun subtitleModel(
        modelId: String,
        level: ThinkingLevel,
        maxTokens: Int
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelId,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = subtitleResponseSchema
            maxOutputTokens = maxTokens
            thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content {
            text(
                """
                You are an expert Kurdish Sorani (کوردی سۆرانی) broadcast subtitler and translator.
                Translate completely and accurately without summarizing, skipping sentences, or cutting endings.
                Always use natural Central Kurdish in standard Unicode Arabic script (ڕ، ڵ، ۆ، ێ، ە، چ، پ، ژ، گ، ڤ).
                Keep segments strictly ordered, non-overlapping, and naturally timed.
                """.trimIndent()
            )
        }
    )

    suspend fun transcribeAndTranslateMedia(
        mediaBytes: ByteArray,
        mimeType: String,
        durationMs: Long,
        preferredModel: GeminiModelOption,
        includeWordTimings: Boolean = true
    ): Result<List<SubtitleSegment>> = runCatching {
        currentCoroutineContext().ensureActive()
        val safeMime = mimeType.ifBlank { "audio/mp4" }
        val wordNote = if (includeWordTimings) {
            "Include word-level timings inside `words`."
        } else {
            "Omit `words` to avoid truncation."
        }

        val prompt = content {
            inlineData(mediaBytes, safeMime)
            text(
                """
                Transcribe every spoken phrase from start to finish and translate into natural Kurdish Sorani.
                Total duration: ${durationMs.coerceAtLeast(1000L)}ms.$wordNote
                """.trimIndent()
            )
        }

        val jsonText = streamJsonWithFallback(
            primary = primarySubtitleStandard,
            fallback = fallbackSubtitleFlashLite,
            useFastOnly = preferredModel == GeminiModelOption.FLASH_LITE,
            timeoutMs = SINGLE_TIMEOUT_MS,
            promptContent = prompt
        )
        mergeAndSanitizeSegments(parseSegmentsJson(jsonText, durationMs))
    }

    suspend fun transcribeAndTranslateChunkedMedia(
        chunks: List<MediaChunkInput>,
        preferredModel: GeminiModelOption,
        includeWordTimings: Boolean = false,
        onChunkProgress: (completed: Int, total: Int, statusText: String) -> Unit = { _, _, _ -> }
    ): Result<List<SubtitleSegment>> = runCatching {
        if (chunks.isEmpty()) return@runCatching emptyList()

        val allSegments = mutableListOf<SubtitleSegment>()
        val total = chunks.size

        chunks.forEachIndexed { index, chunk ->
            currentCoroutineContext().ensureActive()
            onChunkProgress(index, total, "وەرگێڕانی پارچەی ${index + 1} لە $total...")

            val safeMime = chunk.mimeType.ifBlank { "audio/mp4" }
            val wordInstruction = if (includeWordTimings) {
                "Include accurate word-level timings in Kurdish Sorani inside `words`."
            } else {
                "Omit `words` to keep output complete and prevent truncation; focus on full, natural Kurdish Sorani sentences."
            }

            val prompt = content {
                inlineData(chunk.bytes, safeMime)
                text(
                    """
                    Listen carefully to this media segment (chunk ${index + 1} of $total, duration:${chunk.durationMs}ms).
                    Transcribe EVERY spoken phrase completely from start to finish without skipping, summarizing, or cutting endings.
                    Translate into natural, fluent Kurdish Sorani (کوردی سۆرانی) with accurate startMs and endMs relative to 0..${chunk.durationMs}ms.$wordInstruction
                    If there is no speech in this chunk, return an empty segments list.
                    """.trimIndent()
                )
            }

            val jsonText = streamChunkWithRetry(
                primary = primarySubtitleLongForm,
                fallback = fallbackSubtitleFlashLite,
                useFastOnly = preferredModel == GeminiModelOption.FLASH_LITE,
                promptContent = prompt
            )

            val parsed = parseSegmentsJson(jsonText, chunk.durationMs)
            val shifted = parsed.map { seg ->
                val absStart = (chunk.offsetMs + seg.startMs).coerceAtLeast(chunk.offsetMs)
                val absEnd = (chunk.offsetMs + seg.endMs).coerceAtLeast(absStart + 400L)
                val shiftedWords = seg.customWords.map { w ->
                    val ws = (chunk.offsetMs + w.startMs).coerceIn(absStart, absEnd)
                    val we = (chunk.offsetMs + w.endMs).coerceIn(ws, absEnd)
                    WordTiming(w.word, ws, we.coerceAtLeast(ws + 30L))
                }
                seg.copy(
                    startMs = absStart,
                    endMs = absEnd,
                    customWords = shiftedWords
                )
            }
            allSegments.addAll(shifted)
        }

        onChunkProgress(total, total, "ڕێکخستنەوەی کات و ژێرنووسەکان...")
        mergeAndSanitizeSegments(allSegments)
    }

    private suspend fun streamChunkWithRetry(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        useFastOnly: Boolean,
        promptContent: Content
    ): String {
        var lastError: Throwable? = null
        for (attempt in 0..MAX_CHUNK_RETRIES) {
            currentCoroutineContext().ensureActive()
            try {
                return streamJsonWithFallback(
                    primary = primary,
                    fallback = fallback,
                    useFastOnly = useFastOnly,
                    timeoutMs = CHUNK_TIMEOUT_MS,
                    promptContent = promptContent
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                val msg = e.message.orEmpty().lowercase()
                if ("app check" in msg || !isTransientAiFailure(e) || attempt == MAX_CHUNK_RETRIES) {
                    throw e
                }
                Log.w(TAG, "Chunk attempt ${attempt + 1} failed, retrying...", e)
                delay(1200L * (attempt + 1))
            }
        }
        throw lastError ?: IllegalStateException("Unknown chunk transcription failure")
    }

    private suspend fun streamJsonWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        useFastOnly: Boolean,
        timeoutMs: Long,
        promptContent: Content
    ): String {
        if (useFastOnly) {
            return collectStream(fallback, promptContent, timeoutMs)
        }
        return try {
            collectStream(primary, promptContent, timeoutMs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || !isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model failed; switching to fallback model", e)
            collectStream(fallback, promptContent, timeoutMs)
        }
    }

    private suspend fun collectStream(
        model: GenerativeModel,
        promptContent: Content,
        timeoutMs: Long
    ): String = withTimeout(timeoutMs) {
        val buffer = StringBuilder()
        model.generateContentStream(promptContent).collect { chunk ->
            buffer.append(chunk.text.orEmpty())
        }
        buffer.toString()
    }

    private fun isTransientAiFailure(error: Throwable): Boolean {
        if (error is SocketTimeoutException || error is IOException) return true
        val msg = error.message.orEmpty().lowercase()
        return listOf(
            "timeout", "timed out", "deadline", "unavailable",
            "overloaded", "resource exhausted", "429", "500", "502", "503", "504", "network"
        ).any { it in msg }
    }

    private fun parseSegmentsJson(rawJson: String, fallbackDurationMs: Long): List<SubtitleSegment> {
        val cleaned = rawJson
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .

package com.example.model

import android.net.Uri
import java.util.UUID

enum class StudioTab(val labelKu: String) {
    TRANSLATE("وەرگێڕان"),
    STYLE_FONT("دیزاین و فۆنت"),
    ANIMATION("جووڵە و ڕەنگ"),
    OCR_REPLACE("لابردنی نووسین"),
    EXPORT("هەناردن")
}

enum class AspectRatioPreset(val id: String, val labelKu: String, val shortLabel: String, val ratio: Float?) {
    AUTO("auto", "خۆکار (Auto)", "Auto", null),
    PORTRAIT_9_16("9:16", "تیک تۆک و ڕیڵز (9:16)", "9:16", 9f / 16f),
    LANDSCAPE_16_9("16:9", "یوتیوب (16:9)", "16:9", 16f / 9f),
    SQUARE_1_1("1:1", "چوارگۆشە (1:1)", "1:1", 1f),
    PORTRAIT_4_5("4:5", "ئینیستاگرام (4:5)", "4:5", 4f / 5f)
}

enum class FitMode(val labelKu: String) {
    FIT("گونجاندن (Fit)"),
    FILL("پڕکردنەوە (Fill)")
}

enum class KaraokeAnimation(val id: String, val labelKu: String, val descriptionKu: String) {
    HIGHLIGHT_COLOR(
        "highlight",
        "ڕەنگکردنی وشەی چالاک",
        "وشەی قسەکردن ڕەنگی جیاواز و دیاری دەبێت"
    ),
    POP_SCALE(
        "pop",
        "گەورەبوون و جووڵە (Pop)",
        "وشەی چالاک بە نەرمی گەورە دەبێتەوە و دەردەکەوێت"
    ),
    GLOW_EFFECT(
        "glow",
        "درەوشانەوە (Glow)",
        "ڕووناکییەکی نیۆن بە دەوری وشەی چالاکدا دەدرەوشێتەوە"
    ),
    FADE_SLIDE(
        "slide",
        "هاتنە ژوورەوەی نەرم",
        "وشەکان بە جووڵەیەکی هێمن بۆ سەرەوە دەردەکەون"
    )
}

enum class GeminiModelOption(val modelId: String, val labelKu: String, val badgeKu: String) {
    HYDROGEN("gemini-4-hydrogen", "مۆدێلی پێشکەوتوو (دەنگ و وێنە)", "پێشنیازکراو"),
    FLASH_LITE("gemini-3.5-flash-lite", "مۆدێلی خێرا (Lite)", "خێراتر")
}

enum class MediaKind {
    NONE, VIDEO, AUDIO, YOUTUBE
}

data class YouTubeMetadata(
    val videoId: String,
    val url: String,
    val title: String,
    val authorName: String,
    val thumbnailUrl: String
)

data class MediaSource(
    val kind: MediaKind = MediaKind.NONE,
    val uri: Uri? = null,
    val displayName: String = "",
    val mimeType: String = "",
    val durationMs: Long = 0L,
    val naturalWidth: Int = 1280,
    val naturalHeight: Int = 720,
    val youTube: YouTubeMetadata? = null
) {
    val naturalAspectRatio: Float
        get() = if (naturalHeight > 0 && naturalWidth > 0) {
            naturalWidth.toFloat() / naturalHeight.toFloat()
        } else 16f / 9f
}

data class WordTiming(
    val word: String,
    val startMs: Long,
    val endMs: Long
)

data class SubtitleSegment(
    val id: String = UUID.randomUUID().toString(),
    val startMs: Long,
    val endMs: Long,
    val textKu: String,
    val originalText: String = "",
    val customWords: List<WordTiming> = emptyList()
) {
    /**
     * Returns explicit word timings if present and matching the current text,
     * otherwise distributes timestamps evenly weighted by word length.
     */
    fun resolvedWords(): List<WordTiming> {
        val tokens = textKu.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()
        if (customWords.size == tokens.size && customWords.zip(tokens).all { it.first.word == it.second }) {
            return customWords
        }
        val totalDuration = (endMs - startMs).coerceAtLeast(100L)
        val totalWeight = tokens.sumOf { it.length.coerceAtLeast(2) }.toFloat()
        var cursor = startMs.toFloat()
        return tokens.mapIndexed { index, word ->
            val weight = word.length.coerceAtLeast(2) / totalWeight
            val wordStart = cursor.toLong()
            val wordEnd = if (index == tokens.lastIndex) {
                endMs
            } else {
                (cursor + totalDuration * weight).toLong().coerceAtLeast(wordStart + 40L)
            }
            cursor += totalDuration * weight
            WordTiming(word, wordStart, wordEnd.coerceAtMost(endMs))
        }
    }
}

enum class MaskStyle(val labelKu: String) {
    BLUR("تەمومژ (Blur)"),
    SOLID("ڕەنگی ڕەق (Solid)")
}

data class OcrOverlayMask(
    val id: String = UUID.randomUUID().toString(),
    val x: Float,      // normalized 0..1 from left of video frame
    val y: Float,      // normalized 0..1 from top of video frame
    val width: Float,  // normalized 0..1
    val height: Float, // normalized 0..1
    val detectedText: String = "",
    val detectedLanguage: String = "",
    val translatedTextKu: String,
    val maskStyle: MaskStyle = MaskStyle.BLUR,
    val backgroundColorArgb: Long = 0xFF06090FL,
    val textColorArgb: Long = 0xFFFFFFFFL,
    val opacity: Float = 0.85f,
    val blurRadius: Float = 14f,
    val startMs: Long = 0L,
    val endMs: Long = 60_000L,
    val fontScale: Float = 1.0f
)

data class SubtitleStyle(
    val fontId: String = "vazirmatn",
    val fontSizeSp: Float = 20f,
    val textColorArgb: Long = 0xFFE2E8F0L,
    val activeWordColorArgb: Long = 0xFF22D3EEL,
    val backgroundEnabled: Boolean = true,
    val backgroundColorArgb: Long = 0xFF06090FL,
    val backgroundOpacity: Float = 0.72f,
    val boxPaddingDp: Float = 10f,
    val boxCornerRadiusDp: Float = 12f,
    val strokeEnabled: Boolean = true,
    val strokeColorArgb: Long = 0xFF000000L,
    val strokeWidthPx: Float = 4f,
    val animation: KaraokeAnimation = KaraokeAnimation.HIGHLIGHT_COLOR,
    val verticalPosition: Float = 0.84f, // 0.1 (top) to 0.94 (bottom)
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.AUTO,
    val fitMode: FitMode = FitMode.FIT,
    val popScaleFactor: Float = 1.18f,
    val glowIntensity: Float = 14f
)

data class CustomFontEntry(
    val id: String,
    val displayName: String,
    val isBuiltIn: Boolean,
    val fontResId: Int? = null,
    val filePath: String? = null
)

sealed interface AiTaskState {
    data object Idle : AiTaskState
    data class Running(val labelKu: String) : AiTaskState
    data class Success(val messageKu: String) : AiTaskState
    data class Error(val messageKu: String) : AiTaskState
}

sealed interface ExportTaskState {
    data object Idle : ExportTaskState
    data class Running(val labelKu: String, val progress: Float) : ExportTaskState
    data class Success(val messageKu: String, val outputUri: Uri? = null) : ExportTaskState
    data class Error(val messageKu: String) : ExportTaskState
}

fun formatTimestampSrt(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val hours = safe / 3_600_000L
    val minutes = (safe % 3_600_000L) / 60_000L
    val seconds = (safe % 60_000L) / 1_000L
    val millis = safe % 1_000L
    return String.format(java.util.Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis)
}

fun formatTimestampVtt(ms: Long): String = formatTimestampSrt(ms).replace(',', '.')

fun formatDisplayTime(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val hours = safe / 3_600_000L
    val minutes = (safe % 3_600_000L) / 60_000L
    val seconds = (safe % 60_000L) / 1_000L
    return if (hours > 0) {
        String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
    }
}

fun formatDisplayTimeWithMillis(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val minutes = safe / 60_000L
    val seconds = (safe % 60_000L) / 1_000L
    val tenths = (safe % 1_000L) / 100L
    return String.format(java.util.Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
}

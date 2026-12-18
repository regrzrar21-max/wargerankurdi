package com.example.data

import android.content.Context
import com.example.model.AspectRatioPreset
import com.example.model.FitMode
import com.example.model.GeminiModelOption
import com.example.model.KaraokeAnimation
import com.example.model.MaskStyle
import com.example.model.OcrOverlayMask
import com.example.model.SubtitleSegment
import com.example.model.SubtitleStyle
import com.example.model.WordTiming
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local persistent storage (Android SharedPreferences equivalent of localStorage)
 * for subtitle style settings, selected Gemini model, auto-saved segments, and OCR masks.
 */
class StudioPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("zhernus_studio_prefs", Context.MODE_PRIVATE)

    fun loadStyle(): SubtitleStyle {
        val raw = prefs.getString(KEY_STYLE, null) ?: return SubtitleStyle()
        return runCatching {
            val obj = JSONObject(raw)
            SubtitleStyle(
                fontId = obj.optString("fontId", "vazirmatn"),
                fontSizeSp = obj.optDouble("fontSizeSp", 20.0).toFloat(),
                textColorArgb = obj.optLong("textColorArgb", 0xFFE2E8F0L),
                activeWordColorArgb = obj.optLong("activeWordColorArgb", 0xFF22D3EEL),
                backgroundEnabled = obj.optBoolean("backgroundEnabled", true),
                backgroundColorArgb = obj.optLong("backgroundColorArgb", 0xFF06090FL),
                backgroundOpacity = obj.optDouble("backgroundOpacity", 0.72).toFloat(),
                boxPaddingDp = obj.optDouble("boxPaddingDp", 10.0).toFloat(),
                boxCornerRadiusDp = obj.optDouble("boxCornerRadiusDp", 12.0).toFloat(),
                strokeEnabled = obj.optBoolean("strokeEnabled", true),
                strokeColorArgb = obj.optLong("strokeColorArgb", 0xFF000000L),
                strokeWidthPx = obj.optDouble("strokeWidthPx", 4.0).toFloat(),
                animation = KaraokeAnimation.entries.find { it.id == obj.optString("animation") }
                    ?: KaraokeAnimation.HIGHLIGHT_COLOR,
                verticalPosition = obj.optDouble("verticalPosition", 0.84).toFloat(),
                aspectRatio = AspectRatioPreset.entries.find { it.id == obj.optString("aspectRatio") }
                    ?: AspectRatioPreset.AUTO,
                fitMode = if (obj.optString("fitMode") == FitMode.FILL.name) FitMode.FILL else FitMode.FIT,
                popScaleFactor = obj.optDouble("popScaleFactor", 1.18).toFloat(),
                glowIntensity = obj.optDouble("glowIntensity", 14.0).toFloat()
            )
        }.getOrDefault(SubtitleStyle())
    }

    fun saveStyle(style: SubtitleStyle) {
        val obj = JSONObject().apply {
            put("fontId", style.fontId)
            put("fontSizeSp", style.fontSizeSp.toDouble())
            put("textColorArgb", style.textColorArgb)
            put("activeWordColorArgb", style.activeWordColorArgb)
            put("backgroundEnabled", style.backgroundEnabled)
            put("backgroundColorArgb", style.backgroundColorArgb)
            put("backgroundOpacity", style.backgroundOpacity.toDouble())
            put("boxPaddingDp", style.boxPaddingDp.toDouble())
            put("boxCornerRadiusDp", style.boxCornerRadiusDp.toDouble())
            put("strokeEnabled", style.strokeEnabled)
            put("strokeColorArgb", style.strokeColorArgb)
            put("strokeWidthPx", style.strokeWidthPx.toDouble())
            put("animation", style.animation.id)
            put("verticalPosition", style.verticalPosition.toDouble())
            put("aspectRatio", style.aspectRatio.id)
            put("fitMode", style.fitMode.name)
            put("popScaleFactor", style.popScaleFactor.toDouble())
            put("glowIntensity", style.glowIntensity.toDouble())
        }
        prefs.edit().putString(KEY_STYLE, obj.toString()).apply()
    }

    fun loadModelOption(): GeminiModelOption {
        val id = prefs.getString(KEY_MODEL, GeminiModelOption.HYDROGEN.modelId)
        return GeminiModelOption.entries.find { it.modelId == id } ?: GeminiModelOption.HYDROGEN
    }

    fun saveModelOption(option: GeminiModelOption) {
        prefs.edit().putString(KEY_MODEL, option.modelId).apply()
    }

    fun saveSegments(segments: List<SubtitleSegment>) {
        val arr = JSONArray()
        segments.forEach { seg ->
            val wordsArr = JSONArray()
            seg.customWords.forEach { w ->
                wordsArr.put(
                    JSONObject().apply {
                        put("w", w.word)
                        put("s", w.startMs)
                        put("e", w.endMs)
                    }
                )
            }
            arr.put(
                JSONObject().apply {
                    put("id", seg.id)
                    put("startMs", seg.startMs)
                    put("endMs", seg.endMs)
                    put("textKu", seg.textKu)
                    put("originalText", seg.originalText)
                    put("words", wordsArr)
                }
            )
        }
        prefs.edit().putString(KEY_SEGMENTS, arr.toString()).apply()
    }

    fun loadSegments(): List<SubtitleSegment> {
        val raw = prefs.getString(KEY_SEGMENTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val wordsArr = obj.optJSONArray("words") ?: JSONArray()
                    val words = buildList {
                        for (j in 0 until wordsArr.length()) {
                            val w = wordsArr.getJSONObject(j)
                            add(WordTiming(w.getString("w"), w.getLong("s"), w.getLong("e")))
                        }
                    }
                    add(
                        SubtitleSegment(
                            id = obj.optString("id"),
                            startMs = obj.getLong("startMs"),
                            endMs = obj.getLong("endMs"),
                            textKu = obj.getString("textKu"),
                            originalText = obj.optString("originalText"),
                            customWords = words
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveMasks(masks: List<OcrOverlayMask>) {
        val arr = JSONArray()
        masks.forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("x", m.x.toDouble())
                    put("y", m.y.toDouble())
                    put("w", m.width.toDouble())
                    put("h", m.height.toDouble())
                    put("dt", m.detectedText)
                    put("dl", m.detectedLanguage)
                    put("tt", m.translatedTextKu)
                    put("ms", m.maskStyle.name)
                    put("bg", m.backgroundColorArgb)
                    put("tc", m.textColorArgb)
                    put("op", m.opacity.toDouble())
                    put("br", m.blurRadius.toDouble())
                    put("s", m.startMs)
                    put("e", m.endMs)
                    put("fs", m.fontScale.toDouble())
                }
            )
        }
        prefs.edit().putString(KEY_MASKS, arr.toString()).apply()
    }

    fun loadMasks(): List<OcrOverlayMask> {
        val raw = prefs.getString(KEY_MASKS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        OcrOverlayMask(
                            id = o.optString("id"),
                            x = o.getDouble("x").toFloat(),
                            y = o.getDouble("y").toFloat(),
                            width = o.getDouble("w").toFloat(),
                            height = o.getDouble("h").toFloat(),
                            detectedText = o.optString("dt"),
                            detectedLanguage = o.optString("dl"),
                            translatedTextKu = o.getString("tt"),
                            maskStyle = if (o.optString("ms") == MaskStyle.SOLID.name) MaskStyle.SOLID else MaskStyle.BLUR,
                            backgroundColorArgb = o.optLong("bg", 0xFF06090FL),
                            textColorArgb = o.optLong("tc", 0xFFFFFFFFL),
                            opacity = o.optDouble("op", 0.85).toFloat(),
                            blurRadius = o.optDouble("br", 14.0).toFloat(),
                            startMs = o.optLong("s", 0L),
                            endMs = o.optLong("e", 60_000L),
                            fontScale = o.optDouble("fs", 1.0).toFloat()
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun clearProjectData() {
        prefs.edit().remove(KEY_SEGMENTS).remove(KEY_MASKS).apply()
    }

    companion object {
        private const val KEY_STYLE = "subtitle_style_json"
        private const val KEY_MODEL = "gemini_model_id"
        private const val KEY_SEGMENTS = "saved_segments_json"
        private const val KEY_MASKS = "saved_masks_json"
    }
}

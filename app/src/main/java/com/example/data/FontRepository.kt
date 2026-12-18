package com.example.data

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.text.font.FontFamily
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.model.CustomFontEntry
import com.example.ui.theme.CairoFamily
import com.example.ui.theme.NotoSansArabicFamily
import com.example.ui.theme.TajawalFamily
import com.example.ui.theme.VazirmatnFamily
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class FontRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("zhernus_fonts", Context.MODE_PRIVATE)
    private val fontsDir = File(context.filesDir, "custom_fonts").apply { mkdirs() }
    private val typefaceCache = mutableMapOf<String, Typeface>()
    private val fontFamilyCache = mutableMapOf<String, FontFamily>()

    val builtInFonts: List<CustomFontEntry> = listOf(
        CustomFontEntry("vazirmatn", "ڤەزیرمەتن (Vazirmatn)", true, fontResId = R.font.vazirmatn),
        CustomFontEntry("noto_sans_arabic", "نۆتۆ سانس (Noto Sans)", true, fontResId = R.font.noto_sans_arabic),
        CustomFontEntry("cairo", "قاهیرە (Cairo)", true, fontResId = R.font.cairo),
        CustomFontEntry("tajawal", "تەجەوول (Tajawal)", true, fontResId = R.font.tajawal)
    )

    fun getAllFonts(): List<CustomFontEntry> = builtInFonts + loadCustomFonts()

    private fun loadCustomFonts(): List<CustomFontEntry> {
        val raw = prefs.getString(KEY_CUSTOM_FONTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val path = obj.optString("filePath")
                    if (path.isNotEmpty() && File(path).exists()) {
                        add(
                            CustomFontEntry(
                                id = obj.getString("id"),
                                displayName = obj.getString("displayName"),
                                isBuiltIn = false,
                                filePath = path
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveCustomFonts(list: List<CustomFontEntry>) {
        val arr = JSONArray()
        list.forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("displayName", entry.displayName)
                    put("filePath", entry.filePath ?: "")
                }
            )
        }
        prefs.edit().putString(KEY_CUSTOM_FONTS, arr.toString()).apply()
    }

    fun importFontFromUri(uri: Uri): Result<CustomFontEntry> = runCatching {
        val originalName = queryDisplayName(uri) ?: "custom_font.ttf"
        val cleanName = originalName.substringBeforeLast('.').ifBlank { "فۆنتی کوردی" }
        val ext = originalName.substringAfterLast('.', "ttf").lowercase()
        require(ext in setOf("ttf", "otf")) {
            "تەنها فایلی فۆنتی .TTF یان .OTF پشتگیری دەکرێت"
        }

        val id = "custom_${UUID.randomUUID().toString().take(8)}"
        val destFile = File(fontsDir, "$id.$ext")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output)
            }
        } ?: error("نەتوانرا فایلی فۆنتەکە بخوێندرێتەوە")

        // Verify Android can parse the typeface before registering
        val typeface = Typeface.createFromFile(destFile)
            ?: error("فایلەکە فۆنتێکی دروست نییە")

        val entry = CustomFontEntry(
            id = id,
            displayName = cleanName,
            isBuiltIn = false,
            filePath = destFile.absolutePath
        )
        typefaceCache[id] = typeface
        fontFamilyCache[id] = FontFamily(typeface)

        val updated = loadCustomFonts() + entry
        saveCustomFonts(updated)
        entry
    }

    fun deleteCustomFont(fontId: String): List<CustomFontEntry> {
        val current = loadCustomFonts()
        val target = current.find { it.id == fontId }
        if (target?.filePath != null) {
            File(target.filePath).delete()
        }
        typefaceCache.remove(fontId)
        fontFamilyCache.remove(fontId)
        val remaining = current.filterNot { it.id == fontId }
        saveCustomFonts(remaining)
        return builtInFonts + remaining
    }

    fun resolveComposeFontFamily(fontId: String): FontFamily {
        return when (fontId) {
            "vazirmatn" -> VazirmatnFamily
            "noto_sans_arabic" -> NotoSansArabicFamily
            "cairo" -> CairoFamily
            "tajawal" -> TajawalFamily
            else -> fontFamilyCache[fontId] ?: run {
                val entry = loadCustomFonts().find { it.id == fontId }
                val file = entry?.filePath?.let { File(it) }
                if (file != null && file.exists()) {
                    val tf = runCatching { Typeface.createFromFile(file) }.getOrNull()
                    if (tf != null) {
                        typefaceCache[fontId] = tf
                        FontFamily(tf).also { fontFamilyCache[fontId] = it }
                    } else VazirmatnFamily
                } else VazirmatnFamily
            }
        }
    }

    fun resolveAndroidTypeface(fontId: String): Typeface {
        typefaceCache[fontId]?.let { return it }
        val builtIn = builtInFonts.find { it.id == fontId }
        if (builtIn?.fontResId != null) {
            val tf = runCatching { ResourcesCompat.getFont(context, builtIn.fontResId) }.getOrNull()
            if (tf != null) {
                typefaceCache[fontId] = tf
                return tf
            }
        }
        val custom = loadCustomFonts().find { it.id == fontId }
        if (custom?.filePath != null && File(custom.filePath).exists()) {
            val tf = runCatching { Typeface.createFromFile(File(custom.filePath)) }.getOrNull()
            if (tf != null) {
                typefaceCache[fontId] = tf
                return tf
            }
        }
        return Typeface.DEFAULT_BOLD
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }

    companion object {
        private const val KEY_CUSTOM_FONTS = "custom_fonts_json"
    }
}

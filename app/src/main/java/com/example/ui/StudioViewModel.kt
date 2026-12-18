package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.compose.ui.text.font.FontFamily
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.SubtitleAiService
import com.example.data.FontRepository
import com.example.data.StudioPreferences
import com.example.export.SubtitleExporter
import com.example.export.VideoBurnInExporter
import com.example.media.MediaUtils
import com.example.model.AiTaskState
import com.example.model.CustomFontEntry
import com.example.model.ExportTaskState
import com.example.model.GeminiModelOption
import com.example.model.MaskStyle
import com.example.model.MediaKind
import com.example.model.MediaSource
import com.example.model.OcrOverlayMask
import com.example.model.StudioTab
import com.example.model.SubtitleSegment
import com.example.model.SubtitleStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "StudioViewModel"

data class StudioUiState(
    val activeTab: StudioTab = StudioTab.TRANSLATE,
    val mediaSource: MediaSource = MediaSource(),
    val youTubeThumbnail: Bitmap? = null,
    val waveformPeaks: List<Float> = emptyList(),
    val segments: List<SubtitleSegment> = emptyList(),
    val masks: List<OcrOverlayMask> = emptyList(),
    val selectedMaskId: String? = null,
    val style: SubtitleStyle = SubtitleStyle(),
    val fonts: List<CustomFontEntry> = emptyList(),
    val selectedModel: GeminiModelOption = GeminiModelOption.HYDROGEN,
    val currentPositionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val seekRequestMs: Long? = null,
    val aiState: AiTaskState = AiTaskState.Idle,
    val exportState: ExportTaskState = ExportTaskState.Idle,
    val showSettingsModal: Boolean = false,
    val showYouTubeWebEmbed: Boolean = false,
    val toastMessageKu: String? = null
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private val prefs = StudioPreferences(context)
    private val fontRepo = FontRepository(context)
    private val aiService = SubtitleAiService()

    private val _uiState = MutableStateFlow(
        StudioUiState(
            style = prefs.loadStyle(),
            selectedModel = prefs.loadModelOption(),
            fonts = fontRepo.getAllFonts(),
            segments = prefs.loadSegments(),
            masks = prefs.loadMasks()
        )
    )
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    fun selectTab(tab: StudioTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun setSettingsVisible(visible: Boolean) {
        _uiState.update { it.copy(showSettingsModal = visible) }
    }

    fun selectModel(option: GeminiModelOption) {
        prefs.saveModelOption(option)
        _uiState.update { it.copy(selectedModel = option) }
    }

    fun showToast(messageKu: String) {
        _uiState.update { it.copy(toastMessageKu = messageKu) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessageKu = null) }
    }

    fun dismissAiState() {
        _uiState.update { it.copy(aiState = AiTaskState.Idle) }
    }

    fun dismissExportState() {
        _uiState.update { it.copy(exportState = ExportTaskState.Idle) }
    }

    fun updateStyle(transform: (SubtitleStyle) -> SubtitleStyle) {
        _uiState.update { state ->
            val updated = transform(state.style)
            prefs.saveStyle(updated)
            state.copy(style = updated)
        }
    }

    fun resolveFontFamily(fontId: String): FontFamily = fontRepo.resolveComposeFontFamily(fontId)

    fun importCustomFont(uri: Uri) {
        viewModelScope.launch {
            fontRepo.importFontFromUri(uri)
                .onSuccess { entry ->
                    val allFonts = fontRepo.getAllFonts()
                    val newStyle = _uiState.value.style.copy(fontId = entry.id)
                    prefs.saveStyle(newStyle)
                    _uiState.update {
                        it.copy(
                            fonts = allFonts,
                            style = newStyle,
                            toastMessageKu = "فۆنتی \"${entry.displayName}\" زیادکرا و کارپێکرا"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(toastMessageKu = err.localizedMessage ?: "هەڵە لە زیادکردنی فۆنت")
                    }
                }
        }
    }

    fun deleteCustomFont(fontId: String) {
        val remaining = fontRepo.deleteCustomFont(fontId)
        _uiState.update { state ->
            val nextStyle = if (state.style.fontId == fontId) {
                state.style.copy(fontId = "vazirmatn").also { prefs.saveStyle(it) }
            } else state.style
            state.copy(fonts = remaining, style = nextStyle, toastMessageKu = "فۆنتەکە سڕایەوە")
        }
    }

    fun loadLocalMedia(uri: Uri, kind: MediaKind) {
        viewModelScope.launch {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val source = MediaUtils.inspectMediaSource(context, uri, kind)
            _uiState.update {
                it.copy(
                    mediaSource = source,
                    youTubeThumbnail = null,
                    showYouTubeWebEmbed = false,
                    currentPositionMs = 0L,
                    isPlaying = false,
                    seekRequestMs = 0L,
                    waveformPeaks = emptyList(),
                    toastMessageKu = "فایلی \"${source.displayName}\" ئامادەیە"
                )
            }
            val peaks = MediaUtils.extractWaveformPeaks(context, uri)
            _uiState.update { it.copy(waveformPeaks = peaks) }
        }
    }

    fun importYouTubeUrl(rawUrl: String) {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(toastMessageKu = "تکایە بەستەری یوتیوب بنووسە") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(aiState = AiTaskState.Running("هێنانی زانیاری یوتیوب...")) }
            MediaUtils.fetchYouTubeMetadata(trimmed)
                .onSuccess { yt ->
                    val thumb = MediaUtils.fetchBitmap(yt.thumbnailUrl)
                    _uiState.update {
                        it.copy(
                            mediaSource = MediaSource(
                                kind = MediaKind.YOUTUBE,
                                displayName = yt.title,
                                durationMs = 60_000L,
                                naturalWidth = 1280,
                                naturalHeight = 720,
                                youTube = yt
                            ),
                            youTubeThumbnail = thumb,
                            currentPositionMs = 0L,
                            isPlaying = false,
                            aiState = AiTaskState.Idle,
                            toastMessageKu = "ڤیدیۆی یوتیوب هێنرا: ${yt.title}"
                        )
                    }
                }
                .onFailure { err ->
                    Log.e(TAG, "YouTube metadata fetch failed", err)
                    _uiState.update {
                        it.copy(
                            aiState = AiTaskState.Error(
                                err.localizedMessage ?: "نەتوانرا زانیاری یوتیوب بهێندرێت"
                            )
                        )
                    }
                }
        }
    }

    fun toggleYouTubeEmbed() {
        _uiState.update { it.copy(showYouTubeWebEmbed = !it.showYouTubeWebEmbed) }
    }

    fun setPlaying(playing: Boolean) {
        _uiState.update { it.copy(isPlaying = playing) }
    }

    fun togglePlayPause() {
        _uiState.update { it.copy(isPlaying = !it.isPlaying) }
    }

    fun onPlaybackPositionUpdate(posMs: Long, durationMs: Long = 0L) {
        _uiState.update { state ->
            val resolvedDur = if (durationMs > 0L) durationMs else state.mediaSource.durationMs
            state.copy(
                currentPositionMs = posMs.coerceAtLeast(0L),
                mediaSource = if (resolvedDur != state.mediaSource.durationMs && resolvedDur > 0L) {
                    state.mediaSource.copy(durationMs = resolvedDur)
                } else state.mediaSource
            )
        }
    }

    fun seekTo(posMs: Long) {
        val safe = posMs.coerceAtLeast(0L)
        _uiState.update {
            it.copy(
                currentPositionMs = safe,
                seekRequestMs = safe
            )
        }
    }

    fun consumeSeekRequest() {
        _uiState.update { it.copy(seekRequestMs = null) }
    }

    fun transcribeCurrentMedia() {
        val source = _uiState.value.mediaSource
        if (source.kind == MediaKind.NONE) {
            _uiState.update { it.copy(toastMessageKu = "سەرەتا ڤیدیۆ یان دەنگێک هەڵبژێرە") }
            return
        }
        if (source.kind == MediaKind.YOUTUBE) {
            translateTextOrYouTube("")
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(aiState = AiTaskState.Running("دەرهێنانی دەنگ و وەرگێڕانی کوردی سۆرانی..."))
            }
            try {
                val (bytes, mime) = MediaUtils.readAudioBytesForAi(context, source).getOrElse { err ->
                    _uiState.update {
                        it.copy(aiState = AiTaskState.Error(err.localizedMessage ?: "هەڵە لە خوێندنەوەی دەنگ"))
                    }
                    return@launch
                }
                val result = aiService.transcribeAndTranslateMedia(
                    mediaBytes = bytes,
                    mimeType = mime,
                    durationMs = source.durationMs,
                    preferredModel = _uiState.value.selectedModel
                )
                result.onSuccess { newSegments ->
                    prefs.saveSegments(newSegments)
                    _uiState.update {
                        it.copy(
                            segments = newSegments,
                            aiState = if (newSegments.isEmpty()) {
                                AiTaskState.Error("هیچ قسەکردنێک لەم فایلەدا نەدۆزرایەوە")
                            } else {
                                AiTaskState.Success("${newSegments.size} دێڕ ژێرنووسی کوردی دروستکرا")
                            }
                        )
                    }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    Log.e(TAG, "AI transcription failed", err)
                    val msg = if (err is TimeoutCancellationException) {
                        "کاتی چاوەڕوانی تەواو بوو، تکایە دووبارە هەوڵبدەرەوە"
                    } else {
                        err.localizedMessage ?: "هەڵە لە پەیوەندی بە Gemini AI"
                    }
                    _uiState.update { it.copy(aiState = AiTaskState.Error(msg)) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Unexpected transcription error", e)
                _uiState.update {
                    it.copy(aiState = AiTaskState.Error(e.localizedMessage ?: "هەڵەیەک ڕوویدا"))
                }
            }
        }
    }

    fun translateTextOrYouTube(inputText: String) {
        val state = _uiState.value
        if (inputText.isBlank() && state.mediaSource.youTube == null) {
            _uiState.update { it.copy(toastMessageKu = "دەقێک یان بەستەری یوتیوب بنووسە بۆ وەرگێڕان") }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(aiState = AiTaskState.Running("وەرگێڕان و دابەشکردنی کاتەکان بە کوردی..."))
            }
            try {
                val res = aiService.translateTranscriptOrYouTube(
                    transcriptOrTopic = inputText,
                    youTube = state.mediaSource.youTube,
                    durationMs = state.mediaSource.durationMs,
                    preferredModel = state.selectedModel
                )
                res.onSuccess { segs ->
                    prefs.saveSegments(segs)
                    _uiState.update {
                        it.copy(
                            segments = segs,
                            aiState = AiTaskState.Success("${segs.size} دێڕ ژێرنووسی کوردی ئامادەکرا")
                        )
                    }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    Log.e(TAG, "Transcript translation failed", err)
                    val msg = if (err is TimeoutCancellationException) {
                        "کاتی وەرگێڕان تەواو بوو، دووبارە هەوڵبدە"
                    } else {
                        err.localizedMessage ?: "هەڵە لە وەرگێڕان"
                    }
                    _uiState.update { it.copy(aiState = AiTaskState.Error(msg)) }
                }
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    fun runVisionOcr() {
        val state = _uiState.value
        val source = state.mediaSource
        if (source.kind == MediaKind.NONE || source.kind == MediaKind.AUDIO) {
            _uiState.update { it.copy(toastMessageKu = "تکایە سەرەتا ڤیدیۆیەک هەڵبژێرە بۆ دۆزینەوەی نووسین") }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(aiState = AiTaskState.Running("شیکارکردنی وێنەی ئەم چرکەیە (OCR & Replace)..."))
            }
            try {
                val frame = when (source.kind) {
                    MediaKind.VIDEO -> source.uri?.let {
                        MediaUtils.extractVideoFrame(context, it, state.currentPositionMs)
                    }
                    MediaKind.YOUTUBE -> state.youTubeThumbnail
                    else -> null
                }
                if (frame == null) {
                    _uiState.update { it.copy(aiState = AiTaskState.Error("نەتوانرا فریم لە ڤیدیۆکە دەربهێندرێت")) }
                    return@launch
                }
                val res = aiService.detectAndTranslateFrameText(
                    frameBitmap = frame,
                    currentTimeMs = state.currentPositionMs,
                    durationMs = source.durationMs,
                    preferredModel = state.selectedModel
                )
                res.onSuccess { detected ->
                    if (detected.isEmpty()) {
                        _uiState.update {
                            it.copy(aiState = AiTaskState.Success("هیچ نووسینێکی بیانی لەم فریمەدا نەدۆزرایەوە"))
                        }
                    } else {
                        val merged = state.masks + detected
                        prefs.saveMasks(merged)
                        _uiState.update {
                            it.copy(
                                masks = merged,
                                selectedMaskId = detected.first().id,
                                aiState = AiTaskState.Success("${detected.size} نووسین دۆزرایەوە و وەرگێڕدرا")
                            )
                        }
                    }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    Log.e(TAG, "Vision OCR failed", err)
                    _uiState.update {
                        it.copy(aiState = AiTaskState.Error(err.localizedMessage ?: "هەڵە لە OCR"))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    // ---- Segment Editing ----

    fun addSegment() {
        val state = _uiState.value
        val start = state.currentPositionMs
        val end = (start + 3000L).let {
            if (state.mediaSource.durationMs > 0L) it.coerceAtMost(state.mediaSource.durationMs)
            else it
        }.coerceAtLeast(start + 1000L)
        val newSeg = SubtitleSegment(
            startMs = start,
            endMs = end,
            textKu = "ژێرنووسی نوێ لێرە بنووسە"
        )
        val updated = (state.segments + newSeg).sortedBy { it.startMs }
        saveAndSetSegments(updated)
    }

    fun updateSegment(id: String, newText: String? = null, startMs: Long? = null, endMs: Long? = null) {
        val updated = _uiState.value.segments.map { seg ->
            if (seg.id == id) {
                val s = (startMs ?: seg.startMs).coerceAtLeast(0L)
                val e = (endMs ?: seg.endMs).coerceAtLeast(s + 300L)
                seg.copy(
                    startMs = s,
                    endMs = e,
                    textKu = newText ?: seg.textKu,
                    customWords = if (newText != null && newText != seg.textKu) emptyList() else seg.customWords
                )
            } else seg
        }.sortedBy { it.startMs }
        saveAndSetSegments(updated)
    }

    fun deleteSegment(id: String) {
        val updated = _uiState.value.segments.filterNot { it.id == id }
        saveAndSetSegments(updated)
    }

    fun splitSegment(id: String) {
        val current = _uiState.value.segments
        val idx = current.indexOfFirst { it.id == id }
        if (idx == -1) return
        val seg = current[idx]
        val words = seg.textKu.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val midTime = (seg.startMs + seg.endMs) / 2L
        if (midTime - seg.startMs < 300L) return
        val splitIdx = (words.size / 2).coerceAtLeast(1)
        val firstText = words.take(splitIdx).joinToString(" ").ifEmpty { seg.textKu }
        val secondText = words.drop(splitIdx).joinToString(" ").ifEmpty { seg.textKu }
        val first = seg.copy(endMs = midTime, textKu = firstText, customWords = emptyList())
        val second = SubtitleSegment(startMs = midTime, endMs = seg.endMs, textKu = secondText)
        val updated = current.toMutableList().apply {
            removeAt(idx)
            add(idx, first)
            add(idx + 1, second)
        }
        saveAndSetSegments(updated)
    }

    fun mergeWithNext(id: String) {
        val current = _uiState.value.segments
        val idx = current.indexOfFirst { it.id == id }
        if (idx == -1 || idx >= current.lastIndex) return
        val first = current[idx]
        val second = current[idx + 1]
        val merged = first.copy(
            endMs = maxOf(first.endMs, second.endMs),
            textKu = "${first.textKu.trim()} ${second.textKu.trim()}".trim(),
            customWords = emptyList()
        )
        val updated = current.toMutableList().apply {
            removeAt(idx + 1)
            set(idx, merged)
        }
        saveAndSetSegments(updated)
    }

    private fun saveAndSetSegments(list: List<SubtitleSegment>) {
        prefs.saveSegments(list)
        _uiState.update { it.copy(segments = list) }
    }

    // ---- OCR Mask Editing ----

    fun selectMask(maskId: String?) {
        _uiState.update { it.copy(selectedMaskId = maskId) }
    }

    fun addManualMask() {
        val state = _uiState.value
        val start = state.currentPositionMs.coerceAtLeast(0L)
        val end = if (state.mediaSource.durationMs > 0L) {
            (start + 8000L).coerceAtMost(state.mediaSource.durationMs).coerceAtLeast(start + 1000L)
        } else start + 10_000L
        val mask = OcrOverlayMask(
            x = 0.18f,
            y = 0.18f,
            width = 0.64f,
            height = 0.13f,
            detectedText = "دەقی دەستی",
            translatedTextKu = "وەرگێڕانی کوردی",
            maskStyle = MaskStyle.BLUR,
            startMs = start,
            endMs = end
        )
        val updated = state.masks + mask
        prefs.saveMasks(updated)
        _uiState.update { it.copy(masks = updated, selectedMaskId = mask.id) }
    }

    fun updateMask(id: String, transform: (OcrOverlayMask) -> OcrOverlayMask) {
        val updated = _uiState.value.masks.map { if (it.id == id) transform(it) else it }
        prefs.saveMasks(updated)
        _uiState.update { it.copy(masks = updated) }
    }

    fun deleteMask(id: String) {
        val updated = _uiState.value.masks.filterNot { it.id == id }
        prefs.saveMasks(updated)
        _uiState.update {
            it.copy(masks = updated, selectedMaskId = if (it.selectedMaskId == id) null else it.selectedMaskId)
        }
    }

    fun clearProject() {
        prefs.clearProjectData()
        _uiState.update {
            it.copy(
                mediaSource = MediaSource(),
                youTubeThumbnail = null,
                waveformPeaks = emptyList(),
                segments = emptyList(),
                masks = emptyList(),
                selectedMaskId = null,
                currentPositionMs = 0L,
                isPlaying = false,
                toastMessageKu = "پرۆژەکە پاککرایەوە"
            )
        }
    }

    // ---- Exports ----

    fun buildSrtPreview(): String = SubtitleExporter.buildSrt(_uiState.value.segments)
    fun buildVttPreview(): String = SubtitleExporter.buildVtt(_uiState.value.segments)

    fun exportSrt(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(exportState = ExportTaskState.Running("هەناردنی SRT...", 0.5f)) }
            val text = SubtitleExporter.buildSrt(_uiState.value.segments)
            SubtitleExporter.writeUtf8ToUri(context, uri, text)
                .onSuccess {
                    _uiState.update {
                        it.copy(exportState = ExportTaskState.Success("فایلی .SRT بە UTF-8 پاشەکەوتکرا", uri))
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(exportState = ExportTaskState.Error(err.localizedMessage ?: "هەڵە لە پاشەکەوتکردن"))
                    }
                }
        }
    }

    fun exportVtt(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(exportState = ExportTaskState.Running("هەناردنی VTT...", 0.5f)) }
            val text = SubtitleExporter.buildVtt(_uiState.value.segments)
            SubtitleExporter.writeUtf8ToUri(context, uri, text)
                .onSuccess {
                    _uiState.update {
                        it.copy(exportState = ExportTaskState.Success("فایلی .VTT بە UTF-8 پاشەکەوتکرا", uri))
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(exportState = ExportTaskState.Error(err.localizedMessage ?: "هەڵە لە پاشەکەوتکردن"))
                    }
                }
        }
    }

    fun exportBurnInVideo(uri: Uri) {
        val state = _uiState.value
        if (state.segments.isEmpty() && state.masks.isEmpty() && state.mediaSource.kind == MediaKind.NONE) {
            _uiState.update { it.copy(toastMessageKu = "سەرەتا ڤیدیۆ/دەنگ یان ژێرنووس زیاد بکە") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(exportState = ExportTaskState.Running("دروستکردنی ڤیدیۆی MP4 بە ژێرنووس...", 0.05f)) }
            val typeface = fontRepo.resolveAndroidTypeface(state.style.fontId)
            VideoBurnInExporter.exportMp4(
                context = context,
                outputUri = uri,
                source = state.mediaSource,
                segments = state.segments,
                masks = state.masks,
                style = state.style,
                typeface = typeface,
                waveformPeaks = state.waveformPeaks,
                onProgress = { progress ->
                    _uiState.update {
                        it.copy(
                            exportState = ExportTaskState.Running(
                                "ڕێندەرکردنی ڤیدیۆ... ${(progress * 100).toInt()}%",
                                progress
                            )
                        )
                    }
                }
            ).onSuccess {
                _uiState.update {
                    it.copy(exportState = ExportTaskState.Success("ڤیدیۆی MP4 بە سەرکەوتوویی هەناردەکرا", uri))
                }
            }.onFailure { err ->
                Log.e(TAG, "MP4 export failed", err)
                _uiState.update {
                    it.copy(exportState = ExportTaskState.Error(err.localizedMessage ?: "هەڵە لە هەناردنی ڤیدیۆ"))
                }
            }
        }
    }
}

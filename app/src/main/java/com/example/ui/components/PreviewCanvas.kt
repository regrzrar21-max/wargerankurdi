package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.model.FitMode
import com.example.model.KaraokeAnimation
import com.example.model.MaskStyle
import com.example.model.MediaKind
import com.example.model.OcrOverlayMask
import com.example.model.SubtitleSegment
import com.example.model.SubtitleStyle
import com.example.model.formatDisplayTime
import com.example.ui.StudioUiState
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioCyanBright
import com.example.ui.theme.StudioEmeraldBright
import com.example.ui.theme.StudioIndigoBright
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioRose
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioPreviewSection(
    state: StudioUiState,
    subtitleFontFamily: FontFamily,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onPositionUpdate: (Long, Long) -> Unit,
    onPlayingChanged: (Boolean) -> Unit,
    onSeekConsumed: () -> Unit,
    onSelectMask: (String?) -> Unit,
    onMoveMask: (String, Float, Float) -> Unit,
    onResizeMask: (String, Float, Float) -> Unit,
    onToggleYouTubeEmbed: () -> Unit,
    onPickVideo: () -> Unit,
    onPickAudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeSegment = remember(state.segments, state.currentPositionMs) {
        state.segments.firstOrNull { state.currentPositionMs in it.startMs..it.endMs }
            ?: state.segments.firstOrNull()?.takeIf { state.mediaSource.kind == MediaKind.NONE }
    }
    val activeMasks = remember(state.masks, state.currentPositionMs) {
        state.masks.filter { state.currentPositionMs in it.startMs..it.endMs }
    }
    val effectiveDuration = remember(state.mediaSource.durationMs, state.segments) {
        state.mediaSource.durationMs.takeIf { it > 0L }
            ?: state.segments.maxOfOrNull { it.endMs }
            ?: 30_000L
    }
    val targetRatio = (state.style.aspectRatio.ratio ?: state.mediaSource.naturalAspectRatio)
        .coerceIn(0.56f, 2.0f)

    // Virtual timer playback for audio-free/YouTube/demo timeline preview
    LaunchedEffect(state.isPlaying, state.mediaSource.kind, effectiveDuration) {
        if (state.isPlaying && (state.mediaSource.kind == MediaKind.NONE || state.mediaSource.kind == MediaKind.YOUTUBE)) {
            while (true) {
                delay(40L)
                val next = state.currentPositionMs + 40L
                if (next >= effectiveDuration) {
                    onPositionUpdate(0L, effectiveDuration)
                    onPlayingChanged(false)
                    break
                } else {
                    onPositionUpdate(next, effectiveDuration)
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(StudioObsidian)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Aspect-Ratio Smart Canvas Stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .height(236.dp),
            contentAlignment = Alignment.Center
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(targetRatio, matchHeightConstraintsFirst = true)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF04070D))
                    .border(1.dp, StudioBorder, RoundedCornerShape(18.dp))
                    .clickable { onSelectMask(null) }
            ) {
                val frameW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val frameH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

                when (state.mediaSource.kind) {
                    MediaKind.NONE -> {
                        EmptyStudioBackdrop(onPickVideo = onPickVideo, onPickAudio = onPickAudio)
                    }

                    MediaKind.VIDEO -> {
                        val videoUri = state.mediaSource.uri
                        if (videoUri != null) {
                            LocalMediaVideoPlayer(
                                uri = videoUri,
                                isPlaying = state.isPlaying,
                                seekRequestMs = state.seekRequestMs,
                                fitMode = state.style.fitMode,
                                naturalRatio = state.mediaSource.naturalAspectRatio,
                                onPositionUpdate = onPositionUpdate,
                                onPlayingChanged = onPlayingChanged,
                                onSeekConsumed = onSeekConsumed,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    MediaKind.AUDIO -> {
                        val audioUri = state.mediaSource.uri
                        if (audioUri != null) {
                            LocalAudioPlayerController(
                                uri = audioUri,
                                isPlaying = state.isPlaying,
                                seekRequestMs = state.seekRequestMs,
                                onPositionUpdate = onPositionUpdate,
                                onPlayingChanged = onPlayingChanged,
                                onSeekConsumed = onSeekConsumed
                            )
                        }
                        AudioWaveformCanvas(
                            title = state.mediaSource.displayName,
                            peaks = state.waveformPeaks,
                            currentMs = state.currentPositionMs,
                            durationMs = effectiveDuration,
                            isPlaying = state.isPlaying,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    MediaKind.YOUTUBE -> {
                        val yt = state.mediaSource.youTube
                        if (state.showYouTubeWebEmbed && yt != null) {
                            YouTubeEmbedView(videoId = yt.videoId, modifier = Modifier.fillMaxSize())
                        } else {
                            Box(modifier = Modifier.fillMaxSize()) {
                                if (state.youTubeThumbnail != null) {
                                    Image(
                                        bitmap = state.youTubeThumbnail.asImageBitmap(),
                                        contentDescription = yt?.title ?: "وێنەی یوتیوب",
                                        contentScale = if (state.style.fitMode == FitMode.FILL) ContentScale.Crop else ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_studio_canvas_1797631625690),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.28f))
                                )
                                if (yt != null) {
                                    Surface(
                                        onClick = onToggleYouTubeEmbed,
                                        shape = RoundedCornerShape(12.dp),
                                        color = StudioObsidian.copy(alpha = 0.85f),
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(8.dp)
                                            .testTag("youtube_embed_toggle")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.SmartDisplay,
                                                contentDescription = null,
                                                tint = StudioRose,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "پلەیەری یوتیوب",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = StudioTextPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Active OCR Replacement Overlays (Draggable & Resizable)
                activeMasks.forEach { mask ->
                    DraggableOcrMaskOverlay(
                        mask = mask,
                        isSelected = mask.id == state.selectedMaskId,
                        frameWidthPx = frameW,
                        frameHeightPx = frameH,
                        fontFamily = subtitleFontFamily,
                        onSelect = { onSelectMask(mask.id) },
                        onMove = { dx, dy -> onMoveMask(mask.id, dx / frameW, dy / frameH) },
                        onResize = { dw, dh -> onResizeMask(mask.id, dw / frameW, dh / frameH) }
                    )
                }

                // Live Karaoke Word-by-Word Kurdish Subtitle Overlay
                if (activeSegment != null) {
                    val yOffsetFraction = state.style.verticalPosition.coerceIn(0.12f, 0.92f)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        val density = LocalDensity.current
                        val topPaddingDp = with(density) { (frameH * yOffsetFraction).toDp() }
                        KaraokeSubtitleOverlay(
                            segment = activeSegment,
                            currentMs = state.currentPositionMs,
                            style = state.style,
                            fontFamily = subtitleFontFamily,
                            modifier = Modifier
                                .offset { IntOffset(0, (topPaddingDp.toPx() - 28.dp.toPx()).roundToInt().coerceAtLeast(8)) }
                        )
                    }
                }

                // Compact Aspect Ratio Badge
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = StudioObsidian.copy(alpha = 0.72f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = if (state.style.aspectRatio.ratio == null) {
                                "AUTO"
                            } else state.style.aspectRatio.shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioCyanBright,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Compact Broadcast Transport Bar
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = StudioCard.copy(alpha = 0.92f),
            border = androidx.compose.foundation.BorderStroke(1.dp, StudioBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { onSeek((state.currentPositionMs - 5000L).coerceAtLeast(0L)) },
                    modifier = Modifier.testTag("seek_back_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Replay5,
                        contentDescription = "پێنج چرکە بۆ دواوە",
                        tint = StudioTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Surface(
                    onClick = onTogglePlay,
                    shape = CircleShape,
                    color = StudioCyan,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("play_pause_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlaying) "ڕاگرتن" else "لێدان",
                            tint = StudioObsidian,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                IconButton(
                    onClick = { onSeek((state.currentPositionMs + 5000L).coerceAtMost(effectiveDuration)) },
                    modifier = Modifier.testTag("seek_forward_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Forward5,
                        contentDescription = "پێنج چرکە بۆ پێشەوە",
                        tint = StudioTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = formatDisplayTime(state.currentPositionMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioCyanBright,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    Slider(
                        value = state.currentPositionMs.toFloat().coerceIn(0f, effectiveDuration.toFloat().coerceAtLeast(1f)),
                        onValueChange = { onSeek(it.toLong()) },
                        valueRange = 0f..effectiveDuration.toFloat().coerceAtLeast(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = StudioCyanBright,
                            activeTrackColor = StudioCyan,
                            inactiveTrackColor = StudioBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("timeline_scrubber")
                    )
                    Text(
                        text = formatDisplayTime(effectiveDuration),
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioTextSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyStudioBackdrop(
    onPickVideo: () -> Unit,
    onPickAudio: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.img_studio_canvas_1797631625690),
            contentDescription = "ستۆدیۆی ژێرنووسی کوردی",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            StudioObsidian.copy(alpha = 0.35f),
                            StudioObsidian.copy(alpha = 0.85f)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "ڤیدیۆ یان دەنگ هەڵبژێرە",
                style = MaterialTheme.typography.titleMedium,
                color = StudioTextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "ژێرنووسی زیرەکی کوردی سۆرانی بە کاراوکی و OCR",
                style = MaterialTheme.typography.bodySmall,
                color = StudioTextSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    onClick = onPickVideo,
                    shape = RoundedCornerShape(12.dp),
                    color = StudioCyan,
                    modifier = Modifier.testTag("empty_pick_video_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.VideoLibrary, null, tint = StudioObsidian, modifier = Modifier.size(18.dp))
                        Text("ڤیدیۆ", style = MaterialTheme.typography.labelLarge, color = StudioObsidian)
                    }
                }
                Surface(
                    onClick = onPickAudio,
                    shape = RoundedCornerShape(12.dp),
                    color = StudioCard.copy(alpha = 0.92f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, StudioEmeraldBright.copy(alpha = 0.5f)),
                    modifier = Modifier.testTag("empty_pick_audio_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Audiotrack, null, tint = StudioEmeraldBright, modifier = Modifier.size(18.dp))
                        Text("دەنگ", style = MaterialTheme.typography.labelLarge, color = StudioEmeraldBright)
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioWaveformCanvas(
    title: String,
    peaks: List<Float>,
    currentMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val bars = remember(peaks) {
        if (peaks.size >= 16) peaks else List(56) { idx ->
            (0.22f + 0.58f * abs(sin(idx * 0.42))).toFloat()
        }
    }
    val progress = (currentMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)

    Box(
        modifier = modifier.background(
            Brush.linearGradient(
                listOf(Color(0xFF060A13), Color(0xFF0B1F2E), Color(0xFF0A1426))
            )
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Audiotrack, null, tint = StudioEmeraldBright, modifier = Modifier.size(16.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val count = bars.size
                val slotW = size.width / count
                val barW = slotW * 0.58f
                val centerY = size.height * 0.46f
                val maxH = size.height * 0.72f
                bars.forEachIndexed { idx, amp ->
                    val ratio = idx.toFloat() / count
                    val pulse = if (isPlaying) 0.85f + 0.25f * sin((currentMs / 150.0) + idx * 0.5).toFloat() else 1f
                    val h = (maxH * amp * pulse).coerceAtLeast(8f)
                    val x = idx * slotW + (slotW - barW) / 2f
                    val active = ratio <= progress
                    drawRoundRect(
                        brush = if (active) {
                            Brush.verticalGradient(listOf(StudioCyanBright, StudioEmeraldBright))
                        } else {
                            Brush.verticalGradient(listOf(Color(0xFF334155), Color(0xFF1E293B)))
                        },
                        topLeft = Offset(x, centerY - h / 2f),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KaraokeSubtitleOverlay(
    segment: SubtitleSegment,
    currentMs: Long,
    style: SubtitleStyle,
    fontFamily: FontFamily,
    modifier: Modifier = Modifier
) {
    val words = remember(segment.id, segment.textKu, segment.startMs, segment.endMs) {
        segment.resolvedWords()
    }
    if (words.isEmpty()) return

    val activeIdx = words.indexOfFirst { currentMs in it.startMs..it.endMs }
        .takeIf { it >= 0 }
        ?: if (currentMs >= words.last().endMs) words.lastIndex else 0

    val bgColor = Color(style.backgroundColorArgb).copy(
        alpha = if (style.backgroundEnabled) style.backgroundOpacity.coerceIn(0f, 1f) else 0f
    )
    val inactiveColor = Color(style.textColorArgb)
    val activeColor = Color(style.activeWordColorArgb)
    val strokeColor = Color(style.strokeColorArgb)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(style.boxCornerRadiusDp.dp))
                .background(bgColor)
                .padding(
                    horizontal = style.boxPaddingDp.dp,
                    vertical = (style.boxPaddingDp * 0.55f).dp
                )
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                words.forEachIndexed { index, wordTiming ->
                    val isActive = index == activeIdx
                    val targetScale = when {
                        isActive && style.animation == KaraokeAnimation.POP_SCALE -> style.popScaleFactor
                        else -> 1f
                    }
                    val scale by animateFloatAsState(
                        targetValue = targetScale,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        label = "karaoke_scale"
                    )
                    val targetOffsetY = when {
                        isActive && style.animation == KaraokeAnimation.FADE_SLIDE -> (-4).dp
                        else -> 0.dp
                    }
                    val offsetY by animateDpAsState(targetValue = targetOffsetY, label = "karaoke_slide")
                    val alpha by animateFloatAsState(
                        targetValue = if (style.animation == KaraokeAnimation.FADE_SLIDE && index > activeIdx) 0.45f else 1f,
                        label = "karaoke_alpha"
                    )

                    val shadow = when {
                        isActive && style.animation == KaraokeAnimation.GLOW_EFFECT -> Shadow(
                            color = activeColor,
                            offset = Offset.Zero,
                            blurRadius = style.glowIntensity * 1.6f
                        )
                        style.strokeEnabled -> Shadow(
                            color = strokeColor,
                            offset = Offset(1.5f, 1.5f),
                            blurRadius = style.strokeWidthPx.coerceAtLeast(1f)
                        )
                        else -> null
                    }

                    Text(
                        text = wordTiming.word,
                        style = TextStyle(
                            fontFamily = fontFamily,
                            fontSize = style.fontSizeSp.sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (isActive) activeColor else inactiveColor,
                            shadow = shadow
                        ),
                        modifier = Modifier
                            .offset(y = offsetY)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                            .alpha(alpha)
                    )
                }
            }
        }
    }
}

@Composable
private fun DraggableOcrMaskOverlay(
    mask: OcrOverlayMask,
    isSelected: Boolean,
    frameWidthPx: Float,
    frameHeightPx: Float,
    fontFamily: FontFamily,
    onSelect: () -> Unit,
    onMove: (Float, Float) -> Unit,
    onResize: (Float, Float) -> Unit
) {
    val density = LocalDensity.current
    val xDp = with(density) { (mask.x * frameWidthPx).toDp() }
    val yDp = with(density) { (mask.y * frameHeightPx).toDp() }
    val wDp = with(density) { (mask.width * frameWidthPx).toDp().coerceAtLeast(52.dp) }
    val hDp = with(density) { (mask.height * frameHeightPx).toDp().coerceAtLeast(30.dp) }

    Box(
        modifier = Modifier
            .offset(x = xDp, y = yDp)
            .size(width = wDp, height = hDp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(mask.backgroundColorArgb).copy(alpha = mask.opacity.coerceIn(0.2f, 1f)))
            .border(
                width = if (isSelected) 2.dp else if (mask.maskStyle == MaskStyle.BLUR) 1.dp else 0.dp,
                color = if (isSelected) StudioIndigoBright else Color.White.copy(alpha = 0.3f),
                shape = RoundedCornerShape(8.dp)
            )
            .clickable { onSelect() }
            .pointerInput(mask.id) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onSelect()
                    onMove(dragAmount.x, dragAmount.y)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = mask.translatedTextKu,
            style = TextStyle(
                fontFamily = fontFamily,
                fontSize = (13f * mask.fontScale).sp,
                fontWeight = FontWeight.Bold,
                color = Color(mask.textColorArgb),
                textAlign = TextAlign.Center
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )

        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(22.dp)
                    .background(StudioIndigoBright, RoundedCornerShape(topStart = 6.dp))
                    .pointerInput("resize_${mask.id}") {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            onResize(dragAmount.x, dragAmount.y)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.OpenInFull,
                    contentDescription = "گۆڕینی قەبارە",
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

@Composable
private fun LocalMediaVideoPlayer(
    uri: android.net.Uri,
    isPlaying: Boolean,
    seekRequestMs: Long?,
    fitMode: FitMode,
    naturalRatio: Float,
    onPositionUpdate: (Long, Long) -> Unit,
    onPlayingChanged: (Boolean) -> Unit,
    onSeekConsumed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val mediaPlayer = remember(uri) { MediaPlayer() }
    var prepared by remember(uri) { mutableStateOf(false) }

    DisposableEffect(uri) {
        prepared = false
        onDispose {
            runCatching {
                if (mediaPlayer.isPlaying) mediaPlayer.stop()
                mediaPlayer.release()
            }
        }
    }

    LaunchedEffect(isPlaying, prepared) {
        if (!prepared) return@LaunchedEffect
        runCatching {
            if (isPlaying && !mediaPlayer.isPlaying) mediaPlayer.start()
            else if (!isPlaying && mediaPlayer.isPlaying) mediaPlayer.pause()
        }
    }

    LaunchedEffect(seekRequestMs, prepared) {
        if (prepared && seekRequestMs != null) {
            runCatching { mediaPlayer.seekTo(seekRequestMs.toInt()) }
            onSeekConsumed()
        }
    }

    LaunchedEffect(prepared, isPlaying) {
        if (!prepared) return@LaunchedEffect
        while (isPlaying) {
            val pos = runCatching { mediaPlayer.currentPosition.toLong() }.getOrDefault(0L)
            val dur = runCatching { mediaPlayer.duration.toLong() }.getOrDefault(0L)
            onPositionUpdate(pos, dur)
            delay(40L)
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                            runCatching {
                                mediaPlayer.reset()
                                mediaPlayer.setDataSource(ctx, uri)
                                mediaPlayer.setSurface(Surface(st))
                                mediaPlayer.setOnPreparedListener { mp ->
                                    prepared = true
                                    onPositionUpdate(0L, mp.duration.toLong())
                                    if (isPlaying) mp.start()
                                }
                                mediaPlayer.setOnCompletionListener {
                                    onPlayingChanged(false)
                                }
                                mediaPlayer.prepareAsync()
                            }
                        }

                        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean = true
                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                    }
                }
            },
            modifier = if (fitMode == FitMode.FILL) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(naturalRatio.coerceIn(0.45f, 2.2f))
            }
        )
    }
}

@Composable
private fun LocalAudioPlayerController(
    uri: android.net.Uri,
    isPlaying: Boolean,
    seekRequestMs: Long?,
    onPositionUpdate: (Long, Long) -> Unit,
    onPlayingChanged: (Boolean) -> Unit,
    onSeekConsumed: () -> Unit
) {
    val context = LocalContext.current
    val mediaPlayer = remember(uri) { MediaPlayer() }
    var prepared by remember(uri) { mutableStateOf(false) }

    DisposableEffect(uri) {
        prepared = false
        runCatching {
            mediaPlayer.setDataSource(context, uri)
            mediaPlayer.setOnPreparedListener { mp ->
                prepared = true
                onPositionUpdate(0L, mp.duration.toLong())
                if (isPlaying) mp.start()
            }
            mediaPlayer.setOnCompletionListener { onPlayingChanged(false) }
            mediaPlayer.prepareAsync()
        }
        onDispose {
            runCatching {
                if (mediaPlayer.isPlaying) mediaPlayer.stop()
                mediaPlayer.release()
            }
        }
    }

    LaunchedEffect(isPlaying, prepared) {
        if (!prepared) return@LaunchedEffect
        runCatching {
            if (isPlaying && !mediaPlayer.isPlaying) mediaPlayer.start()
            else if (!isPlaying && mediaPlayer.isPlaying) mediaPlayer.pause()
        }
    }

    LaunchedEffect(seekRequestMs, prepared) {
        if (prepared && seekRequestMs != null) {
            runCatching { mediaPlayer.seekTo(seekRequestMs.toInt()) }
            onSeekConsumed()
        }
    }

    LaunchedEffect(prepared, isPlaying) {
        if (!prepared) return@LaunchedEffect
        while (isPlaying) {
            val pos = runCatching { mediaPlayer.currentPosition.toLong() }.getOrDefault(0L)
            val dur = runCatching { mediaPlayer.duration.toLong() }.getOrDefault(0L)
            onPositionUpdate(pos, dur)
            delay(40L)
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun YouTubeEmbedView(
    videoId: String,
    modifier: Modifier = Modifier
) {
    val html = remember(videoId) {
        """
        <html><body style="margin:0;background:#000;">
        <iframe width="100%" height="100%" src="https://www.youtube.com/embed/$videoId?playsinline=1&rel=0"
        frameborder="0" allow="autoplay; encrypted-media" allowfullscreen></iframe>
        </body></html>
        """.trimIndent()
    }
    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                webViewClient = WebViewClient()
                webChromeClient = WebChromeClient()
                loadDataWithBaseURL("https://www.youtube.com", html, "text/html", "UTF-8", null)
            }
        },
        modifier = modifier
    )
}

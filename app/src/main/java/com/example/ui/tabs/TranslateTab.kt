package com.example.ui.tabs

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.model.AiTaskState
import com.example.model.MediaKind
import com.example.model.SubtitleSegment
import com.example.model.formatDisplayTimeWithMillis
import com.example.ui.StudioUiState
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioCardElevated
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioCyanBright
import com.example.ui.theme.StudioCyanContainer
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioEmeraldBright
import com.example.ui.theme.StudioIndigoBright
import com.example.ui.theme.StudioIndigoContainer
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioRose
import com.example.ui.theme.StudioTextMuted
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@Composable
fun TranslateTab(
    state: StudioUiState,
    onPickVideo: () -> Unit,
    onPickAudio: () -> Unit,
    onImportYouTube: (String) -> Unit,
    onTranscribeMedia: () -> Unit,
    onTranslateText: (String) -> Unit,
    onSeekTo: (Long) -> Unit,
    onAddSegment: () -> Unit,
    onUpdateSegment: (id: String, newText: String?, startMs: Long?, endMs: Long?) -> Unit,
    onSplitSegment: (String) -> Unit,
    onMergeWithNext: (String) -> Unit,
    onDeleteSegment: (String) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    var youtubeInput by remember { mutableStateOf(state.mediaSource.youTube?.url.orEmpty()) }
    var transcriptInput by remember { mutableStateOf("") }
    var showYouTubeDrawer by remember { mutableStateOf(false) }
    var showTranscriptDrawer by remember { mutableStateOf(false) }
    val isAiBusy = state.aiState is AiTaskState.Running

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Multi-Source Media Input Pills
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = StudioCard,
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "سەرچاوەی میدیا (ڤیدیۆ، دەنگ، یوتیوب)",
                        style = MaterialTheme.typography.titleSmall,
                        color = StudioTextPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MediaSourceChip(
                            label = "ڤیدیۆ",
                            icon = Icons.Rounded.VideoLibrary,
                            tint = StudioCyanBright,
                            active = state.mediaSource.kind == MediaKind.VIDEO,
                            onClick = onPickVideo,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("source_video_button")
                        )
                        MediaSourceChip(
                            label = "دەنگ (MP3)",
                            icon = Icons.Rounded.Audiotrack,
                            tint = StudioEmeraldBright,
                            active = state.mediaSource.kind == MediaKind.AUDIO,
                            onClick = onPickAudio,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("source_audio_button")
                        )
                        MediaSourceChip(
                            label = "یوتیوب",
                            icon = Icons.Rounded.Link,
                            tint = StudioRose,
                            active = showYouTubeDrawer || state.mediaSource.kind == MediaKind.YOUTUBE,
                            onClick = { showYouTubeDrawer = !showYouTubeDrawer },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("source_youtube_button")
                        )
                    }

                    if (state.mediaSource.kind != MediaKind.NONE) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(StudioCardElevated)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = when (state.mediaSource.kind) {
                                    MediaKind.AUDIO -> Icons.Rounded.Audiotrack
                                    MediaKind.YOUTUBE -> Icons.Rounded.PlayCircleOutline
                                    else -> Icons.Rounded.VideoLibrary
                                },
                                contentDescription = null,
                                tint = StudioCyanBright,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = state.mediaSource.displayName,
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (showYouTubeDrawer) {
                        Spacer(modifier = Modifier.height(10.dp))
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            OutlinedTextField(
                                value = youtubeInput,
                                onValueChange = { youtubeInput = it },
                                placeholder = { Text("https://youtube.com/watch?v=...") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("youtube_url_input"),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = StudioCyan,
                                    unfocusedBorderColor = StudioBorder,
                                    focusedTextColor = StudioTextPrimary,
                                    unfocusedTextColor = StudioTextPrimary
                                ),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onImportYouTube(youtubeInput) },
                                enabled = !isAiBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = StudioRose),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("youtube_import_submit")
                            ) {
                                Text("هێنانی ڤیدیۆ", color = StudioTextPrimary)
                            }
                            if (state.mediaSource.youTube != null) {
                                OutlinedButton(
                                    onClick = {
                                        val cmd = "yt-dlp -f bestaudio -x --audio-format mp3 \"${state.mediaSource.youTube.url}\""
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("yt-dlp", cmd))
                                        onNotify("فەرمانی yt-dlp کۆپی کرا")
                                    },
                                    border = BorderStroke(1.dp, StudioBorder),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("yt-dlp", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onTranscribeMedia,
                            enabled = !isAiBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StudioCyan,
                                contentColor = StudioObsidian
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("ai_transcribe_button")
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "وەرگێڕانی خۆکار (AI)",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        OutlinedButton(
                            onClick = { showTranscriptDrawer = !showTranscriptDrawer },
                            border = BorderStroke(1.dp, StudioIndigoBright.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("toggle_transcript_input_button")
                        ) {
                            Icon(Icons.Rounded.Translate, null, tint = StudioIndigoBright, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("دەق", color = StudioIndigoBright)
                        }
                    }

                    if (showTranscriptDrawer) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = transcriptInput,
                            onValueChange = { transcriptInput = it },
                            placeholder = {
                                Text("دەق، سکرێپت، یان ژێرنووسی بیانی لێرە دابنێ بۆ وەرگێڕان و دابەشکردنی کات...")
                            },
                            minLines = 3,
                            maxLines = 5,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("transcript_text_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = StudioIndigoBright,
                                unfocusedBorderColor = StudioBorder,
                                focusedTextColor = StudioTextPrimary,
                                unfocusedTextColor = StudioTextPrimary
                            ),
                            shape = RoundedCornerShape(12.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = { onTranslateText(transcriptInput) },
                            enabled = !isAiBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = StudioIndigoContainer),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("translate_text_submit_button")
                        ) {
                            Icon(Icons.Rounded.Translate, null, tint = StudioIndigoBright, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("وەرگێڕان بۆ کوردی سۆرانی", color = StudioIndigoBright)
                        }
                    }
                }
            }
        }

        // 2. Timeline Header + Add Button
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Subtitles, null, tint = StudioEmeraldBright, modifier = Modifier.size(20.dp))
                    Text(
                        text = "لیستی ژێرنووسەکان (${state.segments.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = StudioTextPrimary
                    )
                }
                Surface(
                    onClick = onAddSegment,
                    shape = RoundedCornerShape(10.dp),
                    color = StudioCyanContainer,
                    border = BorderStroke(1.dp, StudioCyan.copy(alpha = 0.5f)),
                    modifier = Modifier.testTag("add_segment_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = StudioCyanBright, modifier = Modifier.size(16.dp))
                        Text("دێڕی نوێ", style = MaterialTheme.typography.labelMedium, color = StudioCyanBright)
                    }
                }
            }
        }

        // 3. Subtitle Segments List or Empty State
        if (state.segments.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = StudioCard.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Subtitles,
                            contentDescription = null,
                            tint = StudioTextMuted,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "هێشتا هیچ ژێرنووسێک زیاد نەکراوە",
                            style = MaterialTheme.typography.titleSmall,
                            color = StudioTextPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "ڤیدیۆ یان دەنگێک هەڵبژێرە و دوگمەی (وەرگێڕانی خۆکار) دابگرە یان دێڕێکی نوێ بە دەست زیاد بکە.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioTextSecondary
                        )
                    }
                }
            }
        } else {
            itemsIndexed(state.segments, key = { _, seg -> seg.id }) { idx, seg ->
                val isActive = state.currentPositionMs in seg.startMs..seg.endMs
                SegmentEditorCard(
                    index = idx,
                    segment = seg,
                    isActive = isActive,
                    canMerge = idx < state.segments.lastIndex,
                    onJump = { onSeekTo(seg.startMs) },
                    onTextChanged = { onUpdateSegment(seg.id, it, null, null) },
                    onShiftStart = { delta -> onUpdateSegment(seg.id, null, seg.startMs + delta, null) },
                    onShiftEnd = { delta -> onUpdateSegment(seg.id, null, null, seg.endMs + delta) },
                    onSplit = { onSplitSegment(seg.id) },
                    onMerge = { onMergeWithNext(seg.id) },
                    onDelete = { onDeleteSegment(seg.id) }
                )
            }
        }
    }
}

@Composable
private fun MediaSourceChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: androidx.compose.ui.graphics.Color,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (active) tint.copy(alpha = 0.16f) else StudioCardElevated,
        border = BorderStroke(
            width = if (active) 1.5.dp else 1.dp,
            color = if (active) tint.copy(alpha = 0.7f) else StudioBorder
        ),
        modifier = modifier.height(52.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) StudioTextPrimary else StudioTextSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SegmentEditorCard(
    index: Int,
    segment: SubtitleSegment,
    isActive: Boolean,
    canMerge: Boolean,
    onJump: () -> Unit,
    onTextChanged: (String) -> Unit,
    onShiftStart: (Long) -> Unit,
    onShiftEnd: (Long) -> Unit,
    onSplit: () -> Unit,
    onMerge: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isActive) StudioCyanContainer.copy(alpha = 0.45f) else StudioCard,
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) StudioCyan else StudioBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onJump() }
            .testTag("segment_card_$index")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isActive) StudioCyan else StudioCardElevated)
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "#${index + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isActive) StudioObsidian else StudioTextSecondary
                        )
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = "${formatDisplayTimeWithMillis(segment.startMs)} → ${formatDisplayTimeWithMillis(segment.endMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isActive) StudioCyanBright else StudioEmeraldBright
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onSplit) {
                        Icon(
                            Icons.Rounded.CallSplit,
                            contentDescription = "دابەشکردنی دێڕ",
                            tint = StudioIndigoBright,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (canMerge) {
                        IconButton(onClick = onMerge) {
                            Icon(
                                Icons.Rounded.Merge,
                                contentDescription = "یەکخستن لەگەڵ دێڕی داهاتوو",
                                tint = StudioEmeraldBright,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "سڕینەوەی دێڕ",
                            tint = StudioRose,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (segment.originalText.isNotBlank()) {
                Text(
                    text = segment.originalText,
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioTextMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
            }

            OutlinedTextField(
                value = segment.textKu,
                onValueChange = onTextChanged,
                modifier = Modifier.fillMaxWidth(),
                singleLine = false,
                maxLines = 3,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = StudioCyan,
                    unfocusedBorderColor = StudioBorder,
                    focusedTextColor = StudioTextPrimary,
                    unfocusedTextColor = StudioTextPrimary
                ),
                shape = RoundedCornerShape(10.dp),
                textStyle = MaterialTheme.typography.bodyMedium
            )

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TimingNudgeRow("دەستپێک", onMinus = { onShiftStart(-500L) }, onPlus = { onShiftStart(500L) })
                TimingNudgeRow("کۆتایی", onMinus = { onShiftEnd(-500L) }, onPlus = { onShiftEnd(500L) })
            }
        }
    }
}

@Composable
private fun TimingNudgeRow(
    label: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
        Surface(
            onClick = onMinus,
            shape = RoundedCornerShape(8.dp),
            color = StudioCardElevated,
            modifier = Modifier.height(48.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                Text(
                    "-0.5s",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTextPrimary
                )
            }
        }
        Surface(
            onClick = onPlus,
            shape = RoundedCornerShape(8.dp),
            color = StudioCardElevated,
            modifier = Modifier.height(48.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                Text(
                    "+0.5s",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioCyanBright
                )
            }
        }
    }
}

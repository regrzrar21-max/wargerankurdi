package com.example.ui.tabs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.model.ExportTaskState
import com.example.ui.StudioUiState
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioCardElevated
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioCyanBright
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioEmeraldBright
import com.example.ui.theme.StudioIndigoBright
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioRose
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@Composable
fun ExportTab(
    state: StudioUiState,
    srtPreview: String,
    onExportSrt: () -> Unit,
    onExportVtt: () -> Unit,
    onExportMp4: () -> Unit,
    onShareUri: (android.net.Uri) -> Unit
) {
    val exportBusy = state.exportState is ExportTaskState.Running

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Export Status Banner if active
        val exportState = state.exportState
        if (exportState !is ExportTaskState.Idle) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = StudioCardElevated,
                    border = BorderStroke(
                        1.dp,
                        when (exportState) {
                            is ExportTaskState.Success -> StudioEmerald
                            is ExportTaskState.Error -> StudioRose
                            else -> StudioCyan
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        when (exportState) {
                            is ExportTaskState.Running -> {
                                Text(exportState.labelKu, style = MaterialTheme.typography.titleSmall, color = StudioCyanBright)
                                Spacer(Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { exportState.progress.coerceIn(0f, 1f) },
                                    color = StudioCyanBright,
                                    trackColor = StudioBorder,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                )
                            }
                            is ExportTaskState.Success -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        exportState.messageKu,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = StudioEmeraldBright,
                                        modifier = Modifier.weight(1f)
                                    )
                                    exportState.outputUri?.let { uri ->
                                        OutlinedButton(
                                            onClick = { onShareUri(uri) },
                                            border = BorderStroke(1.dp, StudioEmerald),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(Icons.Rounded.Share, null, tint = StudioEmeraldBright, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("هاوبەشکردن", color = StudioEmeraldBright)
                                        }
                                    }
                                }
                            }
                            is ExportTaskState.Error -> {
                                Text(exportState.messageKu, style = MaterialTheme.typography.bodyMedium, color = StudioRose)
                            }
                            else -> Unit
                        }
                    }
                }
            }
        }

        // 1. Burned-in Video Export (MP4)
        item {
            StudioSectionCard(
                title = "هەناردنی ڤیدیۆی تەواو (MP4 Burn-In)",
                icon = Icons.Rounded.MovieCreation,
                iconTint = StudioCyanBright
            ) {
                Text(
                    "ژێرنووسی کوردی، فۆنتی تایبەت، جووڵەی کاراوکی، و ماسکەکانی OCR ڕاستەوخۆ لەسەر ڤیدیۆکە (یان شەپۆلی دەنگ) دەچەسپێنێت و وەک فایلی MP4 پاشەکەوتی دەکات.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioTextSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExportInfoPill("قیاس", state.style.aspectRatio.shortLabel, Modifier.weight(1f))
                    ExportInfoPill("دێڕەکان", "${state.segments.size}", Modifier.weight(1f))
                    ExportInfoPill("ماسک", "${state.masks.size}", Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onExportMp4,
                    enabled = !exportBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioCyan,
                        contentColor = StudioObsidian
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("export_mp4_button")
                ) {
                    Icon(Icons.Rounded.MovieCreation, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("دروستکردن و داگرتنی ڤیدیۆ (.MP4)", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // 2. SRT & VTT Subtitle File Export
        item {
            StudioSectionCard(
                title = "فایلی ژێرنووس (UTF-8 .SRT / .VTT)",
                icon = Icons.Rounded.Subtitles,
                iconTint = StudioEmeraldBright
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onExportSrt,
                        enabled = state.segments.isNotEmpty() && !exportBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StudioEmerald,
                            contentColor = StudioObsidian
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_srt_button")
                    ) {
                        Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(".SRT", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onExportVtt,
                        enabled = state.segments.isNotEmpty() && !exportBusy,
                        border = BorderStroke(1.dp, StudioIndigoBright.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_vtt_button")
                    ) {
                        Icon(Icons.Rounded.Description, null, tint = StudioIndigoBright, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(".VTT", color = StudioIndigoBright, style = MaterialTheme.typography.labelLarge)
                    }
                }
                if (state.segments.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("پێشبینینی SRT:", style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
                    Spacer(modifier = Modifier.height(4.dp))
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = StudioObsidian,
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = srtPreview.take(420),
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioTextSecondary,
                                maxLines = 8,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportInfoPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(StudioCardElevated)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
        Text(value, style = MaterialTheme.typography.labelLarge, color = StudioTextPrimary)
    }
}

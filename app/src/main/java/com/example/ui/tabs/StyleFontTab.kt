package com.example.ui.tabs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.model.AspectRatioPreset
import com.example.model.FitMode
import com.example.model.SubtitleStyle
import com.example.ui.StudioUiState
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioCardElevated
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioCyanBright
import com.example.ui.theme.StudioCyanContainer
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioRose
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import com.example.ui.theme.SubtitleColorSwatches

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StyleFontTab(
    state: StudioUiState,
    resolveFontFamily: (String) -> FontFamily,
    onUpdateStyle: ((SubtitleStyle) -> SubtitleStyle) -> Unit,
    onUploadCustomFont: () -> Unit,
    onDeleteCustomFont: (String) -> Unit
) {
    val style = state.style

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Dynamic Aspect Ratio & Fit Mode
        item {
            StudioSectionCard(
                title = "چوارچێوەی زیرەک و قیاسی دڵخواز",
                icon = Icons.Rounded.AspectRatio,
                iconTint = StudioCyanBright
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AspectRatioPreset.entries.forEach { preset ->
                        val selected = style.aspectRatio == preset
                        Surface(
                            onClick = { onUpdateStyle { it.copy(aspectRatio = preset) } },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) StudioCyanContainer else StudioCardElevated,
                            border = BorderStroke(1.dp, if (selected) StudioCyan else StudioBorder),
                            modifier = Modifier.testTag("aspect_${preset.id}")
                        ) {
                            Text(
                                text = preset.labelKu,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) StudioCyanBright else StudioTextSecondary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FitMode.entries.forEach { mode ->
                        val selected = style.fitMode == mode
                        Surface(
                            onClick = { onUpdateStyle { it.copy(fitMode = mode) } },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) StudioCyan else StudioCardElevated,
                            border = BorderStroke(1.dp, if (selected) StudioCyan else StudioBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("fit_mode_${mode.name.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = mode.labelKu,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) StudioObsidian else StudioTextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Custom Kurdish Font Manager
        item {
            StudioSectionCard(
                title = "فۆنتی کوردی و زیادکردنی فۆنتی تایبەت",
                icon = Icons.Rounded.FontDownload,
                iconTint = StudioEmerald
            ) {
                Button(
                    onClick = onUploadCustomFont,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioEmerald,
                        contentColor = StudioObsidian
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("upload_font_button")
                ) {
                    Icon(Icons.Rounded.UploadFile, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("زیادکردنی فۆنتی کوردی (.TTF / .OTF)", style = MaterialTheme.typography.labelLarge)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.fonts.forEach { font ->
                        val selected = style.fontId == font.id
                        Surface(
                            onClick = { onUpdateStyle { it.copy(fontId = font.id) } },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) StudioCyanContainer else StudioCardElevated,
                            border = BorderStroke(1.dp, if (selected) StudioCyan else StudioBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("font_item_${font.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = font.displayName,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) StudioCyanBright else StudioTextPrimary
                                    )
                                    Text(
                                        text = "بەخێربێیت بۆ ستۆدیۆی ژێرنووسی کوردی",
                                        fontFamily = resolveFontFamily(font.id),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StudioTextSecondary
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (selected) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = "هەڵبژێردراو",
                                            tint = StudioCyanBright,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    if (!font.isBuiltIn) {
                                        IconButton(onClick = { onDeleteCustomFont(font.id) }) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = "سڕینەوەی فۆنت",
                                                tint = StudioRose,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Size, Position, Background Box & Stroke Controls
        item {
            StudioSectionCard(
                title = "قەبارە، پاشبنەما و چوارچێوەی نووسین",
                icon = Icons.Rounded.FormatColorFill,
                iconTint = StudioCyanBright
            ) {
                LabeledSlider(
                    label = "قەبارەی فۆنت (${style.fontSizeSp.toInt()}sp)",
                    value = style.fontSizeSp,
                    range = 12f..36f,
                    onValueChange = { v -> onUpdateStyle { it.copy(fontSizeSp = v) } }
                )
                LabeledSlider(
                    label = "شوێنی ستوونی (${(style.verticalPosition * 100).toInt()}%)",
                    value = style.verticalPosition,
                    range = 0.14f..0.90f,
                    onValueChange = { v -> onUpdateStyle { it.copy(verticalPosition = v) } }
                )

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "سندووقی پاشبنەما (یان ڕوون)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudioTextPrimary
                    )
                    Switch(
                        checked = style.backgroundEnabled,
                        onCheckedChange = { checked -> onUpdateStyle { it.copy(backgroundEnabled = checked) } },
                        colors = SwitchDefaults.colors(checkedTrackColor = StudioCyan),
                        modifier = Modifier.testTag("background_enabled_switch")
                    )
                }

                if (style.backgroundEnabled) {
                    Text("ڕەنگی پاشبنەما", style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    ColorSwatchRow(
                        selectedArgb = style.backgroundColorArgb,
                        onSelect = { c -> onUpdateStyle { it.copy(backgroundColorArgb = c) } }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LabeledSlider(
                        label = "ڕوونی پاشبنەما (${(style.backgroundOpacity * 100).toInt()}%)",
                        value = style.backgroundOpacity,
                        range = 0f..1f,
                        onValueChange = { v -> onUpdateStyle { it.copy(backgroundOpacity = v) } }
                    )
                    LabeledSlider(
                        label = "بۆشایی ناوەوە (${style.boxPaddingDp.toInt()}dp)",
                        value = style.boxPaddingDp,
                        range = 4f..24f,
                        onValueChange = { v -> onUpdateStyle { it.copy(boxPaddingDp = v) } }
                    )
                    LabeledSlider(
                        label = "قۆپچەیی گۆشە (${style.boxCornerRadiusDp.toInt()}dp)",
                        value = style.boxCornerRadiusDp,
                        range = 0f..28f,
                        onValueChange = { v -> onUpdateStyle { it.copy(boxCornerRadiusDp = v) } }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "هێڵی دەوروبەر و سێبەر (Stroke)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudioTextPrimary
                    )
                    Switch(
                        checked = style.strokeEnabled,
                        onCheckedChange = { checked -> onUpdateStyle { it.copy(strokeEnabled = checked) } },
                        colors = SwitchDefaults.colors(checkedTrackColor = StudioCyan),
                        modifier = Modifier.testTag("stroke_enabled_switch")
                    )
                }
                if (style.strokeEnabled) {
                    ColorSwatchRow(
                        selectedArgb = style.strokeColorArgb,
                        onSelect = { c -> onUpdateStyle { it.copy(strokeColorArgb = c) } }
                    )
                    LabeledSlider(
                        label = "ئەستووری هێڵ (${style.strokeWidthPx.toInt()}px)",
                        value = style.strokeWidthPx,
                        range = 1f..12f,
                        onValueChange = { v -> onUpdateStyle { it.copy(strokeWidthPx = v) } }
                    )
                }
            }
        }
    }
}

@Composable
fun StudioSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = StudioCard,
        border = BorderStroke(1.dp, StudioBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, null, tint = iconTint, modifier = Modifier.size(18.dp))
                Text(title, style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
            }
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = StudioCyanBright,
                activeTrackColor = StudioCyan,
                inactiveTrackColor = StudioBorder
            )
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorSwatchRow(
    selectedArgb: Long,
    onSelect: (Long) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SubtitleColorSwatches.forEach { argb ->
            val selected = selectedArgb == argb
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(argb))
                    .border(
                        width = if (selected) 3.dp else 1.dp,
                        color = if (selected) StudioCyanBright else StudioBorder,
                        shape = CircleShape
                    )
                    .clickable { onSelect(argb) },
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = if (argb == 0xFFFFFFFFL || argb == 0xFFFACC15L) Color.Black else Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

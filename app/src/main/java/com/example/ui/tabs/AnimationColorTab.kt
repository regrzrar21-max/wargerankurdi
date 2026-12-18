package com.example.ui.tabs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.model.KaraokeAnimation
import com.example.model.SubtitleSegment
import com.example.model.SubtitleStyle
import com.example.ui.StudioUiState
import com.example.ui.components.KaraokeSubtitleOverlay
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCardElevated
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioCyanBright
import com.example.ui.theme.StudioCyanContainer
import com.example.ui.theme.StudioEmeraldBright
import com.example.ui.theme.StudioIndigoBright
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import kotlinx.coroutines.delay

@Composable
fun AnimationColorTab(
    state: StudioUiState,
    subtitleFontFamily: FontFamily,
    onUpdateStyle: ((SubtitleStyle) -> SubtitleStyle) -> Unit
) {
    val style = state.style
    val demoSegment = remember {
        SubtitleSegment(
            id = "karaoke_demo",
            startMs = 0L,
            endMs = 3600L,
            textKu = "سڵاو، ئەمە تاقیکردنەوەی جووڵەی کاراوکییە"
        )
    }
    var demoTimeMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(style.animation, style.activeWordColorArgb, style.textColorArgb) {
        while (true) {
            delay(80L)
            demoTimeMs = (demoTimeMs + 80L) % 3600L
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Live Interactive Mini Karaoke Preview
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF0A1624), Color(0xFF141A33), Color(0xFF091D1F))
                        )
                    )
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                KaraokeSubtitleOverlay(
                    segment = demoSegment,
                    currentMs = demoTimeMs,
                    style = style.copy(fontSizeSp = style.fontSizeSp.coerceIn(16f, 22f)),
                    fontFamily = subtitleFontFamily
                )
            }
        }

        // 2. Karaoke Word-by-Word Animation Presets
        item {
            StudioSectionCard(
                title = "جووڵەی قسەکردن (Karaoke Sync)",
                icon = Icons.Rounded.Animation,
                iconTint = StudioIndigoBright
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    KaraokeAnimation.entries.forEach { preset ->
                        val selected = style.animation == preset
                        Surface(
                            onClick = { onUpdateStyle { it.copy(animation = preset) } },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) StudioCyanContainer else StudioCardElevated,
                            border = BorderStroke(1.dp, if (selected) StudioCyan else StudioBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("animation_preset_${preset.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = preset.labelKu,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (selected) StudioCyanBright else StudioTextPrimary
                                    )
                                    Text(
                                        text = preset.descriptionKu,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StudioTextSecondary
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = StudioCyanBright,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (style.animation == KaraokeAnimation.POP_SCALE) {
                    Spacer(modifier = Modifier.height(10.dp))
                    LabeledSlider(
                        label = "ئاستی گەورەبوونی وشە (${String.format(java.util.Locale.US, "%.2fx", style.popScaleFactor)})",
                        value = style.popScaleFactor,
                        range = 1.05f..1.35f,
                        onValueChange = { v -> onUpdateStyle { it.copy(popScaleFactor = v) } }
                    )
                }
                if (style.animation == KaraokeAnimation.GLOW_EFFECT) {
                    Spacer(modifier = Modifier.height(10.dp))
                    LabeledSlider(
                        label = "هێزی درەوشانەوە (${style.glowIntensity.toInt()})",
                        value = style.glowIntensity,
                        range = 6f..28f,
                        onValueChange = { v -> onUpdateStyle { it.copy(glowIntensity = v) } }
                    )
                }
            }
        }

        // 3. Separate Active Word Color & Inactive Text Color
        item {
            StudioSectionCard(
                title = "ڕەنگی وشەی چالاک و وشەی ئاسایی",
                icon = Icons.Rounded.Palette,
                iconTint = StudioEmeraldBright
            ) {
                Text(
                    "ڕەنگی وشەی چالاک (کاتی قسەکردن)",
                    style = MaterialTheme.typography.labelLarge,
                    color = StudioCyanBright
                )
                Spacer(modifier = Modifier.height(8.dp))
                ColorSwatchRow(
                    selectedArgb = style.activeWordColorArgb,
                    onSelect = { c -> onUpdateStyle { it.copy(activeWordColorArgb = c) } }
                )

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    "ڕەنگی دەقی ئاسایی (وشەکانی تر)",
                    style = MaterialTheme.typography.labelLarge,
                    color = StudioTextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                ColorSwatchRow(
                    selectedArgb = style.textColorArgb,
                    onSelect = { c -> onUpdateStyle { it.copy(textColorArgb = c) } }
                )
            }
        }
    }
}

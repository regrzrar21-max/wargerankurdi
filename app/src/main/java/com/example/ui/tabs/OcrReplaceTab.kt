package com.example.ui.tabs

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddBox
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DocumentScanner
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.model.AiTaskState
import com.example.model.MaskStyle
import com.example.model.OcrOverlayMask
import com.example.model.formatDisplayTime
import com.example.ui.StudioUiState
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioCardElevated
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioCyanBright
import com.example.ui.theme.StudioIndigo
import com.example.ui.theme.StudioIndigoBright
import com.example.ui.theme.StudioIndigoContainer
import com.example.ui.theme.StudioRose
import com.example.ui.theme.StudioTextMuted
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@Composable
fun OcrReplaceTab(
    state: StudioUiState,
    onRunVisionOcr: () -> Unit,
    onAddManualMask: () -> Unit,
    onSelectMask: (String) -> Unit,
    onUpdateMask: (String, (OcrOverlayMask) -> OcrOverlayMask) -> Unit,
    onDeleteMask: (String) -> Unit,
    onJumpToTime: (Long) -> Unit
) {
    val isBusy = state.aiState is AiTaskState.Running

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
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
                        Icon(Icons.Rounded.DocumentScanner, null, tint = StudioIndigoBright, modifier = Modifier.size(20.dp))
                        Text(
                            "لابردن و وەرگێڕانی نووسینی ناو ڤیدیۆ",
                            style = MaterialTheme.typography.titleSmall,
                            color = StudioTextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "ڤیدیۆکە لە هەر چرکەیەکدا بوەستێنە؛ ژیری دەستکرد نووسینی بیانی دەدۆزێتەوە و ڕووبەرەکەی بە دەقی کوردی دادەپۆشێت. دەتوانیت لەسەر شاشەکە ڕایبکێشیت و قەبارەکەی بگۆڕیت.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioTextSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onRunVisionOcr,
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = StudioIndigo),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("run_ocr_button")
                    ) {
                        Icon(Icons.Rounded.AutoFixHigh, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "دۆزینەوە و وەرگێڕانی نووسینی ناو ڤیدیۆ (OCR & Replace)",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onAddManualMask,
                        border = BorderStroke(1.dp, StudioBorder),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("add_manual_mask_button")
                    ) {
                        Icon(Icons.Rounded.AddBox, null, tint = StudioCyanBright, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("زیادکردنی ماسکی دەستی", color = StudioCyanBright)
                    }
                }
            }
        }

        if (state.masks.isEmpty()) {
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
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Rounded.DocumentScanner, null, tint = StudioTextMuted, modifier = Modifier.size(34.dp))
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "هیچ ماسکێکی نووسین زیاد نەکراوە",
                            style = MaterialTheme.typography.titleSmall,
                            color = StudioTextPrimary
                        )
                        Text(
                            "دوگمەی OCR دابگرە یان ماسکێکی دەستی دابنێ بۆ شاردنەوەی نووسینی بیانی.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioTextSecondary
                        )
                    }
                }
            }
        } else {
            items(state.masks, key = { it.id }) { mask ->
                val selected = mask.id == state.selectedMaskId
                OcrMaskCard(
                    mask = mask,
                    isSelected = selected,
                    onSelect = {
                        onSelectMask(mask.id)
                        onJumpToTime(mask.startMs)
                    },
                    onUpdate = { transform -> onUpdateMask(mask.id, transform) },
                    onDelete = { onDeleteMask(mask.id) }
                )
            }
        }
    }
}

@Composable
private fun OcrMaskCard(
    mask: OcrOverlayMask,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onUpdate: ((OcrOverlayMask) -> OcrOverlayMask) -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) StudioIndigoContainer.copy(alpha = 0.55f) else StudioCard,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) StudioIndigoBright else StudioBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() }
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(StudioCardElevated)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            "${formatDisplayTime(mask.startMs)} – ${formatDisplayTime(mask.endMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioIndigoBright
                        )
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, "سڕینەوەی ماسک", tint = StudioRose, modifier = Modifier.size(18.dp))
                }
            }

            if (mask.detectedText.isNotBlank()) {
                Text(
                    text = "دەقی دۆزراوە: ${mask.detectedText}",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioTextMuted
                )
                Spacer(modifier = Modifier.height(6.dp))
            }

            OutlinedTextField(
                value = mask.translatedTextKu,
                onValueChange = { txt -> onUpdate { it.copy(translatedTextKu = txt) } },
                label = { Text("وەرگێڕانی کوردی") },
                singleLine = false,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = StudioIndigoBright,
                    unfocusedBorderColor = StudioBorder,
                    focusedTextColor = StudioTextPrimary,
                    unfocusedTextColor = StudioTextPrimary
                ),
                shape = RoundedCornerShape(10.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                MaskStyle.entries.forEach { ms ->
                    val active = mask.maskStyle == ms
                    Surface(
                        onClick = { onUpdate { it.copy(maskStyle = ms) } },
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) StudioIndigo else StudioCardElevated,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(ms.labelKu, style = MaterialTheme.typography.labelSmall, color = StudioTextPrimary)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            LabeledSlider(
                label = "ڕوونی داپۆشەر (${(mask.opacity * 100).toInt()}%)",
                value = mask.opacity,
                range = 0.25f..1f,
                onValueChange = { v -> onUpdate { it.copy(opacity = v) } }
            )
            LabeledSlider(
                label = "قەبارەی دەقی ماسک (${String.format(java.util.Locale.US, "%.1fx", mask.fontScale)})",
                value = mask.fontScale,
                range = 0.6f..1.6f,
                onValueChange = { v -> onUpdate { it.copy(fontScale = v) } }
            )
            Text("ڕەنگی ماسک", style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
            Spacer(modifier = Modifier.height(4.dp))
            ColorSwatchRow(
                selectedArgb = mask.backgroundColorArgb,
                onSelect = { c -> onUpdate { it.copy(backgroundColorArgb = c) } }
            )
        }
    }
}

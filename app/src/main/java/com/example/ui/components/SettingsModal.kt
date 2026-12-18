package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.GeminiModelOption
import com.example.ui.StudioUiState
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioCardElevated
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioCyanBright
import com.example.ui.theme.StudioCyanContainer
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioEmeraldBright
import com.example.ui.theme.StudioEmeraldContainer
import com.example.ui.theme.StudioRose
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioSettingsSheet(
    state: StudioUiState,
    onSelectModel: (GeminiModelOption) -> Unit,
    onClearProject: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioSurface,
        contentColor = StudioTextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = StudioCyanBright)
                Text("ڕێکخستنی ژیری دەستکرد و ستۆدیۆ", style = MaterialTheme.typography.titleMedium)
            }

            // Firebase AI Logic status card (zero API key needed)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = StudioEmeraldContainer.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, StudioEmerald.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = StudioEmeraldBright,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            "پەیوەندی پارێزراو بە Gemini AI",
                            style = MaterialTheme.typography.titleSmall,
                            color = StudioEmeraldBright
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            "ئەم ئەپە لە ڕێگەی Firebase AI Logic و App Check بە پارێزراوی کاردەکات و پێویستی بە دانانی هیچ API Key ـێک نییە.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioTextPrimary
                        )
                    }
                }
            }

            Text(
                "هەڵبژاردنی مۆدێلی زیرەک",
                style = MaterialTheme.typography.titleSmall,
                color = StudioTextPrimary
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GeminiModelOption.entries.forEach { option ->
                    val selected = state.selectedModel == option
                    Surface(
                        onClick = { onSelectModel(option) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) StudioCyanContainer else StudioCard,
                        border = BorderStroke(1.dp, if (selected) StudioCyan else StudioBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("model_option_${option.name.lowercase()}")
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
                                    option.labelKu,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) StudioCyanBright else StudioTextPrimary
                                )
                                Text(
                                    option.badgeKu,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StudioTextSecondary
                                )
                            }
                            if (selected) {
                                Icon(Icons.Rounded.CheckCircle, null, tint = StudioCyanBright)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(
                onClick = {
                    onClearProject()
                    onDismiss()
                },
                border = BorderStroke(1.dp, StudioRose.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = StudioRose),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("clear_project_button")
            ) {
                Icon(Icons.Rounded.DeleteSweep, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("پاککردنەوەی پرۆژەی ئێستا")
            }
        }
    }
}

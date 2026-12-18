package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.AiTaskState
import com.example.model.MediaKind
import com.example.model.StudioTab
import com.example.ui.components.StudioPreviewSection
import com.example.ui.components.StudioSettingsSheet
import com.example.ui.tabs.AnimationColorTab
import com.example.ui.tabs.ExportTab
import com.example.ui.tabs.OcrReplaceTab
import com.example.ui.tabs.StyleFontTab
import com.example.ui.tabs.TranslateTab
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioCyanBright
import com.example.ui.theme.StudioCyanContainer
import com.example.ui.theme.StudioEmeraldBright
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioRose
import com.example.ui.theme.StudioRoseContainer
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@Composable
fun StudioScreen(
    viewModel: StudioViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val subtitleFontFamily = remember(state.style.fontId, state.fonts) {
        viewModel.resolveFontFamily(state.style.fontId)
    }

    // Zero-permission Android Photo Picker for Videos
    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadLocalMedia(uri, MediaKind.VIDEO)
    }

    // Zero-permission SAF OpenDocument for Audio files (MP3/WAV/M4A)
    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadLocalMedia(uri, MediaKind.AUDIO)
    }

    // Zero-permission SAF OpenDocument for Custom Kurdish Font files (.TTF/.OTF)
    val fontPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.importCustomFont(uri)
    }

    // Zero-permission SAF CreateDocument exporters
    val srtExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-subrip")
    ) { uri: Uri? ->
        if (uri != null) viewModel.exportSrt(uri)
    }

    val vttExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/vtt")
    ) { uri: Uri? ->
        if (uri != null) viewModel.exportVtt(uri)
    }

    val mp4ExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("video/mp4")
    ) { uri: Uri? ->
        if (uri != null) viewModel.exportBurnInVideo(uri)
    }

    LaunchedEffect(state.toastMessageKu) {
        state.toastMessageKu?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    val pickVideo = {
        videoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
    }
    val pickAudio = {
        audioPickerLauncher.launch(arrayOf("audio/*"))
    }
    val pickFont = {
        fontPickerLauncher.launch(arrayOf("*/*"))
    }
    val shareUri: (Uri) -> Unit = { uri ->
        val mime = context.contentResolver.getType(uri) ?: "*/*"
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "هاوبەشکردنی فایل"))
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp

        Scaffold(
            containerColor = StudioObsidian,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                StudioTopBar(
                    isAiOnline = true,
                    onOpenSettings = { viewModel.setSettingsVisible(true) },
                    modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)
                )
            },
            bottomBar = {
                if (!isExpanded) {
                    NavigationBar(
                        containerColor = StudioSurface,
                        contentColor = StudioTextPrimary,
                        tonalElevation = 0.dp,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        StudioTab.entries.forEach { tab ->
                            val selected = state.activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.labelKu,
                                        modifier = Modifier.size(22.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.labelKu,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = StudioCyanBright,
                                    selectedTextColor = StudioCyanBright,
                                    indicatorColor = StudioCyanContainer,
                                    unselectedIconColor = StudioTextSecondary,
                                    unselectedTextColor = StudioTextSecondary
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                AiStatusBanner(
                    aiState = state.aiState,
                    onDismiss = { viewModel.dismissAiState() }
                )

                val tabContent: @Composable () -> Unit = {
                    when (state.activeTab) {
                        StudioTab.TRANSLATE -> TranslateTab(
                            state = state,
                            onPickVideo = pickVideo,
                            onPickAudio = pickAudio,
                            onImportYouTube = viewModel::importYouTubeUrl,
                            onTranscribeMedia = viewModel::transcribeCurrentMedia,
                            onTranslateText = viewModel::translateTextOrYouTube,
                            onSeekTo = viewModel::seekTo,
                            onAddSegment = viewModel::addSegment,
                            onUpdateSegment = viewModel::updateSegment,
                            onSplitSegment = viewModel::splitSegment,
                            onMergeWithNext = viewModel::mergeWithNext,
                            onDeleteSegment = viewModel::deleteSegment,
                            onNotify = viewModel::showToast
                        )
                        StudioTab.STYLE_FONT -> StyleFontTab(
                            state = state,
                            resolveFontFamily = viewModel::resolveFontFamily,
                            onUpdateStyle = viewModel::updateStyle,
                            onUploadCustomFont = pickFont,
                            onDeleteCustomFont = viewModel::deleteCustomFont
                        )
                        StudioTab.ANIMATION -> AnimationColorTab(
                            state = state,
                            subtitleFontFamily = subtitleFontFamily,
                            onUpdateStyle = viewModel::updateStyle
                        )
                        StudioTab.OCR_REPLACE -> OcrReplaceTab(
                            state = state,
                            onRunVisionOcr = viewModel::runVisionOcr,
                            onAddManualMask = viewModel::addManualMask,
                            onSelectMask = viewModel::selectMask,
                            onUpdateMask = viewModel::updateMask,
                            onDeleteMask = viewModel::deleteMask,
                            onJumpToTime = viewModel::seekTo
                        )
                        StudioTab.EXPORT -> ExportTab(
                            state = state,
                            srtPreview = remember(state.segments) { viewModel.buildSrtPreview() },
                            onExportSrt = { srtExportLauncher.launch("zhernus_kurdish.srt") },
                            onExportVtt = { vttExportLauncher.launch("zhernus_kurdish.vtt") },
                            onExportMp4 = { mp4ExportLauncher.launch("zhernus_video.mp4") },
                            onShareUri = shareUri
                        )
                    }
                }

                if (isExpanded) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        NavigationRail(
                            containerColor = StudioSurface,
                            contentColor = StudioTextPrimary
                        ) {
                            StudioTab.entries.forEach { tab ->
                                val selected = state.activeTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = { Icon(tabIcon(tab, selected), tab.labelKu) },
                                    label = { Text(tab.labelKu, style = MaterialTheme.typography.labelSmall) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = StudioCyanBright,
                                        selectedTextColor = StudioCyanBright,
                                        indicatorColor = StudioCyanContainer,
                                        unselectedIconColor = StudioTextSecondary,
                                        unselectedTextColor = StudioTextSecondary
                                    )
                                )
                            }
                        }
                        VerticalDivider(color = StudioBorder)
                        Box(modifier = Modifier.weight(1.1f).fillMaxHeight()) {
                            StudioPreviewSection(
                                state = state,
                                subtitleFontFamily = subtitleFontFamily,
                                onTogglePlay = viewModel::togglePlayPause,
                                onSeek = viewModel::seekTo,
                                onPositionUpdate = viewModel::onPlaybackPositionUpdate,
                                onPlayingChanged = viewModel::setPlaying,
                                onSeekConsumed = viewModel::consumeSeekRequest,
                                onSelectMask = viewModel::selectMask,
                                onMoveMask = { id, dx, dy ->
                                    viewModel.updateMask(id) { m ->
                                        m.copy(
                                            x = (m.x + dx).coerceIn(0f, (1f - m.width).coerceAtLeast(0f)),
                                            y = (m.y + dy).coerceIn(0f, (1f - m.height).coerceAtLeast(0f))
                                        )
                                    }
                                },
                                onResizeMask = { id, dw, dh ->
                                    viewModel.updateMask(id) { m ->
                                        m.copy(
                                            width = (m.width + dw).coerceIn(0.14f, 1f - m.x),
                                            height = (m.height + dh).coerceIn(0.08f, 1f - m.y)
                                        )
                                    }
                                },
                                onToggleYouTubeEmbed = viewModel::toggleYouTubeEmbed,
                                onPickVideo = pickVideo,
                                onPickAudio = pickAudio,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        VerticalDivider(color = StudioBorder)
                        Box(modifier = Modifier.weight(1f).fillMaxHeight().background(StudioObsidian)) {
                            tabContent()
                        }
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        StudioPreviewSection(
                            state = state,
                            subtitleFontFamily = subtitleFontFamily,
                            onTogglePlay = viewModel::togglePlayPause,
                            onSeek = viewModel::seekTo,
                            onPositionUpdate = viewModel::onPlaybackPositionUpdate,
                            onPlayingChanged = viewModel::setPlaying,
                            onSeekConsumed = viewModel::consumeSeekRequest,
                            onSelectMask = viewModel::selectMask,
                            onMoveMask = { id, dx, dy ->
                                viewModel.updateMask(id) { m ->
                                    m.copy(
                                        x = (m.x + dx).coerceIn(0f, (1f - m.width).coerceAtLeast(0f)),
                                        y = (m.y + dy).coerceIn(0f, (1f - m.height).coerceAtLeast(0f))
                                    )
                                }
                            },
                            onResizeMask = { id, dw, dh ->
                                viewModel.updateMask(id) { m ->
                                    m.copy(
                                        width = (m.width + dw).coerceIn(0.14f, 1f - m.x),
                                        height = (m.height + dh).coerceIn(0.08f, 1f - m.y)
                                    )
                                }
                            },
                            onToggleYouTubeEmbed = viewModel::toggleYouTubeEmbed,
                            onPickVideo = pickVideo,
                            onPickAudio = pickAudio
                        )
                        HorizontalDivider(color = StudioBorder)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .background(StudioObsidian)
                        ) {
                            tabContent()
                        }
                    }
                }
            }
        }
    }

    if (state.showSettingsModal) {
        StudioSettingsSheet(
            state = state,
            onSelectModel = viewModel::selectModel,
            onClearProject = viewModel::clearProject,
            onDismiss = { viewModel.setSettingsVisible(false) }
        )
    }
}

@Composable
private fun StudioTopBar(
    isAiOnline: Boolean,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = StudioSurface,
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(
                                Brush.linearGradient(listOf(StudioCyan, StudioEmeraldBright)),
                                RoundedCornerShape(10.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Subtitles,
                            contentDescription = "لۆگۆی ژێرنووس",
                            tint = StudioObsidian,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "ژێرنووس AI",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = StudioTextPrimary
                        )
                        Text(
                            text = "ستۆدیۆی ڤیدیۆ و دەنگ · کوردی سۆرانی",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextSecondary
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isAiOnline) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = StudioCard,
                            border = BorderStroke(1.dp, StudioEmeraldBright.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(StudioEmeraldBright, CircleShape)
                                )
                                Text(
                                    text = "AI ئامادەیە",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StudioEmeraldBright
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "ڕێکخستنەکان",
                            tint = StudioTextPrimary
                        )
                    }
                }
            }
            HorizontalDivider(color = StudioBorder)
        }
    }
}

@Composable
private fun AiStatusBanner(
    aiState: AiTaskState,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(
        visible = aiState !is AiTaskState.Idle,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        val (bg, accent, message, running) = when (aiState) {
            is AiTaskState.Running -> Quad(StudioCyanContainer, StudioCyanBright, aiState.labelKu, true)
            is AiTaskState.Success -> Quad(Color(0xFF0A3327), StudioEmeraldBright, aiState.messageKu, false)
            is AiTaskState.Error -> Quad(StudioRoseContainer, StudioRose, aiState.messageKu, false)
            AiTaskState.Idle -> Quad(StudioCard, StudioTextPrimary, "", false)
        }
        Surface(
            color = bg,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (running) {
                    CircularProgressIndicator(
                        color = accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = message,
                    style = MaterialTheme.typography.labelLarge,
                    color = accent,
                    modifier = Modifier.weight(1f)
                )
                if (!running) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "داخستن",
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

private fun tabIcon(tab: StudioTab, selected: Boolean): ImageVector = when (tab) {
    StudioTab.TRANSLATE -> if (selected) Icons.Rounded.Translate else Icons.Outlined.Translate
    StudioTab.STYLE_FONT -> if (selected) Icons.Rounded.Palette else Icons.Outlined.Palette
    StudioTab.ANIMATION -> if (selected) Icons.Rounded.Animation else Icons.Outlined.Animation
    StudioTab.OCR_REPLACE -> if (selected) Icons.Rounded.DocumentScanner else Icons.Outlined.DocumentScanner
    StudioTab.EXPORT -> if (selected) Icons.Rounded.Download else Icons.Outlined.Download
}

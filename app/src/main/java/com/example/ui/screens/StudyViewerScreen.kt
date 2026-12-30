package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.InvertColors
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.ChatMessage
import com.example.model.SavedCase
import com.example.ui.AnalysisUiState
import com.example.ui.components.SubtleDisclaimerStrip
import com.example.ui.components.buildRadiologyColorFilter
import com.example.ui.theme.LocalDiagnosticColors
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyViewerScreen(
    imagePath: String?,
    analysisState: AnalysisUiState,
    qaMessages: List<ChatMessage>,
    qaBusy: Boolean,
    qaError: String?,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onReanalyze: () -> Unit,
    onShare: (SavedCase) -> Unit,
    onDelete: (SavedCase) -> Unit,
    onAskQuestion: (String) -> Unit,
    onShowDisclaimer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeCase = (analysisState as? AnalysisUiState.Success)?.savedCase
    var selectedTab by remember { mutableIntStateOf(0) }
    var showImageControls by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    var brightness by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(1f) }
    var invertColors by remember { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    val colorFilter = remember(brightness, contrast, invertColors) {
        buildRadiologyColorFilter(brightness, contrast, invertColors)
    }

    val tabTitles = listOf(
        stringResource(R.string.tab_overview),
        stringResource(R.string.tab_findings),
        stringResource(R.string.tab_plan),
        stringResource(R.string.tab_qa)
    )

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = activeCase?.title ?: stringResource(R.string.viewer_title),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            navigationIcon = {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("viewer_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back_cd)
                    )
                }
            },
            actions = {
                if (activeCase != null) {
                    IconButton(
                        onClick = { onShare(activeCase) },
                        modifier = Modifier.testTag("viewer_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = stringResource(R.string.action_share_report)
                        )
                    }
                    IconButton(
                        onClick = onReanalyze,
                        modifier = Modifier.testTag("viewer_reanalyze_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.action_reanalyze)
                        )
                    }
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.testTag("viewer_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.action_delete_case)
                        )
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            )
        )

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Interactive PACS Scan Viewport
                item {
                    PacsViewportCard(
                        imagePath = imagePath,
                        isAnalyzing = analysisState is AnalysisUiState.Analyzing,
                        scale = scale,
                        offset = offset,
                        colorFilter = colorFilter,
                        invertColors = invertColors,
                        showControls = showImageControls,
                        onScaleChange = { newScale, newOffset ->
                            scale = newScale
                            offset = newOffset
                        },
                        onToggleControls = { showImageControls = !showImageControls },
                        onToggleInvert = { invertColors = !invertColors },
                        onReset = {
                            scale = 1f
                            offset = Offset.Zero
                            brightness = 0f
                            contrast = 1f
                            invertColors = false
                        }
                    )
                }

                item {
                    androidx.compose.animation.AnimatedVisibility(visible = showImageControls) {
                        WindowingControlsCard(
                            brightness = brightness,
                            contrast = contrast,
                            onBrightnessChange = { brightness = it },
                            onContrastChange = { contrast = it }
                        )
                    }
                }

                when (analysisState) {
                    is AnalysisUiState.Analyzing -> {
                        item {
                            AnalyzingProgressCard(
                                phaseLabel = analysisState.phaseLabel,
                                streamedChars = analysisState.streamedChars
                            )
                        }
                    }

                    is AnalysisUiState.Error -> {
                        item {
                            ErrorReportCard(
                                message = analysisState.message,
                                onRetry = onRetry
                            )
                        }
                    }

                    is AnalysisUiState.Success -> {
                        item {
                            PrimaryTabRow(
                                selectedTabIndex = selectedTab,
                                containerColor = MaterialTheme.colorScheme.background,
                                contentColor = MaterialTheme.colorScheme.primary
                            ) {
                                tabTitles.forEachIndexed { index, title ->
                                    Tab(
                                        selected = selectedTab == index,
                                        onClick = { selectedTab = index },
                                        text = {
                                            Text(
                                                text = title,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier.testTag("report_tab_$index")
                                    )
                                }
                            }
                        }

                        item {
                            when (selectedTab) {
                                0 -> ReportOverviewTab(analysisState.savedCase.report)
                                1 -> ReportFindingsTab(analysisState.savedCase.report)
                                2 -> ReportPlanTab(analysisState.savedCase.report)
                                3 -> ReportQaTab(
                                    messages = qaMessages,
                                    isBusy = qaBusy,
                                    errorText = qaError,
                                    onAskQuestion = onAskQuestion
                                )
                            }
                        }
                    }

                    AnalysisUiState.Idle -> {
                        item {
                            Text(
                                text = "Select a study to begin diagnostic review.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                item {
                    SubtleDisclaimerStrip(onTap = onShowDisclaimer)
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    if (showDeleteConfirm && activeCase != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.delete_case_confirm_title)) },
            text = { Text(stringResource(R.string.delete_case_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(activeCase)
                    }
                ) {
                    Text(
                        text = stringResource(R.string.action_delete_case),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun PacsViewportCard(
    imagePath: String?,
    isAnalyzing: Boolean,
    scale: Float,
    offset: Offset,
    colorFilter: androidx.compose.ui.graphics.ColorFilter,
    invertColors: Boolean,
    showControls: Boolean,
    onScaleChange: (Float, Offset) -> Unit,
    onToggleControls: () -> Unit,
    onToggleInvert: () -> Unit,
    onReset: () -> Unit
) {
    val diag = LocalDiagnosticColors.current
    val transition = rememberInfiniteTransition(label = "scan_line")
    val scanProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scan_y"
    )

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = diag.viewerBackground,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(290.dp)
                    .clipToBounds()
                    .background(diag.viewerBackground)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1.1f) {
                                    onScaleChange(1f, Offset.Zero)
                                } else {
                                    onScaleChange(2.4f, Offset.Zero)
                                }
                            }
                        )
                    }
                    .pointerInput(scale, offset) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (scale * zoom).coerceIn(1f, 4f)
                            val maxOffset = (nextScale - 1f) * 260f
                            val nextOffset = if (nextScale <= 1.01f) {
                                Offset.Zero
                            } else {
                                Offset(
                                    x = (offset.x + pan.x).coerceIn(-maxOffset, maxOffset),
                                    y = (offset.y + pan.y).coerceIn(-maxOffset, maxOffset)
                                )
                            }
                            onScaleChange(nextScale, nextOffset)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                if (!imagePath.isNullOrBlank()) {
                    AsyncImage(
                        model = File(imagePath),
                        contentDescription = "Interactive radiology scan viewer",
                        colorFilter = colorFilter,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offset.x,
                                translationY = offset.y
                            )
                    )
                }

                if (isAnalyzing) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0x220891B2))
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .align(Alignment.TopCenter)
                            .graphicsLayer {
                                translationY = scanProgress * 280.dp.toPx()
                            }
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color.Transparent,
                                        Color(0xFF22D3EE),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                }

                // Zoom indicator badge
                if (scale > 1.05f) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xBB090E17),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = String.format("%.1f×", scale),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF22D3EE),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Compact PACS toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0A111D))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = showControls,
                    onClick = onToggleControls,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("Window") },
                    modifier = Modifier.testTag("viewer_window_button")
                )
                FilterChip(
                    selected = invertColors,
                    onClick = onToggleInvert,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.InvertColors,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(stringResource(R.string.label_invert)) },
                    modifier = Modifier.testTag("viewer_invert_button")
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = onReset,
                    modifier = Modifier.testTag("viewer_reset_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = stringResource(R.string.label_reset),
                        tint = Color(0xFFCBD5E1)
                    )
                }
            }
        }
    }
}

@Composable
private fun WindowingControlsCard(
    brightness: Float,
    contrast: Float,
    onBrightnessChange: (Float) -> Unit,
    onContrastChange: (Float) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Contrast,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${stringResource(R.string.label_brightness)} (${(brightness * 100).toInt()}%)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Slider(
                value = brightness,
                onValueChange = onBrightnessChange,
                valueRange = -0.5f..0.5f
            )
            Text(
                text = "${stringResource(R.string.label_contrast)} (${String.format("%.2f×", contrast)})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Slider(
                value = contrast,
                onValueChange = onContrastChange,
                valueRange = 0.5f..2.2f
            )
        }
    }
}

@Composable
private fun AnalyzingProgressCard(
    phaseLabel: String,
    streamedChars: Int
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.analyzing_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = phaseLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
            )
            Text(
                text = if (streamedChars > 0) {
                    "Streaming diagnostic report · $streamedChars chars received"
                } else {
                    stringResource(R.string.analyzing_subtitle)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ErrorReportCard(
    message: String,
    onRetry: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
                Text(
                    text = "Analysis could not complete",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Button(
                onClick = onRetry,
                modifier = Modifier.testTag("viewer_retry_button")
            ) {
                Text(stringResource(R.string.retry))
            }
        }
    }
}

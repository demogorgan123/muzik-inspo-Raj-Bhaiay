package com.example.ui

import androidx.compose.ui.graphics.asImageBitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.luminance
import com.example.AppScreen
import com.example.MusicViewModel
import kotlinx.coroutines.launch

@OptIn(
    androidx.compose.ui.text.ExperimentalTextApi::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class
)
@Composable
fun LyricsScreen(
    viewModel: MusicViewModel,
    modifier: Modifier = Modifier
) {
    val theme = viewModel.currentPalette
    val currentSong = viewModel.currentSong
    val lazyListState = rememberLazyListState()

    val resolvedAccentColor = viewModel.getSongAccentColor(currentSong)

    val topBarTextColor = Color.White

    val showSyncControls = viewModel.showLyricsSyncControls

    // Keep screen awake while on lyrics page
    val context = androidx.compose.ui.platform.LocalContext.current
    DisposableEffect(Unit) {
        val window = (context as? android.app.Activity)?.window
        window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    var showLyricsMenu by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedLines by remember { mutableStateOf(setOf<Int>()) }
    var showSharePreview by remember { mutableStateOf(false) }
    var selectedLyricsTextForPreview by remember { mutableStateOf<List<String>>(emptyList()) }
    var lastTouchPosition by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }

    // Handle back button gracefully across nested lyrics states
    BackHandler {
        when {
            showSharePreview -> showSharePreview = false
            selectionMode -> {
                selectionMode = false
                selectedLines = emptySet()
            }
            else -> viewModel.currentAppScreen = AppScreen.PLAYER
        }
    }

    // Active line detection with user offset adjustment
    val activeLineIndex = remember(viewModel.playbackPositionMs, viewModel.syncedLyricsList, viewModel.lyricsOffsetMs) {
        viewModel.syncedLyricsList.indexOfLast { (viewModel.playbackPositionMs + viewModel.lyricsOffsetMs) >= it.timeMs }
    }

    val density = androidx.compose.ui.platform.LocalDensity.current
    val topPaddingPx = remember(density) { with(density) { 120.dp.toPx().toInt() } }

    // Auto-scroll when active line changes
    LaunchedEffect(activeLineIndex, viewModel.syncedLyricsList.size) {
        if (activeLineIndex in viewModel.syncedLyricsList.indices) {
            val viewportHeight = lazyListState.layoutInfo.viewportSize.height
            val itemHeight = 150 // Approx pixel height of a line
            // Calculate absolute center accounting for the 120.dp top content padding
            val offset = if (viewportHeight > 0) {
                -(viewportHeight / 2) + topPaddingPx + (itemHeight / 2)
            } else {
                -350
            }
            lazyListState.animateScrollToItem(index = activeLineIndex, scrollOffset = offset)
        }
    }

    // Auto-hide Save Button 5 seconds after it appears on screen
    LaunchedEffect(viewModel.showSaveLyricsButton) {
        if (viewModel.showSaveLyricsButton) {
            kotlinx.coroutines.delay(5000)
            viewModel.showSaveLyricsButton = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.firstOrNull()?.position?.let {
                            lastTouchPosition = it
                        }
                    }
                }
            }
            .background(Color.Black)
            .padding(6.dp)
    ) {
        // Main Layout Column
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Top Bar Header inside a themed capsule container
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp)
                    .background(Color.Transparent)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize()
                        .padding(vertical = 20.dp)
                ) {
                    // Row 1: Artwork + Title/Artist + Buttons
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Mini Artwork (real local album art with initial fallback)
                        com.example.ui.components.SongArtwork(
                            song = currentSong,
                            fallbackColor = resolvedAccentColor.copy(alpha = 0.45f),
                            modifier = Modifier.size(48.dp),
                            cornerRadius = 10.dp,
                            sizePx = com.example.LocalArtworkCache.BUCKET_THUMB_PX,
                            initialFontSize = 20.sp,
                            contentDescription = "Album Artwork"
                        )

                        Spacer(modifier = Modifier.width(12.dp))

                        // Song Title & Artist Info
                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = currentSong.title,
                                color = topBarTextColor,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                            Text(
                                text = currentSong.artist,
                                color = topBarTextColor.copy(alpha = 0.6f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        // Sync Offset Toggle Button
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(36.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (showSyncControls) topBarTextColor.copy(alpha = 0.25f) else topBarTextColor.copy(alpha = 0.1f))
                                .clickable {
                                    viewModel.showLyricsSyncControls = !viewModel.showLyricsSyncControls
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Timer,
                                contentDescription = "Adjust Lyric Offset",
                                tint = topBarTextColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        // Play / Pause Toggle Button
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(36.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(topBarTextColor.copy(alpha = 0.1f))
                                .clickable { viewModel.togglePlayPause() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (viewModel.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = topBarTextColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        // Chevron Down to Exit/Close
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(36.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(topBarTextColor.copy(alpha = 0.1f))
                                .clickable {
                                    viewModel.currentAppScreen = AppScreen.PLAYER
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Minimize Lyrics",
                                tint = topBarTextColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Row 2: Sync Controls (Displayed underneath when toggled active)
                    if (showSyncControls) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(topBarTextColor.copy(alpha = 0.15f))
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Decrease Offset (-0.5s)
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(topBarTextColor.copy(alpha = 0.15f))
                                    .clickable { viewModel.updateLyricsOffset(currentSong, viewModel.lyricsOffsetMs - 500L) }
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "-0.5s",
                                    color = topBarTextColor,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            // Current Offset Info & Reset (Locale.US prevents comma decimal formatting)
                            val offsetSec = viewModel.lyricsOffsetMs / 1000f
                            val formattedOffset = String.format(java.util.Locale.US, "%.1f", offsetSec)
                            val offsetText = if (offsetSec >= 0) "+${formattedOffset}s" else "${formattedOffset}s"

                            Column(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { viewModel.updateLyricsOffset(currentSong, 0L) }, // Reset on tap
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Sync Offset: $offsetText",
                                    color = topBarTextColor,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "Tap to reset to 0.0s",
                                    color = topBarTextColor.copy(alpha = 0.7f),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Normal
                                )
                            }

                            // Increase Offset (+0.5s)
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(topBarTextColor.copy(alpha = 0.15f))
                                    .clickable { viewModel.updateLyricsOffset(currentSong, viewModel.lyricsOffsetMs + 500L) }
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "+0.5s",
                                    color = topBarTextColor,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Save Lyrics Button (Vanishing)
                    AnimatedVisibility(
                        visible = viewModel.showSaveLyricsButton,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column {
                            Spacer(modifier = Modifier.height(12.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(topBarTextColor.copy(alpha = 0.15f))
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            
                            Button(
                                onClick = { viewModel.saveLyricsOffline(currentSong) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = theme.background
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                            ) {
                                Text(
                                    text = "Save Lyrics Offline",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Lyrics Body Area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(if (theme.id == "liquid_glass") Color(0xFF0C0E17) else theme.background)
            ) {
                val hasLyrics = viewModel.isLyricsLoading || viewModel.syncedLyricsList.isNotEmpty() || (!viewModel.lyricsText.isNullOrEmpty() && viewModel.lyricsText?.startsWith("No lyrics") == false && viewModel.lyricsText?.startsWith("No matching lyrics") == false)
                
                if (hasLyrics && theme.id == "white_candy") {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        // Top-Left Pink Gradient
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(theme.accent1.copy(alpha = 0.6f), Color.Transparent),
                                center = androidx.compose.ui.geometry.Offset(0f, 0f),
                                radius = size.width * 1.2f
                            ),
                            center = androidx.compose.ui.geometry.Offset(0f, 0f),
                            radius = size.width * 1.2f
                        )
                        // Top-Right Yellow Gradient
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(theme.accent2.copy(alpha = 0.5f), Color.Transparent),
                                center = androidx.compose.ui.geometry.Offset(size.width, 0f),
                                radius = size.width * 1.2f
                            ),
                            center = androidx.compose.ui.geometry.Offset(size.width, 0f),
                            radius = size.width * 1.2f
                        )
                    }
                }
                if (hasLyrics && theme.id == "liquid_glass") {
                    // Ambient Neon Glow — smooth multi-stop radial gradients work identically on Android 10+ (no API 31 blur dependency)
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(0.55f)
                    ) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    theme.accent1.copy(alpha = 0.75f),
                                    theme.accent1.copy(alpha = 0.25f),
                                    Color.Transparent
                                ),
                                center = androidx.compose.ui.geometry.Offset(size.width * 0.15f, size.height * 0.15f),
                                radius = size.width * 0.75f
                            ),
                            center = androidx.compose.ui.geometry.Offset(size.width * 0.15f, size.height * 0.15f),
                            radius = size.width * 0.75f
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    theme.accent2.copy(alpha = 0.7f),
                                    theme.accent2.copy(alpha = 0.2f),
                                    Color.Transparent
                                ),
                                center = androidx.compose.ui.geometry.Offset(size.width * 0.85f, size.height * 0.85f),
                                radius = size.width * 0.7f
                            ),
                            center = androidx.compose.ui.geometry.Offset(size.width * 0.85f, size.height * 0.85f),
                            radius = size.width * 0.7f
                        )
                    }
                }

                if (viewModel.isLyricsLoading) {
                    // Loading State
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = theme.accent1)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Loading offline lyrics...",
                            color = theme.text.copy(alpha = 0.6f),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                } else if (viewModel.syncedLyricsList.isNotEmpty()) {
                    val effectiveStyle = if (selectionMode) com.example.LyricsStyle.WORD_BY_WORD else viewModel.lyricsStyle
                    if (effectiveStyle == com.example.LyricsStyle.TYPOGRAPHIC) {
                        val activeLine = viewModel.syncedLyricsList.getOrNull(activeLineIndex)
                        if (activeLine != null) {
                            val progress by remember(viewModel.playbackPositionMs, activeLineIndex, activeLine, viewModel.syncedLyricsList, viewModel.lyricsOffsetMs) {
                                derivedStateOf {
                                    val nextLine = viewModel.syncedLyricsList.getOrNull(activeLineIndex + 1)
                                    val lineDuration = if (nextLine != null) nextLine.timeMs - activeLine.timeMs else 4000L
                                    if (lineDuration > 0) {
                                        val effectivePos = viewModel.playbackPositionMs + viewModel.lyricsOffsetMs
                                        ((effectivePos - activeLine.timeMs).toFloat() / lineDuration.toFloat()).coerceIn(0f, 1f)
                                    } else 0f
                                }
                            }
                            
                            val words = remember(activeLine.text) {
                                activeLine.text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                            }
                            val activeWordIndex by remember(progress, words.size) {
                                derivedStateOf {
                                    if (words.isEmpty()) 0
                                    else (progress * words.size).toInt().coerceIn(0, words.size - 1)
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 24.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                val chunks = remember(words) { words.chunked(2) }
                                
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.Start,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    chunks.forEachIndexed { chunkIndex, chunkWords ->
                                        val baseFontSize = if (chunkIndex % 2 == 0) 48.sp else 28.sp
                                        
                                        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                                        FlowRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            chunkWords.forEachIndexed { i, word ->
                                                val actualWordIndex = chunkIndex * 2 + i
                                                val isCurrent = actualWordIndex == activeWordIndex
                                                val isFuture = actualWordIndex > activeWordIndex
                                                
                                                val alpha by androidx.compose.animation.core.animateFloatAsState(
                                                    targetValue = if (isFuture) 0f else 1f,
                                                    animationSpec = androidx.compose.animation.core.tween(durationMillis = 150)
                                                )
                                                val color by androidx.compose.animation.animateColorAsState(
                                                    targetValue = if (isCurrent) theme.accent1 else theme.text
                                                )
                                                val scale by androidx.compose.animation.core.animateFloatAsState(
                                                    targetValue = if (isCurrent) 1.15f else if (isFuture) 0.8f else 1.0f,
                                                    animationSpec = androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy)
                                                )

                                                Text(
                                                    text = word,
                                                    color = color,
                                                    fontSize = baseFontSize,
                                                    fontWeight = FontWeight.Black,
                                                    modifier = Modifier.graphicsLayer {
                                                        scaleX = scale
                                                        scaleY = scale
                                                        this.alpha = alpha
                                                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Time Synced Lyrics List
                        LazyColumn(
                            state = lazyListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 120.dp, bottom = if (selectionMode) 100.dp else 280.dp),
                            verticalArrangement = if (effectiveStyle == com.example.LyricsStyle.BUBBLE) Arrangement.spacedBy(10.dp) else Arrangement.spacedBy(28.dp)
                        ) {
                        itemsIndexed(viewModel.syncedLyricsList) { index, line ->
                            val isActive = index == activeLineIndex && !selectionMode
                            val isSelected = selectedLines.contains(index)

                            val progress by remember(index, line, viewModel.syncedLyricsList, viewModel.playbackPositionMs, activeLineIndex, viewModel.lyricsOffsetMs) {
                                derivedStateOf {
                                    when {
                                        index < activeLineIndex -> 1f
                                        index > activeLineIndex -> 0f
                                        else -> {
                                            val nextLine = viewModel.syncedLyricsList.getOrNull(index + 1)
                                            val lineDuration = if (nextLine != null) nextLine.timeMs - line.timeMs else 4000L
                                            if (lineDuration > 0) {
                                                val effectivePos = viewModel.playbackPositionMs + viewModel.lyricsOffsetMs
                                                ((effectivePos - line.timeMs).toFloat() / lineDuration.toFloat()).coerceIn(0f, 1f)
                                            } else {
                                                0f
                                            }
                                        }
                                    }
                                }
                            }

                            val words = remember(line.text) {
                                line.text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                            }
                            val activeWordIndex by remember(progress, words.size) {
                                derivedStateOf {
                                    if (words.isEmpty()) 0
                                    else (progress * words.size).toInt().coerceIn(0, words.size - 1)
                                }
                            }

                            val clickModifier = Modifier.pointerInput(index, line.timeMs, viewModel.lyricsOffsetMs, viewModel.isPlaying, selectionMode, isSelected) {
                                detectTapGestures(
                                    onTap = {
                                        if (selectionMode) {
                                            if (line.text.isBlank()) return@detectTapGestures
                                            selectedLines = if (isSelected) {
                                                selectedLines - index
                                            } else if (selectedLines.size < 4) {
                                                selectedLines + index
                                            } else {
                                                selectedLines
                                            }
                                        } else if (viewModel.isPlaying) {
                                            viewModel.seekToPosition(line.timeMs - viewModel.lyricsOffsetMs)
                                        }
                                    },
                                    onLongPress = { _ ->
                                        if (!selectionMode) {
                                            showLyricsMenu = true
                                        }
                                    }
                                )
                            }

                            if (effectiveStyle == com.example.LyricsStyle.BUBBLE) {
                                val distance = kotlin.math.abs(index - activeLineIndex)
                                
                                val boxAlpha = when {
                                    selectionMode && isSelected -> 0.45f
                                    selectionMode && !isSelected -> 0.1f
                                    distance <= 1 -> 0.45f
                                    distance == 2 -> 0.15f
                                    else -> 0f
                                }
                                
                                val textColor = when {
                                    selectionMode && isSelected -> theme.text
                                    selectionMode && !isSelected -> theme.text.copy(alpha = 0.4f)
                                    distance <= 1 -> theme.text
                                    distance == 2 -> theme.text.copy(alpha = 0.6f)
                                    else -> theme.text.copy(alpha = 0.3f)
                                }
                                
                                val lineAlpha = if (selectionMode) 1f else if (distance > 3) 0f else 1f
                                
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .alpha(lineAlpha)
                                        .then(clickModifier)
                                        .padding(horizontal = 24.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(Color.Black.copy(alpha = boxAlpha))
                                            .padding(horizontal = 20.dp, vertical = 14.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = line.text,
                                            color = textColor,
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.Bold,
                                            lineHeight = 30.sp,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(clickModifier)
                                        .padding(horizontal = 24.dp)
                                ) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        words.forEachIndexed { wordIndex, word ->
                                            val wordColor = when {
                                                selectionMode && isSelected -> theme.text
                                                selectionMode && !isSelected -> theme.text.copy(alpha = 0.35f)
                                                !isActive -> theme.text.copy(alpha = 0.35f)
                                                wordIndex == activeWordIndex -> theme.accent1
                                                else -> theme.text
                                            }
    
                                            val wordShadow = if (!selectionMode && isActive && wordIndex == activeWordIndex) {
                                                androidx.compose.ui.graphics.Shadow(
                                                    color = theme.accent1.copy(alpha = 0.8f),
                                                    blurRadius = 14f,
                                                    offset = androidx.compose.ui.geometry.Offset(0f, 0f)
                                                )
                                            } else null
    
                                            Text(
                                                text = word,
                                                fontSize = 22.sp,
                                                fontWeight = FontWeight.Bold,
                                                lineHeight = 32.sp,
                                                style = LocalTextStyle.current.copy(
                                                    color = wordColor,
                                                    shadow = wordShadow
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    }
                } else if (!viewModel.lyricsText.isNullOrEmpty() && viewModel.lyricsText?.startsWith("No lyrics") == false && viewModel.lyricsText?.startsWith("No matching lyrics") == false) {
                    // Plain Unsynced Lyrics
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp),
                        contentPadding = PaddingValues(top = 40.dp, bottom = 40.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        item {
                            Text(
                                text = viewModel.lyricsText ?: "",
                                color = theme.text.copy(alpha = 0.85f),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 34.sp
                            )
                        }
                    }
                } else {
                    // Pure audio-only empty lyrics state with zero video decoding overhead
                    val defaultFadeColor = if (theme.id == "liquid_glass") Color(0xFF0C0E17) else theme.background
                    val accentA = viewModel.getSongAccentColor(currentSong)
                    val accentB = theme.accent2

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(defaultFadeColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawRect(
                                brush = Brush.radialGradient(
                                    colors = listOf(accentA.copy(alpha = 0.28f), Color.Transparent),
                                    center = androidx.compose.ui.geometry.Offset(size.width * 0.25f, size.height * 0.30f),
                                    radius = size.maxDimension * 0.65f
                                )
                            )
                            drawRect(
                                brush = Brush.radialGradient(
                                    colors = listOf(accentB.copy(alpha = 0.20f), Color.Transparent),
                                    center = androidx.compose.ui.geometry.Offset(size.width * 0.80f, size.height * 0.72f),
                                    radius = size.maxDimension * 0.60f
                                )
                            )
                        }

                        Column(
                            modifier = Modifier.padding(horizontal = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lyrics,
                                contentDescription = "No lyrics available",
                                tint = theme.text.copy(alpha = 0.45f),
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = "No offline lyrics for this track",
                                color = theme.text.copy(alpha = 0.85f),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Place a matching .lrc file beside the audio file to display synced lyrics offline.",
                                color = theme.text.copy(alpha = 0.55f),
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                val isNoLyricsState = !viewModel.isLyricsLoading && viewModel.syncedLyricsList.isNullOrEmpty() && (viewModel.lyricsText.isNullOrEmpty() || viewModel.lyricsText?.startsWith("No lyrics") == true || viewModel.lyricsText?.startsWith("No matching lyrics") == true)
                
                if (!isNoLyricsState) {
                    // Bottom Gradient Fade overlay matching theme background color
                    val fadeColor = if (theme.id == "liquid_glass") Color(0xFF0C0E17) else theme.background
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, fadeColor)
                                )
                            )
                    )
                }
            }
        }

        // Floating Anchor Box for the DropdownMenu
        Box(
            modifier = Modifier
                .offset {
                    androidx.compose.ui.unit.IntOffset(
                        lastTouchPosition.x.toInt().coerceAtLeast(0),
                        (lastTouchPosition.y.toInt() - 100).coerceAtLeast(0)
                    )
                }
        ) {
            MaterialTheme(
                shapes = MaterialTheme.shapes.copy(extraSmall = RoundedCornerShape(16.dp)),
                colorScheme = MaterialTheme.colorScheme.copy(
                    surface = if (theme.id == "liquid_glass") resolvedAccentColor.copy(alpha = 0.95f) else resolvedAccentColor,
                    onSurface = Color.White
                )
            ) {
                DropdownMenu(
                    expanded = showLyricsMenu,
                    onDismissRequest = { showLyricsMenu = false },
                    modifier = Modifier.width(180.dp)
                ) {
                    DropdownMenuItem(
                        text = { Text("Share lyrics", color = Color.White, fontWeight = FontWeight.Bold) },
                        onClick = {
                            showLyricsMenu = false
                            selectionMode = true
                            selectedLines = emptySet()
                        }
                    )
                    if (viewModel.hasSavedLyrics(currentSong)) {
                        DropdownMenuItem(
                            text = { Text("Delete saved lyrics", color = Color.White.copy(alpha = 0.8f), fontWeight = FontWeight.Bold) },
                            onClick = {
                                showLyricsMenu = false
                                viewModel.deleteSavedLyrics()
                            }
                        )
                    }
                }
            }
        }

        // Selection Mode Bottom Bar
        AnimatedVisibility(
            visible = selectionMode,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(30.dp))
                    .background(theme.accent1)
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "${selectedLines.size}/4 Selected",
                    color = theme.background,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(theme.background.copy(alpha = 0.2f))
                        .clickable(enabled = selectedLines.isNotEmpty()) {
                            val selectedLyricsText = selectedLines
                                .sorted()
                                .mapNotNull { viewModel.syncedLyricsList.getOrNull(it)?.text }
                                .toList()
                            selectedLyricsTextForPreview = selectedLyricsText
                            showSharePreview = true
                            selectionMode = false
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "Share",
                        color = if (selectedLines.isNotEmpty()) theme.background else theme.background.copy(alpha = 0.5f),
                        fontWeight = FontWeight.Bold
                    )
                }

                IconButton(
                    onClick = {
                        selectionMode = false
                        selectedLines = emptySet()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cancel",
                        tint = theme.background
                    )
                }
            }
        }
        
        if (showSharePreview && selectedLyricsTextForPreview.isNotEmpty()) {
            SharePreviewOverlay(
                viewModel = viewModel,
                lines = selectedLyricsTextForPreview,
                onDismiss = { showSharePreview = false }
            )
        }
    }
}

@Composable
fun SharePreviewOverlay(
    viewModel: com.example.MusicViewModel,
    lines: List<String>,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var previewBitmap by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var rawBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var isGenerating by remember { mutableStateOf(true) }
    
    var aspectRatio by remember { mutableStateOf(0) } // 0 = 1:1, 1 = 9:16, 2 = 16:9
    var fontId by remember { mutableStateOf(0) } // 0 = Standard, 1 = Writer, 2 = Aesthetic
    var fontSize by remember { mutableStateOf(72f) }
    
    val colorPresets = listOf(
        Pair(Color(0xFF0C0E17), Color(0xFF0C0E17)), // Midnight
        Pair(Color(0xFF1E1E1E), Color(0xFF1E1E1E)), // Dark Gray
        Pair(Color(0xFF2563EB), Color(0xFF2563EB)), // Solid Blue
        Pair(Color(0xFFDC2626), Color(0xFFDC2626)), // Solid Red
        Pair(Color(0xFF059669), Color(0xFF059669)), // Solid Green
        Pair(Color(0xFF8B5CF6), Color(0xFFEC4899)), // Purple-Pink Gradient
        Pair(Color(0xFFF59E0B), Color(0xFFEF4444)), // Orange-Red Gradient
        Pair(Color(0xFF3B82F6), Color(0xFF10B981))  // Blue-Green Gradient
    )
    var selectedColorIndex by remember { mutableStateOf(0) }
    
    androidx.compose.runtime.LaunchedEffect(aspectRatio, fontId, selectedColorIndex, lines, fontSize) {
        isGenerating = true
        val preset = colorPresets[selectedColorIndex]
        val bmp = viewModel.generateShareBitmap(
            context, lines, preset.first, preset.second, aspectRatio, fontId, fontSize
        )
        if (bmp != null) {
            if (kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive != true) {
                if (!bmp.isRecycled) bmp.recycle()
                return@LaunchedEffect
            }
            val previous = rawBitmap
            rawBitmap = bmp
            previewBitmap = bmp.asImageBitmap()
            if (previous != null && previous !== bmp && !previous.isRecycled) {
                previous.recycle()
            }
        }
        isGenerating = false
    }

    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            previewBitmap = null
            rawBitmap?.let { if (!it.isRecycled) it.recycle() }
            rawBitmap = null
        }
    }
    
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.95f))
            .pointerInput(Unit) {} // Consume clicks
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(top = 16.dp)
        ) {
            // Header
            Box(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterStart)) {
                    Icon(Icons.Default.Close, "Close", tint = Color.White)
                }
                Text("Customize Share", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.align(Alignment.Center))
            }
            
            // Preview Image
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                val safePreview = previewBitmap
                if (safePreview != null) {
                    Image(
                        bitmap = safePreview,
                        contentDescription = "Share Preview",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit
                    )
                }
                if (isGenerating) {
                    androidx.compose.material3.CircularProgressIndicator(color = Color.White)
                }
            }
            
            // Controls Panel
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(Color(0xFF1A1A1A))
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Aspect Ratio
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.1f)),
                ) {
                    listOf("1:1", "9:16", "16:9").forEachIndexed { index, label ->
                        val selected = aspectRatio == index
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) Color.White else Color.Transparent)
                                .clickable { aspectRatio = index }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label, color = if (selected) Color.Black else Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                
                // Fonts
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.1f)),
                ) {
                    listOf("Standard", "Writer", "Aesthetic").forEachIndexed { index, label ->
                        val selected = fontId == index
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) Color.White else Color.Transparent)
                                .clickable { fontId = index }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val fontFamily = when(index) {
                                1 -> androidx.compose.ui.text.font.FontFamily(androidx.compose.ui.text.font.Font(com.example.R.font.writer))
                                2 -> androidx.compose.ui.text.font.FontFamily(androidx.compose.ui.text.font.Font(com.example.R.font.korvich_slam))
                                else -> androidx.compose.ui.text.font.FontFamily.SansSerif
                            }
                            Text(label, color = if (selected) Color.Black else Color.White, fontWeight = FontWeight.Bold, fontFamily = fontFamily)
                        }
                    }
                }
                
                // Font Size Slider
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("A", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    androidx.compose.material3.Slider(
                        value = fontSize,
                        onValueChange = { fontSize = it },
                        valueRange = 32f..140f,
                        modifier = Modifier.weight(1f),
                        colors = androidx.compose.material3.SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                        )
                    )
                    Text("A", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                }
                
                // Colors
                androidx.compose.foundation.lazy.LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(colorPresets.size) { index ->
                        val preset = colorPresets[index]
                        val isSelected = selectedColorIndex == index
                        val brush = if (preset.first == preset.second) {
                            androidx.compose.ui.graphics.SolidColor(preset.first)
                        } else {
                            androidx.compose.ui.graphics.Brush.verticalGradient(listOf(preset.first, preset.second))
                        }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(brush)
                                .border(if (isSelected) 3.dp else 0.dp, Color.White, androidx.compose.foundation.shape.CircleShape)
                                .clickable { selectedColorIndex = index }
                        )
                    }
                }
                
                // Share Button (transfer bitmap ownership so IO compression never races with dispose recycling)
                androidx.compose.material3.Button(
                    onClick = {
                        val toShare = rawBitmap
                        rawBitmap = null
                        previewBitmap = null
                        if (toShare != null && !toShare.isRecycled) {
                            viewModel.exportSharedBitmap(context, toShare, recycleAfterExport = true)
                        }
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text("Share to Apps", color = Color.Black, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                }
            }
        }
    }
}

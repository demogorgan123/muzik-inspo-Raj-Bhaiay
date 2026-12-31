package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.example.LocalArtworkCache
import com.example.Song
import com.example.ui.theme.ColorPalette

@Composable
fun ControlCapsule(
    song: Song,
    isPlaying: Boolean,
    accentColor: Color,
    onPlayPause: () -> Unit,
    onShuffleToggle: () -> Unit,
    onRepeatToggle: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onStop: () -> Unit,
    shuffleEnabled: Boolean,
    repeatEnabled: Boolean,
    transitionProgress: Float, // 0.0 = Mini, 1.0 = Full
    currentProgress: Float,
    currentTimeString: String,
    durationString: String,
    onSeek: (Float) -> Unit,
    theme: ColorPalette,
    onLyricsClick: () -> Unit = {},
    onToggleFavorite: () -> Unit = {},
    onQueueClick: () -> Unit = {},
    onExpandToggle: () -> Unit = {},
    onUserInteraction: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val clampedProgress = transitionProgress.coerceIn(0f, 1f)
    val capsuleHeight = lerp(74.dp, 236.dp, clampedProgress)
    val cornerRadius = 22.dp

    val miniAlpha = (1f - clampedProgress * 1.4f).coerceIn(0f, 1f)
    val fullAlpha = ((clampedProgress - 0.15f) / 0.85f).coerceIn(0f, 1f)

    // Local seek drag state prevents periodic progress updates from snapping the thumb back while dragging
    var isDraggingSeek by remember { mutableStateOf(false) }
    var dragSeekProgress by remember { mutableFloatStateOf(0f) }

    // Pick crisp foreground color regardless of how light/dark the extracted album art accent is
    val onAccent = if (accentColor.luminance() > 0.52f) Color(0xFF141414) else Color.White
    val onAccentMuted = onAccent.copy(alpha = 0.65f)
    val containerColor = if (theme.id == "liquid_glass") accentColor.copy(alpha = 0.86f) else accentColor

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = cornerRadius, bottomEnd = cornerRadius))
            .background(containerColor)
            .let {
                if (theme.id == "liquid_glass") {
                    it.border(
                        1.dp,
                        Color.White.copy(alpha = 0.28f),
                        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = cornerRadius, bottomEnd = cornerRadius)
                    )
                } else {
                    it
                }
            }
            .navigationBarsPadding()
            .height(capsuleHeight)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        // --- Full Expandable Player Controls ---
        if (clampedProgress > 0.1f) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(fullAlpha),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Header: Collapse handle + Track Title
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(onClick = onExpandToggle)
                        .testTag("capsule_collapse_button"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SongArtwork(
                        song = song,
                        fallbackColor = onAccent.copy(alpha = 0.18f),
                        modifier = Modifier.size(34.dp),
                        cornerRadius = 8.dp,
                        sizePx = LocalArtworkCache.BUCKET_THUMB_PX,
                        initialFontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song.title,
                            color = onAccent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = song.artist,
                            color = onAccentMuted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Collapse player",
                        tint = onAccent,
                        modifier = Modifier.size(24.dp)
                    )
                }

                // Seek Bar + Elapsed / Duration Labels
                Column(modifier = Modifier.fillMaxWidth()) {
                    val safeSliderProgress = if (currentProgress.isNaN()) 0f else currentProgress.coerceIn(0f, 1f)
                    val displayedProgress = if (isDraggingSeek) dragSeekProgress else safeSliderProgress
                    Slider(
                        value = displayedProgress,
                        onValueChange = { value ->
                            isDraggingSeek = true
                            dragSeekProgress = value.coerceIn(0f, 1f)
                            onUserInteraction()
                        },
                        onValueChangeFinished = {
                            onSeek(dragSeekProgress)
                            isDraggingSeek = false
                            onUserInteraction()
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = onAccent,
                            activeTrackColor = onAccent,
                            inactiveTrackColor = onAccent.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("capsule_seek_slider")
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(currentTimeString, color = onAccentMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        Text(durationString, color = onAccentMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }

                // Main Transport Row: Stop, Prev, Play/Pause, Next, Queue
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { onUserInteraction(); onStop() },
                        modifier = Modifier.testTag("capsule_stop_button")
                    ) {
                        Icon(
                            Icons.Default.Stop,
                            contentDescription = "Stop",
                            tint = onAccent,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    IconButton(
                        onClick = { onUserInteraction(); onPrevious() },
                        modifier = Modifier.testTag("capsule_prev_button")
                    ) {
                        Icon(
                            Icons.Default.SkipPrevious,
                            contentDescription = "Previous",
                            tint = onAccent,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .background(onAccent),
                        contentAlignment = Alignment.Center
                    ) {
                        IconButton(
                            onClick = { onUserInteraction(); onPlayPause() },
                            modifier = Modifier.testTag("capsule_play_pause_button")
                        ) {
                            Icon(
                                if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = accentColor,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = { onUserInteraction(); onNext() },
                        modifier = Modifier.testTag("capsule_next_button")
                    ) {
                        Icon(
                            Icons.Default.SkipNext,
                            contentDescription = "Next",
                            tint = onAccent,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    IconButton(
                        onClick = { onUserInteraction(); onQueueClick() },
                        modifier = Modifier.testTag("capsule_queue_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = "Play queue",
                            tint = onAccent,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                // Utility Row: Favorite, Repeat, Shuffle, Lyrics
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { onUserInteraction(); onToggleFavorite() },
                        modifier = Modifier.testTag("capsule_favorite_button")
                    ) {
                        Icon(
                            imageVector = if (song.isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (song.isFavorite) onAccent else onAccentMuted,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(
                        onClick = { onUserInteraction(); onRepeatToggle() },
                        modifier = Modifier.testTag("capsule_repeat_button")
                    ) {
                        Icon(
                            Icons.Default.Repeat,
                            contentDescription = "Repeat",
                            tint = if (repeatEnabled) onAccent else onAccentMuted,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(
                        onClick = { onUserInteraction(); onShuffleToggle() },
                        modifier = Modifier.testTag("capsule_shuffle_button")
                    ) {
                        Icon(
                            Icons.Default.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (shuffleEnabled) onAccent else onAccentMuted,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(
                        onClick = { onUserInteraction(); onLyricsClick() },
                        modifier = Modifier.testTag("capsule_lyrics_button")
                    ) {
                        Icon(
                            Icons.Default.Lyrics,
                            contentDescription = "Lyrics",
                            tint = if (song.lyricsAvailable) onAccent else onAccentMuted,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // --- Compact Mini Capsule Row ---
        if (clampedProgress < 0.85f) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(miniAlpha)
                    .clickable(onClick = onExpandToggle)
                    .testTag("capsule_expand_bar"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SongArtwork(
                    song = song,
                    fallbackColor = onAccent.copy(alpha = 0.2f),
                    modifier = Modifier.size(46.dp),
                    cornerRadius = 10.dp,
                    sizePx = LocalArtworkCache.BUCKET_THUMB_PX,
                    initialFontSize = 18.sp
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        color = onAccent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$currentTimeString / $durationString • ${song.artist}",
                        color = onAccentMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onQueueClick,
                    modifier = Modifier.testTag("mini_capsule_queue_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = "Play queue",
                        tint = onAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }

                IconButton(
                    onClick = onPlayPause,
                    modifier = Modifier.testTag("mini_capsule_play_pause_button")
                ) {
                    Icon(
                        if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = onAccent,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}

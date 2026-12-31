package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.LocalArtworkCache
import com.example.MusicViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueBottomSheet(
    viewModel: MusicViewModel,
    onDismiss: () -> Unit
) {
    val theme = viewModel.currentPalette
    val queue = viewModel.getActiveQueue()
    val currentSong = viewModel.currentSong
    val accent = viewModel.getSongAccentColor(currentSong)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = if (theme.id == "liquid_glass") Color(0xFF141824) else theme.background,
        contentColor = theme.text,
        dragHandle = { BottomSheetDefaults.DragHandle(color = theme.mutedText.copy(alpha = 0.5f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
                .testTag("queue_bottom_sheet")
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "PLAY QUEUE",
                        color = theme.text,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "${queue.size} songs in queue",
                        color = theme.mutedText,
                        fontSize = 12.sp
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { viewModel.shuffleEnabled = !viewModel.shuffleEnabled },
                        modifier = Modifier.testTag("queue_shuffle_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shuffle,
                            contentDescription = "Toggle shuffle",
                            tint = if (viewModel.shuffleEnabled) accent else theme.mutedText
                        )
                    }
                    if (viewModel.currentPlaybackQueue.isNotEmpty() && viewModel.currentPlaybackQueue != viewModel.playlist) {
                        TextButton(
                            onClick = { viewModel.resetQueueToLibrary() },
                            modifier = Modifier.testTag("queue_reset_button")
                        ) {
                            Text("All Songs", color = accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("queue_close_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close queue", tint = theme.text)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (queue.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = null,
                        tint = theme.mutedText.copy(alpha = 0.5f),
                        modifier = Modifier.size(44.dp)
                    )
                    Text("Queue is empty", color = theme.text, fontWeight = FontWeight.Bold)
                    Text(
                        "Tap any song from your library to start playing.",
                        color = theme.mutedText,
                        fontSize = 12.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(
                        items = queue,
                        key = { index, song -> "${index}_${song.id}" }
                    ) { index, song ->
                        val isCurrent = song.id == currentSong.id
                        val rowAccent = viewModel.getSongAccentColor(song)
                        var showRowMenu by remember(index, song.id) { mutableStateOf(false) }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isCurrent) rowAccent.copy(alpha = 0.16f) else theme.surface)
                                .let {
                                    if (isCurrent) it.border(1.dp, rowAccent.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                                    else it
                                }
                                .clickable {
                                    viewModel.selectSong(song, queue)
                                }
                                .testTag("queue_item_${song.id}")
                                .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SongArtwork(
                                song = song,
                                fallbackColor = rowAccent,
                                modifier = Modifier.size(44.dp),
                                cornerRadius = 10.dp,
                                sizePx = LocalArtworkCache.BUCKET_THUMB_PX,
                                initialFontSize = 16.sp
                            )

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isCurrent) {
                                        Icon(
                                            imageVector = Icons.Filled.GraphicEq,
                                            contentDescription = "Now playing",
                                            tint = rowAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Text(
                                        text = song.title,
                                        color = if (isCurrent) rowAccent else theme.text,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = song.artist,
                                    color = theme.mutedText,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Box {
                                IconButton(
                                    onClick = { showRowMenu = true },
                                    modifier = Modifier.testTag("queue_item_menu_${index}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.MoreVert,
                                        contentDescription = "Queue options for ${song.title}",
                                        tint = theme.mutedText
                                    )
                                }
                                DropdownMenu(
                                    expanded = showRowMenu,
                                    onDismissRequest = { showRowMenu = false },
                                    modifier = Modifier.background(theme.surface)
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Move up", color = if (index > 0) theme.text else theme.mutedText.copy(alpha = 0.4f)) },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Filled.KeyboardArrowUp,
                                                contentDescription = null,
                                                tint = if (index > 0) theme.text else theme.mutedText.copy(alpha = 0.4f)
                                            )
                                        },
                                        enabled = index > 0,
                                        onClick = {
                                            showRowMenu = false
                                            viewModel.moveQueueItem(index, index - 1)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Move down", color = if (index < queue.lastIndex) theme.text else theme.mutedText.copy(alpha = 0.4f)) },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Filled.KeyboardArrowDown,
                                                contentDescription = null,
                                                tint = if (index < queue.lastIndex) theme.text else theme.mutedText.copy(alpha = 0.4f)
                                            )
                                        },
                                        enabled = index < queue.lastIndex,
                                        onClick = {
                                            showRowMenu = false
                                            viewModel.moveQueueItem(index, index + 1)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Remove from queue", color = theme.accent1) },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Filled.Delete,
                                                contentDescription = null,
                                                tint = theme.accent1
                                            )
                                        },
                                        onClick = {
                                            showRowMenu = false
                                            viewModel.removeFromQueue(index)
                                        }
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

package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.LocalArtworkCache
import com.example.Song
import com.example.ui.theme.ColorPalette

@Composable
fun SongListItem(
    song: Song,
    onClick: () -> Unit,
    theme: ColorPalette,
    dynamicAccentColor: Color,
    modifier: Modifier = Modifier,
    isCurrent: Boolean = false
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (isCurrent) dynamicAccentColor.copy(alpha = 0.16f) else theme.surface)
            .let {
                when {
                    isCurrent -> it.border(1.dp, dynamicAccentColor.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    theme.id == "liquid_glass" -> it.border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                    else -> it
                }
            }
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SongArtwork(
            song = song,
            fallbackColor = dynamicAccentColor,
            modifier = Modifier.size(44.dp),
            cornerRadius = 10.dp,
            sizePx = LocalArtworkCache.BUCKET_THUMB_PX,
            initialFontSize = 18.sp
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = song.title,
                color = if (isCurrent) dynamicAccentColor else theme.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = song.artist,
                color = theme.mutedText,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isCurrent) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Filled.GraphicEq,
                contentDescription = "Now playing",
                tint = dynamicAccentColor,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

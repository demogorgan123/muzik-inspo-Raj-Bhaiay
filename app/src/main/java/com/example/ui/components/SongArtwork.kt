package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.LocalArtworkCache
import com.example.Song

/**
 * Renders local offline album artwork for a [Song], falling back cleanly to a
 * tinted initial-letter tile when the audio file has no embedded cover art.
 */
@Composable
fun SongArtwork(
    song: Song,
    fallbackColor: Color,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
    sizePx: Int = LocalArtworkCache.BUCKET_THUMB_PX,
    initialFontSize: TextUnit = 20.sp,
    contentDescription: String? = "${song.title} album art",
    showBorder: Boolean = false
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(cornerRadius)

    var bitmap by remember(song.id, song.albumId, song.contentUri, song.path, sizePx) {
        mutableStateOf<Bitmap?>(LocalArtworkCache.getCached(context, song, sizePx))
    }

    LaunchedEffect(song.id, song.albumId, song.contentUri, song.path, sizePx) {
        if (bitmap == null && (song.contentUri != null || song.path != null || (song.albumId ?: 0L) > 0L)) {
            bitmap = LocalArtworkCache.loadBitmap(context, song, sizePx)
        }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(fallbackColor)
            .let {
                if (showBorder) it.border(1.dp, Color.Black.copy(alpha = 0.08f), shape) else it
            },
        contentAlignment = Alignment.Center
    ) {
        val localBmp = bitmap
        when {
            song.artworkRes != null -> {
                Image(
                    painter = painterResource(id = song.artworkRes),
                    contentDescription = contentDescription,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            localBmp != null && !localBmp.isRecycled -> {
                Image(
                    bitmap = localBmp.asImageBitmap(),
                    contentDescription = contentDescription,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            else -> {
                val initialTint = if (fallbackColor.luminance() > 0.55f) {
                    Color(0xFF1A1A1A).copy(alpha = 0.72f)
                } else {
                    Color.White.copy(alpha = 0.85f)
                }
                Text(
                    text = song.title.take(1).uppercase(),
                    color = initialTint,
                    fontSize = initialFontSize,
                    fontWeight = FontWeight.Black
                )
            }
        }
    }
}

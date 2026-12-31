package com.example

import androidx.compose.ui.graphics.Color

data class Song(
    val id: String,
    val title: String,
    val artist: String,
    val path: String? = null,
    val contentUri: String? = null,
    val artworkUrl: String? = null,
    val artworkRes: Int? = null, // Using resource IDs for mock data
    val lyricsAvailable: Boolean = false,
    val accentColor: Color = Color.Gray,
    val releaseDate: String = "2026-05",
    val compositionNote: String = "はじめて作ったピアノ曲。OP-1 Fieldのマルチトラックレコーダーで演奏しながらトラックを切り貼りして制作。",
    val gearSpecs: String = "Teenage Engineering OP-1 Field, CASIO CDP-S150 Electric Piano",
    var isFavorite: Boolean = false,
    var playCount: Int = 0,
    var morningPlayCount: Int = 0,
    var afternoonPlayCount: Int = 0,
    val categories: List<String> = emptyList(),
    val album: String? = null,
    val albumId: Long? = null,
    val folderName: String? = null,
    val durationMs: Long = 0L,
    val genre: String? = null,
    val vibeTag: String? = null
)

enum class SongVibe(
    val id: String,
    val displayName: String,
    val shortLabel: String,
    val description: String,
    val playlistTitle: String
) {
    CHILL(
        id = "chill",
        displayName = "Chill & Lo-Fi",
        shortLabel = "Chill",
        description = "Mellow beats, calm & cozy tracks",
        playlistTitle = "Vibe: Chill & Lo-Fi"
    ),
    HYPE(
        id = "hype",
        displayName = "Hype & Energy",
        shortLabel = "Hype",
        description = "High-energy beats, rap & workout",
        playlistTitle = "Vibe: Hype & Energy"
    ),
    LATE_NIGHT(
        id = "late_night",
        displayName = "Late Night Mood",
        shortLabel = "Mood",
        description = "Deep, emotional & after-hours songs",
        playlistTitle = "Vibe: Late Night"
    ),
    UPBEAT(
        id = "upbeat",
        displayName = "Feel Good & Pop",
        shortLabel = "Upbeat",
        description = "Bright hooks, pop & sunny energy",
        playlistTitle = "Vibe: Feel Good"
    ),
    FOCUS(
        id = "focus",
        displayName = "Focus & Calm",
        shortLabel = "Focus",
        description = "Instrumental, ambient & study flow",
        playlistTitle = "Vibe: Focus Flow"
    ),
    NOSTALGIA(
        id = "nostalgia",
        displayName = "Drive & Classics",
        shortLabel = "Classic",
        description = "Timeless rock, soul, R&B & acoustics",
        playlistTitle = "Vibe: Drive & Classics"
    );

    companion object {
        fun fromId(id: String?): SongVibe? = entries.find { it.id == id }
    }
}

enum class LyricsStyle {
    WORD_BY_WORD,
    BUBBLE,
    TYPOGRAPHIC
}

enum class PlayerState {
    CARDS,
    IMMERSIVE
}

enum class AppScreen {
    HOME,
    PLAYER,
    LYRICS
}

data class LyricLine(
    val timeMs: Long,
    val text: String
)

enum class HomeViewState {
    DASHBOARD,
    CATEGORY_LIST,
    PLAYLISTS_OVERVIEW,
    CREATE_PLAYLIST,
    EDIT_PLAYLIST
}

data class CustomPlaylist(
    val id: String,
    val name: String,
    val songIds: List<String>
)


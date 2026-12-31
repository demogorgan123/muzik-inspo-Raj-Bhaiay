package com.example

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlin.math.roundToInt
import com.example.ui.theme.ColorPalette
import com.example.ui.theme.ThemePalettes

enum class CardMode {
    WHEEL, LIST
}

enum class LiquidGlassBgStyle {
    SUNSET, BLUE, PINK, FOREST
}

class MusicViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences("muzik_prefs", Context.MODE_PRIVATE)

    val isLowRamDevice: Boolean = run {
        val am = application.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val memInfo = android.app.ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        (am?.isLowRamDevice == true) || (memInfo.totalMem in 1L..3_200_000_000L)
    }

    private var _liquidGlassBgStyle = mutableStateOf(
        run {
            val saved = prefs.getString("liquid_glass_bg_style", LiquidGlassBgStyle.SUNSET.name)
            try { LiquidGlassBgStyle.valueOf(saved ?: LiquidGlassBgStyle.SUNSET.name) } catch (_: Exception) { LiquidGlassBgStyle.SUNSET }
        }
    )
    var liquidGlassBgStyle: LiquidGlassBgStyle
        get() = _liquidGlassBgStyle.value
        set(value) {
            _liquidGlassBgStyle.value = value
            prefs.edit().putString("liquid_glass_bg_style", value.name).apply()
        }

    private var _cardMode = mutableStateOf(
        run {
            val saved = prefs.getString("card_mode", CardMode.WHEEL.name)
            try { CardMode.valueOf(saved ?: CardMode.WHEEL.name) } catch (_: Exception) { CardMode.WHEEL }
        }
    )
    var cardMode: CardMode
        get() = _cardMode.value
        set(value) {
            _cardMode.value = value
            prefs.edit().putString("card_mode", value.name).apply()
        }
    
    private val _playlist = mutableStateOf(
        listOf(
            Song("1", "God's Plan", "Drake", lyricsAvailable = true, accentColor = Color(0xFFEE6557), playCount = 15, morningPlayCount = 4, afternoonPlayCount = 1, categories = listOf("Hip-Hop", "Pop")),
            Song("2", "Tuscan Leather", "Drake", lyricsAvailable = false, accentColor = Color(0xFFD3E382), playCount = 42, morningPlayCount = 0, afternoonPlayCount = 12, categories = listOf("Hip-Hop", "Rap")),
            Song("3", "Helen Keller", "Kai Ka\$h", lyricsAvailable = true, accentColor = Color(0xFFF5C754), playCount = 3, morningPlayCount = 1, afternoonPlayCount = 0, categories = listOf("Rap", "Underground")),
            Song("4", "Dark Fantasy", "Kanye West", lyricsAvailable = true, accentColor = Color(0xFFEE6557), playCount = 88, morningPlayCount = 15, afternoonPlayCount = 20, categories = listOf("Hip-Hop", "Classic")),
            Song("5", "Glimpse of Us", "Joji", lyricsAvailable = false, accentColor = Color(0xFFD3E382), playCount = 10, morningPlayCount = 0, afternoonPlayCount = 2, categories = listOf("Lo-Fi", "Pop", "Sad")),
            Song("6", "All My Friends", "Madeon", lyricsAvailable = true, accentColor = Color(0xFFF5C754), playCount = 27, morningPlayCount = 5, afternoonPlayCount = 10, categories = listOf("Electronic", "Pop")),
            Song("7", "Survival", "Drake", lyricsAvailable = false, accentColor = Color(0xFFEE6557), playCount = 5, morningPlayCount = 0, afternoonPlayCount = 3, categories = listOf("Hip-Hop"))
        )
    )


    private fun loadSongStats(songs: List<Song>): List<Song> {
        return songs.map { song ->
            song.copy(
                playCount = prefs.getInt("song_${song.id}_playCount", song.playCount),
                morningPlayCount = prefs.getInt("song_${song.id}_morningCount", song.morningPlayCount),
                afternoonPlayCount = prefs.getInt("song_${song.id}_afternoonCount", song.afternoonPlayCount),
                isFavorite = prefs.getBoolean("song_${song.id}_favorite", song.isFavorite)
            )
        }
    }

    private fun saveSongStats(song: Song) {
        prefs.edit()
            .putInt("song_${song.id}_playCount", song.playCount)
            .putInt("song_${song.id}_morningCount", song.morningPlayCount)
            .putInt("song_${song.id}_afternoonCount", song.afternoonPlayCount)
            .putBoolean("song_${song.id}_favorite", song.isFavorite)
            .apply()
    }

    val playlist: List<Song> get() = _playlist.value

    var favoritesList by mutableStateOf<List<Song>>(emptyList())
        private set
    var moodList by mutableStateOf<List<Song>>(emptyList())
        private set
    var artistsList by mutableStateOf<List<Song>>(emptyList())
        private set
    var availableCategories by mutableStateOf<List<String>>(emptyList())
        private set
    var morningSuggestions by mutableStateOf<List<Song>>(emptyList())
        private set
    var afternoonSuggestions by mutableStateOf<List<Song>>(emptyList())
        private set
    var vibeBuckets by mutableStateOf<Map<SongVibe, List<Song>>>(emptyMap())
        private set

    private fun refreshDerivedLists() {
        val current = _playlist.value
        favoritesList = current.filter { it.isFavorite }.sortedBy { it.title }
        moodList = current.sortedByDescending { it.playCount }.take(7)
        artistsList = current.filter { it.artist.isNotBlank() }.sortedBy { it.artist }
        availableCategories = current.flatMap { it.categories }.distinct().sorted()

        val cal = java.util.Calendar.getInstance()
        val seed = (cal.get(java.util.Calendar.YEAR) * 1000 + cal.get(java.util.Calendar.DAY_OF_YEAR)).toLong()

        val topMorning = current.filter { it.morningPlayCount > 0 }.sortedByDescending { it.morningPlayCount }.take(5)
        morningSuggestions = if (topMorning.size >= 5) {
            topMorning
        } else {
            topMorning + current.filter { it !in topMorning }.shuffled(kotlin.random.Random(seed)).take(5 - topMorning.size)
        }

        val topAfternoon = current.filter { it.afternoonPlayCount > 0 }.sortedByDescending { it.afternoonPlayCount }.take(3)
        afternoonSuggestions = if (topAfternoon.size >= 3) {
            topAfternoon
        } else {
            topAfternoon + current.filter { it !in topAfternoon }.shuffled(kotlin.random.Random(seed)).take(3 - topAfternoon.size)
        }

        val grouped = mutableMapOf<SongVibe, MutableList<Song>>()
        for (vibe in SongVibe.entries) {
            grouped[vibe] = mutableListOf()
        }
        for (song in current) {
            val vibe = SongVibe.fromId(song.vibeTag) ?: VibeAnalyzer.classifySong(song)
            grouped.getValue(vibe).add(song)
        }
        vibeBuckets = grouped
    }

    var homeViewState by mutableStateOf(HomeViewState.DASHBOARD)
    var categoryOriginViewState by mutableStateOf(HomeViewState.DASHBOARD)
    var activeCategoryTitle by mutableStateOf("")
    var activeCategoryPlaylistId by mutableStateOf<String?>(null)
    var activeCategoryList by mutableStateOf<List<Song>>(emptyList())
    var currentSong by mutableStateOf(playlist[1])

    var isPlaying by mutableStateOf(false)
    var currentAppScreen by mutableStateOf(AppScreen.HOME)
    var playerState by mutableStateOf(PlayerState.CARDS)
    var isCapsuleExpanded by mutableStateOf(false)
    var isCapsuleInitialized by mutableStateOf(true)

    var lyricsText by mutableStateOf<String?>(null)
    var syncedLyricsList by mutableStateOf<List<LyricLine>>(emptyList())
    var lyricsOffsetMs by mutableStateOf(0L)
    var isLyricsLoading by mutableStateOf(false)
    var playbackPositionMs by mutableStateOf(0L)

    private var _shuffleEnabled = mutableStateOf(prefs.getBoolean("shuffle_enabled", false))
    var shuffleEnabled: Boolean
        get() = _shuffleEnabled.value
        set(value) {
            _shuffleEnabled.value = value
            prefs.edit().putBoolean("shuffle_enabled", value).apply()
        }

    private var _repeatEnabled = mutableStateOf(prefs.getBoolean("repeat_enabled", false))
    var repeatEnabled: Boolean
        get() = _repeatEnabled.value
        set(value) {
            _repeatEnabled.value = value
            prefs.edit().putBoolean("repeat_enabled", value).apply()
        }

    var isOverlayDismissedByUser by mutableStateOf(false)
    var showSettingsPage by mutableStateOf(false)
    var showQueueSheet by mutableStateOf(false)
    var isLightMode by mutableStateOf(prefs.getBoolean("is_light_mode", true))
    var currentPalette by mutableStateOf(ThemePalettes.getById(prefs.getString("selected_palette_id", "white_candy") ?: "white_candy"))

    fun selectPalette(palette: ColorPalette) {
        currentPalette = palette
        prefs.edit().putString("selected_palette_id", palette.id).apply()
    }

    fun getLiquidGlassColors(theme: ColorPalette): List<Color> {
        return when (liquidGlassBgStyle) {
            LiquidGlassBgStyle.SUNSET -> listOf(
                theme.accent3, // Amber Glow
                theme.accent2, // Sunset Red/Orange
                theme.accent1  // Sunset Gold
            )
            LiquidGlassBgStyle.BLUE -> listOf(
                Color(0xFF1E3C72), // Indigo
                Color(0xFF0072FF), // Royal Blue
                Color(0xFF00C6FF)  // Ice Blue
            )
            LiquidGlassBgStyle.PINK -> listOf(
                Color(0xFF7000FF), // Violet
                Color(0xFFFF007F), // Neon Pink
                Color(0xFFFF758C)  // Rose Pink
            )
            LiquidGlassBgStyle.FOREST -> listOf(
                Color(0xFF0B4F30), // Forest Green
                Color(0xFF00F2FE), // Teal
                Color(0xFF00FF87)  // Neon Mint
            )
        }
    }



    private var _shakeToShuffleEnabled = mutableStateOf(
        prefs.getBoolean("shake_to_shuffle_enabled", false)
    )
    var shakeToShuffleEnabled: Boolean
        get() = _shakeToShuffleEnabled.value
        set(value) {
            _shakeToShuffleEnabled.value = value
            prefs.edit().putBoolean("shake_to_shuffle_enabled", value).apply()
        }

    private var _lyricsStyle = mutableStateOf(
        run {
            val saved = prefs.getString("lyrics_style", LyricsStyle.WORD_BY_WORD.name)
            try { LyricsStyle.valueOf(saved ?: LyricsStyle.WORD_BY_WORD.name) } catch (_: Exception) { LyricsStyle.WORD_BY_WORD }
        }
    )
    var lyricsStyle: LyricsStyle
        get() = _lyricsStyle.value
        set(value) {
            _lyricsStyle.value = value
            prefs.edit().putString("lyrics_style", value.name).apply()
        }

    var showLyricsSyncControls by mutableStateOf(false)
    var showSaveLyricsButton by mutableStateOf(false)
    var rawFetchedLyrics by mutableStateOf<String?>(null)
    var isStopped by mutableStateOf(true)

    private var _customPlaylists = mutableStateOf<List<CustomPlaylist>>(
        run {
            val saved = prefs.getString("custom_playlists", "") ?: ""
            if (saved.isEmpty()) emptyList()
            else {
                try {
                    val arr = org.json.JSONArray(saved)
                    buildList {
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            val idsArr = obj.optJSONArray("songIds")
                            val ids = buildList {
                                if (idsArr != null) {
                                    for (j in 0 until idsArr.length()) {
                                        add(idsArr.getString(j))
                                    }
                                }
                            }
                            add(CustomPlaylist(obj.getString("id"), obj.getString("name"), ids))
                        }
                    }
                } catch (_: Exception) {
                    // Legacy delimiter fallback for playlists saved by earlier versions
                    saved.split("|||").mapNotNull {
                        val parts = it.split(";;;")
                        if (parts.size == 3) {
                            CustomPlaylist(parts[0], parts[1], if (parts[2].isEmpty()) emptyList() else parts[2].split(","))
                        } else null
                    }
                }
            }
        }
    )
    var customPlaylists: List<CustomPlaylist>
        get() = _customPlaylists.value
        set(value) {
            _customPlaylists.value = value
            val arr = org.json.JSONArray()
            value.forEach { playlist ->
                val obj = org.json.JSONObject()
                obj.put("id", playlist.id)
                obj.put("name", playlist.name)
                val idsArr = org.json.JSONArray()
                playlist.songIds.forEach { idsArr.put(it) }
                obj.put("songIds", idsArr)
                arr.put(obj)
            }
            prefs.edit().putString("custom_playlists", arr.toString()).apply()
        }

    fun createPlaylist(name: String, songIds: List<String>) {
        val newPlaylist = CustomPlaylist(
            id = java.util.UUID.randomUUID().toString(),
            name = name.ifBlank { "My Playlist ${customPlaylists.size + 1}" },
            songIds = songIds
        )
        customPlaylists = customPlaylists + newPlaylist
    }

    fun deletePlaylist(id: String) {
        val deleted = customPlaylists.find { it.id == id }
        customPlaylists = customPlaylists.filter { it.id != id }
        if (playlistToEdit?.id == id) {
            playlistToEdit = null
            if (homeViewState == HomeViewState.EDIT_PLAYLIST) {
                homeViewState = HomeViewState.PLAYLISTS_OVERVIEW
            }
        }
        val matchesActive = (activeCategoryPlaylistId != null && activeCategoryPlaylistId == id) ||
            (activeCategoryPlaylistId == null && deleted != null && activeCategoryTitle == deleted.name)
        if (matchesActive) {
            activeCategoryPlaylistId = null
            activeCategoryList = emptyList()
            if (homeViewState == HomeViewState.CATEGORY_LIST) {
                homeViewState = HomeViewState.PLAYLISTS_OVERVIEW
            }
        }
    }

    var playlistToEdit by mutableStateOf<CustomPlaylist?>(null)

    fun updatePlaylistSongs(id: String, newSongIds: List<String>) {
        customPlaylists = customPlaylists.map {
            if (it.id == id) it.copy(songIds = newSongIds) else it
        }
        val editedPlaylist = customPlaylists.find { it.id == id }
        if (playlistToEdit?.id == id) {
            playlistToEdit = editedPlaylist
        }
        // If we are currently viewing this playlist in CategoryList, refresh while preserving order
        val matchesActive = (activeCategoryPlaylistId != null && activeCategoryPlaylistId == id) ||
            (activeCategoryPlaylistId == null && editedPlaylist != null && activeCategoryTitle == editedPlaylist.name)
        if (editedPlaylist != null && matchesActive) {
            val byId = playlist.associateBy { it.id }
            activeCategoryList = newSongIds.mapNotNull { byId[it] }
        }
    }
    var isAnalyzingVibes by mutableStateOf(false)
        private set
    var vibeStatusMessage by mutableStateOf<String?>(null)
        private set

    fun getSongsForVibe(vibe: SongVibe): List<Song> {
        return vibeBuckets[vibe].orEmpty()
    }

    private fun mergeVibeMetadata(analyzed: List<Song>): List<Song> {
        val analyzedById = analyzed.associateBy { it.id }
        return _playlist.value.map { live ->
            val meta = analyzedById[live.id] ?: return@map live
            live.copy(
                genre = meta.genre ?: live.genre,
                album = meta.album ?: live.album,
                durationMs = if (meta.durationMs > 0L) meta.durationMs else live.durationMs,
                vibeTag = meta.vibeTag ?: live.vibeTag
            )
        }
    }

    fun analyzeSongVibes(forceRefresh: Boolean = false) {
        val snapshot = _playlist.value
        if (snapshot.isEmpty() || isAnalyzingVibes) return
        isAnalyzingVibes = true
        viewModelScope.launch {
            val analyzed = VibeAnalyzer.analyzeLibrary(
                context = getApplication<Application>(),
                prefs = prefs,
                songs = snapshot,
                forceRefresh = forceRefresh
            )
            // Merge onto live playlist so concurrent favorite/playCount updates are never overwritten
            val merged = mergeVibeMetadata(analyzed)
            _playlist.value = merged
            refreshDerivedLists()
            val updatedCurrent = merged.find { it.id == currentSong.id }
            if (updatedCurrent != null) {
                currentSong = updatedCurrent
            }
            isAnalyzingVibes = false
        }
    }

    fun saveVibeAsPlaylist(vibe: SongVibe) {
        val songs = getSongsForVibe(vibe)
        if (songs.isEmpty()) {
            vibeStatusMessage = "No songs match ${vibe.shortLabel} yet"
            return
        }
        val playlistId = "auto_vibe_${vibe.id}"
        val songIds = songs.map { it.id }
        val existing = customPlaylists.find { it.id == playlistId }
        customPlaylists = if (existing != null) {
            customPlaylists.map { if (it.id == playlistId) it.copy(name = vibe.playlistTitle, songIds = songIds) else it }
        } else {
            customPlaylists + CustomPlaylist(id = playlistId, name = vibe.playlistTitle, songIds = songIds)
        }
        vibeStatusMessage = "Saved ${vibe.playlistTitle} (${songs.size} songs)"
    }

    fun generateAllVibePlaylists() {
        val snapshot = _playlist.value
        if (snapshot.isEmpty() || isAnalyzingVibes) return
        isAnalyzingVibes = true
        vibeStatusMessage = "Scanning local song vibes..."
        viewModelScope.launch {
            val rawAnalyzed = VibeAnalyzer.analyzeLibrary(
                context = getApplication<Application>(),
                prefs = prefs,
                songs = snapshot,
                forceRefresh = true
            )
            val analyzed = mergeVibeMetadata(rawAnalyzed)
            _playlist.value = analyzed
            refreshDerivedLists()
            val updatedCurrent = analyzed.find { it.id == currentSong.id }
            if (updatedCurrent != null) {
                currentSong = updatedCurrent
            }

            val generated = mutableListOf<CustomPlaylist>()

            // 1. Time-of-day Daily Vibe Mix (offline, instant)
            val timeVibe = VibeAnalyzer.getCurrentTimeVibe()
            val primaryTimeSongs = analyzed.filter { it.vibeTag == timeVibe.id }
            val fallbackTimeSongs = if (primaryTimeSongs.size >= 5) {
                primaryTimeSongs
            } else {
                (primaryTimeSongs + analyzed.sortedByDescending { it.isFavorite }.filter { it !in primaryTimeSongs })
                    .take(minOf(10, analyzed.size))
            }
            if (fallbackTimeSongs.isNotEmpty()) {
                generated.add(
                    CustomPlaylist(
                        id = "auto_vibe_daily",
                        name = VibeAnalyzer.getCurrentTimeMixTitle(),
                        songIds = fallbackTimeSongs.map { it.id }
                    )
                )
            }

            // 2. One playlist for every non-empty detected vibe
            for (vibe in SongVibe.entries) {
                val matching = analyzed.filter { it.vibeTag == vibe.id }
                if (matching.isNotEmpty()) {
                    generated.add(
                        CustomPlaylist(
                            id = "auto_vibe_${vibe.id}",
                            name = vibe.playlistTitle,
                            songIds = matching.map { it.id }
                        )
                    )
                }
            }

            // Replace old auto_vibe_* playlists while preserving user-created playlists intact
            val manualPlaylists = customPlaylists.filterNot { it.id.startsWith("auto_vibe_") }
            customPlaylists = generated + manualPlaylists
            isAnalyzingVibes = false
            vibeStatusMessage = "Created ${generated.size} offline vibe playlists"
        }
    }

    fun openVibeList(vibe: SongVibe) {
        val songs = getSongsForVibe(vibe)
        categoryOriginViewState = HomeViewState.PLAYLISTS_OVERVIEW
        activeCategoryPlaylistId = null
        activeCategoryTitle = vibe.playlistTitle
        activeCategoryList = songs
        homeViewState = HomeViewState.CATEGORY_LIST
    }

    fun clearVibeStatus() {
        vibeStatusMessage = null
    }

    private var _excludedFolders = mutableStateOf(
        prefs.getStringSet("excluded_folders", emptySet()) ?: emptySet()
    )
    val excludedFolders: Set<String> get() = _excludedFolders.value

    var allDetectedFolders by mutableStateOf<List<String>>(emptyList())
        private set

    fun addExcludedFolder(path: String) {
        val normalized = normalizePath(path)
        if (normalized.isNotBlank()) {
            val newSet = _excludedFolders.value + normalized
            _excludedFolders.value = newSet
            prefs.edit().putStringSet("excluded_folders", newSet).apply()
            loadSongsFromStorage(getApplication())
        }
    }

    fun removeExcludedFolder(path: String) {
        val normalized = normalizePath(path)
        val newSet = _excludedFolders.value - normalized
        _excludedFolders.value = newSet
        prefs.edit().putStringSet("excluded_folders", newSet).apply()
        loadSongsFromStorage(getApplication())
    }

    private fun normalizePath(path: String): String {
        return path.trim().removeSuffix("/")
    }



    private val artAccentCache = mutableMapOf<String, Color>()
    var artAccentVersion by mutableStateOf(0)
        private set

    fun requestArtworkAccent(song: Song) {
        if (song.contentUri == null && song.path == null && (song.albumId ?: 0L) <= 0L) return
        if (artAccentCache.containsKey(song.id)) return
        if (LocalArtworkCache.hasCheckedAccent(prefs, song.id)) {
            LocalArtworkCache.getCachedAccentInt(prefs, song.id)?.let { saved ->
                artAccentCache[song.id] = Color(saved)
                artAccentVersion++
            }
            return
        }
        viewModelScope.launch {
            val extracted = LocalArtworkCache.extractAndCacheAccent(
                context = getApplication<Application>(),
                prefs = prefs,
                song = song
            )
            if (extracted != null) {
                artAccentCache[song.id] = Color(extracted)
                artAccentVersion++
                if (currentSong.id == song.id) {
                    notifyServiceState()
                }
            }
        }
    }

    fun getSongAccentColor(song: Song): Color {
        // Read version state so Compose recomposes smoothly when a newly extracted cover color arrives
        val ignored = artAccentVersion
        if (ignored >= 0) {
            artAccentCache[song.id]?.let { return it }
            LocalArtworkCache.getCachedAccentInt(prefs, song.id)?.let { saved ->
                val color = Color(saved)
                artAccentCache[song.id] = color
                return color
            }
        }
        return getFallbackSongAccentColor(song)
    }

    fun getFallbackSongAccentColor(song: Song): Color {
        val defaultCoral = Color(0xFFEE6557)
        val defaultLime = Color(0xFFD3E382)
        val defaultYellow = Color(0xFFF5C754)
        
        return when (song.accentColor) {
            defaultCoral -> currentPalette.accent1
            defaultLime -> currentPalette.accent2
            defaultYellow -> currentPalette.accent3
            else -> {
                val hash = (song.title + song.artist).hashCode()
                val accents = listOf(currentPalette.accent1, currentPalette.accent2, currentPalette.accent3, currentPalette.accent4)
                val index = (hash and 0x7FFFFFFF) % accents.size
                accents[index]
            }
        }
    }

    fun toggleLightMode() {
        isLightMode = !isLightMode
        prefs.edit().putBoolean("is_light_mode", isLightMode).apply()
    }

    fun toggleFavorite(song: Song) {
        val newList = _playlist.value.toMutableList()
        val index = newList.indexOfFirst { it.id == song.id }
        if (index != -1) {
            // Always derive from the live playlist entry, never a potentially stale UI snapshot
            val live = newList[index]
            val updatedSong = live.copy(isFavorite = !live.isFavorite)
            newList[index] = updatedSong
            _playlist.value = newList
            refreshDerivedLists()
            saveSongStats(updatedSong)
            if (currentSong.id == song.id) {
                currentSong = updatedSong
            }
            if (currentPlaybackQueue.isNotEmpty()) {
                currentPlaybackQueue = currentPlaybackQueue.map { if (it.id == song.id) updatedSong else it }
            }
            if (activeCategoryTitle == "Your Favorites") {
                activeCategoryList = favoritesList
            } else if (activeCategoryList.any { it.id == song.id }) {
                activeCategoryList = activeCategoryList.map { if (it.id == song.id) updatedSong else it }
            }
        }
    }

    private var mediaPlayer: android.media.MediaPlayer? = null
    private var isMediaPrepared: Boolean = false
    private var playbackGeneration: Int = 0
    private var currentlyLoadedSongId: String? = null
    private var progressJob: Job? = null
    private var collapseJob: Job? = null
    private var lyricsJob: Job? = null
    private var isUiActive: Boolean = true

    fun setUiActive(active: Boolean) {
        if (isUiActive == active) return
        isUiActive = active
        if (!active) {
            progressJob?.cancel()
        } else if (isPlaying && isMediaPrepared) {
            startProgressTracker()
        }
    }

    var currentProgress by mutableStateOf(0f)
    var currentPlaybackQueue by mutableStateOf<List<Song>>(emptyList())

    init {
        MusicPlayerController.onTogglePlayPause = {
            togglePlayPause()
        }
        MusicPlayerController.onNextSong = {
            nextSong()
        }
        MusicPlayerController.onPreviousSong = {
            previousSong()
        }
        MusicPlayerController.onStop = {
            stopSong()
        }
        MusicPlayerController.getSongAccentColorInt = { song ->
            getSongAccentColor(song).toArgb()
        }
    }

    fun startForegroundService(context: android.content.Context) {
        val intent = android.content.Intent(context, MusicService::class.java).apply {
            action = MusicService.ACTION_START
            putExtra("songId", currentSong.id)
            putExtra("title", currentSong.title)
            putExtra("artist", currentSong.artist)
            putExtra("isPlaying", isPlaying)
            putExtra("accentColor", getSongAccentColor(currentSong).toArgb())
        }
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        } catch (_: Exception) {
            // Avoid ForegroundServiceStartNotAllowedException on Android 12+ background transitions
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun startFloatingService(context: android.content.Context) {
        // No-op: Floating bar removed
    }

    @Suppress("UNUSED_PARAMETER")
    fun stopFloatingService(context: android.content.Context) {
        // No-op: Floating bar removed
    }

    private fun notifyServiceState() {
        MusicPlayerController.onServiceStateChanged?.invoke(currentSong, isPlaying)
        MusicPlayerController.onOverlayStateChanged?.invoke(currentSong, isPlaying)
    }

    val currentTimeString: String
        get() {
            val mp = mediaPlayer ?: return "0:00"
            if (!isMediaPrepared) return "0:00"
            return try {
                val pos = mp.currentPosition.coerceAtLeast(0)
                val seconds = (pos / 1000) % 60
                val minutes = (pos / 1000) / 60
                String.format(java.util.Locale.US, "%d:%02d", minutes, seconds)
            } catch (_: Exception) {
                "0:00"
            }
        }

    val durationString: String
        get() {
            val mp = mediaPlayer ?: return "0:00"
            if (!isMediaPrepared) return "0:00"
            return try {
                val dur = mp.duration.coerceAtLeast(0)
                val seconds = (dur / 1000) % 60
                val minutes = (dur / 1000) / 60
                String.format(java.util.Locale.US, "%d:%02d", minutes, seconds)
            } catch (_: Exception) {
                "0:00"
            }
        }

    private val audioManager = application.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var audioFocusRequest: android.media.AudioFocusRequest? = null
    private var resumeOnFocusGain: Boolean = false
    
    private val audioFocusChangeListener = android.media.AudioManager.OnAudioFocusChangeListener { focusChange ->
        val action = {
            when (focusChange) {
                android.media.AudioManager.AUDIOFOCUS_LOSS -> {
                    resumeOnFocusGain = false
                    if (isPlaying) pauseForAudioFocus()
                    abandonAudioFocus()
                }
                android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    if (isPlaying) {
                        resumeOnFocusGain = true
                        pauseForAudioFocus()
                    }
                }
                android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                    try { mediaPlayer?.setVolume(0.2f, 0.2f) } catch (_: Exception) {}
                }
                android.media.AudioManager.AUDIOFOCUS_GAIN -> {
                    try { mediaPlayer?.setVolume(1.0f, 1.0f) } catch (_: Exception) {}
                    if (resumeOnFocusGain && !isPlaying && !isStopped) {
                        resumeOnFocusGain = false
                        togglePlayPause()
                    }
                }
            }
        }
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) action()
        else mainHandler.post(action)
    }

    private fun pauseForAudioFocus() {
        progressJob?.cancel()
        try {
            if (isMediaPrepared) {
                mediaPlayer?.pause()
            }
        } catch (_: Exception) {}
        isPlaying = false
        notifyServiceState()
    }

    private val becomingNoisyReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, intent: android.content.Intent) {
            if (intent.action == android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                if (isPlaying) {
                    togglePlayPause()
                }
            }
        }
    }
    
    init {
        val noisyFilter = android.content.IntentFilter(android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            androidx.core.content.ContextCompat.registerReceiver(
                application,
                becomingNoisyReceiver,
                noisyFilter,
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
            )
        } else {
            application.registerReceiver(becomingNoisyReceiver, noisyFilter)
        }

        // Run startup loading only after every delegated property and field is initialized
        _playlist.value = loadSongStats(_playlist.value)
        refreshDerivedLists()

        val audioPermission = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            android.Manifest.permission.READ_MEDIA_AUDIO
        } else {
            android.Manifest.permission.READ_EXTERNAL_STORAGE
        }
        val isAudioGranted = androidx.core.content.ContextCompat.checkSelfPermission(
            application,
            audioPermission
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (isAudioGranted) {
            loadSongsFromStorage(application)
        } else {
            analyzeSongVibes(forceRefresh = false)
        }
        fetchLyrics(currentSong)
    }

    private fun requestAudioFocus(): Boolean {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val audioAttributes = android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            val request = android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(audioAttributes)
                .setAcceptsDelayedFocusGain(true)
                .setOnAudioFocusChangeListener(audioFocusChangeListener, mainHandler)
                .build()
            audioFocusRequest = request
            audioManager.requestAudioFocus(request) == android.media.AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                audioFocusChangeListener,
                android.media.AudioManager.STREAM_MUSIC,
                android.media.AudioManager.AUDIOFOCUS_GAIN
            ) == android.media.AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    private fun abandonAudioFocus() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(audioFocusChangeListener)
        }
    }

    private fun releaseMediaPlayerSafely(stopIfPrepared: Boolean = false) {
        val mp = mediaPlayer
        mediaPlayer = null
        val wasPrepared = isMediaPrepared
        isMediaPrepared = false
        if (mp != null) {
            if (stopIfPrepared && wasPrepared) {
                try { mp.stop() } catch (_: Exception) {}
            }
            try { mp.release() } catch (_: Exception) {}
        }
    }

    fun playSong(song: Song) {
        isStopped = false
        isOverlayDismissedByUser = false
        resumeOnFocusGain = false
        currentlyLoadedSongId = song.id
        requestArtworkAccent(song)
        fetchLyrics(song)
        val gen = ++playbackGeneration
        if (song.contentUri != null || song.path != null) {
            try {
                progressJob?.cancel()
                releaseMediaPlayerSafely(stopIfPrepared = false)

                if (!requestAudioFocus()) {
                    isPlaying = false
                    notifyServiceState()
                    return
                }

                // Use prepareAsync so reading large audio files from slow microSD cards never freezes the UI thread
                val player = android.media.MediaPlayer()
                mediaPlayer = player
                player.setAudioAttributes(
                    android.media.AudioAttributes.Builder()
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                try {
                    player.setWakeMode(getApplication(), android.os.PowerManager.PARTIAL_WAKE_LOCK)
                } catch (_: Exception) {}
                player.setOnPreparedListener { mp ->
                    if (gen != playbackGeneration) {
                        try { mp.release() } catch (_: Exception) {}
                        return@setOnPreparedListener
                    }
                    isMediaPrepared = true
                    if (!isStopped) {
                        try {
                            mp.start()
                            isPlaying = true
                            startProgressTracker()
                        } catch (_: Exception) {
                            isMediaPrepared = false
                            isPlaying = false
                            abandonAudioFocus()
                        }
                        notifyServiceState()
                    }
                }
                player.setOnCompletionListener {
                    if (gen != playbackGeneration) return@setOnCompletionListener
                    if (repeatEnabled) {
                        val refreshed = recordSongPlay(_playlist.value.find { it.id == currentSong.id } ?: currentSong)
                        currentSong = refreshed
                        playSong(refreshed)
                    } else {
                        nextSong()
                    }
                }
                player.setOnErrorListener { mp, _, _ ->
                    if (gen == playbackGeneration) {
                        isMediaPrepared = false
                        isPlaying = false
                        try { mp.release() } catch (_: Exception) {}
                        mediaPlayer = null
                        abandonAudioFocus()
                        notifyServiceState()
                    }
                    true
                }
                if (song.contentUri != null) {
                    player.setDataSource(getApplication<Application>(), android.net.Uri.parse(song.contentUri))
                } else {
                    player.setDataSource(song.path)
                }
                currentProgress = 0f
                playbackPositionMs = 0L
                isPlaying = true
                player.prepareAsync()
            } catch (e: Exception) {
                e.printStackTrace()
                isPlaying = false
                releaseMediaPlayerSafely(stopIfPrepared = false)
                abandonAudioFocus()
            }
        } else {
            // Mock playback state fallback: release any previously active real MediaPlayer first
            progressJob?.cancel()
            releaseMediaPlayerSafely(stopIfPrepared = false)
            isPlaying = true
            currentProgress = 0.4f
            playbackPositionMs = 0L
        }
        notifyServiceState()
    }
    
    fun stopSong() {
        playbackGeneration++
        resumeOnFocusGain = false
        progressJob?.cancel()
        releaseMediaPlayerSafely(stopIfPrepared = true)
        currentlyLoadedSongId = null
        isPlaying = false
        isStopped = true
        currentProgress = 0f
        playbackPositionMs = 0L
        abandonAudioFocus()
        MusicPlayerController.onServiceStopped?.invoke()
    }

    fun togglePlayPause() {
        isOverlayDismissedByUser = false
        if (isPlaying) {
            progressJob?.cancel()
            try {
                if (isMediaPrepared) {
                    mediaPlayer?.pause()
                }
            } catch (_: Exception) {}
            isPlaying = false
            abandonAudioFocus()
        } else {
            if (mediaPlayer == null || !isMediaPrepared || currentlyLoadedSongId != currentSong.id) {
                playSong(currentSong)
            } else {
                if (!requestAudioFocus()) {
                    isPlaying = false
                    notifyServiceState()
                    return
                }
                try {
                    mediaPlayer?.start()
                    isPlaying = true
                    resumeOnFocusGain = false
                    startProgressTracker()
                } catch (_: Exception) {
                    playSong(currentSong)
                }
            }
        }
        notifyServiceState()
    }

    fun seekTo(progress: Float) {
        if (!isMediaPrepared) return
        mediaPlayer?.let { mp ->
            try {
                val dur = mp.duration
                if (dur > 0) {
                    val targetPosition = (progress.coerceIn(0f, 1f) * dur).roundToInt()
                    mp.seekTo(targetPosition)
                    currentProgress = progress.coerceIn(0f, 1f)
                    playbackPositionMs = targetPosition.toLong()
                }
            } catch (_: Exception) {}
        }
    }

    fun seekToPosition(positionMs: Long) {
        if (!isMediaPrepared) return
        mediaPlayer?.let { mp ->
            try {
                val dur = mp.duration
                if (dur > 0) {
                    val target = positionMs.coerceIn(0L, dur.toLong()).toInt()
                    mp.seekTo(target)
                    currentProgress = target.toFloat() / dur.toFloat()
                    playbackPositionMs = target.toLong()
                }
            } catch (_: Exception) {}
        }
    }

    private fun startProgressTracker() {
        progressJob?.cancel()
        progressJob = viewModelScope.launch {
            while (isActive && isPlaying && isUiActive) {
                mediaPlayer?.let { mp ->
                    if (isMediaPrepared) {
                        try {
                            if (mp.isPlaying && mp.duration > 0) {
                                currentProgress = (mp.currentPosition.toFloat() / mp.duration.toFloat()).coerceIn(0f, 1f)
                                playbackPositionMs = mp.currentPosition.toLong().coerceAtLeast(0L)
                            }
                        } catch (_: Exception) {}
                    }
                }
                // Adaptive polling keeps lyrics smooth while saving CPU/UI churn on Helio G35
                val intervalMs = if (currentAppScreen == AppScreen.LYRICS) 120L else 500L
                delay(intervalMs)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        try {
            getApplication<Application>().unregisterReceiver(becomingNoisyReceiver)
        } catch (e: Exception) {}
        progressJob?.cancel()
        collapseJob?.cancel()
        lyricsJob?.cancel()
        MusicPlayerController.onTogglePlayPause = null
        MusicPlayerController.onNextSong = null
        MusicPlayerController.onPreviousSong = null
        MusicPlayerController.onStop = null
        MusicPlayerController.getSongAccentColorInt = null
        releaseMediaPlayerSafely(stopIfPrepared = false)
        abandonAudioFocus()
    }

    fun getActiveQueue(): List<Song> {
        return if (currentPlaybackQueue.isNotEmpty()) currentPlaybackQueue else playlist
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val mutable = getActiveQueue().toMutableList()
        if (fromIndex !in mutable.indices || toIndex !in mutable.indices || fromIndex == toIndex) return
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        currentPlaybackQueue = mutable
    }

    fun removeFromQueue(index: Int) {
        val mutable = getActiveQueue().toMutableList()
        if (index !in mutable.indices) return
        val removed = mutable.removeAt(index)
        if (mutable.isEmpty()) {
            currentPlaybackQueue = emptyList()
            stopSong()
            return
        }
        currentPlaybackQueue = mutable
        val removedLastCopyOfCurrent = (removed.id == currentSong.id) && mutable.none { it.id == currentSong.id }
        if (removedLastCopyOfCurrent) {
            val next = mutable[index.coerceAtMost(mutable.lastIndex)]
            if (isPlaying) {
                val updated = recordSongPlay(next)
                currentSong = updated
                playSong(updated)
            } else {
                currentSong = next
                fetchLyrics(next)
            }
        }
    }

    fun resetQueueToLibrary() {
        currentPlaybackQueue = playlist
    }

    private fun recordSongPlay(song: Song): Song {
        val newList = _playlist.value.toMutableList()
        val index = newList.indexOfFirst { it.id == song.id }
        val base = if (index != -1) newList[index] else song
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val updated = base.copy(
            playCount = base.playCount + 1,
            morningPlayCount = if (hour in 5..11) base.morningPlayCount + 1 else base.morningPlayCount,
            afternoonPlayCount = if (hour in 12..16) base.afternoonPlayCount + 1 else base.afternoonPlayCount
        )
        if (index != -1) {
            newList[index] = updated
            _playlist.value = newList
            refreshDerivedLists()
            saveSongStats(updated)
        }
        if (currentPlaybackQueue.isNotEmpty()) {
            currentPlaybackQueue = currentPlaybackQueue.map { if (it.id == updated.id) updated else it }
        }
        if (activeCategoryList.any { it.id == updated.id }) {
            activeCategoryList = activeCategoryList.map { if (it.id == updated.id) updated else it }
        }
        return updated
    }

    fun nextSong() {
        val activeQueue = if (currentPlaybackQueue.isNotEmpty()) currentPlaybackQueue else playlist
        if (activeQueue.isEmpty()) return
        val target = if (shuffleEnabled && activeQueue.size > 1) {
            val candidates = activeQueue.filter { it.id != currentSong.id }
            candidates.randomOrNull() ?: activeQueue.first()
        } else {
            val currentIndex = activeQueue.indexOfFirst { it.id == currentSong.id }
            if (currentIndex in activeQueue.indices && currentIndex < activeQueue.size - 1) {
                activeQueue[currentIndex + 1]
            } else {
                activeQueue[0] // Loop back to start
            }
        }
        val updated = recordSongPlay(target)
        currentSong = updated
        playSong(updated)
    }

    fun previousSong() {
        val activeQueue = if (currentPlaybackQueue.isNotEmpty()) currentPlaybackQueue else playlist
        if (activeQueue.isEmpty()) return
        // Restart current track if past 3 seconds (standard music player behavior)
        if (isMediaPrepared && playbackPositionMs > 3000L) {
            seekToPosition(0L)
            return
        }
        val target = if (shuffleEnabled && activeQueue.size > 1) {
            val candidates = activeQueue.filter { it.id != currentSong.id }
            candidates.randomOrNull() ?: activeQueue.first()
        } else {
            val currentIndex = activeQueue.indexOfFirst { it.id == currentSong.id }
            if (currentIndex in activeQueue.indices && currentIndex > 0) {
                activeQueue[currentIndex - 1]
            } else {
                activeQueue[activeQueue.size - 1] // Wrap around to end
            }
        }
        val updated = recordSongPlay(target)
        currentSong = updated
        playSong(updated)
    }

    fun selectSong(song: Song, contextQueue: List<Song>? = null) {
        if (contextQueue != null && contextQueue.isNotEmpty()) {
            currentPlaybackQueue = contextQueue
        } else if (currentPlaybackQueue.isEmpty()) {
            currentPlaybackQueue = playlist
        }
        val wasAlreadyPlaying = (currentSong.id == song.id && isPlaying)
        isCapsuleInitialized = true
        if (!wasAlreadyPlaying) {
            val updatedSong = recordSongPlay(song)
            currentSong = updatedSong
            playSong(updatedSong)
        } else {
            val latest = _playlist.value.find { it.id == song.id } ?: song
            currentSong = latest
            notifyServiceState()
        }
    }

    fun expandCapsule() {
        isCapsuleExpanded = true
        resetCollapseTimer()
    }

    fun collapseCapsule() {
        isCapsuleExpanded = false
        collapseJob?.cancel()
    }

    fun resetCollapseTimer() {
        if (!isCapsuleExpanded) return
        collapseJob?.cancel()
        collapseJob = viewModelScope.launch {
            delay(5000)
            isCapsuleExpanded = false
        }
    }

    // Dynamic MediaStore Audio scanner compatible with Android 10 (API 29) Scoped Storage
    fun loadSongsFromStorage(context: android.content.Context) {
        val excludedSnapshot = _excludedFolders.value.toSet()
        val appContext = context.applicationContext
        viewModelScope.launch(Dispatchers.IO) {
            val songList = mutableListOf<Song>()
            val foldersSet = mutableSetOf<String>()
            var querySucceeded = false
            val uri = android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            val isAndroid10OrNewer = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q
            val projection = buildList {
                add(android.provider.MediaStore.Audio.Media._ID)
                add(android.provider.MediaStore.Audio.Media.TITLE)
                add(android.provider.MediaStore.Audio.Media.ARTIST)
                add(android.provider.MediaStore.Audio.Media.ALBUM)
                add(android.provider.MediaStore.Audio.Media.ALBUM_ID)
                add(android.provider.MediaStore.Audio.Media.DURATION)
                if (isAndroid10OrNewer) {
                    add(android.provider.MediaStore.Audio.Media.RELATIVE_PATH)
                }
                add(android.provider.MediaStore.Audio.Media.DATA)
            }.toTypedArray()
            val selection = "${android.provider.MediaStore.Audio.Media.IS_MUSIC} != 0"
            val sortOrder = "${android.provider.MediaStore.Audio.Media.TITLE} ASC"

            try {
                appContext.contentResolver.query(uri, projection, selection, null, sortOrder)?.use { cursor ->
                    querySucceeded = true
                    val idColumn = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Audio.Media._ID)
                    val titleColumn = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Audio.Media.TITLE)
                    val artistColumn = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Audio.Media.ARTIST)
                    val albumColumn = cursor.getColumnIndex(android.provider.MediaStore.Audio.Media.ALBUM)
                    val albumIdColumn = cursor.getColumnIndex(android.provider.MediaStore.Audio.Media.ALBUM_ID)
                    val durationColumn = cursor.getColumnIndex(android.provider.MediaStore.Audio.Media.DURATION)
                    val relativePathColumn = if (isAndroid10OrNewer) {
                        cursor.getColumnIndex(android.provider.MediaStore.Audio.Media.RELATIVE_PATH)
                    } else -1
                    val dataColumn = cursor.getColumnIndex(android.provider.MediaStore.Audio.Media.DATA)

                    while (cursor.moveToNext()) {
                        val rawId = cursor.getLong(idColumn)
                        val id = rawId.toString()
                        val contentUri = android.content.ContentUris.withAppendedId(uri, rawId).toString()
                        val rawTitle = cursor.getString(titleColumn)?.trim()
                        val title = if (rawTitle.isNullOrBlank() || rawTitle.equals("<unknown>", ignoreCase = true)) "Unknown Title" else rawTitle
                        val rawArtist = cursor.getString(artistColumn)?.trim()
                        val artist = if (rawArtist.isNullOrBlank() || rawArtist.equals("<unknown>", ignoreCase = true)) "Unknown Artist" else rawArtist
                        val rawAlbum = if (albumColumn >= 0) cursor.getString(albumColumn)?.trim() else null
                        val album = rawAlbum?.takeUnless { it.isBlank() || it.equals("<unknown>", ignoreCase = true) }
                        val albumId = if (albumIdColumn >= 0 && !cursor.isNull(albumIdColumn)) cursor.getLong(albumIdColumn) else null
                        val durationMs = if (durationColumn >= 0) cursor.getLong(durationColumn) else 0L
                        val path = if (dataColumn >= 0) cursor.getString(dataColumn) else null
                        val relativePath = if (relativePathColumn >= 0) cursor.getString(relativePathColumn) else null

                        // Prefer RELATIVE_PATH on Android 10+ for Scoped Storage folder grouping/exclusion
                        val folderPath = when {
                            !relativePath.isNullOrBlank() -> relativePath.trim().removeSuffix("/")
                            !path.isNullOrBlank() -> java.io.File(path).parentFile?.absolutePath?.trim()?.removeSuffix("/")
                            else -> null
                        }

                        if (!folderPath.isNullOrBlank()) {
                            foldersSet.add(folderPath)
                            val isExcluded = excludedSnapshot.any { excluded ->
                                folderPath == excluded || folderPath.startsWith("$excluded/")
                            }
                            if (isExcluded) {
                                continue
                            }
                        }

                        val accentColor = generatePremiumAccentColor(title, artist)

                        songList.add(
                            Song(
                                id = id,
                                title = title,
                                artist = artist,
                                path = path,
                                contentUri = contentUri,
                                accentColor = accentColor,
                                album = album,
                                albumId = albumId,
                                folderName = folderPath,
                                durationMs = durationMs
                            )
                        )
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
            }

            withContext(Dispatchers.Main) {
                allDetectedFolders = foldersSet.toList().sorted()
                if (querySucceeded && (songList.isNotEmpty() || excludedSnapshot.isNotEmpty())) {
                    val statsLoadedList = loadSongStats(songList)
                    _playlist.value = statsLoadedList
                    refreshDerivedLists()
                    val byId = statsLoadedList.associateBy { it.id }
                    if (currentPlaybackQueue.isNotEmpty()) {
                        currentPlaybackQueue = currentPlaybackQueue.mapNotNull { byId[it.id] }
                    }
                    when (activeCategoryTitle) {
                        "All Songs" -> activeCategoryList = statsLoadedList
                        "Your Favorites" -> activeCategoryList = favoritesList
                        "Top Artists" -> activeCategoryList = artistsList
                        else -> if (activeCategoryList.isNotEmpty()) {
                            activeCategoryList = activeCategoryList.mapNotNull { byId[it.id] }
                        }
                    }
                    val matchingCurrent = byId[currentSong.id]
                    if (matchingCurrent != null) {
                        currentSong = matchingCurrent
                    } else if (!isPlaying && statsLoadedList.isNotEmpty()) {
                        currentSong = statsLoadedList[0]
                        fetchLyrics(currentSong)
                    }
                    if (statsLoadedList.isNotEmpty()) {
                        requestArtworkAccent(currentSong)
                        analyzeSongVibes(forceRefresh = false)
                    }
                }
            }
        }
    }

    private fun generatePremiumAccentColor(title: String, artist: String): Color {
        val hash = (title + artist).hashCode()
        val curatedColors = listOf(
            Color(0xFFD3E382),
            Color(0xFFF5C754),
            Color(0xFFEE6557)
        )
        val index = (hash and 0x7FFFFFFF) % curatedColors.size
        return curatedColors[index]
    }

    private fun getOfflineLyricsFile(song: Song): java.io.File {
        val dir = java.io.File(getApplication<android.app.Application>().filesDir, "lyrics")
        if (!dir.exists()) dir.mkdirs()
        val cleaned = song.id.replace(Regex("[^a-zA-Z0-9_-]"), "")
        val safeId = cleaned.ifBlank { (song.id.hashCode() and 0x7FFFFFFF).toString(16) }
        val candidate = java.io.File(dir, "$safeId.lrc")
        val canonicalDir = dir.canonicalPath + java.io.File.separator
        if (!candidate.canonicalPath.startsWith(canonicalDir)) {
            return java.io.File(dir, "${(song.id.hashCode() and 0x7FFFFFFF).toString(16)}.lrc")
        }
        return candidate
    }

    private fun getSidecarLyricsFile(song: Song): java.io.File? {
        val rawPath = song.path ?: return null
        val dotIndex = rawPath.lastIndexOf('.')
        val basePath = if (dotIndex > 0) rawPath.substring(0, dotIndex) else rawPath
        val sidecar = java.io.File("$basePath.lrc")
        return if (sidecar.exists() && sidecar.canRead()) sidecar else null
    }

    fun saveLyricsOffline(song: Song) {
        val raw = rawFetchedLyrics ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val file = getOfflineLyricsFile(song)
                file.writeText(raw)
                withContext(Dispatchers.Main) {
                    showSaveLyricsButton = false
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun updateLyricsOffset(song: Song, offsetMs: Long) {
        lyricsOffsetMs = offsetMs
        prefs.edit().putLong("lyrics_offset_${song.id}", offsetMs).apply()
    }

    // 100% offline lyrics loader: checks app cache first, then sidecar .lrc next to the audio file (internal or microSD)
    fun fetchLyrics(song: Song) {
        lyricsJob?.cancel()
        lyricsText = null
        syncedLyricsList = emptyList()
        lyricsOffsetMs = prefs.getLong("lyrics_offset_${song.id}", 0L)
        isLyricsLoading = true
        showSaveLyricsButton = false
        rawFetchedLyrics = null
        
        val requestedSongId = song.id
        lyricsJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val cachedFile = getOfflineLyricsFile(song)
                val targetFile = when {
                    cachedFile.exists() && cachedFile.canRead() -> cachedFile
                    else -> getSidecarLyricsFile(song)
                }

                if (targetFile != null) {
                    val content = targetFile.readText()
                    val parsed = parseLrc(content)
                    withContext(Dispatchers.Main) {
                        if (!isActive || currentSong.id != requestedSongId) return@withContext
                        if (parsed.isNotEmpty()) {
                            syncedLyricsList = parsed
                        } else if (content.isNotBlank()) {
                            lyricsText = content
                        } else {
                            lyricsText = "No lyrics found."
                        }
                        isLyricsLoading = false
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        if (!isActive || currentSong.id != requestedSongId) return@withContext
                        lyricsText = "No lyrics found."
                        isLyricsLoading = false
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    if (!isActive || currentSong.id != requestedSongId) return@withContext
                    lyricsText = "No lyrics found."
                    isLyricsLoading = false
                }
            }
        }
    }

    internal fun parseLrc(lrcText: String): List<LyricLine> {
        val lines = lrcText.split("\n")
        val result = mutableListOf<LyricLine>()
        val timeRegex = Regex("\\[(\\d+):(\\d+)(?:[.:](\\d+))?\\]")

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue

            val matches = timeRegex.findAll(trimmed).toList()
            if (matches.isEmpty()) continue

            var textIndex = 0
            for (match in matches) {
                textIndex = maxOf(textIndex, match.range.last + 1)
            }
            val lyricText = trimmed.substring(textIndex).trim()

            for (match in matches) {
                val min = match.groupValues[1].toLongOrNull() ?: 0L
                val sec = match.groupValues[2].toLongOrNull() ?: 0L
                val msStr = match.groupValues.getOrNull(3) ?: "00"
                val ms = when (msStr.length) {
                    1 -> msStr.toLongOrNull()?.times(100) ?: 0L
                    2 -> msStr.toLongOrNull()?.times(10) ?: 0L
                    else -> msStr.take(3).toLongOrNull() ?: 0L
                }
                val timeMs = (min * 60 + sec) * 1000 + ms
                result.add(LyricLine(timeMs, lyricText))
            }
        }
        return result.sortedBy { it.timeMs }
    }

    fun hasSavedLyrics(song: Song = currentSong): Boolean {
        val file = getOfflineLyricsFile(song)
        return file.exists() && file.canRead()
    }

    fun deleteSavedLyrics() {
        val file = getOfflineLyricsFile(currentSong)
        if (file.exists()) {
            file.delete()
        }
        fetchLyrics(currentSong)
    }

    suspend fun generateShareBitmap(
        context: Context,
        lines: List<String>,
        bgColor1: Color,
        bgColor2: Color,
        aspectRatio: Int,
        fontId: Int,
        lyricsFontSize: Float = 72f
    ): android.graphics.Bitmap? = withContext(Dispatchers.IO) {
        if (lines.isEmpty()) return@withContext null
        
        try {
            // Downscale share bitmap on low-RAM devices (<= 3 GB RAM) to prevent OOM crashes
            val baseShort = if (isLowRamDevice) 720 else 1080
            val baseLong = if (isLowRamDevice) 1280 else 1920
            val scaleFactor = baseShort / 1080f

            val width = when (aspectRatio) {
                2 -> baseLong // 16:9
                else -> baseShort // 1:1 or 9:16
            }
            val height = when (aspectRatio) {
                1 -> baseLong // 9:16
                else -> baseShort // 1:1 or 16:9
            }
            
            val bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bitmap)
            
            val bgPaint = android.graphics.Paint().apply {
                if (bgColor1 == bgColor2) {
                    color = bgColor1.toArgb()
                } else {
                    shader = android.graphics.LinearGradient(
                        0f, 0f, 0f, height.toFloat(),
                        bgColor1.toArgb(),
                        bgColor2.toArgb(),
                        android.graphics.Shader.TileMode.CLAMP
                    )
                }
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

            // 3. Draw Artwork (recycle intermediates immediately for 2 GB RAM safety)
            val artSize = 150f * scaleFactor
            val pad = 60f * scaleFactor
            val artPaint = android.graphics.Paint().apply {
                color = android.graphics.Color.DKGRAY
                isAntiAlias = true
            }
            
            val resId = currentSong.artworkRes
            val artRect = android.graphics.RectF(pad, pad, pad + artSize, pad + artSize)
            if (resId != null) {
                val rawBitmap = android.graphics.BitmapFactory.decodeResource(context.resources, resId)
                if (rawBitmap != null) {
                    val scaledBitmap = android.graphics.Bitmap.createScaledBitmap(rawBitmap, artSize.toInt(), artSize.toInt(), true)
                    if (scaledBitmap !== rawBitmap) rawBitmap.recycle()
                    val shader = android.graphics.BitmapShader(scaledBitmap, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP)
                    artPaint.shader = shader
                    canvas.drawRoundRect(artRect, 24f * scaleFactor, 24f * scaleFactor, artPaint)
                    scaledBitmap.recycle()
                }
            } else {
                val localArt = LocalArtworkCache.loadBitmapBlocking(context, currentSong, LocalArtworkCache.BUCKET_THUMB_PX)
                if (localArt != null && !localArt.isRecycled) {
                    val scaledBitmap = android.graphics.Bitmap.createScaledBitmap(localArt, artSize.toInt(), artSize.toInt(), true)
                    val shader = android.graphics.BitmapShader(scaledBitmap, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP)
                    artPaint.shader = shader
                    canvas.drawRoundRect(artRect, 24f * scaleFactor, 24f * scaleFactor, artPaint)
                    if (scaledBitmap !== localArt) scaledBitmap.recycle()
                } else {
                    artPaint.color = getSongAccentColor(currentSong).toArgb()
                    canvas.drawRoundRect(artRect, 24f * scaleFactor, 24f * scaleFactor, artPaint)
                }
            }
            
            // 4. Draw Song Title and Artist
            val selectedTypeface = when (fontId) {
                1 -> androidx.core.content.res.ResourcesCompat.getFont(context, R.font.writer) ?: android.graphics.Typeface.SERIF
                2 -> androidx.core.content.res.ResourcesCompat.getFont(context, R.font.korvich_slam) ?: android.graphics.Typeface.DEFAULT_BOLD
                else -> android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            }
            
            val textPaint = android.text.TextPaint().apply {
                color = android.graphics.Color.WHITE
                textSize = 48f * scaleFactor
                isAntiAlias = true
                typeface = selectedTypeface
            }
            
            val textStartX = pad + artSize + (40f * scaleFactor)
            val maxTextWidth = width - textStartX - pad
            val ellipsizedTitle = android.text.TextUtils.ellipsize(
                currentSong.title,
                textPaint,
                maxTextWidth,
                android.text.TextUtils.TruncateAt.END
            ).toString()
            
            canvas.drawText(ellipsizedTitle, textStartX, 110f * scaleFactor, textPaint)
            
            val artistPaint = android.text.TextPaint().apply {
                color = android.graphics.Color.LTGRAY
                textSize = 36f * scaleFactor
                isAntiAlias = true
                typeface = selectedTypeface
            }
            
            val ellipsizedArtist = android.text.TextUtils.ellipsize(
                currentSong.artist,
                artistPaint,
                maxTextWidth,
                android.text.TextUtils.TruncateAt.END
            ).toString()
            
            canvas.drawText(ellipsizedArtist, textStartX, 170f * scaleFactor, artistPaint)
            
            // 5. Draw Lyrics using StaticLayout
            val lyricsText = lines.joinToString("\n")
            val lyricsTextPaint = android.text.TextPaint().apply {
                color = android.graphics.Color.WHITE
                textSize = lyricsFontSize * scaleFactor
                isAntiAlias = true
                typeface = selectedTypeface
            }
            
            val lyricsTextWidth = (width - (pad * 2)).toInt().coerceAtLeast(1)
            val staticLayout = android.text.StaticLayout.Builder.obtain(
                lyricsText, 0, lyricsText.length, lyricsTextPaint, lyricsTextWidth
            ).setAlignment(android.text.Layout.Alignment.ALIGN_NORMAL).build()
            
            val textHeight = staticLayout.height
            val startY = (height - textHeight) / 2f
            
            canvas.save()
            canvas.translate(pad, startY)
            staticLayout.draw(canvas)
            canvas.restore()
            
            return@withContext bitmap
        } catch (t: Throwable) {
            t.printStackTrace()
            return@withContext null
        }
    }

    fun exportSharedBitmap(context: Context, bitmap: android.graphics.Bitmap, recycleAfterExport: Boolean = false) {
        val appContext = context.applicationContext
        viewModelScope.launch(Dispatchers.IO) {
            try {
                // Save Bitmap to Cache and clear old exports to preserve limited 32 GB device storage
                val imagesDir = java.io.File(appContext.cacheDir, "images")
                if (!imagesDir.exists()) imagesDir.mkdirs()
                imagesDir.listFiles()?.forEach { oldFile ->
                    if (oldFile.name.startsWith("shared_lyrics_")) {
                        oldFile.delete()
                    }
                }
                val imageFile = java.io.File(imagesDir, "shared_lyrics_${System.currentTimeMillis()}.png")
                
                java.io.FileOutputStream(imageFile).use { outputStream ->
                    bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 95, outputStream)
                    outputStream.flush()
                }
                
                // 7. Fire Intent
                val uri = androidx.core.content.FileProvider.getUriForFile(
                    appContext,
                    "${appContext.packageName}.fileprovider",
                    imageFile
                )
                
                val shareIntent = android.content.Intent().apply {
                    action = android.content.Intent.ACTION_SEND
                    putExtra(android.content.Intent.EXTRA_STREAM, uri)
                    type = "image/png"
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                
                val chooser = android.content.Intent.createChooser(shareIntent, "Share lyrics to...")
                chooser.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                withContext(Dispatchers.Main) {
                    appContext.startActivity(chooser)
                }
                
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(appContext, "Error sharing: ${e.message}", android.widget.Toast.LENGTH_LONG).show()
                }
            } finally {
                if (recycleAfterExport && !bitmap.isRecycled) {
                    bitmap.recycle()
                }
            }
        }
    }
}

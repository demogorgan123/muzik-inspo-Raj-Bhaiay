package com.example

import android.content.Context
import android.content.SharedPreferences
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale

/**
 * 100% offline, low-RAM song vibe classifier tailored for Helio G35 / 2 GB RAM / Android 10.
 * Reads embedded audio tags (genre, duration, album, year) via MediaMetadataRetriever with
 * persistent SharedPreferences caching so repeat scans are instantaneous.
 */
object VibeAnalyzer {

    private const val CACHE_PREFIX = "vibe_meta_"

    private val chillKeywords = listOf(
        "chill", "lofi", "lo-fi", "calm", "soft", "breeze", "rain", "sunday", "coffee",
        "sunset", "ocean", "warm", "cozy", "vibe", "smooth", "easy", "dream", "float",
        "slow", "beach", "mellow", "cloud", "reggae", "dub", "bossa", "downtempo"
    )

    private val hypeKeywords = listOf(
        "hype", "workout", "gym", "run", "power", "rage", "trap", "drill", "phonk",
        "rap", "hip-hop", "hip hop", "bass", "party", "club", "lit", "fire", "beast",
        "hard", "energy", "jump", "turn up", "banger", "metal", "punk", "electronic",
        "edm", "house", "techno", "dubstep", "dnb", "survival", "dark fantasy", "anthem",
        "pump", "fast", "remix", "drop"
    )

    private val lateNightKeywords = listOf(
        "sad", "night", "midnight", "alone", "miss", "cry", "tears", "hurt", "heartbreak",
        "broken", "glimpse", "shadow", "dark", "ghost", "fade", "lost", "rainy", "empty",
        "sleep", "late", "3am", "2am", "blue", "melancholy", "after hours", "emo", "soul",
        "lonely", "pain", "goodbye", "memory", "memories", "slowed", "reverb", "dusk"
    )

    private val upbeatKeywords = listOf(
        "happy", "pop", "dance", "summer", "sun", "smile", "joy", "love", "friends",
        "all my friends", "good", "feel", "bright", "party", "disco", "funk", "groove",
        "shine", "golden", "celebrate", "sweet", "candy", "fun", "k-pop", "kpop",
        "afro", "afrobeats", "latin", "salsa", "indie pop", "morning", "plan", "god's plan",
        "upbeat", "cheer", "alive", "star", "neon"
    )

    private val focusKeywords = listOf(
        "focus", "study", "instrumental", "piano", "ambient", "classical", "acoustic",
        "meditation", "zen", "reading", "work", "deep", "soundtrack", "score", "ost",
        "cinematic", "orchestra", "violin", "cello", "flute", "guitar", "jazz", "binaural",
        "sleepy", "peace", "silence", "nature", "minimal", "synth", "space", "coding"
    )

    private val nostalgiaKeywords = listOf(
        "classic", "retro", "old", "oldies", "vintage", "80s", "90s", "70s", "throwback",
        "drive", "road", "highway", "rock", "alt", "alternative", "indie", "folk",
        "country", "blues", "r&b", "rnb", "motown", "ballad", "leather", "tuscan",
        "legends", "greatest", "gold", "memories", "forever", "acoustic", "timeless", "car"
    )

    private val chillRegexes = chillKeywords.map(::buildKeywordRegex)
    private val hypeRegexes = hypeKeywords.map(::buildKeywordRegex)
    private val lateNightRegexes = lateNightKeywords.map(::buildKeywordRegex)
    private val upbeatRegexes = upbeatKeywords.map(::buildKeywordRegex)
    private val focusRegexes = focusKeywords.map(::buildKeywordRegex)
    private val nostalgiaRegexes = nostalgiaKeywords.map(::buildKeywordRegex)

    private fun buildKeywordRegex(keyword: String): Pair<Regex, Int> {
        val weight = if (keyword.contains(' ') || keyword.length >= 6) 3 else 2
        val escaped = Regex.escape(keyword)
        val prefix = if (keyword.first().isLetterOrDigit()) "\\b" else ""
        val suffix = if (keyword.last().isLetterOrDigit()) "\\b" else ""
        return Regex("$prefix$escaped$suffix") to weight
    }

    data class CachedMeta(
        val genre: String,
        val album: String,
        val year: Int,
        val durationMs: Long
    )

    suspend fun analyzeLibrary(
        context: Context,
        prefs: SharedPreferences,
        songs: List<Song>,
        forceRefresh: Boolean = false
    ): List<Song> = withContext(Dispatchers.IO) {
        val editor = prefs.edit()
        var hasWrites = false
        val results = songs.mapIndexed { index, song ->
            if (index > 0 && index % 12 == 0) {
                kotlinx.coroutines.yield()
            }
            val cached = if (!forceRefresh) loadCachedMeta(prefs, song.id) else null
            val meta = cached ?: extractMetaSafely(context, song).also { extracted ->
                val cleanGenre = extracted.genre.replace("||", " ")
                val cleanAlbum = extracted.album.replace("||", " ")
                editor.putString(
                    "$CACHE_PREFIX${song.id}",
                    "$cleanGenre||$cleanAlbum||${extracted.year}||${extracted.durationMs}"
                )
                hasWrites = true
            }
            val effectiveGenre = song.genre?.takeIf { it.isNotBlank() } ?: meta.genre.ifBlank { null }
            val effectiveAlbum = song.album?.takeIf { it.isNotBlank() } ?: meta.album.ifBlank { null }
            val effectiveDuration = if (song.durationMs > 0L) song.durationMs else meta.durationMs
            val vibe = classifySong(
                song = song.copy(
                    genre = effectiveGenre,
                    album = effectiveAlbum,
                    durationMs = effectiveDuration
                ),
                year = meta.year
            )
            song.copy(
                genre = effectiveGenre,
                album = effectiveAlbum,
                durationMs = effectiveDuration,
                vibeTag = vibe.id
            )
        }
        if (hasWrites) {
            editor.apply()
        }
        results
    }

    private fun extractMetaSafely(context: Context, song: Song): CachedMeta {
        // Skip retriever for built-in sample entries without storage URI/path
        if (song.contentUri == null && song.path == null) {
            return CachedMeta(
                genre = song.categories.joinToString(" "),
                album = song.album ?: "",
                year = parseYear(song.releaseDate),
                durationMs = song.durationMs
            )
        }

        val retriever = MediaMetadataRetriever()
        return try {
            if (song.contentUri != null) {
                retriever.setDataSource(context, Uri.parse(song.contentUri))
            } else if (song.path != null) {
                retriever.setDataSource(song.path)
            }
            val genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)?.trim().orEmpty()
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.trim().orEmpty()
            val yearStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)?.trim().orEmpty()
            val durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.trim().orEmpty()
            CachedMeta(
                genre = genre,
                album = album,
                year = parseYear(yearStr),
                durationMs = durationStr.toLongOrNull() ?: song.durationMs
            )
        } catch (_: Exception) {
            CachedMeta(
                genre = song.genre.orEmpty(),
                album = song.album.orEmpty(),
                year = parseYear(song.releaseDate),
                durationMs = song.durationMs
            )
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {}
        }
    }

    private fun loadCachedMeta(prefs: SharedPreferences, songId: String): CachedMeta? {
        val raw = prefs.getString("$CACHE_PREFIX$songId", null) ?: return null
        val parts = raw.split("||")
        if (parts.size != 4) return null
        return CachedMeta(
            genre = parts[0],
            album = parts[1],
            year = parts[2].toIntOrNull() ?: 0,
            durationMs = parts[3].toLongOrNull() ?: 0L
        )
    }

    private fun parseYear(raw: String?): Int {
        if (raw.isNullOrBlank()) return 0
        val match = Regex("(19|20)\\d{2}").find(raw)
        return match?.value?.toIntOrNull() ?: 0
    }

    fun classifySong(song: Song, year: Int = parseYear(song.releaseDate)): SongVibe {
        val textBlob = buildString {
            append(song.title).append(' ')
            append(song.artist).append(' ')
            append(song.album.orEmpty()).append(' ')
            append(song.genre.orEmpty()).append(' ')
            append(song.folderName.orEmpty()).append(' ')
            append(song.categories.joinToString(" "))
        }.lowercase(Locale.US)

        val scores = mutableMapOf(
            SongVibe.CHILL to scoreKeywords(textBlob, chillRegexes),
            SongVibe.HYPE to scoreKeywords(textBlob, hypeRegexes),
            SongVibe.LATE_NIGHT to scoreKeywords(textBlob, lateNightRegexes),
            SongVibe.UPBEAT to scoreKeywords(textBlob, upbeatRegexes),
            SongVibe.FOCUS to scoreKeywords(textBlob, focusRegexes),
            SongVibe.NOSTALGIA to scoreKeywords(textBlob, nostalgiaRegexes)
        )

        // Stronger weight for explicit embedded genre or folder matches
        val genreOrFolder = "${song.genre.orEmpty()} ${song.folderName.orEmpty()}".lowercase(Locale.US)
        if (genreOrFolder.isNotBlank()) {
            scores[SongVibe.CHILL] = scores.getValue(SongVibe.CHILL) + scoreKeywords(genreOrFolder, chillRegexes) * 2
            scores[SongVibe.HYPE] = scores.getValue(SongVibe.HYPE) + scoreKeywords(genreOrFolder, hypeRegexes) * 2
            scores[SongVibe.LATE_NIGHT] = scores.getValue(SongVibe.LATE_NIGHT) + scoreKeywords(genreOrFolder, lateNightRegexes) * 2
            scores[SongVibe.UPBEAT] = scores.getValue(SongVibe.UPBEAT) + scoreKeywords(genreOrFolder, upbeatRegexes) * 2
            scores[SongVibe.FOCUS] = scores.getValue(SongVibe.FOCUS) + scoreKeywords(genreOrFolder, focusRegexes) * 2
            scores[SongVibe.NOSTALGIA] = scores.getValue(SongVibe.NOSTALGIA) + scoreKeywords(genreOrFolder, nostalgiaRegexes) * 2
        }

        // Duration heuristics (works great even for untagged microSD files)
        if (song.durationMs > 0L) {
            when {
                song.durationMs >= 330_000L -> { // >= 5m30s: ambient, classical, deep cuts
                    scores[SongVibe.FOCUS] = scores.getValue(SongVibe.FOCUS) + 2
                    scores[SongVibe.CHILL] = scores.getValue(SongVibe.CHILL) + 1
                }
                song.durationMs in 240_000L..329_999L -> { // 4m..5m30s
                    scores[SongVibe.LATE_NIGHT] = scores.getValue(SongVibe.LATE_NIGHT) + 1
                    scores[SongVibe.NOSTALGIA] = scores.getValue(SongVibe.NOSTALGIA) + 1
                }
                song.durationMs in 110_000L..200_000L -> { // short punchy pop/hype tracks
                    scores[SongVibe.UPBEAT] = scores.getValue(SongVibe.UPBEAT) + 1
                    scores[SongVibe.HYPE] = scores.getValue(SongVibe.HYPE) + 1
                }
            }
        }

        // Year heuristic for classics / nostalgia
        if (year in 1950..2012) {
            scores[SongVibe.NOSTALGIA] = scores.getValue(SongVibe.NOSTALGIA) + 2
        }

        // Listening habit boost (fully local telemetry)
        if (song.morningPlayCount >= 2) {
            scores[SongVibe.UPBEAT] = scores.getValue(SongVibe.UPBEAT) + 1
        }
        if (song.afternoonPlayCount >= 3) {
            scores[SongVibe.HYPE] = scores.getValue(SongVibe.HYPE) + 1
        }

        val maxScore = scores.values.maxOrNull() ?: 0
        if (maxScore > 0) {
            val topMatches = scores.filterValues { it == maxScore }.keys.toList()
            if (topMatches.size == 1) return topMatches.first()
            // Deterministic tie-breaker per song (mask sign bit to avoid Int.MIN_VALUE overflow)
            return topMatches[((song.title + song.artist).hashCode() and 0x7FFFFFFF) % topMatches.size]
        }

        // Deterministic balanced fallback for completely untagged tracks
        val allVibes = SongVibe.entries
        return allVibes[((song.title + song.artist).hashCode() and 0x7FFFFFFF) % allVibes.size]
    }

    private fun scoreKeywords(text: String, keywordRegexes: List<Pair<Regex, Int>>): Int {
        var score = 0
        for ((regex, weight) in keywordRegexes) {
            if (regex.containsMatchIn(text)) {
                score += weight
            }
        }
        return score
    }

    /**
     * Picks the best vibe for the current time of day so the Daily Vibe Mix adapts naturally offline.
     */
    fun getCurrentTimeVibe(): SongVibe {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 5..10 -> SongVibe.UPBEAT
            in 11..15 -> SongVibe.FOCUS
            in 16..19 -> SongVibe.HYPE
            in 20..22 -> SongVibe.CHILL
            else -> SongVibe.LATE_NIGHT
        }
    }

    fun getCurrentTimeMixTitle(): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 5..10 -> "Daily Mix: Morning Boost"
            in 11..15 -> "Daily Mix: Afternoon Focus"
            in 16..19 -> "Daily Mix: Evening Energy"
            in 20..22 -> "Daily Mix: Sunset Chill"
            else -> "Daily Mix: Late Night Drive"
        }
    }
}

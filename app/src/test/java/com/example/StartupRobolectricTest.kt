package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class StartupRobolectricTest {

    @Test
    fun `MusicViewModel initializes without crash on Android 10`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = MusicViewModel(app)
        assertNotNull(viewModel.currentSong)
        assertTrue(viewModel.playlist.isNotEmpty())
        assertTrue(viewModel.vibeBuckets.isNotEmpty())
    }

    @Test
    fun `MainActivity launches without crash on Android 10`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        assertNotNull(controller.get())
    }

    @Test
    fun `customPlaylists preserves delimiter characters without corruption`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = MusicViewModel(app)
        val trickyName = "Road|||Trip;;;Mix,2026"
        viewModel.createPlaylist(trickyName, listOf("1", "2"))

        val reloaded = MusicViewModel(app)
        assertTrue(reloaded.customPlaylists.any { it.name == trickyName && it.songIds == listOf("1", "2") })
    }

    @Test
    fun `nextSong shuffle terminates cleanly when queue has duplicate song ids`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = MusicViewModel(app)
        val onlySong = viewModel.playlist.first()
        viewModel.currentSong = onlySong
        viewModel.currentPlaybackQueue = listOf(onlySong, onlySong)
        viewModel.shuffleEnabled = true
        viewModel.nextSong()
        assertNotNull(viewModel.currentSong)
    }

    @Test
    fun `VibeAnalyzer uses word boundaries instead of substring false positives`() {
        val calmTrain = Song(
            id = "t1",
            title = "Train Station",
            artist = "Unknown",
            genre = "Instrumental",
            categories = emptyList()
        )
        assertTrue(VibeAnalyzer.classifySong(calmTrain) == SongVibe.FOCUS)

        val carefulSong = Song(
            id = "t2",
            title = "Careful Scar",
            artist = "Unknown",
            genre = "Electronic",
            categories = emptyList()
        )
        assertTrue(VibeAnalyzer.classifySong(carefulSong) == SongVibe.HYPE)
    }

    @Test
    fun `deletePlaylist clears dangling edit and active category state`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = MusicViewModel(app)
        viewModel.createPlaylist("Audit Mix", listOf("1", "2"))
        val created = viewModel.customPlaylists.last { it.name == "Audit Mix" }

        viewModel.playlistToEdit = created
        viewModel.activeCategoryTitle = created.name
        viewModel.activeCategoryList = viewModel.playlist.filter { it.id in created.songIds }
        viewModel.homeViewState = HomeViewState.EDIT_PLAYLIST

        viewModel.deletePlaylist(created.id)

        assertTrue(viewModel.playlistToEdit == null)
        assertTrue(viewModel.activeCategoryList.isEmpty())
        assertTrue(viewModel.homeViewState == HomeViewState.PLAYLISTS_OVERVIEW)
    }

    @Test
    fun `updatePlaylistSongs refreshes playlistToEdit and activeCategoryList`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = MusicViewModel(app)
        viewModel.createPlaylist("Update Mix", listOf("1"))
        val created = viewModel.customPlaylists.last { it.name == "Update Mix" }

        viewModel.playlistToEdit = created
        viewModel.activeCategoryTitle = created.name
        viewModel.updatePlaylistSongs(created.id, listOf("1", "3"))

        assertTrue(viewModel.playlistToEdit?.songIds == listOf("1", "3"))
        assertTrue(viewModel.activeCategoryList.map { it.id }.toSet() == setOf("1", "3"))
    }

    @Test
    fun `toggleFavorite updates active Favorites view and playback queue`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = MusicViewModel(app)
        val song = viewModel.playlist.first()
        viewModel.currentPlaybackQueue = listOf(song)
        viewModel.activeCategoryTitle = "Your Favorites"
        viewModel.activeCategoryList = viewModel.favoritesList

        val wasFav = song.isFavorite
        viewModel.toggleFavorite(song)

        assertTrue(viewModel.currentPlaybackQueue.first().isFavorite == !wasFav)
        assertTrue(viewModel.activeCategoryList.any { it.id == song.id } == !wasFav)
    }

    @Test
    fun `parseLrc handles CRLF, multi-timestamps, and blank instrumental lines`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = MusicViewModel(app)
        val lrc = "[00:05.50][00:25.5]Chorus line\r\n[00:10.00]\r\n[01:02.125]Verse line"
        val parsed = viewModel.parseLrc(lrc)

        assertTrue(parsed.size == 4)
        assertTrue(parsed[0].timeMs == 5500L && parsed[0].text == "Chorus line")
        assertTrue(parsed[1].timeMs == 10000L && parsed[1].text.isEmpty())
        assertTrue(parsed[2].timeMs == 25500L && parsed[2].text == "Chorus line")
        assertTrue(parsed[3].timeMs == 62125L && parsed[3].text == "Verse line")
    }

    @Test
    fun `hasSavedLyrics reports false when no cached file exists`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = MusicViewModel(app)
        val song = viewModel.playlist.first().copy(id = "nonexistent_lyrics_check_999")
        assertTrue(!viewModel.hasSavedLyrics(song))
    }

    @Test
    fun `LocalArtworkCache calculateInSampleSize uses power of two downsampling`() {
        org.junit.Assert.assertEquals(1, LocalArtworkCache.calculateInSampleSize(160, 160, 160))
        org.junit.Assert.assertEquals(1, LocalArtworkCache.calculateInSampleSize(240, 240, 160))
        org.junit.Assert.assertEquals(4, LocalArtworkCache.calculateInSampleSize(640, 640, 160))
        org.junit.Assert.assertEquals(8, LocalArtworkCache.calculateInSampleSize(1600, 1600, 160))
        org.junit.Assert.assertEquals(4, LocalArtworkCache.calculateInSampleSize(1920, 1920, 480))
    }

    @Test
    fun `LocalArtworkCache extractAccentColor prefers vibrant pixels and falls back on monochrome`() {
        val vibrant = android.graphics.Bitmap.createBitmap(32, 32, android.graphics.Bitmap.Config.ARGB_8888)
        vibrant.eraseColor(android.graphics.Color.rgb(20, 20, 20))
        val expected = android.graphics.Color.rgb(220, 60, 90)
        for (y in 8 until 16) {
            for (x in 8 until 16) {
                vibrant.setPixel(x, y, expected)
            }
        }
        val extracted = LocalArtworkCache.extractAccentColor(vibrant)
        assertNotNull(extracted)
        org.junit.Assert.assertEquals(expected, extracted)

        val gray = android.graphics.Bitmap.createBitmap(16, 16, android.graphics.Bitmap.Config.ARGB_8888)
        val expectedGray = android.graphics.Color.rgb(120, 120, 120)
        gray.eraseColor(expectedGray)
        org.junit.Assert.assertEquals(expectedGray, LocalArtworkCache.extractAccentColor(gray))

        vibrant.recycle()
        gray.recycle()
    }

    @Test
    fun `queue reorder remove and reset behave safely`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = MusicViewModel(app)
        val s1 = Song(id = "q1", title = "One", artist = "A")
        val s2 = Song(id = "q2", title = "Two", artist = "B")
        val s3 = Song(id = "q3", title = "Three", artist = "C")
        viewModel.currentPlaybackQueue = listOf(s1, s2, s3)
        viewModel.currentSong = s1
        viewModel.isPlaying = false

        // Move s1 from index 0 to index 2
        viewModel.moveQueueItem(0, 2)
        org.junit.Assert.assertEquals(listOf("q2", "q3", "q1"), viewModel.getActiveQueue().map { it.id })

        // Out-of-bounds move is ignored
        viewModel.moveQueueItem(-1, 1)
        viewModel.moveQueueItem(0, 99)
        org.junit.Assert.assertEquals(listOf("q2", "q3", "q1"), viewModel.getActiveQueue().map { it.id })

        // Removing the current song advances cleanly to the neighbor
        viewModel.removeFromQueue(2)
        org.junit.Assert.assertEquals(listOf("q2", "q3"), viewModel.getActiveQueue().map { it.id })
        org.junit.Assert.assertEquals("q3", viewModel.currentSong.id)

        // Reset restores the full library queue
        viewModel.resetQueueToLibrary()
        org.junit.Assert.assertEquals(viewModel.playlist, viewModel.getActiveQueue())
    }

    @Test
    fun `getSongAccentColor returns cached dynamic artwork accent from SharedPreferences`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val prefs = app.getSharedPreferences("muzik_prefs", android.content.Context.MODE_PRIVATE)
        val cachedColorInt = android.graphics.Color.rgb(42, 180, 210)
        val song = Song(id = "art_pref_test_1", title = "Cover Song", artist = "Tester")
        prefs.edit().putInt("art_accent_${song.id}", cachedColorInt).commit()

        val viewModel = MusicViewModel(app)
        val resolved = viewModel.getSongAccentColor(song)
        org.junit.Assert.assertEquals(androidx.compose.ui.graphics.Color(cachedColorInt), resolved)

        prefs.edit().remove("art_accent_${song.id}").commit()
    }

    @Test
    fun `shuffle and repeat flags persist across ViewModel recreation`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = MusicViewModel(app)
        val initialShuffle = viewModel.shuffleEnabled
        val initialRepeat = viewModel.repeatEnabled

        viewModel.shuffleEnabled = !initialShuffle
        viewModel.repeatEnabled = !initialRepeat

        val reloaded = MusicViewModel(app)
        org.junit.Assert.assertEquals(!initialShuffle, reloaded.shuffleEnabled)
        org.junit.Assert.assertEquals(!initialRepeat, reloaded.repeatEnabled)

        // Restore original values so tests remain isolated
        reloaded.shuffleEnabled = initialShuffle
        reloaded.repeatEnabled = initialRepeat
    }

    @Test
    fun `selectSong with stale Song copy does not overwrite live metadata or restart`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = MusicViewModel(app)
        val liveSong = viewModel.playlist.first()
        val staleCopy = liveSong.copy(isFavorite = !liveSong.isFavorite, playCount = 0)
        viewModel.currentSong = liveSong
        viewModel.isPlaying = true
        val initialPlays = liveSong.playCount

        viewModel.selectSong(staleCopy)

        org.junit.Assert.assertEquals(liveSong.id, viewModel.currentSong.id)
        org.junit.Assert.assertEquals(liveSong.isFavorite, viewModel.currentSong.isFavorite)
        org.junit.Assert.assertEquals(initialPlays, viewModel.currentSong.playCount)
    }

    @Test
    fun `toggleFavorite flips from live playlist value even when given stale Song copy`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = MusicViewModel(app)
        val original = viewModel.playlist.first()
        val wasFav = original.isFavorite
        val staleCopy = original.copy(isFavorite = !wasFav)

        viewModel.toggleFavorite(staleCopy)

        val updated = viewModel.playlist.first { it.id == original.id }
        org.junit.Assert.assertEquals(!wasFav, updated.isFavorite)
    }

    @Test
    fun `removeFromQueue handles duplicate IDs safely and stops cleanly on last item`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = MusicViewModel(app)
        val s1 = Song(id = "dup1", title = "Dup One", artist = "Artist")
        val s2 = Song(id = "dup2", title = "Other", artist = "Artist")
        viewModel.currentPlaybackQueue = listOf(s1, s2, s1)
        viewModel.currentSong = s1
        viewModel.isPlaying = false

        // Removing the first occurrence while another copy remains must keep currentSong
        viewModel.removeFromQueue(0)
        org.junit.Assert.assertEquals(listOf("dup2", "dup1"), viewModel.currentPlaybackQueue.map { it.id })
        org.junit.Assert.assertEquals("dup1", viewModel.currentSong.id)

        // Removing remaining items until empty stops playback cleanly
        viewModel.removeFromQueue(0)
        viewModel.removeFromQueue(0)
        assertTrue(viewModel.currentPlaybackQueue.isEmpty())
        assertTrue(!viewModel.isPlaying)
        assertTrue(viewModel.isStopped)
    }

    @Test
    fun `deletePlaylist with duplicate names only clears active category for matching ID`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = MusicViewModel(app)
        viewModel.createPlaylist("Same Name", listOf("1"))
        val first = viewModel.customPlaylists.last { it.name == "Same Name" }
        viewModel.createPlaylist("Same Name", listOf("2"))
        val second = viewModel.customPlaylists.last { it.name == "Same Name" && it.id != first.id }

        viewModel.activeCategoryPlaylistId = second.id
        viewModel.activeCategoryTitle = second.name
        viewModel.activeCategoryList = viewModel.playlist.filter { it.id in second.songIds }
        viewModel.homeViewState = HomeViewState.CATEGORY_LIST

        viewModel.deletePlaylist(first.id)

        org.junit.Assert.assertEquals(second.id, viewModel.activeCategoryPlaylistId)
        org.junit.Assert.assertEquals(HomeViewState.CATEGORY_LIST, viewModel.homeViewState)
        assertTrue(viewModel.customPlaylists.any { it.id == second.id })

        // Clean up second playlist
        viewModel.deletePlaylist(second.id)
        org.junit.Assert.assertEquals(null, viewModel.activeCategoryPlaylistId)
        org.junit.Assert.assertEquals(HomeViewState.PLAYLISTS_OVERVIEW, viewModel.homeViewState)
    }

    @Test
    fun `LocalArtworkCache hasCheckedAccent recognizes sentinel zero for coverless tracks`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val prefs = app.getSharedPreferences("muzik_prefs", android.content.Context.MODE_PRIVATE)
        val songId = "coverless_sentinel_test_99"
        prefs.edit().remove("art_accent_$songId").commit()

        assertTrue(!LocalArtworkCache.hasCheckedAccent(prefs, songId))

        prefs.edit().putInt("art_accent_$songId", 0).commit()
        assertTrue(LocalArtworkCache.hasCheckedAccent(prefs, songId))

        prefs.edit().remove("art_accent_$songId").commit()
    }

    @Test
    fun `stopSong before MediaPlayer preparation completes safely without crash`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = MusicViewModel(app)
        viewModel.isPlaying = true
        viewModel.isStopped = false
        viewModel.stopSong()

        assertTrue(!viewModel.isPlaying)
        assertTrue(viewModel.isStopped)
        org.junit.Assert.assertEquals(0L, viewModel.playbackPositionMs)
    }
}


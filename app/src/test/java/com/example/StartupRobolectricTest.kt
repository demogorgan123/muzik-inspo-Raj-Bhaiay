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
}

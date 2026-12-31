package com.example

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.IBinder
import android.widget.RemoteViews
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.media.MediaMetadata

class MusicService : Service() {

    private var mediaSession: MediaSession? = null
    private var lastNotifSongId: String? = null
    private var lastNotifTitle: String? = null
    private var lastNotifPlaying: Boolean? = null
    private var lastNotifColor: Int? = null
    private var lastNotifHasArt: Boolean = false
    private var currentlyPlaying: Boolean = false
    private var isStopping: Boolean = false

    companion object {
        const val CHANNEL_ID = "kotlin_music_channel"
        const val NOTIFICATION_ID = 999
        
        const val ACTION_START = "com.example.ACTION_START"
        const val ACTION_UPDATE = "com.example.ACTION_UPDATE"
        const val ACTION_STOP = "com.example.ACTION_STOP"
        
        const val ACTION_TOGGLE_PLAY_PAUSE = "com.example.ACTION_TOGGLE_PLAY_PAUSE"
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        mediaSession = MediaSession(this, "KotlinMusicSession").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    super.onPlay()
                    MusicPlayerController.onTogglePlayPause?.invoke()
                }

                override fun onPause() {
                    super.onPause()
                    MusicPlayerController.onTogglePlayPause?.invoke()
                }

                override fun onSkipToNext() {
                    super.onSkipToNext()
                    MusicPlayerController.onNextSong?.invoke()
                }

                override fun onSkipToPrevious() {
                    super.onSkipToPrevious()
                    MusicPlayerController.onPreviousSong?.invoke()
                }

                override fun onStop() {
                    super.onStop()
                    stopPlaybackAndRemoveNotification()
                }
            })
            isActive = true
        }
        
        // Listen to state changes from the ViewModel
        MusicPlayerController.onServiceStateChanged = { song, isPlaying ->
            if (!isStopping) {
                currentlyPlaying = isPlaying
                updateMediaSessionMetadata(song.title, song.artist)
                updateMediaSessionState(isPlaying)
                updateNotification(song, isPlaying)
            }
        }
        MusicPlayerController.onServiceStopped = {
            stopForegroundAndClear()
        }
    }

    private fun stopPlaybackAndRemoveNotification() {
        if (isStopping) return
        isStopping = true
        currentlyPlaying = false
        MusicPlayerController.onStop?.invoke()
        stopForegroundAndClear()
    }

    private fun stopForegroundAndClear() {
        isStopping = true
        currentlyPlaying = false
        lastNotifSongId = null
        lastNotifTitle = null
        lastNotifPlaying = null
        lastNotifColor = null
        lastNotifHasArt = false
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        notificationManager?.cancel(NOTIFICATION_ID)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                isStopping = false
                val songId = intent.getStringExtra("songId")
                val songTitle = intent.getStringExtra("title") ?: "Unknown"
                val artist = intent.getStringExtra("artist") ?: "Unknown"
                val accentColorInt = intent.getIntExtra("accentColor", Color.GRAY)
                val isPlaying = intent.getBooleanExtra("isPlaying", false)
                currentlyPlaying = isPlaying
                
                updateMediaSessionMetadata(songTitle, artist)
                updateMediaSessionState(isPlaying)

                val artBmp = if (!songId.isNullOrBlank()) {
                    LocalArtworkCache.getCached(
                        this,
                        Song(id = songId, title = songTitle, artist = artist),
                        LocalArtworkCache.BUCKET_THUMB_PX
                    )
                } else null

                // Show initial notification and start foreground service with mediaPlayback type on Android 10+
                val foregroundServiceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                } else {
                    0
                }
                lastNotifSongId = songId
                lastNotifTitle = songTitle
                lastNotifPlaying = isPlaying
                lastNotifColor = accentColorInt
                lastNotifHasArt = artBmp != null
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    buildCustomNotification(songTitle, artist, accentColorInt, isPlaying, artBmp),
                    foregroundServiceType
                )
            }
            ACTION_UPDATE -> {
                if (isStopping) return START_NOT_STICKY
                val songId = intent.getStringExtra("songId")
                val songTitle = intent.getStringExtra("title") ?: "Unknown"
                val artist = intent.getStringExtra("artist") ?: "Unknown"
                val accentColorInt = intent.getIntExtra("accentColor", Color.GRAY)
                val isPlaying = intent.getBooleanExtra("isPlaying", false)
                currentlyPlaying = isPlaying
                
                updateMediaSessionMetadata(songTitle, artist)
                updateMediaSessionState(isPlaying)

                val artBmp = if (!songId.isNullOrBlank()) {
                    LocalArtworkCache.getCached(
                        this,
                        Song(id = songId, title = songTitle, artist = artist),
                        LocalArtworkCache.BUCKET_THUMB_PX
                    )
                } else null
                val hasArt = artBmp != null
                if (songId != lastNotifSongId || songTitle != lastNotifTitle || isPlaying != lastNotifPlaying || accentColorInt != lastNotifColor || hasArt != lastNotifHasArt) {
                    lastNotifSongId = songId
                    lastNotifTitle = songTitle
                    lastNotifPlaying = isPlaying
                    lastNotifColor = accentColorInt
                    lastNotifHasArt = hasArt
                    val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    notificationManager.notify(
                        NOTIFICATION_ID,
                        buildCustomNotification(songTitle, artist, accentColorInt, isPlaying, artBmp)
                    )
                }
            }
            ACTION_TOGGLE_PLAY_PAUSE -> {
                MusicPlayerController.onTogglePlayPause?.invoke()
            }
            ACTION_STOP -> {
                stopPlaybackAndRemoveNotification()
            }
        }
        return START_NOT_STICKY
    }

    private fun updateMediaSessionState(isPlaying: Boolean) {
        val stateBuilder = PlaybackState.Builder()
            .setActions(
                PlaybackState.ACTION_PLAY or
                PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_SKIP_TO_NEXT or
                PlaybackState.ACTION_SKIP_TO_PREVIOUS
            )
            .setState(
                if (isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                1.0f
            )
        mediaSession?.setPlaybackState(stateBuilder.build())
    }

    private fun updateMediaSessionMetadata(title: String, artist: String) {
        val metadataBuilder = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
        mediaSession?.setMetadata(metadataBuilder.build())
    }

    private fun updateNotification(song: Song, isPlaying: Boolean) {
        if (isStopping) return
        val colorInt = MusicPlayerController.getSongAccentColorInt?.invoke(song) ?: try {
            val composeColor = song.accentColor
            Color.argb(
                (composeColor.alpha * 255).toInt(),
                (composeColor.red * 255).toInt(),
                (composeColor.green * 255).toInt(),
                (composeColor.blue * 255).toInt()
            )
        } catch (_: Exception) {
            Color.GRAY
        }

        val artBmp = LocalArtworkCache.getCached(this, song, LocalArtworkCache.BUCKET_THUMB_PX)
        val hasArt = artBmp != null
        if (song.id == lastNotifSongId && song.title == lastNotifTitle && isPlaying == lastNotifPlaying && colorInt == lastNotifColor && hasArt == lastNotifHasArt) {
            return
        }
        lastNotifSongId = song.id
        lastNotifTitle = song.title
        lastNotifPlaying = isPlaying
        lastNotifColor = colorInt
        lastNotifHasArt = hasArt

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(
            NOTIFICATION_ID,
            buildCustomNotification(song.title, song.artist, colorInt, isPlaying, artBmp)
        )
    }

    private fun buildCustomNotification(
        title: String,
        artist: String,
        accentColorInt: Int,
        isPlaying: Boolean,
        artworkBitmap: android.graphics.Bitmap? = null
    ): Notification {
        val collapsedView = RemoteViews(packageName, R.layout.notification_mini_capsule)
        
        // Style exactly like our mini capsule, showing real album art when cached
        collapsedView.setTextViewText(R.id.notification_song_title, title)
        if (artworkBitmap != null && !artworkBitmap.isRecycled) {
            collapsedView.setImageViewBitmap(R.id.notification_artwork, artworkBitmap)
        } else {
            collapsedView.setInt(R.id.notification_artwork, "setBackgroundColor", accentColorInt)
        }
        
        // Toggle play/pause icon
        val playPauseIcon = if (isPlaying) {
            android.R.drawable.ic_media_pause
        } else {
            android.R.drawable.ic_media_play
        }
        collapsedView.setImageViewResource(R.id.notification_play_pause, playPauseIcon)
        
        // PendingIntent for play/pause click
        val playPauseIntent = Intent(this, MusicService::class.java).apply {
            action = ACTION_TOGGLE_PLAY_PAUSE
        }
        val playPausePendingIntent = PendingIntent.getService(
            this,
            1,
            playPauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        collapsedView.setOnClickPendingIntent(R.id.notification_play_pause, playPausePendingIntent)
        
        // PendingIntent for clicking the notification to open MainActivity
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(artist)
            .setCustomContentView(collapsedView)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setContentIntent(openPendingIntent)
            .setOngoing(isPlaying) // Stay persistent while music is playing
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        mediaSession?.sessionToken?.let { token ->
            builder.setExtras(android.os.Bundle().apply {
                putParcelable("android.mediaSession", token)
            })
        }
            
        return builder.build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Playback Control",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Music Control Notification"
                setShowBadge(false)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        // Free RAM immediately if user swipes the app away while paused; stay alive while playing like a stock player
        if (!currentlyPlaying) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        mediaSession?.isActive = false
        mediaSession?.release()
        mediaSession = null
        MusicPlayerController.onServiceStateChanged = null
        MusicPlayerController.onServiceStopped = null
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

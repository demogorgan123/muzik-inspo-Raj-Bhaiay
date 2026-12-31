package com.example

object MusicPlayerController {
    var onTogglePlayPause: (() -> Unit)? = null
    var onNextSong: (() -> Unit)? = null
    var onPreviousSong: (() -> Unit)? = null
    var onStop: (() -> Unit)? = null
    var onServiceStateChanged: ((Song, Boolean) -> Unit)? = null
    var onServiceStopped: (() -> Unit)? = null
    var getSongAccentColorInt: ((Song) -> Int)? = null
    var onOverlayStateChanged: ((Song, Boolean) -> Unit)? = null
    var onOverlayDismissed: (() -> Unit)? = null
}

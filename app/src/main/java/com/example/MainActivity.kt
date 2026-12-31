package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import android.app.Activity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Canvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.CornerRadius
import com.example.ui.theme.ColorPalette
import com.example.ui.MainScreen
import com.example.ui.LyricsScreen

class MainActivity : ComponentActivity() {
    private var musicViewModel: MusicViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        
        val viewModel = androidx.lifecycle.ViewModelProvider(this)[MusicViewModel::class.java]
        musicViewModel = viewModel
        
        val requestPermissionLauncher = registerForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
        ) { permissions ->
            val audioGranted = permissions[android.Manifest.permission.READ_MEDIA_AUDIO] ?: false
            val storageGranted = permissions[android.Manifest.permission.READ_EXTERNAL_STORAGE] ?: false
            
            if (audioGranted || storageGranted) {
                viewModel.loadSongsFromStorage(applicationContext)
            }
        }

        // Trigger permissions dialog on startup if not already granted
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            val audioGranted = androidx.core.content.ContextCompat.checkSelfPermission(
                this, android.Manifest.permission.READ_MEDIA_AUDIO
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            
            if (!audioGranted) {
                requestPermissionLauncher.launch(
                    arrayOf(
                        android.Manifest.permission.READ_MEDIA_AUDIO
                    )
                )
            }
        } else {
            val storageGranted = androidx.core.content.ContextCompat.checkSelfPermission(
                this, android.Manifest.permission.READ_EXTERNAL_STORAGE
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            
            if (!storageGranted) {
                requestPermissionLauncher.launch(
                    arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                )
            }
        }

        setContent {
            val theme = viewModel.currentPalette
            val view = LocalView.current
            if (!view.isInEditMode) {
                SideEffect {
                    val activity = view.context.findActivity() ?: return@SideEffect
                    val window = activity.window
                    WindowCompat.setDecorFitsSystemWindows(window, false)
                    @Suppress("DEPRECATION")
                    window.statusBarColor = android.graphics.Color.TRANSPARENT
                    @Suppress("DEPRECATION")
                    window.navigationBarColor = android.graphics.Color.TRANSPARENT
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                        window.isStatusBarContrastEnforced = false
                        window.isNavigationBarContrastEnforced = false
                    }
                    val isLight = theme.background.luminance() > 0.5f
                    val insetsController = WindowCompat.getInsetsController(window, view)
                    insetsController.isAppearanceLightStatusBars = isLight
                    insetsController.isAppearanceLightNavigationBars = isLight

                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        window.attributes = window.attributes.apply {
                            layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                        }
                    }
                }
            }

            // Ensure foreground service starts whenever playback is active from ANY screen (Home, Player, or Lyrics)
            LaunchedEffect(viewModel.currentSong.id, viewModel.isPlaying) {
                if (viewModel.isPlaying) {
                    viewModel.startForegroundService(this@MainActivity)
                }
            }

            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = theme.background
                ) {
                    val isPlayerVisible = viewModel.currentAppScreen == AppScreen.PLAYER
                    
                    Box(modifier = Modifier.fillMaxSize()) {
                        // 1. App Content Layer
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                        ) {
                            // HomeScreen is always composed at the bottom layer
                            com.example.ui.HomeScreen(viewModel = viewModel)
                            
                            // Only compose MainScreen while visible to free RAM and GPU layers on 2 GB devices
                            androidx.compose.animation.AnimatedVisibility(
                                visible = isPlayerVisible,
                                enter = androidx.compose.animation.fadeIn(animationSpec = tween(220, easing = FastOutSlowInEasing)),
                                exit = androidx.compose.animation.fadeOut(animationSpec = tween(180, easing = FastOutSlowInEasing))
                            ) {
                                MainScreen(viewModel = viewModel)
                            }

                            // LyricsScreen is composed on top when active
                            if (viewModel.currentAppScreen == AppScreen.LYRICS) {
                                LyricsScreen(viewModel = viewModel)
                            }
                        }

                        if (viewModel.showQueueSheet) {
                            com.example.ui.components.QueueBottomSheet(
                                viewModel = viewModel,
                                onDismiss = { viewModel.showQueueSheet = false }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        musicViewModel?.setUiActive(true)
    }

    override fun onStop() {
        musicViewModel?.setUiActive(false)
        super.onStop()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            LocalArtworkCache.clearMemory()
        }
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
            // Hint GC when low-RAM Android 10 devices hit critical memory pressure
            Runtime.getRuntime().gc()
        }
    }
}

private tailrec fun android.content.Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}


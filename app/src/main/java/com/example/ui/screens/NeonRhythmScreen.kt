package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.game.GamePhase
import com.example.ui.renderer.Neon3DRenderer
import com.example.viewmodel.NeonRhythmViewModel

@Composable
fun NeonRhythmScreen(
    viewModel: NeonRhythmViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val engine = viewModel.worldEngine
    val renderer = remember { Neon3DRenderer() }
    val focusRequester = remember { FocusRequester() }

    // Frame tick trigger strictly for the 60 FPS Canvas draw scope
    var frameTick by remember { mutableLongStateOf(0L) }
    var leftKeyHeld by remember { mutableStateOf(false) }
    var rightKeyHeld by remember { mutableStateOf(false) }

    // Zero-permission SAF Audio File Picker (MP3 / WAV / audio/*)
    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.onCustomAudioPicked(uri)
        }
    }

    // Lifecycle observer: pause music & game when app goes to background
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                viewModel.onAppBackgrounded()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Handle Android Back button cleanly in all non-menu game states
    BackHandler(enabled = uiState.hud.phase != GamePhase.MENU) {
        when (uiState.hud.phase) {
            GamePhase.PLAYING -> viewModel.pauseGame()
            GamePhase.PAUSED -> viewModel.resumeGame()
            GamePhase.GAME_OVER -> viewModel.returnToMenu()
            GamePhase.MENU -> Unit
        }
    }

    // Request keyboard focus when entering PLAYING so arrow keys work on desktop/emulator
    LaunchedEffect(uiState.hud.phase) {
        if (uiState.hud.phase == GamePhase.PLAYING) {
            try {
                focusRequester.requestFocus()
            } catch (_: Exception) {
                // Ignore if not yet attached
            }
        }
    }

    // Smooth 60 FPS VSync Choreographer Frame Loop
    LaunchedEffect(Unit) {
        var lastFrameNanos = 0L
        var hudSyncCounter = 0
        while (true) {
            withFrameNanos { nowNanos ->
                val dt = if (lastFrameNanos == 0L) 1f / 60f
                else ((nowNanos - lastFrameNanos) / 1_000_000_000.0f).coerceIn(0.001f, 0.05f)
                lastFrameNanos = nowNanos

                val keyDir = (if (rightKeyHeld) 1f else 0f) + (if (leftKeyHeld) -1f else 0f)
                if (keyDir != 0f) {
                    engine.onKeyboardSteer(keyDir, dt)
                }

                engine.stepFrame(dt)
                frameTick = nowNanos

                hudSyncCounter++
                if (hudSyncCounter >= 3) {
                    hudSyncCounter = 0
                    viewModel.syncHudFromEngine()
                }
            }
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(focusRequester)
                .focusable()
                .onKeyEvent { event ->
                    val isDown = event.type == KeyEventType.KeyDown
                    val isUp = event.type == KeyEventType.KeyUp
                    when (event.key) {
                        Key.DirectionLeft, Key.A -> {
                            if (isDown) leftKeyHeld = true
                            if (isUp) leftKeyHeld = false
                            true
                        }
                        Key.DirectionRight, Key.D -> {
                            if (isDown) rightKeyHeld = true
                            if (isUp) rightKeyHeld = false
                            true
                        }
                        Key.Spacebar, Key.Escape -> {
                            if (isDown && uiState.hud.phase == GamePhase.PLAYING) {
                                viewModel.pauseGame()
                                true
                            } else if (isDown && uiState.hud.phase == GamePhase.PAUSED) {
                                viewModel.resumeGame()
                                true
                            } else {
                                false
                            }
                        }
                        else -> false
                    }
                }
        ) {
            // Live 60 FPS 3D Neon World Canvas with immediate zero-slop touch drag control
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("neon_3d_canvas")
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var prevX = down.position.x
                            val widthF = size.width.toFloat().coerceAtLeast(1f)
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                    ?: break
                                if (!change.pressed) break
                                val dx = change.position.x - prevX
                                prevX = change.position.x
                                if (dx != 0f) {
                                    engine.onHorizontalDrag(dx / widthF)
                                }
                            }
                        }
                    }
            ) {
                // Read frameTick inside draw lambda to drive 60 FPS Canvas invalidation cleanly
                val unusedTick = frameTick
                if (unusedTick >= 0L) {
                    with(renderer) {
                        renderWorld(engine)
                    }
                }
            }

            // Glassmorphic Arabic UI Overlays matching active GamePhase
            when (uiState.hud.phase) {
                GamePhase.MENU -> {
                    StartMenuOverlay(
                        uiState = uiState,
                        activePalette = engine.activePalette,
                        onSelectTrack = viewModel::selectTrack,
                        onSelectDifficulty = viewModel::selectDifficulty,
                        onToggleChillMode = viewModel::setChillMode,
                        onToggleMute = viewModel::toggleMute,
                        onUploadCustomSongClick = {
                            audioPickerLauncher.launch(arrayOf("audio/*"))
                        },
                        onToggleCustomLoop = viewModel::toggleCustomLoop,
                        onStartGame = viewModel::startGame
                    )
                }

                GamePhase.PLAYING -> {
                    GameHudOverlay(
                        hud = uiState.hud,
                        isMuted = uiState.isMuted,
                        isChillMode = uiState.isChillMode,
                        activePalette = engine.activePalette,
                        onPause = viewModel::pauseGame,
                        onToggleMute = viewModel::toggleMute
                    )
                }

                GamePhase.PAUSED -> {
                    GameHudOverlay(
                        hud = uiState.hud,
                        isMuted = uiState.isMuted,
                        isChillMode = uiState.isChillMode,
                        activePalette = engine.activePalette,
                        onPause = viewModel::resumeGame,
                        onToggleMute = viewModel::toggleMute
                    )
                    PauseOverlay(
                        isMuted = uiState.isMuted,
                        isChillMode = uiState.isChillMode,
                        activePalette = engine.activePalette,
                        onResume = viewModel::resumeGame,
                        onRestart = viewModel::startGame,
                        onToggleMute = viewModel::toggleMute,
                        onToggleChillMode = viewModel::setChillMode,
                        onReturnToMenu = viewModel::returnToMenu
                    )
                }

                GamePhase.GAME_OVER -> {
                    GameOverOverlay(
                        hud = uiState.hud,
                        highScore = uiState.savedStats.highScore,
                        activePalette = engine.activePalette,
                        onInstantRetry = viewModel::startGame,
                        onReturnToMenu = viewModel::returnToMenu
                    )
                }
            }
        }
    }
}

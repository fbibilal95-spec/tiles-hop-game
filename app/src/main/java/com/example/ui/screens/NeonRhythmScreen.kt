package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.runtime.State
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BallSkin
import com.example.data.WorldSkin
import com.example.game.GamePhase
import com.example.game.RhythmWorldEngine
import com.example.ui.renderer.Neon3DRenderer
import com.example.viewmodel.NeonRhythmViewModel

private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

@Composable
fun NeonRhythmScreen(
    viewModel: NeonRhythmViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val engine = viewModel.worldEngine
    val renderer = remember { Neon3DRenderer() }
    val focusRequester = remember { FocusRequester() }
    val context = LocalContext.current
    val hostActivity = remember(context) { context.findActivity() }

    val frameTickState = remember { mutableLongStateOf(0L) }
    var leftKeyHeld by remember { mutableStateOf(false) }
    var rightKeyHeld by remember { mutableStateOf(false) }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.onCustomAudioPicked(uri)
        }
    }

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

    // Handle Android Back button cleanly across modals and gameplay states
    val handleBack = uiState.isShopOpen || uiState.isDiagnosticsOpen || uiState.hud.phase != GamePhase.MENU
    BackHandler(enabled = handleBack) {
        when {
            uiState.isShopOpen -> viewModel.closeShop()
            uiState.isDiagnosticsOpen -> viewModel.closeDiagnostics()
            uiState.hud.phase == GamePhase.PLAYING -> viewModel.pauseGame()
            uiState.hud.phase == GamePhase.PAUSED -> viewModel.resumeGame()
            uiState.hud.phase == GamePhase.GAME_OVER -> viewModel.returnToMenu()
            else -> Unit
        }
    }

    LaunchedEffect(uiState.hud.phase) {
        if (uiState.hud.phase == GamePhase.PLAYING) {
            try {
                focusRequester.requestFocus()
            } catch (_: Exception) {
                // Ignore if not yet attached
            }
        }
    }

    // VSync Choreographer loop: passes exact nowNanos for sub-millisecond audio-jump sync
    // and only triggers Compose HUD state updates when hudVersion changes.
    LaunchedEffect(Unit) {
        var lastFrameNanos = 0L
        var lastSyncedHudVersion = -1
        var telemetrySyncCounter = 0
        while (true) {
            withFrameNanos { nowNanos ->
                val dt = if (lastFrameNanos == 0L) 1f / 60f
                else ((nowNanos - lastFrameNanos) / 1_000_000_000.0f).coerceIn(0.001f, 0.2f)
                lastFrameNanos = nowNanos

                val keyDir = (if (rightKeyHeld) 1f else 0f) + (if (leftKeyHeld) -1f else 0f)
                if (keyDir != 0f) {
                    engine.onKeyboardSteer(keyDir, dt.coerceAtMost(0.05f))
                }

                engine.stepFrame(dt, nowNanos)
                frameTickState.longValue = nowNanos

                val currentHudVersion = engine.hudVersion
                if (currentHudVersion != lastSyncedHudVersion) {
                    lastSyncedHudVersion = currentHudVersion
                    viewModel.syncHudFromEngine()
                }

                telemetrySyncCounter++
                if (telemetrySyncCounter >= 60) {
                    telemetrySyncCounter = 0
                    viewModel.reportRuntimeMetrics()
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
            // Isolated 60/120 FPS 3D Canvas — never recomposes on HUD score/combo changes
            NeonWorldCanvas(
                engine = engine,
                renderer = renderer,
                frameTickState = frameTickState
            )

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
                        onOpenShop = viewModel::openShop,
                        onOpenDiagnostics = viewModel::openDiagnostics,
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
                        onWatchRewardedAd = {
                            hostActivity?.let { act ->
                                viewModel.watchRewardedAdForGems(
                                    activity = act,
                                    rewardAmount = 100,
                                    source = "game_over"
                                )
                            }
                        },
                        onOpenShop = viewModel::openShop,
                        onReturnToMenu = viewModel::returnToMenu
                    )
                }
            }

            // VIP Neon Shop Modal
            if (uiState.isShopOpen) {
                ShopOverlay(
                    neonGems = uiState.savedStats.neonGems,
                    ownedItemIds = uiState.savedStats.ownedItemIds,
                    equippedBallSkin = BallSkin.fromId(uiState.savedStats.equippedBallSkinId),
                    equippedWorldSkin = WorldSkin.fromId(uiState.savedStats.equippedWorldSkinId),
                    billingState = uiState.billingState,
                    adState = uiState.rewardedAdState,
                    shopFeedback = uiState.shopFeedback,
                    activePalette = engine.activePalette,
                    onClose = viewModel::closeShop,
                    onWatchRewardedAd = {
                        hostActivity?.let { act ->
                            viewModel.watchRewardedAdForGems(
                                activity = act,
                                rewardAmount = 150,
                                source = "vip_shop"
                            )
                        }
                    },
                    onRestorePurchases = viewModel::restorePurchases,
                    onBuyPlayProduct = { sku ->
                        hostActivity?.let { act ->
                            viewModel.purchaseVipProduct(act, sku)
                        }
                    },
                    onUnlockWithGems = viewModel::unlockItemWithGems,
                    onEquipBall = viewModel::equipBallSkin,
                    onEquipWorld = viewModel::equipWorldSkin
                )
            }

            // Analytics & Diagnostics Modal
            if (uiState.isDiagnosticsOpen) {
                DiagnosticsOverlay(
                    telemetry = uiState.telemetry,
                    onClearLogs = viewModel::clearDiagnosticsLogs,
                    onClose = viewModel::closeDiagnostics
                )
            }
        }
    }
}

@Composable
private fun NeonWorldCanvas(
    engine: RhythmWorldEngine,
    renderer: Neon3DRenderer,
    frameTickState: State<Long>
) {
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .testTag("neon_3d_canvas")
            .pointerInput(engine) {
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
        // Read inside DrawScope only -> skips Compose composition & triggers Draw phase directly
        val unusedTick = frameTickState.value
        if (unusedTick >= 0L) {
            with(renderer) {
                renderWorld(engine)
            }
        }
    }
}

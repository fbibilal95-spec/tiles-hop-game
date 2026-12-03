package com.example.viewmodel

import android.app.Activity
import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.analytics.GameTelemetryManager
import com.example.analytics.TelemetrySnapshot
import com.example.audio.RhythmAudioCoordinator
import com.example.data.BallSkin
import com.example.data.CustomSongMetadata
import com.example.data.DifficultyMode
import com.example.data.SavedPlayerStats
import com.example.data.ScorePreferencesRepository
import com.example.data.SongTrack
import com.example.data.WorldSkin
import com.example.game.GameHudSnapshot
import com.example.game.GamePhase
import com.example.game.RhythmWorldEngine
import com.example.monetization.BillingUiState
import com.example.monetization.PlayBillingManager
import com.example.monetization.RewardedAdLoadState
import com.example.monetization.RewardedAdManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NeonRhythmUiState(
    val savedStats: SavedPlayerStats = SavedPlayerStats(),
    val selectedTrack: SongTrack = SongTrack.ENDLESS_MEGA_MIX,
    val selectedDifficulty: DifficultyMode = DifficultyMode.ENDLESS_HEARTS,
    val isChillMode: Boolean = false,
    val isMuted: Boolean = false,
    val customSong: CustomSongMetadata? = null,
    val isAnalyzingCustomSong: Boolean = false,
    val customSongError: String? = null,
    val hud: GameHudSnapshot = GameHudSnapshot(),
    val isShopOpen: Boolean = false,
    val isDiagnosticsOpen: Boolean = false,
    val shopFeedback: String? = null,
    val billingState: BillingUiState = BillingUiState(),
    val rewardedAdState: RewardedAdLoadState = RewardedAdLoadState.IDLE,
    val telemetry: TelemetrySnapshot = TelemetrySnapshot()
)

class NeonRhythmViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ScorePreferencesRepository(application.applicationContext)
    val telemetryManager = GameTelemetryManager(application.applicationContext)
    val audioCoordinator = RhythmAudioCoordinator(application.applicationContext)
    val worldEngine = RhythmWorldEngine(audioCoordinator)
    val rewardedAdManager = RewardedAdManager(application.applicationContext, telemetryManager)
    val billingManager: PlayBillingManager = PlayBillingManager(
        context = application.applicationContext,
        telemetry = telemetryManager,
        onEntitlementsUnlocked = { unlockedIds, bonusGems ->
            viewModelScope.launch {
                repository.grantPurchasedItems(unlockedIds, bonusGems)
            }
        }
    )

    private val _uiState = MutableStateFlow(NeonRhythmUiState())
    val uiState: StateFlow<NeonRhythmUiState> = _uiState.asStateFlow()

    private var latestRunIsNewRecord: Boolean = false

    init {
        worldEngine.onGameOver = { score, maxCombo, survivalSeconds, perfectHits, earnedGems ->
            handleRunFinished(score, maxCombo, survivalSeconds, perfectHits, earnedGems)
        }
        worldEngine.onBeatDropEvent = { themeName ->
            telemetryManager.logEvent("beat_drop", mapOf("theme" to themeName))
        }
        worldEngine.onComboMilestone = { combo ->
            telemetryManager.logEvent("combo_milestone", mapOf("combo" to combo))
        }

        // Start Play Billing connection and Rewarded Ad preloading asynchronously
        billingManager.startConnection()
        rewardedAdManager.initializeAndPreload()

        viewModelScope.launch {
            val initial = repository.playerStats.first()
            applySavedCosmetics(initial)
            _uiState.update {
                it.copy(
                    savedStats = initial,
                    selectedTrack = SongTrack.fromId(initial.selectedTrackId),
                    selectedDifficulty = DifficultyMode.fromId(initial.selectedDifficultyId),
                    isChillMode = initial.isChillMode,
                    isMuted = initial.isMuted
                )
            }
            repository.playerStats.collect { stats ->
                applySavedCosmetics(stats)
                _uiState.update { it.copy(savedStats = stats) }
            }
        }

        viewModelScope.launch {
            billingManager.billingState.collect { bState ->
                _uiState.update { it.copy(billingState = bState) }
            }
        }

        viewModelScope.launch {
            rewardedAdManager.adState.collect { adState ->
                _uiState.update { it.copy(rewardedAdState = adState) }
            }
        }

        viewModelScope.launch {
            telemetryManager.snapshot.collect { snap ->
                _uiState.update { it.copy(telemetry = snap) }
            }
        }
    }

    private fun applySavedCosmetics(stats: SavedPlayerStats) {
        val ball = BallSkin.fromId(stats.equippedBallSkinId)
        val world = WorldSkin.fromId(stats.equippedWorldSkinId)
        worldEngine.applyCosmetics(ball, world)
    }

    fun openShop() {
        billingManager.clearStatusMessage()
        billingManager.queryCatalogAndPurchases()
        rewardedAdManager.initializeAndPreload()
        telemetryManager.logEvent("shop_open")
        _uiState.update { it.copy(isShopOpen = true, isDiagnosticsOpen = false, shopFeedback = null) }
    }

    fun closeShop() {
        _uiState.update { it.copy(isShopOpen = false, shopFeedback = null) }
    }

    fun openDiagnostics() {
        telemetryManager.updateRuntimeMetrics(worldEngine.currentFps, worldEngine.droppedFramesCount)
        _uiState.update { it.copy(isDiagnosticsOpen = true, isShopOpen = false) }
    }

    fun closeDiagnostics() {
        _uiState.update { it.copy(isDiagnosticsOpen = false) }
    }

    fun clearDiagnosticsLogs() {
        telemetryManager.clearLogs()
    }

    fun reportRuntimeMetrics() {
        telemetryManager.updateRuntimeMetrics(worldEngine.currentFps, worldEngine.droppedFramesCount)
    }

    fun purchaseVipProduct(activity: Activity, productId: String) {
        _uiState.update { it.copy(shopFeedback = null) }
        billingManager.launchPurchase(activity, productId)
    }

    fun restorePurchases() {
        _uiState.update { it.copy(shopFeedback = null) }
        billingManager.restorePurchases(userInitiated = true)
    }

    fun unlockItemWithGems(itemId: String, cost: Int, isBall: Boolean) {
        viewModelScope.launch {
            val success = repository.unlockItemWithGems(itemId, cost)
            if (success) {
                if (isBall) repository.equipBallSkin(itemId) else repository.equipWorldSkin(itemId)
                telemetryManager.logEvent("gem_unlock", mapOf("item" to itemId, "cost" to cost))
                _uiState.update { it.copy(shopFeedback = "تم فتح وتجهيز العنصر بنجاح! ✨") }
            } else {
                _uiState.update { it.copy(shopFeedback = "جواهرك غير كافية — شاهد إعلان مكافأة أو العب لجمع الجواهر") }
            }
        }
    }

    fun equipBallSkin(skin: BallSkin) {
        viewModelScope.launch {
            repository.equipBallSkin(skin.id)
            telemetryManager.logEvent("equip_ball", mapOf("skin" to skin.id))
            _uiState.update { it.copy(shopFeedback = "تم تجهيز ${skin.arabicName}") }
        }
    }

    fun equipWorldSkin(world: WorldSkin) {
        viewModelScope.launch {
            repository.equipWorldSkin(world.id)
            telemetryManager.logEvent("equip_world", mapOf("world" to world.id))
            _uiState.update { it.copy(shopFeedback = "تم تفعيل خلفية ${world.arabicName}") }
        }
    }

    fun watchRewardedAdForGems(activity: Activity, rewardAmount: Int, source: String) {
        rewardedAdManager.showRewardedAd(
            activity = activity,
            rewardGemsAmount = rewardAmount,
            sourceTag = source,
            onRewardEarned = { earned ->
                viewModelScope.launch {
                    repository.addNeonGems(earned)
                    _uiState.update { it.copy(shopFeedback = "حصلت على +$earned جوهرة نيون! 💎") }
                }
            },
            onUnavailable = {
                _uiState.update {
                    it.copy(shopFeedback = "الإعلان قيد التجهيز حالياً — حاول مرة أخرى خلال لحظات")
                }
            }
        )
    }

    fun selectTrack(track: SongTrack) {
        _uiState.update { it.copy(selectedTrack = track, customSongError = null) }
        telemetryManager.logEvent("select_track", mapOf("track" to track.id))
        persistCurrentSettings()
    }

    fun selectDifficulty(difficulty: DifficultyMode) {
        _uiState.update { it.copy(selectedDifficulty = difficulty) }
        telemetryManager.logEvent("select_difficulty", mapOf("mode" to difficulty.id))
        persistCurrentSettings()
    }

    fun setChillMode(enabled: Boolean) {
        _uiState.update { it.copy(isChillMode = enabled) }
        worldEngine.setChillModeLive(enabled)
        telemetryManager.logEvent("toggle_chill_mode", mapOf("enabled" to enabled))
        viewModelScope.launch {
            repository.saveChillMode(enabled)
        }
    }

    fun toggleMute() {
        val nextMuted = !_uiState.value.isMuted
        _uiState.update { it.copy(isMuted = nextMuted) }
        audioCoordinator.setMuted(nextMuted)
        viewModelScope.launch {
            repository.saveMuted(nextMuted)
        }
    }

    fun toggleCustomLoop(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(customSong = state.customSong?.copy(loopEnabled = enabled))
        }
    }

    fun onCustomAudioPicked(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzingCustomSong = true, customSongError = null) }
            try {
                val loopPref = _uiState.value.customSong?.loopEnabled ?: true
                val metadata = audioCoordinator.analyzeCustomSong(uri, loopPref)
                telemetryManager.logEvent(
                    "custom_song_loaded",
                    mapOf("bpm" to metadata.detectedBpm, "durationSec" to (metadata.durationMs / 1000))
                )
                _uiState.update {
                    it.copy(
                        customSong = metadata,
                        selectedTrack = SongTrack.CUSTOM_SONG,
                        isAnalyzingCustomSong = false,
                        customSongError = null
                    )
                }
            } catch (e: Exception) {
                telemetryManager.recordError("CustomAudio", "Failed to analyze uploaded audio", e)
                _uiState.update {
                    it.copy(
                        isAnalyzingCustomSong = false,
                        customSongError = "تعذر قراءة الملف الصوتي، جرب ملف MP3 أو WAV آخر"
                    )
                }
            }
        }
    }

    fun startGame() {
        val state = _uiState.value
        latestRunIsNewRecord = false
        val trackToPlay = if (state.selectedTrack.isCustom && state.customSong == null) {
            SongTrack.ENDLESS_MEGA_MIX
        } else {
            state.selectedTrack
        }
        telemetryManager.logEvent(
            "run_start",
            mapOf(
                "track" to trackToPlay.id,
                "difficulty" to state.selectedDifficulty.id,
                "chill" to state.isChillMode,
                "ball" to state.savedStats.equippedBallSkinId
            )
        )
        _uiState.update { it.copy(isShopOpen = false, isDiagnosticsOpen = false) }
        worldEngine.startNewRun(
            track = trackToPlay,
            customSong = state.customSong,
            difficultyMode = state.selectedDifficulty,
            chillMode = state.isChillMode,
            isMuted = state.isMuted
        )
        syncHudFromEngine()
    }

    fun pauseGame() {
        if (worldEngine.phase == GamePhase.PLAYING) {
            worldEngine.setPaused(true)
            syncHudFromEngine()
        }
    }

    fun resumeGame() {
        if (worldEngine.phase == GamePhase.PAUSED) {
            worldEngine.setPaused(false)
            syncHudFromEngine()
        }
    }

    fun returnToMenu() {
        latestRunIsNewRecord = false
        worldEngine.returnToMenu()
        syncHudFromEngine()
    }

    fun onAppBackgrounded() {
        if (worldEngine.phase == GamePhase.PLAYING) {
            pauseGame()
        }
    }

    fun syncHudFromEngine() {
        val snapshot = worldEngine.buildHudSnapshot(isNewHighScore = latestRunIsNewRecord)
        if (_uiState.value.hud != snapshot) {
            _uiState.update { it.copy(hud = snapshot) }
        }
    }

    private fun handleRunFinished(
        score: Int,
        maxCombo: Int,
        survivalSeconds: Int,
        perfectHits: Int,
        earnedGems: Int
    ) {
        telemetryManager.logEvent(
            "run_end",
            mapOf(
                "score" to score,
                "maxCombo" to maxCombo,
                "survivalSec" to survivalSeconds,
                "perfects" to perfectHits,
                "gems" to earnedGems
            )
        )
        viewModelScope.launch {
            val isNewRecord = repository.saveRunResult(
                score = score,
                maxCombo = maxCombo,
                survivalSeconds = survivalSeconds,
                earnedGems = earnedGems
            )
            latestRunIsNewRecord = isNewRecord
            syncHudFromEngine()
        }
    }

    private fun persistCurrentSettings() {
        val state = _uiState.value
        viewModelScope.launch {
            val trackIdToSave = if (state.selectedTrack.isCustom) {
                SongTrack.ENDLESS_MEGA_MIX.id
            } else {
                state.selectedTrack.id
            }
            repository.saveSettings(
                trackId = trackIdToSave,
                difficultyId = state.selectedDifficulty.id,
                isChillMode = state.isChillMode,
                isMuted = state.isMuted
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioCoordinator.stop()
        billingManager.release()
    }
}

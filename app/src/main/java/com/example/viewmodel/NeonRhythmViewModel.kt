package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.RhythmAudioCoordinator
import com.example.data.CustomSongMetadata
import com.example.data.DifficultyMode
import com.example.data.SavedPlayerStats
import com.example.data.ScorePreferencesRepository
import com.example.data.SongTrack
import com.example.game.GameHudSnapshot
import com.example.game.GamePhase
import com.example.game.RhythmWorldEngine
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
    val hud: GameHudSnapshot = GameHudSnapshot()
)

class NeonRhythmViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ScorePreferencesRepository(application.applicationContext)
    val audioCoordinator = RhythmAudioCoordinator(application.applicationContext)
    val worldEngine = RhythmWorldEngine(audioCoordinator)

    private val _uiState = MutableStateFlow(NeonRhythmUiState())
    val uiState: StateFlow<NeonRhythmUiState> = _uiState.asStateFlow()

    private var latestRunIsNewRecord: Boolean = false

    init {
        worldEngine.onGameOver = { score, maxCombo, survivalSeconds, _ ->
            handleRunFinished(score, maxCombo, survivalSeconds)
        }

        viewModelScope.launch {
            val initial = repository.playerStats.first()
            _uiState.update {
                it.copy(
                    savedStats = initial,
                    selectedTrack = SongTrack.fromId(initial.selectedTrackId),
                    selectedDifficulty = DifficultyMode.fromId(initial.selectedDifficultyId),
                    isChillMode = initial.isChillMode,
                    isMuted = initial.isMuted
                )
            }
            // Continuously observe DataStore changes
            repository.playerStats.collect { stats ->
                _uiState.update { it.copy(savedStats = stats) }
            }
        }
    }

    fun selectTrack(track: SongTrack) {
        _uiState.update { it.copy(selectedTrack = track, customSongError = null) }
        persistCurrentSettings()
    }

    fun selectDifficulty(difficulty: DifficultyMode) {
        _uiState.update { it.copy(selectedDifficulty = difficulty) }
        persistCurrentSettings()
    }

    fun setChillMode(enabled: Boolean) {
        _uiState.update { it.copy(isChillMode = enabled) }
        worldEngine.setChillModeLive(enabled)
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
                _uiState.update {
                    it.copy(
                        customSong = metadata,
                        selectedTrack = SongTrack.CUSTOM_SONG,
                        isAnalyzingCustomSong = false,
                        customSongError = null
                    )
                }
            } catch (_: Exception) {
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

    private fun handleRunFinished(score: Int, maxCombo: Int, survivalSeconds: Int) {
        viewModelScope.launch {
            val isNewRecord = repository.saveRunResult(
                score = score,
                maxCombo = maxCombo,
                survivalSeconds = survivalSeconds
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
    }
}

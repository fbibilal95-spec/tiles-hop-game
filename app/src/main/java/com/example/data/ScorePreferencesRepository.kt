package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.neonPulseDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "neon_pulse_storage"
)

class ScorePreferencesRepository(private val context: Context) {

    private object Keys {
        val HIGH_SCORE = intPreferencesKey("high_score")
        val MAX_COMBO = intPreferencesKey("max_combo")
        val BEST_SURVIVAL_SECONDS = intPreferencesKey("best_survival_seconds")
        val SELECTED_TRACK = stringPreferencesKey("selected_track")
        val SELECTED_DIFFICULTY = stringPreferencesKey("selected_difficulty")
        val CHILL_MODE = booleanPreferencesKey("chill_mode")
        val IS_MUTED = booleanPreferencesKey("is_muted")
    }

    val playerStats: Flow<SavedPlayerStats> = context.neonPulseDataStore.data.map { prefs ->
        SavedPlayerStats(
            highScore = prefs[Keys.HIGH_SCORE] ?: 0,
            maxCombo = prefs[Keys.MAX_COMBO] ?: 0,
            bestSurvivalSeconds = prefs[Keys.BEST_SURVIVAL_SECONDS] ?: 0,
            selectedTrackId = prefs[Keys.SELECTED_TRACK] ?: SongTrack.ENDLESS_MEGA_MIX.id,
            selectedDifficultyId = prefs[Keys.SELECTED_DIFFICULTY] ?: DifficultyMode.ENDLESS_HEARTS.id,
            isChillMode = prefs[Keys.CHILL_MODE] ?: false,
            isMuted = prefs[Keys.IS_MUTED] ?: false
        )
    }

    suspend fun saveRunResult(score: Int, maxCombo: Int, survivalSeconds: Int): Boolean {
        var isNewHighScore = false
        context.neonPulseDataStore.edit { prefs ->
            val prevHigh = prefs[Keys.HIGH_SCORE] ?: 0
            if (score > prevHigh) {
                prefs[Keys.HIGH_SCORE] = score
                isNewHighScore = true
            }
            val prevCombo = prefs[Keys.MAX_COMBO] ?: 0
            if (maxCombo > prevCombo) {
                prefs[Keys.MAX_COMBO] = maxCombo
            }
            val prevSurvival = prefs[Keys.BEST_SURVIVAL_SECONDS] ?: 0
            if (survivalSeconds > prevSurvival) {
                prefs[Keys.BEST_SURVIVAL_SECONDS] = survivalSeconds
            }
        }
        return isNewHighScore
    }

    suspend fun saveSettings(
        trackId: String,
        difficultyId: String,
        isChillMode: Boolean,
        isMuted: Boolean
    ) {
        context.neonPulseDataStore.edit { prefs ->
            prefs[Keys.SELECTED_TRACK] = trackId
            prefs[Keys.SELECTED_DIFFICULTY] = difficultyId
            prefs[Keys.CHILL_MODE] = isChillMode
            prefs[Keys.IS_MUTED] = isMuted
        }
    }

    suspend fun saveMuted(isMuted: Boolean) {
        context.neonPulseDataStore.edit { prefs ->
            prefs[Keys.IS_MUTED] = isMuted
        }
    }

    suspend fun saveChillMode(isChillMode: Boolean) {
        context.neonPulseDataStore.edit { prefs ->
            prefs[Keys.CHILL_MODE] = isChillMode
        }
    }
}

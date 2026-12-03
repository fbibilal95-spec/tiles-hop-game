package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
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
        val NEON_GEMS = intPreferencesKey("neon_gems")
        val OWNED_ITEMS = stringSetPreferencesKey("owned_items")
        val EQUIPPED_BALL_SKIN = stringPreferencesKey("equipped_ball_skin")
        val EQUIPPED_WORLD_SKIN = stringPreferencesKey("equipped_world_skin")
    }

    val playerStats: Flow<SavedPlayerStats> = context.neonPulseDataStore.data.map { prefs ->
        val owned = (prefs[Keys.OWNED_ITEMS] ?: emptySet()) + ShopProducts.defaultOwnedIds
        SavedPlayerStats(
            highScore = prefs[Keys.HIGH_SCORE] ?: 0,
            maxCombo = prefs[Keys.MAX_COMBO] ?: 0,
            bestSurvivalSeconds = prefs[Keys.BEST_SURVIVAL_SECONDS] ?: 0,
            selectedTrackId = prefs[Keys.SELECTED_TRACK] ?: SongTrack.ENDLESS_MEGA_MIX.id,
            selectedDifficultyId = prefs[Keys.SELECTED_DIFFICULTY] ?: DifficultyMode.ENDLESS_HEARTS.id,
            isChillMode = prefs[Keys.CHILL_MODE] ?: false,
            isMuted = prefs[Keys.IS_MUTED] ?: false,
            neonGems = prefs[Keys.NEON_GEMS] ?: 100,
            ownedItemIds = owned,
            equippedBallSkinId = prefs[Keys.EQUIPPED_BALL_SKIN] ?: BallSkin.NEON_CLASSIC.id,
            equippedWorldSkinId = prefs[Keys.EQUIPPED_WORLD_SKIN] ?: WorldSkin.DYNAMIC_SYNTHWAVE.id
        )
    }

    suspend fun saveRunResult(
        score: Int,
        maxCombo: Int,
        survivalSeconds: Int,
        earnedGems: Int
    ): Boolean {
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
            if (earnedGems > 0) {
                val curGems = prefs[Keys.NEON_GEMS] ?: 100
                prefs[Keys.NEON_GEMS] = curGems + earnedGems
            }
        }
        return isNewHighScore
    }

    suspend fun addNeonGems(amount: Int) {
        if (amount <= 0) return
        context.neonPulseDataStore.edit { prefs ->
            val curGems = prefs[Keys.NEON_GEMS] ?: 100
            prefs[Keys.NEON_GEMS] = curGems + amount
        }
    }

    suspend fun unlockItemWithGems(itemId: String, cost: Int): Boolean {
        var unlocked = false
        context.neonPulseDataStore.edit { prefs ->
            val curGems = prefs[Keys.NEON_GEMS] ?: 100
            val owned = (prefs[Keys.OWNED_ITEMS] ?: emptySet()) + ShopProducts.defaultOwnedIds
            if (itemId in owned) {
                unlocked = true
            } else if (curGems >= cost) {
                prefs[Keys.NEON_GEMS] = curGems - cost
                prefs[Keys.OWNED_ITEMS] = owned + itemId
                unlocked = true
            }
        }
        return unlocked
    }

    suspend fun grantPurchasedItems(itemIds: Set<String>, bonusGems: Int = 0) {
        context.neonPulseDataStore.edit { prefs ->
            val owned = (prefs[Keys.OWNED_ITEMS] ?: emptySet()) + ShopProducts.defaultOwnedIds
            prefs[Keys.OWNED_ITEMS] = owned + itemIds
            if (bonusGems > 0) {
                val curGems = prefs[Keys.NEON_GEMS] ?: 100
                prefs[Keys.NEON_GEMS] = curGems + bonusGems
            }
        }
    }

    suspend fun equipBallSkin(ballSkinId: String) {
        context.neonPulseDataStore.edit { prefs ->
            prefs[Keys.EQUIPPED_BALL_SKIN] = ballSkinId
        }
    }

    suspend fun equipWorldSkin(worldSkinId: String) {
        context.neonPulseDataStore.edit { prefs ->
            prefs[Keys.EQUIPPED_WORLD_SKIN] = worldSkinId
        }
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

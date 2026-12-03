package com.example.data

import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

enum class SongTrack(
    val id: String,
    val title: String,
    val arabicSubtitle: String,
    val bpm: Int,
    val genreTag: String,
    val initialThemeIndex: Int,
    val isEndlessMix: Boolean = false,
    val isCustom: Boolean = false
) {
    CYBER_PHONK(
        id = "cyber_phonk",
        title = "Cyber Phonk Rush",
        arabicSubtitle = "فونك سريع مع Bass ثقيل وDrop حماسي",
        bpm = 130,
        genreTag = "PHONK",
        initialThemeIndex = 2
    ),
    ORIENTAL_ELECTRO(
        id = "oriental_electro",
        title = "Oriental Electro Beats",
        arabicSubtitle = "إلكتروني بلمسة شرقية وإيقاع راقص",
        bpm = 124,
        genreTag = "ORIENTAL",
        initialThemeIndex = 0
    ),
    NEON_SUNSET(
        id = "neon_sunset",
        title = "Neon Sunset Synthwave",
        arabicSubtitle = "ألحان Synthwave متناغمة ومشرقة",
        bpm = 118,
        genreTag = "SYNTHWAVE",
        initialThemeIndex = 0
    ),
    HYPER_BASS(
        id = "hyper_bass",
        title = "Hyper Bass Drop",
        arabicSubtitle = "سرعة فائقة وإيقاع قوي للمحترفين",
        bpm = 138,
        genreTag = "HYPER",
        initialThemeIndex = 1
    ),
    MIDNIGHT_TECHNO(
        id = "midnight_techno",
        title = "Midnight Techno Pulse",
        arabicSubtitle = "تكنو ليلي مستمر ومتصاعد الإيقاع",
        bpm = 132,
        genreTag = "TECHNO",
        initialThemeIndex = 3
    ),
    ENDLESS_MEGA_MIX(
        id = "endless_mega_mix",
        title = "Endless Mega Mix",
        arabicSubtitle = "خلط لا نهائي متواصل لجميع المقطوعات",
        bpm = 128,
        genreTag = "DJ MIX ∞",
        initialThemeIndex = 1,
        isEndlessMix = true
    ),
    CUSTOM_SONG(
        id = "custom_song",
        title = "أغنيتك الخاصة",
        arabicSubtitle = "ملف صوتي مرفوع من جهازك",
        bpm = 124,
        genreTag = "CUSTOM",
        initialThemeIndex = 2,
        isCustom = true
    );

    companion object {
        val builtInTracks: List<SongTrack> = listOf(
            ENDLESS_MEGA_MIX,
            CYBER_PHONK,
            ORIENTAL_ELECTRO,
            NEON_SUNSET,
            HYPER_BASS,
            MIDNIGHT_TECHNO
        )

        val mixSequence: List<SongTrack> = listOf(
            CYBER_PHONK,
            ORIENTAL_ELECTRO,
            NEON_SUNSET,
            HYPER_BASS,
            MIDNIGHT_TECHNO
        )

        fun fromId(id: String?): SongTrack {
            return entries.firstOrNull { it.id == id } ?: ENDLESS_MEGA_MIX
        }
    }
}

enum class DifficultyMode(
    val id: String,
    val speedMultiplier: Float,
    val tileWidthMultiplier: Float,
    val startingHearts: Int,
    val scoreMultiplier: Float
) {
    NORMAL(
        id = "normal",
        speedMultiplier = 1.0f,
        tileWidthMultiplier = 1.05f,
        startingHearts = 1,
        scoreMultiplier = 1.0f
    ),
    FAST(
        id = "fast",
        speedMultiplier = 1.18f,
        tileWidthMultiplier = 0.94f,
        startingHearts = 1,
        scoreMultiplier = 1.5f
    ),
    ENDLESS_HEARTS(
        id = "endless_hearts",
        speedMultiplier = 1.04f,
        tileWidthMultiplier = 1.04f,
        startingHearts = 3,
        scoreMultiplier = 1.2f
    );

    companion object {
        fun fromId(id: String?): DifficultyMode {
            return entries.firstOrNull { it.id == id } ?: ENDLESS_HEARTS
        }
    }
}

data class NeonThemePalette(
    val nameArabic: String,
    val skyTop: Color,
    val skyMid: Color,
    val skyHorizon: Color,
    val primaryNeon: Color,
    val secondaryNeon: Color,
    val accentGlow: Color,
    val tileFill: Color,
    val palmLeaf: Color,
    val palmTrunk: Color,
    val mountainLine: Color,
    val ballCore: Color,
    val ballGlow: Color
) {
    companion object {
        val FIERY_SUNSET = NeonThemePalette(
            nameArabic = "الغروب الناري",
            skyTop = Color(0xFF160526),
            skyMid = Color(0xFF3E0F4E),
            skyHorizon = Color(0xFFFF5E1A),
            primaryNeon = Color(0xFFFF6D1F),
            secondaryNeon = Color(0xFFFFD166),
            accentGlow = Color(0xFFB5179E),
            tileFill = Color(0xAA290D2E),
            palmLeaf = Color(0xFFFF8C2E),
            palmTrunk = Color(0xFFD92B9B),
            mountainLine = Color(0xFFFF9F1C),
            ballCore = Color(0xFFFFF3C4),
            ballGlow = Color(0xFFFF6D1F)
        )

        val ELECTRIC_BLUE = NeonThemePalette(
            nameArabic = "الأزرق الكهربائي",
            skyTop = Color(0xFF040B24),
            skyMid = Color(0xFF0A1D4D),
            skyHorizon = Color(0xFF0096FF),
            primaryNeon = Color(0xFF00F5FF),
            secondaryNeon = Color(0xFF3B82F6),
            accentGlow = Color(0xFF60EFFF),
            tileFill = Color(0xAA081B3B),
            palmLeaf = Color(0xFF00F5FF),
            palmTrunk = Color(0xFF2563EB),
            mountainLine = Color(0xFF38BDF8),
            ballCore = Color(0xFFE0FFFF),
            ballGlow = Color(0xFF00E5FF)
        )

        val CYBERPUNK = NeonThemePalette(
            nameArabic = "سايبر بانك",
            skyTop = Color(0xFF120424),
            skyMid = Color(0xFF2A0845),
            skyHorizon = Color(0xFFFF1E8E),
            primaryNeon = Color(0xFFFF2A9D),
            secondaryNeon = Color(0xFF9D4EDD),
            accentGlow = Color(0xFF00F5FF),
            tileFill = Color(0xAA230A38),
            palmLeaf = Color(0xFFFF3CAC),
            palmTrunk = Color(0xFF9B30FF),
            mountainLine = Color(0xFFFF4DA6),
            ballCore = Color(0xFFFFE3F3),
            ballGlow = Color(0xFFFF1E8E)
        )

        val DIGITAL_EMERALD = NeonThemePalette(
            nameArabic = "الزمرد الرقمي",
            skyTop = Color(0xFF031416),
            skyMid = Color(0xFF062C2E),
            skyHorizon = Color(0xFF00C9A7),
            primaryNeon = Color(0xFF00FF9D),
            secondaryNeon = Color(0xFF00E1D9),
            accentGlow = Color(0xFF72EFDD),
            tileFill = Color(0xAA062624),
            palmLeaf = Color(0xFF00FF9D),
            palmTrunk = Color(0xFF00C9A7),
            mountainLine = Color(0xFF2EC4B6),
            ballCore = Color(0xFFD8FFF0),
            ballGlow = Color(0xFF00FF9D)
        )

        val allThemes: List<NeonThemePalette> = listOf(
            FIERY_SUNSET,
            ELECTRIC_BLUE,
            CYBERPUNK,
            DIGITAL_EMERALD
        )

        fun lerpPalette(a: NeonThemePalette, b: NeonThemePalette, t: Float): NeonThemePalette {
            val f = t.coerceIn(0f, 1f)
            return NeonThemePalette(
                nameArabic = if (f < 0.5f) a.nameArabic else b.nameArabic,
                skyTop = lerp(a.skyTop, b.skyTop, f),
                skyMid = lerp(a.skyMid, b.skyMid, f),
                skyHorizon = lerp(a.skyHorizon, b.skyHorizon, f),
                primaryNeon = lerp(a.primaryNeon, b.primaryNeon, f),
                secondaryNeon = lerp(a.secondaryNeon, b.secondaryNeon, f),
                accentGlow = lerp(a.accentGlow, b.accentGlow, f),
                tileFill = lerp(a.tileFill, b.tileFill, f),
                palmLeaf = lerp(a.palmLeaf, b.palmLeaf, f),
                palmTrunk = lerp(a.palmTrunk, b.palmTrunk, f),
                mountainLine = lerp(a.mountainLine, b.mountainLine, f),
                ballCore = lerp(a.ballCore, b.ballCore, f),
                ballGlow = lerp(a.ballGlow, b.ballGlow, f)
            )
        }
    }
}

data class CustomSongMetadata(
    val uri: Uri,
    val displayName: String,
    val detectedBpm: Int,
    val energyProfile: FloatArray,
    val durationMs: Long,
    val loopEnabled: Boolean = true
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CustomSongMetadata) return false
        return uri == other.uri &&
            displayName == other.displayName &&
            detectedBpm == other.detectedBpm &&
            durationMs == other.durationMs &&
            loopEnabled == other.loopEnabled
    }

    override fun hashCode(): Int {
        var result = uri.hashCode()
        result = 31 * result + displayName.hashCode()
        result = 31 * result + detectedBpm
        result = 31 * result + durationMs.hashCode()
        result = 31 * result + loopEnabled.hashCode()
        return result
    }
}

data class SavedPlayerStats(
    val highScore: Int = 0,
    val maxCombo: Int = 0,
    val bestSurvivalSeconds: Int = 0,
    val selectedTrackId: String = SongTrack.ENDLESS_MEGA_MIX.id,
    val selectedDifficultyId: String = DifficultyMode.ENDLESS_HEARTS.id,
    val isChillMode: Boolean = false,
    val isMuted: Boolean = false
)

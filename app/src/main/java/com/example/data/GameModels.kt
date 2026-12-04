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

        // Exclusive Shop / VIP World Palettes
        val COSMIC_NEBULA = NeonThemePalette(
            nameArabic = "مجرة السديم",
            skyTop = Color(0xFF09031C),
            skyMid = Color(0xFF230B4E),
            skyHorizon = Color(0xFF7B2CBF),
            primaryNeon = Color(0xFFC77DFF),
            secondaryNeon = Color(0xFF00F5FF),
            accentGlow = Color(0xFFFF9E00),
            tileFill = Color(0xAA1B0A3A),
            palmLeaf = Color(0xFFE0AAFF),
            palmTrunk = Color(0xFF7B2CBF),
            mountainLine = Color(0xFFC77DFF),
            ballCore = Color(0xFFF3E5FF),
            ballGlow = Color(0xFFC77DFF)
        )

        val GOLDEN_PHARAOH = NeonThemePalette(
            nameArabic = "الفرعون الذهبي VIP",
            skyTop = Color(0xFF140C02),
            skyMid = Color(0xFF331E05),
            skyHorizon = Color(0xFFFFB703),
            primaryNeon = Color(0xFFFFD166),
            secondaryNeon = Color(0xFF00E5FF),
            accentGlow = Color(0xFFFF9F1C),
            tileFill = Color(0xAA2B1B05),
            palmLeaf = Color(0xFFFFD166),
            palmTrunk = Color(0xFFE09F3E),
            mountainLine = Color(0xFFFFD166),
            ballCore = Color(0xFFFFF8DC),
            ballGlow = Color(0xFFFFB703)
        )

        val TOKYO_OVERDRIVE = NeonThemePalette(
            nameArabic = "طوكيو أوفردرايف VIP",
            skyTop = Color(0xFF0D0214),
            skyMid = Color(0xFF28052E),
            skyHorizon = Color(0xFFFF0054),
            primaryNeon = Color(0xFFFF0054),
            secondaryNeon = Color(0xFF00F5FF),
            accentGlow = Color(0xFFFFBE0B),
            tileFill = Color(0xAA1F0524),
            palmLeaf = Color(0xFF00F5FF),
            palmTrunk = Color(0xFFFF0054),
            mountainLine = Color(0xFFFF0054),
            ballCore = Color(0xFFFFE5EC),
            ballGlow = Color(0xFFFF0054)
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

enum class BallVisualEffect {
    CLASSIC,
    STARLIGHT_HALO,
    SOLAR_CORONA,
    CYBER_PRISM_RINGS,
    EMERALD_DRAGON_AURA
}

enum class BallSkin(
    val id: String,
    val arabicName: String,
    val arabicDescription: String,
    val coreColor: Color?,
    val glowColor: Color?,
    val rimColor: Color?,
    val effect: BallVisualEffect,
    val isVipBilling: Boolean,
    val playProductId: String?,
    val gemCost: Int,
    val fallbackPriceLabel: String
) {
    NEON_CLASSIC(
        id = "ball_classic",
        arabicName = "كرة النيون الكلاسيكية",
        arabicDescription = "تتغير ألوانها ديناميكياً مع كل Beat Drop",
        coreColor = null,
        glowColor = null,
        rimColor = null,
        effect = BallVisualEffect.CLASSIC,
        isVipBilling = false,
        playProductId = null,
        gemCost = 0,
        fallbackPriceLabel = "مجاني"
    ),
    PLASMA_STARLIGHT(
        id = "ball_plasma_starlight",
        arabicName = "نجم البلازما",
        arabicDescription = "هالة نجمية زرقاء-بنفسجية متوهجة قابلة للفتح بالجواهر",
        coreColor = Color(0xFFE0FBFF),
        glowColor = Color(0xFF7B2CBF),
        rimColor = Color(0xFF00F5FF),
        effect = BallVisualEffect.STARLIGHT_HALO,
        isVipBilling = false,
        playProductId = null,
        gemCost = 300,
        fallbackPriceLabel = "300 جوهرة"
    ),
    SOLAR_NOVA_VIP(
        id = "vip_ball_solar_nova",
        arabicName = "شمس السوبرنوفا VIP",
        arabicDescription = "كرة لهب ذهبي مع حلقات طاقة شمسية متفجرة وأثر ناري",
        coreColor = Color(0xFFFFF8D6),
        glowColor = Color(0xFFFF6B00),
        rimColor = Color(0xFFFFD166),
        effect = BallVisualEffect.SOLAR_CORONA,
        isVipBilling = true,
        playProductId = "vip_ball_solar_nova",
        gemCost = 0,
        fallbackPriceLabel = "$1.99"
    ),
    CYBER_PRISM_VIP(
        id = "vip_ball_cyber_prism",
        arabicName = "المنشور السيبراني VIP",
        arabicDescription = "مدارات ليزرية دوارة ثنائية الألوان بتأثير نيون فاخر",
        coreColor = Color(0xFFFFFFFF),
        glowColor = Color(0xFFFF1E8E),
        rimColor = Color(0xFF00F5FF),
        effect = BallVisualEffect.CYBER_PRISM_RINGS,
        isVipBilling = true,
        playProductId = "vip_ball_cyber_prism",
        gemCost = 0,
        fallbackPriceLabel = "$2.49"
    ),
    EMERALD_DRAGON_VIP(
        id = "vip_ball_emerald_dragon",
        arabicName = "تنين الزمرد VIP",
        arabicDescription = "هالة زمردية مشتعلة مع نبض كريستالي خارق على الإيقاع",
        coreColor = Color(0xFFE6FFF5),
        glowColor = Color(0xFF00FF9D),
        rimColor = Color(0xFF00E5FF),
        effect = BallVisualEffect.EMERALD_DRAGON_AURA,
        isVipBilling = true,
        playProductId = "vip_ball_emerald_dragon",
        gemCost = 0,
        fallbackPriceLabel = "$2.99"
    );

    companion object {
        fun fromId(id: String?): BallSkin = entries.firstOrNull { it.id == id } ?: NEON_CLASSIC
    }
}

enum class WorldSkin(
    val id: String,
    val arabicName: String,
    val arabicDescription: String,
    val palette: NeonThemePalette?,
    val isVipBilling: Boolean,
    val playProductId: String?,
    val gemCost: Int,
    val fallbackPriceLabel: String
) {
    DYNAMIC_SYNTHWAVE(
        id = "world_dynamic",
        arabicName = "عوالم النيون المتغيرة",
        arabicDescription = "تنقل تلقائي بين 4 ثيمات نيون مع كل Beat Drop",
        palette = null,
        isVipBilling = false,
        playProductId = null,
        gemCost = 0,
        fallbackPriceLabel = "مجاني"
    ),
    COSMIC_NEBULA(
        id = "world_cosmic_nebula",
        arabicName = "مجرة السديم",
        arabicDescription = "سماء كونية بنفسجية فاخرة مع أفق سماوي متوهج",
        palette = NeonThemePalette.COSMIC_NEBULA,
        isVipBilling = false,
        playProductId = null,
        gemCost = 450,
        fallbackPriceLabel = "450 جوهرة"
    ),
    GOLDEN_PHARAOH_VIP(
        id = "vip_world_golden_pharaoh",
        arabicName = "أهرامات الفرعون الذهبي VIP",
        arabicDescription = "عالم ذهبي ملكي بأهرامات مضيئة وأشجار نخيل ذهبية",
        palette = NeonThemePalette.GOLDEN_PHARAOH,
        isVipBilling = true,
        playProductId = "vip_world_golden_pharaoh",
        gemCost = 0,
        fallbackPriceLabel = "$2.99"
    ),
    TOKYO_OVERDRIVE_VIP(
        id = "vip_world_tokyo_overdrive",
        arabicName = "طوكيو أوفردرايف VIP",
        arabicDescription = "أضواء قرمزية وسماوية فائقة التباين مستوحاة من سايبر طوكيو",
        palette = NeonThemePalette.TOKYO_OVERDRIVE,
        isVipBilling = true,
        playProductId = "vip_world_tokyo_overdrive",
        gemCost = 0,
        fallbackPriceLabel = "$2.99"
    );

    companion object {
        fun fromId(id: String?): WorldSkin = entries.firstOrNull { it.id == id } ?: DYNAMIC_SYNTHWAVE
    }
}

object ShopProducts {
    const val VIP_BUNDLE_ALL_ACCESS = "vip_bundle_all_access"
    const val VIP_BUNDLE_FALLBACK_PRICE = "$6.99"

    val allPlayBillingProductIds: List<String> = buildList {
        BallSkin.entries.mapNotNullTo(this) { it.playProductId }
        WorldSkin.entries.mapNotNullTo(this) { it.playProductId }
        add(VIP_BUNDLE_ALL_ACCESS)
    }

    val defaultOwnedIds: Set<String> = setOf(
        BallSkin.NEON_CLASSIC.id,
        WorldSkin.DYNAMIC_SYNTHWAVE.id
    )

    val allVipEntitlementIds: Set<String> = buildSet {
        BallSkin.entries.filter { it.isVipBilling }.forEach { add(it.id) }
        WorldSkin.entries.filter { it.isVipBilling }.forEach { add(it.id) }
        add(VIP_BUNDLE_ALL_ACCESS)
    }
}

data class CustomSongMetadata(
    val uri: Uri,
    val displayName: String,
    val detectedBpm: Int,
    val energyProfile: FloatArray,
    val durationMs: Long,
    val loopEnabled: Boolean = true,
    val beatPhaseOffsetMs: Long = 0L
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CustomSongMetadata) return false
        return uri == other.uri &&
            displayName == other.displayName &&
            detectedBpm == other.detectedBpm &&
            durationMs == other.durationMs &&
            loopEnabled == other.loopEnabled &&
            beatPhaseOffsetMs == other.beatPhaseOffsetMs
    }

    override fun hashCode(): Int {
        var result = uri.hashCode()
        result = 31 * result + displayName.hashCode()
        result = 31 * result + detectedBpm
        result = 31 * result + durationMs.hashCode()
        result = 31 * result + loopEnabled.hashCode()
        result = 31 * result + beatPhaseOffsetMs.hashCode()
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
    val isMuted: Boolean = false,
    val neonGems: Int = 100,
    val ownedItemIds: Set<String> = ShopProducts.defaultOwnedIds,
    val equippedBallSkinId: String = BallSkin.NEON_CLASSIC.id,
    val equippedWorldSkinId: String = WorldSkin.DYNAMIC_SYNTHWAVE.id
)

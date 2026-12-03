package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.BallSkin
import com.example.data.BallVisualEffect
import com.example.data.NeonThemePalette
import com.example.data.ShopProducts
import com.example.data.WorldSkin
import com.example.monetization.BillingConnectionState
import com.example.monetization.BillingUiState
import com.example.monetization.RewardedAdLoadState
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.formatArcadeNumber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonGold
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.OrbitronFontFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ShopOverlay(
    neonGems: Int,
    ownedItemIds: Set<String>,
    equippedBallSkin: BallSkin,
    equippedWorldSkin: WorldSkin,
    billingState: BillingUiState,
    adState: RewardedAdLoadState,
    shopFeedback: String?,
    activePalette: NeonThemePalette,
    onClose: () -> Unit,
    onWatchRewardedAd: () -> Unit,
    onRestorePurchases: () -> Unit,
    onBuyPlayProduct: (String) -> Unit,
    onUnlockWithGems: (itemId: String, cost: Int, isBall: Boolean) -> Unit,
    onEquipBall: (BallSkin) -> Unit,
    onEquipWorld: (WorldSkin) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD9050311)),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 580.dp)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Header: Shop Title + Gems Pill + Close Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ShoppingBag,
                        contentDescription = null,
                        tint = NeonGold,
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = stringResource(R.string.shop_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Neon Gems Counter Pill
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(NeonCyan.copy(alpha = 0.16f))
                            .border(1.dp, NeonCyan.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Diamond,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = formatArcadeNumber(neonGems),
                            fontFamily = OrbitronFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = Color.White,
                            modifier = Modifier.testTag("shop_gems_balance")
                        )
                    }

                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(Color(0x44FFFFFF))
                            .testTag("shop_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = Color.White
                        )
                    }
                }
            }

            // Google Play Billing Status + Restore Purchases Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val (statusText, statusColor) = when (billingState.connectionState) {
                    BillingConnectionState.CONNECTED -> stringResource(R.string.billing_connected) to NeonEmerald
                    BillingConnectionState.CONNECTING -> stringResource(R.string.billing_connecting) to NeonGold
                    BillingConnectionState.UNAVAILABLE -> stringResource(R.string.billing_unavailable) to Color(0xFFFF7A90)
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x33FFFFFF))
                        .clickable(onClick = onRestorePurchases)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("shop_restore_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Restore,
                        contentDescription = null,
                        tint = NeonCyan,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = stringResource(R.string.shop_restore_purchases),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }

            // Rewarded Ad Banner (+150 Neon Gems)
            NeonGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = adState != RewardedAdLoadState.SHOWING, onClick = onWatchRewardedAd)
                    .testTag("shop_watch_ad_button"),
                accentColor = NeonEmerald,
                secondaryAccent = NeonCyan,
                cornerRadius = 16.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayCircle,
                            contentDescription = null,
                            tint = NeonEmerald,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.shop_watch_ad_gems),
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            Text(
                                text = when (adState) {
                                    RewardedAdLoadState.LOADING -> stringResource(R.string.shop_ad_loading)
                                    RewardedAdLoadState.UNAVAILABLE -> stringResource(R.string.shop_ad_unavailable)
                                    else -> "إعلان مكافأة سريع لربح جواهر مجانية"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (adState == RewardedAdLoadState.READY) NeonEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (adState == RewardedAdLoadState.LOADING) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = NeonEmerald
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(NeonEmerald.copy(alpha = 0.25f))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "+150 💎",
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = NeonEmerald
                            )
                        }
                    }
                }
            }

            // Status / Feedback Banner
            val bannerMsg = shopFeedback ?: billingState.statusMessage
            AnimatedVisibility(visible = !bannerMsg.isNullOrBlank()) {
                if (!bannerMsg.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(activePalette.primaryNeon.copy(alpha = 0.2f))
                            .border(1.dp, activePalette.primaryNeon.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = bannerMsg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                    }
                }
            }

            // Category Tabs: Balls | VIP Worlds | Royal Bundle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShopTabButton(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.shop_tab_balls),
                    selected = selectedTab == 0,
                    accent = NeonCyan,
                    tag = "shop_tab_balls",
                    onClick = { selectedTab = 0 }
                )
                ShopTabButton(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.shop_tab_worlds),
                    selected = selectedTab == 1,
                    accent = NeonMagenta,
                    tag = "shop_tab_worlds",
                    onClick = { selectedTab = 1 }
                )
                ShopTabButton(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.shop_tab_bundle),
                    selected = selectedTab == 2,
                    accent = NeonGold,
                    tag = "shop_tab_bundle",
                    onClick = { selectedTab = 2 }
                )
            }

            // Scrollable Shop Content
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        BallSkin.entries.forEach { skin ->
                            val isOwned = skin.id in ownedItemIds ||
                                (skin.isVipBilling && ShopProducts.VIP_BUNDLE_ALL_ACCESS in ownedItemIds)
                            val isEquipped = equippedBallSkin == skin
                            val playPrice = skin.playProductId?.let { billingState.formattedPrices[it] }
                                ?: skin.fallbackPriceLabel
                            BallShopCard(
                                skin = skin,
                                isOwned = isOwned,
                                isEquipped = isEquipped,
                                priceLabel = playPrice,
                                canAffordGems = neonGems >= skin.gemCost,
                                onEquip = { onEquipBall(skin) },
                                onBuyVip = { skin.playProductId?.let(onBuyPlayProduct) },
                                onUnlockGems = { onUnlockWithGems(skin.id, skin.gemCost, true) }
                            )
                        }
                    }

                    1 -> {
                        WorldSkin.entries.forEach { world ->
                            val isOwned = world.id in ownedItemIds ||
                                (world.isVipBilling && ShopProducts.VIP_BUNDLE_ALL_ACCESS in ownedItemIds)
                            val isEquipped = equippedWorldSkin == world
                            val playPrice = world.playProductId?.let { billingState.formattedPrices[it] }
                                ?: world.fallbackPriceLabel
                            WorldShopCard(
                                world = world,
                                isOwned = isOwned,
                                isEquipped = isEquipped,
                                priceLabel = playPrice,
                                canAffordGems = neonGems >= world.gemCost,
                                onEquip = { onEquipWorld(world) },
                                onBuyVip = { world.playProductId?.let(onBuyPlayProduct) },
                                onUnlockGems = { onUnlockWithGems(world.id, world.gemCost, false) }
                            )
                        }
                    }

                    else -> {
                        val bundleOwned = ShopProducts.VIP_BUNDLE_ALL_ACCESS in ownedItemIds
                        val bundlePrice = billingState.formattedPrices[ShopProducts.VIP_BUNDLE_ALL_ACCESS]
                            ?: ShopProducts.VIP_BUNDLE_FALLBACK_PRICE
                        NeonGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            accentColor = NeonGold,
                            secondaryAccent = NeonMagenta,
                            cornerRadius = 22.dp,
                            contentPadding = PaddingValues(20.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.WorkspacePremium,
                                    contentDescription = null,
                                    tint = NeonGold,
                                    modifier = Modifier.size(52.dp)
                                )
                                Text(
                                    text = stringResource(R.string.shop_bundle_title),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = NeonGold
                                )
                                Text(
                                    text = stringResource(R.string.shop_bundle_desc),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                ShopItemActionButton(
                                    text = if (bundleOwned) {
                                        stringResource(R.string.shop_equipped)
                                    } else {
                                        "${stringResource(R.string.shop_buy_vip)} ($bundlePrice)"
                                    },
                                    accent = if (bundleOwned) NeonEmerald else NeonGold,
                                    filled = !bundleOwned,
                                    tag = "buy_vip_bundle_button",
                                    onClick = {
                                        if (!bundleOwned) {
                                            onBuyPlayProduct(ShopProducts.VIP_BUNDLE_ALL_ACCESS)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun ShopTabButton(
    modifier: Modifier = Modifier,
    label: String,
    selected: Boolean,
    accent: Color,
    tag: String,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .height(46.dp)
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.25f) else Color(0x66120D28))
            .border(if (selected) 1.5.dp else 1.dp, if (selected) accent else Color(0x33FFFFFF), shape)
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontSize = 12.sp,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BallShopCard(
    skin: BallSkin,
    isOwned: Boolean,
    isEquipped: Boolean,
    priceLabel: String,
    canAffordGems: Boolean,
    onEquip: () -> Unit,
    onBuyVip: () -> Unit,
    onUnlockGems: () -> Unit
) {
    val accent = skin.glowColor ?: NeonCyan
    NeonGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentColor = if (isEquipped) NeonEmerald else if (skin.isVipBilling) NeonGold else accent,
        secondaryAccent = skin.rimColor ?: NeonMagenta,
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Live Mini 3D Canvas Preview of Ball Skin
            BallSkinPreviewCanvas(skin = skin, modifier = Modifier.size(62.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = skin.arabicName,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (skin.isVipBilling) {
                        VipBadge()
                    }
                }
                Text(
                    text = skin.arabicDescription,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(4.dp))

                when {
                    isEquipped -> {
                        ShopItemActionButton(
                            text = stringResource(R.string.shop_equipped),
                            accent = NeonEmerald,
                            filled = false,
                            tag = "shop_item_${skin.id}",
                            onClick = onEquip
                        )
                    }
                    isOwned -> {
                        ShopItemActionButton(
                            text = stringResource(R.string.shop_equip),
                            accent = NeonCyan,
                            filled = true,
                            tag = "shop_item_${skin.id}",
                            onClick = onEquip
                        )
                    }
                    skin.isVipBilling -> {
                        ShopItemActionButton(
                            text = "${stringResource(R.string.shop_buy_vip)} ($priceLabel)",
                            accent = NeonGold,
                            filled = true,
                            tag = "shop_item_${skin.id}",
                            onClick = onBuyVip
                        )
                    }
                    else -> {
                        ShopItemActionButton(
                            text = "${stringResource(R.string.shop_unlock_gems)} (${skin.gemCost} 💎)",
                            accent = if (canAffordGems) NeonCyan else Color(0x88FFFFFF),
                            filled = canAffordGems,
                            tag = "shop_item_${skin.id}",
                            onClick = onUnlockGems
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorldShopCard(
    world: WorldSkin,
    isOwned: Boolean,
    isEquipped: Boolean,
    priceLabel: String,
    canAffordGems: Boolean,
    onEquip: () -> Unit,
    onBuyVip: () -> Unit,
    onUnlockGems: () -> Unit
) {
    val pal = world.palette ?: NeonThemePalette.ELECTRIC_BLUE
    NeonGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentColor = if (isEquipped) NeonEmerald else if (world.isVipBilling) NeonGold else pal.primaryNeon,
        secondaryAccent = pal.secondaryNeon,
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // World Theme Visual Gradient Preview Strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(pal.skyTop, pal.skyMid, pal.skyHorizon, pal.primaryNeon)
                        )
                    )
                    .border(1.dp, pal.primaryNeon.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = world.arabicName,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    if (world.isVipBilling) VipBadge()
                }
            }

            Text(
                text = world.arabicDescription,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            when {
                isEquipped -> {
                    ShopItemActionButton(
                        text = stringResource(R.string.shop_equipped),
                        accent = NeonEmerald,
                        filled = false,
                        tag = "shop_item_${world.id}",
                        onClick = onEquip
                    )
                }
                isOwned -> {
                    ShopItemActionButton(
                        text = stringResource(R.string.shop_equip),
                        accent = NeonCyan,
                        filled = true,
                        tag = "shop_item_${world.id}",
                        onClick = onEquip
                    )
                }
                world.isVipBilling -> {
                    ShopItemActionButton(
                        text = "${stringResource(R.string.shop_buy_vip)} ($priceLabel)",
                        accent = NeonGold,
                        filled = true,
                        tag = "shop_item_${world.id}",
                        onClick = onBuyVip
                    )
                }
                else -> {
                    ShopItemActionButton(
                        text = "${stringResource(R.string.shop_unlock_gems)} (${world.gemCost} 💎)",
                        accent = if (canAffordGems) NeonCyan else Color(0x88FFFFFF),
                        filled = canAffordGems,
                        tag = "shop_item_${world.id}",
                        onClick = onUnlockGems
                    )
                }
            }
        }
    }
}

@Composable
private fun BallSkinPreviewCanvas(skin: BallSkin, modifier: Modifier = Modifier) {
    val core = skin.coreColor ?: Color(0xFFE0FFFF)
    val glow = skin.glowColor ?: NeonCyan
    val rim = skin.rimColor ?: NeonMagenta

    Canvas(modifier = modifier) {
        val center = Offset(size.width * 0.5f, size.height * 0.5f)
        val r = size.minDimension * 0.28f

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(glow.copy(alpha = 0.7f), Color.Transparent),
                center = center,
                radius = r * 1.9f
            ),
            radius = r * 1.9f,
            center = center
        )

        if (skin.effect == BallVisualEffect.SOLAR_CORONA) {
            for (i in 0 until 8) {
                val a = i * (PI.toFloat() / 4f)
                drawLine(
                    color = NeonGold,
                    start = Offset(center.x + cos(a) * r * 0.9f, center.y + sin(a) * r * 0.9f),
                    end = Offset(center.x + cos(a) * r * 1.55f, center.y + sin(a) * r * 1.55f),
                    strokeWidth = 3f,
                    cap = StrokeCap.Round
                )
            }
        }

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White, core, glow, rim),
                center = Offset(center.x - r * 0.25f, center.y - r * 0.25f),
                radius = r * 1.3f
            ),
            radius = r,
            center = center
        )

        if (skin.effect == BallVisualEffect.CYBER_PRISM_RINGS) {
            withTransform({ rotate(degrees = -28f, pivot = center) }) {
                drawOval(
                    color = NeonCyan,
                    topLeft = Offset(center.x - r * 1.45f, center.y - r * 0.45f),
                    size = Size(r * 2.9f, r * 0.9f),
                    style = Stroke(width = 2.4f)
                )
            }
            withTransform({ rotate(degrees = 32f, pivot = center) }) {
                drawOval(
                    color = NeonMagenta,
                    topLeft = Offset(center.x - r * 1.4f, center.y - r * 0.42f),
                    size = Size(r * 2.8f, r * 0.84f),
                    style = Stroke(width = 2.2f)
                )
            }
        } else if (skin.effect == BallVisualEffect.STARLIGHT_HALO || skin.effect == BallVisualEffect.EMERALD_DRAGON_AURA) {
            drawCircle(
                color = rim.copy(alpha = 0.85f),
                radius = r * 1.35f,
                center = center,
                style = Stroke(width = 2.2f)
            )
        }
    }
}

@Composable
private fun VipBadge() {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(NeonGold.copy(alpha = 0.24f))
            .border(1.dp, NeonGold, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = stringResource(R.string.shop_vip_badge),
            fontFamily = OrbitronFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            color = NeonGold
        )
    }
}

@Composable
private fun ShopItemActionButton(
    text: String,
    accent: Color,
    filled: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(shape)
            .background(if (filled) accent else accent.copy(alpha = 0.16f))
            .border(1.dp, accent, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (!filled && accent == NeonEmerald) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = NeonEmerald,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontSize = 12.sp,
            color = if (filled) Color(0xFF070512) else Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

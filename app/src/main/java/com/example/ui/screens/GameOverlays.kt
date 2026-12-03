package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.NeonThemePalette
import com.example.game.GameHudSnapshot
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.formatArcadeNumber
import com.example.ui.components.formatSurvivalDuration
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonGold
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.OrbitronFontFamily
import java.util.Locale

@Composable
fun GameHudOverlay(
    hud: GameHudSnapshot,
    isMuted: Boolean,
    isChillMode: Boolean,
    activePalette: NeonThemePalette,
    onPause: () -> Unit,
    onToggleMute: () -> Unit
) {
    val comboScale by animateFloatAsState(
        targetValue = if (hud.combo > 0 && hud.combo % 10 == 0) 1.18f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 450f),
        label = "comboScale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        // Top Glassmorphic HUD Bar
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .widthIn(max = 580.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NeonGlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentColor = activePalette.primaryNeon,
                secondaryAccent = activePalette.secondaryNeon,
                cornerRadius = 18.dp,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Score & Combo
                    Column {
                        Text(
                            text = formatArcadeNumber(hud.score),
                            fontFamily = OrbitronFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 24.sp,
                            color = Color.White,
                            modifier = Modifier.testTag("hud_score_text")
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.label_combo),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "x${hud.combo}",
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = if (hud.combo >= 25) NeonGold else activePalette.primaryNeon,
                                modifier = Modifier
                                    .scale(comboScale)
                                    .testTag("hud_combo_text")
                            )
                        }
                    }

                    // Current Song Name & Theme Badge
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = activePalette.primaryNeon,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = hud.currentSongTitle,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = String.format(Locale.US, "%d BPM", hud.currentBpm),
                                fontFamily = OrbitronFontFamily,
                                fontSize = 10.sp,
                                color = activePalette.secondaryNeon
                            )
                            Text(
                                text = "• ${hud.currentThemeName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Mute & Pause Action Buttons (48dp touch targets)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = onToggleMute,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .background(Color(0x44FFFFFF))
                                .testTag("hud_mute_button")
                        ) {
                            Icon(
                                imageVector = if (isMuted) {
                                    Icons.AutoMirrored.Filled.VolumeOff
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                },
                                contentDescription = stringResource(
                                    if (isMuted) R.string.cd_unmute else R.string.cd_mute
                                ),
                                tint = if (isMuted) Color(0xFFFF5E7E) else Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        IconButton(
                            onClick = onPause,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .background(activePalette.primaryNeon.copy(alpha = 0.25f))
                                .border(1.dp, activePalette.primaryNeon.copy(alpha = 0.7f), CircleShape)
                                .testTag("hud_pause_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Pause,
                                contentDescription = stringResource(R.string.cd_pause),
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            // Secondary Status Row: Hearts / Chill Mode + Survival Timer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Protection / Hearts pill
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x990D0920))
                        .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    if (isChillMode) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AllInclusive,
                                contentDescription = stringResource(R.string.cd_chill_badge),
                                tint = NeonEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.chill_mode_title),
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonEmerald
                            )
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val totalSlots = hud.maxHearts.coerceAtLeast(1)
                            for (i in 1..totalSlots) {
                                Icon(
                                    imageVector = Icons.Filled.Favorite,
                                    contentDescription = stringResource(R.string.cd_heart),
                                    tint = if (i <= hud.hearts) Color(0xFFFF3E78) else Color(0x44FFFFFF),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Survival Clock
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x990D0920))
                        .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Timer,
                            contentDescription = null,
                            tint = activePalette.primaryNeon,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = formatSurvivalDuration(hud.survivalSeconds),
                            fontFamily = OrbitronFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Bottom Drag Control Hint (fades automatically after first drag)
        AnimatedVisibility(
            visible = !hud.hasDraggedOnce,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 26.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xBB0C0820))
                    .border(1.dp, activePalette.primaryNeon.copy(alpha = 0.7f), RoundedCornerShape(24.dp))
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "◄  ${stringResource(R.string.hint_drag_to_move)}  ►",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
fun PauseOverlay(
    isMuted: Boolean,
    isChillMode: Boolean,
    activePalette: NeonThemePalette,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleChillMode: (Boolean) -> Unit,
    onReturnToMenu: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB305030F))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        NeonGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp),
            accentColor = activePalette.primaryNeon,
            secondaryAccent = NeonMagenta,
            cornerRadius = 24.dp,
            contentPadding = PaddingValues(22.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.paused_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White
                )

                // Quick Chill Mode Toggle inside Pause menu
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x44FFFFFF))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = NeonEmerald
                        )
                        Text(
                            text = stringResource(R.string.chill_mode_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                    }
                    Switch(
                        checked = isChillMode,
                        onCheckedChange = onToggleChillMode,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = NeonEmerald.copy(alpha = 0.75f)
                        )
                    )
                }

                // Resume Button
                PrimaryNeonActionButton(
                    text = stringResource(R.string.btn_resume),
                    icon = Icons.Filled.PlayArrow,
                    brush = Brush.horizontalGradient(listOf(activePalette.primaryNeon, activePalette.secondaryNeon)),
                    tag = "pause_resume_button",
                    onClick = onResume
                )

                // Restart Button
                SecondaryNeonActionButton(
                    text = stringResource(R.string.btn_restart),
                    icon = Icons.Filled.Refresh,
                    accent = NeonGold,
                    tag = "pause_restart_button",
                    onClick = onRestart
                )

                // Sound Toggle + Main Menu Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SecondaryNeonActionButton(
                        modifier = Modifier.weight(1f),
                        text = stringResource(if (isMuted) R.string.cd_unmute else R.string.cd_mute),
                        icon = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        accent = NeonCyan,
                        tag = "pause_mute_button",
                        onClick = onToggleMute
                    )
                    SecondaryNeonActionButton(
                        modifier = Modifier.weight(1f),
                        text = stringResource(R.string.btn_main_menu),
                        icon = Icons.Filled.Home,
                        accent = NeonMagenta,
                        tag = "pause_menu_button",
                        onClick = onReturnToMenu
                    )
                }
            }
        }
    }
}

@Composable
fun GameOverOverlay(
    hud: GameHudSnapshot,
    highScore: Int,
    activePalette: NeonThemePalette,
    onInstantRetry: () -> Unit,
    onWatchRewardedAd: () -> Unit,
    onOpenShop: () -> Unit,
    onReturnToMenu: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xBF05030F))
            .padding(22.dp),
        contentAlignment = Alignment.Center
    ) {
        NeonGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp),
            accentColor = if (hud.isNewHighScore) NeonGold else activePalette.primaryNeon,
            secondaryAccent = NeonMagenta,
            cornerRadius = 26.dp,
            contentPadding = PaddingValues(22.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.game_over_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White
                )

                if (hud.isNewHighScore) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(NeonGold.copy(alpha = 0.22f))
                            .border(1.dp, NeonGold, RoundedCornerShape(20.dp))
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.EmojiEvents,
                            contentDescription = null,
                            tint = NeonGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.label_new_record),
                            style = MaterialTheme.typography.labelLarge,
                            color = NeonGold
                        )
                    }
                }

                // Final Score Spotlight
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.label_final_score),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatArcadeNumber(hud.score),
                        fontFamily = OrbitronFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 40.sp,
                        color = activePalette.primaryNeon,
                        modifier = Modifier.testTag("gameover_score_text")
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "${stringResource(R.string.label_high_score)}: ${formatArcadeNumber(maxOf(highScore, hud.score))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonGold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Diamond,
                                contentDescription = null,
                                tint = NeonCyan,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "+${hud.earnedGemsThisRun}",
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = NeonCyan
                            )
                        }
                    }
                }

                // 3-Metric Summary Row (Max Combo, Survival Time, Perfect Hits)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GameOverStatTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Filled.Bolt,
                        label = stringResource(R.string.label_max_combo),
                        value = "x${hud.maxComboThisRun}",
                        accent = NeonCyan
                    )
                    GameOverStatTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Filled.Timer,
                        label = stringResource(R.string.label_survival_time),
                        value = formatSurvivalDuration(hud.survivalSeconds),
                        accent = NeonMagenta
                    )
                    GameOverStatTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Filled.Star,
                        label = stringResource(R.string.label_perfect_hits),
                        value = "${hud.perfectHits}",
                        accent = NeonGold
                    )
                }

                // Rewarded Ad Button (+100 Bonus Gems)
                SecondaryNeonActionButton(
                    text = stringResource(R.string.gameover_watch_ad_revive),
                    icon = Icons.Filled.PlayCircle,
                    accent = NeonEmerald,
                    tag = "gameover_watch_ad_button",
                    onClick = onWatchRewardedAd
                )

                // One-Tap Instant Retry Button
                PrimaryNeonActionButton(
                    text = stringResource(R.string.btn_instant_retry),
                    icon = Icons.Filled.Refresh,
                    brush = Brush.horizontalGradient(
                        listOf(activePalette.primaryNeon, activePalette.accentGlow, activePalette.secondaryNeon)
                    ),
                    tag = "instant_retry_button",
                    onClick = onInstantRetry
                )

                // VIP Shop + Main Menu Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SecondaryNeonActionButton(
                        modifier = Modifier.weight(1f),
                        text = stringResource(R.string.btn_open_shop),
                        icon = Icons.Filled.ShoppingBag,
                        accent = NeonGold,
                        tag = "gameover_shop_button",
                        onClick = onOpenShop
                    )
                    SecondaryNeonActionButton(
                        modifier = Modifier.weight(1f),
                        text = stringResource(R.string.btn_main_menu),
                        icon = Icons.Filled.Home,
                        accent = Color(0xBBFFFFFF),
                        tag = "main_menu_button",
                        onClick = onReturnToMenu
                    )
                }
            }
        }
    }
}

@Composable
private fun GameOverStatTile(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x550C0820))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = value,
            fontFamily = OrbitronFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = Color.White
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PrimaryNeonActionButton(
    text: String,
    icon: ImageVector,
    brush: Brush,
    tag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(brush)
            .border(1.2.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color(0xFF070512),
                modifier = Modifier.size(24.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF070512)
            )
        }
    }
}

@Composable
private fun SecondaryNeonActionButton(
    modifier: Modifier = Modifier.fillMaxWidth(),
    text: String,
    icon: ImageVector,
    accent: Color,
    tag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x66120C28))
            .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

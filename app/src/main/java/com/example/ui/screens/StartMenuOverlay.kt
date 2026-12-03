package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.DifficultyMode
import com.example.data.NeonThemePalette
import com.example.data.SongTrack
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.formatArcadeNumber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonGold
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.OrbitronFontFamily
import com.example.viewmodel.NeonRhythmUiState
import java.util.Locale

@Composable
fun StartMenuOverlay(
    uiState: NeonRhythmUiState,
    activePalette: NeonThemePalette,
    onSelectTrack: (SongTrack) -> Unit,
    onSelectDifficulty: (DifficultyMode) -> Unit,
    onToggleChillMode: (Boolean) -> Unit,
    onToggleMute: () -> Unit,
    onUploadCustomSongClick: () -> Unit,
    onToggleCustomLoop: (Boolean) -> Unit,
    onOpenShop: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onStartGame: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0x99060412),
                        Color(0x55080518),
                        Color(0xCC060412)
                    )
                )
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 580.dp)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Scrollable menu body
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header Row: Brand Title + Mute Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.displayLarge,
                            color = Color.White
                        )
                        Text(
                            text = stringResource(R.string.app_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = activePalette.primaryNeon
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // VIP Shop Quick Button with Neon Gems count
                        Row(
                            modifier = Modifier
                                .height(46.dp)
                                .clip(RoundedCornerShape(23.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            NeonGold.copy(alpha = 0.28f),
                                            NeonMagenta.copy(alpha = 0.26f)
                                        )
                                    )
                                )
                                .border(1.2.dp, NeonGold.copy(alpha = 0.8f), RoundedCornerShape(23.dp))
                                .clickable(onClick = onOpenShop)
                                .padding(horizontal = 12.dp)
                                .testTag("menu_open_shop_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ShoppingBag,
                                contentDescription = stringResource(R.string.cd_shop),
                                tint = NeonGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.btn_open_shop),
                                style = MaterialTheme.typography.labelLarge,
                                fontSize = 12.sp,
                                color = Color.White
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Diamond,
                                    contentDescription = null,
                                    tint = NeonCyan,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = formatArcadeNumber(uiState.savedStats.neonGems),
                                    fontFamily = OrbitronFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = NeonCyan
                                )
                            }
                        }

                        IconButton(
                            onClick = onOpenDiagnostics,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .background(Color(0x99120D28))
                                .border(1.dp, NeonCyan.copy(alpha = 0.55f), CircleShape)
                                .testTag("menu_diagnostics_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Insights,
                                contentDescription = stringResource(R.string.cd_diagnostics),
                                tint = NeonCyan
                            )
                        }

                        IconButton(
                            onClick = onToggleMute,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .background(Color(0x99120D28))
                                .border(1.dp, activePalette.primaryNeon.copy(alpha = 0.6f), CircleShape)
                                .testTag("menu_mute_button")
                        ) {
                            Icon(
                                imageVector = if (uiState.isMuted) {
                                    Icons.AutoMirrored.Filled.VolumeOff
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                },
                                contentDescription = stringResource(
                                    if (uiState.isMuted) R.string.cd_unmute else R.string.cd_mute
                                ),
                                tint = if (uiState.isMuted) Color(0xFFFF5E7E) else activePalette.primaryNeon
                            )
                        }
                    }
                }

                // High Score & Max Combo Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NeonGlassCard(
                        modifier = Modifier.weight(1f),
                        accentColor = NeonGold,
                        secondaryAccent = activePalette.primaryNeon,
                        cornerRadius = 16.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.EmojiEvents,
                                contentDescription = stringResource(R.string.cd_trophy),
                                tint = NeonGold,
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.label_high_score),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatArcadeNumber(uiState.savedStats.highScore),
                                    fontFamily = OrbitronFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    NeonGlassCard(
                        modifier = Modifier.weight(1f),
                        accentColor = NeonCyan,
                        secondaryAccent = NeonMagenta,
                        cornerRadius = 16.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = stringResource(R.string.cd_bolt),
                                tint = NeonCyan,
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.label_max_combo),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "x${uiState.savedStats.maxCombo}",
                                    fontFamily = OrbitronFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = NeonCyan
                                )
                            }
                        }
                    }
                }

                // Upload Custom Song (MP3 / WAV) Card
                NeonGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = NeonMagenta,
                    secondaryAccent = NeonCyan,
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            NeonMagenta.copy(alpha = 0.25f),
                                            NeonCyan.copy(alpha = 0.18f)
                                        )
                                    )
                                )
                                .border(
                                    1.dp,
                                    NeonMagenta.copy(alpha = 0.65f),
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable(onClick = onUploadCustomSongClick)
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                                .testTag("upload_song_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.UploadFile,
                                    contentDescription = stringResource(R.string.cd_upload_audio),
                                    tint = NeonMagenta,
                                    modifier = Modifier.size(24.dp)
                                )
                                Column {
                                    Text(
                                        text = stringResource(R.string.btn_upload_song),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White
                                    )
                                    if (uiState.isAnalyzingCustomSong) {
                                        Text(
                                            text = stringResource(R.string.custom_song_analyzing),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = NeonCyan
                                        )
                                    } else if (uiState.customSong != null) {
                                        Text(
                                            text = uiState.customSong.displayName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = NeonEmerald,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            if (uiState.isAnalyzingCustomSong) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.5.dp,
                                    color = NeonCyan
                                )
                            } else if (uiState.customSong != null) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(NeonEmerald.copy(alpha = 0.2f))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "${uiState.customSong.detectedBpm} BPM",
                                        fontFamily = OrbitronFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = NeonEmerald
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = uiState.customSong != null) {
                            val custom = uiState.customSong
                            if (custom != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (uiState.selectedTrack.isCustom) {
                                                NeonEmerald.copy(alpha = 0.14f)
                                            } else {
                                                Color(0x44000000)
                                            }
                                        )
                                        .clickable { onSelectTrack(SongTrack.CUSTOM_SONG) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Repeat,
                                            contentDescription = null,
                                            tint = NeonCyan,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.custom_loop_label),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White
                                        )
                                    }
                                    Switch(
                                        checked = custom.loopEnabled,
                                        onCheckedChange = onToggleCustomLoop,
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = NeonCyan.copy(alpha = 0.7f)
                                        )
                                    )
                                }
                            }
                        }

                        if (uiState.customSongError != null) {
                            Text(
                                text = uiState.customSongError,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                // Song Selection Section
                Text(
                    text = stringResource(R.string.label_select_song),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SongTrack.builtInTracks.forEach { track ->
                        val isSelected = uiState.selectedTrack == track
                        SongTrackCard(
                            track = track,
                            isSelected = isSelected,
                            accentColor = activePalette.primaryNeon,
                            onClick = { onSelectTrack(track) }
                        )
                    }
                }

                // Difficulty & Endless Protection Section
                Text(
                    text = stringResource(R.string.label_difficulty),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DifficultyChip(
                        modifier = Modifier.weight(1f),
                        label = stringResource(R.string.difficulty_normal),
                        icon = Icons.Filled.MusicNote,
                        selected = uiState.selectedDifficulty == DifficultyMode.NORMAL,
                        accent = NeonCyan,
                        tag = "difficulty_normal",
                        onClick = { onSelectDifficulty(DifficultyMode.NORMAL) }
                    )
                    DifficultyChip(
                        modifier = Modifier.weight(1f),
                        label = stringResource(R.string.difficulty_fast),
                        icon = Icons.Filled.Speed,
                        selected = uiState.selectedDifficulty == DifficultyMode.FAST,
                        accent = NeonMagenta,
                        tag = "difficulty_fast",
                        onClick = { onSelectDifficulty(DifficultyMode.FAST) }
                    )
                    DifficultyChip(
                        modifier = Modifier.weight(1.35f),
                        label = stringResource(R.string.difficulty_endless_hearts),
                        icon = Icons.Filled.Favorite,
                        selected = uiState.selectedDifficulty == DifficultyMode.ENDLESS_HEARTS,
                        accent = NeonEmerald,
                        tag = "difficulty_endless_hearts",
                        onClick = { onSelectDifficulty(DifficultyMode.ENDLESS_HEARTS) }
                    )
                }

                // Optional Chill / Endless Protection Mode Toggle
                NeonGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = if (uiState.isChillMode) NeonEmerald else Color(0x55FFFFFF),
                    secondaryAccent = NeonCyan,
                    cornerRadius = 16.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = stringResource(R.string.cd_chill_badge),
                                tint = if (uiState.isChillMode) NeonEmerald else Color(0xAAFFFFFF),
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.chill_mode_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White
                                )
                                Text(
                                    text = stringResource(R.string.chill_mode_desc),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = uiState.isChillMode,
                            onCheckedChange = onToggleChillMode,
                            modifier = Modifier.testTag("chill_mode_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = NeonEmerald.copy(alpha = 0.75f)
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
            }

            // Primary Glowing Start Game CTA Button
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                activePalette.primaryNeon,
                                activePalette.accentGlow,
                                activePalette.secondaryNeon
                            )
                        )
                    )
                    .border(1.5.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                    .clickable(onClick = onStartGame)
                    .testTag("start_game_button"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.cd_play),
                        tint = Color(0xFF070512),
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = stringResource(R.string.btn_start_game),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF070512)
                    )
                }
            }
        }
    }
}

@Composable
private fun SongTrackCard(
    track: SongTrack,
    isSelected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val borderColor = if (isSelected) accentColor else Color(0x33FFFFFF)
    val bgBrush = if (isSelected) {
        Brush.horizontalGradient(
            colors = listOf(
                accentColor.copy(alpha = 0.28f),
                Color(0xCC120D2A)
            )
        )
    } else {
        Brush.horizontalGradient(
            colors = listOf(
                Color(0xB80E0A22),
                Color(0xB8140E2C)
            )
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bgBrush)
            .border(if (isSelected) 1.5.dp else 1.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("song_card_${track.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (isSelected) accentColor.copy(alpha = 0.25f) else Color(0x33FFFFFF)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when {
                        track.isEndlessMix -> Icons.Filled.AllInclusive
                        track.isCustom -> Icons.Filled.AudioFile
                        isSelected -> Icons.Filled.GraphicEq
                        else -> Icons.Filled.MusicNote
                    },
                    contentDescription = stringResource(R.string.cd_music_note),
                    tint = if (isSelected) accentColor else Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.arabicSubtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = String.format(Locale.US, "%d BPM", track.bpm),
                fontFamily = OrbitronFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = if (isSelected) accentColor else NeonGold
            )
            Box(
                modifier = Modifier
                    .padding(top = 3.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        if (track.isEndlessMix) NeonMagenta.copy(alpha = 0.28f)
                        else Color(0x28FFFFFF)
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = track.genreTag,
                    fontFamily = OrbitronFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (track.isEndlessMix) NeonMagenta else Color(0xDDFFFFFF)
                )
            }
        }
    }
}

@Composable
private fun DifficultyChip(
    modifier: Modifier = Modifier,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accent: Color,
    tag: String,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .background(
                if (selected) accent.copy(alpha = 0.25f) else Color(0xAA110C26)
            )
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) accent else Color(0x33FFFFFF),
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) accent else Color(0xBBFFFFFF),
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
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

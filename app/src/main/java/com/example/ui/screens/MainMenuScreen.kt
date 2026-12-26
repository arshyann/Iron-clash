package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.game.model.GameMode
import com.example.game.model.VehicleSpec
import com.example.ui.theme.EnergyCyan
import com.example.ui.theme.GunmetalGlass
import com.example.ui.theme.MoltenOrange
import com.example.ui.theme.MoltenOrangeBright
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.random.Random

@Composable
fun MainMenuScreen(
    playerName: String,
    selectedVehicle: VehicleSpec,
    selectedMode: GameMode,
    muted: Boolean,
    rayTracingEnabled: Boolean,
    onPlaySolo: () -> Unit,
    onOpenMultiplayer: () -> Unit,
    onOpenGarage: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHowToPlay: () -> Unit,
    onToggleMute: () -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_arena_hero_1798291698488)
    } else null

    val infinite = rememberInfiniteTransition(label = "embers")
    val emberPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
        label = "phase"
    )
    val embers = remember {
        val rng = Random(42)
        List(28) {
            Triple(rng.nextFloat(), rng.nextFloat(), rng.nextFloat() * 0.6f + 0.4f)
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        // Cinematic arena key art backdrop
        AsyncImage(
            model = R.drawable.img_arena_hero_1798291698488,
            contentDescription = stringResource(R.string.cd_arena_hero),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Atmospheric asymmetric dark vignette scrim for sharp menu readability
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color(0xEC080B10),
                        0.42f to Color(0xC0090D14),
                        0.72f to Color(0x45090D14),
                        1.0f to Color(0x88080B10)
                    )
                )
        )

        // Rising glowing ember sparks drifting across menu
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            embers.forEach { (sx, sy, speed) ->
                val y = ((sy - emberPhase * speed) % 1f + 1f) % 1f
                val x = (sx + emberPhase * 0.08f * speed) % 1f
                val alpha = (1f - y).coerceIn(0f, 1f) * 0.75f
                drawCircle(
                    color = Color(0xFFFF8833).copy(alpha = alpha),
                    radius = 2.5f + speed * 2.5f,
                    center = Offset(x * w, y * h)
                )
            }
        }

        // Top bar: pilot callsign & quick audio/settings icons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(GunmetalGlass)
                    .border(1.dp, SlateBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(MoltenOrange, RoundedCornerShape(4.dp))
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "$playerName  •  ${selectedVehicle.name}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextPrimary
                )
                if (rayTracingEnabled) {
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "RT ON",
                        style = MaterialTheme.typography.labelSmall,
                        color = EnergyCyan,
                        modifier = Modifier
                            .background(EnergyCyan.copy(alpha = 0.16f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                    onClick = onToggleMute,
                    modifier = Modifier
                        .background(GunmetalGlass, RoundedCornerShape(10.dp))
                        .border(1.dp, SlateBorder, RoundedCornerShape(10.dp))
                        .testTag("menu_mute_button")
                ) {
                    Icon(
                        imageVector = if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = stringResource(R.string.cd_mute),
                        tint = if (muted) TextSecondary else MoltenOrange,
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .background(GunmetalGlass, RoundedCornerShape(10.dp))
                        .border(1.dp, SlateBorder, RoundedCornerShape(10.dp))
                        .testTag("menu_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = stringResource(R.string.cd_settings),
                        tint = TextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // Left-aligned bold asymmetric military-industrial menu column
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .width(340.dp)
                .padding(start = 28.dp, top = 66.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "ARENA COMBAT  //  6-DIGIT P2P",
                    style = MaterialTheme.typography.labelSmall,
                    color = TacticalAmber,
                    letterSpacing = 2.sp
                )
                Text(
                    text = "IRONCLASH",
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 46.sp,
                        letterSpacing = 3.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = TextPrimary
                )
                Box(
                    modifier = Modifier
                        .width(116.dp)
                        .height(3.dp)
                        .background(
                            Brush.horizontalGradient(listOf(MoltenOrange, TacticalAmber, Color.Transparent))
                        )
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TacticalMenuButton(
                    label = "MULTIPLAYER",
                    subtitle = "CREATE OR JOIN 6-DIGIT ROOM",
                    icon = Icons.Default.Groups,
                    accent = MoltenOrange,
                    primary = true,
                    tag = "menu_multiplayer_button",
                    onClick = onOpenMultiplayer
                )
                TacticalMenuButton(
                    label = "PLAY PRACTICE",
                    subtitle = "SOLO ARENA • DRIFT, JUMP & FIRE",
                    icon = Icons.Default.PlayArrow,
                    accent = EnergyCyan,
                    primary = false,
                    tag = "menu_play_button",
                    onClick = onPlaySolo
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CompactMenuTile(
                        label = "GARAGE",
                        icon = Icons.Default.DirectionsCar,
                        modifier = Modifier.weight(1f).testTag("menu_garage_button"),
                        onClick = onOpenGarage
                    )
                    CompactMenuTile(
                        label = "CONTROLS",
                        icon = Icons.Default.HelpOutline,
                        modifier = Modifier.weight(1f).testTag("menu_howto_button"),
                        onClick = onOpenHowToPlay
                    )
                }
            }
        }

        // Bottom-right subtle badge showing selected mode
        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 24.dp, bottom = 18.dp)
        ) {
            Text(
                text = "MODE: ${selectedMode.label}",
                style = MaterialTheme.typography.labelSmall,
                color = TacticalAmber
            )
            Text(
                text = "${selectedVehicle.name} • ${selectedVehicle.primaryWeapon.label}",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun TacticalMenuButton(
    label: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    primary: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    val bgBrush = if (primary) {
        Brush.horizontalGradient(listOf(MoltenOrange, MoltenOrangeBright))
    } else {
        Brush.horizontalGradient(listOf(GunmetalGlass, Color(0xAA192330)))
    }
    val contentColor = if (primary) ObsidianBg else TextPrimary
    val subColor = if (primary) ObsidianBg.copy(alpha = 0.78f) else TextSecondary

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgBrush)
            .border(
                width = 1.dp,
                color = if (primary) TacticalAmber else accent.copy(alpha = 0.6f),
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp)
            .testTag(tag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (primary) ObsidianBg else accent,
            modifier = Modifier.size(26.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp),
                color = contentColor
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = subColor
            )
        }
    }
}

@Composable
private fun CompactMenuTile(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(GunmetalGlass)
            .border(1.dp, SlateBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
    ) {
        Icon(icon, contentDescription = label, tint = MoltenOrange, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp), color = TextPrimary)
    }
}

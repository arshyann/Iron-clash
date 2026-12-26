package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.model.GameMode
import com.example.game.model.HudSnapshot
import com.example.game.model.NetworkStatus
import com.example.game.model.WeaponType
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.EnergyCyan
import com.example.ui.theme.GunmetalGlass
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MoltenOrange
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RepairEmerald
import com.example.ui.theme.ShieldBlue
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun GameHudScreen(
    hud: HudSnapshot,
    playerName: String,
    network: NetworkStatus,
    showFps: Boolean,
    onJoystickChange: (Float, Float) -> Unit,
    onDriftChange: (Boolean) -> Unit,
    onBoostChange: (Boolean) -> Unit,
    onFireChange: (Boolean) -> Unit,
    onSwitchWeapon: (WeaponType) -> Unit,
    onReload: () -> Unit,
    onSpecial: () -> Unit,
    onPause: () -> Unit
) {
    val hpFrac = (hud.playerHp / hud.playerMaxHp.coerceAtLeast(1f)).coerceIn(0f, 1f)
    val oppHpFrac = (hud.opponentHp / hud.opponentMaxHp.coerceAtLeast(1f)).coerceIn(0f, 1f)

    Box(modifier = Modifier.fillMaxSize()) {
        // Low-health & incoming damage pulsing crimson vignette
        val dangerAlpha = (hud.damageFlashAlpha * 0.45f) + (if (hpFrac < 0.28f) 0.24f else 0f)
        if (dangerAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            0.45f to Color.Transparent,
                            1.0f to AlertCrimson.copy(alpha = dangerAlpha.coerceAtMost(0.65f))
                        )
                    )
            )
        }

        // Dynamic center crosshair + hit confirmation X + damage direction arc
        Box(modifier = Modifier.align(Alignment.Center)) {
            Canvas(modifier = Modifier.size(96.dp)) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val gap = 7f + (if (hud.isBoosting) 3f else 0f)
                val arm = 12f
                val crossCol = if (hud.hitMarkerAlpha > 0.1f) MoltenOrange else Color.White.copy(alpha = 0.72f)
                // Crosshair ticks
                drawLine(crossCol, c - Offset(gap + arm, 0f), c - Offset(gap, 0f), 2.5f)
                drawLine(crossCol, c + Offset(gap, 0f), c + Offset(gap + arm, 0f), 2.5f)
                drawLine(crossCol, c - Offset(0f, gap + arm), c - Offset(0f, gap), 2.5f)
                drawLine(crossCol, c + Offset(0f, gap), c + Offset(0f, gap + arm), 2.5f)
                drawCircle(crossCol, 2.2f, c)

                // Crisp hit-confirm diagonal X flash
                if (hud.hitMarkerAlpha > 0.02f) {
                    val hmCol = MoltenOrange.copy(alpha = hud.hitMarkerAlpha)
                    val s = 14f
                    drawLine(hmCol, c + Offset(-s, -s), c + Offset(-5f, -5f), 4f)
                    drawLine(hmCol, c + Offset(s, -s), c + Offset(5f, -5f), 4f)
                    drawLine(hmCol, c + Offset(-s, s), c + Offset(-5f, 5f), 4f)
                    drawLine(hmCol, c + Offset(s, s), c + Offset(5f, 5f), 4f)
                }

                // Incoming damage direction arc
                if (hud.damageFlashAlpha > 0.05f) {
                    drawArc(
                        color = AlertCrimson.copy(alpha = hud.damageFlashAlpha),
                        startAngle = hud.damageAngleDeg - 115f,
                        sweepAngle = 50f,
                        useCenter = false,
                        topLeft = Offset(c.x - 42f, c.y - 42f),
                        size = Size(84f, 84f),
                        style = Stroke(width = 6f, cap = StrokeCap.Round)
                    )
                }
            }
        }

        // TOP TELEMETRY BAR (Player HP | Connection / Mode / Radar | Opponent HP | Pause)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            // Player HP card
            HudHealthPlate(
                name = playerName,
                hp = hud.playerHp.toInt(),
                maxHp = hud.playerMaxHp.toInt(),
                fraction = hpFrac,
                accent = if (hud.shieldActive) ShieldBlue else RepairEmerald,
                badgeText = buildString {
                    if (hud.shieldActive) append("SHIELD ")
                    if (hud.damageBuffActive) append("AMP ")
                    if (hud.rapidFireActive) append("RAPID")
                }.trim().ifEmpty { null }
            )

            // Center compact status / ping / disconnected pill + optional banner
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(GunmetalGlass)
                        .border(1.dp, SlateBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    if (network.isConnected) {
                        Icon(Icons.Default.Wifi, null, tint = RepairEmerald, modifier = Modifier.size(14.dp))
                        Text("${network.pingMs}ms", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = RepairEmerald)
                    } else if (network.disconnectedBanner) {
                        Text("DISCONNECTED", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = AlertCrimson)
                    } else {
                        Text(hud.mode.label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = TacticalAmber)
                    }
                    if (hud.rayTracingActive) {
                        Text("RT", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = EnergyCyan)
                    }
                    if (showFps) {
                        Text("${hud.fps} FPS", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = TextSecondary)
                    }
                }
                if (hud.bannerMessage != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = hud.bannerMessage,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                        color = ObsidianBg,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Brush.horizontalGradient(listOf(MoltenOrange, TacticalAmber)))
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }

            // Right top: Opponent HP (multiplayer) or Practice targets counter + Pause
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hud.mode == GameMode.PRACTICE && !network.isConnected) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(GunmetalGlass)
                            .border(1.dp, SlateBorder, RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("TRAINING TARGETS", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = TextSecondary)
                        Text("${hud.targetsDestroyed} HIT", style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp), color = MoltenOrange)
                    }
                } else {
                    HudHealthPlate(
                        name = network.opponentName,
                        hp = hud.opponentHp.toInt(),
                        maxHp = hud.opponentMaxHp.toInt(),
                        fraction = oppHpFrac,
                        accent = AlertCrimson,
                        alignRight = true,
                        badgeText = "K:${hud.kills} D:${hud.deaths}"
                    )
                }
                IconButton(
                    onClick = onPause,
                    modifier = Modifier
                        .background(GunmetalGlass, RoundedCornerShape(10.dp))
                        .border(1.dp, SlateBorder, RoundedCornerShape(10.dp))
                        .testTag("hud_pause_button")
                ) {
                    Icon(Icons.Default.Pause, stringResource(R.string.cd_pause), tint = TextPrimary)
                }
            }
        }

        // Mini tactical radar tucked below top-left HP plate
        MiniRadar(
            hud = hud,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 16.dp, top = 66.dp)
        )

        // LEFT: ALL-IN-ONE DYNAMIC JOYSTICK (GAS + REVERSE + STEERING — NO SEPARATE GAS/REV BUTTONS!)
        DriveJoystick(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 24.dp, bottom = 18.dp),
            onVectorChange = onJoystickChange
        )

        // BOTTOM-CENTER: Sleek curved Speedometer + Boost bar + Weapon Switcher
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp)
        ) {
            // Weapon quick-select pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(GunmetalGlass)
                    .border(1.dp, SlateBorder, RoundedCornerShape(10.dp))
                    .padding(4.dp)
            ) {
                WeaponType.entries.forEach { w ->
                    val active = hud.activeWeapon == w
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(34.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (active) MoltenOrange else Color.Transparent)
                            .clickable { onSwitchWeapon(w) }
                            .padding(horizontal = 10.dp)
                            .testTag("hud_weapon_${w.shortLabel.lowercase()}")
                    ) {
                        Text(
                            text = w.shortLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = if (active) ObsidianBg else TextSecondary
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(GunmetalGlass)
                    .border(1.dp, SlateBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                // Digital Speedometer
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "${hud.speedKmh}",
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        color = if (hud.isBoosting) EnergyCyan else if (hud.isDrifting) TacticalAmber else TextPrimary
                    )
                    Spacer(Modifier.width(3.dp))
                    Text("KM/H", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = TextSecondary)
                }
                // Nitro Boost meter
                Column(modifier = Modifier.width(76.dp)) {
                    Text("NITRO", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = EnergyCyan)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color(0xFF0A0F16))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(hud.boostPct.coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .background(Brush.horizontalGradient(listOf(ShieldBlue, EnergyCyan)))
                        )
                    }
                }
                // Ammo counter
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (hud.reloadPct > 0f) "RELOAD" else "${hud.ammo}/${hud.maxAmmo}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = if (hud.reloadPct > 0f) TacticalAmber else TextPrimary
                    )
                    Text(
                        text = if (hud.isDrifting) "DRIFT" else if (hud.isAirborne) "AIR" else "ARMED",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                        color = if (hud.isDrifting) TacticalAmber else TextSecondary
                    )
                }
            }
        }

        // RIGHT: MULTI-TOUCH INDEPENDENT COMBAT BUTTON CLUSTER
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = 14.dp)
                .size(220.dp)
        ) {
            // Primary FIRE button (large ergonomic thumb target)
            HoldActionButton(
                label = "FIRE",
                icon = Icons.Default.LocalFireDepartment,
                accent = MoltenOrange,
                diameter = 86.dp,
                tag = "hud_fire_button",
                modifier = Modifier.align(Alignment.BottomEnd),
                onPressedChange = onFireChange
            )

            // DRIFT / HANDBRAKE button (triggers tire skid marks + smoke!)
            HoldActionButton(
                label = "DRIFT",
                icon = Icons.Default.Shield,
                accent = TacticalAmber,
                diameter = 64.dp,
                tag = "hud_drift_button",
                modifier = Modifier.align(Alignment.BottomStart).padding(bottom = 8.dp, start = 48.dp),
                onPressedChange = onDriftChange
            )

            // NITRO BOOST button
            HoldActionButton(
                label = "NITRO",
                icon = Icons.Default.Bolt,
                accent = EnergyCyan,
                diameter = 64.dp,
                tag = "hud_boost_button",
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 42.dp, end = 4.dp),
                onPressedChange = onBoostChange
            )

            // SPECIAL ABILITY button with cooldown fill ring
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 52.dp, top = 56.dp)
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(GunmetalGlass)
                    .border(2.dp, if (hud.specialReadyPct >= 0.99f) Color(0xFF10B981) else SlateBorder, CircleShape)
                    .clickable { onSpecial() }
                    .testTag("hud_special_button")
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(3.dp)) {
                    drawArc(
                        color = RepairEmerald,
                        startAngle = -90f,
                        sweepAngle = 360f * hud.specialReadyPct,
                        useCenter = false,
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                Icon(
                    Icons.Default.FlashOn,
                    stringResource(R.string.cd_special),
                    tint = if (hud.specialReadyPct >= 0.99f) RepairEmerald else TextSecondary,
                    modifier = Modifier.size(24.dp)
                )
            }

            // Reload quick icon button
            IconButton(
                onClick = onReload,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 74.dp, top = 4.dp)
                    .background(GunmetalGlass, CircleShape)
                    .border(1.dp, SlateBorder, CircleShape)
                    .testTag("hud_reload_button")
            ) {
                Icon(Icons.Default.Refresh, "Reload", tint = TextPrimary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun HudHealthPlate(
    name: String,
    hp: Int,
    maxHp: Int,
    fraction: Float,
    accent: Color,
    alignRight: Boolean = false,
    badgeText: String? = null
) {
    Column(
        horizontalAlignment = if (alignRight) Alignment.End else Alignment.Start,
        modifier = Modifier
            .width(172.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(GunmetalGlass)
            .border(1.dp, SlateBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(name.take(10), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = TextPrimary)
            Text("$hp/$maxHp", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = accent)
        }
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFF0B1018))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .align(if (alignRight) Alignment.CenterEnd else Alignment.CenterStart)
                    .background(accent)
            )
        }
        if (!badgeText.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(badgeText, style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp), color = TacticalAmber)
        }
    }
}

@Composable
private fun DriveJoystick(
    modifier: Modifier = Modifier,
    onVectorChange: (Float, Float) -> Unit
) {
    var thumbOffset by remember { mutableStateOf(Offset.Zero) }
    var isPressed by remember { mutableStateOf(false) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(144.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    isPressed = true
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxRadius = size.width * 0.36f
                    fun emit(pos: Offset) {
                        val delta = pos - center
                        val dist = hypot(delta.x, delta.y)
                        val clamped = if (dist > maxRadius && dist > 0f) delta * (maxRadius / dist) else delta
                        thumbOffset = clamped
                        val nx = (clamped.x / maxRadius).coerceIn(-1f, 1f)
                        val ny = (-clamped.y / maxRadius).coerceIn(-1f, 1f) // Up = +1 GAS, Down = -1 REV
                        onVectorChange(nx, ny)
                    }
                    emit(down.position)
                    do {
                        val ev = awaitPointerEvent()
                        val change = ev.changes.firstOrNull { it.id == down.id }
                        if (change != null && change.pressed) {
                            change.consume()
                            emit(change.position)
                        } else break
                    } while (true)
                    isPressed = false
                    thumbOffset = Offset.Zero
                    onVectorChange(0f, 0f)
                }
            }
            .testTag("drive_joystick")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = size.width * 0.44f
            // Translucent dark metallic joystick ring
            drawCircle(Color(0xAA0C1118), radius = r, center = c)
            drawCircle(
                color = if (isPressed) MoltenOrange else SlateBorder,
                radius = r,
                center = c,
                style = Stroke(width = 3f)
            )
            // Direction chevrons hinting gas (up), reverse (down), steer (L/R)
            val hint = Color.White.copy(alpha = 0.28f)
            drawCircle(hint, 3.5f, c + Offset(0f, -r + 14f))
            drawCircle(hint, 3.5f, c + Offset(0f, r - 14f))
            drawCircle(hint, 3.5f, c + Offset(-r + 14f, 0f))
            drawCircle(hint, 3.5f, c + Offset(r - 14f, 0f))

            // Dynamic glowing thumbstick puck
            val puckPos = c + thumbOffset
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(
                        if (isPressed) MoltenOrange else Color(0xFF334155),
                        Color(0xFF131A24)
                    ),
                    center = puckPos,
                    radius = 48f
                ),
                radius = 44f,
                center = puckPos
            )
            drawCircle(
                color = if (isPressed) TacticalAmber else TextSecondary.copy(alpha = 0.65f),
                radius = 44f,
                center = puckPos,
                style = Stroke(width = 3.5f)
            )
        }
        // Subtle axis label when idle
        if (!isPressed) {
            Text(
                text = "GAS",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = TacticalAmber.copy(alpha = 0.85f),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 18.dp)
            )
            Text(
                text = "REV",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = TextSecondary.copy(alpha = 0.7f),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp)
            )
        }
    }
}

@Composable
private fun HoldActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    diameter: androidx.compose.ui.unit.Dp,
    tag: String,
    modifier: Modifier = Modifier,
    onPressedChange: (Boolean) -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(diameter)
            .clip(CircleShape)
            .background(if (pressed) accent.copy(alpha = 0.88f) else GunmetalGlass)
            .border(
                width = if (pressed) 3.dp else 2.dp,
                color = if (pressed) Color.White else accent.copy(alpha = 0.8f),
                shape = CircleShape
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    onPressedChange(true)
                    do {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id }
                        if (ch == null || !ch.pressed) break
                    } while (true)
                    pressed = false
                    onPressedChange(false)
                }
            }
            .testTag(tag)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (pressed) ObsidianBg else accent,
                modifier = Modifier.size(if (diameter > 70.dp) 30.dp else 22.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = if (diameter > 70.dp) 10.sp else 8.sp),
                color = if (pressed) ObsidianBg else TextPrimary
            )
        }
    }
}

@Composable
private fun MiniRadar(hud: HudSnapshot, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(80.dp)
            .clip(CircleShape)
            .background(GunmetalGlass)
            .border(1.5.dp, SlateBorder, CircleShape)
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
            val r = size.minDimension / 2f
            val c = Offset(r, r)
            drawCircle(SlateBorder.copy(alpha = 0.4f), r * 0.5f, c, style = Stroke(1f))
            drawLine(SlateBorder.copy(alpha = 0.35f), Offset(0f, r), Offset(size.width, r), 1f)
            drawLine(SlateBorder.copy(alpha = 0.35f), Offset(r, 0f), Offset(r, size.height), 1f)

            hud.blips.forEach { b ->
                val px = c.x + (b.nx * r * 0.9f)
                val py = c.y - (b.nz * r * 0.9f)
                when (b.kind) {
                    0 -> {
                        val yawRad = Math.toRadians(hud.playerYawDeg.toDouble()).toFloat()
                        drawCircle(EnergyCyan, 4.5f, Offset(px, py))
                        drawLine(
                            EnergyCyan,
                            Offset(px, py),
                            Offset(px + sin(yawRad) * 9f, py - cos(yawRad) * 9f),
                            2f
                        )
                    }
                    1 -> drawCircle(AlertCrimson, 4.5f, Offset(px, py))
                    2 -> drawCircle(RepairEmerald, 3f, Offset(px, py))
                    3 -> drawCircle(TacticalAmber, 3f, Offset(px, py))
                    4 -> drawCircle(MoltenOrange, 3.5f, Offset(px, py))
                }
            }
        }
    }
}

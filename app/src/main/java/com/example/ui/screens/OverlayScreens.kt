package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.model.GraphicsQuality
import com.example.game.model.SettingsState
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.EnergyCyan
import com.example.ui.theme.GunmetalGlassStrong
import com.example.ui.theme.MoltenOrange
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RepairEmerald
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateCard
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun PauseOverlay(
    onResume: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenControls: () -> Unit,
    onLeave: () -> Unit
) {
    ModalBackdrop {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .width(300.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(GunmetalGlassStrong)
                .border(1.dp, SlateBorder, RoundedCornerShape(16.dp))
                .padding(20.dp)
        ) {
            Text("PAUSED", style = MaterialTheme.typography.displayMedium, color = TextPrimary)
            Button(
                onClick = onResume,
                colors = ButtonDefaults.buttonColors(containerColor = MoltenOrange, contentColor = ObsidianBg),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pause_resume_button")
            ) { Text("RESUME", style = MaterialTheme.typography.labelLarge) }
            Button(
                onClick = onOpenSettings,
                colors = ButtonDefaults.buttonColors(containerColor = SlateCard, contentColor = TextPrimary),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pause_settings_button")
            ) { Text("SETTINGS", style = MaterialTheme.typography.labelLarge) }
            Button(
                onClick = onOpenControls,
                colors = ButtonDefaults.buttonColors(containerColor = SlateCard, contentColor = TextPrimary),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pause_controls_button")
            ) { Text("CONTROLS", style = MaterialTheme.typography.labelLarge) }
            Button(
                onClick = onLeave,
                colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson.copy(alpha = 0.2f), contentColor = AlertCrimson),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).border(1.dp, AlertCrimson, RoundedCornerShape(10.dp)).testTag("pause_leave_button")
            ) { Text("LEAVE MATCH", style = MaterialTheme.typography.labelLarge) }
        }
    }
}

@Composable
fun DestroyedOrFinishedOverlay(
    isFinished: Boolean,
    isVictory: Boolean,
    headline: String,
    kills: Int,
    deaths: Int,
    onPrimaryAction: () -> Unit,
    onLeave: () -> Unit
) {
    val accent = if (isFinished && isVictory) RepairEmerald else if (isFinished) AlertCrimson else MoltenOrange
    ModalBackdrop {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .width(340.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(GunmetalGlassStrong)
                .border(2.dp, accent, RoundedCornerShape(16.dp))
                .padding(22.dp)
        ) {
            Text(headline, style = MaterialTheme.typography.headlineSmall, color = accent, textAlign = TextAlign.Center)
            Text("KILLS: $kills   •   DEATHS: $deaths", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onPrimaryAction,
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ObsidianBg),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("match_rematch_button")
                ) {
                    Text(if (isFinished) "REMATCH" else "RESPAWN", style = MaterialTheme.typography.labelLarge)
                }
                Button(
                    onClick = onLeave,
                    colors = ButtonDefaults.buttonColors(containerColor = SlateCard, contentColor = TextPrimary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(0.8f).height(48.dp).testTag("match_leave_button")
                ) {
                    Text("EXIT", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
fun SettingsModal(
    settings: SettingsState,
    onUpdate: ((SettingsState) -> SettingsState) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBackdrop {
        Column(
            modifier = Modifier
                .width(490.dp)
                .padding(vertical = 14.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(GunmetalGlassStrong)
                .border(1.dp, SlateBorder, RoundedCornerShape(16.dp))
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("SETTINGS", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("settings_close_button")) {
                    Icon(Icons.Default.Close, "Close", tint = TextPrimary)
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = settings.playerName,
                    onValueChange = { name -> onUpdate { it.copy(playerName = name.take(14)) } },
                    label = { Text("CALLSIGN") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("GRAPHICS QUALITY", style = MaterialTheme.typography.labelSmall, color = TacticalAmber)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    GraphicsQuality.entries.forEach { q ->
                        val active = settings.graphicsQuality == q
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) MoltenOrange else SlateCard)
                                .border(1.dp, if (active) TacticalAmber else SlateBorder, RoundedCornerShape(8.dp))
                                .clickable { onUpdate { it.copy(graphicsQuality = q) } }
                        ) {
                            Text(q.label, style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp), color = if (active) ObsidianBg else TextPrimary)
                        }
                    }
                }

                ToggleRow(
                    title = "RAY-TRACED REFLECTIONS",
                    subtitle = stringResource(R.string.ray_tracing_note),
                    checked = settings.rayTracingEnabled,
                    onToggle = { v -> onUpdate { it.copy(rayTracingEnabled = v) } }
                )

                ToggleRow(
                    title = "SHOW FPS COUNTER",
                    subtitle = "Display live frame rate in the combat HUD",
                    checked = settings.showFps,
                    onToggle = { v -> onUpdate { it.copy(showFps = v) } }
                )

                SliderRow("SFX VOLUME", settings.sfxVolume) { v -> onUpdate { it.copy(sfxVolume = v) } }
                SliderRow("AMBIENCE VOLUME", settings.musicVolume) { v -> onUpdate { it.copy(musicVolume = v) } }
                SliderRow("JOYSTICK SENSITIVITY", settings.controlSensitivity, 0.6f..1.6f) { v -> onUpdate { it.copy(controlSensitivity = v) } }
                SliderRow("CAMERA DISTANCE", settings.cameraDistance, 0.75f..1.35f) { v -> onUpdate { it.copy(cameraDistance = v) } }
                SliderRow("AIM SENSITIVITY", settings.cameraSensitivity, 0.6f..1.6f) { v -> onUpdate { it.copy(cameraSensitivity = v) } }

                Text("OPTIONAL TURN SERVER (NAT RELAY)", style = MaterialTheme.typography.labelSmall, color = EnergyCyan)
                Text(stringResource(R.string.turn_note), style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp), color = TextSecondary)
                OutlinedTextField(
                    value = settings.turnUrl,
                    onValueChange = { url -> onUpdate { it.copy(turnUrl = url) } },
                    label = { Text("turn:host:3478") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = settings.turnUsername,
                        onValueChange = { u -> onUpdate { it.copy(turnUsername = u) } },
                        label = { Text("Username") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = settings.turnCredential,
                        onValueChange = { p -> onUpdate { it.copy(turnCredential = p) } },
                        label = { Text("Password") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun HowToPlayModal(onDismiss: () -> Unit) {
    ModalBackdrop {
        Column(
            modifier = Modifier
                .width(460.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(GunmetalGlassStrong)
                .border(1.dp, SlateBorder, RoundedCornerShape(16.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("HOW TO PLAY", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("howto_close_button")) {
                    Icon(Icons.Default.Close, "Close", tint = TextPrimary)
                }
            }
            ControlInfoRow("LEFT JOYSTICK", "Push UP to accelerate, DOWN to reverse/brake, LEFT/RIGHT to steer smoothly.")
            ControlInfoRow("DRIFT BUTTON", "Hold while cornering to slide sideways, kick up smoke & leave tire skid marks.")
            ControlInfoRow("FIRE & AIM", "Hold FIRE to shoot. Drag empty right screen area to rotate turret & camera.")
            ControlInfoRow("NITRO & SPECIAL", "NITRO boosts speed over launch ramps. SPECIAL fires your vehicle's unique ability.")
            ControlInfoRow("MULTIPLAYER", "Host taps CREATE ROOM for a 6-digit code. Friend enters the 6 digits & taps CONNECT.")
        }
    }
}

@Composable
private fun ControlInfoRow(title: String, desc: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SlateCard, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = MoltenOrange)
        Text(desc, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp), color = TextSecondary)
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp), color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = MoltenOrange)
        )
    }
}

@Composable
private fun SliderRow(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    onChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = TextSecondary)
            Text("${(value * 100).toInt()}%", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = TextPrimary)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = MoltenOrange, activeTrackColor = MoltenOrange)
        )
    }
}

@Composable
private fun ModalBackdrop(content: @Composable () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB806080C))
            .clickable(enabled = false) {}
    ) {
        content()
    }
}

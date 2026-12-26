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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.model.GameMode
import com.example.game.model.GameState
import com.example.game.model.NetworkStatus
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.EnergyCyan
import com.example.ui.theme.GunmetalGlassStrong
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MoltenOrange
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RepairEmerald
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateCard
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun MultiplayerLobbyScreen(
    gameState: GameState,
    network: NetworkStatus,
    selectedMode: GameMode,
    onSelectMode: (GameMode) -> Unit,
    onCreateRoom: () -> Unit,
    onJoinRoom: (String) -> Unit,
    onCopyCode: () -> Unit,
    onBack: () -> Unit
) {
    var joinCode by remember { mutableStateOf("") }

    val pulseTransition = rememberInfiniteTransition(label = "radar")
    val radarPhase by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
        label = "radarPhase"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    listOf(Color(0xE8131B26), Color(0xF8080B10))
                )
            )
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .background(GunmetalGlassStrong, RoundedCornerShape(10.dp))
                            .border(1.dp, SlateBorder, RoundedCornerShape(10.dp))
                            .testTag("lobby_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cd_back), tint = TextPrimary)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("ONLINE MULTIPLAYER", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                        Text("PEERJS WEBRTC • 6-DIGIT ROOM OTP", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = EnergyCyan)
                    }
                }

                // Connection status pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(GunmetalGlassStrong)
                        .border(1.dp, SlateBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    val dotCol = when {
                        network.isConnected -> RepairEmerald
                        gameState == GameState.WAITING_FOR_PLAYER -> TacticalAmber
                        network.errorText != null -> AlertCrimson
                        else -> TextSecondary
                    }
                    Icon(Icons.Default.Wifi, null, tint = dotCol, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(network.statusText, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = dotCol)
                }
            }

            Spacer(Modifier.height(10.dp))

            // Mode selector strip
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(GameMode.FREE_COMBAT, GameMode.SURVIVAL_COMBAT).forEach { m ->
                    val active = selectedMode == m || (selectedMode == GameMode.PRACTICE && m == GameMode.FREE_COMBAT)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) MoltenOrange else SlateCard)
                            .border(1.dp, if (active) TacticalAmber else SlateBorder, RoundedCornerShape(8.dp))
                            .clickable { onSelectMode(m) }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                            .testTag("lobby_mode_${m.name.lowercase()}")
                    ) {
                        Text(
                            text = "${m.label}  •  ${m.subtitle}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = if (active) ObsidianBg else TextPrimary
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Two-pane Create Room / Join Room layout
            Row(
                modifier = Modifier.fillMaxSize().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // LEFT: CREATE ROOM (6-digit OTP generator)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(14.dp))
                        .background(GunmetalGlassStrong)
                        .border(1.dp, if (gameState == GameState.WAITING_FOR_PLAYER) TacticalAmber else SlateBorder, RoundedCornerShape(14.dp))
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("HOST ARENA", style = MaterialTheme.typography.titleMedium, color = MoltenOrange)
                        Text(
                            "Generate a 6-digit code & share with your friend",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                            color = TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }

                    // Segmented 6-digit OTP Display
                    if (network.roomCode.length == 6) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            OtpDigitRow(code = network.roomCode, accent = TacticalAmber)
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Canvas(modifier = Modifier.size(26.dp)) {
                                    drawCircle(TacticalAmber.copy(alpha = 0.25f), radius = size.minDimension * 0.45f)
                                    drawCircle(
                                        TacticalAmber.copy(alpha = 1f - radarPhase),
                                        radius = size.minDimension * 0.15f + size.minDimension * 0.35f * radarPhase,
                                        style = Stroke(width = 3f)
                                    )
                                    drawCircle(TacticalAmber, radius = 4f)
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "WAITING FOR SECOND PLAYER...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TacticalAmber
                                )
                            }
                        }
                    } else {
                        OtpDigitRow(code = "------", accent = SlateBorder)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = onCreateRoom,
                            colors = ButtonDefaults.buttonColors(containerColor = MoltenOrange, contentColor = ObsidianBg),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("create_room_button")
                        ) {
                            Text(
                                if (network.roomCode.length == 6) "NEW CODE" else "CREATE ROOM",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        if (network.roomCode.length == 6) {
                            Button(
                                onClick = onCopyCode,
                                colors = ButtonDefaults.buttonColors(containerColor = SlateCard, contentColor = TextPrimary),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(48.dp).border(1.dp, TacticalAmber, RoundedCornerShape(10.dp)).testTag("copy_room_code_button")
                            ) {
                                Icon(Icons.Default.ContentCopy, stringResource(R.string.cd_copy_code), tint = TacticalAmber, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("COPY", style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp))
                            }
                        }
                    }
                }

                // RIGHT: JOIN ROOM (6-digit OTP Input)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(14.dp))
                        .background(GunmetalGlassStrong)
                        .border(1.dp, SlateBorder, RoundedCornerShape(14.dp))
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("JOIN ARENA", style = MaterialTheme.typography.titleMedium, color = EnergyCyan)
                        Text(
                            "Enter the host's 6-digit OTP room code",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                            color = TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }

                    // Interactive segmented 6-digit numeric OTP input
                    BasicTextField(
                        value = joinCode,
                        onValueChange = { raw ->
                            joinCode = raw.filter { it.isDigit() }.take(6)
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        cursorBrush = SolidColor(EnergyCyan),
                        modifier = Modifier.testTag("room_code_input"),
                        decorationBox = {
                            OtpDigitRow(
                                code = joinCode.padEnd(6, ' '),
                                accent = EnergyCyan,
                                activeIndex = joinCode.length.coerceAtMost(5)
                            )
                        }
                    )

                    if (network.errorText != null) {
                        Text(
                            text = network.errorText,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = AlertCrimson,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(AlertCrimson.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }

                    Button(
                        onClick = { onJoinRoom(joinCode) },
                        enabled = joinCode.length == 6 && gameState != GameState.CONNECTING,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EnergyCyan,
                            contentColor = ObsidianBg,
                            disabledContainerColor = SlateCard,
                            disabledContentColor = TextSecondary
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("join_room_connect_button")
                    ) {
                        Icon(Icons.Default.Link, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (gameState == GameState.CONNECTING) "CONNECTING..." else "CONNECT",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OtpDigitRow(
    code: String,
    accent: Color,
    activeIndex: Int = -1
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (i in 0 until 6) {
            val ch = code.getOrNull(i) ?: ' '
            val isFocused = i == activeIndex
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .width(42.dp)
                    .height(54.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0A0F16))
                    .border(
                        width = if (isFocused) 2.dp else 1.2.dp,
                        color = if (isFocused || ch.isDigit()) accent else SlateBorder,
                        shape = RoundedCornerShape(8.dp)
                    )
            ) {
                Text(
                    text = if (ch == ' ') "" else ch.toString(),
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp,
                    color = TextPrimary
                )
            }
        }
    }
}

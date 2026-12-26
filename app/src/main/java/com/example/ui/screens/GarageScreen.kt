package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.model.VEHICLE_PAINTS
import com.example.game.model.VEHICLES
import com.example.game.model.VehicleSpec
import com.example.ui.theme.EnergyCyan
import com.example.ui.theme.GunmetalGlassStrong
import com.example.ui.theme.MoltenOrange
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateCard
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun GarageScreen(
    selectedVehicle: VehicleSpec,
    selectedPaintIndex: Int,
    onSelectVehicle: (VehicleSpec) -> Unit,
    onSelectPaint: (Int) -> Unit,
    onBack: () -> Unit,
    onDeployPractice: () -> Unit,
    onDeployMultiplayer: () -> Unit
) {
    // Transparent overlay allowing live 3D OpenGL rotating vehicle showcase to shine on the left!
    Box(modifier = Modifier.fillMaxSize()) {
        // Top-left header & back button
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 16.dp, top = 12.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .background(GunmetalGlassStrong, RoundedCornerShape(10.dp))
                    .border(1.dp, SlateBorder, RoundedCornerShape(10.dp))
                    .testTag("garage_back_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cd_back), tint = TextPrimary)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("COMBAT GARAGE", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                Text("DRAG VEHICLE TO ROTATE 360°", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = TacticalAmber)
            }
        }

        // Bottom-left vehicle selector strip (5 distinct combat vehicles)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, bottom = 14.dp)
                .horizontalScroll(rememberScrollState())
        ) {
            VEHICLES.forEach { v ->
                val active = v.id == selectedVehicle.id
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) MoltenOrange else GunmetalGlassStrong)
                        .border(1.dp, if (active) TacticalAmber else SlateBorder, RoundedCornerShape(8.dp))
                        .clickable { onSelectVehicle(v) }
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                        .testTag("garage_vehicle_${v.id}")
                ) {
                    Text(
                        text = v.name,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                        color = if (active) ObsidianBg else TextPrimary
                    )
                    Text(
                        text = v.archetype.name,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = if (active) ObsidianBg.copy(alpha = 0.78f) else TextSecondary
                    )
                }
            }
        }

        // Right-side sleek gunmetal telemetry & customization card
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(308.dp)
                .padding(14.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(GunmetalGlassStrong)
                .border(1.dp, SlateBorder, RoundedCornerShape(14.dp))
                .padding(14.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(selectedVehicle.name, style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                        Text(selectedVehicle.role, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MoltenOrange)
                    }
                    Text(
                        text = "${selectedVehicle.maxHp.toInt()} HP",
                        style = MaterialTheme.typography.labelSmall,
                        color = EnergyCyan,
                        modifier = Modifier
                            .background(EnergyCyan.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                // Weapon & Special chips
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SlateCard, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.GpsFixed, null, tint = TacticalAmber, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("PRIMARY: ${selectedVehicle.primaryWeapon.label}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = TextPrimary)
                        Text("SPECIAL: ${selectedVehicle.specialName}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = TextSecondary)
                    }
                }

                // Animated stat bars
                StatBar("TOP SPEED", selectedVehicle.statSpeed, MoltenOrange)
                StatBar("ACCELERATION", selectedVehicle.statAccel, TacticalAmber)
                StatBar("HANDLING", selectedVehicle.statHandling, EnergyCyan)
                StatBar("ARMOR", selectedVehicle.statArmor, Color(0xFF10B981))
                StatBar("WEIGHT", selectedVehicle.statWeight, Color(0xFF94A3B8))

                // Metallic paint swatch picker
                Text("METALLIC FINISH", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = TextSecondary)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                ) {
                    VEHICLE_PAINTS.forEachIndexed { idx, (_, rgb) ->
                        val selected = idx == selectedPaintIndex
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(rgb[0], rgb[1], rgb[2]))
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) Color.White else SlateBorder,
                                    shape = CircleShape
                                )
                                .clickable { onSelectPaint(idx) }
                                .testTag("garage_paint_$idx")
                        ) {
                            if (selected) {
                                Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onDeployMultiplayer,
                    colors = ButtonDefaults.buttonColors(containerColor = MoltenOrange, contentColor = ObsidianBg),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1.1f).height(48.dp).testTag("garage_multiplayer_button")
                ) {
                    Text("MULTIPLAYER", style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp))
                }
                Button(
                    onClick = onDeployPractice,
                    colors = ButtonDefaults.buttonColors(containerColor = SlateCard, contentColor = TextPrimary),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(0.9f).height(48.dp).border(1.dp, EnergyCyan.copy(alpha = 0.6f), RoundedCornerShape(8.dp)).testTag("garage_practice_button")
                ) {
                    Text("TEST", style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp))
                }
            }
        }
    }
}

@Composable
private fun StatBar(label: String, value: Int, color: Color) {
    val anim by animateFloatAsState(
        targetValue = (value / 100f).coerceIn(0f, 1f),
        animationSpec = spring(),
        label = label
    )
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = TextSecondary)
            Text("$value", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = TextPrimary)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color(0xFF0E131B))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(anim)
                    .fillMaxHeight()
                    .background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.7f), color)))
            )
        }
    }
}

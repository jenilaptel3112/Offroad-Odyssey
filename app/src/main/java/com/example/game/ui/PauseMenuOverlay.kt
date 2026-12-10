package com.example.game.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.game.model.VehicleTelemetry
import com.example.game.model.Viewpoint
import com.example.game.multiplayer.InterpolatedRemoteVehicle
import com.example.game.world.TerrainGenerator
import com.example.ui.theme.AlpineGold
import com.example.ui.theme.BrakeCrimson
import com.example.ui.theme.CreamParchment
import com.example.ui.theme.ExpeditionAmber
import com.example.ui.theme.ForestSlate
import com.example.ui.theme.HudBorderLight
import com.example.ui.theme.HudGlassDark
import com.example.ui.theme.HudGlassPanel
import com.example.ui.theme.MistSecondary
import com.example.ui.theme.PineObsidian
import com.example.ui.theme.RiverTeal
import com.example.ui.theme.SageLeaf
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

/**
 * Premium Console-Quality In-Game Pause Menu Overlay:
 * - Single-player: pauses local physics cleanly while open
 * - Online Multiplayer: strictly local overlay (remote players & network sync stay live),
 *   clearly distinguishing "Resume Driving" from "Leave Room"
 */
@Composable
fun PauseMenuOverlay(
    isMultiplayer: Boolean,
    roomCode: String?,
    onResume: () -> Unit,
    onRestartPosition: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenCustomizeLayout: () -> Unit,
    onOpenSettings: (SettingsTab) -> Unit,
    onLeaveSession: () -> Unit
) {
    BackHandler { onResume() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PineObsidian.copy(alpha = 0.72f))
            .safeDrawingPadding()
            .padding(16.dp)
            .testTag("pause_menu_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 340.dp, max = 500.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(HudGlassPanel)
                .border(1.dp, HudBorderLight, RoundedCornerShape(22.dp))
                .padding(horizontal = 22.dp, vertical = 18.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (isMultiplayer) "ONLINE MENU" else "PAUSED",
                        style = MaterialTheme.typography.headlineMedium,
                        color = CreamParchment
                    )
                    Text(
                        text = if (isMultiplayer) {
                            "Room ${roomCode.orEmpty()} • Live session continues in background"
                        } else {
                            "Green Valley Expedition"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isMultiplayer) RiverTeal else MistSecondary
                    )
                }

                if (isMultiplayer) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(RiverTeal.copy(alpha = 0.18f))
                            .border(1.dp, RiverTeal.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Filled.Wifi, contentDescription = null, tint = RiverTeal, modifier = Modifier.size(13.dp))
                        Text("LOCAL PAUSE", style = MaterialTheme.typography.labelSmall, color = RiverTeal, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Primary CTA: Resume Driving
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ExpeditionAmber)
                    .clickable(onClick = onResume)
                    .padding(horizontal = 16.dp)
                    .testTag("pause_resume_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Resume driving", tint = PineObsidian, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isMultiplayer) "RESUME DRIVING" else "RESUME",
                    style = MaterialTheme.typography.labelLarge,
                    color = PineObsidian,
                    fontWeight = FontWeight.Bold
                )
            }

            // Two-column quick actions grid for crisp landscape fit
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PauseMenuTile(
                    label = "Restart Position",
                    icon = Icons.Filled.Refresh,
                    accent = SageLeaf,
                    testTag = "pause_restart_button",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onRestartPosition()
                        onResume()
                    }
                )
                PauseMenuTile(
                    label = "Valley Map",
                    icon = Icons.Filled.Map,
                    accent = RiverTeal,
                    testTag = "pause_map_button",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenMap
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PauseMenuTile(
                    label = "Controls",
                    icon = Icons.Filled.Gamepad,
                    accent = ExpeditionAmber,
                    testTag = "pause_controls_button",
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenSettings(SettingsTab.CONTROLS) }
                )
                PauseMenuTile(
                    label = "Graphics",
                    icon = Icons.Filled.Tune,
                    accent = AlpineGold,
                    testTag = "pause_graphics_button",
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenSettings(SettingsTab.GRAPHICS) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PauseMenuTile(
                    label = "Customize Layout",
                    icon = Icons.Filled.OpenWith,
                    accent = SageLeaf,
                    testTag = "pause_customize_layout_button",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenCustomizeLayout
                )
                PauseMenuTile(
                    label = "All Settings",
                    icon = Icons.Filled.Settings,
                    accent = MistSecondary,
                    testTag = "pause_settings_button",
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenSettings(SettingsTab.GAMEPLAY) }
                )
            }

            Spacer(Modifier.height(2.dp))

            // Distinct Destructive / Exit Session Action
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(BrakeCrimson.copy(alpha = 0.16f))
                    .border(1.dp, BrakeCrimson.copy(alpha = 0.72f), RoundedCornerShape(13.dp))
                    .clickable(onClick = onLeaveSession)
                    .padding(horizontal = 14.dp)
                    .testTag("pause_leave_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Leave session", tint = BrakeCrimson, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isMultiplayer) "LEAVE MULTIPLAYER ROOM" else "LEAVE TO MAIN MENU",
                    style = MaterialTheme.typography.labelLarge,
                    color = CreamParchment,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun PauseMenuTile(
    label: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(ForestSlate.copy(alpha = 0.85f))
            .border(1.dp, HudBorderLight.copy(alpha = 0.55f), RoundedCornerShape(13.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = accent, modifier = Modifier.size(18.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = CreamParchment,
            maxLines = 1
        )
    }
}

/**
 * Interactive Full-Screen Tactical Map Overlay launched from the HUD Mini-Map Expand button
 * or the Pause Menu. Shows real-time player position, live multiplayer crew positions,
 * all Green Valley landmarks, and instant fast-travel deploy.
 */
@Composable
fun ExpandedTacticalMapOverlay(
    terrain: TerrainGenerator,
    telemetryFlow: StateFlow<VehicleTelemetry>,
    discoveredIds: Set<String>,
    remoteVehicles: List<InterpolatedRemoteVehicle>,
    isMultiplayer: Boolean,
    onDeployAt: (Viewpoint) -> Unit,
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    val telemetry by telemetryFlow.collectAsStateWithLifecycle()
    var selectedVp by remember { mutableStateOf(terrain.viewpoints.first()) }
    val mapBitmap = rememberTerrainMapBitmap(terrain)
    val arrowPath = remember { Path() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PineObsidian.copy(alpha = 0.84f))
            .safeDrawingPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .testTag("expanded_map_overlay")
    ) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.Map, contentDescription = null, tint = ExpeditionAmber, modifier = Modifier.size(22.dp))
                    Text("GREEN VALLEY TACTICAL MAP", style = MaterialTheme.typography.headlineSmall, color = CreamParchment)
                }
                Row(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ForestSlate)
                        .border(1.dp, HudBorderLight, RoundedCornerShape(12.dp))
                        .clickable(onClick = onClose)
                        .padding(horizontal = 14.dp)
                        .testTag("expanded_map_close"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close map", tint = CreamParchment, modifier = Modifier.size(18.dp))
                    Text("CLOSE", style = MaterialTheme.typography.labelLarge, color = CreamParchment)
                }
            }

            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Interactive Large Topographic Map with Live Player + Multiplayer Dots
                Box(
                    modifier = Modifier
                        .weight(1.25f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(HudGlassPanel)
                        .border(1.dp, HudBorderLight, RoundedCornerShape(16.dp))
                        .padding(10.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))) {
                        drawImage(
                            image = mapBitmap,
                            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                            filterQuality = FilterQuality.Medium
                        )
                        val half = TerrainGenerator.WORLD_HALF_SIZE
                        val invWorld = 1f / (half * 2f)

                        for (vp in terrain.viewpoints) {
                            val ux = ((vp.x + half) * invWorld).coerceIn(0f, 1f) * size.width
                            val uz = ((vp.z + half) * invWorld).coerceIn(0f, 1f) * size.height
                            val isSel = vp.id == selectedVp.id
                            val isDisc = vp.id in discoveredIds
                            if (isSel) {
                                drawCircle(ExpeditionAmber.copy(alpha = 0.35f), 18f, Offset(ux, uz))
                            }
                            drawCircle(
                                color = if (isSel) ExpeditionAmber else if (isDisc) SageLeaf else AlpineGold,
                                radius = if (isSel) 9f else 6f,
                                center = Offset(ux, uz)
                            )
                        }

                        // Remote Multiplayer Vehicles
                        for (rv in remoteVehicles) {
                            val rx = ((rv.position.x + half) * invWorld).coerceIn(0f, 1f) * size.width
                            val rz = ((rv.position.z + half) * invWorld).coerceIn(0f, 1f) * size.height
                            drawCircle(Color.Black.copy(alpha = 0.7f), 9f, Offset(rx, rz))
                            drawCircle(if (rv.helpRequested) BrakeCrimson else RiverTeal, 6.5f, Offset(rx, rz))
                        }

                        // Local Player Arrow
                        val px = ((telemetry.posX + half) * invWorld).coerceIn(0f, 1f) * size.width
                        val pz = ((telemetry.posZ + half) * invWorld).coerceIn(0f, 1f) * size.height
                        val deg = Math.toDegrees(telemetry.headingRad.toDouble()).toFloat()
                        rotate(degrees = -deg + 180f, pivot = Offset(px, pz)) {
                            arrowPath.reset()
                            arrowPath.moveTo(px, pz - 12f)
                            arrowPath.lineTo(px + 9f, pz + 10f)
                            arrowPath.lineTo(px, pz + 5f)
                            arrowPath.lineTo(px - 9f, pz + 10f)
                            arrowPath.close()
                            drawPath(arrowPath, color = ExpeditionAmber)
                        }
                    }

                    // Legend pill
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(HudGlassDark.copy(alpha = 0.85f))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LegendDot("YOU", ExpeditionAmber)
                        if (isMultiplayer) LegendDot("CREW (${remoteVehicles.size})", RiverTeal)
                        LegendDot("DISCOVERED", SageLeaf)
                        LegendDot("UNDISCOVERED", AlpineGold)
                    }
                }

                // Right Sidebar: Viewpoints & Fast Travel
                Column(
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(HudGlassPanel)
                        .border(1.dp, HudBorderLight, RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "LANDMARKS (${discoveredIds.size}/${terrain.viewpoints.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = ExpeditionAmber
                        )
                        terrain.viewpoints.forEach { vp ->
                            val isSel = vp.id == selectedVp.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSel) ExpeditionAmber.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.05f))
                                    .border(1.dp, if (isSel) ExpeditionAmber else Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                                    .clickable { selectedVp = vp }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(vp.name, style = MaterialTheme.typography.labelLarge, color = if (isSel) ExpeditionAmber else CreamParchment)
                                    Text(vp.description, style = MaterialTheme.typography.bodySmall, color = MistSecondary, maxLines = 1)
                                }
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(vp.terrainHighlight.badgeColor)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ExpeditionAmber)
                            .clickable {
                                onDeployAt(selectedVp)
                                onClose()
                            }
                            .testTag("expanded_map_deploy_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Filled.Explore, contentDescription = "Fast travel", tint = PineObsidian, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "FAST TRAVEL: ${selectedVp.name.uppercase()}",
                            style = MaterialTheme.typography.labelLarge,
                            color = PineObsidian,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = CreamParchment)
    }
}

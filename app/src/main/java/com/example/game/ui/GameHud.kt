package com.example.game.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Anchor
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Thunderstorm
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.game.graphics.PerformanceMetrics
import com.example.game.model.CameraMode
import com.example.game.model.GameSettings
import com.example.game.model.SpeedUnit
import com.example.game.model.TerrainType
import com.example.game.model.VehicleTelemetry
import com.example.game.model.Viewpoint
import com.example.game.model.WeatherType
import com.example.game.multiplayer.InterpolatedRemoteVehicle
import com.example.game.world.TerrainGenerator
import com.example.ui.theme.AlpineGold
import com.example.ui.theme.BrakeCrimson
import com.example.ui.theme.CreamParchment
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.ExpeditionAmber
import com.example.ui.theme.HudBorderLight
import com.example.ui.theme.HudGlassDark
import com.example.ui.theme.MistSecondary
import com.example.ui.theme.RiverTeal
import com.example.ui.theme.SageLeaf
import com.example.ui.theme.TelemetryFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Premium Minimalist Console-Quality Landscape Driving HUD:
 * - TOP-LEFT: Pause button, Camera switcher, quick Weather/Time pill, optional FPS & Dev profiler
 * - TOP-CENTER: Sleek Digital Speedometer + RPM bar + Gear (with shift pulse) + AWD/DiffLock/4L/Engine/Lights status
 * - TOP-RIGHT: Compact Mini-Map with live multiplayer player dots + Expand Map button + Reset & Fullscreen actions
 * - CENTER: Completely unobstructed 3D environment view
 *
 * Recomposition-isolated: static buttons never recompose on 15Hz telemetry updates.
 */
@Composable
fun GameHud(
    telemetryFlow: StateFlow<VehicleTelemetry>,
    perfMetricsFlow: StateFlow<PerformanceMetrics>,
    cameraMode: CameraMode,
    settings: GameSettings,
    terrain: TerrainGenerator,
    discoveredIds: Set<String>,
    discoveryToast: Viewpoint?,
    remoteVehiclesProvider: () -> List<InterpolatedRemoteVehicle> = { emptyList() },
    onOpenPause: () -> Unit,
    onOpenExpandedMap: () -> Unit,
    onCycleWeather: () -> Unit,
    onCycleTime: () -> Unit,
    onResetVehicle: () -> Unit,
    onCycleCamera: () -> Unit,
    isFullscreen: Boolean = true,
    onToggleFullscreen: () -> Unit = {},
    onToggleDevPanel: () -> Unit = {}
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        // ====== TOP-LEFT: PAUSE + CAMERA + WEATHER/TIME + OPTIONAL FPS/DEV PANEL ======
        Column(
            modifier = Modifier.align(Alignment.TopStart),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HudIconAction(
                    icon = Icons.Filled.Pause,
                    contentDesc = stringResource(R.string.hud_pause),
                    active = false,
                    tag = "hud_pause_button",
                    onClick = onOpenPause
                )

                HudPill(
                    testTag = "hud_weather_button",
                    onClick = onCycleWeather
                ) {
                    val wIcon = when (settings.weather) {
                        WeatherType.SUNNY -> Icons.Filled.WbSunny
                        WeatherType.CLOUDY, WeatherType.FOG -> Icons.Filled.Cloud
                        WeatherType.RAIN -> Icons.Filled.WaterDrop
                        WeatherType.THUNDERSTORM -> Icons.Filled.Thunderstorm
                    }
                    Icon(
                        imageVector = wIcon,
                        contentDescription = "Cycle weather",
                        tint = ExpeditionAmber,
                        modifier = Modifier.size(14.dp)
                    )
                }

                HudPill(
                    testTag = "hud_time_button",
                    onClick = onCycleTime
                ) {
                    Text(
                        text = settings.timeOfDay.label.uppercase().take(4),
                        style = MaterialTheme.typography.labelSmall,
                        color = MistSecondary
                    )
                }
            }

            if (settings.showFps || settings.showDevPanel) {
                FpsBadgeLeaf(
                    perfMetricsFlow = perfMetricsFlow,
                    devPanelOpen = settings.showDevPanel,
                    onToggleDevPanel = onToggleDevPanel
                )
            }

            if (settings.showDevPanel) {
                DevPerformancePanel(
                    perfMetricsFlow = perfMetricsFlow,
                    onClose = onToggleDevPanel
                )
            }
        }

        // ====== TOP-CENTER: DIGITAL SPEEDOMETER, RPM BAR, GEAR & SYSTEM INDICATORS ======
        Column(
            modifier = Modifier.align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TopDigitalSpeedometerLeaf(
                telemetryFlow = telemetryFlow,
                speedUnit = settings.speedUnit
            )

            // Transient alerts & discovery banners (zero clutter when idle)
            AnimatedVisibility(
                visible = discoveryToast != null,
                enter = fadeIn() + slideInVertically { -20 },
                exit = fadeOut() + slideOutVertically { -20 }
            ) {
                discoveryToast?.let { vp ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(HudGlassDark)
                            .border(1.2.dp, ExpeditionAmber, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Explore,
                            contentDescription = "Viewpoint discovered",
                            tint = AlpineGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "VIEWPOINT DISCOVERED",
                                style = MaterialTheme.typography.labelSmall,
                                color = ExpeditionAmber
                            )
                            Text(
                                text = vp.name.uppercase(),
                                style = MaterialTheme.typography.labelLarge,
                                color = CreamParchment
                            )
                        }
                    }
                }
            }

            VehicleStatusAlertsLeaf(
                telemetryFlow = telemetryFlow,
                onResetVehicle = onResetVehicle
            )
        }

        // ====== TOP-RIGHT: COMPACT MINI-MAP (WITH EXPAND BUTTON) + RESET & FULLSCREEN ======
        Row(
            modifier = Modifier.align(Alignment.TopEnd),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.End
            ) {
                ResetActionLeaf(
                    telemetryFlow = telemetryFlow,
                    onResetVehicle = onResetVehicle
                )
                HudIconAction(
                    icon = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                    contentDesc = if (isFullscreen) "Exit full screen" else "Enter full screen",
                    active = false,
                    tag = "hud_fullscreen_button",
                    onClick = onToggleFullscreen
                )
            }

            MiniMapLeaf(
                terrain = terrain,
                telemetryFlow = telemetryFlow,
                discoveredIds = discoveredIds,
                remoteVehiclesProvider = remoteVehiclesProvider,
                onExpandMap = onOpenExpandedMap
            )
        }
    }
}

@Composable
private fun TopDigitalSpeedometerLeaf(
    telemetryFlow: StateFlow<VehicleTelemetry>,
    speedUnit: SpeedUnit
) {
    val telemetry by telemetryFlow.collectAsStateWithLifecycle()

    // Subtle gear-shift flash pulse
    var shiftPulse by remember { mutableStateOf(false) }
    LaunchedEffect(telemetry.gear) {
        shiftPulse = true
        delay(220)
        shiftPulse = false
    }
    val gearScale by animateFloatAsState(
        targetValue = if (shiftPulse) 1.16f else 1.0f,
        animationSpec = tween(durationMillis = 160),
        label = "gear_pulse"
    )
    val gearBgColor by animateColorAsState(
        targetValue = when {
            !telemetry.engineRunning -> BrakeCrimson.copy(alpha = 0.25f)
            telemetry.gear == "R" -> BrakeCrimson.copy(alpha = 0.30f)
            shiftPulse -> ExpeditionAmber.copy(alpha = 0.45f)
            else -> ExpeditionAmber.copy(alpha = 0.18f)
        },
        animationSpec = tween(160),
        label = "gear_bg"
    )

    val displaySpeed = speedUnit.formatSpeed(telemetry.speedKmh)
    val rpmFraction = if (telemetry.engineRunning) {
        ((telemetry.rpm - 600f) / (telemetry.maxRpm - 600f)).coerceIn(0f, 1f)
    } else {
        0f
    }

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(HudGlassDark.copy(alpha = 0.80f))
            .border(1.dp, HudBorderLight, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("hud_speedometer"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Digital Speed + Unit
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = displaySpeed.toString().padStart(2, '0'),
                    fontFamily = TelemetryFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 26.sp,
                    lineHeight = 26.sp,
                    color = if (telemetry.engineRunning) CreamParchment else MistSecondary
                )
                Text(
                    text = speedUnit.unitSuffix,
                    style = MaterialTheme.typography.labelSmall,
                    color = MistSecondary,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }

            // Gear Indicator with shift pulse
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = gearScale
                        scaleY = gearScale
                    }
                    .clip(RoundedCornerShape(8.dp))
                    .background(gearBgColor)
                    .border(
                        1.dp,
                        if (telemetry.gear == "R") BrakeCrimson else ExpeditionAmber,
                        RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 9.dp, vertical = 3.dp)
                    .testTag("hud_gear_indicator")
            ) {
                Text(
                    text = telemetry.gear,
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = if (telemetry.gear == "R") CreamParchment else ExpeditionAmber
                )
            }

            // Compact Drivetrain & Terrain Status Badges
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusChipText(
                        text = if (telemetry.isAwd) "AWD" else "2WD",
                        color = if (telemetry.isAwd) SageLeaf else MistSecondary
                    )
                    if (telemetry.diffLock) {
                        StatusChipText(text = "LOCK", color = AlpineGold)
                    }
                    if (telemetry.lowRange) {
                        StatusChipText(text = "4L", color = ExpeditionAmber)
                    }
                    if (!telemetry.engineRunning) {
                        StatusChipText(text = "ENG OFF", color = BrakeCrimson)
                    }
                    if (telemetry.headlightsOn) {
                        Icon(
                            imageVector = Icons.Filled.Highlight,
                            contentDescription = "Headlights on",
                            tint = AlpineGold,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    if (telemetry.hazardsOn) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = "Hazard lights active",
                            tint = ExpeditionAmber,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    if (telemetry.winchActive) {
                        Icon(
                            imageVector = Icons.Filled.Anchor,
                            contentDescription = "Winch pulling",
                            tint = RiverTeal,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }

                // Terrain + Slope Incline readout
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(telemetry.terrainType.badgeColor)
                    )
                    Text(
                        text = telemetry.terrainType.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = MistSecondary
                    )
                    Text(
                        text = "${telemetry.pitchDeg.roundToInt()}°",
                        fontFamily = TelemetryFontFamily,
                        fontSize = 10.sp,
                        color = MistSecondary
                    )
                    if (telemetry.manualTransmission) {
                        Text(
                            text = "MAN",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = RiverTeal
                        )
                    }
                }
            }
        }

        // Sleek horizontal RPM telemetry bar
        Canvas(
            modifier = Modifier
                .width(214.dp)
                .height(4.dp)
        ) {
            drawRoundRect(
                color = Color.White.copy(alpha = 0.14f),
                size = size,
                cornerRadius = CornerRadius(4f, 4f)
            )
            val fillColor = when {
                !telemetry.engineRunning -> MistSecondary.copy(alpha = 0.3f)
                rpmFraction > 0.85f -> BrakeCrimson
                rpmFraction > 0.65f -> AlpineGold
                else -> SageLeaf
            }
            if (rpmFraction > 0.01f) {
                drawRoundRect(
                    color = fillColor,
                    size = Size(size.width * rpmFraction, size.height),
                    cornerRadius = CornerRadius(4f, 4f)
                )
            }
        }
    }
}

@Composable
private fun StatusChipText(text: String, color: Color) {
    Text(
        text = text,
        fontFamily = TelemetryFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        color = color
    )
}

@Composable
private fun VehicleStatusAlertsLeaf(
    telemetryFlow: StateFlow<VehicleTelemetry>,
    onResetVehicle: () -> Unit
) {
    val alertFlow = remember(telemetryFlow) {
        telemetryFlow.map { Triple(it.isFlipped, it.engineRunning, it.winchActive) }.distinctUntilChanged()
    }
    val alerts by alertFlow.collectAsStateWithLifecycle(
        initialValue = Triple(
            telemetryFlow.value.isFlipped,
            telemetryFlow.value.engineRunning,
            telemetryFlow.value.winchActive
        )
    )
    val (isFlipped, engineRunning, winchActive) = alerts

    if (isFlipped) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(BrakeCrimson.copy(alpha = 0.90f))
                .clickable(onClick = onResetVehicle)
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .testTag("flipped_reset_banner"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Filled.Refresh, contentDescription = "Recover vehicle", tint = CreamParchment, modifier = Modifier.size(16.dp))
            Text(
                text = "VEHICLE ROLLED — TAP TO RECOVER",
                style = MaterialTheme.typography.labelMedium,
                color = CreamParchment,
                fontWeight = FontWeight.Bold
            )
        }
    } else if (!engineRunning) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(HudGlassDark.copy(alpha = 0.88f))
                .border(1.dp, BrakeCrimson.copy(alpha = 0.8f), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .testTag("engine_off_banner"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Filled.PowerSettingsNew, contentDescription = "Engine stopped", tint = BrakeCrimson, modifier = Modifier.size(14.dp))
            Text(
                text = "ENGINE OFF — TAP ENG TO START",
                style = MaterialTheme.typography.labelSmall,
                color = CreamParchment
            )
        }
    } else if (winchActive) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(HudGlassDark.copy(alpha = 0.88f))
                .border(1.dp, RiverTeal, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .testTag("winch_active_banner"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Filled.Anchor, contentDescription = "Winch pulling", tint = RiverTeal, modifier = Modifier.size(14.dp))
            Text(
                text = "RECOVERY WINCH ENGAGED — PULLING",
                style = MaterialTheme.typography.labelSmall,
                color = RiverTeal,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun ResetActionLeaf(
    telemetryFlow: StateFlow<VehicleTelemetry>,
    onResetVehicle: () -> Unit
) {
    val flippedFlow = remember(telemetryFlow) { telemetryFlow.map { it.isFlipped }.distinctUntilChanged() }
    val isFlipped by flippedFlow.collectAsStateWithLifecycle(initialValue = telemetryFlow.value.isFlipped)
    HudIconAction(
        icon = Icons.Filled.Refresh,
        contentDesc = stringResource(R.string.hud_reset),
        active = isFlipped,
        tag = "hud_reset_button",
        onClick = onResetVehicle
    )
}

@Composable
private fun MiniMapLeaf(
    terrain: TerrainGenerator,
    telemetryFlow: StateFlow<VehicleTelemetry>,
    discoveredIds: Set<String>,
    remoteVehiclesProvider: () -> List<InterpolatedRemoteVehicle>,
    onExpandMap: () -> Unit
) {
    val telemetry by telemetryFlow.collectAsStateWithLifecycle()
    MiniMapWidget(
        terrain = terrain,
        posX = telemetry.posX,
        posZ = telemetry.posZ,
        headingRad = telemetry.headingRad,
        discoveredIds = discoveredIds,
        remoteVehicles = remoteVehiclesProvider(),
        onExpandMap = onExpandMap
    )
}

@Composable
private fun FpsBadgeLeaf(
    perfMetricsFlow: StateFlow<PerformanceMetrics>,
    devPanelOpen: Boolean,
    onToggleDevPanel: () -> Unit
) {
    val badgeFlow = remember(perfMetricsFlow) {
        perfMetricsFlow.map { Pair(it.currentFps, it.frameTimeMs) }.distinctUntilChanged()
    }
    val badge by badgeFlow.collectAsStateWithLifecycle(
        initialValue = Pair(perfMetricsFlow.value.currentFps, perfMetricsFlow.value.frameTimeMs)
    )
    val fps = badge.first
    val msStr = String.format(Locale.US, "%.1f", badge.second)
    HudPill(testTag = "fps_badge", onClick = onToggleDevPanel) {
        Icon(
            imageVector = Icons.Filled.Speed,
            contentDescription = "Toggle developer performance panel",
            tint = if (devPanelOpen) ExpeditionAmber else MistSecondary,
            modifier = Modifier.size(13.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = "$fps FPS • ${msStr}ms",
            style = MaterialTheme.typography.labelSmall,
            color = when {
                fps >= 45 -> SageLeaf
                fps >= 30 -> AlpineGold
                else -> BrakeCrimson
            }
        )
    }
}

@Composable
private fun DevPerformancePanel(
    perfMetricsFlow: StateFlow<PerformanceMetrics>,
    onClose: () -> Unit
) {
    val m by perfMetricsFlow.collectAsStateWithLifecycle()
    val fpsColor = when {
        m.averageFps >= 45 -> SageLeaf
        m.averageFps >= 30 -> AlpineGold
        else -> BrakeCrimson
    }
    val trisK = String.format(Locale.US, "%.1fK", m.triangles / 1000f)
    val frameMsStr = String.format(Locale.US, "%.1f", m.frameTimeMs)
    val p95MsStr = String.format(Locale.US, "%.1f", m.p95FrameTimeMs)
    val physMsStr = String.format(Locale.US, "%.2f", m.physicsTimeMs)
    val scalePct = (m.renderScale * 100f).roundToInt()

    Column(
        modifier = Modifier
            .width(254.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(HudGlassDark.copy(alpha = 0.90f))
            .border(1.dp, HudBorderLight, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .testTag("dev_performance_panel"),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "GFX MGR • ${m.presetLabel} (${m.activeQualityLabel})",
                style = MaterialTheme.typography.labelSmall,
                color = ExpeditionAmber
            )
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Close performance panel",
                tint = MistSecondary,
                modifier = Modifier
                    .size(16.dp)
                    .clickable(onClick = onClose)
                    .testTag("dev_panel_close")
            )
        }
        Text(
            text = "FPS ${m.currentFps} | AVG ${m.averageFps} | MIN ${m.minFps}",
            fontFamily = TelemetryFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = fpsColor
        )
        Text(
            text = "Frame ${frameMsStr}ms (P95 ${p95MsStr}ms) • Phys ${physMsStr}ms",
            fontFamily = TelemetryFontFamily,
            fontSize = 10.sp,
            color = CreamParchment
        )
        Text(
            text = "Calls ${m.drawCalls} • Tris $trisK • Heap ${m.memoryUsedMb}/${m.memoryMaxMb}MB",
            fontFamily = TelemetryFontFamily,
            fontSize = 10.sp,
            color = CreamParchment
        )
        Text(
            text = "Res $scalePct% (${m.viewportW}x${m.viewportH}) • Shd ${if (m.shadowSize > 0) "${m.shadowSize}px" else "OFF"}",
            fontFamily = TelemetryFontFamily,
            fontSize = 10.sp,
            color = MistSecondary
        )
        Text(
            text = "Grass ${m.grassDensityPct}% (${m.visibleGrass}) • Trees ${m.visibleTrees} (LOD0 ${m.treeLod0Dist}m)",
            fontFamily = TelemetryFontFamily,
            fontSize = 10.sp,
            color = MistSecondary
        )
        Text(
            text = "State: ${m.transitionStateLabel} • Physics 90Hz & MP Locked",
            fontFamily = TelemetryFontFamily,
            fontSize = 10.sp,
            color = if (m.transitionStateLabel == "STABLE" || m.transitionStateLabel == "LOCKED") SageLeaf else AlpineGold
        )
    }
}

/**
 * Bakes Green Valley's static 64x64 topographic terrain map once into an ARGB_8888 ImageBitmap,
 * replacing per-frame Compose Canvas drawRect loops with a single GPU texture blit.
 */
@Composable
internal fun rememberTerrainMapBitmap(terrain: TerrainGenerator): ImageBitmap {
    return remember(terrain) {
        val res = terrain.miniMapRes
        val pixels = IntArray(res * res)
        for (i in 0 until res * res) {
            pixels[i] = when (terrain.miniMapTypes[i]) {
                TerrainType.WATER -> 0xFF28758A.toInt()
                TerrainType.SAND -> 0xFF9C8862.toInt()
                TerrainType.MUD -> 0xFF654028.toInt()
                TerrainType.GRAVEL -> 0xFF837D70.toInt()
                TerrainType.ROCK -> 0xFF5A6268.toInt()
                TerrainType.SNOW -> 0xFFC8DCE9.toInt()
                TerrainType.WOOD_BRIDGE -> 0xFFC68A46.toInt()
                TerrainType.GRASS -> 0xFF2E4F2D.toInt()
            }
        }
        val bmp = Bitmap.createBitmap(res, res, Bitmap.Config.ARGB_8888)
        bmp.setPixels(pixels, 0, res, 0, 0, res, res)
        bmp.asImageBitmap()
    }
}

@Composable
private fun MiniMapWidget(
    terrain: TerrainGenerator,
    posX: Float,
    posZ: Float,
    headingRad: Float,
    discoveredIds: Set<String>,
    remoteVehicles: List<InterpolatedRemoteVehicle>,
    onExpandMap: () -> Unit
) {
    val mapBitmap = rememberTerrainMapBitmap(terrain)
    val arrowPath = remember { Path() }

    Box(
        modifier = Modifier
            .size(102.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(HudGlassDark)
            .border(1.dp, HudBorderLight, RoundedCornerShape(14.dp))
            .clickable(onClick = onExpandMap)
            .padding(4.dp)
            .testTag("hud_minimap")
    ) {
        Canvas(modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))) {
            drawImage(
                image = mapBitmap,
                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                filterQuality = FilterQuality.Medium
            )

            val half = TerrainGenerator.WORLD_HALF_SIZE
            val invWorld = 1f / (half * 2f)

            // Viewpoint & checkpoint markers
            for (vp in terrain.viewpoints) {
                val ux = ((vp.x + half) * invWorld).coerceIn(0f, 1f) * size.width
                val uz = ((vp.z + half) * invWorld).coerceIn(0f, 1f) * size.height
                val isFound = vp.id in discoveredIds
                drawCircle(
                    color = if (isFound) SageLeaf else AlpineGold,
                    radius = 3.0f,
                    center = Offset(ux, uz)
                )
            }

            // Live Multiplayer remote players on minimap
            for (rv in remoteVehicles) {
                val rx = ((rv.position.x + half) * invWorld).coerceIn(0f, 1f) * size.width
                val rz = ((rv.position.z + half) * invWorld).coerceIn(0f, 1f) * size.height
                drawCircle(
                    color = Color.Black.copy(alpha = 0.65f),
                    radius = 4.6f,
                    center = Offset(rx, rz)
                )
                drawCircle(
                    color = if (rv.helpRequested) BrakeCrimson else RiverTeal,
                    radius = 3.4f,
                    center = Offset(rx, rz)
                )
            }

            // Local player heading arrow
            val px = ((posX + half) * invWorld).coerceIn(0f, 1f) * size.width
            val pz = ((posZ + half) * invWorld).coerceIn(0f, 1f) * size.height
            val deg = Math.toDegrees(headingRad.toDouble()).toFloat()
            rotate(degrees = -deg + 180f, pivot = Offset(px, pz)) {
                arrowPath.reset()
                arrowPath.moveTo(px, pz - 7f)
                arrowPath.lineTo(px + 5f, pz + 6f)
                arrowPath.lineTo(px, pz + 3f)
                arrowPath.lineTo(px - 5f, pz + 6f)
                arrowPath.close()
                drawPath(arrowPath, color = ExpeditionAmber)
            }
        }

        // Expand Map indicator badge in bottom-right corner
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(3.dp)
                .size(22.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(HudGlassDark.copy(alpha = 0.85f))
                .border(0.8.dp, HudBorderLight, RoundedCornerShape(6.dp))
                .testTag("hud_expand_map_button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.OpenInFull,
                contentDescription = "Expand tactical map",
                tint = CreamParchment,
                modifier = Modifier.size(12.dp)
            )
        }
    }
}

@Composable
private fun HudPill(
    testTag: String,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val mod = Modifier
        .height(38.dp)
        .clip(RoundedCornerShape(11.dp))
        .background(HudGlassDark.copy(alpha = 0.78f))
        .border(1.dp, HudBorderLight, RoundedCornerShape(11.dp))
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .padding(horizontal = 10.dp)
        .testTag(testTag)
    Row(
        modifier = mod,
        verticalAlignment = Alignment.CenterVertically
    ) {
        content()
    }
}

@Composable
private fun HudIconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDesc: String,
    active: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(if (active) ExpeditionAmber.copy(alpha = 0.28f) else HudGlassDark.copy(alpha = 0.80f))
            .border(1.1.dp, if (active) ExpeditionAmber else HudBorderLight, RoundedCornerShape(13.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDesc,
            tint = if (active) ExpeditionAmber else CreamParchment,
            modifier = Modifier.size(21.dp)
        )
    }
}

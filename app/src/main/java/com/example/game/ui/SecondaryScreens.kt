package com.example.game.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.game.graphics.PerformanceMetrics
import com.example.game.model.ControlHandedness
import com.example.game.model.ControlLayoutConfig
import com.example.game.model.ControlLayoutPreset
import com.example.game.model.ControlSlotId
import com.example.game.model.CustomLayoutSlot
import com.example.game.model.GameSettings
import com.example.game.model.GraphicsMode
import com.example.game.model.SpeedUnit
import com.example.game.model.SteeringMode
import com.example.game.model.TimeOfDay
import com.example.game.model.TransmissionMode
import com.example.game.model.Viewpoint
import com.example.game.model.WeatherType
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
import com.example.ui.theme.TelemetryFontFamily
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.roundToInt

enum class SettingsTab(val label: String, val icon: ImageVector) {
    CONTROLS("CONTROLS", Icons.Filled.Gamepad),
    GRAPHICS("GRAPHICS", Icons.Filled.Tune),
    AUDIO("AUDIO", Icons.AutoMirrored.Filled.VolumeUp),
    GAMEPLAY("GAMEPLAY", Icons.Filled.SportsEsports)
}

@Composable
private fun ScreenHeaderBar(title: String, backTag: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(HudGlassPanel)
                .border(1.dp, HudBorderLight, RoundedCornerShape(12.dp))
                .clickable(onClick = onBack)
                .padding(horizontal = 14.dp)
                .testTag(backTag),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.btn_back),
                tint = CreamParchment,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = stringResource(R.string.btn_back),
                style = MaterialTheme.typography.labelLarge,
                color = CreamParchment
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = CreamParchment
        )
    }
}

/**
 * Interactive GREEN VALLEY Maps & Viewpoint Deployment screen.
 */
@Composable
fun MapsScreen(
    terrain: TerrainGenerator,
    discoveredIds: Set<String>,
    onDeployAt: (Viewpoint) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var selectedVp by remember { mutableStateOf(terrain.viewpoints.first()) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PineObsidian.copy(alpha = 0.78f))
            .safeDrawingPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ScreenHeaderBar(
                title = "${stringResource(R.string.maps_title)}  •  ${stringResource(R.string.maps_green_valley)}",
                backTag = "maps_back_button",
                onBack = onBack
            )

            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1.1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(HudGlassPanel)
                        .border(1.dp, HudBorderLight, RoundedCornerShape(16.dp))
                        .padding(10.dp)
                ) {
                    val mapBitmap = rememberTerrainMapBitmap(terrain)
                    Canvas(modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))) {
                        drawImage(
                            image = mapBitmap,
                            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                            filterQuality = FilterQuality.Medium
                        )

                        val half = TerrainGenerator.WORLD_HALF_SIZE
                        for (vp in terrain.viewpoints) {
                            val px = ((vp.x + half) / (half * 2f)) * size.width
                            val pz = ((vp.z + half) / (half * 2f)) * size.height
                            val isSel = vp.id == selectedVp.id
                            val isDisc = vp.id in discoveredIds
                            if (isSel) {
                                drawCircle(ExpeditionAmber.copy(alpha = 0.35f), 18f, Offset(px, pz))
                            }
                            drawCircle(
                                color = if (isSel) ExpeditionAmber else if (isDisc) SageLeaf else AlpineGold,
                                radius = if (isSel) 9f else 6.5f,
                                center = Offset(px, pz)
                            )
                        }
                    }

                    Text(
                        text = "GREEN VALLEY  360m × 360m",
                        style = MaterialTheme.typography.labelSmall,
                        color = CreamParchment,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(PineObsidian.copy(alpha = 0.72f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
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
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "EXPLORATION LOCATIONS (${discoveredIds.size}/${terrain.viewpoints.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = ExpeditionAmber
                        )
                        terrain.viewpoints.forEach { vp ->
                            val isSel = vp.id == selectedVp.id
                            val isDisc = vp.id in discoveredIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSel) ExpeditionAmber.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.05f))
                                    .border(
                                        1.dp,
                                        if (isSel) ExpeditionAmber else Color.White.copy(alpha = 0.12f),
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { selectedVp = vp }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("map_vp_${vp.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(vp.terrainHighlight.badgeColor)
                                        )
                                        Text(
                                            text = vp.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (isSel) ExpeditionAmber else CreamParchment
                                        )
                                    }
                                    Text(
                                        text = vp.description,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MistSecondary
                                    )
                                }
                                Icon(
                                    imageVector = if (isDisc) Icons.Filled.CheckCircle else Icons.Filled.Place,
                                    contentDescription = if (isDisc) "Discovered" else "Undiscovered",
                                    tint = if (isDisc) SageLeaf else AlpineGold,
                                    modifier = Modifier.size(18.dp)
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
                            .clickable { onDeployAt(selectedVp) }
                            .testTag("maps_deploy_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Explore,
                            contentDescription = "Deploy here",
                            tint = PineObsidian,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${stringResource(R.string.maps_spawn_here)}: ${selectedVp.name.uppercase()}",
                            style = MaterialTheme.typography.labelLarge,
                            color = PineObsidian
                        )
                    }
                }
            }
        }
    }
}

/**
 * Complete Tabbed Settings Screen organized cleanly into 4 console-style categories:
 * 1. CONTROLS (3 steering modes, sensitivity, sizes, opacity, spacing, presets, Customize Layout)
 * 2. GRAPHICS (Auto/Low/Medium/High/Ultra Graphics Manager, Weather/Time, Developer Live FPS)
 * 3. AUDIO (Master, Engine, Effects, Environment Ambience, Music)
 * 4. GAMEPLAY (KM/H vs MPH, Automatic vs Manual Transmission, Camera Sensitivity, Vibration)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: GameSettings,
    perfMetricsFlow: StateFlow<PerformanceMetrics> = remember { MutableStateFlow(PerformanceMetrics()) },
    initialTab: SettingsTab = SettingsTab.CONTROLS,
    onOpenControlCustomizer: (() -> Unit)? = null,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PineObsidian.copy(alpha = 0.86f))
            .safeDrawingPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(HudGlassPanel)
                            .border(1.dp, HudBorderLight, RoundedCornerShape(12.dp))
                            .clickable(onClick = onBack)
                            .padding(horizontal = 14.dp)
                            .testTag("settings_back_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.btn_back),
                            tint = CreamParchment,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(stringResource(R.string.btn_back), style = MaterialTheme.typography.labelLarge, color = CreamParchment)
                    }
                    Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineMedium, color = CreamParchment)
                }

                // Category Tab Selector
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        Row(
                            modifier = Modifier
                                .height(44.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (selected) ExpeditionAmber else HudGlassPanel)
                                .border(1.dp, if (selected) ExpeditionAmber else HudBorderLight, RoundedCornerShape(11.dp))
                                .clickable { activeTab = tab }
                                .padding(horizontal = 12.dp)
                                .testTag("settings_tab_${tab.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = if (selected) PineObsidian else MistSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) PineObsidian else CreamParchment
                            )
                        }
                    }
                }
            }

            // Tab Content Body
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (activeTab) {
                    SettingsTab.CONTROLS -> ControlsSettingsTab(
                        settings = settings,
                        onOpenControlCustomizer = onOpenControlCustomizer,
                        onUpdateSettings = onUpdateSettings
                    )
                    SettingsTab.GRAPHICS -> GraphicsSettingsTab(
                        settings = settings,
                        perfMetricsFlow = perfMetricsFlow,
                        onUpdateSettings = onUpdateSettings
                    )
                    SettingsTab.AUDIO -> AudioSettingsTab(
                        settings = settings,
                        onUpdateSettings = onUpdateSettings
                    )
                    SettingsTab.GAMEPLAY -> GameplaySettingsTab(
                        settings = settings,
                        onUpdateSettings = onUpdateSettings
                    )
                }
            }
        }
    }
}

@Composable
private fun ControlsSettingsTab(
    settings: GameSettings,
    onOpenControlCustomizer: (() -> Unit)?,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit
) {
    val layout = settings.controlLayout
    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        // Left: Steering Mode, Sensitivity, Layout Presets & Launch Customizer
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(16.dp))
                .background(HudGlassPanel)
                .border(1.dp, HudBorderLight, RoundedCornerShape(16.dp))
                .padding(14.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Text("STEERING MODE", style = MaterialTheme.typography.labelMedium, color = ExpeditionAmber)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SteeringMode.entries.forEach { sm ->
                    val active = settings.steeringMode == sm
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) SageLeaf.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.06f))
                            .border(1.dp, if (active) SageLeaf else HudBorderLight, RoundedCornerShape(10.dp))
                            .clickable { onUpdateSettings { it.copy(steeringMode = sm) } }
                            .testTag("settings_steer_${sm.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = sm.shortLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) SageLeaf else CreamParchment
                        )
                    }
                }
            }

            RangeSettingSlider(
                label = "Steering Sensitivity",
                value = settings.steeringSensitivity,
                range = 0.50f..1.80f,
                valueLabel = "${(settings.steeringSensitivity * 100).roundToInt()}%",
                onValueChange = { v -> onUpdateSettings { it.copy(steeringSensitivity = v) } }
            )

            Text("HANDEDNESS LAYOUT", style = MaterialTheme.typography.labelMedium, color = ExpeditionAmber)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ControlHandedness.entries.forEach { hand ->
                    val active = layout.handedness == hand
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) RiverTeal.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.06f))
                            .border(1.dp, if (active) RiverTeal else HudBorderLight, RoundedCornerShape(10.dp))
                            .clickable {
                                onUpdateSettings {
                                    it.copy(
                                        controlLayout = it.controlLayout.withHandedness(hand),
                                        activeCustomSlotIndex = null
                                    )
                                }
                            }
                            .testTag("settings_hand_${hand.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = hand.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (active) RiverTeal else CreamParchment
                        )
                    }
                }
            }

            Text("BUTTON LAYOUT PRESETS", style = MaterialTheme.typography.labelMedium, color = ExpeditionAmber)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    ControlLayoutPreset.BALANCED,
                    ControlLayoutPreset.COMPACT_THUMB,
                    ControlLayoutPreset.WIDE_TABLET
                ).forEach { preset ->
                    val active = layout.preset == preset
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) ExpeditionAmber.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f))
                            .border(1.dp, if (active) ExpeditionAmber else HudBorderLight, RoundedCornerShape(10.dp))
                            .clickable {
                                onUpdateSettings {
                                    it.copy(
                                        controlLayout = ControlLayoutConfig.forPreset(preset, it.controlLayout.handedness),
                                        activeCustomSlotIndex = null
                                    )
                                }
                            }
                            .testTag("settings_preset_${preset.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) ExpeditionAmber else CreamParchment
                        )
                    }
                }
            }

            // Custom Save Slots Quick Switcher
            Text("CUSTOM SAVE SLOTS", style = MaterialTheme.typography.labelMedium, color = ExpeditionAmber)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val normalizedSlots = CustomLayoutSlot.emptySlots().map { empty ->
                    settings.customLayoutSlots.find { it.slotIndex == empty.slotIndex } ?: empty
                }
                normalizedSlots.forEach { slot ->
                    val active = settings.activeCustomSlotIndex == slot.slotIndex && slot.isOccupied
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) AlpineGold.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f))
                            .border(
                                1.dp,
                                if (active) AlpineGold else HudBorderLight.copy(alpha = if (slot.isOccupied) 0.9f else 0.4f),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable(enabled = slot.isOccupied) {
                                slot.layout?.let { saved ->
                                    onUpdateSettings {
                                        it.copy(
                                            controlLayout = saved.sanitized(),
                                            activeCustomSlotIndex = slot.slotIndex
                                        )
                                    }
                                }
                            }
                            .testTag("settings_slot_${slot.slotIndex + 1}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = slot.name.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (active) AlpineGold else if (slot.isOccupied) CreamParchment else MistSecondary
                        )
                        Text(
                            text = slot.layout?.handedness?.shortLabel ?: "EMPTY",
                            fontSize = 9.sp,
                            color = if (slot.isOccupied) SageLeaf else MistSecondary.copy(alpha = 0.7f)
                        )
                    }
                }
            }

            if (onOpenControlCustomizer != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1.4f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ExpeditionAmber)
                            .clickable(onClick = onOpenControlCustomizer)
                            .testTag("settings_open_customizer"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Filled.OpenWith, contentDescription = "Customize layout", tint = PineObsidian, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("LAYOUT EDITOR", style = MaterialTheme.typography.labelLarge, color = PineObsidian, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        modifier = Modifier
                            .weight(0.8f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, HudBorderLight, RoundedCornerShape(12.dp))
                            .clickable {
                                onUpdateSettings {
                                    it.copy(
                                        controlLayout = ControlLayoutConfig.forPreset(
                                            ControlLayoutPreset.BALANCED,
                                            ControlHandedness.RIGHT_HANDED
                                        ),
                                        activeCustomSlotIndex = null
                                    )
                                }
                            }
                            .testTag("settings_reset_layout"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("RESET", style = MaterialTheme.typography.labelMedium, color = MistSecondary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Right: Individual Control Size, Global Size, Opacity & Spacing Sliders
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(16.dp))
                .background(HudGlassPanel)
                .border(1.dp, HudBorderLight, RoundedCornerShape(16.dp))
                .padding(14.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("CONTROL SIZING, OPACITY & SPACING", style = MaterialTheme.typography.labelMedium, color = ExpeditionAmber)
            RangeSettingSlider(
                label = "Global Button Size",
                value = layout.globalButtonSize,
                range = ControlLayoutConfig.MIN_GLOBAL_SCALE..ControlLayoutConfig.MAX_GLOBAL_SCALE,
                valueLabel = "${(layout.globalButtonSize * 100).roundToInt()}%",
                onValueChange = { v ->
                    onUpdateSettings {
                        it.copy(
                            controlLayout = it.controlLayout.copy(
                                preset = ControlLayoutPreset.CUSTOM,
                                globalButtonSize = v
                            ).sanitized(),
                            activeCustomSlotIndex = null
                        )
                    }
                }
            )
            RangeSettingSlider(
                label = "Steering Control Size",
                value = layout.steeringSize,
                range = ControlLayoutConfig.MIN_SCALE..ControlLayoutConfig.MAX_SCALE,
                valueLabel = "${(layout.steeringSize * 100).roundToInt()}%",
                onValueChange = { v ->
                    onUpdateSettings {
                        it.copy(controlLayout = it.controlLayout.withSize(ControlSlotId.STEERING, v), activeCustomSlotIndex = null)
                    }
                }
            )
            RangeSettingSlider(
                label = "Accelerator Pedal Size",
                value = layout.acceleratorSize,
                range = ControlLayoutConfig.MIN_SCALE..ControlLayoutConfig.MAX_SCALE,
                valueLabel = "${(layout.acceleratorSize * 100).roundToInt()}%",
                onValueChange = { v ->
                    onUpdateSettings {
                        it.copy(controlLayout = it.controlLayout.withSize(ControlSlotId.ACCELERATOR, v), activeCustomSlotIndex = null)
                    }
                }
            )
            RangeSettingSlider(
                label = "Brake Pedal Size",
                value = layout.brakeSize,
                range = ControlLayoutConfig.MIN_SCALE..ControlLayoutConfig.MAX_SCALE,
                valueLabel = "${(layout.brakeSize * 100).roundToInt()}%",
                onValueChange = { v ->
                    onUpdateSettings {
                        it.copy(controlLayout = it.controlLayout.withSize(ControlSlotId.BRAKE, v), activeCustomSlotIndex = null)
                    }
                }
            )
            RangeSettingSlider(
                label = "Reverse & Handbrake Size",
                value = layout.reverseSize,
                range = ControlLayoutConfig.MIN_SCALE..ControlLayoutConfig.MAX_SCALE,
                valueLabel = "${(layout.reverseSize * 100).roundToInt()}%",
                onValueChange = { v ->
                    onUpdateSettings {
                        it.copy(
                            controlLayout = it.controlLayout
                                .withSize(ControlSlotId.REVERSE, v)
                                .withSize(ControlSlotId.HANDBRAKE, v),
                            activeCustomSlotIndex = null
                        )
                    }
                }
            )
            RangeSettingSlider(
                label = "Camera Button Size",
                value = layout.cameraSize,
                range = ControlLayoutConfig.MIN_SCALE..ControlLayoutConfig.MAX_SCALE,
                valueLabel = "${(layout.cameraSize * 100).roundToInt()}%",
                onValueChange = { v ->
                    onUpdateSettings {
                        it.copy(controlLayout = it.controlLayout.withSize(ControlSlotId.CAMERA_BUTTON, v), activeCustomSlotIndex = null)
                    }
                }
            )
            RangeSettingSlider(
                label = "Control Opacity",
                value = layout.controlOpacity,
                range = ControlLayoutConfig.MIN_OPACITY..ControlLayoutConfig.MAX_OPACITY,
                valueLabel = "${(layout.controlOpacity * 100).roundToInt()}%",
                onValueChange = { v ->
                    onUpdateSettings {
                        it.copy(
                            controlLayout = it.controlLayout.copy(preset = ControlLayoutPreset.CUSTOM, controlOpacity = v),
                            activeCustomSlotIndex = null
                        )
                    }
                }
            )
            RangeSettingSlider(
                label = "Button Spacing",
                value = layout.buttonSpacing,
                range = ControlLayoutConfig.MIN_SPACING..ControlLayoutConfig.MAX_SPACING,
                valueLabel = "${(layout.buttonSpacing * 100).roundToInt()}%",
                onValueChange = { v ->
                    onUpdateSettings {
                        it.copy(controlLayout = it.controlLayout.withSpacing(v), activeCustomSlotIndex = null)
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GraphicsSettingsTab(
    settings: GameSettings,
    perfMetricsFlow: StateFlow<PerformanceMetrics>,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit
) {
    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(16.dp))
                .background(HudGlassPanel)
                .border(1.dp, HudBorderLight, RoundedCornerShape(16.dp))
                .padding(14.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Text(stringResource(R.string.settings_graphics), style = MaterialTheme.typography.labelMedium, color = ExpeditionAmber)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                GraphicsMode.entries.forEach { mode ->
                    val active = settings.graphicsMode == mode
                    val isAuto = mode == GraphicsMode.AUTO
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                when {
                                    active && isAuto -> SageLeaf
                                    active -> ExpeditionAmber
                                    else -> Color.White.copy(alpha = 0.06f)
                                }
                            )
                            .border(
                                1.dp,
                                when {
                                    active && isAuto -> SageLeaf
                                    active -> ExpeditionAmber
                                    else -> HudBorderLight
                                },
                                RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                onUpdateSettings {
                                    it.copy(
                                        graphicsMode = mode,
                                        graphicsPreset = mode.toManualPresetOrNull() ?: it.graphicsPreset,
                                        adaptivePerformance = isAuto
                                    )
                                }
                            }
                            .testTag("settings_gfx_${mode.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.shortLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) PineObsidian else CreamParchment
                        )
                    }
                }
            }

            Text(text = settings.graphicsMode.description, style = MaterialTheme.typography.bodyMedium, color = MistSecondary)
            GraphicsManagerLiveSummaryLeaf(graphicsMode = settings.graphicsMode, perfMetricsFlow = perfMetricsFlow)

            Text(stringResource(R.string.settings_environment), style = MaterialTheme.typography.labelMedium, color = ExpeditionAmber)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                WeatherType.entries.forEach { w ->
                    SettingChip(w.label, settings.weather == w, "settings_weather_${w.name.lowercase()}") {
                        onUpdateSettings { it.copy(weather = w) }
                    }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TimeOfDay.entries.forEach { tod ->
                    SettingChip(tod.label, settings.timeOfDay == tod && !settings.autoTimeCycle, "settings_time_${tod.name.lowercase()}") {
                        onUpdateSettings { it.copy(timeOfDay = tod, autoTimeCycle = false) }
                    }
                }
            }
            SettingToggleRow("Dynamic Day / Night Cycle", settings.autoTimeCycle, "settings_auto_cycle") { checked ->
                onUpdateSettings { it.copy(autoTimeCycle = checked) }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(16.dp))
                .background(HudGlassPanel)
                .border(1.dp, HudBorderLight, RoundedCornerShape(16.dp))
                .padding(14.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(stringResource(R.string.settings_developer), style = MaterialTheme.typography.labelMedium, color = RiverTeal)
            DeveloperLiveFpsCard(perfMetricsFlow = perfMetricsFlow)
            SettingToggleRow("HUD Real-Time FPS Counter", settings.showFps, "settings_show_fps") { checked ->
                onUpdateSettings { it.copy(showFps = checked) }
            }
            SettingToggleRow("HUD Expanded Graphics Profiler", settings.showDevPanel, "settings_dev_panel") { checked ->
                onUpdateSettings { it.copy(showDevPanel = checked) }
            }
        }
    }
}

@Composable
private fun AudioSettingsTab(
    settings: GameSettings,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(16.dp))
            .background(HudGlassPanel)
            .border(1.dp, HudBorderLight, RoundedCornerShape(16.dp))
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(stringResource(R.string.settings_audio), style = MaterialTheme.typography.labelMedium, color = ExpeditionAmber)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                VolumeSlider("Master Volume", settings.masterVolume) { v ->
                    onUpdateSettings { it.copy(masterVolume = v) }
                }
                VolumeSlider("Engine & Exhaust", settings.engineVolume) { v ->
                    onUpdateSettings { it.copy(engineVolume = v) }
                }
                VolumeSlider("Tires, Horn & Water FX", settings.effectsVolume) { v ->
                    onUpdateSettings { it.copy(effectsVolume = v) }
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                VolumeSlider("Environment (Forest, Wind & Rain)", settings.ambienceVolume) { v ->
                    onUpdateSettings { it.copy(ambienceVolume = v) }
                }
                VolumeSlider("Alpine Overland Music", settings.musicVolume) { v ->
                    onUpdateSettings { it.copy(musicVolume = v) }
                }
            }
        }
    }
}

@Composable
private fun GameplaySettingsTab(
    settings: GameSettings,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit
) {
    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(16.dp))
                .background(HudGlassPanel)
                .border(1.dp, HudBorderLight, RoundedCornerShape(16.dp))
                .padding(14.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("SPEED UNITS", style = MaterialTheme.typography.labelMedium, color = ExpeditionAmber)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SpeedUnit.entries.forEach { unit ->
                    val active = settings.speedUnit == unit
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) ExpeditionAmber.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.06f))
                            .border(1.dp, if (active) ExpeditionAmber else HudBorderLight, RoundedCornerShape(10.dp))
                            .clickable { onUpdateSettings { it.copy(speedUnit = unit) } }
                            .testTag("settings_unit_${unit.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(unit.label, style = MaterialTheme.typography.labelLarge, color = if (active) ExpeditionAmber else CreamParchment)
                    }
                }
            }

            Text("TRANSMISSION MODE", style = MaterialTheme.typography.labelMedium, color = ExpeditionAmber)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TransmissionMode.entries.forEach { tm ->
                    val active = settings.transmissionMode == tm
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) SageLeaf.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.06f))
                            .border(1.dp, if (active) SageLeaf else HudBorderLight, RoundedCornerShape(10.dp))
                            .clickable { onUpdateSettings { it.copy(transmissionMode = tm) } }
                            .testTag("settings_trans_${tm.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(tm.label, style = MaterialTheme.typography.labelLarge, color = if (active) SageLeaf else CreamParchment)
                    }
                }
            }
            Text(
                text = "Manual mode gives full control over gears R / N / 1–6 via the on-screen gear +/- selector.",
                style = MaterialTheme.typography.bodySmall,
                color = MistSecondary
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(16.dp))
                .background(HudGlassPanel)
                .border(1.dp, HudBorderLight, RoundedCornerShape(16.dp))
                .padding(14.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("CAMERA & HAPTICS", style = MaterialTheme.typography.labelMedium, color = ExpeditionAmber)
            RangeSettingSlider(
                label = "Camera Orbit Sensitivity",
                value = settings.cameraSensitivity,
                range = 0.40f..2.00f,
                valueLabel = "${(settings.cameraSensitivity * 100).roundToInt()}%",
                onValueChange = { v -> onUpdateSettings { it.copy(cameraSensitivity = v) } }
            )
            SettingToggleRow("Vibration & Haptic Feedback", settings.vibrationEnabled, "settings_vibration") { checked ->
                onUpdateSettings { it.copy(vibrationEnabled = checked) }
            }
        }
    }
}

@Composable
private fun GraphicsManagerLiveSummaryLeaf(
    graphicsMode: GraphicsMode,
    perfMetricsFlow: StateFlow<PerformanceMetrics>
) {
    val m by perfMetricsFlow.collectAsStateWithLifecycle()
    val scalePct = (m.renderScale * 100f).roundToInt()
    val statusColor = when {
        graphicsMode != GraphicsMode.AUTO -> ExpeditionAmber
        m.transitionStateLabel == "STABLE" -> SageLeaf
        else -> AlpineGold
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(HudGlassDark.copy(alpha = 0.72f))
            .border(1.dp, HudBorderLight, RoundedCornerShape(12.dp))
            .padding(horizontal = 11.dp, vertical = 8.dp)
            .testTag("settings_graphics_live_summary"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (graphicsMode == GraphicsMode.AUTO) "ACTIVE TIER: ${m.activeQualityLabel}" else "MANUAL PRESET: ${graphicsMode.label}",
                style = MaterialTheme.typography.labelSmall,
                color = CreamParchment
            )
            Text(text = m.transitionStateLabel, style = MaterialTheme.typography.labelSmall, color = statusColor)
        }
        Text(
            text = "Res $scalePct% • Grass ${m.grassDensityPct}% • Tree LOD ${m.treeLod0Dist}m • Shd ${if (m.shadowSize > 0) "${m.shadowSize}px" else "OFF"}",
            fontFamily = TelemetryFontFamily,
            fontSize = 10.sp,
            color = MistSecondary
        )
        Text(
            text = "Particles cap ${m.maxParticlesBudget} • Env FX: ${m.environmentalEffectsLabel} • Physics 90Hz & MP Sync Locked",
            fontFamily = TelemetryFontFamily,
            fontSize = 10.sp,
            color = SageLeaf.copy(alpha = 0.92f)
        )
    }
}

@Composable
private fun DeveloperLiveFpsCard(perfMetricsFlow: StateFlow<PerformanceMetrics>) {
    val m by perfMetricsFlow.collectAsStateWithLifecycle()
    val fpsColor = when {
        m.averageFps >= 45 -> SageLeaf
        m.averageFps >= 30 -> AlpineGold
        else -> BrakeCrimson
    }
    val avgMsStr = String.format(Locale.US, "%.1f", m.frameTimeMs)
    val p95MsStr = String.format(Locale.US, "%.1f", m.p95FrameTimeMs)
    val physMsStr = String.format(Locale.US, "%.2f", m.physicsTimeMs)
    val trisK = String.format(Locale.US, "%.1fK", m.triangles / 1000f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(HudGlassDark.copy(alpha = 0.80f))
            .border(1.dp, RiverTeal.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .testTag("developer_settings_fps_card"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "${m.currentFps}",
                    fontFamily = TelemetryFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp,
                    lineHeight = 24.sp,
                    color = fpsColor,
                    modifier = Modifier.testTag("developer_settings_fps_value")
                )
                Text(
                    text = "FPS  (AVG ${m.averageFps} • MIN ${m.minFps})",
                    fontFamily = TelemetryFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    color = CreamParchment,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
            Text(
                text = "${m.presetLabel} • ${m.activeQualityLabel}",
                fontFamily = TelemetryFontFamily,
                fontSize = 10.sp,
                color = RiverTeal
            )
        }
        Text(
            text = "Frame ${avgMsStr}ms • P95 ${p95MsStr}ms • Physics ${physMsStr}ms (90Hz Fixed)",
            fontFamily = TelemetryFontFamily,
            fontSize = 10.sp,
            color = CreamParchment
        )
        Text(
            text = "GPU ${m.drawCalls} calls • $trisK tris • ${m.viewportW}x${m.viewportH} • FX ${m.activeParticles}/${m.maxParticlesBudget}",
            fontFamily = TelemetryFontFamily,
            fontSize = 10.sp,
            color = MistSecondary
        )
    }
}

@Composable
private fun SettingChip(label: String, active: Boolean, tag: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) ExpeditionAmber.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.06f))
            .border(1.dp, if (active) ExpeditionAmber else HudBorderLight, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = if (active) ExpeditionAmber else CreamParchment)
    }
}

@Composable
private fun SettingToggleRow(label: String, checked: Boolean, tag: String, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = CreamParchment)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = PineObsidian,
                checkedTrackColor = ExpeditionAmber
            )
        )
    }
}

@Composable
private fun RangeSettingSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MistSecondary)
            Text(text = valueLabel, style = MaterialTheme.typography.labelSmall, color = CreamParchment)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = ExpeditionAmber,
                activeTrackColor = ExpeditionAmber,
                inactiveTrackColor = ForestSlate
            )
        )
    }
}

@Composable
private fun VolumeSlider(label: String, value: Float, onValueChange: (Float) -> Unit) {
    RangeSettingSlider(
        label = label,
        value = value,
        range = 0f..1f,
        valueLabel = "${(value * 100).roundToInt()}%",
        onValueChange = onValueChange
    )
}

/**
 * Expedition Dossier & Controls Guide screen.
 */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PineObsidian.copy(alpha = 0.84f))
            .safeDrawingPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ScreenHeaderBar(
                title = stringResource(R.string.about_title),
                backTag = "about_back_button",
                onBack = onBack
            )

            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1.1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(HudGlassPanel)
                        .border(1.dp, HudBorderLight, RoundedCornerShape(16.dp))
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("EXPEDITION BRIEFING", style = MaterialTheme.typography.labelMedium, color = ExpeditionAmber)
                    Text(
                        text = stringResource(R.string.about_description),
                        style = MaterialTheme.typography.bodyLarge,
                        color = CreamParchment
                    )
                    Text("WORLD & SYSTEMS", style = MaterialTheme.typography.labelMedium, color = ExpeditionAmber)
                    Text(
                        text = "• Green Valley 360m open world with 8 surface physics types (Grass, Mud, Gravel, Rocks, Water, Sand, Snow, Timber Bridges)\n" +
                            "• 4-Corner independent coilover suspension, AWD/2WD, Diff Lock, 4L Low-Range & Recovery Winch\n" +
                            "• 3 Steering Modes (Wheel, Buttons, Joystick) with full drag-and-resize Control Layout Customizer\n" +
                            "• 5 camera angles, online multiplayer rooms, 5 weather states, and real-time procedural audio",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MistSecondary
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(0.9f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(HudGlassPanel)
                        .border(1.dp, HudBorderLight, RoundedCornerShape(16.dp))
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("CONTROLS REFERENCE", style = MaterialTheme.typography.labelMedium, color = ExpeditionAmber)
                    KeyBindRow("Touch Left", "Wheel / Buttons / Joystick")
                    KeyBindRow("Touch Right", "Gas, Brake, Reverse, Handbrake, Gear +/-")
                    KeyBindRow("Bottom Bar", "AWD, Diff Lock, 4L, Horn, Lights, Hazards, Winch, Engine")
                    KeyBindRow("Drag Sky", "Orbit Camera View")
                    KeyBindRow("W / S / A / D", "Drive & Steer (Keyboard)")
                    KeyBindRow("Space / C / R", "Handbrake / Camera / Reset")
                    KeyBindRow("L / H", "Headlights / Horn")
                }
            }
        }
    }
}

@Composable
private fun KeyBindRow(key: String, action: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = key, style = MaterialTheme.typography.labelMedium, color = ExpeditionAmber)
        Text(text = action, style = MaterialTheme.typography.bodyMedium, color = CreamParchment)
    }
}

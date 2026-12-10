package com.example.game.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.model.ControlHandedness
import com.example.game.model.ControlLayoutConfig
import com.example.game.model.ControlLayoutPreset
import com.example.game.model.ControlSlotId
import com.example.game.model.ControlSlotPosition
import com.example.game.model.CustomLayoutSlot
import com.example.game.model.SteeringMode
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
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private enum class EditorTab(val label: String) {
    STYLE("SIZE & STYLE"),
    PRESETS("PRESETS & HAND"),
    SLOTS("SAVE SLOTS")
}

/**
 * Complete Interactive Mobile Control Layout Editor:
 * - Drag, resize & reposition Steering, Accelerator, Brake, Reverse, Handbrake, Camera, Gear & Systems Bar
 * - Visual HUD Safe-Zone guides ensure controls NEVER overlap Pause, Speedometer, or Mini-Map
 * - Per-control Size + Global Button Size + Opacity + Spacing + Optional Snap-to-Grid
 * - Right-Handed & Left-Handed instant mirroring
 * - 3 Ergonomic Preset Layouts (Balanced, Compact, Wide Pro)
 * - 3 Persistent Custom Save Slots (Save / Load / Clear) + Reset to Default
 */
@Composable
fun ControlCustomizerOverlay(
    initialLayout: ControlLayoutConfig,
    steeringMode: SteeringMode,
    customSlots: List<CustomLayoutSlot> = CustomLayoutSlot.emptySlots(),
    activeSlotIndex: Int? = null,
    onSaveSlot: (Int, ControlLayoutConfig) -> Unit = { _, _ -> },
    onClearSlot: (Int) -> Unit = {},
    onSave: (ControlLayoutConfig, Int?) -> Unit,
    onCancel: () -> Unit
) {
    BackHandler { onCancel() }

    var draft by remember(initialLayout) { mutableStateOf(initialLayout.sanitized()) }
    var selectedSlot by remember { mutableStateOf(ControlSlotId.STEERING) }
    var activeTab by remember { mutableStateOf(EditorTab.STYLE) }
    var inspectorExpanded by remember { mutableStateOf(true) }
    var snapToGrid by remember { mutableStateOf(false) }
    var currentSlotIdx by remember(activeSlotIndex) { mutableStateOf(activeSlotIndex) }
    var statusToast by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(statusToast) {
        if (statusToast != null) {
            delay(2000L)
            statusToast = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xA4080E0B))
            .safeDrawingPadding()
            .testTag("control_customizer_overlay")
    ) {
        // 1. Live Draggable Canvas with Blueprint Grid & Protected HUD Safe-Zone Outlines
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            val density = LocalDensity.current
            val containerW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val containerH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
            val isCompactH = maxHeight < 370.dp

            // Subtle Grid & Protected Critical HUD Safe-Zone Overlay
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (snapToGrid) {
                    val cols = 20
                    val rows = 10
                    val gridColor = Color.White.copy(alpha = 0.08f)
                    for (c in 1 until cols) {
                        val x = size.width * c / cols
                        drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                    }
                    for (r in 1 until rows) {
                        val y = size.height * r / rows
                        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    }
                }

                // Draw protected HUD zones so user sees exact Pause / Speedometer / Mini-Map boundaries
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                for (zone in ControlLayoutConfig.PROTECTED_HUD_ZONES) {
                    val left = zone.minX * size.width
                    val top = zone.minY * size.height
                    val w = (zone.maxX - zone.minX) * size.width
                    val h = (zone.maxY - zone.minY) * size.height
                    drawRoundRect(
                        color = BrakeCrimson.copy(alpha = 0.11f),
                        topLeft = Offset(left, top),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                    drawRoundRect(
                        color = ExpeditionAmber.copy(alpha = 0.42f),
                        topLeft = Offset(left, top),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(12f, 12f),
                        style = Stroke(width = 1.5f, pathEffect = dashEffect)
                    )
                }
            }

            // Protected HUD Zone Labels
            ControlLayoutConfig.PROTECTED_HUD_ZONES.forEach { zone ->
                val cx = ((zone.minX + zone.maxX) * 0.5f * containerW).roundToInt()
                val cy = ((zone.minY + zone.maxY) * 0.5f * containerH).roundToInt()
                Box(
                    modifier = Modifier
                        .offset { IntOffset((cx - 56).coerceAtLeast(4), (cy - 10).coerceAtLeast(4)) }
                        .clip(RoundedCornerShape(6.dp))
                        .background(PineObsidian.copy(alpha = 0.55f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "HUD • ${zone.label}",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = ExpeditionAmber.copy(alpha = 0.85f)
                    )
                }
            }

            // Compute exact scaled preview dimensions matching MobileControlsOverlay
            val steerScale = draft.effectiveScale(ControlSlotId.STEERING)
            val accelScale = draft.effectiveScale(ControlSlotId.ACCELERATOR)
            val brakeScale = draft.effectiveScale(ControlSlotId.BRAKE)
            val revScale = draft.effectiveScale(ControlSlotId.REVERSE)
            val hbScale = draft.effectiveScale(ControlSlotId.HANDBRAKE)
            val camScale = draft.effectiveScale(ControlSlotId.CAMERA_BUTTON)
            val gearScale = draft.effectiveScale(ControlSlotId.GEAR_CONTROLS)
            val barScale = draft.effectiveScale(ControlSlotId.VEHICLE_BAR)

            val wheelDp = ((if (isCompactH) 136f else 154f) * steerScale).dp
            val steerW = when (steeringMode) {
                SteeringMode.WHEEL -> wheelDp
                SteeringMode.BUTTONS -> (156f * steerScale * draft.buttonSpacing.coerceIn(0.82f, 1.28f)).dp
                SteeringMode.JOYSTICK -> (172f * steerScale).dp
            }
            val steerH = when (steeringMode) {
                SteeringMode.WHEEL -> wheelDp
                SteeringMode.BUTTONS -> (78f * steerScale).dp
                SteeringMode.JOYSTICK -> (92f * steerScale).dp
            }

            fun dragSlot(slot: ControlSlotId, dx: Float, dy: Float) {
                val cur = draft.positionFor(slot)
                draft = draft.withPosition(
                    slot = slot,
                    rawPosition = ControlSlotPosition(cur.x + dx / containerW, cur.y + dy / containerH),
                    snapToGrid = snapToGrid
                )
                currentSlotIdx = null
            }

            DraggableControlProxy(
                slot = ControlSlotId.STEERING,
                label = steeringMode.shortLabel,
                pos = draft.steeringPos,
                containerW = containerW,
                containerH = containerH,
                width = steerW,
                height = steerH,
                isCircular = steeringMode == SteeringMode.WHEEL,
                accent = ExpeditionAmber,
                opacity = draft.controlOpacity,
                selected = selectedSlot == ControlSlotId.STEERING,
                onSelect = { selectedSlot = ControlSlotId.STEERING },
                onDragDelta = { dx, dy -> dragSlot(ControlSlotId.STEERING, dx, dy) }
            )

            DraggableControlProxy(
                slot = ControlSlotId.ACCELERATOR,
                label = "GAS",
                pos = draft.acceleratorPos,
                containerW = containerW,
                containerH = containerH,
                width = (72f * accelScale).dp,
                height = ((if (isCompactH) 104f else 118f) * accelScale).dp,
                isCircular = false,
                accent = SageLeaf,
                opacity = draft.controlOpacity,
                selected = selectedSlot == ControlSlotId.ACCELERATOR,
                onSelect = { selectedSlot = ControlSlotId.ACCELERATOR },
                onDragDelta = { dx, dy -> dragSlot(ControlSlotId.ACCELERATOR, dx, dy) }
            )

            DraggableControlProxy(
                slot = ControlSlotId.BRAKE,
                label = "BRAKE",
                pos = draft.brakePos,
                containerW = containerW,
                containerH = containerH,
                width = (66f * brakeScale).dp,
                height = ((if (isCompactH) 82f else 94f) * brakeScale).dp,
                isCircular = false,
                accent = BrakeCrimson,
                opacity = draft.controlOpacity,
                selected = selectedSlot == ControlSlotId.BRAKE,
                onSelect = { selectedSlot = ControlSlotId.BRAKE },
                onDragDelta = { dx, dy -> dragSlot(ControlSlotId.BRAKE, dx, dy) }
            )

            DraggableControlProxy(
                slot = ControlSlotId.REVERSE,
                label = "REV",
                pos = draft.reversePos,
                containerW = containerW,
                containerH = containerH,
                width = (62f * revScale).dp,
                height = (52f * revScale).dp,
                isCircular = false,
                accent = ExpeditionAmber,
                opacity = draft.controlOpacity,
                selected = selectedSlot == ControlSlotId.REVERSE,
                onSelect = { selectedSlot = ControlSlotId.REVERSE },
                onDragDelta = { dx, dy -> dragSlot(ControlSlotId.REVERSE, dx, dy) }
            )

            DraggableControlProxy(
                slot = ControlSlotId.HANDBRAKE,
                label = "P",
                pos = draft.handbrakePos,
                containerW = containerW,
                containerH = containerH,
                width = ((if (isCompactH) 52f else 58f) * hbScale).dp,
                height = ((if (isCompactH) 52f else 58f) * hbScale).dp,
                isCircular = true,
                accent = BrakeCrimson,
                opacity = draft.controlOpacity,
                selected = selectedSlot == ControlSlotId.HANDBRAKE,
                onSelect = { selectedSlot = ControlSlotId.HANDBRAKE },
                onDragDelta = { dx, dy -> dragSlot(ControlSlotId.HANDBRAKE, dx, dy) }
            )

            DraggableControlProxy(
                slot = ControlSlotId.CAMERA_BUTTON,
                label = "CAM",
                icon = Icons.Filled.Videocam,
                pos = draft.cameraPos,
                containerW = containerW,
                containerH = containerH,
                width = (76f * camScale).coerceIn(56f, 112f).dp,
                height = (48f * camScale).coerceIn(48f, 68f).dp,
                isCircular = false,
                accent = RiverTeal,
                opacity = draft.controlOpacity,
                selected = selectedSlot == ControlSlotId.CAMERA_BUTTON,
                onSelect = { selectedSlot = ControlSlotId.CAMERA_BUTTON },
                onDragDelta = { dx, dy -> dragSlot(ControlSlotId.CAMERA_BUTTON, dx, dy) }
            )

            DraggableControlProxy(
                slot = ControlSlotId.GEAR_CONTROLS,
                label = "GEAR +/-",
                pos = draft.gearPos,
                containerW = containerW,
                containerH = containerH,
                width = (52f * gearScale).coerceIn(48f, 74f).dp,
                height = (98f * gearScale).coerceIn(82f, 134f).dp,
                isCircular = false,
                accent = RiverTeal,
                opacity = draft.controlOpacity,
                selected = selectedSlot == ControlSlotId.GEAR_CONTROLS,
                onSelect = { selectedSlot = ControlSlotId.GEAR_CONTROLS },
                onDragDelta = { dx, dy -> dragSlot(ControlSlotId.GEAR_CONTROLS, dx, dy) }
            )

            val barItemGap = (4f * draft.buttonSpacing).coerceIn(2f, 7f).dp
            val barBtnW = (44f * barScale).coerceIn(36f, 52f).dp
            val barBtnH = (42f * barScale).coerceIn(36f, 50f).dp
            val barPreviewW = barBtnW * 8 + barItemGap * 7 + 12.dp

            DraggableControlProxy(
                slot = ControlSlotId.VEHICLE_BAR,
                label = "AWD • LOCK • 4L • HORN • LIGHT • HAZ • WINCH • ENG",
                pos = draft.vehicleBarPos,
                containerW = containerW,
                containerH = containerH,
                width = barPreviewW,
                height = barBtnH + 6.dp,
                isCircular = false,
                accent = SageLeaf,
                opacity = draft.controlOpacity,
                selected = selectedSlot == ControlSlotId.VEHICLE_BAR,
                onSelect = { selectedSlot = ControlSlotId.VEHICLE_BAR },
                onDragDelta = { dx, dy -> dragSlot(ControlSlotId.VEHICLE_BAR, dx, dy) }
            )
        }

        // 2. Top-Center Floating Control Layout Studio Toolbar (collapsible inspector)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp, start = 12.dp, end = 12.dp)
                .fillMaxWidth(0.90f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Primary Action Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(HudGlassPanel)
                    .border(1.dp, HudBorderLight, RoundedCornerShape(14.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(Icons.Filled.OpenWith, contentDescription = null, tint = ExpeditionAmber, modifier = Modifier.size(16.dp))
                    val selPos = draft.positionFor(selectedSlot)
                    Text(
                        text = "${selectedSlot.shortLabel} (${(selPos.x * 100).roundToInt()}%, ${(selPos.y * 100).roundToInt()}%)",
                        fontFamily = TelemetryFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = CreamParchment
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(RiverTeal.copy(alpha = 0.22f))
                            .border(1.dp, RiverTeal.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = draft.handedness.shortLabel,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = RiverTeal
                        )
                    }
                    if (currentSlotIdx != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(AlpineGold.copy(alpha = 0.22f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "SLOT ${currentSlotIdx!! + 1}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = AlpineGold
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    CustomizerActionPill(
                        label = if (inspectorExpanded) "HIDE" else "TOOLS",
                        icon = Icons.Filled.Tune,
                        bg = if (inspectorExpanded) ExpeditionAmber.copy(alpha = 0.22f) else ForestSlate,
                        fg = if (inspectorExpanded) ExpeditionAmber else CreamParchment,
                        testTag = "customizer_toggle_tools",
                        onClick = { inspectorExpanded = !inspectorExpanded }
                    )
                    CustomizerActionPill(
                        label = "RESET",
                        icon = Icons.Filled.RestartAlt,
                        bg = ForestSlate,
                        fg = MistSecondary,
                        testTag = "customizer_reset_default",
                        onClick = {
                            draft = ControlLayoutConfig.forPreset(
                                ControlLayoutPreset.BALANCED,
                                ControlHandedness.RIGHT_HANDED
                            )
                            currentSlotIdx = null
                            statusToast = "Reset to Default Balanced (RH)"
                        }
                    )
                    CustomizerActionPill(
                        label = "CANCEL",
                        icon = Icons.Filled.Close,
                        bg = ForestSlate,
                        fg = CreamParchment,
                        testTag = "customizer_cancel",
                        onClick = onCancel
                    )
                    CustomizerActionPill(
                        label = "SAVE",
                        icon = Icons.Filled.Check,
                        bg = ExpeditionAmber,
                        fg = PineObsidian,
                        testTag = "customizer_save",
                        onClick = { onSave(draft.sanitized(), currentSlotIdx) }
                    )
                }
            }

            // Collapsible 3-Tab Inspector Card
            AnimatedVisibility(
                visible = inspectorExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(HudGlassPanel.copy(alpha = 0.94f))
                        .border(1.dp, HudBorderLight, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Inspector Tabs + Toast
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            EditorTab.entries.forEach { tab ->
                                val active = activeTab == tab
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (active) ExpeditionAmber else ForestSlate)
                                        .clickable { activeTab = tab }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                        .testTag("customizer_tab_${tab.name.lowercase()}")
                                ) {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (active) PineObsidian else CreamParchment
                                    )
                                }
                            }
                        }

                        if (statusToast != null) {
                            Text(
                                text = statusToast!!,
                                style = MaterialTheme.typography.labelSmall,
                                color = SageLeaf,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (snapToGrid) RiverTeal.copy(alpha = 0.25f) else ForestSlate)
                                    .border(1.dp, if (snapToGrid) RiverTeal else HudBorderLight.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                    .clickable { snapToGrid = !snapToGrid }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("customizer_snap_grid"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Filled.GridOn, contentDescription = "Toggle grid snap", tint = if (snapToGrid) RiverTeal else MistSecondary, modifier = Modifier.size(13.dp))
                                Text(
                                    text = if (snapToGrid) "SNAP ON" else "SNAP OFF",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (snapToGrid) RiverTeal else MistSecondary
                                )
                            }
                        }
                    }

                    when (activeTab) {
                        EditorTab.STYLE -> {
                            val selectedSize = draft.sizeFor(selectedSlot)
                            val sizeRange = if (selectedSlot == ControlSlotId.VEHICLE_BAR) {
                                0.80f..1.20f
                            } else {
                                ControlLayoutConfig.MIN_SCALE..ControlLayoutConfig.MAX_SCALE
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Selected Button Size with -/+ fine steppers
                                Column(modifier = Modifier.weight(1.15f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${selectedSlot.shortLabel} SIZE ${(selectedSize * 100).roundToInt()}%",
                                            fontSize = 10.sp,
                                            color = ExpeditionAmber,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            TinyStepButton(
                                                icon = Icons.Filled.Remove,
                                                desc = "Decrease selected button size",
                                                tag = "customizer_size_minus",
                                                onClick = {
                                                    draft = draft.withSize(selectedSlot, selectedSize - 0.05f)
                                                    currentSlotIdx = null
                                                }
                                            )
                                            TinyStepButton(
                                                icon = Icons.Filled.Add,
                                                desc = "Increase selected button size",
                                                tag = "customizer_size_plus",
                                                onClick = {
                                                    draft = draft.withSize(selectedSlot, selectedSize + 0.05f)
                                                    currentSlotIdx = null
                                                }
                                            )
                                        }
                                    }
                                    Slider(
                                        value = selectedSize.coerceIn(sizeRange.start, sizeRange.endInclusive),
                                        onValueChange = {
                                            draft = draft.withSize(selectedSlot, it)
                                            currentSlotIdx = null
                                        },
                                        valueRange = sizeRange,
                                        modifier = Modifier.height(24.dp),
                                        colors = SliderDefaults.colors(
                                            thumbColor = ExpeditionAmber,
                                            activeTrackColor = ExpeditionAmber,
                                            inactiveTrackColor = ForestSlate
                                        )
                                    )
                                }

                                CompactCustomizerSlider(
                                    label = "ALL SIZE ${(draft.globalButtonSize * 100).roundToInt()}%",
                                    value = draft.globalButtonSize,
                                    range = ControlLayoutConfig.MIN_GLOBAL_SCALE..ControlLayoutConfig.MAX_GLOBAL_SCALE,
                                    modifier = Modifier.weight(1f),
                                    onValueChange = {
                                        draft = draft.copy(
                                            preset = ControlLayoutPreset.CUSTOM,
                                            globalButtonSize = it
                                        ).sanitized()
                                        currentSlotIdx = null
                                    }
                                )

                                CompactCustomizerSlider(
                                    label = "OPACITY ${(draft.controlOpacity * 100).roundToInt()}%",
                                    value = draft.controlOpacity,
                                    range = ControlLayoutConfig.MIN_OPACITY..ControlLayoutConfig.MAX_OPACITY,
                                    modifier = Modifier.weight(1f),
                                    onValueChange = {
                                        draft = draft.copy(preset = ControlLayoutPreset.CUSTOM, controlOpacity = it)
                                        currentSlotIdx = null
                                    }
                                )

                                CompactCustomizerSlider(
                                    label = "SPACING ${(draft.buttonSpacing * 100).roundToInt()}%",
                                    value = draft.buttonSpacing,
                                    range = ControlLayoutConfig.MIN_SPACING..ControlLayoutConfig.MAX_SPACING,
                                    modifier = Modifier.weight(1f),
                                    onValueChange = {
                                        draft = draft.withSpacing(it)
                                        currentSlotIdx = null
                                    }
                                )
                            }
                        }

                        EditorTab.PRESETS -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Handedness Selector (Right-Handed / Left-Handed)
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.SwapHoriz, contentDescription = null, tint = RiverTeal, modifier = Modifier.size(16.dp))
                                    ControlHandedness.entries.forEach { hand ->
                                        val active = draft.handedness == hand
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (active) RiverTeal.copy(alpha = 0.28f) else ForestSlate)
                                                .border(1.dp, if (active) RiverTeal else HudBorderLight.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                                .clickable {
                                                    draft = draft.withHandedness(hand)
                                                    currentSlotIdx = null
                                                    statusToast = "Switched to ${hand.label}"
                                                }
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                                .testTag("customizer_hand_${hand.name.lowercase()}")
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

                                Spacer(Modifier.width(4.dp))

                                // 3 Built-In Presets
                                Row(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(
                                        ControlLayoutPreset.BALANCED,
                                        ControlLayoutPreset.COMPACT_THUMB,
                                        ControlLayoutPreset.WIDE_TABLET
                                    ).forEach { preset ->
                                        val active = draft.preset == preset
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(if (active) ExpeditionAmber.copy(alpha = 0.24f) else ForestSlate)
                                                .border(1.dp, if (active) ExpeditionAmber else HudBorderLight.copy(alpha = 0.4f), RoundedCornerShape(9.dp))
                                                .clickable {
                                                    draft = ControlLayoutConfig.forPreset(preset, draft.handedness)
                                                    currentSlotIdx = null
                                                    statusToast = "Applied ${preset.label} (${draft.handedness.shortLabel})"
                                                }
                                                .padding(horizontal = 8.dp, vertical = 5.dp)
                                                .testTag("customizer_preset_${preset.name.lowercase()}"),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                text = preset.label.uppercase(),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (active) ExpeditionAmber else CreamParchment
                                            )
                                            Text(
                                                text = preset.description,
                                                fontSize = 8.sp,
                                                color = MistSecondary,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        EditorTab.SLOTS -> {
                            val normalizedSlots = remember(customSlots) {
                                CustomLayoutSlot.emptySlots().map { empty ->
                                    customSlots.find { it.slotIndex == empty.slotIndex } ?: empty
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                normalizedSlots.forEach { slot ->
                                    val isCurrent = currentSlotIdx == slot.slotIndex
                                    val savedLayout = slot.layout
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (isCurrent) AlpineGold.copy(alpha = 0.16f) else ForestSlate)
                                            .border(
                                                1.dp,
                                                if (isCurrent) AlpineGold else HudBorderLight.copy(alpha = 0.45f),
                                                RoundedCornerShape(10.dp)
                                            )
                                            .padding(horizontal = 8.dp, vertical = 6.dp)
                                            .testTag("customizer_save_slot_${slot.slotIndex + 1}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (slot.isOccupied) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                                contentDescription = null,
                                                tint = if (slot.isOccupied) AlpineGold else MistSecondary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Column {
                                                Text(
                                                    text = slot.name.uppercase(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = CreamParchment
                                                )
                                                Text(
                                                    text = if (savedLayout != null) {
                                                        "${savedLayout.handedness.shortLabel} • ${(savedLayout.globalButtonSize * 100).roundToInt()}%"
                                                    } else {
                                                        "Empty"
                                                    },
                                                    fontSize = 9.sp,
                                                    color = if (savedLayout != null) SageLeaf else MistSecondary
                                                )
                                            }
                                        }

                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if (savedLayout != null) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(SageLeaf.copy(alpha = 0.25f))
                                                        .border(1.dp, SageLeaf, RoundedCornerShape(6.dp))
                                                        .clickable {
                                                            draft = savedLayout.sanitized()
                                                            currentSlotIdx = slot.slotIndex
                                                            statusToast = "Loaded ${slot.name}"
                                                        }
                                                        .padding(horizontal = 7.dp, vertical = 4.dp)
                                                        .testTag("customizer_load_slot_${slot.slotIndex + 1}")
                                                ) {
                                                    Text("LOAD", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = SageLeaf)
                                                }
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(ExpeditionAmber.copy(alpha = 0.24f))
                                                    .border(1.dp, ExpeditionAmber, RoundedCornerShape(6.dp))
                                                    .clickable {
                                                        val clean = draft.sanitized()
                                                        onSaveSlot(slot.slotIndex, clean)
                                                        currentSlotIdx = slot.slotIndex
                                                        statusToast = "Saved to ${slot.name}"
                                                    }
                                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                                                    .testTag("customizer_save_to_slot_${slot.slotIndex + 1}")
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Icon(Icons.Filled.Save, contentDescription = "Save to ${slot.name}", tint = ExpeditionAmber, modifier = Modifier.size(11.dp))
                                                    Text("SAVE", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = ExpeditionAmber)
                                                }
                                            }
                                            if (savedLayout != null) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(BrakeCrimson.copy(alpha = 0.22f))
                                                        .clickable {
                                                            onClearSlot(slot.slotIndex)
                                                            if (currentSlotIdx == slot.slotIndex) currentSlotIdx = null
                                                            statusToast = "Cleared ${slot.name}"
                                                        }
                                                        .padding(4.dp)
                                                        .testTag("customizer_clear_slot_${slot.slotIndex + 1}")
                                                ) {
                                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Clear ${slot.name}", tint = BrakeCrimson, modifier = Modifier.size(12.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DraggableControlProxy(
    slot: ControlSlotId,
    label: String,
    icon: ImageVector? = null,
    pos: ControlSlotPosition,
    containerW: Float,
    containerH: Float,
    width: Dp,
    height: Dp,
    isCircular: Boolean,
    accent: Color,
    opacity: Float,
    selected: Boolean,
    onSelect: () -> Unit,
    onDragDelta: (Float, Float) -> Unit
) {
    val density = LocalDensity.current
    val wPx = with(density) { width.toPx() }
    val hPx = with(density) { height.toPx() }
    val maxX = (containerW - wPx).coerceAtLeast(0f)
    val maxY = (containerH - hPx).coerceAtLeast(0f)
    val xPx = (pos.x * containerW - wPx * 0.5f).coerceIn(0f, maxX).roundToInt()
    val yPx = (pos.y * containerH - hPx * 0.5f).coerceIn(0f, maxY).roundToInt()
    val shape = if (isCircular) CircleShape else RoundedCornerShape(16.dp)

    Box(
        modifier = Modifier
            .offset { IntOffset(xPx, yPx) }
            .width(width)
            .height(height)
            .alpha(opacity.coerceIn(0.42f, 1.0f))
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.36f) else HudGlassDark.copy(alpha = 0.80f))
            .border(
                width = if (selected) 2.4.dp else 1.4.dp,
                color = if (selected) ExpeditionAmber else accent.copy(alpha = 0.85f),
                shape = shape
            )
            .clickable { onSelect() }
            .pointerInput(slot) {
                detectDragGestures(
                    onDragStart = { onSelect() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        onDragDelta(dragAmount.x, dragAmount.y)
                    }
                )
            }
            .testTag("customizer_slot_${slot.name.lowercase()}"),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            if (icon != null) {
                Icon(imageVector = icon, contentDescription = label, tint = CreamParchment, modifier = Modifier.size(15.dp))
            }
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = CreamParchment,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TinyStepButton(
    icon: ImageVector,
    desc: String,
    tag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(ForestSlate)
            .border(1.dp, HudBorderLight.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icon, contentDescription = desc, tint = CreamParchment, modifier = Modifier.size(13.dp))
    }
}

@Composable
private fun CompactCustomizerSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = modifier) {
        Text(text = label, fontSize = 10.sp, color = MistSecondary, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.height(24.dp),
            colors = SliderDefaults.colors(
                thumbColor = ExpeditionAmber,
                activeTrackColor = ExpeditionAmber,
                inactiveTrackColor = ForestSlate
            )
        )
    }
}

@Composable
private fun CustomizerActionPill(
    label: String,
    icon: ImageVector,
    bg: Color,
    fg: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .border(1.dp, HudBorderLight.copy(alpha = 0.5f), RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = fg, modifier = Modifier.size(14.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = fg, fontWeight = FontWeight.Bold)
    }
}

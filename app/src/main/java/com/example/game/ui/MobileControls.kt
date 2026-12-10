package com.example.game.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Anchor
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.game.model.CameraMode
import com.example.game.model.ControlLayoutConfig
import com.example.game.model.ControlSlotId
import com.example.game.model.ControlSlotPosition
import com.example.game.model.GameSettings
import com.example.game.model.SteeringMode
import com.example.game.model.TransmissionMode
import com.example.game.model.VehicleTelemetry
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * Ergonomic Landscape Mobile Driving Controls Overhaul:
 * - Isolated background camera orbit layer ignoring pointers claimed by controls
 * - 3 Selectable Steering Modes: Virtual Steering Wheel, Left/Right Buttons, Steering Joystick
 * - Dedicated Accelerator (green/sage), Brake (crimson), Guarded Reverse, Handbrake, and Gear +/-
 * - Compact 100%-functional Advanced Vehicle Control Bar (AWD, Diff Lock, 4L, Horn, Lights, Hazards, Winch, Engine)
 * - Customizable positions, sizes, opacity & spacing via [ControlLayoutConfig]
 * - Guaranteed multi-touch release via try/finally + DisposableEffect (zero stuck inputs)
 */
@Composable
fun MobileControlsOverlay(
    settings: GameSettings,
    cameraMode: CameraMode = CameraMode.CHASE,
    telemetryFlow: StateFlow<VehicleTelemetry>,
    onSteerChange: (Float) -> Unit,
    onThrottleChange: (Float) -> Unit,
    onBrakeChange: (Float) -> Unit,
    onReverseChange: (Float) -> Unit,
    onHandbrakeChange: (Boolean) -> Unit,
    onHornChange: (Boolean) -> Unit,
    onCycleCamera: () -> Unit = {},
    onGearUp: () -> Unit,
    onGearDown: () -> Unit,
    onToggleAwd: () -> Unit,
    onToggleDiffLock: () -> Unit,
    onToggleLowRange: () -> Unit,
    onToggleLights: () -> Unit,
    onToggleHazards: () -> Unit,
    onToggleWinch: () -> Unit,
    onToggleEngine: () -> Unit,
    onCameraOrbitDrag: (Float, Float) -> Unit
) {
    val latestOrbitDrag by rememberUpdatedState(onCameraOrbitDrag)
    val layout = remember(settings.controlLayout) { settings.controlLayout.sanitized() }
    val opacity = layout.controlOpacity
    val vibrationEnabled = settings.vibrationEnabled

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Multi-touch-safe Camera Orbit Layer: only processes unconsumed pointers
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag("camera_orbit_surface")
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        var prevPos = down.position
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            if (!change.isConsumed) {
                                val delta = change.position - prevPos
                                prevPos = change.position
                                if (delta != Offset.Zero) {
                                    change.consume()
                                    latestOrbitDrag(delta.x, delta.y)
                                }
                            }
                        }
                    }
                }
        )

        // 2. Positioned Ergonomic Touch Controls inside safe drawing bounds
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            val density = LocalDensity.current
            val containerW = with(density) { maxWidth.toPx() }
            val containerH = with(density) { maxHeight.toPx() }
            val isCompactH = maxHeight < 370.dp

            // Scaled control dimensions respecting per-control size, global button size & screen height
            val steerScale = layout.effectiveScale(ControlSlotId.STEERING)
            val accelScale = layout.effectiveScale(ControlSlotId.ACCELERATOR)
            val brakeScale = layout.effectiveScale(ControlSlotId.BRAKE)
            val revScale = layout.effectiveScale(ControlSlotId.REVERSE)
            val hbScale = layout.effectiveScale(ControlSlotId.HANDBRAKE)
            val camScale = layout.effectiveScale(ControlSlotId.CAMERA_BUTTON)
            val gearScale = layout.effectiveScale(ControlSlotId.GEAR_CONTROLS)
            val barScale = layout.effectiveScale(ControlSlotId.VEHICLE_BAR)

            val wheelOuterDp = ((if (isCompactH) 136f else 154f) * steerScale).dp
            val wheelInnerDp = ((if (isCompactH) 122f else 138f) * steerScale).dp
            val gasWidthDp = (72f * accelScale).dp
            val gasHeightDp = ((if (isCompactH) 104f else 118f) * accelScale).dp
            val brakeWidthDp = (66f * brakeScale).dp
            val brakeHeightDp = ((if (isCompactH) 82f else 94f) * brakeScale).dp
            val revWidthDp = (62f * revScale).dp
            val revHeightDp = (52f * revScale).dp
            val hBrakeDp = ((if (isCompactH) 52f else 58f) * hbScale).dp
            val camWidthDp = (76f * camScale).coerceIn(56f, 112f).dp
            val camHeightDp = (48f * camScale).coerceIn(48f, 68f).dp
            val gearWidthDp = (52f * gearScale).coerceIn(48f, 74f).dp
            val gearHeightDp = (98f * gearScale).coerceIn(82f, 134f).dp

            // STEERING ZONE: Selectable Steering Mode (Wheel / Buttons / Joystick)
            val steerBoxW = when (settings.steeringMode) {
                SteeringMode.WHEEL -> wheelOuterDp
                SteeringMode.BUTTONS -> (156f * steerScale * layout.buttonSpacing.coerceIn(0.82f, 1.28f)).dp
                SteeringMode.JOYSTICK -> (172f * steerScale).dp
            }
            val steerBoxH = when (settings.steeringMode) {
                SteeringMode.WHEEL -> wheelOuterDp
                SteeringMode.BUTTONS -> (78f * steerScale).dp
                SteeringMode.JOYSTICK -> (92f * steerScale).dp
            }
            PositionedSlot(
                pos = layout.steeringPos,
                containerW = containerW,
                containerH = containerH,
                slotW = steerBoxW,
                slotH = steerBoxH,
                opacity = opacity
            ) {
                when (settings.steeringMode) {
                    SteeringMode.WHEEL -> SteeringWheelControl(
                        outerSize = wheelOuterDp,
                        innerSize = wheelInnerDp,
                        sensitivity = settings.steeringSensitivity,
                        vibrationEnabled = vibrationEnabled,
                        onSteerChange = onSteerChange
                    )
                    SteeringMode.BUTTONS -> SteeringButtonsControl(
                        width = steerBoxW,
                        height = steerBoxH,
                        spacing = (10f * layout.buttonSpacing).dp,
                        sensitivity = settings.steeringSensitivity,
                        vibrationEnabled = vibrationEnabled,
                        onSteerChange = onSteerChange
                    )
                    SteeringMode.JOYSTICK -> SteeringJoystickControl(
                        width = steerBoxW,
                        height = steerBoxH,
                        sensitivity = settings.steeringSensitivity,
                        vibrationEnabled = vibrationEnabled,
                        onSteerChange = onSteerChange
                    )
                }
            }

            // RIGHT ZONE: Accelerator Pedal (Green/Sage Accent)
            PositionedSlot(
                pos = layout.acceleratorPos,
                containerW = containerW,
                containerH = containerH,
                slotW = gasWidthDp + 8.dp,
                slotH = gasHeightDp + 8.dp,
                opacity = opacity
            ) {
                PedalHoldButton(
                    label = stringResource(R.string.hud_gas),
                    width = gasWidthDp,
                    height = gasHeightDp,
                    isCircular = false,
                    accentColor = SageLeaf,
                    vibrationEnabled = vibrationEnabled,
                    testTag = "control_accelerator",
                    onHoldChange = { held -> onThrottleChange(if (held) 1f else 0f) }
                )
            }

            // RIGHT ZONE: Dedicated Service Brake Pedal (Crimson Accent)
            PositionedSlot(
                pos = layout.brakePos,
                containerW = containerW,
                containerH = containerH,
                slotW = brakeWidthDp + 8.dp,
                slotH = brakeHeightDp + 8.dp,
                opacity = opacity
            ) {
                PedalHoldButton(
                    label = stringResource(R.string.hud_brake),
                    width = brakeWidthDp,
                    height = brakeHeightDp,
                    isCircular = false,
                    accentColor = BrakeCrimson,
                    vibrationEnabled = vibrationEnabled,
                    testTag = "control_brake",
                    onHoldChange = { held -> onBrakeChange(if (held) 1f else 0f) }
                )
            }

            // RIGHT ZONE: Dedicated Guarded Reverse Control (Separated from Brake to prevent accidents)
            PositionedSlot(
                pos = layout.reversePos,
                containerW = containerW,
                containerH = containerH,
                slotW = revWidthDp + 8.dp,
                slotH = revHeightDp + 8.dp,
                opacity = opacity
            ) {
                PedalHoldButton(
                    label = stringResource(R.string.hud_rev),
                    width = revWidthDp,
                    height = revHeightDp,
                    isCircular = false,
                    compactStripes = true,
                    accentColor = ExpeditionAmber,
                    vibrationEnabled = vibrationEnabled,
                    testTag = "control_reverse",
                    onHoldChange = { held -> onReverseChange(if (held) 1f else 0f) }
                )
            }

            // RIGHT ZONE: Dedicated Handbrake Button
            PositionedSlot(
                pos = layout.handbrakePos,
                containerW = containerW,
                containerH = containerH,
                slotW = hBrakeDp + 8.dp,
                slotH = hBrakeDp + 8.dp,
                opacity = opacity
            ) {
                PedalHoldButton(
                    label = "P",
                    width = hBrakeDp,
                    height = hBrakeDp,
                    isCircular = true,
                    accentColor = BrakeCrimson,
                    vibrationEnabled = vibrationEnabled,
                    testTag = "control_handbrake",
                    onHoldChange = onHandbrakeChange
                )
            }

            // CUSTOMIZABLE CAMERA SWITCH BUTTON (multi-touch-safe, draggable & resizable)
            PositionedSlot(
                pos = layout.cameraPos,
                containerW = containerW,
                containerH = containerH,
                slotW = camWidthDp + 6.dp,
                slotH = camHeightDp + 6.dp,
                opacity = opacity
            ) {
                CameraControlButton(
                    cameraMode = cameraMode,
                    width = camWidthDp,
                    height = camHeightDp,
                    vibrationEnabled = vibrationEnabled,
                    onCycleCamera = onCycleCamera
                )
            }

            // MANUAL / QUICK GEAR SELECTOR (+/-)
            PositionedSlot(
                pos = layout.gearPos,
                containerW = containerW,
                containerH = containerH,
                slotW = gearWidthDp,
                slotH = gearHeightDp,
                opacity = opacity
            ) {
                GearSelectorLeaf(
                    telemetryFlow = telemetryFlow,
                    width = gearWidthDp,
                    isManualMode = settings.transmissionMode == TransmissionMode.MANUAL,
                    vibrationEnabled = vibrationEnabled,
                    onGearUp = onGearUp,
                    onGearDown = onGearDown
                )
            }

            // COMPACT FUNCTIONAL VEHICLE SYSTEMS BAR (AWD, Diff Lock, 4L, Horn, Lights, Hazards, Winch, Engine)
            val barItemGap = (4f * layout.buttonSpacing).coerceIn(2f, 7f).dp
            val barBtnW = (44f * barScale).coerceIn(36f, 52f).dp
            val barBtnH = (42f * barScale).coerceIn(36f, 50f).dp
            val estimatedBarW = barBtnW * 8 + barItemGap * 7 + 12.dp
            PositionedSlot(
                pos = layout.vehicleBarPos,
                containerW = containerW,
                containerH = containerH,
                slotW = estimatedBarW,
                slotH = barBtnH + 8.dp,
                opacity = opacity
            ) {
                VehicleSystemsBarLeaf(
                    telemetryFlow = telemetryFlow,
                    buttonWidth = barBtnW,
                    buttonHeight = barBtnH,
                    itemSpacing = barItemGap,
                    vibrationEnabled = vibrationEnabled,
                    onToggleAwd = onToggleAwd,
                    onToggleDiffLock = onToggleDiffLock,
                    onToggleLowRange = onToggleLowRange,
                    onHornChange = onHornChange,
                    onToggleLights = onToggleLights,
                    onToggleHazards = onToggleHazards,
                    onToggleWinch = onToggleWinch,
                    onToggleEngine = onToggleEngine
                )
            }
        }
    }
}

@Composable
private fun PositionedSlot(
    pos: ControlSlotPosition,
    containerW: Float,
    containerH: Float,
    slotW: Dp,
    slotH: Dp,
    opacity: Float,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val wPx = with(density) { slotW.toPx() }
    val hPx = with(density) { slotH.toPx() }
    val maxX = (containerW - wPx).coerceAtLeast(0f)
    val maxY = (containerH - hPx).coerceAtLeast(0f)
    val xPx = (pos.x * containerW - wPx * 0.5f).coerceIn(0f, maxX).roundToInt()
    val yPx = (pos.y * containerH - hPx * 0.5f).coerceIn(0f, maxY).roundToInt()

    Box(
        modifier = Modifier
            .offset { IntOffset(xPx, yPx) }
            .alpha(opacity.coerceIn(0.40f, 1.0f)),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

/**
 * Applies a 6% center deadzone + progressive non-linear curve (|x|^1.3) scaled by [sensitivity]
 * for precise micro-adjustments on narrow forest trails while reaching full lock crisply.
 */
internal fun applySteeringCurve(raw: Float, sensitivity: Float = 1.0f): Float {
    val clamped = (raw * sensitivity.coerceIn(0.5f, 1.8f)).coerceIn(-1f, 1f)
    val mag = abs(clamped)
    val deadzone = 0.06f
    if (mag <= deadzone) return 0f
    val normalized = ((mag - deadzone) / (1f - deadzone)).coerceIn(0f, 1f)
    return sign(clamped) * normalized.pow(1.30f)
}

@Composable
private fun SteeringWheelControl(
    outerSize: Dp,
    innerSize: Dp,
    sensitivity: Float,
    vibrationEnabled: Boolean,
    onSteerChange: (Float) -> Unit
) {
    var steerValue by remember { mutableFloatStateOf(0f) }
    var isTouched by remember { mutableStateOf(false) }
    val latestOnSteer by rememberUpdatedState(onSteerChange)
    val latestSens by rememberUpdatedState(sensitivity)
    val latestVibe by rememberUpdatedState(vibrationEnabled)
    val haptics = LocalHapticFeedback.current

    // Smooth animated return-to-center visual rotation when released
    val visualSteer by animateFloatAsState(
        targetValue = steerValue,
        animationSpec = tween(durationMillis = if (isTouched) 35 else 180),
        label = "wheel_return"
    )

    DisposableEffect(Unit) {
        onDispose { latestOnSteer(0f) }
    }

    Box(
        modifier = Modifier
            .size(outerSize)
            .testTag("control_steering_wheel")
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    isTouched = true
                    if (latestVibe) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val horizSpan = size.width * 0.40f
                    fun updateFromPos(pos: Offset) {
                        val dx = pos.x - center.x
                        val dy = pos.y - center.y
                        val normX = (dx / horizSpan).coerceIn(-1f, 1f)
                        // Weight angular contribution smoothly toward the upper rim so crossing 6 o'clock never jumps +/-1
                        val upperWeight = ((-dy) / (size.height * 0.32f)).coerceIn(0f, 1f) * 0.34f
                        val ang = (atan2(dx, -dy) / (PI.toFloat() * 0.65f)).coerceIn(-1f, 1f)
                        val blended = (normX * (1f - upperWeight) + ang * upperWeight).coerceIn(-1f, 1f)
                        val curved = applySteeringCurve(blended, latestSens)
                        steerValue = curved
                        latestOnSteer(curved)
                    }
                    try {
                        updateFromPos(down.position)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            change.consume()
                            updateFromPos(change.position)
                        }
                    } finally {
                        isTouched = false
                        steerValue = 0f
                        latestOnSteer(0f)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(innerSize)
                .clip(CircleShape)
                .background(HudGlassDark.copy(alpha = if (isTouched) 0.78f else 0.50f))
                .border(
                    width = if (isTouched) 1.8.dp else 1.dp,
                    color = if (isTouched) ExpeditionAmber.copy(alpha = 0.85f) else HudBorderLight,
                    shape = CircleShape
                )
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(11.dp)) {
                val radius = size.minDimension / 2f
                val center = Offset(size.width / 2f, size.height / 2f)
                rotate(degrees = visualSteer * 125f, pivot = center) {
                    drawCircle(
                        color = if (isTouched) CreamParchment else CreamParchment.copy(alpha = 0.80f),
                        radius = radius - 6.dp.toPx(),
                        center = center,
                        style = Stroke(width = 10.dp.toPx())
                    )
                    drawLine(
                        color = ExpeditionAmber,
                        start = Offset(center.x, center.y - radius + 1.dp.toPx()),
                        end = Offset(center.x, center.y - radius + 12.dp.toPx()),
                        strokeWidth = 6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = MistSecondary.copy(alpha = 0.85f),
                        start = Offset(center.x - radius + 11.dp.toPx(), center.y),
                        end = Offset(center.x + radius - 11.dp.toPx(), center.y),
                        strokeWidth = 6.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = MistSecondary.copy(alpha = 0.85f),
                        start = center,
                        end = Offset(center.x, center.y + radius - 11.dp.toPx()),
                        strokeWidth = 6.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawCircle(color = Color(0xFF162019), radius = 14.dp.toPx(), center = center)
                    drawCircle(color = ExpeditionAmber, radius = 5.5.dp.toPx(), center = center)
                }
            }
        }
    }
}

/**
 * Steering Mode B: Left / Right holdable buttons with smooth progressive steering ramp
 * and automatic smooth return-to-center so trail steering stays fluid.
 */
@Composable
private fun SteeringButtonsControl(
    width: Dp,
    height: Dp,
    spacing: Dp,
    sensitivity: Float,
    vibrationEnabled: Boolean,
    onSteerChange: (Float) -> Unit
) {
    var leftHeld by remember { mutableStateOf(false) }
    var rightHeld by remember { mutableStateOf(false) }
    var currentSteer by remember { mutableFloatStateOf(0f) }
    val latestOnSteer by rememberUpdatedState(onSteerChange)
    val latestSens by rememberUpdatedState(sensitivity)

    LaunchedEffect(leftHeld, rightHeld) {
        val target = (if (rightHeld) 1f else 0f) - (if (leftHeld) 1f else 0f)
        while (abs(currentSteer - target) > 0.008f) {
            val rate = if (target != 0f) 0.22f * latestSens.coerceIn(0.6f, 1.8f) else 0.34f
            currentSteer = if (currentSteer < target) {
                (currentSteer + rate).coerceAtMost(target)
            } else {
                (currentSteer - rate).coerceAtLeast(target)
            }
            latestOnSteer(currentSteer)
            delay(16L)
        }
        currentSteer = target
        latestOnSteer(target)
    }

    DisposableEffect(Unit) {
        onDispose { latestOnSteer(0f) }
    }

    val btnW = ((width - spacing) / 2f).coerceAtLeast(56.dp)
    Row(
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.testTag("control_steering_buttons")
    ) {
        DirectionalSteerButton(
            icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            contentDesc = "Steer Left",
            width = btnW,
            height = height.coerceAtLeast(56.dp),
            vibrationEnabled = vibrationEnabled,
            testTag = "control_steer_left",
            onHoldChange = { leftHeld = it }
        )
        DirectionalSteerButton(
            icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDesc = "Steer Right",
            width = btnW,
            height = height.coerceAtLeast(56.dp),
            vibrationEnabled = vibrationEnabled,
            testTag = "control_steer_right",
            onHoldChange = { rightHeld = it }
        )
    }
}

@Composable
private fun DirectionalSteerButton(
    icon: ImageVector,
    contentDesc: String,
    width: Dp,
    height: Dp,
    vibrationEnabled: Boolean,
    testTag: String,
    onHoldChange: (Boolean) -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val latestOnHold by rememberUpdatedState(onHoldChange)
    val latestVibe by rememberUpdatedState(vibrationEnabled)
    val haptics = LocalHapticFeedback.current
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, tween(60), label = "steer_btn_scale")

    DisposableEffect(Unit) {
        onDispose { latestOnHold(false) }
    }

    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(18.dp))
            .background(if (pressed) ExpeditionAmber.copy(alpha = 0.45f) else HudGlassDark.copy(alpha = 0.72f))
            .border(
                width = if (pressed) 2.dp else 1.2.dp,
                color = if (pressed) ExpeditionAmber else HudBorderLight,
                shape = RoundedCornerShape(18.dp)
            )
            .testTag(testTag)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    if (latestVibe) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    latestOnHold(true)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            change.consume()
                        }
                    } finally {
                        pressed = false
                        latestOnHold(false)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDesc,
            tint = if (pressed) CreamParchment else CreamParchment.copy(alpha = 0.88f),
            modifier = Modifier.size(34.dp)
        )
    }
}

@Composable
private fun SteeringJoystickControl(
    width: Dp,
    height: Dp,
    sensitivity: Float,
    vibrationEnabled: Boolean,
    onSteerChange: (Float) -> Unit
) {
    var steerValue by remember { mutableFloatStateOf(0f) }
    var isTouched by remember { mutableStateOf(false) }
    val latestOnSteer by rememberUpdatedState(onSteerChange)
    val latestSens by rememberUpdatedState(sensitivity)
    val latestVibe by rememberUpdatedState(vibrationEnabled)
    val haptics = LocalHapticFeedback.current

    val visualSteer by animateFloatAsState(
        targetValue = steerValue,
        animationSpec = tween(durationMillis = if (isTouched) 30 else 150),
        label = "joy_return"
    )

    DisposableEffect(Unit) {
        onDispose { latestOnSteer(0f) }
    }

    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .testTag("control_steering_joystick")
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    isTouched = true
                    if (latestVibe) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val halfW = size.width / 2f
                    val travel = halfW * 0.68f
                    fun updateX(px: Float) {
                        val raw = ((px - halfW) / travel).coerceIn(-1f, 1f)
                        val curved = applySteeringCurve(raw, latestSens)
                        steerValue = curved
                        latestOnSteer(curved)
                    }
                    try {
                        updateX(down.position.x)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            change.consume()
                            updateX(change.position.x)
                        }
                    } finally {
                        isTouched = false
                        steerValue = 0f
                        latestOnSteer(0f)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width((width - 10.dp).coerceAtLeast(124.dp))
                .height((height - 10.dp).coerceAtLeast(64.dp))
                .clip(RoundedCornerShape(42.dp))
                .background(if (isTouched) HudGlassDark.copy(alpha = 0.80f) else HudGlassDark.copy(alpha = 0.62f))
                .border(
                    width = if (isTouched) 1.8.dp else 1.2.dp,
                    color = if (isTouched) ExpeditionAmber else HudBorderLight,
                    shape = RoundedCornerShape(42.dp)
                )
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                val cy = size.height / 2f
                val trackStart = 22.dp.toPx()
                val trackEnd = size.width - 22.dp.toPx()
                drawLine(
                    color = Color.White.copy(alpha = 0.22f),
                    start = Offset(trackStart, cy),
                    end = Offset(trackEnd, cy),
                    strokeWidth = 6.dp.toPx(),
                    cap = StrokeCap.Round
                )
                val knobX = size.width / 2f + visualSteer * (size.width / 2f - 26.dp.toPx())
                drawCircle(
                    color = ExpeditionAmber,
                    radius = 22.dp.toPx(),
                    center = Offset(knobX, cy)
                )
                drawCircle(
                    color = CreamParchment,
                    radius = 9.dp.toPx(),
                    center = Offset(knobX, cy)
                )
            }
        }
    }
}

@Composable
private fun PedalHoldButton(
    label: String,
    width: Dp,
    height: Dp,
    isCircular: Boolean,
    accentColor: Color,
    vibrationEnabled: Boolean,
    testTag: String,
    compactStripes: Boolean = false,
    onHoldChange: (Boolean) -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val latestOnHold by rememberUpdatedState(onHoldChange)
    val latestVibe by rememberUpdatedState(vibrationEnabled)
    val haptics = LocalHapticFeedback.current
    val shape = if (isCircular) CircleShape else RoundedCornerShape(16.dp)
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = tween(durationMillis = 55),
        label = "pedal_scale"
    )

    DisposableEffect(Unit) {
        onDispose { latestOnHold(false) }
    }

    Box(
        modifier = Modifier
            .padding(4.dp)
            .testTag(testTag)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    if (latestVibe) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    latestOnHold(true)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            change.consume()
                        }
                    } finally {
                        pressed = false
                        latestOnHold(false)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(width)
                .height(height)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .clip(shape)
                .background(if (pressed) accentColor.copy(alpha = 0.62f) else HudGlassDark.copy(alpha = 0.72f))
                .border(
                    width = if (pressed) 2.2.dp else 1.2.dp,
                    color = if (pressed) accentColor else HudBorderLight,
                    shape = shape
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (!isCircular && !compactStripes) {
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .width(width * 0.52f)
                                .height(3.5.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (pressed) CreamParchment else accentColor.copy(alpha = 0.72f))
                        )
                        Spacer(Modifier.height(5.dp))
                    }
                    Spacer(Modifier.height(3.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = CreamParchment
                )
            }
        }
    }
}

@Composable
private fun CameraControlButton(
    cameraMode: CameraMode,
    width: Dp,
    height: Dp,
    vibrationEnabled: Boolean,
    onCycleCamera: () -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val latestOnCycle by rememberUpdatedState(onCycleCamera)
    val latestVibe by rememberUpdatedState(vibrationEnabled)
    val haptics = LocalHapticFeedback.current
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = tween(durationMillis = 55),
        label = "camera_btn_scale"
    )

    Box(
        modifier = Modifier
            .padding(3.dp)
            .width(width)
            .height(height)
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .clip(RoundedCornerShape(14.dp))
            .background(if (pressed) RiverTeal.copy(alpha = 0.48f) else HudGlassDark.copy(alpha = 0.76f))
            .border(
                width = if (pressed) 1.8.dp else 1.2.dp,
                color = if (pressed) RiverTeal else HudBorderLight,
                shape = RoundedCornerShape(14.dp)
            )
            .testTag("control_camera")
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    var cancelled = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            change.consume()
                        }
                    } catch (_: Throwable) {
                        cancelled = true
                    } finally {
                        pressed = false
                        if (!cancelled) {
                            if (latestVibe) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnCycle()
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Videocam,
                contentDescription = "Switch camera view",
                tint = if (pressed) CreamParchment else RiverTeal,
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = cameraMode.shortLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = CreamParchment,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun GearSelectorLeaf(
    telemetryFlow: StateFlow<VehicleTelemetry>,
    width: Dp,
    isManualMode: Boolean,
    vibrationEnabled: Boolean,
    onGearUp: () -> Unit,
    onGearDown: () -> Unit
) {
    val gearFlow = remember(telemetryFlow) { telemetryFlow.map { it.gear }.distinctUntilChanged() }
    val gear by gearFlow.collectAsStateWithLifecycle(initialValue = telemetryFlow.value.gear)
    val haptics = LocalHapticFeedback.current

    Column(
        modifier = Modifier
            .width(width)
            .clip(RoundedCornerShape(14.dp))
            .background(HudGlassDark.copy(alpha = 0.74f))
            .border(
                1.dp,
                if (isManualMode) RiverTeal.copy(alpha = 0.7f) else HudBorderLight,
                RoundedCornerShape(14.dp)
            )
            .padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = (width - 6.dp).coerceAtLeast(42.dp), height = 34.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                    if (vibrationEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onGearUp()
                }
                .testTag("control_gear_up"),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Shift gear up", tint = SageLeaf, modifier = Modifier.size(22.dp))
        }

        Text(
            text = gear,
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = if (gear == "R") BrakeCrimson else ExpeditionAmber
        )

        Box(
            modifier = Modifier
                .size(width = (width - 6.dp).coerceAtLeast(42.dp), height = 34.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                    if (vibrationEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onGearDown()
                }
                .testTag("control_gear_down"),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Shift gear down", tint = ExpeditionAmber, modifier = Modifier.size(22.dp))
        }
    }
}

private data class VehicleControlFlags(
    val isAwd: Boolean,
    val diffLock: Boolean,
    val lowRange: Boolean,
    val headlightsOn: Boolean,
    val hazardsOn: Boolean,
    val winchActive: Boolean,
    val engineRunning: Boolean
)

@Composable
private fun VehicleSystemsBarLeaf(
    telemetryFlow: StateFlow<VehicleTelemetry>,
    buttonWidth: Dp,
    buttonHeight: Dp,
    itemSpacing: Dp,
    vibrationEnabled: Boolean,
    onToggleAwd: () -> Unit,
    onToggleDiffLock: () -> Unit,
    onToggleLowRange: () -> Unit,
    onHornChange: (Boolean) -> Unit,
    onToggleLights: () -> Unit,
    onToggleHazards: () -> Unit,
    onToggleWinch: () -> Unit,
    onToggleEngine: () -> Unit
) {
    val flagsFlow = remember(telemetryFlow) {
        telemetryFlow.map {
            VehicleControlFlags(
                isAwd = it.isAwd,
                diffLock = it.diffLock,
                lowRange = it.lowRange,
                headlightsOn = it.headlightsOn,
                hazardsOn = it.hazardsOn,
                winchActive = it.winchActive,
                engineRunning = it.engineRunning
            )
        }.distinctUntilChanged()
    }
    val f by flagsFlow.collectAsStateWithLifecycle(
        initialValue = VehicleControlFlags(
            isAwd = telemetryFlow.value.isAwd,
            diffLock = telemetryFlow.value.diffLock,
            lowRange = telemetryFlow.value.lowRange,
            headlightsOn = telemetryFlow.value.headlightsOn,
            hazardsOn = telemetryFlow.value.hazardsOn,
            winchActive = telemetryFlow.value.winchActive,
            engineRunning = telemetryFlow.value.engineRunning
        )
    )

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(HudGlassDark.copy(alpha = 0.72f))
            .border(1.dp, HudBorderLight, RoundedCornerShape(14.dp))
            .padding(horizontal = 4.dp, vertical = 3.dp)
            .testTag("control_vehicle_bar"),
        horizontalArrangement = Arrangement.spacedBy(itemSpacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MiniSystemToggle(
            label = if (f.isAwd) "AWD" else "2WD",
            icon = Icons.Filled.AllInclusive,
            width = buttonWidth,
            height = buttonHeight,
            active = f.isAwd,
            activeColor = SageLeaf,
            vibrationEnabled = vibrationEnabled,
            testTag = "control_awd_toggle",
            onClick = onToggleAwd
        )
        MiniSystemToggle(
            label = "LOCK",
            icon = Icons.Filled.Lock,
            width = buttonWidth,
            height = buttonHeight,
            active = f.diffLock,
            activeColor = AlpineGold,
            vibrationEnabled = vibrationEnabled,
            testTag = "control_diff_lock",
            onClick = onToggleDiffLock
        )
        MiniSystemToggle(
            label = "4L",
            icon = Icons.Filled.Speed,
            width = buttonWidth,
            height = buttonHeight,
            active = f.lowRange,
            activeColor = ExpeditionAmber,
            vibrationEnabled = vibrationEnabled,
            testTag = "control_low_range",
            onClick = onToggleLowRange
        )
        MiniHornHoldButton(
            width = buttonWidth,
            height = buttonHeight,
            vibrationEnabled = vibrationEnabled,
            onHoldChange = onHornChange
        )
        MiniSystemToggle(
            label = "LIGHT",
            icon = Icons.Filled.Highlight,
            width = buttonWidth,
            height = buttonHeight,
            active = f.headlightsOn,
            activeColor = AlpineGold,
            vibrationEnabled = vibrationEnabled,
            testTag = "control_headlights",
            onClick = onToggleLights
        )
        MiniSystemToggle(
            label = "HAZ",
            icon = Icons.Filled.Warning,
            width = buttonWidth,
            height = buttonHeight,
            active = f.hazardsOn,
            activeColor = ExpeditionAmber,
            vibrationEnabled = vibrationEnabled,
            testTag = "control_hazards",
            onClick = onToggleHazards
        )
        MiniSystemToggle(
            label = "WINCH",
            icon = Icons.Filled.Anchor,
            width = buttonWidth,
            height = buttonHeight,
            active = f.winchActive,
            activeColor = RiverTeal,
            vibrationEnabled = vibrationEnabled,
            testTag = "control_winch",
            onClick = onToggleWinch
        )
        MiniSystemToggle(
            label = "ENG",
            icon = Icons.Filled.PowerSettingsNew,
            width = buttonWidth,
            height = buttonHeight,
            active = f.engineRunning,
            activeColor = if (f.engineRunning) SageLeaf else BrakeCrimson,
            vibrationEnabled = vibrationEnabled,
            testTag = "control_engine_toggle",
            onClick = onToggleEngine
        )
    }
}

@Composable
private fun MiniSystemToggle(
    label: String,
    icon: ImageVector,
    width: Dp,
    height: Dp,
    active: Boolean,
    activeColor: Color,
    vibrationEnabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    Column(
        modifier = Modifier
            .size(width = width, height = height)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) activeColor.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.05f))
            .border(
                width = if (active) 1.1.dp else 0.7.dp,
                color = if (active) activeColor else HudBorderLight.copy(alpha = 0.45f),
                shape = RoundedCornerShape(10.dp)
            )
            .clickable {
                if (vibrationEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) activeColor else MistSecondary,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            fontSize = 8.sp,
            lineHeight = 9.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) activeColor else MistSecondary
        )
    }
}

@Composable
private fun MiniHornHoldButton(
    width: Dp,
    height: Dp,
    vibrationEnabled: Boolean,
    onHoldChange: (Boolean) -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val latestOnHold by rememberUpdatedState(onHoldChange)
    val latestVibe by rememberUpdatedState(vibrationEnabled)
    val haptics = LocalHapticFeedback.current

    DisposableEffect(Unit) {
        onDispose { latestOnHold(false) }
    }

    Column(
        modifier = Modifier
            .size(width = width, height = height)
            .clip(RoundedCornerShape(10.dp))
            .background(if (pressed) ExpeditionAmber.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.05f))
            .border(
                width = if (pressed) 1.2.dp else 0.7.dp,
                color = if (pressed) ExpeditionAmber else HudBorderLight.copy(alpha = 0.45f),
                shape = RoundedCornerShape(10.dp)
            )
            .testTag("control_horn")
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    if (latestVibe) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    latestOnHold(true)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            change.consume()
                        }
                    } finally {
                        pressed = false
                        latestOnHold(false)
                    }
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Campaign,
            contentDescription = "Sound horn",
            tint = if (pressed) ExpeditionAmber else MistSecondary,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = "HORN",
            fontSize = 8.sp,
            lineHeight = 9.sp,
            fontWeight = FontWeight.Bold,
            color = if (pressed) ExpeditionAmber else MistSecondary
        )
    }
}

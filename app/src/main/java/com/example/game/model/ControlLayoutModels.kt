package com.example.game.model

import kotlin.math.abs
import kotlin.math.round

/**
 * Display unit for speedometer and telemetry readouts.
 */
enum class SpeedUnit(val label: String, val unitSuffix: String) {
    KMH("KM/H", "KM/H"),
    MPH("MPH", "MPH");

    fun formatSpeed(speedKmh: Float): Int {
        val converted = if (this == MPH) speedKmh * 0.621371f else speedKmh
        return converted.toInt().coerceAtLeast(0)
    }
}

/**
 * Transmission shifting behavior wired directly into DrivetrainSystem.
 */
enum class TransmissionMode(val label: String, val shortLabel: String) {
    AUTOMATIC("Automatic", "AUTO"),
    MANUAL("Manual", "MAN")
}

/**
 * Ergonomic handedness orientation for landscape touch driving:
 * - RIGHT_HANDED: Steering on left thumb, pedals (Gas/Brake/Rev/Handbrake/Gear) on right thumb
 * - LEFT_HANDED: Steering mirrored to right thumb, pedals mirrored to left thumb
 */
enum class ControlHandedness(val label: String, val shortLabel: String) {
    RIGHT_HANDED("Right-Handed", "RH"),
    LEFT_HANDED("Left-Handed", "LH")
}

/**
 * Ergonomic control layout presets for different screen sizes and grip styles.
 */
enum class ControlLayoutPreset(val label: String, val description: String) {
    BALANCED("Balanced", "Classic two-thumb layout for phones"),
    COMPACT_THUMB("Compact", "Inward thumb reach for large phones"),
    WIDE_TABLET("Wide Pro", "Spread high-precision layout for wide screens"),
    CUSTOM("Custom", "User-customized drag & resize layout")
}

/**
 * Individually draggable & resizable control groups inside the Control Layout Editor.
 */
enum class ControlSlotId(val label: String, val shortLabel: String) {
    STEERING("Steering Control", "STEER"),
    ACCELERATOR("Accelerator", "GAS"),
    BRAKE("Brake", "BRAKE"),
    REVERSE("Reverse", "REV"),
    HANDBRAKE("Handbrake", "P"),
    CAMERA_BUTTON("Camera Button", "CAM"),
    GEAR_CONTROLS("Gear Shift", "GEAR"),
    VEHICLE_BAR("Vehicle Systems", "SYS BAR")
}

/**
 * Normalized screen-space center coordinates (0..1) inside the safe gameplay bounds.
 * Stored as normalized fractions so custom layouts adapt cleanly across aspect ratios.
 */
data class ControlSlotPosition(
    val x: Float,
    val y: Float
) {
    fun clamped(
        minX: Float = SAFE_MIN_X,
        maxX: Float = SAFE_MAX_X,
        minY: Float = SAFE_MIN_Y,
        maxY: Float = SAFE_MAX_Y
    ): ControlSlotPosition = ControlSlotPosition(
        x = x.coerceIn(minX, maxX),
        y = y.coerceIn(minY, maxY)
    )

    fun snapped(step: Float = 0.025f): ControlSlotPosition = ControlSlotPosition(
        x = round(x / step) * step,
        y = round(y / step) * step
    )

    companion object {
        const val SAFE_MIN_X = 0.05f
        const val SAFE_MAX_X = 0.95f
        const val SAFE_MIN_Y = 0.16f
        const val SAFE_MAX_Y = 0.93f
    }
}

/**
 * Protected normalized screen rectangle reserved for critical HUD elements
 * (Pause/Env, Speedometer/RPM/Gear, Mini-Map & Recovery).
 * The layout engine guarantees no draggable control can overlap these zones.
 */
data class HudSafeRect(
    val id: String,
    val label: String,
    val minX: Float,
    val maxX: Float,
    val minY: Float,
    val maxY: Float
) {
    fun intersects(cMinX: Float, cMaxX: Float, cMinY: Float, cMaxY: Float): Boolean {
        return cMaxX > minX && cMinX < maxX && cMaxY > minY && cMinY < maxY
    }
}

/**
 * Persistent user-saved layout slot (Slot 1, Slot 2, Slot 3).
 */
data class CustomLayoutSlot(
    val slotIndex: Int,
    val name: String,
    val layout: ControlLayoutConfig? = null,
    val savedAtEpochMs: Long = 0L
) {
    val isOccupied: Boolean get() = layout != null

    companion object {
        const val SLOT_COUNT = 3

        fun emptySlots(): List<CustomLayoutSlot> = List(SLOT_COUNT) { idx ->
            CustomLayoutSlot(slotIndex = idx, name = "Slot ${idx + 1}", layout = null, savedAtEpochMs = 0L)
        }
    }
}

/**
 * Complete persistent configuration for touch driving controls:
 * - Handedness (Right-Handed / Left-Handed)
 * - Preset selection (Balanced, Compact, Wide Pro, Custom)
 * - Global button scale + individual control sizes (Steering, Gas, Brake, Reverse, Handbrake, Camera, Gear, Systems Bar)
 * - Global control opacity & button spacing
 * - Normalized center positions for all 8 controls, strictly protected from overlapping critical HUD zones
 */
data class ControlLayoutConfig(
    val preset: ControlLayoutPreset = ControlLayoutPreset.BALANCED,
    val handedness: ControlHandedness = ControlHandedness.RIGHT_HANDED,
    val globalButtonSize: Float = 1.0f, // 0.75f .. 1.30f
    val steeringSize: Float = 1.0f,     // 0.75f .. 1.35f
    val acceleratorSize: Float = 1.0f,  // 0.75f .. 1.35f
    val brakeSize: Float = 1.0f,        // 0.75f .. 1.35f
    val reverseSize: Float = 1.0f,      // 0.75f .. 1.35f
    val handbrakeSize: Float = 1.0f,    // 0.75f .. 1.35f
    val cameraSize: Float = 1.0f,       // 0.75f .. 1.35f
    val gearSize: Float = 1.0f,         // 0.75f .. 1.35f
    val vehicleBarSize: Float = 1.0f,   // 0.80f .. 1.20f
    val controlOpacity: Float = 0.86f,  // 0.40f .. 1.00f
    val buttonSpacing: Float = 1.0f,    // 0.70f .. 1.40f
    val steeringPos: ControlSlotPosition = ControlSlotPosition(0.135f, 0.74f),
    val acceleratorPos: ControlSlotPosition = ControlSlotPosition(0.915f, 0.75f),
    val brakePos: ControlSlotPosition = ControlSlotPosition(0.812f, 0.79f),
    val reversePos: ControlSlotPosition = ControlSlotPosition(0.812f, 0.565f),
    val handbrakePos: ControlSlotPosition = ControlSlotPosition(0.720f, 0.82f),
    val cameraPos: ControlSlotPosition = ControlSlotPosition(0.110f, 0.42f),
    val gearPos: ControlSlotPosition = ControlSlotPosition(0.918f, 0.495f),
    val vehicleBarPos: ControlSlotPosition = ControlSlotPosition(0.49f, 0.90f)
) {
    fun positionFor(slot: ControlSlotId): ControlSlotPosition = when (slot) {
        ControlSlotId.STEERING -> steeringPos
        ControlSlotId.ACCELERATOR -> acceleratorPos
        ControlSlotId.BRAKE -> brakePos
        ControlSlotId.REVERSE -> reversePos
        ControlSlotId.HANDBRAKE -> handbrakePos
        ControlSlotId.CAMERA_BUTTON -> cameraPos
        ControlSlotId.GEAR_CONTROLS -> gearPos
        ControlSlotId.VEHICLE_BAR -> vehicleBarPos
    }

    fun sizeFor(slot: ControlSlotId): Float = when (slot) {
        ControlSlotId.STEERING -> steeringSize
        ControlSlotId.ACCELERATOR -> acceleratorSize
        ControlSlotId.BRAKE -> brakeSize
        ControlSlotId.REVERSE -> reverseSize
        ControlSlotId.HANDBRAKE -> handbrakeSize
        ControlSlotId.CAMERA_BUTTON -> cameraSize
        ControlSlotId.GEAR_CONTROLS -> gearSize
        ControlSlotId.VEHICLE_BAR -> vehicleBarSize
    }

    fun effectiveScale(slot: ControlSlotId): Float {
        val base = sizeFor(slot) * globalButtonSize
        return if (slot == ControlSlotId.VEHICLE_BAR) {
            base.coerceIn(0.75f, 1.18f)
        } else {
            base.coerceIn(0.68f, 1.48f)
        }
    }

    fun withPosition(
        slot: ControlSlotId,
        rawPosition: ControlSlotPosition,
        snapToGrid: Boolean = false
    ): ControlLayoutConfig {
        val candidate = if (snapToGrid) rawPosition.snapped() else rawPosition
        val safePos = clampSlotPosition(slot, candidate, effectiveScale(slot))
        return when (slot) {
            ControlSlotId.STEERING -> copy(preset = ControlLayoutPreset.CUSTOM, steeringPos = safePos)
            ControlSlotId.ACCELERATOR -> copy(preset = ControlLayoutPreset.CUSTOM, acceleratorPos = safePos)
            ControlSlotId.BRAKE -> copy(preset = ControlLayoutPreset.CUSTOM, brakePos = safePos)
            ControlSlotId.REVERSE -> copy(preset = ControlLayoutPreset.CUSTOM, reversePos = safePos)
            ControlSlotId.HANDBRAKE -> copy(preset = ControlLayoutPreset.CUSTOM, handbrakePos = safePos)
            ControlSlotId.CAMERA_BUTTON -> copy(preset = ControlLayoutPreset.CUSTOM, cameraPos = safePos)
            ControlSlotId.GEAR_CONTROLS -> copy(preset = ControlLayoutPreset.CUSTOM, gearPos = safePos)
            ControlSlotId.VEHICLE_BAR -> copy(preset = ControlLayoutPreset.CUSTOM, vehicleBarPos = safePos)
        }
    }

    fun withSize(slot: ControlSlotId, rawSize: Float): ControlLayoutConfig {
        val clamped = if (slot == ControlSlotId.VEHICLE_BAR) {
            rawSize.coerceIn(0.80f, 1.20f)
        } else {
            rawSize.coerceIn(MIN_SCALE, MAX_SCALE)
        }
        val updated = when (slot) {
            ControlSlotId.STEERING -> copy(preset = ControlLayoutPreset.CUSTOM, steeringSize = clamped)
            ControlSlotId.ACCELERATOR -> copy(preset = ControlLayoutPreset.CUSTOM, acceleratorSize = clamped)
            ControlSlotId.BRAKE -> copy(preset = ControlLayoutPreset.CUSTOM, brakeSize = clamped)
            ControlSlotId.REVERSE -> copy(preset = ControlLayoutPreset.CUSTOM, reverseSize = clamped)
            ControlSlotId.HANDBRAKE -> copy(preset = ControlLayoutPreset.CUSTOM, handbrakeSize = clamped)
            ControlSlotId.CAMERA_BUTTON -> copy(preset = ControlLayoutPreset.CUSTOM, cameraSize = clamped)
            ControlSlotId.GEAR_CONTROLS -> copy(preset = ControlLayoutPreset.CUSTOM, gearSize = clamped)
            ControlSlotId.VEHICLE_BAR -> copy(preset = ControlLayoutPreset.CUSTOM, vehicleBarSize = clamped)
        }
        return updated.sanitized()
    }

    /**
     * Switches between Right-Handed and Left-Handed layouts.
     * If a built-in preset is active, regenerates the mirrored preset directly;
     * if CUSTOM, horizontally mirrors every control (x -> 1 - x) and re-clamps safely away from HUD zones.
     */
    fun withHandedness(target: ControlHandedness): ControlLayoutConfig {
        if (target == handedness) return sanitized()
        if (preset != ControlLayoutPreset.CUSTOM) {
            return forPreset(preset, target).copy(
                globalButtonSize = globalButtonSize,
                controlOpacity = controlOpacity,
                buttonSpacing = buttonSpacing
            ).sanitized()
        }
        fun mirror(p: ControlSlotPosition) = ControlSlotPosition(1f - p.x, p.y)
        return copy(
            handedness = target,
            steeringPos = mirror(steeringPos),
            acceleratorPos = mirror(acceleratorPos),
            brakePos = mirror(brakePos),
            reversePos = mirror(reversePos),
            handbrakePos = mirror(handbrakePos),
            cameraPos = mirror(cameraPos),
            gearPos = mirror(gearPos),
            vehicleBarPos = mirror(vehicleBarPos)
        ).sanitized()
    }

    /**
     * Adjusts spacing multiplier and gently spreads/tightens the pedal cluster around its centroid
     * so spacing changes are immediately visible and ergonomic while respecting HUD safe zones.
     */
    fun withSpacing(newSpacing: Float): ControlLayoutConfig {
        val target = newSpacing.coerceIn(MIN_SPACING, MAX_SPACING)
        val ratio = (target / buttonSpacing.coerceIn(MIN_SPACING, MAX_SPACING)).coerceIn(0.75f, 1.35f)
        if (abs(ratio - 1f) < 0.002f) return copy(buttonSpacing = target)

        val anchorX = acceleratorPos.x
        val anchorY = acceleratorPos.y
        fun scaleFromAnchor(p: ControlSlotPosition): ControlSlotPosition {
            val dx = (p.x - anchorX) * ratio
            val dy = (p.y - anchorY) * ratio
            return ControlSlotPosition(anchorX + dx, anchorY + dy)
        }
        return copy(
            preset = ControlLayoutPreset.CUSTOM,
            buttonSpacing = target,
            brakePos = scaleFromAnchor(brakePos),
            reversePos = scaleFromAnchor(reversePos),
            handbrakePos = scaleFromAnchor(handbrakePos),
            gearPos = scaleFromAnchor(gearPos)
        ).sanitized()
    }

    fun sanitized(): ControlLayoutConfig {
        val gSize = globalButtonSize.coerceIn(MIN_GLOBAL_SCALE, MAX_GLOBAL_SCALE)
        val sSteer = steeringSize.coerceIn(MIN_SCALE, MAX_SCALE)
        val sAccel = acceleratorSize.coerceIn(MIN_SCALE, MAX_SCALE)
        val sBrake = brakeSize.coerceIn(MIN_SCALE, MAX_SCALE)
        val sRev = reverseSize.coerceIn(MIN_SCALE, MAX_SCALE)
        val sHb = handbrakeSize.coerceIn(MIN_SCALE, MAX_SCALE)
        val sCam = cameraSize.coerceIn(MIN_SCALE, MAX_SCALE)
        val sGear = gearSize.coerceIn(MIN_SCALE, MAX_SCALE)
        val sBar = vehicleBarSize.coerceIn(0.80f, 1.20f)
        val base = copy(
            globalButtonSize = gSize,
            steeringSize = sSteer,
            acceleratorSize = sAccel,
            brakeSize = sBrake,
            reverseSize = sRev,
            handbrakeSize = sHb,
            cameraSize = sCam,
            gearSize = sGear,
            vehicleBarSize = sBar,
            controlOpacity = controlOpacity.coerceIn(MIN_OPACITY, MAX_OPACITY),
            buttonSpacing = buttonSpacing.coerceIn(MIN_SPACING, MAX_SPACING)
        )
        return base.copy(
            steeringPos = clampSlotPosition(ControlSlotId.STEERING, steeringPos, base.effectiveScale(ControlSlotId.STEERING)),
            acceleratorPos = clampSlotPosition(ControlSlotId.ACCELERATOR, acceleratorPos, base.effectiveScale(ControlSlotId.ACCELERATOR)),
            brakePos = clampSlotPosition(ControlSlotId.BRAKE, brakePos, base.effectiveScale(ControlSlotId.BRAKE)),
            reversePos = clampSlotPosition(ControlSlotId.REVERSE, reversePos, base.effectiveScale(ControlSlotId.REVERSE)),
            handbrakePos = clampSlotPosition(ControlSlotId.HANDBRAKE, handbrakePos, base.effectiveScale(ControlSlotId.HANDBRAKE)),
            cameraPos = clampSlotPosition(ControlSlotId.CAMERA_BUTTON, cameraPos, base.effectiveScale(ControlSlotId.CAMERA_BUTTON)),
            gearPos = clampSlotPosition(ControlSlotId.GEAR_CONTROLS, gearPos, base.effectiveScale(ControlSlotId.GEAR_CONTROLS)),
            vehicleBarPos = clampSlotPosition(ControlSlotId.VEHICLE_BAR, vehicleBarPos, base.effectiveScale(ControlSlotId.VEHICLE_BAR))
        )
    }

    /**
     * Returns true if the given control's bounding box intersects any protected critical HUD region.
     */
    fun overlapsProtectedHud(slot: ControlSlotId): Boolean {
        val pos = positionFor(slot)
        val (hw, hh) = normalizedHalfExtents(slot, effectiveScale(slot))
        val cMinX = pos.x - hw
        val cMaxX = pos.x + hw
        val cMinY = pos.y - hh
        val cMaxY = pos.y + hh
        return PROTECTED_HUD_ZONES.any { it.intersects(cMinX, cMaxX, cMinY, cMaxY) }
    }

    companion object {
        const val MIN_SCALE = 0.75f
        const val MAX_SCALE = 1.35f
        const val MIN_GLOBAL_SCALE = 0.75f
        const val MAX_GLOBAL_SCALE = 1.30f
        const val MIN_OPACITY = 0.40f
        const val MAX_OPACITY = 1.00f
        const val MIN_SPACING = 0.70f
        const val MAX_SPACING = 1.40f

        /**
         * Critical HUD protected zones in normalized landscape safe-area coordinates.
         * Controls are never permitted to overlap these regions.
         */
        val PROTECTED_HUD_ZONES: List<HudSafeRect> = listOf(
            HudSafeRect(
                id = "hud_top_left",
                label = "PAUSE & ENV",
                minX = 0.00f,
                maxX = 0.25f,
                minY = 0.00f,
                maxY = 0.20f
            ),
            HudSafeRect(
                id = "hud_top_center",
                label = "SPEEDOMETER",
                minX = 0.28f,
                maxX = 0.72f,
                minY = 0.00f,
                maxY = 0.23f
            ),
            HudSafeRect(
                id = "hud_top_right",
                label = "MINI-MAP",
                minX = 0.75f,
                maxX = 1.00f,
                minY = 0.00f,
                maxY = 0.34f
            )
        )

        /**
         * Approximate normalized half-width and half-height on a standard landscape mobile viewport (~840x390dp)
         * so HUD collision clamping works accurately for every control size.
         */
        fun normalizedHalfExtents(slot: ControlSlotId, scale: Float = 1.0f): Pair<Float, Float> {
            val s = scale.coerceIn(0.68f, 1.48f)
            return when (slot) {
                ControlSlotId.STEERING -> Pair((0.088f * s).coerceAtMost(0.14f), (0.175f * s).coerceAtMost(0.24f))
                ControlSlotId.ACCELERATOR -> Pair((0.046f * s).coerceAtMost(0.085f), (0.140f * s).coerceAtMost(0.20f))
                ControlSlotId.BRAKE -> Pair((0.042f * s).coerceAtMost(0.080f), (0.115f * s).coerceAtMost(0.17f))
                ControlSlotId.REVERSE -> Pair((0.040f * s).coerceAtMost(0.075f), (0.070f * s).coerceAtMost(0.11f))
                ControlSlotId.HANDBRAKE -> Pair((0.036f * s).coerceAtMost(0.068f), (0.072f * s).coerceAtMost(0.11f))
                ControlSlotId.CAMERA_BUTTON -> Pair((0.044f * s).coerceAtMost(0.078f), (0.062f * s).coerceAtMost(0.10f))
                ControlSlotId.GEAR_CONTROLS -> Pair((0.034f * s).coerceAtMost(0.064f), (0.120f * s).coerceAtMost(0.17f))
                ControlSlotId.VEHICLE_BAR -> Pair((0.215f * s).coerceAtMost(0.27f), (0.062f * s).coerceAtMost(0.09f))
            }
        }

        /**
         * Clamps a control center position inside the full landscape safe gameplay bounds AND
         * pushes it strictly outside every protected critical HUD rectangle.
         */
        fun clampSlotPosition(
            slot: ControlSlotId,
            pos: ControlSlotPosition,
            scale: Float = 1.0f
        ): ControlSlotPosition {
            val (hw, hh) = normalizedHalfExtents(slot, scale)
            val edgePadX = 0.012f
            val edgePadY = 0.015f
            val minX = (hw + edgePadX).coerceAtMost(0.45f)
            val maxX = (1f - hw - edgePadX).coerceAtLeast(0.55f)
            val minY = (hh + edgePadY).coerceAtMost(0.45f)
            val maxY = (1f - hh - edgePadY).coerceAtLeast(0.55f)

            var cx = pos.x.coerceIn(minX, maxX)
            var cy = pos.y.coerceIn(minY, maxY)

            // Resolve against all protected HUD rectangles (2 passes guarantee convergence across adjacent zones)
            val pad = 0.008f
            repeat(2) {
                for (zone in PROTECTED_HUD_ZONES) {
                    val cMinX = cx - hw
                    val cMaxX = cx + hw
                    val cMinY = cy - hh
                    val cMaxY = cy + hh
                    if (zone.intersects(cMinX, cMaxX, cMinY, cMaxY)) {
                        // Compute minimum push-out candidates (down, left, right) staying inside screen bounds
                        val pushDownY = (zone.maxY + hh + pad).coerceIn(minY, maxY)
                        val costDown = abs(pushDownY - cy)

                        var bestX = cx
                        var bestY = pushDownY
                        var bestCost = costDown

                        val pushLeftX = zone.minX - hw - pad
                        if (pushLeftX >= minX) {
                            val costLeft = abs(pushLeftX - cx)
                            if (costLeft < bestCost * 0.85f && !intersectsAnyZone(pushLeftX, cy, hw, hh)) {
                                bestX = pushLeftX
                                bestY = cy
                                bestCost = costLeft
                            }
                        }

                        val pushRightX = zone.maxX + hw + pad
                        if (pushRightX <= maxX) {
                            val costRight = abs(pushRightX - cx)
                            if (costRight < bestCost * 0.85f && !intersectsAnyZone(pushRightX, cy, hw, hh)) {
                                bestX = pushRightX
                                bestY = cy
                            }
                        }

                        cx = bestX.coerceIn(minX, maxX)
                        cy = bestY.coerceIn(minY, maxY)
                    }
                }
            }
            return ControlSlotPosition(cx, cy)
        }

        private fun intersectsAnyZone(cx: Float, cy: Float, hw: Float, hh: Float): Boolean {
            return PROTECTED_HUD_ZONES.any { it.intersects(cx - hw, cx + hw, cy - hh, cy + hh) }
        }

        fun forPreset(
            preset: ControlLayoutPreset,
            handedness: ControlHandedness = ControlHandedness.RIGHT_HANDED
        ): ControlLayoutConfig {
            val baseRightHanded = when (preset) {
                ControlLayoutPreset.BALANCED -> ControlLayoutConfig(
                    preset = ControlLayoutPreset.BALANCED,
                    handedness = ControlHandedness.RIGHT_HANDED,
                    globalButtonSize = 1.0f,
                    steeringSize = 1.0f,
                    acceleratorSize = 1.0f,
                    brakeSize = 1.0f,
                    reverseSize = 1.0f,
                    handbrakeSize = 1.0f,
                    cameraSize = 1.0f,
                    gearSize = 1.0f,
                    vehicleBarSize = 1.0f,
                    controlOpacity = 0.86f,
                    buttonSpacing = 1.0f,
                    steeringPos = ControlSlotPosition(0.135f, 0.74f),
                    acceleratorPos = ControlSlotPosition(0.918f, 0.75f),
                    brakePos = ControlSlotPosition(0.815f, 0.79f),
                    reversePos = ControlSlotPosition(0.815f, 0.56f),
                    handbrakePos = ControlSlotPosition(0.722f, 0.82f),
                    cameraPos = ControlSlotPosition(0.105f, 0.36f),
                    gearPos = ControlSlotPosition(0.922f, 0.50f),
                    vehicleBarPos = ControlSlotPosition(0.485f, 0.905f)
                )
                ControlLayoutPreset.COMPACT_THUMB -> ControlLayoutConfig(
                    preset = ControlLayoutPreset.COMPACT_THUMB,
                    handedness = ControlHandedness.RIGHT_HANDED,
                    globalButtonSize = 0.94f,
                    steeringSize = 0.96f,
                    acceleratorSize = 0.98f,
                    brakeSize = 0.96f,
                    reverseSize = 0.94f,
                    handbrakeSize = 0.94f,
                    cameraSize = 0.94f,
                    gearSize = 0.94f,
                    vehicleBarSize = 0.92f,
                    controlOpacity = 0.88f,
                    buttonSpacing = 0.86f,
                    steeringPos = ControlSlotPosition(0.168f, 0.755f),
                    acceleratorPos = ControlSlotPosition(0.885f, 0.76f),
                    brakePos = ControlSlotPosition(0.792f, 0.80f),
                    reversePos = ControlSlotPosition(0.792f, 0.585f),
                    handbrakePos = ControlSlotPosition(0.708f, 0.82f),
                    cameraPos = ControlSlotPosition(0.168f, 0.42f),
                    gearPos = ControlSlotPosition(0.885f, 0.535f),
                    vehicleBarPos = ControlSlotPosition(0.495f, 0.91f)
                )
                ControlLayoutPreset.WIDE_TABLET -> ControlLayoutConfig(
                    preset = ControlLayoutPreset.WIDE_TABLET,
                    handedness = ControlHandedness.RIGHT_HANDED,
                    globalButtonSize = 1.08f,
                    steeringSize = 1.08f,
                    acceleratorSize = 1.08f,
                    brakeSize = 1.05f,
                    reverseSize = 1.05f,
                    handbrakeSize = 1.05f,
                    cameraSize = 1.05f,
                    gearSize = 1.04f,
                    vehicleBarSize = 1.02f,
                    controlOpacity = 0.82f,
                    buttonSpacing = 1.18f,
                    steeringPos = ControlSlotPosition(0.118f, 0.75f),
                    acceleratorPos = ControlSlotPosition(0.928f, 0.745f),
                    brakePos = ControlSlotPosition(0.832f, 0.785f),
                    reversePos = ControlSlotPosition(0.832f, 0.545f),
                    handbrakePos = ControlSlotPosition(0.742f, 0.82f),
                    cameraPos = ControlSlotPosition(0.095f, 0.34f),
                    gearPos = ControlSlotPosition(0.930f, 0.495f),
                    vehicleBarPos = ControlSlotPosition(0.49f, 0.905f)
                )
                ControlLayoutPreset.CUSTOM -> forPreset(ControlLayoutPreset.BALANCED, ControlHandedness.RIGHT_HANDED).copy(
                    preset = ControlLayoutPreset.CUSTOM
                )
            }

            if (handedness == ControlHandedness.RIGHT_HANDED) {
                return baseRightHanded.sanitized()
            }

            // Mirror cleanly to Left-Handed (Steering on Right, Pedals on Left, Camera mirrored safely below Mini-Map)
            fun mirror(p: ControlSlotPosition) = ControlSlotPosition(1f - p.x, p.y)
            return baseRightHanded.copy(
                handedness = ControlHandedness.LEFT_HANDED,
                steeringPos = mirror(baseRightHanded.steeringPos),
                acceleratorPos = mirror(baseRightHanded.acceleratorPos),
                brakePos = mirror(baseRightHanded.brakePos),
                reversePos = mirror(baseRightHanded.reversePos),
                handbrakePos = mirror(baseRightHanded.handbrakePos),
                cameraPos = ControlSlotPosition(1f - baseRightHanded.cameraPos.x, 0.42f),
                gearPos = mirror(baseRightHanded.gearPos),
                vehicleBarPos = mirror(baseRightHanded.vehicleBarPos)
            ).sanitized()
        }
    }
}

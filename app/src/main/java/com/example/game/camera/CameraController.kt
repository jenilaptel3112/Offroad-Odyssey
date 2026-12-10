package com.example.game.camera

import android.opengl.Matrix
import com.example.game.math.MathUtil
import com.example.game.math.Vec3
import com.example.game.model.CameraMode
import com.example.game.model.ScreenMode
import com.example.game.physics.VehiclePhysics
import com.example.game.world.TerrainGenerator
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Smooth multi-mode 3D Camera Controller supporting:
 * 1. Third-person Chase
 * 2. Close Action Third-person
 * 3. First-person Cockpit Dashboard (with live rotating steering wheel)
 * 4. Trail Hood Camera
 * 5. Cinematic Sweeping Vista
 * Plus Main Menu scenic overlook orbit and Garage interactive turntable orbit.
 */
class CameraController {
    var mode: CameraMode = CameraMode.CHASE
    val position = Vec3(0f, 8f, -10f)
    val lookAt = Vec3(0f, 3f, 0f)
    val camRight = Vec3(1f, 0f, 0f)
    val camUp = Vec3(0f, 1f, 0f)
    val camForward = Vec3(0f, 0f, 1f)
    var cullCosHalfCone: Float = 0.25f
        private set

    // User touch-drag orbit offsets & sensitivity
    @Volatile var cameraSensitivity: Float = 1.0f
    @Volatile var userOrbitYaw: Float = 0f
    @Volatile var userOrbitPitch: Float = 0.22f
    @Volatile var garageYaw: Float = 0.65f
    @Volatile var garagePitch: Float = 0.24f

    private var smoothYawDir = Vec3(0f, 0f, 1f)
    private var smoothLongAccel = 0f
    private var smoothLatAccel = 0f
    private var smoothSteerLead = 0f
    private var smoothHeaveVel = 0f
    private var smoothFov = 60f
    private var menuTime = 0f
    private var cinematicAngle = 0f

    var currentFov: Float = 60f
        private set

    val viewMatrix = FloatArray(16)
    val projMatrix = FloatArray(16)
    val viewProjMatrix = FloatArray(16)

    fun addPlayOrbitDelta(dx: Float, dy: Float) {
        val sens = cameraSensitivity.coerceIn(0.4f, 2.0f)
        userOrbitYaw += dx * 0.0065f * sens
        userOrbitPitch = MathUtil.clamp(userOrbitPitch + dy * 0.005f * sens, 0.02f, 0.95f)
    }

    fun addGarageOrbitDelta(dx: Float, dy: Float) {
        val sens = cameraSensitivity.coerceIn(0.4f, 2.0f)
        garageYaw += dx * 0.0085f * sens
        garagePitch = MathUtil.clamp(garagePitch + dy * 0.006f * sens, 0.06f, 0.85f)
    }

    fun resetOrbit() {
        userOrbitYaw = 0f
        userOrbitPitch = 0.22f
        smoothLongAccel = 0f
        smoothLatAccel = 0f
        smoothSteerLead = 0f
        smoothHeaveVel = 0f
    }

    fun update(
        dt: Float,
        screenMode: ScreenMode,
        vehicle: VehiclePhysics,
        terrain: TerrainGenerator,
        aspect: Float,
        farPlane: Float
    ) {
        val safeDt = dt.coerceIn(0.0001f, 0.1f)
        menuTime += safeDt
        val vehPos = vehicle.position
        val vehFwd = vehicle.orientation.forward()
        val vehUp = vehicle.orientation.up()
        val vehRight = vehicle.orientation.right()

        // Smooth horizontal vehicle forward vector; slightly softer follow while reversing
        val horizFwd = Vec3(vehFwd.x, 0f, vehFwd.z).let {
            if (it.lengthSq() > 0.01f) it.normalized() else smoothYawDir
        }
        val isReversing = vehicle.forwardSpeedMs < -0.5f
        val yawFollowRate = if (isReversing) 3.4f else (4.6f + MathUtil.clamp(vehicle.speedKmh * 0.03f, 0f, 2.4f))
        smoothYawDir = Vec3.lerp(
            smoothYawDir,
            horizFwd,
            1f - kotlin.math.exp((-yawFollowRate * safeDt).toDouble()).toFloat()
        ).normalized()

        // Track real vehicle dynamics for subtle tactile camera follow movement
        val targetLongAccel = MathUtil.clamp(vehicle.longitudinalAccelMs2, -10f, 10f)
        val targetLatAccel = MathUtil.clamp(vehicle.lateralAccelMs2, -10f, 10f)
        val targetSteer = MathUtil.clamp(vehicle.currentSteerVisual, -1f, 1f)
        val targetHeave = MathUtil.clamp(vehicle.velocity.y, -4f, 4f)
        smoothLongAccel = MathUtil.damp(smoothLongAccel, targetLongAccel, 4.8f, safeDt)
        smoothLatAccel = MathUtil.damp(smoothLatAccel, targetLatAccel, 4.6f, safeDt)
        smoothSteerLead = MathUtil.damp(smoothSteerLead, targetSteer, 5.2f, safeDt)
        smoothHeaveVel = MathUtil.damp(smoothHeaveVel, targetHeave, 6.0f, safeDt)

        // Gently auto-recenter user orbit when driving briskly
        if (screenMode == ScreenMode.PLAYING && vehicle.speedKmh > 12f) {
            userOrbitYaw = MathUtil.damp(userOrbitYaw, 0f, 1.4f, safeDt)
        }

        val speedRatio = MathUtil.clamp(vehicle.speedKmh / 65f, 0f, 1f)
        var targetPos = Vec3()
        var targetLook = Vec3()
        var upVec = Vec3.UP
        var targetFov = 58f
        var snap = false

        when (screenMode) {
            ScreenMode.GARAGE -> {
                // Interactive 3D turntable camera orbiting smoothly around the customized 4x4
                val center = vehPos + Vec3(0f, 0.85f, 0f)
                val dist = 6.2f
                val camX = center.x + sin(garageYaw) * cos(garagePitch) * dist
                val camY = center.y + sin(garagePitch) * dist + 0.55f
                val camZ = center.z + cos(garageYaw) * cos(garagePitch) * dist
                targetPos.set(camX, camY, camZ)
                targetLook.set(center.x + 0.35f, center.y + 0.1f, center.z) // Slight offset for clean left/right UI framing
                targetFov = 46f
            }
            ScreenMode.MAIN_MENU, ScreenMode.MULTIPLAYER, ScreenMode.MAPS, ScreenMode.SETTINGS, ScreenMode.ABOUT -> {
                // Cinematic Green Valley showcase orbiting the parked 4x4 overlooking forest & mountains
                val angle = 0.55f + sin(menuTime * 0.22f) * 0.58f
                val dist = 7.6f
                val center = vehPos + Vec3(0f, 0.9f, 0f)
                targetPos.set(
                    center.x + sin(angle) * dist,
                    center.y + 2.15f + sin(menuTime * 0.35f) * 0.35f,
                    center.z + cos(angle) * dist
                )
                targetLook.set(center.x - 1.1f, center.y + 0.35f, center.z)
                targetFov = 52f
            }
            ScreenMode.PLAYING -> {
                // Subtle physical follow offsets derived from real vehicle motion
                val accelPull = MathUtil.clamp(smoothLongAccel * 0.085f, -0.45f, 0.58f)
                val latLag = MathUtil.clamp(-smoothLatAccel * 0.095f, -0.75f, 0.75f)
                val heaveOffset = MathUtil.clamp(-smoothHeaveVel * 0.065f, -0.22f, 0.22f)
                val steerLookAhead = smoothSteerLead * (0.65f + speedRatio * 1.15f)
                val reversePad = if (isReversing) 0.45f else 0f
                val accelFov = MathUtil.clamp(smoothLongAccel * 0.32f, -1.8f, 2.5f)

                when (mode) {
                    CameraMode.CHASE -> {
                        val backAngle = kotlin.math.atan2(-smoothYawDir.x, -smoothYawDir.z) + userOrbitYaw
                        val dist = 7.4f + MathUtil.clamp(vehicle.speedKmh * 0.025f, 0f, 1.55f) + accelPull + reversePad
                        val height = 2.65f + userOrbitPitch * 4.0f + heaveOffset - accelPull * 0.14f
                        targetPos.set(
                            vehPos.x + sin(backAngle) * dist + vehRight.x * latLag,
                            vehPos.y + height,
                            vehPos.z + cos(backAngle) * dist + vehRight.z * latLag
                        )
                        targetLook.set(
                            vehPos + vehFwd * (2.5f + speedRatio * 0.85f) +
                                vehRight * steerLookAhead +
                                Vec3(0f, 1.05f + heaveOffset * 0.35f, 0f)
                        )
                        targetFov = 59.5f + speedRatio * 4.0f + accelFov
                    }
                    CameraMode.CLOSE_CHASE -> {
                        val backAngle = kotlin.math.atan2(-smoothYawDir.x, -smoothYawDir.z) + userOrbitYaw
                        val dist = 5.0f + MathUtil.clamp(vehicle.speedKmh * 0.015f, 0f, 0.85f) + accelPull * 0.72f + reversePad * 0.6f
                        val height = 1.75f + userOrbitPitch * 2.4f + heaveOffset * 0.75f
                        targetPos.set(
                            vehPos.x + sin(backAngle) * dist + vehRight.x * (latLag * 0.72f),
                            vehPos.y + height,
                            vehPos.z + cos(backAngle) * dist + vehRight.z * (latLag * 0.72f)
                        )
                        targetLook.set(
                            vehPos + vehFwd * (3.0f + speedRatio * 0.65f) +
                                vehRight * (steerLookAhead * 0.80f) +
                                Vec3(0f, 0.92f + heaveOffset * 0.25f, 0f)
                        )
                        targetFov = 63.5f + speedRatio * 3.5f + accelFov * 0.85f
                    }
                    CameraMode.DASHBOARD -> {
                        // First-person driver eye inside cabin with subtle G-force head inertia (clamped safely inside cabin)
                        val headFwdShift = MathUtil.clamp(-smoothLongAccel * 0.005f, -0.035f, 0.035f)
                        val headLatShift = MathUtil.clamp(-smoothLatAccel * 0.0045f, -0.028f, 0.028f)
                        val headVertShift = MathUtil.clamp(-smoothHeaveVel * 0.006f, -0.020f, 0.020f)
                        targetPos.set(
                            vehPos + vehRight * (-0.36f + headLatShift) +
                                vehUp * (1.30f + headVertShift) +
                                vehFwd * (-0.12f + headFwdShift)
                        )
                        targetLook.set(
                            targetPos + vehFwd * 12.0f +
                                vehRight * (smoothSteerLead * 0.65f) +
                                vehUp * (-0.45f)
                        )
                        upVec = vehUp
                        targetFov = 67.5f + speedRatio * 2.5f + accelFov * 0.5f
                        snap = true
                    }
                    CameraMode.HOOD -> {
                        // Low trail-reading hood camera with subtle chassis motion feel
                        val hoodVert = MathUtil.clamp(-smoothHeaveVel * 0.008f, -0.025f, 0.025f)
                        targetPos.set(vehPos + vehUp * (1.24f + hoodVert) + vehFwd * 0.72f)
                        targetLook.set(
                            targetPos + vehFwd * 14.0f +
                                vehRight * (smoothSteerLead * 0.85f) +
                                vehUp * (-1.1f)
                        )
                        upVec = Vec3.lerp(Vec3.UP, vehUp, 0.55f).normalized()
                        targetFov = 65.5f + speedRatio * 3.0f + accelFov * 0.65f
                        snap = true
                    }
                    CameraMode.CINEMATIC -> {
                        cinematicAngle += safeDt * 0.34f
                        val dist = 10.5f
                        targetPos.set(
                            vehPos.x + sin(cinematicAngle) * dist,
                            vehPos.y + 4.0f + sin(cinematicAngle * 0.7f) * 1.4f,
                            vehPos.z + cos(cinematicAngle) * dist
                        )
                        targetLook.set(vehPos + Vec3(0f, 0.95f, 0f))
                        targetFov = 50f
                    }
                }
            }
        }

        // Prevent external cameras from dipping beneath terrain
        if (!snap) {
            val groundAtCam = terrain.sampleDriveSurfaceHeight(targetPos.x, targetPos.z)
            targetPos.y = max(targetPos.y, groundAtCam + 0.95f)
            val smoothLambda = if (screenMode == ScreenMode.GARAGE) 9.0f else 7.2f
            val alpha = 1f - kotlin.math.exp((-smoothLambda * safeDt).toDouble()).toFloat()
            val lookAlpha = 1f - kotlin.math.exp((-smoothLambda * 1.35f * safeDt).toDouble()).toFloat()
            position.set(Vec3.lerp(position, targetPos, alpha))
            lookAt.set(Vec3.lerp(lookAt, targetLook, lookAlpha))
            // Secondary terrain safety clamp on smoothed position so fast hills never clip ground
            val groundAtSmooth = terrain.sampleDriveSurfaceHeight(position.x, position.z)
            if (position.y < groundAtSmooth + 0.85f) {
                position.y = groundAtSmooth + 0.85f
            }
        } else {
            position.set(targetPos)
            lookAt.set(targetLook)
        }

        smoothFov = MathUtil.damp(smoothFov, targetFov, 6.5f, safeDt).coerceIn(42f, 76f)
        currentFov = smoothFov
        val fov = smoothFov

        val safeAspect = aspect.coerceAtLeast(0.5f)
        Matrix.setLookAtM(
            viewMatrix, 0,
            position.x, position.y, position.z,
            lookAt.x, lookAt.y, lookAt.z,
            upVec.x, upVec.y, upVec.z
        )
        Matrix.perspectiveM(projMatrix, 0, fov, safeAspect, 0.18f, farPlane)
        Matrix.multiplyMM(viewProjMatrix, 0, projMatrix, 0, viewMatrix, 0)

        // Extract camera right, up, and forward basis vectors for particles & frustum culling
        camRight.set(viewMatrix[0], viewMatrix[4], viewMatrix[8]).set(camRight.normalized())
        camUp.set(viewMatrix[1], viewMatrix[5], viewMatrix[9]).set(camUp.normalized())
        camForward.set(-viewMatrix[2], -viewMatrix[6], -viewMatrix[10]).set(camForward.normalized())

        // Compute conservative diagonal half-FOV cone cosine so ultra-wide screens never clip corners
        val tanHalfV = kotlin.math.tan(Math.toRadians((fov * 0.5f).toDouble())).toFloat()
        val tanHalfH = tanHalfV * safeAspect
        val tanDiag = kotlin.math.sqrt(tanHalfV * tanHalfV + tanHalfH * tanHalfH)
        val halfDiagRad = kotlin.math.atan(tanDiag) + 0.12f
        cullCosHalfCone = cos(halfDiagRad).coerceIn(-0.2f, 0.85f)
    }
}

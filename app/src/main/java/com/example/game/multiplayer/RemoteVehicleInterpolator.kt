package com.example.game.multiplayer

import com.example.game.math.Quat
import com.example.game.math.Vec3
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Smooth client-side interpolation + velocity-guided dead-reckoning engine for remote players.
 * Converts 4-20 Hz network telemetry packets into silky 60 FPS 3D vehicle transforms,
 * rotating wheels, steering articulation, and suspension compression without jerky snapping.
 */
class RemoteVehicleInterpolator {

    private class TrackedVehicle(
        var targetPos: Vec3,
        var targetOri: Quat,
        var targetVel: Vec3,
        var targetAngVel: Vec3,
        var targetSteer: Float,
        var targetWheelSpin: Float,
        val targetComp: FloatArray,
        var braking: Boolean,
        var headlightsOn: Boolean,
        var speedKmh: Float,
        var lastSeq: Long,
        var lastPacketTimeMs: Long,
        // Smoothed rendered state
        var renderPos: Vec3,
        var renderOri: Quat,
        var renderSteer: Float,
        var renderWheelSpin: Float,
        val renderComp: FloatArray
    )

    private val tracks = ConcurrentHashMap<String, TrackedVehicle>()
    private val members = ConcurrentHashMap<String, RoomMemberDoc>()
    @Volatile var hostUid: String = ""

    fun updateMemberRoster(roster: Map<String, RoomMemberDoc>, currentHostUid: String) {
        hostUid = currentHostUid
        members.clear()
        members.putAll(roster)
        val activeUids = roster.keys
        tracks.keys.removeAll { it !in activeUids }
    }

    fun clear() {
        tracks.clear()
        members.clear()
    }

    /**
     * Ingests an incoming authoritative vehicle physics snapshot.
     * Applies sequence monotonic check and anti-teleport sanity bounds before updating targets.
     */
    fun onRemotePacket(state: VehicleSyncStateDoc, nowMs: Long = System.currentTimeMillis()) {
        val uid = state.uid
        if (uid.isBlank()) return

        val pos = Vec3(state.x.toFloat(), state.y.toFloat(), state.z.toFloat())
        val ori = Quat(state.qx.toFloat(), state.qy.toFloat(), state.qz.toFloat(), state.qw.toFloat()).normalize()
        val vel = Vec3(state.vx.toFloat(), state.vy.toFloat(), state.vz.toFloat())
        val angVel = Vec3(state.avx.toFloat(), state.avy.toFloat(), state.avz.toFloat())
        val comps = floatArrayOf(
            state.compFL.toFloat().coerceIn(0f, 1f),
            state.compFR.toFloat().coerceIn(0f, 1f),
            state.compRL.toFloat().coerceIn(0f, 1f),
            state.compRR.toFloat().coerceIn(0f, 1f)
        )

        val existing = tracks[uid]
        if (existing == null) {
            tracks[uid] = TrackedVehicle(
                targetPos = pos.copyVec(),
                targetOri = Quat(ori.x, ori.y, ori.z, ori.w),
                targetVel = vel,
                targetAngVel = angVel,
                targetSteer = state.steerAngle.toFloat(),
                targetWheelSpin = state.wheelSpin.toFloat(),
                targetComp = comps.copyOf(),
                braking = state.brake > 0.15,
                headlightsOn = state.headlightsOn,
                speedKmh = state.speedKmh.toFloat(),
                lastSeq = state.seq,
                lastPacketTimeMs = nowMs,
                renderPos = pos,
                renderOri = ori,
                renderSteer = state.steerAngle.toFloat(),
                renderWheelSpin = state.wheelSpin.toFloat(),
                renderComp = comps
            )
            return
        }

        // Ignore out-of-order older packets (unless sequence reset after respawn/rejoin)
        if (state.seq < existing.lastSeq && existing.lastSeq - state.seq < 50) return

        // Anti-teleport / large respawn snap check: if vehicle jumped > 28m (e.g. viewpoint deploy),
        // snap render pose immediately instead of sliding across mountains
        val jumpDist = hypot((pos.x - existing.renderPos.x).toDouble(), (pos.z - existing.renderPos.z).toDouble())
        if (jumpDist > 28.0) {
            existing.renderPos = pos.copyVec()
            existing.renderOri = Quat(ori.x, ori.y, ori.z, ori.w)
        }

        existing.targetPos = pos
        existing.targetOri = ori
        existing.targetVel = vel
        existing.targetAngVel = angVel
        existing.targetSteer = state.steerAngle.toFloat()
        existing.targetWheelSpin = state.wheelSpin.toFloat()
        for (i in 0..3) existing.targetComp[i] = comps[i]
        existing.braking = state.brake > 0.15
        existing.headlightsOn = state.headlightsOn
        existing.speedKmh = state.speedKmh.toFloat()
        existing.lastSeq = state.seq
        existing.lastPacketTimeMs = nowMs
    }

    /**
     * Advances all tracked remote vehicles by `dt` seconds on the render thread
     * and returns interpolated 3D renderable poses.
     */
    fun stepAndBuildRenderList(
        localUid: String,
        dt: Float,
        nowMs: Long = System.currentTimeMillis()
    ): List<InterpolatedRemoteVehicle> {
        if (tracks.isEmpty()) return emptyList()
        val result = ArrayList<InterpolatedRemoteVehicle>(tracks.size)
        val posAlpha = 1f - exp(-11.5f * dt)
        val oriAlpha = 1f - exp(-12.5f * dt)
        val ctrlAlpha = 1f - exp(-14.0f * dt)

        for ((uid, t) in tracks) {
            if (uid == localUid) continue
            val member = members[uid] ?: continue

            // Dead-reckoning prediction clamped to 280ms so momentary packet jitter stays fluid
            val ageSec = ((nowMs - t.lastPacketTimeMs).coerceAtLeast(0L) / 1000f).coerceAtMost(0.28f)
            val predX = t.targetPos.x + t.targetVel.x * ageSec
            val predY = t.targetPos.y + t.targetVel.y * ageSec * 0.55f
            val predZ = t.targetPos.z + t.targetVel.z * ageSec

            t.renderPos = Vec3(
                t.renderPos.x + (predX - t.renderPos.x) * posAlpha,
                t.renderPos.y + (predY - t.renderPos.y) * posAlpha,
                t.renderPos.z + (predZ - t.renderPos.z) * posAlpha
            )

            // Predict small yaw rotation from angular velocity then slerp cleanly
            val predOri = if (ageSec > 0.005f && abs(t.targetAngVel.y) > 0.01f) {
                val halfYaw = t.targetAngVel.y * ageSec * 0.5f
                val deltaQ = Quat(0f, kotlin.math.sin(halfYaw), 0f, kotlin.math.cos(halfYaw))
                (deltaQ * t.targetOri).normalize()
            } else {
                t.targetOri
            }
            t.renderOri = slerpQuat(t.renderOri, predOri, oriAlpha)

            t.renderSteer += (t.targetSteer - t.renderSteer) * ctrlAlpha

            // Smooth wheel rotation using ground speed so wheels keep rolling fluidly between packets
            val speedMs = sqrt(t.targetVel.x * t.targetVel.x + t.targetVel.z * t.targetVel.z)
            val spec = member.resolvedVehicle()
            if (speedMs > 0.25f) {
                val forward = t.renderOri.forward()
                val dirSign = if (t.targetVel.x * forward.x + t.targetVel.z * forward.z >= 0f) 1f else -1f
                t.renderWheelSpin += dirSign * (speedMs / spec.wheelRadius) * dt
            } else {
                t.renderWheelSpin += (t.targetWheelSpin - t.renderWheelSpin) * ctrlAlpha
            }

            for (i in 0..3) {
                t.renderComp[i] += (t.targetComp[i] - t.renderComp[i]) * ctrlAlpha
            }

            result.add(
                InterpolatedRemoteVehicle(
                    uid = uid,
                    displayName = member.displayName,
                    isHost = uid == hostUid,
                    helpRequested = member.helpRequested,
                    vehicleSpec = spec,
                    paint = member.resolvedPaint(),
                    wheelStyle = member.resolvedWheelStyle(),
                    position = t.renderPos.copyVec(),
                    orientation = Quat(t.renderOri.x, t.renderOri.y, t.renderOri.z, t.renderOri.w),
                    linearVelocity = t.targetVel.copyVec(),
                    steerAngleRad = t.renderSteer,
                    wheelSpinRad = t.renderWheelSpin,
                    wheelCompressions = t.renderComp.copyOf(),
                    braking = t.braking,
                    headlightsOn = t.headlightsOn,
                    speedKmh = t.speedKmh
                )
            )
        }
        return result
    }

    /** Authoritative Host helper: returns distance from a tracked player to a world point (x, z). */
    fun getTrackedPosition(uid: String): Vec3? = tracks[uid]?.targetPos?.copyVec()

    companion object {
        fun slerpQuat(a: Quat, b: Quat, t: Float): Quat {
            var bx = b.x; var by = b.y; var bz = b.z; var bw = b.w
            var dot = a.x * bx + a.y * by + a.z * bz + a.w * bw
            if (dot < 0f) {
                dot = -dot
                bx = -bx; by = -by; bz = -bz; bw = -bw
            }
            if (dot > 0.9995f) {
                return Quat(
                    a.x + (bx - a.x) * t,
                    a.y + (by - a.y) * t,
                    a.z + (bz - a.z) * t,
                    a.w + (bw - a.w) * t
                ).normalize()
            }
            val theta0 = kotlin.math.acos(dot.coerceIn(-1f, 1f))
            val sinTheta0 = kotlin.math.sin(theta0)
            val s0 = kotlin.math.sin((1f - t) * theta0) / sinTheta0
            val s1 = kotlin.math.sin(t * theta0) / sinTheta0
            return Quat(
                a.x * s0 + bx * s1,
                a.y * s0 + by * s1,
                a.z * s0 + bz * s1,
                a.w * s0 + bw * s1
            ).normalize()
        }
    }
}

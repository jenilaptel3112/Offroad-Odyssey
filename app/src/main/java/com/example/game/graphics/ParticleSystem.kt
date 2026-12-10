package com.example.game.graphics

import android.opengl.GLES30
import com.example.game.math.Vec3
import com.example.game.model.TerrainType
import com.example.game.physics.VehiclePhysics
import com.example.game.world.TerrainGenerator
import com.example.game.world.WaterfallSpec
import com.example.game.world.WeatherSystem
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Fixed-capacity object-pooled 3D billboard particle system (zero per-frame allocations)
 * rendering dust clouds, mud splatters, water splashes, snow spray, and diagonal rain streaks.
 */
class ParticleSystem(private val maxCapacity: Int = 460) {
    private val px = FloatArray(maxCapacity)
    private val py = FloatArray(maxCapacity)
    private val pz = FloatArray(maxCapacity)
    private val vx = FloatArray(maxCapacity)
    private val vy = FloatArray(maxCapacity)
    private val vz = FloatArray(maxCapacity)
    private val size = FloatArray(maxCapacity)
    private val life = FloatArray(maxCapacity)
    private val maxLife = FloatArray(maxCapacity)
    private val cr = FloatArray(maxCapacity)
    private val cg = FloatArray(maxCapacity)
    private val cb = FloatArray(maxCapacity)
    private val ca = FloatArray(maxCapacity)
    private val stretch = FloatArray(maxCapacity)
    private val gravity = FloatArray(maxCapacity)

    private var activeCount = 0
    val currentActiveCount: Int get() = activeCount
    private var cursor = 0
    private val scratchVehFwd = Vec3()

    // GPU buffers
    private var vao = 0
    private var quadVbo = 0
    private var instVbo = 0
    private val cpuInstArray = FloatArray(maxCapacity * 9) // pos3, size1, rgba4, stretch1
    private val cpuInstBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(maxCapacity * 9 * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()

    fun initGpu() {
        val vaoArr = IntArray(1); val vbos = IntArray(2)
        GLES30.glGenVertexArrays(1, vaoArr, 0)
        GLES30.glGenBuffers(2, vbos, 0)
        vao = vaoArr[0]; quadVbo = vbos[0]; instVbo = vbos[1]

        val quadVerts = floatArrayOf(
            -0.5f, -0.5f,
             0.5f, -0.5f,
             0.5f,  0.5f,
            -0.5f, -0.5f,
             0.5f,  0.5f,
            -0.5f,  0.5f
        )

        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
        val qb = floatArrayToBuffer(quadVerts)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, qb.capacity() * 4, qb, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 2 * 4, 0)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, maxCapacity * 9 * 4, null, GLES30.GL_DYNAMIC_DRAW)

        val stride = 9 * 4
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glVertexAttribDivisor(1, 1)

        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 4, GLES30.GL_FLOAT, false, stride, 4 * 4)
        GLES30.glVertexAttribDivisor(2, 1)

        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 1, GLES30.GL_FLOAT, false, stride, 8 * 4)
        GLES30.glVertexAttribDivisor(3, 1)

        GLES30.glBindVertexArray(0)
    }

    private fun spawn(
        x: Float, y: Float, z: Float,
        dvx: Float, dvy: Float, dvz: Float,
        s: Float, l: Float,
        r: Float, g: Float, b: Float, a: Float,
        str: Float, grav: Float,
        budget: Int
    ) {
        val cap = budget.coerceAtMost(maxCapacity)
        if (cap <= 0) return
        val idx = cursor % cap
        cursor = (cursor + 1) % cap
        px[idx] = x; py[idx] = y; pz[idx] = z
        vx[idx] = dvx; vy[idx] = dvy; vz[idx] = dvz
        size[idx] = s; life[idx] = l; maxLife[idx] = l
        cr[idx] = r; cg[idx] = g; cb[idx] = b; ca[idx] = a
        stretch[idx] = str; gravity[idx] = grav
    }

    fun update(
        dt: Float,
        vehicle: VehiclePhysics,
        camPos: Vec3,
        weather: WeatherSystem,
        maxBudget: Int,
        waterfalls: List<WaterfallSpec> = emptyList(),
        rainParticleScale: Float = 1.0f,
        waterfallMistEnabled: Boolean = true
    ) {
        val cap = maxBudget.coerceAtMost(maxCapacity)

        // 1. Emit terrain-reactive wheel particles (mud, water splash, dust, snow)
        val speed = vehicle.velocity.length()
        vehicle.orientation.forwardInto(scratchVehFwd)
        for (w in vehicle.suspension.wheels) {
            if (!w.grounded && w.waterDepth < 0.08f) continue
            val emitIntensity = (speed * 0.09f + w.slipIntensity * 1.4f)
            if (emitIntensity < 0.22f) continue

            val chance = emitIntensity * dt * 16f
            if (Random.nextFloat() < chance) {
                val jitterX = (Random.nextFloat() - 0.5f) * 0.45f
                val jitterZ = (Random.nextFloat() - 0.5f) * 0.45f
                val backScale = -(1.2f + speed * 0.25f)
                val backVelX = scratchVehFwd.x * backScale
                val backVelZ = scratchVehFwd.z * backScale

                when {
                    w.waterDepth > 0.08f || w.terrainType == TerrainType.WATER -> {
                        spawn(
                            w.worldHubPos.x + jitterX, w.contactPoint.y + 0.18f, w.worldHubPos.z + jitterZ,
                            backVelX + (Random.nextFloat() - 0.5f) * 3.2f,
                            2.4f + Random.nextFloat() * 3.1f + speed * 0.12f,
                            backVelZ + (Random.nextFloat() - 0.5f) * 3.2f,
                            0.38f + Random.nextFloat() * 0.35f,
                            0.48f + Random.nextFloat() * 0.25f,
                            0.82f, 0.93f, 0.96f, 0.78f,
                            0f, -9.8f, cap
                        )
                    }
                    w.terrainType == TerrainType.MUD -> {
                        spawn(
                            w.worldHubPos.x + jitterX, w.contactPoint.y + 0.12f, w.worldHubPos.z + jitterZ,
                            backVelX + (Random.nextFloat() - 0.5f) * 2.4f,
                            1.8f + Random.nextFloat() * 2.6f,
                            backVelZ + (Random.nextFloat() - 0.5f) * 2.4f,
                            0.32f + Random.nextFloat() * 0.28f,
                            0.55f + Random.nextFloat() * 0.3f,
                            0.27f, 0.17f, 0.10f, 0.88f,
                            0f, -11.0f, cap
                        )
                    }
                    w.terrainType == TerrainType.SNOW -> {
                        spawn(
                            w.worldHubPos.x + jitterX, w.contactPoint.y + 0.14f, w.worldHubPos.z + jitterZ,
                            backVelX * 0.7f + (Random.nextFloat() - 0.5f) * 1.8f,
                            1.2f + Random.nextFloat() * 1.8f,
                            backVelZ * 0.7f + (Random.nextFloat() - 0.5f) * 1.8f,
                            0.55f + Random.nextFloat() * 0.45f,
                            0.65f + Random.nextFloat() * 0.35f,
                            0.90f, 0.95f, 1.0f, 0.72f,
                            0f, -3.0f, cap
                        )
                    }
                    w.terrainType == TerrainType.GRAVEL || w.terrainType == TerrainType.SAND || w.terrainType == TerrainType.GRASS -> {
                        if (weather.wetness < 0.7f) {
                            val isSand = w.terrainType == TerrainType.SAND
                            spawn(
                                w.worldHubPos.x + jitterX, w.contactPoint.y + 0.18f, w.worldHubPos.z + jitterZ,
                                backVelX * 0.35f + (Random.nextFloat() - 0.5f) * 1.2f,
                                0.55f + Random.nextFloat() * 0.95f,
                                backVelZ * 0.35f + (Random.nextFloat() - 0.5f) * 1.2f,
                                0.62f + Random.nextFloat() * 0.55f,
                                0.85f + Random.nextFloat() * 0.45f,
                                if (isSand) 0.78f else 0.60f,
                                if (isSand) 0.69f else 0.54f,
                                if (isSand) 0.52f else 0.44f,
                                0.46f * (1f - weather.wetness * 0.7f),
                                0f, 0.35f, cap
                            )
                        }
                    }
                    else -> Unit
                }
            }
        }

        // 2. Emit atmospheric rain streaks around camera (scaled by environmental effects budget)
        if (weather.rainIntensity > 0.08f && rainParticleScale > 0.05f) {
            val rainSpawns = (weather.rainIntensity * 14f * rainParticleScale).toInt().coerceAtLeast(1)
            for (i in 0 until rainSpawns) {
                val rx = camPos.x + (Random.nextFloat() - 0.5f) * 32f
                val ry = camPos.y + 6f + Random.nextFloat() * 14f
                val rz = camPos.z + (Random.nextFloat() - 0.5f) * 32f
                spawn(
                    rx, ry, rz,
                    -2.0f * weather.windStrength, -24f, -1.2f * weather.windStrength,
                    0.35f, 0.72f,
                    0.78f, 0.85f, 0.92f, 0.45f * weather.rainIntensity,
                    1f, 0f, cap
                )
            }
        }

        // 2B. Emit billowing waterfall plunge-pool mist & spray clouds (environmental effect)
        if (waterfallMistEnabled && waterfalls.isNotEmpty()) {
            for (wf in waterfalls) {
                val dropH = (wf.topY - wf.bottomY).coerceAtLeast(4f)
                val arcReach = (dropH * 0.42f).coerceIn(4.2f, 8.8f)
                val fwdX = sin(wf.yawRad)
                val fwdZ = cos(wf.yawRad)
                val rightX = cos(wf.yawRad)
                val rightZ = -sin(wf.yawRad)
                val impactX = wf.topX + fwdX * (arcReach + 0.4f)
                val impactZ = wf.topZ + fwdZ * (arcReach + 0.4f)
                val dx = impactX - camPos.x
                val dz = impactZ - camPos.z
                if (dx * dx + dz * dz < 165f * 165f) {
                    val mistChance = dt * 20f
                    if (Random.nextFloat() < mistChance) {
                        val lat = (Random.nextFloat() - 0.5f) * wf.width * 1.15f
                        val fwdJitter = (Random.nextFloat() - 0.35f) * wf.plungeRadius * 0.85f
                        spawn(
                            impactX + rightX * lat + fwdX * fwdJitter,
                            TerrainGenerator.WATER_LEVEL + 0.35f + Random.nextFloat() * 1.1f,
                            impactZ + rightZ * lat + fwdZ * fwdJitter,
                            fwdX * (0.6f + Random.nextFloat() * 1.2f) + (Random.nextFloat() - 0.5f) * 0.9f,
                            1.1f + Random.nextFloat() * 1.6f,
                            fwdZ * (0.6f + Random.nextFloat() * 1.2f) + (Random.nextFloat() - 0.5f) * 0.9f,
                            1.8f + Random.nextFloat() * 2.1f,
                            1.5f + Random.nextFloat() * 1.1f,
                            0.86f, 0.94f, 0.98f, 0.34f,
                            0f, 0.18f, cap
                        )
                    }
                }
            }
        }

        // 3. Integrate alive particles & pack into GPU instance buffer
        var outCount = 0
        var ptr = 0
        for (i in 0 until cap) {
            if (life[i] <= 0f) continue
            life[i] -= dt
            if (life[i] <= 0f) continue

            vy[i] += gravity[i] * dt
            px[i] += vx[i] * dt
            py[i] += vy[i] * dt
            pz[i] += vz[i] * dt

            // Dust puffs expand as they dissipate
            val normLife = (life[i] / maxLife[i]).coerceIn(0f, 1f)
            val dynSize = if (stretch[i] < 0.5f && gravity[i] >= 0f) size[i] * (1.7f - normLife * 0.7f) else size[i]

            cpuInstArray[ptr++] = px[i]
            cpuInstArray[ptr++] = py[i]
            cpuInstArray[ptr++] = pz[i]
            cpuInstArray[ptr++] = dynSize
            cpuInstArray[ptr++] = cr[i]
            cpuInstArray[ptr++] = cg[i]
            cpuInstArray[ptr++] = cb[i]
            cpuInstArray[ptr++] = ca[i] * normLife
            cpuInstArray[ptr++] = stretch[i]
            outCount++
        }
        activeCount = outCount
    }

    fun draw(shaders: ShaderPrograms, viewProj: FloatArray, camRight: Vec3, camUp: Vec3) {
        if (activeCount <= 0 || vao == 0) return

        GLES30.glUseProgram(shaders.particleProgram)
        GLES30.glUniformMatrix4fv(shaders.locPartVp, 1, false, viewProj, 0)
        GLES30.glUniform3f(shaders.locPartRight, camRight.x, camRight.y, camRight.z)
        GLES30.glUniform3f(shaders.locPartUp, camUp.x, camUp.y, camUp.z)

        cpuInstBuffer.clear()
        cpuInstBuffer.put(cpuInstArray, 0, activeCount * 9)
        cpuInstBuffer.position(0)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, activeCount * 9 * 4, cpuInstBuffer, GLES30.GL_STREAM_DRAW)

        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)

        GLES30.glBindVertexArray(vao)
        GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLES, 0, 6, activeCount)
        GLES30.glBindVertexArray(0)

        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    fun release() {
        if (vao != 0) {
            GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
            vao = 0
        }
        val bufs = intArrayOf(quadVbo, instVbo)
        GLES30.glDeleteBuffers(bufs.size, bufs, 0)
        quadVbo = 0
        instVbo = 0
    }
}

package com.example.game.graphics

import android.opengl.GLES30
import com.example.game.math.Vec3
import com.example.game.world.BridgeSpec
import com.example.game.world.CabinSpec
import com.example.game.world.LookoutTowerSpec
import com.example.game.world.PierSpec
import com.example.game.world.PropInstance
import com.example.game.world.TerrainGenerator
import com.example.game.world.WaterfallSpec
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class GpuMesh(
    val vao: Int,
    val vbo: Int,
    val ibo: Int,
    val indexCount: Int,
    val extraVbo: Int = 0
) {
    fun draw() {
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glBindVertexArray(0)
    }

    fun drawInstanced(instanceCount: Int) {
        if (instanceCount <= 0) return
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_INT, 0, instanceCount)
        GLES30.glBindVertexArray(0)
    }

    fun release() {
        val vaos = intArrayOf(vao)
        val bufs = if (extraVbo != 0) intArrayOf(vbo, ibo, extraVbo) else intArrayOf(vbo, ibo)
        if (vao != 0) GLES30.glDeleteVertexArrays(1, vaos, 0)
        GLES30.glDeleteBuffers(bufs.size, bufs, 0)
    }
}

/**
 * Helper to accumulate solid/vehicle/architectural geometry (pos3, normal3, color3, material2 = 11 floats per vertex).
 */
class SolidMeshAccumulator {
    val verts = ArrayList<Float>(4096)
    val indices = ArrayList<Int>(4096)

    fun addVertex(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, r: Float, g: Float, b: Float, rough: Float, tag: Float): Int {
        val idx = verts.size / 11
        verts.add(x); verts.add(y); verts.add(z)
        verts.add(nx); verts.add(ny); verts.add(nz)
        verts.add(r); verts.add(g); verts.add(b)
        verts.add(rough); verts.add(tag)
        return idx
    }

    fun addBox(
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        rough: Float = 0.45f,
        tag: Float = 0f,
        taperTopX: Float = 1f,
        taperTopZ: Float = 1f,
        shearTopZ: Float = 0f
    ) {
        val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
        val tx = hx * taperTopX; val tz = hz * taperTopZ
        val p0 = Vec3(cx - hx, cy - hy, cz - hz)
        val p1 = Vec3(cx + hx, cy - hy, cz - hz)
        val p2 = Vec3(cx + hx, cy - hy, cz + hz)
        val p3 = Vec3(cx - hx, cy - hy, cz + hz)
        val p4 = Vec3(cx - tx, cy + hy, cz - tz + shearTopZ)
        val p5 = Vec3(cx + tx, cy + hy, cz - tz + shearTopZ)
        val p6 = Vec3(cx + tx, cy + hy, cz + tz + shearTopZ)
        val p7 = Vec3(cx - tx, cy + hy, cz + tz + shearTopZ)

        addQuad(p3, p2, p6, p7, r, g, b, rough, tag)
        addQuad(p1, p0, p4, p5, r, g, b, rough, tag)
        addQuad(p2, p1, p5, p6, r, g, b, rough, tag)
        addQuad(p0, p3, p7, p4, r, g, b, rough, tag)
        addQuad(p7, p6, p5, p4, r, g, b, rough, tag)
        addQuad(p0, p1, p2, p3, r, g, b, rough, tag)
    }

    fun addTransformedBox(
        ox: Float, oy: Float, oz: Float,
        yawRad: Float,
        lx: Float, ly: Float, lz: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        rough: Float = 0.72f,
        tag: Float = 0f,
        taperTopX: Float = 1f,
        taperTopZ: Float = 1f
    ) {
        val cosY = cos(yawRad)
        val sinY = sin(yawRad)
        fun xform(x: Float, y: Float, z: Float): Vec3 = Vec3(
            ox + x * cosY - z * sinY,
            oy + y,
            oz + x * sinY + z * cosY
        )
        val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
        val tx = hx * taperTopX; val tz = hz * taperTopZ
        val p0 = xform(lx - hx, ly - hy, lz - hz)
        val p1 = xform(lx + hx, ly - hy, lz - hz)
        val p2 = xform(lx + hx, ly - hy, lz + hz)
        val p3 = xform(lx - hx, ly - hy, lz + hz)
        val p4 = xform(lx - tx, ly + hy, lz - tz)
        val p5 = xform(lx + tx, ly + hy, lz - tz)
        val p6 = xform(lx + tx, ly + hy, lz + tz)
        val p7 = xform(lx - tx, ly + hy, lz + tz)

        addQuad(p3, p2, p6, p7, r, g, b, rough, tag)
        addQuad(p1, p0, p4, p5, r, g, b, rough, tag)
        addQuad(p2, p1, p5, p6, r, g, b, rough, tag)
        addQuad(p0, p3, p7, p4, r, g, b, rough, tag)
        addQuad(p7, p6, p5, p4, r, g, b, rough, tag)
        addQuad(p0, p1, p2, p3, r, g, b, rough, tag)
    }

    fun addQuad(a: Vec3, b: Vec3, c: Vec3, d: Vec3, r: Float, g: Float, bl: Float, rough: Float, tag: Float) {
        val n = (b - a).cross(d - a).normalized()
        val i0 = addVertex(a.x, a.y, a.z, n.x, n.y, n.z, r, g, bl, rough, tag)
        val i1 = addVertex(b.x, b.y, b.z, n.x, n.y, n.z, r, g, bl, rough, tag)
        val i2 = addVertex(c.x, c.y, c.z, n.x, n.y, n.z, r, g, bl, rough, tag)
        val i3 = addVertex(d.x, d.y, d.z, n.x, n.y, n.z, r, g, bl, rough, tag)
        indices.add(i0); indices.add(i1); indices.add(i2)
        indices.add(i0); indices.add(i2); indices.add(i3)
    }

    fun addCylinderX(
        cx: Float, cy: Float, cz: Float,
        radius: Float, width: Float, segments: Int,
        r: Float, g: Float, b: Float, rough: Float, tag: Float,
        bevelRatio: Float = 0.0f
    ) {
        val hw = width * 0.5f
        val innerR = radius * (1f - bevelRatio)
        val rings = if (bevelRatio > 0.01f) {
            listOf(
                Pair(-hw, innerR),
                Pair(-hw * 0.80f, radius),
                Pair(hw * 0.80f, radius),
                Pair(hw, innerR)
            )
        } else {
            listOf(Pair(-hw, radius), Pair(hw, radius))
        }

        val ringStarts = IntArray(rings.size)
        for (ri in rings.indices) {
            ringStarts[ri] = verts.size / 11
            val (rx, rad) = rings[ri]
            for (s in 0 until segments) {
                val ang = (s.toFloat() / segments) * (2f * PI.toFloat())
                val ny = cos(ang); val nz = sin(ang)
                addVertex(cx + rx, cy + ny * rad, cz + nz * rad, 0f, ny, nz, r, g, b, rough, tag)
            }
        }
        for (ri in 0 until rings.size - 1) {
            val s0 = ringStarts[ri]
            val s1 = ringStarts[ri + 1]
            for (s in 0 until segments) {
                val sn = (s + 1) % segments
                indices.add(s0 + s); indices.add(s1 + s); indices.add(s1 + sn)
                indices.add(s0 + s); indices.add(s1 + sn); indices.add(s0 + sn)
            }
        }
        val leftCenter = addVertex(cx - hw, cy, cz, -1f, 0f, 0f, r * 0.85f, g * 0.85f, b * 0.85f, rough, tag)
        val rightCenter = addVertex(cx + hw, cy, cz, 1f, 0f, 0f, r * 0.85f, g * 0.85f, b * 0.85f, rough, tag)
        val capLStart = verts.size / 11
        for (s in 0 until segments) {
            val ang = (s.toFloat() / segments) * (2f * PI.toFloat())
            addVertex(cx - hw, cy + cos(ang) * innerR, cz + sin(ang) * innerR, -1f, 0f, 0f, r * 0.85f, g * 0.85f, b * 0.85f, rough, tag)
        }
        val capRStart = verts.size / 11
        for (s in 0 until segments) {
            val ang = (s.toFloat() / segments) * (2f * PI.toFloat())
            addVertex(cx + hw, cy + cos(ang) * innerR, cz + sin(ang) * innerR, 1f, 0f, 0f, r * 0.85f, g * 0.85f, b * 0.85f, rough, tag)
        }
        for (s in 0 until segments) {
            val sn = (s + 1) % segments
            indices.add(leftCenter); indices.add(capLStart + sn); indices.add(capLStart + s)
            indices.add(rightCenter); indices.add(capRStart + s); indices.add(capRStart + sn)
        }
    }

    fun addCylinderY(
        cx: Float, cyBottom: Float, cz: Float,
        radiusBottom: Float, radiusTop: Float, height: Float, segments: Int,
        r: Float, g: Float, b: Float, rough: Float, tag: Float
    ) {
        val baseIdx = verts.size / 11
        for (s in 0 until segments) {
            val ang = (s.toFloat() / segments) * (2f * PI.toFloat())
            val nx = cos(ang); val nz = sin(ang)
            addVertex(cx + nx * radiusBottom, cyBottom, cz + nz * radiusBottom, nx, 0.2f, nz, r, g, b, rough, tag)
            addVertex(cx + nx * radiusTop, cyBottom + height, cz + nz * radiusTop, nx, 0.2f, nz, r, g, b, rough, tag)
        }
        for (s in 0 until segments) {
            val sn = (s + 1) % segments
            val i0 = baseIdx + s * 2
            val i1 = baseIdx + sn * 2
            indices.add(i0); indices.add(i1); indices.add(i1 + 1)
            indices.add(i0); indices.add(i1 + 1); indices.add(i0 + 1)
        }
    }

    fun addCylinderZ(
        cx: Float, cy: Float, cz: Float,
        radius: Float, depth: Float, segments: Int,
        r: Float, g: Float, b: Float, rough: Float, tag: Float
    ) {
        val hd = depth * 0.5f
        val baseIdx = verts.size / 11
        for (s in 0 until segments) {
            val ang = (s.toFloat() / segments) * (2f * PI.toFloat())
            val nx = cos(ang); val ny = sin(ang)
            addVertex(cx + nx * radius, cy + ny * radius, cz - hd, nx, ny, 0f, r, g, b, rough, tag)
            addVertex(cx + nx * radius, cy + ny * radius, cz + hd, nx, ny, 0f, r, g, b, rough, tag)
        }
        for (s in 0 until segments) {
            val sn = (s + 1) % segments
            val i0 = baseIdx + s * 2
            val i1 = baseIdx + sn * 2
            indices.add(i0); indices.add(i1 + 1); indices.add(i1)
            indices.add(i0); indices.add(i0 + 1); indices.add(i1 + 1)
        }
        // Front & back circular caps
        val frontCenter = addVertex(cx, cy, cz + hd, 0f, 0f, 1f, r, g, b, rough, tag)
        val frontStart = verts.size / 11
        for (s in 0 until segments) {
            val ang = (s.toFloat() / segments) * (2f * PI.toFloat())
            addVertex(cx + cos(ang) * radius, cy + sin(ang) * radius, cz + hd, 0f, 0f, 1f, r, g, b, rough, tag)
        }
        val backCenter = addVertex(cx, cy, cz - hd, 0f, 0f, -1f, r * 0.85f, g * 0.85f, b * 0.85f, rough, tag)
        val backStart = verts.size / 11
        for (s in 0 until segments) {
            val ang = (s.toFloat() / segments) * (2f * PI.toFloat())
            addVertex(cx + cos(ang) * radius, cy + sin(ang) * radius, cz - hd, 0f, 0f, -1f, r * 0.85f, g * 0.85f, b * 0.85f, rough, tag)
        }
        for (s in 0 until segments) {
            val sn = (s + 1) % segments
            indices.add(frontCenter); indices.add(frontStart + s); indices.add(frontStart + sn)
            indices.add(backCenter); indices.add(backStart + sn); indices.add(backStart + s)
        }
    }

    fun upload(): GpuMesh {
        val vaoArr = IntArray(1); GLES30.glGenVertexArrays(1, vaoArr, 0)
        val vboArr = IntArray(1); GLES30.glGenBuffers(1, vboArr, 0)
        val iboArr = IntArray(1); GLES30.glGenBuffers(1, iboArr, 0)

        GLES30.glBindVertexArray(vaoArr[0])
        val vBuf = floatArrayToBuffer(verts.toFloatArray())
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboArr[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vBuf.capacity() * 4, vBuf, GLES30.GL_STATIC_DRAW)

        val iBuf = intArrayToBuffer(indices.toIntArray())
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, iboArr[0])
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, iBuf.capacity() * 4, iBuf, GLES30.GL_STATIC_DRAW)

        val stride = 11 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 3, GLES30.GL_FLOAT, false, stride, 6 * 4)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 2, GLES30.GL_FLOAT, false, stride, 9 * 4)

        GLES30.glBindVertexArray(0)
        return GpuMesh(vaoArr[0], vboArr[0], iboArr[0], indices.size)
    }
}

/**
 * Upgraded procedural 3D asset builder replacing all simple placeholder primitives with
 * richly sculpted alpine spruces, golden-green birches, arching ferns, wildflower grass,
 * river cattails, mossy boulders, fallen logs, timber truss bridges, stone cairn kiosks,
 * and glowing alpine ranger cabins.
 */
object MeshBuilder {
    fun buildSkyDome(): GpuMesh {
        val rings = 16
        val sectors = 28
        val verts = ArrayList<Float>()
        val inds = ArrayList<Int>()
        for (r in 0..rings) {
            val phi = (r.toFloat() / rings) * (PI.toFloat() * 0.64f) - 0.14f
            val y = sin(phi)
            val rad = cos(phi)
            for (s in 0..sectors) {
                val theta = (s.toFloat() / sectors) * (2f * PI.toFloat())
                verts.add(cos(theta) * rad)
                verts.add(y)
                verts.add(sin(theta) * rad)
            }
        }
        val row = sectors + 1
        for (r in 0 until rings) {
            for (s in 0 until sectors) {
                val a = r * row + s
                val b = a + 1
                val c = (r + 1) * row + s
                val d = c + 1
                inds.add(a); inds.add(c); inds.add(b)
                inds.add(b); inds.add(c); inds.add(d)
            }
        }
        val vao = IntArray(1); val vbo = IntArray(1); val ibo = IntArray(1)
        GLES30.glGenVertexArrays(1, vao, 0)
        GLES30.glGenBuffers(1, vbo, 0)
        GLES30.glGenBuffers(1, ibo, 0)
        GLES30.glBindVertexArray(vao[0])
        val vb = floatArrayToBuffer(verts.toFloatArray())
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vb.capacity() * 4, vb, GLES30.GL_STATIC_DRAW)
        val ib = intArrayToBuffer(inds.toIntArray())
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo[0])
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, ib.capacity() * 4, ib, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 3 * 4, 0)
        GLES30.glBindVertexArray(0)
        return GpuMesh(vao[0], vbo[0], ibo[0], inds.size)
    }

    /**
     * Multi-layered 360-degree distant alpine mountain panorama ringing Green Valley (195m..460m).
     * Three overlapping undulating ridge silhouettes with smooth analytical normals & snow streaks
     * create vast Firewatch / alpine horizon depth in a single static GPU draw call.
     */
    fun buildDistantMountainsMesh(): GpuMesh {
        val verts = ArrayList<Float>(12000)
        val inds = ArrayList<Int>(18000)

        data class RidgeLayer(
            val innerR: Float,
            val peakR: Float,
            val outerR: Float,
            val baseY: Float,
            val minPeakH: Float,
            val maxPeakH: Float,
            val layerDepth: Float,
            val phase: Float,
            val freqA: Float,
            val freqB: Float
        )

        val layers = listOf(
            // Inner forested foothill ring blending seamlessly beyond playable 190m valley edge
            RidgeLayer(186f, 232f, 275f, -6f, 28f, 68f, 0.05f, 0.4f, 5f, 11f),
            // Mid alpine mountain range with dramatic sculpted glacial peaks
            RidgeLayer(248f, 320f, 385f, -10f, 52f, 118f, 0.52f, 1.9f, 4f, 9f),
            // Towering far distant mountain silhouettes melting softly into horizon sky
            RidgeLayer(335f, 425f, 478f, -14f, 78f, 162f, 1.00f, 3.6f, 3f, 7f)
        )

        val sectors = 96
        val rings = 5 // 0=inner base, 1=lower slope, 2=ridge crest, 3=back shoulder, 4=outer skirt

        for (layer in layers) {
            val baseVertex = verts.size / 9
            val ringRadii = floatArrayOf(
                layer.innerR,
                layer.innerR + (layer.peakR - layer.innerR) * 0.52f,
                layer.peakR,
                layer.peakR + (layer.outerR - layer.peakR) * 0.55f,
                layer.outerR
            )

            fun samplePeakHeight(theta: Float): Float {
                val w1 = sin(theta * layer.freqA + layer.phase) * 0.5f + 0.5f
                val w2 = cos(theta * layer.freqB - layer.phase * 1.4f) * 0.5f + 0.5f
                val w3 = sin(theta * (layer.freqB + 6f) + layer.phase * 2.1f) * 0.5f + 0.5f
                // Sculpted alpine peak profile with organic saddles & bold summits
                val ridge = (w1 * 0.50f + w2 * 0.34f + w3 * 0.16f)
                val peaked = ridge * 0.65f + (ridge * ridge) * 0.35f
                return layer.minPeakH + peaked * (layer.maxPeakH - layer.minPeakH)
            }

            for (ri in 0 until rings) {
                val rBase = ringRadii[ri]
                val profileT = when (ri) {
                    0 -> 0.0f
                    1 -> 0.50f
                    2 -> 1.0f
                    3 -> 0.45f
                    else -> 0.0f
                }
                for (si in 0..sectors) {
                    val theta = (si.toFloat() / sectors) * (2f * PI.toFloat())
                    val peakH = samplePeakHeight(theta)
                    val peakHPrev = samplePeakHeight(theta - 0.045f)
                    val peakHNext = samplePeakHeight(theta + 0.045f)

                    // Subtle radial ridge meander so mountain bases curve organically
                    val radMeander = sin(theta * (layer.freqA + 2f) + layer.phase) * 14f * profileT
                    val r = rBase + radMeander
                    val x = cos(theta) * r
                    val z = sin(theta) * r
                    val y = layer.baseY + peakH * profileT

                    // Analytical smooth slope normal pointing inward toward valley & upward
                    val radialSlope = when (ri) {
                        0, 1 -> peakH / (layer.peakR - layer.innerR).coerceAtLeast(10f)
                        2 -> 0.18f
                        else -> -peakH / (layer.outerR - layer.peakR).coerceAtLeast(10f)
                    }
                    val tangSlope = (peakHNext - peakHPrev) / (r * 0.09f) * profileT
                    val inX = -cos(theta); val inZ = -sin(theta)
                    val tanX = -sin(theta); val tanZ = cos(theta)
                    val n = Vec3(
                        inX * radialSlope - tanX * tangSlope,
                        1.0f,
                        inZ * radialSlope - tanZ * tangSlope
                    ).normalized()

                    val snowStreak = (sin(theta * 17f + layer.phase * 3f) * 0.5f + 0.5f) * profileT
                    verts.add(x); verts.add(y); verts.add(z)
                    verts.add(n.x); verts.add(n.y); verts.add(n.z)
                    verts.add(profileT); verts.add(layer.layerDepth); verts.add(snowStreak)
                }
            }

            val row = sectors + 1
            for (ri in 0 until rings - 1) {
                for (si in 0 until sectors) {
                    val i00 = baseVertex + ri * row + si
                    val i10 = i00 + 1
                    val i01 = i00 + row
                    val i11 = i01 + 1
                    inds.add(i00); inds.add(i10); inds.add(i01)
                    inds.add(i10); inds.add(i11); inds.add(i01)
                }
            }
        }

        val vao = IntArray(1); val vbo = IntArray(1); val ibo = IntArray(1)
        GLES30.glGenVertexArrays(1, vao, 0)
        GLES30.glGenBuffers(1, vbo, 0)
        GLES30.glGenBuffers(1, ibo, 0)
        GLES30.glBindVertexArray(vao[0])
        val vb = floatArrayToBuffer(verts.toFloatArray())
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vb.capacity() * 4, vb, GLES30.GL_STATIC_DRAW)
        val ib = intArrayToBuffer(inds.toIntArray())
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo[0])
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, ib.capacity() * 4, ib, GLES30.GL_STATIC_DRAW)

        val byteStride = 9 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, byteStride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, byteStride, 3 * 4)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 3, GLES30.GL_FLOAT, false, byteStride, 6 * 4)
        GLES30.glBindVertexArray(0)
        return GpuMesh(vao[0], vbo[0], ibo[0], inds.size)
    }

    fun buildTerrainMesh(terrain: TerrainGenerator): GpuMesh {
        val res = TerrainGenerator.GRID_RES
        val half = TerrainGenerator.WORLD_HALF_SIZE
        val step = (half * 2f) / res
        val vertCount = (res + 1) * (res + 1)
        val verts = FloatArray(vertCount * 12)
        var ptr = 0
        for (gz in 0..res) {
            val z = -half + gz * step
            for (gx in 0..res) {
                val x = -half + gx * step
                val h = terrain.getGridHeight(gx, gz)
                val n = terrain.getGridNormal(gx, gz)
                val bw = terrain.computeBiomeWeights(x, z, h, n.y)
                verts[ptr++] = x; verts[ptr++] = h; verts[ptr++] = z
                verts[ptr++] = n.x; verts[ptr++] = n.y; verts[ptr++] = n.z
                verts[ptr++] = bw[0]; verts[ptr++] = bw[1]; verts[ptr++] = bw[2]; verts[ptr++] = bw[3]
                verts[ptr++] = bw[4]; verts[ptr++] = bw[5]
            }
        }
        val inds = IntArray(res * res * 6)
        var ip = 0
        val stride = res + 1
        for (gz in 0 until res) {
            for (gx in 0 until res) {
                val i00 = gz * stride + gx
                val i10 = i00 + 1
                val i01 = i00 + stride
                val i11 = i01 + 1
                inds[ip++] = i00; inds[ip++] = i01; inds[ip++] = i10
                inds[ip++] = i10; inds[ip++] = i01; inds[ip++] = i11
            }
        }
        val vao = IntArray(1); val vbo = IntArray(1); val ibo = IntArray(1)
        GLES30.glGenVertexArrays(1, vao, 0)
        GLES30.glGenBuffers(1, vbo, 0)
        GLES30.glGenBuffers(1, ibo, 0)
        GLES30.glBindVertexArray(vao[0])
        val vb = floatArrayToBuffer(verts)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vb.capacity() * 4, vb, GLES30.GL_STATIC_DRAW)
        val ib = intArrayToBuffer(inds)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo[0])
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, ib.capacity() * 4, ib, GLES30.GL_STATIC_DRAW)

        val byteStride = 12 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, byteStride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, byteStride, 3 * 4)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 4, GLES30.GL_FLOAT, false, byteStride, 6 * 4)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 2, GLES30.GL_FLOAT, false, byteStride, 10 * 4)
        GLES30.glBindVertexArray(0)
        return GpuMesh(vao[0], vbo[0], ibo[0], inds.size)
    }

    /**
     * Sparse wet-only water mesh carrying exact per-vertex riverbed depth.
     * Skips dry highland terrain quads (where all 4 corners lie above WATER_LEVEL + 0.70m),
     * cutting ~70-75% of invisible underground water triangles and wasted alpha-blend overdraw!
     */
    fun countWetWaterTriangles(terrain: TerrainGenerator, res: Int = 80): Int {
        val half = TerrainGenerator.WORLD_HALF_SIZE
        val step = (half * 2f) / res
        val stride = res + 1
        val bed = FloatArray(stride * stride)
        for (gz in 0..res) {
            val z = -half + gz * step
            for (gx in 0..res) {
                val x = -half + gx * step
                bed[gz * stride + gx] = terrain.sampleTerrainHeight(x, z)
            }
        }
        val thresh = TerrainGenerator.WATER_LEVEL + 0.70f
        var tris = 0
        for (gz in 0 until res) {
            for (gx in 0 until res) {
                val i00 = gz * stride + gx
                if (bed[i00] < thresh || bed[i00 + 1] < thresh || bed[i00 + stride] < thresh || bed[i00 + stride + 1] < thresh) {
                    tris += 2
                }
            }
        }
        return tris
    }

    fun buildWaterPlane(terrain: TerrainGenerator): GpuMesh {
        val res = 80
        val half = TerrainGenerator.WORLD_HALF_SIZE
        val step = (half * 2f) / res
        val stride = res + 1
        val bed = FloatArray(stride * stride)
        val verts = FloatArray(stride * stride * 4) // x, y, z, depth
        var p = 0
        for (gz in 0..res) {
            val z = -half + gz * step
            for (gx in 0..res) {
                val x = -half + gx * step
                val bedY = terrain.sampleTerrainHeight(x, z)
                bed[gz * stride + gx] = bedY
                val depth = (TerrainGenerator.WATER_LEVEL - bedY).coerceAtLeast(0f)
                verts[p++] = x
                verts[p++] = TerrainGenerator.WATER_LEVEL
                verts[p++] = z
                verts[p++] = depth
            }
        }
        val wetThresh = TerrainGenerator.WATER_LEVEL + 0.70f
        val indsList = ArrayList<Int>(res * res * 2)
        for (gz in 0 until res) {
            for (gx in 0 until res) {
                val i00 = gz * stride + gx
                val i10 = i00 + 1
                val i01 = i00 + stride
                val i11 = i01 + 1
                // Only emit water quads where riverbed approaches or dips below water level
                if (bed[i00] < wetThresh || bed[i10] < wetThresh || bed[i01] < wetThresh || bed[i11] < wetThresh) {
                    indsList.add(i00); indsList.add(i01); indsList.add(i10)
                    indsList.add(i10); indsList.add(i01); indsList.add(i11)
                }
            }
        }
        val inds = indsList.toIntArray()
        val vao = IntArray(1); val vbo = IntArray(1); val ibo = IntArray(1)
        GLES30.glGenVertexArrays(1, vao, 0)
        GLES30.glGenBuffers(1, vbo, 0)
        GLES30.glGenBuffers(1, ibo, 0)
        GLES30.glBindVertexArray(vao[0])
        val vb = floatArrayToBuffer(verts)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vb.capacity() * 4, vb, GLES30.GL_STATIC_DRAW)
        val ib = intArrayToBuffer(inds)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo[0])
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, ib.capacity() * 4, ib, GLES30.GL_STATIC_DRAW)
        val byteStride = 4 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, byteStride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 1, GLES30.GL_FLOAT, false, byteStride, 3 * 4)
        GLES30.glBindVertexArray(0)
        return GpuMesh(vao[0], vbo[0], ibo[0], inds.size)
    }

    /**
     * 3-Tier Stylized Alpine Spruce / Golden Larch Spire:
     * - LOD0: Tall graceful 6-tier feathery spire silhouette (~160 tris) for close-up beauty
     * - LOD1: Streamlined 3-tier spire (~46 tris, ~71% fewer tris) for mid-distance forests & shadows
     * - LOD2: Ultra-light 2-tier 18-tri distant forest spire for far alpine ridges & valley panoramas!
     */
    fun buildPineLodBatch(instances: List<PropInstance>): InstancedLodBatch {
        // LOD0: Tall graceful 6-tier feathery spire silhouette
        val verts0 = ArrayList<Float>()
        val inds0 = ArrayList<Int>()
        addTaperedTrunk(verts0, inds0, 0f, 0f, 0f, 0.32f, 0.08f, 7.8f, 6, 0.21f, 0.13f, 0.075f)
        val tiers = arrayOf(
            // cy, rOuter, rTop, height, phase — slender upward-sweeping alpine taper!
            floatArrayOf(1.15f, 1.98f, 0.30f, 2.55f, 0.00f),
            floatArrayOf(2.85f, 1.76f, 0.25f, 2.45f, 0.52f),
            floatArrayOf(4.55f, 1.44f, 0.20f, 2.35f, 1.04f),
            floatArrayOf(6.20f, 1.10f, 0.14f, 2.25f, 1.56f),
            floatArrayOf(7.80f, 0.74f, 0.08f, 2.10f, 2.08f),
            floatArrayOf(9.25f, 0.40f, 0.01f, 1.95f, 2.60f)
        )
        for ((idx, t) in tiers.withIndex()) {
            val shade = 0.74f + idx * 0.095f
            addJaggedBoughSkirt(
                verts0, inds0,
                cy = t[0], rOuter = t[1], rTop = t[2], height = t[3], phase = t[4],
                points = 12,
                cr = 0.055f * shade, cg = 0.195f * shade, cb = 0.115f * shade
            )
        }

        // LOD1: Streamlined 3-tier slender spire (~71% fewer triangles) for mid-range & shadows
        val verts1 = ArrayList<Float>()
        val inds1 = ArrayList<Int>()
        addTaperedTrunk(verts1, inds1, 0f, 0f, 0f, 0.26f, 0.10f, 4.4f, 4, 0.20f, 0.12f, 0.07f)
        val lod1Tiers = arrayOf(
            floatArrayOf(1.15f, 1.96f, 0.34f, 3.85f, 0.0f),
            floatArrayOf(4.35f, 1.40f, 0.20f, 3.70f, 0.62f),
            floatArrayOf(7.45f, 0.76f, 0.01f, 3.65f, 1.24f)
        )
        for ((idx, t) in lod1Tiers.withIndex()) {
            val shade = 0.78f + idx * 0.16f
            addJaggedBoughSkirt(
                verts1, inds1,
                cy = t[0], rOuter = t[1], rTop = t[2], height = t[3], phase = t[4],
                points = 6,
                cr = 0.055f * shade, cg = 0.195f * shade, cb = 0.115f * shade
            )
        }

        // LOD2: Ultra-light 2-tier 4-sided spire (~88% fewer triangles!) preserves dense distant alpine silhouettes
        val verts2 = ArrayList<Float>()
        val inds2 = ArrayList<Int>()
        addTaperedTrunk(verts2, inds2, 0f, 0f, 0f, 0.24f, 0.12f, 1.9f, 3, 0.20f, 0.12f, 0.07f)
        addJaggedBoughSkirt(verts2, inds2, 1.20f, 1.92f, 0.44f, 5.10f, 0.0f, 4, 0.048f, 0.175f, 0.102f)
        addJaggedBoughSkirt(verts2, inds2, 5.45f, 1.12f, 0.01f, 5.65f, 0.78f, 4, 0.064f, 0.228f, 0.132f)

        val mesh0 = uploadStreamingInstancedMesh(verts0, inds0, instances.size)
        val mesh1 = uploadStreamingInstancedMesh(verts1, inds1, instances.size)
        val mesh2 = uploadStreamingInstancedMesh(verts2, inds2, instances.size)
        return InstancedLodBatch(instances, mesh0, mesh1, mesh2, boundingRadius = 4.6f)
    }

    /** Multi-branched Valley Birch / Aspen (LOD0) + streamlined 2-cluster LOD1 batch */
    fun buildBirchLodBatch(instances: List<PropInstance>): InstancedLodBatch {
        val verts0 = ArrayList<Float>()
        val inds0 = ArrayList<Int>()
        addTaperedTrunk(verts0, inds0, 0f, 0f, 0f, 0.26f, 0.15f, 3.6f, 7, 0.64f, 0.60f, 0.54f)
        addAngledBranch(verts0, inds0, 0f, 2.6f, 0f, 0.85f, 4.4f, 0.45f, 0.11f, 0.05f, 0.60f, 0.56f, 0.50f)
        addAngledBranch(verts0, inds0, 0f, 2.9f, 0f, -0.78f, 4.7f, -0.52f, 0.10f, 0.05f, 0.60f, 0.56f, 0.50f)
        addAngledBranch(verts0, inds0, 0f, 3.1f, 0f, 0.22f, 5.1f, -0.75f, 0.09f, 0.04f, 0.58f, 0.54f, 0.48f)

        addOrganicCanopyBlob(verts0, inds0, 0.0f, 5.2f, 0.0f, 1.55f, 1.35f, 1.50f, 0.14f, 0.34f, 0.09f)
        addOrganicCanopyBlob(verts0, inds0, 1.05f, 4.6f, 0.65f, 1.18f, 1.02f, 1.15f, 0.17f, 0.38f, 0.10f)
        addOrganicCanopyBlob(verts0, inds0, -0.95f, 4.8f, -0.55f, 1.24f, 1.08f, 1.18f, 0.12f, 0.31f, 0.08f)
        addOrganicCanopyBlob(verts0, inds0, 0.35f, 5.8f, -0.78f, 1.12f, 1.00f, 1.08f, 0.19f, 0.40f, 0.11f)
        addOrganicCanopyBlob(verts0, inds0, -0.55f, 4.3f, 0.82f, 1.05f, 0.90f, 1.02f, 0.13f, 0.32f, 0.08f)
        addOrganicCanopyBlob(verts0, inds0, 0.08f, 6.35f, 0.12f, 0.96f, 0.86f, 0.94f, 0.21f, 0.43f, 0.11f)

        // LOD1: Compact trunk + 2 merged canopy crowns (~68% fewer triangles)
        val verts1 = ArrayList<Float>()
        val inds1 = ArrayList<Int>()
        addTaperedTrunk(verts1, inds1, 0f, 0f, 0f, 0.26f, 0.14f, 4.1f, 5, 0.64f, 0.60f, 0.54f)
        addOrganicCanopyBlob(verts1, inds1, 0.05f, 5.0f, 0.05f, 2.05f, 1.65f, 1.95f, 0.15f, 0.36f, 0.09f)
        addOrganicCanopyBlob(verts1, inds1, 0.08f, 6.25f, -0.10f, 1.28f, 1.10f, 1.25f, 0.20f, 0.41f, 0.11f)

        val mesh0 = uploadStreamingInstancedMesh(verts0, inds0, instances.size)
        val mesh1 = uploadStreamingInstancedMesh(verts1, inds1, instances.size)
        return InstancedLodBatch(instances, mesh0, mesh1, boundingRadius = 3.8f)
    }

    /** Multi-cluster woodland berry shrub with frustum-culled streaming instancing */
    fun buildBushLodBatch(instances: List<PropInstance>): InstancedLodBatch {
        val verts = ArrayList<Float>()
        val inds = ArrayList<Int>()
        addOrganicCanopyBlob(verts, inds, 0f, 0.52f, 0f, 0.92f, 0.64f, 0.88f, 0.08f, 0.22f, 0.07f)
        addOrganicCanopyBlob(verts, inds, 0.52f, 0.38f, 0.30f, 0.62f, 0.48f, 0.58f, 0.11f, 0.27f, 0.08f)
        addOrganicCanopyBlob(verts, inds, -0.44f, 0.36f, -0.28f, 0.58f, 0.46f, 0.56f, 0.07f, 0.19f, 0.06f)
        addOrganicCanopyBlob(verts, inds, -0.18f, 0.68f, 0.32f, 0.52f, 0.40f, 0.50f, 0.13f, 0.30f, 0.09f)
        return InstancedLodBatch(instances, uploadStreamingInstancedMesh(verts, inds, instances.size), boundingRadius = 1.6f)
    }

    /** Arching 7-frond woodland fern cluster with frustum-culled streaming instancing */
    fun buildFernLodBatch(instances: List<PropInstance>): InstancedLodBatch {
        val verts = ArrayList<Float>()
        val inds = ArrayList<Int>()
        val frondCount = 7
        for (i in 0 until frondCount) {
            val ang = (i.toFloat() / frondCount) * (2f * PI.toFloat()) + (i % 2) * 0.18f
            val dx = cos(ang); val dz = sin(ang)
            val px = -dz; val pz = dx
            val len = 0.88f + (i % 3) * 0.14f
            val archH = 0.42f + (i % 2) * 0.12f

            val pts = arrayOf(
                Triple(0.05f, 0.04f, 0.06f),
                Triple(len * 0.42f, archH * 0.92f, 0.19f),
                Triple(len * 0.80f, archH * 0.96f, 0.13f),
                Triple(len, archH * 0.62f, 0.01f)
            )
            val base = verts.size / 9
            for (si in pts.indices) {
                val (dist, h, halfW) = pts[si]
                val shade = 0.72f + si * 0.16f
                val r = 0.08f * shade; val g = 0.25f * shade; val b = 0.07f * shade
                val cx = dx * dist; val cz = dz * dist
                verts.add(cx - px * halfW); verts.add(h); verts.add(cz - pz * halfW)
                verts.add(0f); verts.add(1f); verts.add(0f)
                verts.add(r); verts.add(g); verts.add(b)

                verts.add(cx + px * halfW); verts.add(h); verts.add(cz + pz * halfW)
                verts.add(0f); verts.add(1f); verts.add(0f)
                verts.add(r); verts.add(g); verts.add(b)
            }
            for (si in 0 until 3) {
                val b0 = base + si * 2
                val b1 = b0 + 2
                inds.add(b0); inds.add(b0 + 1); inds.add(b1)
                inds.add(b0 + 1); inds.add(b1 + 1); inds.add(b1)
            }
        }
        return InstancedLodBatch(instances, uploadStreamingInstancedMesh(verts, inds, instances.size), boundingRadius = 1.4f)
    }

    /**
     * 3-Tier Lush Painterly Meadow Grass Cluster:
     * - LOD0: 7 wide gracefully arching blades (21 tris) for plush foreground meadows
     * - LOD1: 3 arching blades (9 tris) for mid-distance golden hills
     * - LOD2: 2 crossed stylized tufts (4 tris) for distant backlit meadow silhouettes!
     */
    fun buildGrassLodBatch(instances: List<PropInstance>): InstancedLodBatch {
        fun buildCluster(blades: Int, widthBoost: Float, simpleSingleTri: Boolean): Pair<ArrayList<Float>, ArrayList<Int>> {
            val verts = ArrayList<Float>()
            val inds = ArrayList<Int>()
            for (i in 0 until blades) {
                val frac = i.toFloat() / blades
                val ang = frac * (2f * PI.toFloat()) + (i % 3) * 0.23f
                val dx = cos(ang); val dz = sin(ang)
                val ringDist = if (i % 3 == 0) 0.15f else 0.44f + (i % 2) * 0.24f
                val ox = dx * ringDist
                val oz = dz * ringDist
                val h = 0.64f + (i % 4) * 0.14f
                val lean = 0.26f + (i % 3) * 0.09f
                val halfW = (0.108f + (i % 2) * 0.028f) * widthBoost
                val base = verts.size / 9
                val px = -dz * halfW; val pz = dx * halfW

                val nx = dx * 0.28f; val ny = 0.92f; val nz = dz * 0.28f
                val nLen = sqrt(nx * nx + ny * ny + nz * nz)
                val rnx = nx / nLen; val rny = ny / nLen; val rnz = nz / nLen

                if (simpleSingleTri) {
                    // Ultra-fast 1-triangle stylized tapered blade for far LOD2!
                    verts.add(ox - px); verts.add(0f); verts.add(oz - pz)
                    verts.add(rnx); verts.add(rny); verts.add(rnz)
                    verts.add(0.45f); verts.add(0.32f); verts.add(0.08f)

                    verts.add(ox + px); verts.add(0f); verts.add(oz + pz)
                    verts.add(rnx); verts.add(rny); verts.add(rnz)
                    verts.add(0.45f); verts.add(0.32f); verts.add(0.08f)

                    verts.add(ox + dx * lean); verts.add(h); verts.add(oz + dz * lean)
                    verts.add(rnx); verts.add(rny); verts.add(rnz)
                    verts.add(0.95f); verts.add(0.74f); verts.add(0.18f)

                    inds.add(base); inds.add(base + 1); inds.add(base + 2)
                } else {
                    // Curved 2-segment arching blade (3 tris)
                    verts.add(ox - px); verts.add(0f); verts.add(oz - pz)
                    verts.add(rnx); verts.add(rny); verts.add(rnz)
                    verts.add(0.45f); verts.add(0.32f); verts.add(0.08f)

                    verts.add(ox + px); verts.add(0f); verts.add(oz + pz)
                    verts.add(rnx); verts.add(rny); verts.add(rnz)
                    verts.add(0.45f); verts.add(0.32f); verts.add(0.08f)

                    val mx = ox + dx * lean * 0.45f
                    val mz = oz + dz * lean * 0.45f
                    verts.add(mx - px * 0.58f); verts.add(h * 0.56f); verts.add(mz - pz * 0.58f)
                    verts.add(rnx); verts.add(rny); verts.add(rnz)
                    verts.add(0.75f); verts.add(0.54f); verts.add(0.12f)

                    verts.add(mx + px * 0.58f); verts.add(h * 0.56f); verts.add(mz + pz * 0.58f)
                    verts.add(rnx); verts.add(rny); verts.add(rnz)
                    verts.add(0.75f); verts.add(0.54f); verts.add(0.12f)

                    verts.add(ox + dx * lean); verts.add(h); verts.add(oz + dz * lean)
                    verts.add(rnx); verts.add(rny); verts.add(rnz)
                    verts.add(0.95f); verts.add(0.74f); verts.add(0.18f)

                    inds.add(base); inds.add(base + 1); inds.add(base + 2)
                    inds.add(base + 1); inds.add(base + 3); inds.add(base + 2)
                    inds.add(base + 2); inds.add(base + 3); inds.add(base + 4)
                }
            }
            return Pair(verts, inds)
        }

        val (v0, i0) = buildCluster(7, 1.05f, simpleSingleTri = false)
        val (v1, i1) = buildCluster(4, 1.20f, simpleSingleTri = true)
        val (v2, i2) = buildCluster(2, 1.45f, simpleSingleTri = true)
        val mesh0 = uploadStreamingInstancedMesh(v0, i0, instances.size)
        val mesh1 = uploadStreamingInstancedMesh(v1, i1, instances.size)
        val mesh2 = uploadStreamingInstancedMesh(v2, i2, instances.size)
        return InstancedLodBatch(instances, mesh0, mesh1, mesh2, boundingRadius = 1.6f)
    }

    /** Tall shoreline riverbank cattails & slender reed stems */
    fun buildReedLodBatch(instances: List<PropInstance>): InstancedLodBatch {
        val verts = ArrayList<Float>()
        val inds = ArrayList<Int>()
        for (i in 0 until 4) {
            val ang = i * 1.57f + 0.4f
            val ox = cos(ang) * 0.24f
            val oz = sin(ang) * 0.24f
            val h = 1.25f + (i % 2) * 0.32f
            addTaperedTrunk(verts, inds, ox, 0f, oz, 0.045f, 0.025f, h, 5, 0.14f, 0.28f, 0.09f)
            if (i < 2) {
                addTaperedTrunk(verts, inds, ox, h * 0.72f, oz, 0.075f, 0.072f, 0.28f, 6, 0.22f, 0.11f, 0.05f)
            }
        }
        return InstancedLodBatch(instances, uploadStreamingInstancedMesh(verts, inds, instances.size), boundingRadius = 1.6f)
    }

    /** Stratified jagged mossy alpine boulder batch with shadow-frustum & distance culling */
    fun buildRockLodBatch(terrain: TerrainGenerator): InstancedLodBatch {
        val verts = ArrayList<Float>()
        val inds = ArrayList<Int>()
        addStratifiedMossyBoulder(verts, inds)
        val instances = terrain.rocks.mapIndexed { idx, r ->
            PropInstance(r.x, r.y, r.z, (r.radiusX + r.radiusZ) * 0.5f, r.yaw, (idx % 7) / 7f)
        }
        return InstancedLodBatch(instances, uploadStreamingInstancedMesh(verts, inds, instances.size), boundingRadius = 3.2f)
    }

    /** Fallen mossy forest log batch */
    fun buildFallenLogLodBatch(instances: List<PropInstance>): InstancedLodBatch {
        val verts = ArrayList<Float>()
        val inds = ArrayList<Int>()
        val segs = 8
        val halfLen = 1.85f
        val rL = 0.34f; val rR = 0.26f
        val base = verts.size / 9
        for (i in 0 until segs) {
            val a = (i.toFloat() / segs) * (2f * PI.toFloat())
            val ny = cos(a); val nz = sin(a)
            val moss = if (ny > 0.42f) 1f else 0f
            val cr = 0.18f * (1f - moss * 0.45f) + moss * 0.06f
            val cg = 0.12f * (1f - moss * 0.2f) + moss * 0.15f
            val cb = 0.07f
            verts.add(-halfLen); verts.add(rL * 0.72f + ny * rL); verts.add(nz * rL)
            verts.add(0f); verts.add(ny); verts.add(nz); verts.add(cr); verts.add(cg); verts.add(cb)
            verts.add(halfLen); verts.add(rR * 0.75f + ny * rR); verts.add(nz * rR)
            verts.add(0f); verts.add(ny); verts.add(nz); verts.add(cr); verts.add(cg); verts.add(cb)
        }
        for (i in 0 until segs) {
            val n = (i + 1) % segs
            val b0 = base + i * 2; val b1 = base + n * 2
            inds.add(b0); inds.add(b0 + 1); inds.add(b1 + 1)
            inds.add(b0); inds.add(b1 + 1); inds.add(b1)
        }
        val cLeft = verts.size / 9
        verts.add(-halfLen); verts.add(rL * 0.72f); verts.add(0f); verts.add(-1f); verts.add(0f); verts.add(0f); verts.add(0.45f); verts.add(0.34f); verts.add(0.20f)
        for (i in 0 until segs) {
            val n = (i + 1) % segs
            inds.add(cLeft); inds.add(base + n * 2); inds.add(base + i * 2)
        }
        val cRight = verts.size / 9
        verts.add(halfLen); verts.add(rR * 0.75f); verts.add(0f); verts.add(1f); verts.add(0f); verts.add(0f); verts.add(0.45f); verts.add(0.34f); verts.add(0.20f)
        for (i in 0 until segs) {
            val n = (i + 1) % segs
            inds.add(cRight); inds.add(base + i * 2 + 1); inds.add(base + n * 2 + 1)
        }
        return InstancedLodBatch(instances, uploadStreamingInstancedMesh(verts, inds, instances.size), boundingRadius = 2.6f)
    }

    /** Rustic wooden trailside fence post batch */
    fun buildFencePostLodBatch(instances: List<PropInstance>): InstancedLodBatch {
        val verts = ArrayList<Float>()
        val inds = ArrayList<Int>()
        addTaperedTrunk(verts, inds, 0f, 0f, 0f, 0.11f, 0.095f, 1.15f, 6, 0.28f, 0.19f, 0.11f)
        addTaperedTrunk(verts, inds, 0f, 0.88f, 0f, 0.106f, 0.106f, 0.12f, 6, 0.82f, 0.44f, 0.10f)
        addAngledBranch(verts, inds, 0f, 0.72f, 0f, 1.75f, 0.72f, 0f, 0.055f, 0.055f, 0.32f, 0.22f, 0.13f)
        return InstancedLodBatch(instances, uploadStreamingInstancedMesh(verts, inds, instances.size), boundingRadius = 2.1f)
    }

    /** Crafted Alpine Timber Truss Bridges with stone abutments, wheel runners, diagonal braces & glowing lanterns */
    private fun appendBridges(acc: SolidMeshAccumulator, bridges: List<BridgeSpec>) {
        for (b in bridges) {
            val cosY = cos(b.yawRad)
            val sinY = sin(b.yawRad)
            fun toWorld(lx: Float, ly: Float, lz: Float): Vec3 = Vec3(
                b.centerX + lx * cosY - lz * sinY,
                ly,
                b.centerZ + lx * sinY + lz * cosY
            )
            val halfL = b.length * 0.5f
            val halfW = b.width * 0.5f

            // Heavy stone masonry bridge abutments at both riverbanks
            for (dir in floatArrayOf(-1f, 1f)) {
                acc.addTransformedBox(
                    b.centerX, b.deckY, b.centerZ, b.yawRad,
                    dir * (halfL + 1.2f), -1.45f, 0f,
                    3.2f, 3.0f, b.width + 1.1f,
                    0.42f, 0.43f, 0.44f, 0.88f, 0f
                )
            }

            // Individual weathered cross-planks with natural arch
            val plankCount = 30
            for (i in 0 until plankCount) {
                val t = (i.toFloat() / (plankCount - 1)) * 2f - 1f
                val lx = t * halfL
                val arch = (1f - t * t) * 0.42f
                val y = b.deckY + arch
                val shade = if (i % 3 == 0) 0.46f else if (i % 2 == 0) 0.41f else 0.36f
                acc.addTransformedBox(
                    b.centerX, y, b.centerZ, b.yawRad,
                    lx, -0.06f, 0f,
                    0.64f, 0.12f, b.width,
                    shade, shade * 0.70f, shade * 0.42f, 0.86f, 0f
                )
            }

            // Longitudinal twin hardwood wheel-runner tracks + heavy underside stringers
            for (trackSide in floatArrayOf(-1.05f, 1.05f)) {
                acc.addTransformedBox(
                    b.centerX, b.deckY + 0.14f, b.centerZ, b.yawRad,
                    0f, 0.04f, trackSide,
                    b.length * 0.94f, 0.06f, 0.72f,
                    0.34f, 0.24f, 0.15f, 0.82f, 0f
                )
            }

            // Side truss beams, heavy river pilings, cross-rails, and warm bridge-end lanterns
            for (side in floatArrayOf(-1f, 1f)) {
                val zEdge = side * (halfW - 0.16f)
                // Main lower girder
                acc.addTransformedBox(
                    b.centerX, b.deckY, b.centerZ, b.yawRad,
                    0f, -0.26f, zEdge,
                    b.length + 3.2f, 0.46f, 0.34f,
                    0.26f, 0.17f, 0.10f, 0.90f, 0f
                )
                // Top & mid timber guardrails
                acc.addTransformedBox(
                    b.centerX, b.deckY + 0.20f, b.centerZ, b.yawRad,
                    0f, 1.06f, zEdge,
                    b.length, 0.16f, 0.18f,
                    0.42f, 0.28f, 0.16f, 0.86f, 0f
                )
                acc.addTransformedBox(
                    b.centerX, b.deckY + 0.20f, b.centerZ, b.yawRad,
                    0f, 0.56f, zEdge,
                    b.length, 0.11f, 0.14f,
                    0.36f, 0.24f, 0.14f, 0.88f, 0f
                )

                // Support pilings down into riverbed + tall rail posts
                for (pi in -3..3) {
                    val lx = pi * (halfL / 3.1f)
                    val wp = toWorld(lx, b.deckY, zEdge)
                    acc.addBox(wp.x, b.deckY - 1.25f, wp.z, 0.34f, 5.25f, 0.34f, 0.25f, 0.16f, 0.10f, 0.90f, 0f)
                }

                // Warm amber lanterns mounted atop the 4 corner bridge posts!
                for (endDir in floatArrayOf(-1f, 1f)) {
                    val lp = toWorld(endDir * (halfL - 0.3f), b.deckY + 1.52f, zEdge)
                    acc.addBox(lp.x, lp.y - 0.16f, lp.z, 0.24f, 0.14f, 0.24f, 0.16f, 0.16f, 0.17f, 0.55f, 0f)
                    acc.addBox(lp.x, lp.y + 0.04f, lp.z, 0.18f, 0.26f, 0.18f, 1.0f, 0.72f, 0.32f, 0.15f, 5f)
                    acc.addBox(lp.x, lp.y + 0.22f, lp.z, 0.28f, 0.08f, 0.28f, 0.16f, 0.16f, 0.17f, 0.55f, 0f)
                }
            }

            // Smooth wooden entry/exit ramps
            for (dir in floatArrayOf(-1f, 1f)) {
                val xIn = dir * halfL
                val xOut = dir * (halfL + 4.3f)
                val yOut = b.deckY - 1.05f
                val p0 = toWorld(xIn, b.deckY, -halfW)
                val p1 = toWorld(xOut, yOut, -halfW)
                val p2 = toWorld(xOut, yOut, halfW)
                val p3 = toWorld(xIn, b.deckY, halfW)
                if (dir > 0f) {
                    acc.addQuad(p0, p3, p2, p1, 0.42f, 0.29f, 0.17f, 0.88f, 0f)
                } else {
                    acc.addQuad(p1, p2, p3, p0, 0.42f, 0.29f, 0.17f, 0.88f, 0f)
                }
            }
        }
    }

    /** Rustic Alpine Ranger Outpost Cabins with log walls, shingled roof, stone chimney, porch & warm glowing windows */
    private fun appendCabins(acc: SolidMeshAccumulator, cabins: List<CabinSpec>) {
        for (c in cabins) {
            // Stone base foundation
            acc.addTransformedBox(c.x, c.y, c.z, c.yawRad, 0f, 0.35f, 0f, 6.4f, 0.75f, 5.2f, 0.42f, 0.42f, 0.41f, 0.90f, 0f)
            // Stacked timber log cabin walls
            acc.addTransformedBox(c.x, c.y, c.z, c.yawRad, 0f, 1.95f, -0.35f, 5.8f, 2.55f, 4.1f, 0.38f, 0.24f, 0.14f, 0.85f, 0f)
            // Corner log trim beams
            for (sx in floatArrayOf(-2.95f, 2.95f)) {
                for (sz in floatArrayOf(-2.45f, 1.75f)) {
                    acc.addTransformedBox(c.x, c.y, c.z, c.yawRad, sx, 1.95f, sz, 0.28f, 2.60f, 0.28f, 0.26f, 0.16f, 0.09f, 0.88f, 0f)
                }
            }
            // Pitched alpine shingled A-frame roof (two tapered roof prism layers)
            acc.addTransformedBox(c.x, c.y, c.z, c.yawRad, 0f, 3.85f, 0.05f, 6.9f, 1.55f, 5.9f, 0.18f, 0.24f, 0.20f, 0.78f, 0f, taperTopX = 0.08f, taperTopZ = 1.0f)
            // Heavy wooden ridge beam
            acc.addTransformedBox(c.x, c.y, c.z, c.yawRad, 0f, 4.65f, 0.05f, 0.32f, 0.22f, 6.1f, 0.24f, 0.15f, 0.09f, 0.85f, 0f)
            // Stone fireplace chimney rising through roof
            acc.addTransformedBox(c.x, c.y, c.z, c.yawRad, 2.35f, 3.3f, -1.35f, 0.95f, 4.2f, 0.95f, 0.46f, 0.45f, 0.43f, 0.92f, 0f)
            // Covered front porch floor & timber support posts
            acc.addTransformedBox(c.x, c.y, c.z, c.yawRad, 0f, 0.76f, 2.15f, 6.0f, 0.16f, 1.35f, 0.35f, 0.23f, 0.13f, 0.86f, 0f)
            for (px in floatArrayOf(-2.7f, -0.9f, 0.9f, 2.7f)) {
                acc.addTransformedBox(c.x, c.y, c.z, c.yawRad, px, 2.02f, 2.65f, 0.18f, 2.45f, 0.18f, 0.28f, 0.18f, 0.10f, 0.88f, 0f)
            }
            // Wooden front door
            acc.addTransformedBox(c.x, c.y, c.z, c.yawRad, 0f, 1.72f, 1.72f, 1.05f, 1.95f, 0.12f, 0.24f, 0.14f, 0.08f, 0.82f, 0f)
            // Warm glowing amber cabin windows & porch lantern! (tag = 5f)
            for (wx in floatArrayOf(-1.75f, 1.75f)) {
                acc.addTransformedBox(c.x, c.y, c.z, c.yawRad, wx, 2.05f, 1.72f, 1.02f, 0.92f, 0.10f, 0.98f, 0.68f, 0.26f, 0.15f, 5f)
                acc.addTransformedBox(c.x, c.y, c.z, c.yawRad, wx, 2.05f, 1.75f, 1.16f, 0.10f, 0.12f, 0.22f, 0.14f, 0.08f, 0.85f, 0f)
            }
            // Side glowing window
            acc.addTransformedBox(c.x, c.y, c.z, c.yawRad, -2.92f, 2.05f, -0.35f, 0.10f, 0.95f, 1.15f, 0.98f, 0.68f, 0.26f, 0.15f, 5f)
            // Hanging porch lantern
            acc.addTransformedBox(c.x, c.y, c.z, c.yawRad, 0.72f, 2.55f, 1.92f, 0.18f, 0.24f, 0.18f, 1.0f, 0.76f, 0.34f, 0.12f, 5f)
        }
    }

    /**
     * Merges ALL static Green Valley architecture (3 timber bridges, 3 alpine cabins,
     * Fire Lookout Tower, lakeside fishing pier, and all 9 stone cairn & timber viewpoint kiosks)
     * into ONE single static VBO/IBO draw call — collapsing 12 solid draw calls down to 1!
     */
    fun buildStaticWorldArchitectureMesh(terrain: TerrainGenerator): GpuMesh {
        val acc = SolidMeshAccumulator()
        appendBridges(acc, terrain.bridges)
        appendCabins(acc, terrain.cabins)
        appendLookoutTowersAndPiers(acc, terrain.lookoutTowers, terrain.piers)
        for (vp in terrain.viewpoints) {
            val y = terrain.sampleTerrainHeight(vp.x, vp.z) - 0.06f
            val yaw = vp.spawnYawRad + PI.toFloat()
            // Stacked natural fieldstone cairn base
            acc.addTransformedBox(vp.x, y, vp.z, yaw, 0f, 0.24f, 0f, 1.45f, 0.48f, 1.15f, 0.42f, 0.43f, 0.42f, 0.90f, 0f, taperTopX = 0.84f, taperTopZ = 0.84f)
            acc.addTransformedBox(vp.x, y, vp.z, yaw, 0f, 0.62f, 0f, 1.08f, 0.34f, 0.86f, 0.48f, 0.49f, 0.47f, 0.88f, 0f, taperTopX = 0.82f, taperTopZ = 0.82f)
            // Twin timber kiosk posts
            acc.addTransformedBox(vp.x, y, vp.z, yaw, -0.62f, 1.75f, 0f, 0.16f, 2.55f, 0.16f, 0.34f, 0.22f, 0.12f, 0.86f, 0f)
            acc.addTransformedBox(vp.x, y, vp.z, yaw, 0.62f, 1.75f, 0f, 0.16f, 2.55f, 0.16f, 0.34f, 0.22f, 0.12f, 0.86f, 0f)
            // Carved trail map sign board
            acc.addTransformedBox(vp.x, y, vp.z, yaw, 0f, 1.85f, 0f, 1.18f, 0.82f, 0.10f, 0.46f, 0.34f, 0.20f, 0.78f, 0f)
            acc.addTransformedBox(vp.x, y, vp.z, yaw, 0f, 1.85f, 0.06f, 0.98f, 0.62f, 0.03f, 0.82f, 0.78f, 0.66f, 0.72f, 0f)
            // Sloped timber rain shelter roof over kiosk
            acc.addTransformedBox(vp.x, y, vp.z, yaw, 0f, 2.95f, 0f, 1.82f, 0.42f, 1.02f, 0.20f, 0.27f, 0.21f, 0.78f, 0f, taperTopX = 0.88f, taperTopZ = 0.12f)
            // Warm glowing expedition brass lantern atop roof peak (tag = 5f)
            acc.addTransformedBox(vp.x, y, vp.z, yaw, 0f, 3.40f, 0f, 0.28f, 0.38f, 0.28f, 1.0f, 0.72f, 0.28f, 0.15f, 5f)
            acc.addTransformedBox(vp.x, y, vp.z, yaw, 0f, 3.64f, 0f, 0.38f, 0.10f, 0.38f, 0.18f, 0.19f, 0.20f, 0.50f, 0f)
        }
        return acc.upload()
    }

    /** Overland Stone & Hardwood Timber Turntable Pad for the 3D Garage */
    fun buildGaragePlatformMesh(): GpuMesh {
        val acc = SolidMeshAccumulator()
        acc.addCylinderY(0f, -0.38f, 0f, 4.25f, 3.98f, 0.38f, 32, 0.32f, 0.34f, 0.33f, 0.80f, 0f)
        acc.addCylinderY(0f, 0.0f, 0f, 3.82f, 3.82f, 0.06f, 32, 0.36f, 0.26f, 0.16f, 0.74f, 0f)
        // Subtle glowing warm rim ring
        acc.addCylinderY(0f, -0.01f, 0f, 3.96f, 3.96f, 0.05f, 32, 0.94f, 0.58f, 0.22f, 0.25f, 5f)
        return acc.upload()
    }

    /** Multi-tier 3D Parabolic Waterfall Cascades + Churning Plunge-Pool Foam Rings (pos3, normal3, uv2 = 8 floats) */
    fun buildWaterfallsMesh(waterfalls: List<WaterfallSpec>): GpuMesh {
        val verts = ArrayList<Float>(4096)
        val inds = ArrayList<Int>(4096)

        for (wf in waterfalls) {
            val fwdX = sin(wf.yawRad); val fwdZ = cos(wf.yawRad)
            val rightX = cos(wf.yawRad); val rightZ = -sin(wf.yawRad)
            val dropH = (wf.topY - wf.bottomY).coerceAtLeast(4f)
            val arcReach = (dropH * 0.42f).coerceIn(4.2f, 8.8f)

            // Build 2 layered falling sheets (inner solid cascade + outer frothy turbulent veil)
            for (layer in 0..1) {
                val uSegs = 12
                val vSegs = 16
                val widthScale = if (layer == 0) 1.0f else 0.86f
                val reachBonus = if (layer == 0) 0f else 0.52f
                val baseVert = verts.size / 8

                for (vi in 0..vSegs) {
                    val v = vi.toFloat() / vSegs // 0 = crest lip, 1 = plunge pool impact
                    // Parabolic projectile curve: water arcs out horizontally then accelerates downward
                    val horiz = (v * 0.55f + sqrt(v) * 0.45f) * arcReach + reachBonus
                    val y = wf.topY - (v * v * 0.72f + v * 0.28f) * dropH
                    val spread = (1f + v * 0.24f) * widthScale

                    // Analytical tangent for smooth shading normal along cascade face
                    val dHoriz = (0.55f + 0.225f / sqrt(v.coerceAtLeast(0.02f))) * arcReach
                    val dY = -(1.44f * v + 0.28f) * dropH
                    val nFwd = (-dY)
                    val nUp = dHoriz
                    val nLen = sqrt(nFwd * nFwd + nUp * nUp).coerceAtLeast(0.001f)
                    val nx = fwdX * (nFwd / nLen)
                    val ny = nUp / nLen
                    val nz = fwdZ * (nFwd / nLen)

                    for (ui in 0..uSegs) {
                        val u = ui.toFloat() / uSegs
                        val lat = (u - 0.5f) * wf.width * spread
                        val rippleOut = sin(u * 12.56f + layer * 1.4f) * 0.24f * (0.3f + v * 0.7f)
                        val wx = wf.topX + fwdX * (horiz + rippleOut) + rightX * lat
                        val wz = wf.topZ + fwdZ * (horiz + rippleOut) + rightZ * lat

                        verts.add(wx); verts.add(y); verts.add(wz)
                        verts.add(nx); verts.add(ny); verts.add(nz)
                        verts.add(u); verts.add(v)
                    }
                }

                val row = uSegs + 1
                for (vi in 0 until vSegs) {
                    for (ui in 0 until uSegs) {
                        val i00 = baseVert + vi * row + ui
                        val i10 = i00 + 1
                        val i01 = i00 + row
                        val i11 = i01 + 1
                        inds.add(i00); inds.add(i01); inds.add(i10)
                        inds.add(i10); inds.add(i01); inds.add(i11)
                    }
                }
            }

            // Churning white-water foam disc around the plunge pool impact zone
            val impactX = wf.topX + fwdX * (arcReach + 0.4f)
            val impactZ = wf.topZ + fwdZ * (arcReach + 0.4f)
            val poolY = TerrainGenerator.WATER_LEVEL + 0.08f
            val ringSegs = 20
            val centerIdx = verts.size / 8
            verts.add(impactX); verts.add(poolY + 0.14f); verts.add(impactZ)
            verts.add(0f); verts.add(1f); verts.add(0f)
            verts.add(0.5f); verts.add(1.25f) // v > 1.0 signals churning plunge-pool boil in shader!

            for (s in 0..ringSegs) {
                val ang = (s.toFloat() / ringSegs) * (2f * PI.toFloat())
                val rad = wf.plungeRadius * (0.88f + 0.14f * sin(ang * 3f))
                verts.add(impactX + cos(ang) * rad)
                verts.add(poolY)
                verts.add(impactZ + sin(ang) * rad)
                verts.add(0f); verts.add(1f); verts.add(0f)
                verts.add(s.toFloat() / ringSegs); verts.add(1.85f)
            }
            for (s in 0 until ringSegs) {
                inds.add(centerIdx); inds.add(centerIdx + 1 + s); inds.add(centerIdx + 2 + s)
            }
        }

        val vao = IntArray(1); val vbo = IntArray(1); val ibo = IntArray(1)
        GLES30.glGenVertexArrays(1, vao, 0)
        GLES30.glGenBuffers(1, vbo, 0)
        GLES30.glGenBuffers(1, ibo, 0)
        GLES30.glBindVertexArray(vao[0])
        val vb = floatArrayToBuffer(verts.toFloatArray())
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vb.capacity() * 4, vb, GLES30.GL_STATIC_DRAW)
        val ib = intArrayToBuffer(inds.toIntArray())
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo[0])
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, ib.capacity() * 4, ib, GLES30.GL_STATIC_DRAW)
        val byteStride = 8 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, byteStride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, byteStride, 3 * 4)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, byteStride, 6 * 4)
        GLES30.glBindVertexArray(0)
        return GpuMesh(vao[0], vbo[0], ibo[0], inds.size)
    }

    /** Elevated Timber Fire Lookout Tower & Rustic Lakeside Wooden Fishing Pier */
    private fun appendLookoutTowersAndPiers(acc: SolidMeshAccumulator, towers: List<LookoutTowerSpec>, piers: List<PierSpec>) {

        // 1. Iconic Alpine Forest Service Fire Lookout Tower
        for (t in towers) {
            // Concrete / granite pier footings + 4 heavy timber support stilts rising 7.6m
            for (sx in floatArrayOf(-2.0f, 2.0f)) {
                for (sz in floatArrayOf(-2.0f, 2.0f)) {
                    acc.addTransformedBox(t.x, t.y, t.z, t.yawRad, sx, 0.35f, sz, 0.72f, 0.90f, 0.72f, 0.45f, 0.46f, 0.45f, 0.90f, 0f)
                    acc.addTransformedBox(t.x, t.y, t.z, t.yawRad, sx * 0.88f, 4.1f, sz * 0.88f, 0.32f, 7.6f, 0.32f, 0.34f, 0.22f, 0.12f, 0.88f, 0f)
                }
            }
            // Mid-height timber cross-beams & landing platform
            for (h in floatArrayOf(2.6f, 5.2f)) {
                acc.addTransformedBox(t.x, t.y, t.z, t.yawRad, 0f, h, -1.8f, 3.8f, 0.22f, 0.22f, 0.30f, 0.19f, 0.11f, 0.88f, 0f)
                acc.addTransformedBox(t.x, t.y, t.z, t.yawRad, 0f, h, 1.8f, 3.8f, 0.22f, 0.22f, 0.30f, 0.19f, 0.11f, 0.88f, 0f)
                acc.addTransformedBox(t.x, t.y, t.z, t.yawRad, -1.8f, h, 0f, 0.22f, 0.22f, 3.8f, 0.30f, 0.19f, 0.11f, 0.88f, 0f)
                acc.addTransformedBox(t.x, t.y, t.z, t.yawRad, 1.8f, h, 0f, 0.22f, 0.22f, 3.8f, 0.30f, 0.19f, 0.11f, 0.88f, 0f)
            }
            // Wrap-around elevated observation catwalk deck at y = 7.8m + guardrails
            acc.addTransformedBox(t.x, t.y, t.z, t.yawRad, 0f, 7.85f, 0f, 5.4f, 0.24f, 5.4f, 0.38f, 0.26f, 0.15f, 0.86f, 0f)
            for (side in floatArrayOf(-2.55f, 2.55f)) {
                acc.addTransformedBox(t.x, t.y, t.z, t.yawRad, 0f, 8.82f, side, 5.3f, 0.14f, 0.14f, 0.42f, 0.29f, 0.17f, 0.85f, 0f)
                acc.addTransformedBox(t.x, t.y, t.z, t.yawRad, side, 8.82f, 0f, 0.14f, 0.14f, 5.3f, 0.42f, 0.29f, 0.17f, 0.85f, 0f)
                for (p in floatArrayOf(-2.5f, 0f, 2.5f)) {
                    acc.addTransformedBox(t.x, t.y, t.z, t.yawRad, p, 8.38f, side, 0.14f, 0.96f, 0.14f, 0.32f, 0.21f, 0.12f, 0.88f, 0f)
                    acc.addTransformedBox(t.x, t.y, t.z, t.yawRad, side, 8.38f, p, 0.14f, 0.96f, 0.14f, 0.32f, 0.21f, 0.12f, 0.88f, 0f)
                }
            }
            // Lookout cab lower wood walls + panoramic glowing amber windows on all 4 sides!
            acc.addTransformedBox(t.x, t.y, t.z, t.yawRad, 0f, 8.55f, 0f, 3.55f, 1.15f, 3.55f, 0.44f, 0.30f, 0.18f, 0.84f, 0f)
            acc.addTransformedBox(t.x, t.y, t.z, t.yawRad, 0f, 9.75f, 0f, 3.40f, 1.25f, 3.40f, 0.98f, 0.72f, 0.28f, 0.14f, 5f)
            // Corner window mullions
            for (cx in floatArrayOf(-1.72f, 1.72f)) {
                for (cz in floatArrayOf(-1.72f, 1.72f)) {
                    acc.addTransformedBox(t.x, t.y, t.z, t.yawRad, cx, 9.75f, cz, 0.22f, 1.32f, 0.22f, 0.24f, 0.16f, 0.10f, 0.85f, 0f)
                }
            }
            // Overhanging alpine shingled pyramid roof + lightning mast
            acc.addTransformedBox(t.x, t.y, t.z, t.yawRad, 0f, 11.15f, 0f, 5.2f, 1.55f, 5.2f, 0.18f, 0.25f, 0.21f, 0.76f, 0f, taperTopX = 0.08f, taperTopZ = 0.08f)
            acc.addTransformedBox(t.x, t.y, t.z, t.yawRad, 0f, 12.65f, 0f, 0.10f, 1.75f, 0.10f, 0.65f, 0.67f, 0.70f, 0.40f, 0f)
        }

        // 2. Rustic Lakeside Wooden Pier extending into SW Alpine Lake
        for (p in piers) {
            // Weathered timber dock planks
            for (i in 0 until 14) {
                val lx = -3.8f + i * 0.62f
                val shade = if (i % 2 == 0) 0.42f else 0.36f
                acc.addTransformedBox(p.x, p.y, p.z, p.yawRad, lx, 0f, 0f, 0.56f, 0.10f, 2.8f, shade, shade * 0.72f, shade * 0.44f, 0.86f, 0f)
            }
            // Heavy submerged dock pilings & mooring posts
            for (px in floatArrayOf(-3.2f, -0.4f, 2.4f, 4.4f)) {
                for (pz in floatArrayOf(-1.28f, 1.28f)) {
                    acc.addTransformedBox(p.x, p.y, p.z, p.yawRad, px, -0.65f, pz, 0.26f, 2.65f, 0.26f, 0.25f, 0.17f, 0.10f, 0.90f, 0f)
                }
            }
            // Glowing dock-end fishing lantern
            acc.addTransformedBox(p.x, p.y, p.z, p.yawRad, 4.4f, 0.86f, 1.28f, 0.22f, 0.28f, 0.22f, 1.0f, 0.74f, 0.30f, 0.15f, 5f)
        }
    }

    // ---- Organic Procedural Foliage & Rock Primitives ----

    private fun addTaperedTrunk(
        verts: ArrayList<Float>, inds: ArrayList<Int>,
        cx: Float, cy: Float, cz: Float,
        rBot: Float, rTop: Float, height: Float, segs: Int,
        cr: Float, cg: Float, cb: Float
    ) {
        val base = verts.size / 9
        for (i in 0 until segs) {
            val a = (i.toFloat() / segs) * (2f * PI.toFloat())
            val nx = cos(a); val nz = sin(a)
            verts.add(cx + nx * rBot); verts.add(cy); verts.add(cz + nz * rBot)
            verts.add(nx); verts.add(0.15f); verts.add(nz)
            verts.add(cr * 0.78f); verts.add(cg * 0.78f); verts.add(cb * 0.78f)

            verts.add(cx + nx * rTop); verts.add(cy + height); verts.add(cz + nz * rTop)
            verts.add(nx); verts.add(0.15f); verts.add(nz)
            verts.add(cr * 1.08f); verts.add(cg * 1.08f); verts.add(cb * 1.08f)
        }
        for (i in 0 until segs) {
            val n = (i + 1) % segs
            val b0 = base + i * 2; val b1 = base + n * 2
            inds.add(b0); inds.add(b1); inds.add(b1 + 1)
            inds.add(b0); inds.add(b1 + 1); inds.add(b0 + 1)
        }
    }

    private fun addAngledBranch(
        verts: ArrayList<Float>, inds: ArrayList<Int>,
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        r0: Float, r1: Float,
        cr: Float, cg: Float, cb: Float
    ) {
        val segs = 5
        val base = verts.size / 9
        val axis = Vec3(x1 - x0, y1 - y0, z1 - z0).normalized()
        val ref = if (kotlin.math.abs(axis.y) < 0.9f) Vec3(0f, 1f, 0f) else Vec3(1f, 0f, 0f)
        val u = axis.cross(ref).normalized()
        val v = axis.cross(u).normalized()
        for (i in 0 until segs) {
            val a = (i.toFloat() / segs) * (2f * PI.toFloat())
            val dir = (u * cos(a) + v * sin(a)).normalized()
            verts.add(x0 + dir.x * r0); verts.add(y0 + dir.y * r0); verts.add(z0 + dir.z * r0)
            verts.add(dir.x); verts.add(dir.y); verts.add(dir.z)
            verts.add(cr); verts.add(cg); verts.add(cb)

            verts.add(x1 + dir.x * r1); verts.add(y1 + dir.y * r1); verts.add(z1 + dir.z * r1)
            verts.add(dir.x); verts.add(dir.y); verts.add(dir.z)
            verts.add(cr); verts.add(cg); verts.add(cb)
        }
        for (i in 0 until segs) {
            val n = (i + 1) % segs
            val b0 = base + i * 2; val b1 = base + n * 2
            inds.add(b0); inds.add(b1); inds.add(b1 + 1)
            inds.add(b0); inds.add(b1 + 1); inds.add(b0 + 1)
        }
    }

    /** Jagged star-like drooping alpine spruce bough tier with dark shaded undersides and sunlit upper tips */
    private fun addJaggedBoughSkirt(
        verts: ArrayList<Float>, inds: ArrayList<Int>,
        cy: Float, rOuter: Float, rTop: Float, height: Float, phase: Float,
        points: Int, cr: Float, cg: Float, cb: Float
    ) {
        val base = verts.size / 9
        for (i in 0 until points) {
            val a = (i.toFloat() / points) * (2f * PI.toFloat()) + phase
            val isTip = i % 2 == 0
            // Alternating long drooping bough tips and recessed inner notches!
            val rad = if (isTip) rOuter * (0.94f + 0.10f * sin(a * 3f)) else rOuter * 0.62f
            val droopY = if (isTip) -0.34f else 0.14f
            val nx = cos(a); val nz = sin(a)
            val ny = if (isTip) 0.35f else 0.52f
            val len = sqrt(nx * nx + ny * ny + nz * nz)

            // Outer drooping rim vertex (darker underside near trunk, rich evergreen on tips)
            val rimShade = if (isTip) 0.94f else 0.62f
            verts.add(nx * rad); verts.add(cy + droopY); verts.add(nz * rad)
            verts.add(nx / len); verts.add(ny / len); verts.add(nz / len)
            verts.add(cr * rimShade); verts.add(cg * rimShade); verts.add(cb * rimShade)

            // Upper crown vertex (brighter sunlit alpine needles)
            verts.add(nx * rTop); verts.add(cy + height); verts.add(nz * rTop)
            verts.add(nx / len); verts.add((ny + 0.25f) / len); verts.add(nz / len)
            verts.add(cr * 1.24f); verts.add(cg * 1.28f); verts.add(cb * 1.18f)
        }
        for (i in 0 until points) {
            val n = (i + 1) % points
            val b0 = base + i * 2; val b1 = base + n * 2
            inds.add(b0); inds.add(b1); inds.add(b1 + 1)
            inds.add(b0); inds.add(b1 + 1); inds.add(b0 + 1)
        }
    }

    /** Multi-ring ruffled organic canopy cluster (for birches & bushes) */
    private fun addOrganicCanopyBlob(
        verts: ArrayList<Float>, inds: ArrayList<Int>,
        cx: Float, cy: Float, cz: Float,
        rx: Float, ry: Float, rz: Float,
        cr: Float, cg: Float, cb: Float
    ) {
        val rings = 4
        val segs = 7
        val base = verts.size / 9
        for (r in 0..rings) {
            val phi = -PI.toFloat() * 0.45f + (r.toFloat() / rings) * (PI.toFloat() * 0.92f)
            for (s in 0 until segs) {
                val theta = (s.toFloat() / segs) * (2f * PI.toFloat()) + r * 0.45f
                val ruffle = 0.86f + 0.20f * sin(theta * 3f + r * 2.1f) * cos(phi * 1.6f)
                val lx = cos(phi) * cos(theta) * ruffle
                val ly = sin(phi) * ruffle
                val lz = cos(phi) * sin(theta) * ruffle
                val n = Vec3(lx, ly + 0.25f, lz).normalized()
                val shade = 0.66f + (n.y * 0.5f + 0.5f) * 0.52f
                verts.add(cx + lx * rx); verts.add(cy + ly * ry); verts.add(cz + lz * rz)
                verts.add(n.x); verts.add(n.y); verts.add(n.z)
                verts.add(cr * shade); verts.add(cg * shade); verts.add(cb * shade)
            }
        }
        for (r in 0 until rings) {
            for (s in 0 until segs) {
                val sn = (s + 1) % segs
                val i0 = base + r * segs + s
                val i1 = base + r * segs + sn
                val i2 = base + (r + 1) * segs + s
                val i3 = base + (r + 1) * segs + sn
                inds.add(i0); inds.add(i2); inds.add(i1)
                inds.add(i1); inds.add(i2); inds.add(i3)
            }
        }
    }

    /** Sculpted painterly rounded alpine boulder with soft warm-slate faces & gentle mossy cap */
    private fun addStratifiedMossyBoulder(verts: ArrayList<Float>, inds: ArrayList<Int>) {
        val rings = 7
        val segs = 11
        val pts = ArrayList<Vec3>()
        for (r in 0..rings) {
            val phi = -0.35f + (r.toFloat() / rings) * (PI.toFloat() * 0.85f)
            for (s in 0 until segs) {
                val theta = (s.toFloat() / segs) * (2f * PI.toFloat()) + r * 0.28f
                val sculpt = 0.86f + 0.15f * sin(theta * 2.0f + r * 1.4f) * cos(phi * 1.8f)
                val strata = 1f + 0.04f * sin(phi * 6f)
                val x = cos(phi) * cos(theta) * sculpt * strata
                val y = (sin(phi) * 0.58f + 0.22f) * sculpt
                val z = cos(phi) * sin(theta) * sculpt * strata
                pts.add(Vec3(x, y, z))
            }
        }
        for (p in pts) {
            val n = p.normalized()
            val heightShade = 0.64f + (n.y * 0.5f + 0.5f) * 0.42f
            val mossFactor = if (n.y > 0.72f) ((n.y - 0.72f) / 0.28f).coerceIn(0f, 1f) * 0.46f else 0f
            val gr = 0.30f * heightShade
            val gg = 0.33f * heightShade
            val gb = 0.35f * heightShade
            val cr = gr * (1f - mossFactor) + 0.22f * mossFactor
            val cg = gg * (1f - mossFactor) + 0.34f * mossFactor
            val cb = gb * (1f - mossFactor) + 0.14f * mossFactor
            verts.add(p.x); verts.add(p.y); verts.add(p.z)
            verts.add(n.x); verts.add(n.y); verts.add(n.z)
            verts.add(cr); verts.add(cg); verts.add(cb)
        }
        for (r in 0 until rings) {
            for (s in 0 until segs) {
                val sn = (s + 1) % segs
                val i0 = r * segs + s
                val i1 = r * segs + sn
                val i2 = (r + 1) * segs + s
                val i3 = (r + 1) * segs + sn
                inds.add(i0); inds.add(i2); inds.add(i1)
                inds.add(i1); inds.add(i2); inds.add(i3)
            }
        }
    }

    private fun uploadStreamingInstancedMesh(verts: ArrayList<Float>, inds: ArrayList<Int>, maxInstances: Int): GpuMesh {
        val vao = IntArray(1); val vbo = IntArray(1); val ibo = IntArray(1); val instVbo = IntArray(1)
        GLES30.glGenVertexArrays(1, vao, 0)
        GLES30.glGenBuffers(1, vbo, 0)
        GLES30.glGenBuffers(1, ibo, 0)
        GLES30.glGenBuffers(1, instVbo, 0)

        GLES30.glBindVertexArray(vao[0])
        val vb = floatArrayToBuffer(verts.toFloatArray())
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vb.capacity() * 4, vb, GLES30.GL_STATIC_DRAW)

        val ib = intArrayToBuffer(inds.toIntArray())
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo[0])
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, ib.capacity() * 4, ib, GLES30.GL_STATIC_DRAW)

        val stride = 9 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 3, GLES30.GL_FLOAT, false, stride, 6 * 4)

        val capacity = maxInstances.coerceAtLeast(1)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instVbo[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, capacity * 6 * 4, null, GLES30.GL_STREAM_DRAW)

        val iStride = 6 * 4
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 4, GLES30.GL_FLOAT, false, iStride, 0)
        GLES30.glVertexAttribDivisor(3, 1)

        GLES30.glEnableVertexAttribArray(4)
        GLES30.glVertexAttribPointer(4, 2, GLES30.GL_FLOAT, false, iStride, 4 * 4)
        GLES30.glVertexAttribDivisor(4, 1)

        GLES30.glBindVertexArray(0)
        return GpuMesh(vao[0], vbo[0], ibo[0], inds.size, instVbo[0])
    }
}

fun floatArrayToBuffer(arr: FloatArray) = ByteBuffer
    .allocateDirect(arr.size * 4)
    .order(ByteOrder.nativeOrder())
    .asFloatBuffer()
    .apply { put(arr); position(0) }

fun intArrayToBuffer(arr: IntArray) = ByteBuffer
    .allocateDirect(arr.size * 4)
    .order(ByteOrder.nativeOrder())
    .asIntBuffer()
    .apply { put(arr); position(0) }

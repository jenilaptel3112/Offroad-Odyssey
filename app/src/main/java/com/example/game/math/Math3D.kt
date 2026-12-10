package com.example.game.math

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(var x: Float = 0f, var y: Float = 0f, var z: Float = 0f) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    operator fun div(s: Float) = Vec3(x / s, y / s, z / s)
    operator fun unaryMinus() = Vec3(-x, -y, -z)

    fun dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z

    fun cross(o: Vec3): Vec3 = Vec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x
    )

    fun lengthSq(): Float = x * x + y * y + z * z
    fun length(): Float = sqrt(lengthSq())

    fun normalized(): Vec3 {
        val len = length()
        return if (len > 1e-6f) Vec3(x / len, y / len, z / len) else Vec3(0f, 1f, 0f)
    }

    fun set(nx: Float, ny: Float, nz: Float): Vec3 {
        x = nx; y = ny; z = nz
        return this
    }

    fun set(o: Vec3): Vec3 {
        x = o.x; y = o.y; z = o.z
        return this
    }

    fun setSub(a: Vec3, b: Vec3): Vec3 {
        x = a.x - b.x; y = a.y - b.y; z = a.z - b.z
        return this
    }

    fun setAdd(a: Vec3, b: Vec3): Vec3 {
        x = a.x + b.x; y = a.y + b.y; z = a.z + b.z
        return this
    }

    fun setAddScaled(a: Vec3, b: Vec3, s: Float): Vec3 {
        x = a.x + b.x * s; y = a.y + b.y * s; z = a.z + b.z * s
        return this
    }

    fun setScale(a: Vec3, s: Float): Vec3 {
        x = a.x * s; y = a.y * s; z = a.z * s
        return this
    }

    fun setCross(a: Vec3, b: Vec3): Vec3 {
        val nx = a.y * b.z - a.z * b.y
        val ny = a.z * b.x - a.x * b.z
        val nz = a.x * b.y - a.y * b.x
        x = nx; y = ny; z = nz
        return this
    }

    fun addCrossScaled(a: Vec3, b: Vec3, s: Float): Vec3 {
        x += (a.y * b.z - a.z * b.y) * s
        y += (a.z * b.x - a.x * b.z) * s
        z += (a.x * b.y - a.y * b.x) * s
        return this
    }

    fun normalizeInPlace(): Vec3 {
        val len = length()
        if (len > 1e-6f) {
            val inv = 1f / len
            x *= inv; y *= inv; z *= inv
        } else {
            x = 0f; y = 1f; z = 0f
        }
        return this
    }

    fun addScaled(o: Vec3, s: Float): Vec3 {
        x += o.x * s; y += o.y * s; z += o.z * s
        return this
    }

    fun copyVec(): Vec3 = Vec3(x, y, z)

    companion object {
        val ZERO = Vec3(0f, 0f, 0f)
        val UP = Vec3(0f, 1f, 0f)
        val FORWARD = Vec3(0f, 0f, 1f)
        val RIGHT = Vec3(1f, 0f, 0f)

        fun lerp(a: Vec3, b: Vec3, t: Float): Vec3 {
            val k = t.coerceIn(0f, 1f)
            return Vec3(
                a.x + (b.x - a.x) * k,
                a.y + (b.y - a.y) * k,
                a.z + (b.z - a.z) * k
            )
        }
    }
}

data class Quat(
    var x: Float = 0f,
    var y: Float = 0f,
    var z: Float = 0f,
    var w: Float = 1f
) {
    fun normalize(): Quat {
        val len = sqrt(x * x + y * y + z * z + w * w)
        if (len > 1e-6f) {
            x /= len; y /= len; z /= len; w /= len
        } else {
            x = 0f; y = 0f; z = 0f; w = 1f
        }
        return this
    }

    operator fun times(q: Quat): Quat = Quat(
        w * q.x + x * q.w + y * q.z - z * q.y,
        w * q.y - x * q.z + y * q.w + z * q.x,
        w * q.z + x * q.y - y * q.x + z * q.w,
        w * q.w - x * q.x - y * q.y - z * q.z
    )

    fun conjugate(): Quat = Quat(-x, -y, -z, w)

    fun rotate(v: Vec3): Vec3 {
        val tx = 2f * (y * v.z - z * v.y)
        val ty = 2f * (z * v.x - x * v.z)
        val tz = 2f * (x * v.y - y * v.x)
        return Vec3(
            v.x + w * tx + (y * tz - z * ty),
            v.y + w * ty + (z * tx - x * tz),
            v.z + w * tz + (x * ty - y * tx)
        )
    }

    fun rotateInto(v: Vec3, out: Vec3): Vec3 {
        val vx = v.x; val vy = v.y; val vz = v.z
        val tx = 2f * (y * vz - z * vy)
        val ty = 2f * (z * vx - x * vz)
        val tz = 2f * (x * vy - y * vx)
        out.x = vx + w * tx + (y * tz - z * ty)
        out.y = vy + w * ty + (z * tx - x * tz)
        out.z = vz + w * tz + (x * ty - y * tx)
        return out
    }

    fun rotateConjugateInto(v: Vec3, out: Vec3): Vec3 {
        val vx = v.x; val vy = v.y; val vz = v.z
        val cx = -x; val cy = -y; val cz = -z
        val tx = 2f * (cy * vz - cz * vy)
        val ty = 2f * (cz * vx - cx * vz)
        val tz = 2f * (cx * vy - cy * vx)
        out.x = vx + w * tx + (cy * tz - cz * ty)
        out.y = vy + w * ty + (cz * tx - cx * tz)
        out.z = vz + w * tz + (cx * ty - cy * tx)
        return out
    }

    fun rightInto(out: Vec3): Vec3 {
        out.x = 1f - 2f * (y * y + z * z)
        out.y = 2f * (x * y + w * z)
        out.z = 2f * (x * z - w * y)
        return out
    }

    fun upInto(out: Vec3): Vec3 {
        out.x = 2f * (x * y - w * z)
        out.y = 1f - 2f * (x * x + z * z)
        out.z = 2f * (y * z + w * x)
        return out
    }

    fun forwardInto(out: Vec3): Vec3 {
        out.x = 2f * (x * z + w * y)
        out.y = 2f * (y * z - w * x)
        out.z = 1f - 2f * (x * x + y * y)
        return out
    }

    fun right(): Vec3 = rightInto(Vec3())
    fun up(): Vec3 = upInto(Vec3())
    fun forward(): Vec3 = forwardInto(Vec3())

    fun integrateAngularVelocity(omega: Vec3, dt: Float) {
        val halfDt = 0.5f * dt
        val wx = omega.x * halfDt
        val wy = omega.y * halfDt
        val wz = omega.z * halfDt
        val nx = x + (wx * w + wy * z - wz * y)
        val ny = y + (wy * w + wz * x - wx * z)
        val nz = z + (wz * w + wx * y - wy * x)
        val nw = w + (-wx * x - wy * y - wz * z)
        x = nx; y = ny; z = nz; w = nw
        normalize()
    }

    fun toMatrix4(out: FloatArray, tx: Float = 0f, ty: Float = 0f, tz: Float = 0f) {
        val xx = x * x; val yy = y * y; val zz = z * z
        val xy = x * y; val xz = x * z; val yz = y * z
        val wx = w * x; val wy = w * y; val wz = w * z

        out[0] = 1f - 2f * (yy + zz)
        out[1] = 2f * (xy + wz)
        out[2] = 2f * (xz - wy)
        out[3] = 0f

        out[4] = 2f * (xy - wz)
        out[5] = 1f - 2f * (xx + zz)
        out[6] = 2f * (yz + wx)
        out[7] = 0f

        out[8] = 2f * (xz + wy)
        out[9] = 2f * (yz - wx)
        out[10] = 1f - 2f * (xx + yy)
        out[11] = 0f

        out[12] = tx
        out[13] = ty
        out[14] = tz
        out[15] = 1f
    }

    companion object {
        fun fromAxisAngle(axis: Vec3, angleRad: Float): Quat {
            val a = axis.normalized()
            val half = angleRad * 0.5f
            val s = sin(half)
            return Quat(a.x * s, a.y * s, a.z * s, cos(half)).normalize()
        }

        fun fromYawPitchRoll(yaw: Float, pitch: Float, roll: Float): Quat {
            val cy = cos(yaw * 0.5f); val sy = sin(yaw * 0.5f)
            val cp = cos(pitch * 0.5f); val sp = sin(pitch * 0.5f)
            val cr = cos(roll * 0.5f); val sr = sin(roll * 0.5f)
            return Quat(
                cy * sp * cr + sy * cp * sr,
                sy * cp * cr - cy * sp * sr,
                cy * cp * sr - sy * sp * cr,
                cy * cp * cr + sy * sp * sr
            ).normalize()
        }

        fun slerp(a: Quat, b: Quat, t: Float): Quat {
            var dot = a.x * b.x + a.y * b.y + a.z * b.z + a.w * b.w
            var bx = b.x; var by = b.y; var bz = b.z; var bw = b.w
            if (dot < 0f) {
                dot = -dot; bx = -bx; by = -by; bz = -bz; bw = -bw
            }
            if (dot > 0.9995f) {
                return Quat(
                    a.x + (bx - a.x) * t,
                    a.y + (by - a.y) * t,
                    a.z + (bz - a.z) * t,
                    a.w + (bw - a.w) * t
                ).normalize()
            }
            val theta0 = acos(dot.coerceIn(-1f, 1f))
            val theta = theta0 * t
            val sinTheta = sin(theta)
            val sinTheta0 = sin(theta0)
            val s0 = cos(theta) - dot * sinTheta / sinTheta0
            val s1 = sinTheta / sinTheta0
            return Quat(
                a.x * s0 + bx * s1,
                a.y * s0 + by * s1,
                a.z * s0 + bz * s1,
                a.w * s0 + bw * s1
            ).normalize()
        }
    }
}

object MathUtil {
    fun clamp(v: Float, lo: Float, hi: Float): Float = max(lo, min(hi, v))
    fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * clamp(t, 0f, 1f)
    fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = clamp((x - edge0) / (edge1 - edge0), 0f, 1f)
        return t * t * (3f - 2f * t)
    }
    fun damp(current: Float, target: Float, lambda: Float, dt: Float): Float {
        return lerp(current, target, 1f - kotlin.math.exp((-lambda * dt).toDouble()).toFloat())
    }
}

/**
 * Fast deterministic 2D noise and fractional Brownian motion (fBm) for Green Valley terrain.
 */
object Noise2D {
    private fun hash2(ix: Int, iz: Int): Float {
        var n = ix * 374761393 + iz * 668265263
        n = (n xor (n ushr 13)) * 1274126177
        n = n xor (n ushr 16)
        return ((n and 0x7fffffff).toFloat() / 0x7fffffff.toFloat())
    }

    fun valueNoise(x: Float, z: Float): Float {
        val ix = floor(x).toInt()
        val iz = floor(z).toInt()
        val fx = x - ix
        val fz = z - iz
        val ux = fx * fx * (3f - 2f * fx)
        val uz = fz * fz * (3f - 2f * fz)

        val a = hash2(ix, iz)
        val b = hash2(ix + 1, iz)
        val c = hash2(ix, iz + 1)
        val d = hash2(ix + 1, iz + 1)

        val ab = a + (b - a) * ux
        val cd = c + (d - c) * ux
        return ab + (cd - ab) * uz
    }

    fun fbm(x: Float, z: Float, octaves: Int = 5): Float {
        var value = 0f
        var amp = 0.5f
        var freq = 1f
        var norm = 0f
        for (i in 0 until octaves) {
            value += amp * (valueNoise(x * freq, z * freq) * 2f - 1f)
            norm += amp
            freq *= 2.03f
            amp *= 0.48f
        }
        return value / norm
    }

    fun ridged(x: Float, z: Float, octaves: Int = 4): Float {
        var value = 0f
        var amp = 0.55f
        var freq = 1f
        var norm = 0f
        for (i in 0 until octaves) {
            val n = 1f - abs(valueNoise(x * freq, z * freq) * 2f - 1f)
            value += amp * n * n
            norm += amp
            freq *= 2.1f
            amp *= 0.45f
        }
        return value / norm
    }

    fun seededRandom(seed: Int): Float = hash2(seed, seed * 31 + 17)
}

package com.example.game.graphics

import android.opengl.GLES30
import android.opengl.Matrix
import com.example.game.math.Vec3
import kotlin.math.floor

/**
 * Real-time Directional Depth Shadow Map (OpenGL ES 3.0 FBO with GL_DEPTH_COMPONENT24).
 * Snaps the orthographic shadow frustum to texel increments around the player vehicle
 * so tree, bridge, rock, and SUV shadows remain razor-stable with zero edge shimmer.
 */
class ShadowMap(val maxSize: Int = 1024) {
    var fboId: Int = 0
        private set
    var depthTexId: Int = 0
        private set

    var activeSize: Int = maxSize
        private set

    val uvScale: Float
        get() = activeSize.toFloat() / maxSize.toFloat()

    val lightViewMatrix = FloatArray(16)
    val lightProjMatrix = FloatArray(16)
    val lightViewProjMatrix = FloatArray(16)

    // Dynamic half-extent in meters around vehicle (scaled per quality preset to keep texels crisp & cull distant casters)
    var orthoHalfSize: Float = 36f
        private set

    fun initGpu() {
        val fboArr = IntArray(1)
        val texArr = IntArray(1)
        GLES30.glGenFramebuffers(1, fboArr, 0)
        GLES30.glGenTextures(1, texArr, 0)
        fboId = fboArr[0]
        depthTexId = texArr[0]

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, depthTexId)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_DEPTH_COMPONENT24,
            maxSize,
            maxSize,
            0,
            GLES30.GL_DEPTH_COMPONENT,
            GLES30.GL_UNSIGNED_INT,
            null
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboId)
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER,
            GLES30.GL_DEPTH_ATTACHMENT,
            GLES30.GL_TEXTURE_2D,
            depthTexId,
            0
        )
        GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0)
        GLES30.glReadBuffer(GLES30.GL_NONE)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
    }

    fun updateLightMatrix(focusPos: Vec3, sunDir: Vec3, shadowQuality: Int) {
        if (shadowQuality <= 0) {
            activeSize = 0
            return
        }
        activeSize = when (shadowQuality) {
            1 -> 512
            2 -> 768
            else -> maxSize
        }.coerceAtMost(maxSize)

        orthoHalfSize = when (shadowQuality) {
            1 -> 30f // 60m x 60m focused cascade on MEDIUM -> crisp texels + ~60% fewer tree shadow casters!
            2 -> 40f // 80m x 80m cascade on HIGH
            else -> 48f // 96m x 96m cascade on ULTRA
        }

        val dir = sunDir.normalized()
        // Keep light elevation above horizon so shadows stay clean even at dusk
        val safeY = dir.y.coerceAtLeast(0.24f)
        val lightDir = Vec3(dir.x, safeY, dir.z).normalized()

        // Snap focus position to coarse texel grid to eliminate shadow crawling shimmer
        val texelWorld = (orthoHalfSize * 2f) / activeSize
        val snapStep = texelWorld * 4f
        val cx = floor(focusPos.x / snapStep) * snapStep
        val cy = floor(focusPos.y / snapStep) * snapStep
        val cz = floor(focusPos.z / snapStep) * snapStep

        val eyeX = cx + lightDir.x * 78f
        val eyeY = cy + lightDir.y * 78f
        val eyeZ = cz + lightDir.z * 78f

        Matrix.setLookAtM(
            lightViewMatrix, 0,
            eyeX, eyeY, eyeZ,
            cx, cy, cz,
            0f, 1f, 0f
        )
        Matrix.orthoM(
            lightProjMatrix, 0,
            -orthoHalfSize, orthoHalfSize,
            -orthoHalfSize, orthoHalfSize,
            4f, 175f
        )
        Matrix.multiplyMM(lightViewProjMatrix, 0, lightProjMatrix, 0, lightViewMatrix, 0)
    }

    fun beginShadowPass() {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboId)
        GLES30.glViewport(0, 0, activeSize, activeSize)
        GLES30.glEnable(GLES30.GL_SCISSOR_TEST)
        GLES30.glScissor(0, 0, activeSize, activeSize)
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glDisable(GLES30.GL_SCISSOR_TEST)
        GLES30.glColorMask(false, false, false, false)
        GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glPolygonOffset(2.4f, 4.0f)
    }

    fun endShadowPass(viewportW: Int, viewportH: Int) {
        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glColorMask(true, true, true, true)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, viewportW, viewportH)
    }

    fun bindForSampling(textureUnit: Int = 0) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + textureUnit)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, depthTexId)
    }

    fun release() {
        if (fboId != 0) {
            GLES30.glDeleteFramebuffers(1, intArrayOf(fboId), 0)
            fboId = 0
        }
        if (depthTexId != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(depthTexId), 0)
            depthTexId = 0
        }
    }
}

package com.example.game.graphics

import com.example.game.model.EnvironmentalEffectsLevel
import com.example.game.model.GraphicsPreset
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Immutable real-time performance snapshot emitted at 2 Hz for Developer Settings and HUD Profiler.
 * All metrics are measured directly on the GL render / physics thread (zero simulated values).
 */
data class PerformanceMetrics(
    val currentFps: Int = 60,
    val averageFps: Int = 60,
    val minFps: Int = 60,
    val frameTimeMs: Float = 16.6f,
    val p95FrameTimeMs: Float = 16.6f,
    val physicsTimeMs: Float = 0.0f,
    val drawCalls: Int = 0,
    val triangles: Int = 0,
    val memoryUsedMb: Int = 0,
    val memoryMaxMb: Int = 0,
    val renderScale: Float = 0.84f,
    val viewportW: Int = 1280,
    val viewportH: Int = 720,
    val shadowSize: Int = 512,
    val visibleTerrainChunks: Int = 0,
    val totalTerrainChunks: Int = 64,
    val visibleTrees: Int = 0,
    val visibleGrass: Int = 0,
    val activeParticles: Int = 0,
    val maxParticlesBudget: Int = 180,
    val grassDensityPct: Int = 58,
    val treeLod0Dist: Int = 40,
    val environmentalEffectsLabel: String = "Balanced",
    val adaptiveTier: Int = 0,
    val adaptiveEnabled: Boolean = true,
    val presetLabel: String = "AUTO",
    val activeQualityLabel: String = "MEDIUM",
    val transitionStateLabel: String = "STABLE"
)

/**
 * Effective per-frame rendering & environmental visual parameters computed by
 * [MobileGraphicsManager] (or legacy [AdaptiveQualityController]).
 * Strictly visual — never alters vehicle physics accuracy or multiplayer synchronization.
 */
class EffectiveQualityBudget {
    var resolutionScale: Float = 0.84f
    var treeDensity: Float = 0.68f
    var grassDensity: Float = 0.58f
    var grassMaxDist: Float = 72f
    var grassFarKeepFraction: Float = 0.34f
    var treeMaxDist: Float = 250f
    var treeLod0Dist: Float = 40f
    var treeLod1Dist: Float = 96f
    var maxParticles: Int = 180
    var rainParticleScale: Float = 0.85f
    var drawDistance: Float = 195f
    var shadowQuality: Int = 1
    var shaderQuality: Int = 1
    var environmentalEffects: EnvironmentalEffectsLevel = EnvironmentalEffectsLevel.BALANCED
    var foliageWindScale: Float = 0.88f
    var bushAndFernDensity: Float = 0.70f
    var waterfallMistEnabled: Boolean = true
}

/**
 * Zero-allocation frame-time & GPU workload accumulator + Hysteresis-stabilized
 * Adaptive Quality Controller targeting stable 30+ FPS on mid-range Android devices
 * (and 45-60 FPS on capable devices) without thrashing settings every frame.
 */
class AdaptiveQualityController {
    // 60-sample circular frame-time buffer (in milliseconds)
    private val frameTimesMs = FloatArray(60) { 16.67f }
    private var sampleCursor = 0
    private var sampleCount = 0

    // Rolling physics duration (ms)
    private var physicsMsAccum = 0f
    private var physicsSamples = 0
    private var lastAvgPhysicsMs = 0f

    // Current frame GPU counters (reset at start of each frame)
    var frameDrawCalls: Int = 0
        private set
    var frameTriangles: Int = 0
        private set
    var visibleTerrainChunks: Int = 0
    var totalTerrainChunks: Int = 64
    var visibleTrees: Int = 0
    var visibleGrass: Int = 0
    var activeParticles: Int = 0
    var activeShadowSize: Int = 0

    // Adaptive state with cooldown & hysteresis to avoid ping-pong oscillation
    var adaptiveTier: Int = 0
        private set
    private var lowFpsDurationSec = 0f
    private var highFpsDurationSec = 0f
    private var cooldownSec = 2.0f // warm-up grace period after startup / preset change

    private var publishTimer = 0f
    private var minFpsWindow = 120
    private var minFpsResetTimer = 0f

    val budget = EffectiveQualityBudget()

    fun beginFrame() {
        frameDrawCalls = 0
        frameTriangles = 0
        visibleTerrainChunks = 0
        visibleTrees = 0
        visibleGrass = 0
    }

    fun recordDraw(triangles: Int, calls: Int = 1) {
        frameDrawCalls += calls
        frameTriangles += triangles
    }

    fun recordPhysicsTimeNs(elapsedNs: Long) {
        physicsMsAccum += elapsedNs * 1e-6f
        physicsSamples++
    }

    fun onPresetChanged() {
        adaptiveTier = 0
        lowFpsDurationSec = 0f
        highFpsDurationSec = 0f
        cooldownSec = 2.5f
        minFpsWindow = 120
    }

    /**
     * Feeds real frame delta time into the rolling window and updates adaptive scaling
     * if sustained FPS drops below 29 FPS or recovers above 44 FPS.
     */
    fun recordFrameAndAdapt(
        dtSec: Float,
        preset: GraphicsPreset,
        adaptiveEnabled: Boolean
    ): Boolean {
        val frameMs = (dtSec * 1000f).coerceIn(1f, 250f)
        frameTimesMs[sampleCursor] = frameMs
        sampleCursor = (sampleCursor + 1) % frameTimesMs.size
        if (sampleCount < frameTimesMs.size) sampleCount++

        val instantFps = (1000f / frameMs).roundToInt().coerceIn(1, 120)
        if (instantFps < minFpsWindow) minFpsWindow = instantFps
        minFpsResetTimer += dtSec
        if (minFpsResetTimer >= 4.0f) {
            minFpsResetTimer = 0f
            minFpsWindow = instantFps
        }

        if (!adaptiveEnabled) {
            adaptiveTier = 0
            lowFpsDurationSec = 0f
            highFpsDurationSec = 0f
        } else {
            if (cooldownSec > 0f) {
                cooldownSec = max(0f, cooldownSec - dtSec)
            } else if (sampleCount >= 20) {
                val avgFps = computeAverageFps()
                if (avgFps < 29f && adaptiveTier < MAX_ADAPTIVE_TIER) {
                    lowFpsDurationSec += dtSec
                    highFpsDurationSec = 0f
                    if (lowFpsDurationSec >= 1.8f) {
                        adaptiveTier++
                        lowFpsDurationSec = 0f
                        cooldownSec = 3.5f
                    }
                } else if (avgFps >= 44f && adaptiveTier > 0) {
                    highFpsDurationSec += dtSec
                    lowFpsDurationSec = 0f
                    if (highFpsDurationSec >= 4.0f) {
                        adaptiveTier--
                        highFpsDurationSec = 0f
                        cooldownSec = 4.0f
                    }
                } else {
                    lowFpsDurationSec = max(0f, lowFpsDurationSec - dtSec * 0.5f)
                    highFpsDurationSec = max(0f, highFpsDurationSec - dtSec * 0.5f)
                }
            }
        }

        computeEffectiveBudget(preset, adaptiveTier)

        publishTimer += dtSec
        if (publishTimer >= 0.5f) {
            publishTimer = 0f
            if (physicsSamples > 0) {
                lastAvgPhysicsMs = physicsMsAccum / physicsSamples
                physicsMsAccum = 0f
                physicsSamples = 0
            }
            return true
        }
        return false
    }

    fun computeAverageFrameMs(): Float {
        if (sampleCount <= 0) return 16.67f
        var sum = 0f
        for (i in 0 until sampleCount) sum += frameTimesMs[i]
        return sum / sampleCount
    }

    fun computeAverageFps(): Float {
        val avgMs = computeAverageFrameMs()
        return (1000f / avgMs.coerceAtLeast(1f)).coerceIn(1f, 120f)
    }

    /**
     * Progressive 5-step mobile relief ladder:
     * - Tier 0: Full preset fidelity
     * - Tier 1: Trim grass distance (-18%) & particle count (-25%)
     * - Tier 2: Step down shadow quality by 1 & trim distant vegetation (-20%)
     * - Tier 3: Lower hardware resolution scale (-12%) & further trim grass/shadows
     * - Tier 4: Maximum mobile protection (resolution down to 0.62, shadows off, lean foliage/particles)
     */
    fun computeEffectiveBudget(preset: GraphicsPreset, tier: Int): EffectiveQualityBudget {
        val t = tier.coerceIn(0, MAX_ADAPTIVE_TIER)
        val grassDistScale = when (t) {
            0 -> 1.0f
            1 -> 0.82f
            2 -> 0.72f
            3 -> 0.60f
            else -> 0.48f
        }
        val grassDensityScale = when (t) {
            0 -> 1.0f
            1 -> 0.85f
            2 -> 0.70f
            3 -> 0.55f
            else -> 0.40f
        }
        val treeDensityScale = when (t) {
            0 -> 1.0f
            1 -> 0.94f
            2 -> 0.80f
            3 -> 0.68f
            else -> 0.55f
        }
        val particleScale = when (t) {
            0 -> 1.0f
            1 -> 0.75f
            2 -> 0.58f
            3 -> 0.42f
            else -> 0.28f
        }
        val resDelta = when (t) {
            0 -> 0f
            1 -> 0f
            2 -> -0.04f
            3 -> -0.11f
            else -> -0.18f
        }
        val shadowDrop = when (t) {
            0, 1 -> 0
            2 -> 1
            3 -> 2
            else -> 3
        }

        budget.resolutionScale = (preset.resolutionScale + resDelta).coerceIn(0.62f, 1.0f)
        budget.treeDensity = (preset.treeDensity * treeDensityScale).coerceIn(0.25f, 1.0f)
        budget.grassDensity = (preset.grassDensity * grassDensityScale).coerceIn(0.12f, 1.0f)
        budget.maxParticles = (preset.maxParticles * particleScale).roundToInt().coerceAtLeast(36)
        budget.drawDistance = (preset.drawDistance * (1f - t * 0.065f)).coerceAtLeast(125f)
        budget.shadowQuality = (preset.shadowQuality - shadowDrop).coerceIn(0, 3)
        budget.shaderQuality = (preset.ordinal - (if (t >= 3) 2 else if (t >= 2) 1 else 0)).coerceIn(0, 3)

        val baseGrassDist = when (preset) {
            GraphicsPreset.LOW -> 52f
            GraphicsPreset.MEDIUM -> 72f
            GraphicsPreset.HIGH -> 92f
            GraphicsPreset.ULTRA -> 112f
        }
        budget.grassMaxDist = (baseGrassDist * grassDistScale).coerceIn(34f, 114f)
        budget.treeMaxDist = budget.drawDistance + 55f
        budget.treeLod0Dist = when (preset) {
            GraphicsPreset.LOW -> 30f
            GraphicsPreset.MEDIUM -> 40f
            GraphicsPreset.HIGH -> 52f
            GraphicsPreset.ULTRA -> 64f
        } * (1f - t * 0.08f)
        budget.treeLod1Dist = (budget.treeLod0Dist * 2.35f).coerceIn(76f, 148f)
        return budget
    }

    fun buildMetricsSnapshot(
        preset: GraphicsPreset,
        adaptiveEnabled: Boolean,
        viewportW: Int,
        viewportH: Int
    ): PerformanceMetrics {
        val avgMs = computeAverageFrameMs()
        val avgFps = (1000f / avgMs.coerceAtLeast(1f)).roundToInt().coerceIn(1, 120)
        val latestIdx = (sampleCursor + frameTimesMs.size - 1) % frameTimesMs.size
        val curFps = (1000f / frameTimesMs[latestIdx].coerceAtLeast(1f)).roundToInt().coerceIn(1, 120)
        val rt = Runtime.getRuntime()
        val usedMb = ((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)).toInt()
        val maxMb = (rt.maxMemory() / (1024L * 1024L)).toInt()

        return PerformanceMetrics(
            currentFps = curFps,
            averageFps = avgFps,
            minFps = min(minFpsWindow, curFps),
            frameTimeMs = avgMs,
            physicsTimeMs = lastAvgPhysicsMs,
            drawCalls = frameDrawCalls,
            triangles = frameTriangles,
            memoryUsedMb = usedMb,
            memoryMaxMb = maxMb,
            renderScale = budget.resolutionScale,
            viewportW = viewportW,
            viewportH = viewportH,
            shadowSize = activeShadowSize,
            visibleTerrainChunks = visibleTerrainChunks,
            totalTerrainChunks = totalTerrainChunks,
            visibleTrees = visibleTrees,
            visibleGrass = visibleGrass,
            activeParticles = activeParticles,
            adaptiveTier = adaptiveTier,
            adaptiveEnabled = adaptiveEnabled,
            presetLabel = preset.label
        )
    }

    companion object {
        const val MAX_ADAPTIVE_TIER = 4
    }
}

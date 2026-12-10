package com.example.game.graphics

import com.example.game.model.EnvironmentalEffectsLevel
import com.example.game.model.GraphicsMode
import com.example.game.model.GraphicsPreset
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Stability state reported by [MobileGraphicsManager] for Developer Settings and HUD diagnostics.
 */
enum class QualityTransitionState(val label: String) {
    MANUAL_LOCKED("LOCKED"),
    WARMING_UP("CALIBRATING"),
    STABLE("STABLE"),
    MONITORING_DROP("WATCHING LOAD"),
    MONITORING_HEADROOM("HEADROOM"),
    COOLDOWN("STABILIZING"),
    CEILING_HOLD("ANTI-THRASH HOLD")
}

/**
 * Discrete calibrated graphics tier profile used by [MobileGraphicsManager] in AUTO mode
 * (7 levels: 0 = Eco-Low Relief up to 6 = Full Ultra) and mapped cleanly to the 4 manual presets.
 *
 * Strictly governs rendering & environmental visual budgets ONLY — never touches vehicle
 * physics timesteps, wheel-ground collision accuracy, or online multiplayer synchronization.
 */
data class GraphicsQualityProfile(
    val levelIndex: Int,
    val tierLabel: String,
    val resolutionScale: Float,
    val grassDensity: Float,
    val grassMaxDist: Float,
    val grassFarKeepFraction: Float,
    val treeDensity: Float,
    val treeLod0Dist: Float,
    val treeLod1Dist: Float,
    val treeMaxDist: Float,
    val shadowQuality: Int,        // 0 = Off, 1 = 512px, 2 = 768px PCF, 3 = 1024px PCF
    val maxParticles: Int,
    val rainParticleScale: Float,
    val environmentalEffects: EnvironmentalEffectsLevel,
    val shaderQuality: Int,        // 0..3 -> uQualityLevel for sky/terrain/water shaders
    val foliageWindScale: Float,   // 0..1 -> vertex wind animation strength
    val bushAndFernDensity: Float, // 0..1 -> secondary ground cover & shrubs
    val waterfallMistEnabled: Boolean,
    val drawDistance: Float
)

/**
 * Intelligent Mobile Graphics Manager for OFFROAD ODYSSEY.
 *
 * Monitors real hardware FPS, rolling mean frame time, EWMA smoothed frame time, and
 * 95th-percentile frame time (P95) on the GL render thread with zero per-frame allocations.
 *
 * Features:
 * - 4 strict manual presets (LOW, MEDIUM, HIGH, ULTRA) plus full-range intelligent AUTO mode.
 * - Dynamically scales all 6 visual subsystems:
 *   1. Hardware rendering resolution (`SurfaceHolder.setFixedSize`)
 *   2. Grass density & distance thinning
 *   3. 3-tier Tree LOD switching & forest density
 *   4. Dynamic shadow cascade quality (OFF / 512 / 768 / 1024)
 *   5. Pooled particle count (dust, mud, water splash, rain)
 *   6. Environmental effects (sky/water/terrain shader detail, foliage wind, shrubs/ferns, waterfall mist, view horizon)
 * - Stable, non-thrashing quality transitions via:
 *   - Warm-up calibration window (2.5s)
 *   - 60-sample rolling window + EWMA + P95 stutter check (ignores single-frame GC spikes)
 *   - Asymmetric hysteresis deadband (<28.5 FPS sustained 2.2s to step down; >=48 FPS & P95 <= 26ms sustained 5.0s to step up)
 *   - Post-transition cooldown lockouts (4.5s after downgrade, 6.0s after upgrade)
 *   - Oscillation damper / anti-ping-pong ceiling memory (20s hold if an upgraded level immediately drops back)
 *   - Smooth continuous visual interpolation (~1.2s ramp) for grass/tree/view distances while discrete GPU targets switch cleanly
 * - Zero coupling to vehicle physics or multiplayer sync: never degrades physics accuracy or network tick rate.
 */
class MobileGraphicsManager {

    // 60-sample circular real frame-time buffer (in ms) + scratch array for allocation-free P95 sorting
    private val frameTimesMs = FloatArray(WINDOW_SIZE) { 16.67f }
    private val sortedScratch = FloatArray(WINDOW_SIZE)
    private var sampleCursor = 0
    private var sampleCount = 0
    private var ewmaFrameMs = 16.67f
    private var lastP95Ms = 16.67f

    // Rolling physics duration (ms) — tracked strictly for diagnostics (physics itself is never throttled)
    private var physicsMsAccum = 0f
    private var physicsSamples = 0
    private var lastAvgPhysicsMs = 0f

    // Live per-frame GPU workload counters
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

    // Auto-mode state machine (Level 0..6, initialized at balanced Level 3 = MEDIUM)
    var activeAutoLevel: Int = DEFAULT_AUTO_LEVEL
        private set
    var transitionState: QualityTransitionState = QualityTransitionState.WARMING_UP
        private set
    var totalQualityTransitions: Int = 0
        private set

    private var lowFpsDurationSec = 0f
    private var highFpsDurationSec = 0f
    private var cooldownSec = WARMUP_COOLDOWN_SEC
    private var elapsedSessionSec = 0f

    // Anti-ping-pong memory: remember a recently failed upgrade level and enforce a ceiling hold
    private var lastUpgradeTargetLevel = -1
    private var lastUpgradeTimestampSec = -100f
    private var ceilingLevel = MAX_AUTO_LEVEL
    private var ceilingHoldRemainingSec = 0f

    // Telemetry publishing cadence (2 Hz) & 4-second rolling minimum FPS
    private var publishTimer = 0f
    private var minFpsWindow = 120
    private var minFpsResetTimer = 0f

    private var lastMode: GraphicsMode? = null
    private var lastManualPreset: GraphicsPreset? = null
    private var budgetInitialized = false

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

    /**
     * Resets transition timers cleanly when the user switches GraphicsMode (e.g. Manual -> AUTO).
     */
    fun onModeChanged(newMode: GraphicsMode, manualPreset: GraphicsPreset = GraphicsPreset.MEDIUM) {
        lastMode = newMode
        lastManualPreset = manualPreset
        lowFpsDurationSec = 0f
        highFpsDurationSec = 0f
        ceilingLevel = MAX_AUTO_LEVEL
        ceilingHoldRemainingSec = 0f
        lastUpgradeTargetLevel = -1
        minFpsWindow = 120
        if (newMode == GraphicsMode.AUTO) {
            activeAutoLevel = DEFAULT_AUTO_LEVEL
            cooldownSec = WARMUP_COOLDOWN_SEC
            transitionState = QualityTransitionState.WARMING_UP
        } else {
            cooldownSec = 0f
            transitionState = QualityTransitionState.MANUAL_LOCKED
        }
        val target = resolveTargetProfile(newMode, manualPreset)
        applyProfileImmediate(target)
        budgetInitialized = true
    }

    /**
     * Feeds real frame delta time (`dtSec` measured from `System.nanoTime()`), evaluates
     * stable hysteresis transitions in AUTO mode (or enforces exact lock in manual presets),
     * smoothly interpolates non-disruptive visual budgets, and returns `true` at 2 Hz when a
     * fresh [PerformanceMetrics] snapshot should be published.
     */
    fun recordFrameAndUpdate(
        dtSec: Float,
        mode: GraphicsMode,
        manualPreset: GraphicsPreset = GraphicsPreset.MEDIUM
    ): Boolean {
        val safeDt = dtSec.coerceIn(0.001f, 0.25f)
        elapsedSessionSec += safeDt

        if (lastMode != mode || (mode != GraphicsMode.AUTO && lastManualPreset != manualPreset)) {
            onModeChanged(mode, manualPreset)
        }

        val frameMs = (safeDt * 1000f).coerceIn(1f, 250f)
        frameTimesMs[sampleCursor] = frameMs
        sampleCursor = (sampleCursor + 1) % WINDOW_SIZE
        if (sampleCount < WINDOW_SIZE) sampleCount++

        // Exponentially weighted moving average smooths out transient 1-frame spikes
        ewmaFrameMs = if (sampleCount == 1) frameMs else (ewmaFrameMs * 0.92f + frameMs * 0.08f)

        val instantFps = (1000f / frameMs).roundToInt().coerceIn(1, 120)
        if (instantFps < minFpsWindow) minFpsWindow = instantFps
        minFpsResetTimer += safeDt
        if (minFpsResetTimer >= 4.0f) {
            minFpsResetTimer = 0f
            minFpsWindow = instantFps
        }

        // Tick anti-ping-pong ceiling hold timer
        if (ceilingHoldRemainingSec > 0f) {
            ceilingHoldRemainingSec = max(0f, ceilingHoldRemainingSec - safeDt)
            if (ceilingHoldRemainingSec <= 0f) {
                ceilingLevel = MAX_AUTO_LEVEL
            }
        }

        if (mode != GraphicsMode.AUTO) {
            lowFpsDurationSec = 0f
            highFpsDurationSec = 0f
            transitionState = QualityTransitionState.MANUAL_LOCKED
            val manualProfile = resolveTargetProfile(mode, manualPreset)
            applyProfileImmediate(manualProfile)
        } else {
            evaluateAutoTransitions(safeDt)
            val targetProfile = AUTO_PROFILES[activeAutoLevel]
            if (!budgetInitialized) {
                applyProfileImmediate(targetProfile)
                budgetInitialized = true
            } else {
                blendContinuousVisuals(targetProfile, safeDt)
            }
        }

        publishTimer += safeDt
        if (publishTimer >= 0.5f) {
            publishTimer = 0f
            lastP95Ms = computeP95FrameMs()
            if (physicsSamples > 0) {
                lastAvgPhysicsMs = physicsMsAccum / physicsSamples
                physicsMsAccum = 0f
                physicsSamples = 0
            }
            return true
        }
        return false
    }

    private fun evaluateAutoTransitions(dtSec: Float) {
        if (cooldownSec > 0f) {
            cooldownSec = max(0f, cooldownSec - dtSec)
            transitionState = if (sampleCount < MIN_SAMPLES_FOR_ADAPT) {
                QualityTransitionState.WARMING_UP
            } else {
                QualityTransitionState.COOLDOWN
            }
            return
        }

        if (sampleCount < MIN_SAMPLES_FOR_ADAPT) {
            transitionState = QualityTransitionState.WARMING_UP
            return
        }

        val avgMs = computeAverageFrameMs()
        val avgFps = 1000f / avgMs.coerceAtLeast(1f)
        val ewmaFps = 1000f / ewmaFrameMs.coerceAtLeast(1f)
        // Require BOTH rolling window and EWMA to agree so 1-2 frame stutters never trigger shifts
        val effectiveLowFps = max(avgFps, ewmaFps)
        val effectiveHighFps = min(avgFps, ewmaFps)

        if (effectiveLowFps < DOWNGRADE_FPS_THRESHOLD && activeAutoLevel > 0) {
            lowFpsDurationSec += dtSec
            highFpsDurationSec = max(0f, highFpsDurationSec - dtSec * 1.5f)
            transitionState = QualityTransitionState.MONITORING_DROP

            if (lowFpsDurationSec >= DOWNGRADE_HOLD_SEC) {
                val previousLevel = activeAutoLevel
                // Only drop 2 levels at once if sustained FPS is critically low (<21 FPS)
                val stepDrop = if (effectiveLowFps < SEVERE_FPS_THRESHOLD && activeAutoLevel >= 2) 2 else 1
                activeAutoLevel = max(0, activeAutoLevel - stepDrop)
                lowFpsDurationSec = 0f
                highFpsDurationSec = 0f
                cooldownSec = DOWNGRADE_COOLDOWN_SEC
                totalQualityTransitions++

                // Anti-ping-pong check: if we recently upgraded to previousLevel and had to drop back,
                // lock ceiling below previousLevel for 20s to prevent oscillation.
                if (previousLevel == lastUpgradeTargetLevel &&
                    (elapsedSessionSec - lastUpgradeTimestampSec) <= OSCILLATION_WINDOW_SEC
                ) {
                    ceilingLevel = min(ceilingLevel, activeAutoLevel)
                    ceilingHoldRemainingSec = CEILING_HOLD_SEC
                    transitionState = QualityTransitionState.CEILING_HOLD
                } else {
                    transitionState = QualityTransitionState.COOLDOWN
                }
            }
        } else if (effectiveHighFps >= UPGRADE_FPS_THRESHOLD && activeAutoLevel < ceilingLevel) {
            val p95Ms = computeP95FrameMs()
            lastP95Ms = p95Ms
            if (p95Ms <= UPGRADE_MAX_P95_MS) {
                highFpsDurationSec += dtSec
                lowFpsDurationSec = max(0f, lowFpsDurationSec - dtSec * 1.5f)
                transitionState = QualityTransitionState.MONITORING_HEADROOM

                if (highFpsDurationSec >= UPGRADE_HOLD_SEC) {
                    activeAutoLevel = min(ceilingLevel, activeAutoLevel + 1)
                    highFpsDurationSec = 0f
                    lowFpsDurationSec = 0f
                    cooldownSec = UPGRADE_COOLDOWN_SEC
                    lastUpgradeTargetLevel = activeAutoLevel
                    lastUpgradeTimestampSec = elapsedSessionSec
                    totalQualityTransitions++
                    transitionState = QualityTransitionState.COOLDOWN
                }
            } else {
                // High average FPS but spiky P95 frame pacing -> stay stable instead of upgrading
                highFpsDurationSec = max(0f, highFpsDurationSec - dtSec * 0.5f)
                transitionState = QualityTransitionState.STABLE
            }
        } else {
            lowFpsDurationSec = max(0f, lowFpsDurationSec - dtSec * 0.5f)
            highFpsDurationSec = max(0f, highFpsDurationSec - dtSec * 0.5f)
            transitionState = if (ceilingHoldRemainingSec > 0f && activeAutoLevel >= ceilingLevel) {
                QualityTransitionState.CEILING_HOLD
            } else {
                QualityTransitionState.STABLE
            }
        }
    }

    fun resolveTargetProfile(mode: GraphicsMode, manualPreset: GraphicsPreset = GraphicsPreset.MEDIUM): GraphicsQualityProfile {
        return when (mode) {
            GraphicsMode.AUTO -> AUTO_PROFILES[activeAutoLevel.coerceIn(0, MAX_AUTO_LEVEL)]
            GraphicsMode.LOW -> MANUAL_PROFILES.getValue(GraphicsPreset.LOW)
            GraphicsMode.MEDIUM -> MANUAL_PROFILES.getValue(GraphicsPreset.MEDIUM)
            GraphicsMode.HIGH -> MANUAL_PROFILES.getValue(GraphicsPreset.HIGH)
            GraphicsMode.ULTRA -> MANUAL_PROFILES.getValue(GraphicsPreset.ULTRA)
        }
    }

    private fun applyProfileImmediate(profile: GraphicsQualityProfile) {
        budget.resolutionScale = profile.resolutionScale
        budget.grassDensity = profile.grassDensity
        budget.grassMaxDist = profile.grassMaxDist
        budget.grassFarKeepFraction = profile.grassFarKeepFraction
        budget.treeDensity = profile.treeDensity
        budget.treeLod0Dist = profile.treeLod0Dist
        budget.treeLod1Dist = profile.treeLod1Dist
        budget.treeMaxDist = profile.treeMaxDist
        budget.shadowQuality = profile.shadowQuality
        budget.maxParticles = profile.maxParticles
        budget.rainParticleScale = profile.rainParticleScale
        budget.environmentalEffects = profile.environmentalEffects
        budget.shaderQuality = profile.shaderQuality
        budget.foliageWindScale = profile.foliageWindScale
        budget.bushAndFernDensity = profile.bushAndFernDensity
        budget.waterfallMistEnabled = profile.waterfallMistEnabled
        budget.drawDistance = profile.drawDistance
    }

    /**
     * Discrete GPU resources (hardware framebuffer scale, shadow map cascade, shader path) switch
     * cleanly once per stabilized tier transition, while continuous distances & densities ramp
     * smoothly over ~1.2s so foliage & horizon never pop abruptly during driving.
     */
    private fun blendContinuousVisuals(target: GraphicsQualityProfile, dtSec: Float) {
        val alpha = (dtSec * 2.4f).coerceIn(0.02f, 1.0f)

        // Discrete GPU targets switch cleanly on tier change (never per-frame thrashing)
        budget.resolutionScale = target.resolutionScale
        budget.shadowQuality = target.shadowQuality
        budget.shaderQuality = target.shaderQuality
        budget.environmentalEffects = target.environmentalEffects
        budget.waterfallMistEnabled = target.waterfallMistEnabled

        // Continuous visual parameters ease smoothly toward target
        budget.grassDensity = lerpSnap(budget.grassDensity, target.grassDensity, alpha, 0.005f)
        budget.grassMaxDist = lerpSnap(budget.grassMaxDist, target.grassMaxDist, alpha, 0.25f)
        budget.grassFarKeepFraction = lerpSnap(budget.grassFarKeepFraction, target.grassFarKeepFraction, alpha, 0.005f)
        budget.treeDensity = lerpSnap(budget.treeDensity, target.treeDensity, alpha, 0.005f)
        budget.treeLod0Dist = lerpSnap(budget.treeLod0Dist, target.treeLod0Dist, alpha, 0.25f)
        budget.treeLod1Dist = lerpSnap(budget.treeLod1Dist, target.treeLod1Dist, alpha, 0.25f)
        budget.treeMaxDist = lerpSnap(budget.treeMaxDist, target.treeMaxDist, alpha, 0.5f)
        budget.drawDistance = lerpSnap(budget.drawDistance, target.drawDistance, alpha, 0.5f)
        budget.rainParticleScale = lerpSnap(budget.rainParticleScale, target.rainParticleScale, alpha, 0.01f)
        budget.foliageWindScale = lerpSnap(budget.foliageWindScale, target.foliageWindScale, alpha, 0.01f)
        budget.bushAndFernDensity = lerpSnap(budget.bushAndFernDensity, target.bushAndFernDensity, alpha, 0.005f)
        budget.maxParticles = lerpSnap(budget.maxParticles.toFloat(), target.maxParticles.toFloat(), alpha, 1.0f).roundToInt()
    }

    private fun lerpSnap(cur: Float, target: Float, alpha: Float, epsilon: Float): Float {
        return if (abs(target - cur) <= epsilon) target else cur + (target - cur) * alpha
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

    fun computeP95FrameMs(): Float {
        if (sampleCount <= 0) return 16.67f
        for (i in 0 until sampleCount) {
            sortedScratch[i] = frameTimesMs[i]
        }
        // Simple insertion sort on <=60 floats: zero allocations and sub-microsecond on JVM/ART
        for (i in 1 until sampleCount) {
            val key = sortedScratch[i]
            var j = i - 1
            while (j >= 0 && sortedScratch[j] > key) {
                sortedScratch[j + 1] = sortedScratch[j]
                j--
            }
            sortedScratch[j + 1] = key
        }
        val idx = ((sampleCount - 1) * 0.95f).roundToInt().coerceIn(0, sampleCount - 1)
        return sortedScratch[idx]
    }

    fun buildMetricsSnapshot(
        mode: GraphicsMode,
        manualPreset: GraphicsPreset,
        viewportW: Int,
        viewportH: Int
    ): PerformanceMetrics {
        val avgMs = computeAverageFrameMs()
        val p95Ms = computeP95FrameMs()
        lastP95Ms = p95Ms
        val avgFps = (1000f / avgMs.coerceAtLeast(1f)).roundToInt().coerceIn(1, 120)
        val latestIdx = (sampleCursor + WINDOW_SIZE - 1) % WINDOW_SIZE
        val curFps = (1000f / frameTimesMs[latestIdx].coerceAtLeast(1f)).roundToInt().coerceIn(1, 120)
        val rt = Runtime.getRuntime()
        val usedMb = ((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)).toInt()
        val maxMb = (rt.maxMemory() / (1024L * 1024L)).toInt()
        val activeProfile = resolveTargetProfile(mode, manualPreset)

        return PerformanceMetrics(
            currentFps = curFps,
            averageFps = avgFps,
            minFps = min(minFpsWindow, curFps),
            frameTimeMs = avgMs,
            p95FrameTimeMs = p95Ms,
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
            maxParticlesBudget = budget.maxParticles,
            grassDensityPct = (budget.grassDensity * 100f).roundToInt(),
            treeLod0Dist = budget.treeLod0Dist.roundToInt(),
            environmentalEffectsLabel = budget.environmentalEffects.label,
            adaptiveTier = if (mode == GraphicsMode.AUTO) (MAX_AUTO_LEVEL - activeAutoLevel).coerceIn(0, 6) else 0,
            adaptiveEnabled = mode == GraphicsMode.AUTO,
            presetLabel = mode.label,
            activeQualityLabel = activeProfile.tierLabel,
            transitionStateLabel = transitionState.label
        )
    }

    companion object {
        const val WINDOW_SIZE = 60
        const val MIN_SAMPLES_FOR_ADAPT = 24
        const val DEFAULT_AUTO_LEVEL = 3 // Balanced MEDIUM starting point
        const val MAX_AUTO_LEVEL = 6

        // Stability & hysteresis tuning (prevents rapid setting oscillation)
        const val DOWNGRADE_FPS_THRESHOLD = 28.5f
        const val SEVERE_FPS_THRESHOLD = 21.0f
        const val UPGRADE_FPS_THRESHOLD = 48.0f
        const val UPGRADE_MAX_P95_MS = 26.0f
        const val WARMUP_COOLDOWN_SEC = 2.5f
        const val DOWNGRADE_HOLD_SEC = 2.2f
        const val UPGRADE_HOLD_SEC = 5.0f
        const val DOWNGRADE_COOLDOWN_SEC = 4.5f
        const val UPGRADE_COOLDOWN_SEC = 6.0f
        const val OSCILLATION_WINDOW_SEC = 25.0f
        const val CEILING_HOLD_SEC = 20.0f

        /**
         * 7 progressive quality levels used in AUTO mode (from Level 0 Ultra-Low Mobile Relief
         * to Level 6 Full Ultra). Notice monotonic progression across all 6 visual subsystems.
         */
        val AUTO_PROFILES: List<GraphicsQualityProfile> = listOf(
            // Level 0: Emergency Mobile Relief (protects 30 FPS on entry-level GPUs)
            GraphicsQualityProfile(
                levelIndex = 0,
                tierLabel = "ECO LOW",
                resolutionScale = 0.62f,
                grassDensity = 0.16f,
                grassMaxDist = 36f,
                grassFarKeepFraction = 0.20f,
                treeDensity = 0.34f,
                treeLod0Dist = 24f,
                treeLod1Dist = 66f,
                treeMaxDist = 178f,
                shadowQuality = 0,
                maxParticles = 48,
                rainParticleScale = 0.35f,
                environmentalEffects = EnvironmentalEffectsLevel.MINIMAL,
                shaderQuality = 0,
                foliageWindScale = 0.35f,
                bushAndFernDensity = 0.25f,
                waterfallMistEnabled = false,
                drawDistance = 128f
            ),
            // Level 1: Low (matches Manual LOW)
            GraphicsQualityProfile(
                levelIndex = 1,
                tierLabel = "LOW",
                resolutionScale = 0.72f,
                grassDensity = 0.30f,
                grassMaxDist = 52f,
                grassFarKeepFraction = 0.26f,
                treeDensity = 0.42f,
                treeLod0Dist = 30f,
                treeLod1Dist = 78f,
                treeMaxDist = 200f,
                shadowQuality = 0,
                maxParticles = 90,
                rainParticleScale = 0.55f,
                environmentalEffects = EnvironmentalEffectsLevel.MINIMAL,
                shaderQuality = 0,
                foliageWindScale = 0.55f,
                bushAndFernDensity = 0.40f,
                waterfallMistEnabled = false,
                drawDistance = 145f
            ),
            // Level 2: Medium-Low (smooth bridge between LOW and MEDIUM)
            GraphicsQualityProfile(
                levelIndex = 2,
                tierLabel = "MED-LOW",
                resolutionScale = 0.78f,
                grassDensity = 0.44f,
                grassMaxDist = 62f,
                grassFarKeepFraction = 0.30f,
                treeDensity = 0.56f,
                treeLod0Dist = 35f,
                treeLod1Dist = 88f,
                treeMaxDist = 225f,
                shadowQuality = 1,
                maxParticles = 135,
                rainParticleScale = 0.72f,
                environmentalEffects = EnvironmentalEffectsLevel.BALANCED,
                shaderQuality = 1,
                foliageWindScale = 0.75f,
                bushAndFernDensity = 0.56f,
                waterfallMistEnabled = true,
                drawDistance = 170f
            ),
            // Level 3: Medium (matches Manual MEDIUM — default Auto start)
            GraphicsQualityProfile(
                levelIndex = 3,
                tierLabel = "MEDIUM",
                resolutionScale = 0.84f,
                grassDensity = 0.58f,
                grassMaxDist = 72f,
                grassFarKeepFraction = 0.34f,
                treeDensity = 0.68f,
                treeLod0Dist = 40f,
                treeLod1Dist = 96f,
                treeMaxDist = 250f,
                shadowQuality = 1,
                maxParticles = 180,
                rainParticleScale = 0.85f,
                environmentalEffects = EnvironmentalEffectsLevel.BALANCED,
                shaderQuality = 1,
                foliageWindScale = 0.88f,
                bushAndFernDensity = 0.70f,
                waterfallMistEnabled = true,
                drawDistance = 195f
            ),
            // Level 4: Medium-High (smooth bridge to HIGH)
            GraphicsQualityProfile(
                levelIndex = 4,
                tierLabel = "MED-HIGH",
                resolutionScale = 0.90f,
                grassDensity = 0.72f,
                grassMaxDist = 82f,
                grassFarKeepFraction = 0.38f,
                treeDensity = 0.78f,
                treeLod0Dist = 46f,
                treeLod1Dist = 110f,
                treeMaxDist = 272f,
                shadowQuality = 2,
                maxParticles = 230,
                rainParticleScale = 0.95f,
                environmentalEffects = EnvironmentalEffectsLevel.RICH,
                shaderQuality = 2,
                foliageWindScale = 0.95f,
                bushAndFernDensity = 0.82f,
                waterfallMistEnabled = true,
                drawDistance = 218f
            ),
            // Level 5: High (matches Manual HIGH)
            GraphicsQualityProfile(
                levelIndex = 5,
                tierLabel = "HIGH",
                resolutionScale = 0.94f,
                grassDensity = 0.82f,
                grassMaxDist = 92f,
                grassFarKeepFraction = 0.42f,
                treeDensity = 0.88f,
                treeLod0Dist = 52f,
                treeLod1Dist = 122f,
                treeMaxDist = 295f,
                shadowQuality = 2,
                maxParticles = 280,
                rainParticleScale = 1.0f,
                environmentalEffects = EnvironmentalEffectsLevel.RICH,
                shaderQuality = 2,
                foliageWindScale = 1.0f,
                bushAndFernDensity = 0.92f,
                waterfallMistEnabled = true,
                drawDistance = 240f
            ),
            // Level 6: Ultra (matches Manual ULTRA)
            GraphicsQualityProfile(
                levelIndex = 6,
                tierLabel = "ULTRA",
                resolutionScale = 1.00f,
                grassDensity = 1.00f,
                grassMaxDist = 112f,
                grassFarKeepFraction = 0.50f,
                treeDensity = 1.00f,
                treeLod0Dist = 64f,
                treeLod1Dist = 148f,
                treeMaxDist = 345f,
                shadowQuality = 3,
                maxParticles = 400,
                rainParticleScale = 1.15f,
                environmentalEffects = EnvironmentalEffectsLevel.CINEMATIC,
                shaderQuality = 3,
                foliageWindScale = 1.0f,
                bushAndFernDensity = 1.0f,
                waterfallMistEnabled = true,
                drawDistance = 290f
            )
        )

        val MANUAL_PROFILES: Map<GraphicsPreset, GraphicsQualityProfile> = mapOf(
            GraphicsPreset.LOW to AUTO_PROFILES[1],
            GraphicsPreset.MEDIUM to AUTO_PROFILES[3],
            GraphicsPreset.HIGH to AUTO_PROFILES[5],
            GraphicsPreset.ULTRA to AUTO_PROFILES[6]
        )
    }
}

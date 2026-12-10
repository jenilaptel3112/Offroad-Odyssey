package com.example.game.world

import com.example.game.math.MathUtil
import com.example.game.math.Vec3
import com.example.game.model.TimeOfDay
import com.example.game.model.WeatherType
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/**
 * Manages atmospheric lighting, sun/moon elevation, sky gradients, fog density,
 * cloud coverage, rain intensity, wetness sheen, wind, and thunderstorm lightning flashes.
 */
class WeatherSystem {
    var targetWeather: WeatherType = WeatherType.SUNNY
    var targetTimeOfDay: TimeOfDay = TimeOfDay.DAY
    var autoTimeCycle: Boolean = false

    var currentHour: Float = TimeOfDay.DAY.normalizedHour
    var elapsedTime: Float = 0f

    // Smoothly interpolated atmospheric state read by Renderer, Physics & Audio
    val sunDirection = Vec3(0.45f, 0.66f, -0.58f)
    val sunColor = Vec3(1.12f, 1.00f, 0.82f)
    val skyZenithColor = Vec3(0.20f, 0.47f, 0.60f)
    val skyHorizonColor = Vec3(0.74f, 0.80f, 0.75f)
    val ambientSkyColor = Vec3(0.38f, 0.56f, 0.66f)
    val ambientGroundColor = Vec3(0.32f, 0.25f, 0.14f)
    val fogColor = Vec3(0.54f, 0.72f, 0.75f)

    var fogDensity: Float = 0.0030f
    var cloudCoverage: Float = 0.22f
    var rainIntensity: Float = 0f
    var wetness: Float = 0f
    var windStrength: Float = 0.28f
    var starVisibility: Float = 0f
    var sunsetFactor: Float = 0f // 0 = Sunny Golden-Turquoise, 1 = Magenta-Purple Burnt-Orange Sunset
    var lightningFlash: Float = 0f
    var thunderTriggerCount: Int = 0
        private set

    private var nextLightningTimer: Float = 5.5f

    fun update(dt: Float) {
        elapsedTime += dt

        // Time of day progression
        if (autoTimeCycle) {
            currentHour = (currentHour + dt * 0.14f) % 24f
        } else {
            val diff = targetTimeOfDay.normalizedHour - currentHour
            val wrappedDiff = when {
                diff > 12f -> diff - 24f
                diff < -12f -> diff + 24f
                else -> diff
            }
            currentHour = (currentHour + wrappedDiff * (1f - kotlin.math.exp((-2.4f * dt).toDouble()).toFloat()) + 24f) % 24f
        }

        // Weather targets
        val targetRain = when (targetWeather) {
            WeatherType.RAIN -> 0.72f
            WeatherType.THUNDERSTORM -> 1.0f
            else -> 0f
        }
        val targetClouds = when (targetWeather) {
            WeatherType.SUNNY -> 0.20f
            WeatherType.CLOUDY -> 0.68f
            WeatherType.FOG -> 0.58f
            WeatherType.RAIN -> 0.84f
            WeatherType.THUNDERSTORM -> 0.96f
        }
        val targetFog = when (targetWeather) {
            WeatherType.SUNNY -> 0.0029f
            WeatherType.CLOUDY -> 0.0044f
            WeatherType.RAIN -> 0.0072f
            WeatherType.FOG -> 0.0135f
            WeatherType.THUNDERSTORM -> 0.0088f
        }
        val targetWind = when (targetWeather) {
            WeatherType.SUNNY -> 0.28f
            WeatherType.CLOUDY -> 0.45f
            WeatherType.FOG -> 0.20f
            WeatherType.RAIN -> 0.70f
            WeatherType.THUNDERSTORM -> 1.0f
        }
        val targetWet = if (targetRain > 0.05f) 1.0f else if (targetWeather == WeatherType.FOG) 0.30f else 0f

        rainIntensity = MathUtil.damp(rainIntensity, targetRain, 1.8f, dt)
        cloudCoverage = MathUtil.damp(cloudCoverage, targetClouds, 1.5f, dt)
        fogDensity = MathUtil.damp(fogDensity, targetFog, 1.6f, dt)
        windStrength = MathUtil.damp(windStrength, targetWind, 1.5f, dt)
        wetness = MathUtil.damp(wetness, targetWet, if (targetWet > wetness) 0.55f else 0.22f, dt)

        // Lightning & thunder in Thunderstorm
        if (targetWeather == WeatherType.THUNDERSTORM) {
            nextLightningTimer -= dt
            if (nextLightningTimer <= 0f) {
                lightningFlash = 1.0f
                thunderTriggerCount++
                nextLightningTimer = 4.5f + Random.nextFloat() * 7.5f
            }
        }
        lightningFlash = max(0f, lightningFlash - dt * 3.8f)

        // Compute Sun/Moon angle from currentHour (6:00 sunrise -> 12:00 zenith -> 18:00 sunset)
        val sunAngle = ((currentHour - 6f) / 12f) * Math.PI.toFloat()
        val sunElev = sin(sunAngle)
        val sunHoriz = cos(sunAngle)
        val isNight = sunElev < -0.05f

        val dirX = sunHoriz * 0.80f
        val dirY = if (isNight) max(0.30f, -sunElev * 0.7f) else max(0.16f, sunElev * 0.88f)
        val dirZ = -0.58f
        sunDirection.set(dirX, dirY, dirZ).set(sunDirection.normalized())

        // Smooth day / sunset / night blend factors
        val dayFactor = MathUtil.smoothstep(-0.08f, 0.36f, sunElev)
        val goldenFactor = MathUtil.smoothstep(-0.10f, 0.14f, sunElev) * (1f - MathUtil.smoothstep(0.24f, 0.56f, sunElev))
        sunsetFactor = goldenFactor
        val stormDarken = 1f - cloudCoverage * 0.36f
        starVisibility = MathUtil.smoothstep(0.05f, -0.22f, sunElev) * (1f - cloudCoverage * 0.75f)

        // Stylized Painterly Palettes:
        // - SUNNY DAY: Airy pale cream-mint horizon, serene desaturated sky-teal zenith, warm sunlit glow
        // - SUNSET: Cinematic magenta-rose horizon, dusty lavender-violet zenith, fiery copper-orange sun
        // - ALPINE NIGHT: Deep moonlit glacial indigo
        val nightZenith = Vec3(0.03f, 0.06f, 0.14f)
        val dayZenith = Vec3(0.20f, 0.47f, 0.60f)
        val goldenZenith = Vec3(0.18f, 0.11f, 0.34f)

        val nightHorizon = Vec3(0.08f, 0.12f, 0.22f)
        val dayHorizon = Vec3(0.76f, 0.81f, 0.75f)
        val goldenHorizon = Vec3(0.92f, 0.32f, 0.44f)

        val nightSun = Vec3(0.26f, 0.36f, 0.54f)
        val daySun = Vec3(1.12f, 1.00f, 0.82f)
        val goldenSun = Vec3(1.24f, 0.48f, 0.22f)

        val nightFog = Vec3(0.07f, 0.11f, 0.20f)
        val dayFog = Vec3(0.54f, 0.72f, 0.75f)      // Powdery glacial blue-teal aerial mountain haze
        val goldenFog = Vec3(0.46f, 0.21f, 0.38f)   // Dreamy lavender-magenta valley sunset mist

        val baseZenith = Vec3.lerp(Vec3.lerp(nightZenith, dayZenith, dayFactor), goldenZenith, goldenFactor)
        val baseHorizon = Vec3.lerp(Vec3.lerp(nightHorizon, dayHorizon, dayFactor), goldenHorizon, goldenFactor)
        val baseSun = Vec3.lerp(Vec3.lerp(nightSun, daySun, dayFactor), goldenSun, goldenFactor)
        val baseFog = Vec3.lerp(Vec3.lerp(nightFog, dayFog, dayFactor), goldenFog, goldenFactor)

        // Overcast storm desaturation
        val overcastGrey = Vec3(0.44f, 0.50f, 0.53f) * MathUtil.lerp(0.24f, 1.0f, dayFactor)
        val overcastMix = MathUtil.smoothstep(0.45f, 0.96f, cloudCoverage) * 0.68f

        skyZenithColor.set(Vec3.lerp(baseZenith, overcastGrey * 0.76f, overcastMix))
        skyHorizonColor.set(Vec3.lerp(baseHorizon, overcastGrey * 1.10f, overcastMix))
        sunColor.set(baseSun * stormDarken)
        fogColor.set(Vec3.lerp(baseFog, overcastGrey * 0.96f, overcastMix))

        // Brief lightning illumination spike
        if (lightningFlash > 0.01f) {
            val flashVec = Vec3(0.75f, 0.84f, 1.0f) * (lightningFlash * 0.95f)
            skyZenithColor.addScaled(flashVec, 0.7f)
            skyHorizonColor.addScaled(flashVec, 0.8f)
            sunColor.addScaled(flashVec, 1.1f)
        }

        // Stylized shadow fill: soft sky-teal in Sunny Day, rich dusty purple-violet in Sunset (never black!)
        val dayAmbSky = Vec3(0.36f, 0.54f, 0.64f)
        val goldenAmbSky = Vec3(0.38f, 0.20f, 0.40f)
        val nightAmbSky = Vec3(0.09f, 0.14f, 0.24f)
        val ambSky = Vec3.lerp(Vec3.lerp(nightAmbSky, dayAmbSky, dayFactor), goldenAmbSky, goldenFactor)
        ambientSkyColor.set(Vec3.lerp(ambSky, overcastGrey * 0.72f, overcastMix))

        val dayAmbGround = Vec3(0.30f, 0.24f, 0.13f)
        val goldenAmbGround = Vec3(0.22f, 0.10f, 0.13f)
        val nightAmbGround = Vec3(0.05f, 0.07f, 0.11f)
        val ambGround = Vec3.lerp(Vec3.lerp(nightAmbGround, dayAmbGround, dayFactor), goldenAmbGround, goldenFactor)
        ambientGroundColor.set(ambGround * stormDarken)
    }

    /** Surface grip multiplier due to rain/wetness (1.0 dry -> 0.74 soaking wet) */
    fun surfaceGripMultiplier(): Float = 1f - wetness * 0.26f

    /** True when dusk/night/heavy storm makes headlights super helpful */
    fun isLowLight(): Boolean = currentHour < 6.8f || currentHour > 18.0f || targetWeather == WeatherType.THUNDERSTORM
}

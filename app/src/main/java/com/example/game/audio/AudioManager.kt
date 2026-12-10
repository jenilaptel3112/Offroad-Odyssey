package com.example.game.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.game.model.TerrainType
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Real-time procedural stereo PCM audio engine using native Android AudioTrack.
 * Synthesizes dynamic RPM-responsive 4x4 engine sound, exhaust rumble, braking hiss,
 * terrain tire audio (gravel crunch, mud squelch, water splash, snow hiss),
 * speed wind, forest pine ambience, bird chirps, rain hiss, and thunder rumbles.
 */
class AudioManager {
    @Volatile var masterVolume: Float = 0.8f
    @Volatile var engineVolume: Float = 0.85f
    @Volatile var effectsVolume: Float = 0.8f
    @Volatile var ambienceVolume: Float = 0.7f
    @Volatile var musicVolume: Float = 0.55f

    @Volatile private var rpm: Float = 850f
    @Volatile private var throttle: Float = 0f
    @Volatile private var braking: Float = 0f
    @Volatile private var speedKmh: Float = 0f
    @Volatile private var slip: Float = 0f
    @Volatile private var terrain: TerrainType = TerrainType.GRAVEL
    @Volatile private var waterDepth: Float = 0f
    @Volatile private var rainIntensity: Float = 0f
    @Volatile private var windStrength: Float = 0.25f
    @Volatile private var isDriving: Boolean = false
    @Volatile private var engineRunning: Boolean = true
    @Volatile private var hornActive: Boolean = false
    @Volatile private var thunderEnvelope: Float = 0f

    private var lastThunderCount = 0
    @Volatile private var running = false
    private var audioThread: Thread? = null
    private var audioTrack: AudioTrack? = null

    fun updateState(
        rpm: Float,
        throttle: Float,
        braking: Float,
        speedKmh: Float,
        slip: Float,
        terrain: TerrainType,
        waterDepth: Float,
        rainIntensity: Float,
        windStrength: Float,
        thunderCount: Int,
        isDriving: Boolean,
        engineRunning: Boolean = true,
        hornActive: Boolean = false
    ) {
        this.rpm = rpm
        this.throttle = throttle
        this.braking = braking
        this.speedKmh = speedKmh
        this.slip = slip
        this.terrain = terrain
        this.waterDepth = waterDepth
        this.rainIntensity = rainIntensity
        this.windStrength = windStrength
        this.isDriving = isDriving
        this.engineRunning = engineRunning
        this.hornActive = hornActive
        if (thunderCount != lastThunderCount) {
            lastThunderCount = thunderCount
            thunderEnvelope = 1.0f
        }
    }

    fun start() {
        if (running) return
        running = true
        audioThread = Thread(::runAudioLoop, "OffroadAudioSynth").apply {
            priority = Thread.MAX_PRIORITY
            isDaemon = true
            start()
        }
    }

    fun stop() {
        running = false
        try {
            audioThread?.join(250)
        } catch (_: InterruptedException) {
        }
        audioThread = null
        try {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.release()
        } catch (_: Throwable) {
        }
        audioTrack = null
    }

    private fun runAudioLoop() {
        val sampleRate = 22050
        val chunkFrames = 512
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(chunkFrames * 4)

        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Throwable) {
            running = false
            return
        }

        audioTrack = track
        try {
            track.play()
        } catch (_: Throwable) {
            running = false
            return
        }

        val pcm = ShortArray(chunkFrames)
        var enginePhase1 = 0.0
        var enginePhase2 = 0.0
        var enginePhase3 = 0.0
        var lfoPhase = 0.0
        var lowPassNoise = 0f
        var midPassNoise = 0f
        var rainNoiseLP = 0f
        var thunderLP = 0f
        var birdTimer = 3.5f
        var birdPhase = 0.0
        var birdActive = 0f
        var hornPhaseA = 0.0
        var hornPhaseB = 0.0
        var hornEnv = 0f
        var engineEnv = 1f
        var musicPhase1 = 0.0
        var musicPhase2 = 0.0
        var musicPhase3 = 0.0
        var musicLfo = 0.0

        val twoPi = 2.0 * PI
        val invSr = 1.0 / sampleRate

        while (running) {
            val master = masterVolume.coerceIn(0f, 1f)
            val engVol = engineVolume.coerceIn(0f, 1f) * (if (isDriving) 1.0f else 0.25f)
            val fxVol = effectsVolume.coerceIn(0f, 1f) * (if (isDriving) 1.0f else 0.0f)
            val ambVol = ambienceVolume.coerceIn(0f, 1f)
            val musVol = musicVolume.coerceIn(0f, 1f)
            val engOnTarget = if (engineRunning) 1f else 0f
            val hornTarget = if (hornActive && isDriving) 1f else 0f

            // Smooth engine fundamental frequency (4x4 V6/I6 growl: ~28Hz idle -> ~165Hz redline)
            val curRpm = rpm.coerceIn(700f, 6500f)
            val engFreq = 26.0 + (curRpm - 700.0) * 0.024
            val load = 0.35f + throttle * 0.65f
            val spdNorm = (speedKmh / 90f).coerceIn(0f, 1f)
            val curTerrain = terrain
            val curWater = waterDepth
            val curRain = rainIntensity
            val curWind = windStrength
            val curSlip = slip
            val curBrake = braking

            for (i in 0 until chunkFrames) {
                val white = Random.nextFloat() * 2f - 1f
                lowPassNoise += (white - lowPassNoise) * 0.045f
                midPassNoise += (white - midPassNoise) * 0.22f
                rainNoiseLP += (white - rainNoiseLP) * 0.35f
                thunderLP += (white - thunderLP) * 0.015f

                // Smooth engine ON/OFF and horn envelopes
                engineEnv += (engOnTarget - engineEnv) * 0.0018f
                hornEnv += (hornTarget - hornEnv) * 0.014f

                // 1. Multi-harmonic 4x4 engine synthesis
                enginePhase1 += engFreq * twoPi * invSr
                enginePhase2 += engFreq * 2.0 * twoPi * invSr
                enginePhase3 += engFreq * 3.01 * twoPi * invSr
                lfoPhase += 14.0 * twoPi * invSr
                if (enginePhase1 > twoPi) enginePhase1 -= twoPi
                if (enginePhase2 > twoPi) enginePhase2 -= twoPi
                if (enginePhase3 > twoPi) enginePhase3 -= twoPi
                if (lfoPhase > twoPi) lfoPhase -= twoPi

                val s1 = sin(enginePhase1).toFloat()
                val s2 = sin(enginePhase2).toFloat() * 0.52f
                val s3 = sin(enginePhase3).toFloat() * (0.22f + load * 0.30f)
                val pulse = 0.85f + 0.15f * sin(lfoPhase).toFloat()
                val rawEng = (s1 + s2 + s3) * pulse * (0.65f + load * 0.55f)
                val engineSample = (rawEng / (1f + kotlin.math.abs(rawEng) * 0.55f)) * 0.32f * engVol * engineEnv

                // 2. Terrain tire, braking & dual-tone 4x4 horn FX
                var fxSample = 0f
                if (spdNorm > 0.02f || curSlip > 0.15f) {
                    val rollLevel = (spdNorm * 0.7f + curSlip * 0.5f).coerceIn(0f, 1.2f)
                    fxSample += when {
                        curWater > 0.08f || curTerrain == TerrainType.WATER -> {
                            (white * 0.55f + midPassNoise * 0.65f) * rollLevel * 0.38f
                        }
                        curTerrain == TerrainType.MUD -> {
                            (lowPassNoise * 0.9f + midPassNoise * 0.4f) * rollLevel * 0.42f
                        }
                        curTerrain == TerrainType.GRAVEL || curTerrain == TerrainType.ROCK -> {
                            val crackle = if (kotlin.math.abs(white) > 0.88f) white * 0.8f else 0f
                            (midPassNoise * 0.5f + crackle * 0.35f) * rollLevel * 0.28f
                        }
                        else -> {
                            lowPassNoise * rollLevel * 0.22f
                        }
                    }
                }
                if (curBrake > 0.1f && spdNorm > 0.05f) {
                    fxSample += (midPassNoise - lowPassNoise) * curBrake * spdNorm * 0.28f
                }
                if (hornEnv > 0.002f) {
                    hornPhaseA += 415.0 * twoPi * invSr
                    hornPhaseB += 523.25 * twoPi * invSr
                    if (hornPhaseA > twoPi) hornPhaseA -= twoPi
                    if (hornPhaseB > twoPi) hornPhaseB -= twoPi
                    val hRaw = sin(hornPhaseA).toFloat() * 0.65f +
                        sin(hornPhaseB).toFloat() * 0.55f +
                        sin(hornPhaseA * 2.0).toFloat() * 0.18f
                    fxSample += (hRaw / (1f + kotlin.math.abs(hRaw) * 0.4f)) * 0.36f * hornEnv
                }
                fxSample *= fxVol

                // 3. Environmental ambience: Forest pine wind, gentle bird chirps, rain & thunder
                val windLevel = (0.12f + curWind * 0.22f + spdNorm * 0.28f)
                var ambSample = lowPassNoise * windLevel * 0.42f
                if (curRain > 0.05f) {
                    ambSample += (rainNoiseLP * 0.65f + white * 0.25f) * curRain * 0.24f
                }
                if (thunderEnvelope > 0.005f) {
                    ambSample += thunderLP * thunderEnvelope * 0.95f
                    thunderEnvelope *= 0.99992f
                }
                if (curRain < 0.2f) {
                    birdTimer -= invSr.toFloat()
                    if (birdTimer <= 0f) {
                        birdActive = 0.22f
                        birdTimer = 4.5f + Random.nextFloat() * 7.0f
                    }
                    if (birdActive > 0f) {
                        birdActive -= invSr.toFloat()
                        val chirpFreq = 2400.0 + sin(birdActive * 34.0) * 650.0
                        birdPhase += chirpFreq * twoPi * invSr
                        ambSample += sin(birdPhase).toFloat() * (birdActive / 0.22f) * 0.025f
                    }
                }
                ambSample *= ambVol

                // 4. Gentle alpine overland ambient music bed (warm open-fifth harmonic pad)
                var musicSample = 0f
                if (musVol > 0.01f) {
                    musicLfo += 0.08 * twoPi * invSr
                    if (musicLfo > twoPi) musicLfo -= twoPi
                    val breath = 0.55f + 0.45f * sin(musicLfo).toFloat()
                    musicPhase1 += 146.83 * twoPi * invSr // D3
                    musicPhase2 += 220.00 * twoPi * invSr // A3
                    musicPhase3 += 329.63 * twoPi * invSr // E4
                    if (musicPhase1 > twoPi) musicPhase1 -= twoPi
                    if (musicPhase2 > twoPi) musicPhase2 -= twoPi
                    if (musicPhase3 > twoPi) musicPhase3 -= twoPi
                    val pad = sin(musicPhase1).toFloat() * 0.52f +
                        sin(musicPhase2).toFloat() * 0.34f +
                        sin(musicPhase3).toFloat() * 0.14f * breath
                    musicSample = pad * 0.055f * musVol
                }

                val mixed = ((engineSample + fxSample + ambSample + musicSample) * master).coerceIn(-0.95f, 0.95f)
                pcm[i] = (mixed * 32000f).toInt().toShort()
            }

            try {
                track.write(pcm, 0, pcm.size)
            } catch (_: Throwable) {
                break
            }
        }
    }
}

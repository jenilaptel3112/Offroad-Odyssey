package com.example.game.graphics

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.game.audio.AudioManager
import com.example.game.camera.CameraController
import com.example.game.math.Vec3
import com.example.game.model.CameraMode
import com.example.game.model.ControlInput
import com.example.game.model.GameCatalog
import com.example.game.model.GameSettings
import com.example.game.model.GraphicsPreset
import com.example.game.model.PaintOption
import com.example.game.model.ScreenMode
import com.example.game.model.TerrainType
import com.example.game.model.VehicleBodyType
import com.example.game.model.VehicleSpec
import com.example.game.model.VehicleTelemetry
import com.example.game.model.Viewpoint
import com.example.game.model.WheelStyle
import com.example.game.multiplayer.InterpolatedRemoteVehicle
import com.example.game.multiplayer.ProjectedPlayerTag
import com.example.game.multiplayer.RemoteVehicleInterpolator
import com.example.game.physics.VehiclePhysics
import com.example.game.world.TerrainGenerator
import com.example.game.world.WeatherSystem
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * High-Performance OpenGL ES 3.0 Stylized Painterly Mobile Renderer featuring:
 * - Hardware resolution scaling driven by preset + hysteresis-stabilized AdaptiveQualityController
 * - 64-chunk frustum-culled 2-tier LOD terrain with crack-free seam stitching
 * - 3-tier geometric LOD + deterministic distance-based density thinning for trees & grass
 * - Shadow-frustum spatial culling + ultra-light LOD2 shadow silhouettes + dynamic 512/768/1024 cascades
 * - Quality-tiered fragment shaders (uQualityLevel) avoiding heavy ALU on mobile presets
 * - Zero per-frame heap allocations on render/cull paths & live real PerformanceMetrics telemetry
 */
class GameRenderer(
    val terrain: TerrainGenerator,
    val weather: WeatherSystem,
    val physics: VehiclePhysics,
    val camera: CameraController,
    val input: ControlInput,
    val audio: AudioManager,
    private val onTelemetry: (VehicleTelemetry) -> Unit,
    private val onViewpointDiscovered: (Viewpoint) -> Unit,
    private val onPerformanceMetrics: (PerformanceMetrics) -> Unit = {},
    private val onResolutionScaleChanged: (Float) -> Unit = {}
) : GLSurfaceView.Renderer {

    @Volatile var screenMode: ScreenMode = ScreenMode.MAIN_MENU
    @Volatile var isLocallyPaused: Boolean = false
    @Volatile var settings: GameSettings = GameSettings()
    @Volatile var selectedVehicle: VehicleSpec = GameCatalog.vehicles.first()
    @Volatile var selectedPaint: PaintOption = GameCatalog.paintOptions.first()
    @Volatile var selectedWheelStyle: WheelStyle = WheelStyle.ALLOY
    @Volatile var discoveredViewpointIds: Set<String> = setOf("vp_basecamp")

    // Online Multiplayer hooks (null in single-player -> zero overhead)
    @Volatile var multiplayerInterpolator: RemoteVehicleInterpolator? = null
    @Volatile var multiplayerLocalUid: String = ""
    @Volatile var onMultiplayerPhysicsTick: ((VehiclePhysics, Float, Float) -> Unit)? = null
    @Volatile var onRemoteTagsProjected: ((List<ProjectedPlayerTag>) -> Unit)? = null
    @Volatile var activeRemoteVehicles: List<InterpolatedRemoteVehicle> = emptyList()

    @Volatile private var pendingSpawn: Viewpoint? = null
    @Volatile private var pendingRawSpawn: Triple<Float, Float, Float>? = null
    @Volatile private var pendingResetInPlace: Boolean = false
    @Volatile private var pendingVehicleChange: VehicleSpec? = null

    private var shaders: ShaderPrograms? = null
    private val shadowMap = ShadowMap(1024)
    private val cullScratch = InstanceCullScratch(4600)
    val graphicsManager = MobileGraphicsManager()

    private var skyMesh: GpuMesh? = null
    private var distantMountainsMesh: GpuMesh? = null
    private var terrainChunkedMesh: TerrainChunkedMesh? = null
    private var waterMesh: GpuMesh? = null
    private var waterfallsMesh: GpuMesh? = null
    private var staticArchMesh: GpuMesh? = null
    private var garagePlatformMesh: GpuMesh? = null

    private var pineBatch: InstancedLodBatch? = null
    private var birchBatch: InstancedLodBatch? = null
    private var bushBatch: InstancedLodBatch? = null
    private var fernBatch: InstancedLodBatch? = null
    private var grassBatch: InstancedLodBatch? = null
    private var reedBatch: InstancedLodBatch? = null
    private var rockBatch: InstancedLodBatch? = null
    private var logBatch: InstancedLodBatch? = null
    private var postBatch: InstancedLodBatch? = null

    private val bodyMeshes = HashMap<VehicleBodyType, GpuMesh>()
    private val wheelMeshes = HashMap<WheelStyle, GpuMesh>()
    private var strutMesh: GpuMesh? = null
    private var steeringWheelMesh: GpuMesh? = null

    private val particles = ParticleSystem(460)

    private var viewportW = 1280
    private var viewportH = 720
    private var lastFrameNanos = 0L
    private var fpsFrameCount = 0
    private var fpsTimer = 0f
    private var currentFps = 60
    private var telemetryTimer = 0f
    private var mudDirtiness = 0.14f
    private var initStage = 0
    private var lastAppliedResScale = -1f
    private var hazardFlashTimer = 0f

    // Reusable model matrices & scratch objects (zero per-frame GC)
    private val matIdentity = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private val matModel = FloatArray(16)
    private val matTemp = FloatArray(16)
    private val matWheel = FloatArray(16)
    private val idleInput = ControlInput()
    private val scratchVehFwd = Vec3()
    private val scratchVehRight = Vec3()

    fun queueSpawnAt(vp: Viewpoint) { pendingSpawn = vp }
    fun queueSpawnAtCoordinates(x: Float, z: Float, yawRad: Float) { pendingRawSpawn = Triple(x, z, yawRad) }
    fun queueResetInPlace() { pendingResetInPlace = true }
    fun queueVehicleChange(spec: VehicleSpec) {
        selectedVehicle = spec
        pendingVehicleChange = spec
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        // Release any prior GL handles cleanly if EGL context was recreated
        releaseGpuResources()

        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)

        // Defer shader compilation & mesh uploads to progressive onDrawFrame stages so
        // SurfaceView posts its first frame in <5ms and never trips SurfaceSyncGroup's 1000ms timeout.
        initStage = 0
        lastFrameNanos = System.nanoTime()
    }

    fun releaseGpuResources() {
        if (initStage == 0) return
        shaders?.release(); shaders = null
        shadowMap.release()
        skyMesh?.release(); skyMesh = null
        distantMountainsMesh?.release(); distantMountainsMesh = null
        terrainChunkedMesh?.release(); terrainChunkedMesh = null
        waterMesh?.release(); waterMesh = null
        waterfallsMesh?.release(); waterfallsMesh = null
        staticArchMesh?.release(); staticArchMesh = null
        garagePlatformMesh?.release(); garagePlatformMesh = null
        pineBatch?.release(); pineBatch = null
        birchBatch?.release(); birchBatch = null
        bushBatch?.release(); bushBatch = null
        fernBatch?.release(); fernBatch = null
        grassBatch?.release(); grassBatch = null
        reedBatch?.release(); reedBatch = null
        rockBatch?.release(); rockBatch = null
        logBatch?.release(); logBatch = null
        postBatch?.release(); postBatch = null
        bodyMeshes.values.forEach { it.release() }; bodyMeshes.clear()
        wheelMeshes.values.forEach { it.release() }; wheelMeshes.clear()
        strutMesh?.release(); strutMesh = null
        steeringWheelMesh?.release(); steeringWheelMesh = null
        particles.release()
        initStage = 0
    }

    private fun drawLoadingSkyFrame() {
        weather.targetWeather = settings.weather
        weather.targetTimeOfDay = settings.timeOfDay
        weather.update(0.016f)
        val aspect = viewportW.toFloat() / viewportH.toFloat()
        camera.update(0.016f, screenMode, physics, terrain, aspect, 520f)
        GLES30.glViewport(0, 0, viewportW, viewportH)
        GLES30.glClearColor(weather.fogColor.x, weather.fogColor.y, weather.fogColor.z, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        drawSkyDome(camera.viewProjMatrix, 1f)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportW = width.coerceAtLeast(1)
        viewportH = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, viewportW, viewportH)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastFrameNanos) / 1_000_000_000.0f).coerceIn(0.001f, 0.05f)
        lastFrameNanos = now

        // Progressive GPU initialization: Stage 0 swaps a clean frame immediately (<2ms)
        if (initStage < 5) {
            when (initStage) {
                0 -> {
                    GLES30.glViewport(0, 0, viewportW, viewportH)
                    GLES30.glClearColor(0.06f, 0.09f, 0.07f, 1f)
                    GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
                    initStage = 1
                }
                1 -> {
                    shaders = ShaderPrograms()
                    shadowMap.initGpu()
                    skyMesh = MeshBuilder.buildSkyDome()
                    drawLoadingSkyFrame()
                    initStage = 2
                }
                2 -> {
                    distantMountainsMesh = MeshBuilder.buildDistantMountainsMesh()
                    terrainChunkedMesh = TerrainChunkedMesh.build(terrain)
                    waterMesh = MeshBuilder.buildWaterPlane(terrain)
                    waterfallsMesh = MeshBuilder.buildWaterfallsMesh(terrain.waterfalls)
                    drawLoadingSkyFrame()
                    initStage = 3
                }
                3 -> {
                    // Single merged static architecture draw call (bridges + cabins + lookout tower + pier + 9 viewpoints)
                    staticArchMesh = MeshBuilder.buildStaticWorldArchitectureMesh(terrain)
                    garagePlatformMesh = MeshBuilder.buildGaragePlatformMesh()
                    for (type in VehicleBodyType.entries) {
                        bodyMeshes[type] = VehicleMeshBuilder.buildVehicleBody(type)
                    }
                    for (style in WheelStyle.entries) {
                        wheelMeshes[style] = VehicleMeshBuilder.buildWheelMesh(style)
                    }
                    strutMesh = VehicleMeshBuilder.buildSuspensionStrutMesh()
                    steeringWheelMesh = VehicleMeshBuilder.buildSteeringWheelMesh()
                    drawLoadingSkyFrame()
                    initStage = 4
                }
                4 -> {
                    pineBatch = MeshBuilder.buildPineLodBatch(terrain.pineTrees)
                    birchBatch = MeshBuilder.buildBirchLodBatch(terrain.birchTrees)
                    bushBatch = MeshBuilder.buildBushLodBatch(terrain.bushes)
                    fernBatch = MeshBuilder.buildFernLodBatch(terrain.ferns)
                    grassBatch = MeshBuilder.buildGrassLodBatch(terrain.grassTufts)
                    reedBatch = MeshBuilder.buildReedLodBatch(terrain.reeds)
                    rockBatch = MeshBuilder.buildRockLodBatch(terrain)
                    logBatch = MeshBuilder.buildFallenLogLodBatch(terrain.fallenLogs)
                    postBatch = MeshBuilder.buildFencePostLodBatch(terrain.fencePosts)
                    particles.initGpu()
                    drawLoadingSkyFrame()
                    initStage = 5
                    lastFrameNanos = System.nanoTime()
                }
            }
            return
        }

        val sh = shaders ?: return
        graphicsManager.beginFrame()

        fpsFrameCount++
        fpsTimer += dt
        if (fpsTimer >= 0.5f) {
            currentFps = (fpsFrameCount / fpsTimer).toInt().coerceIn(1, 120)
            fpsFrameCount = 0
            fpsTimer = 0f
        }

        // Process pending UI actions on GL thread
        pendingVehicleChange?.let { newSpec ->
            physics.setVehicleSpec(newSpec, preservePosition = true)
            pendingVehicleChange = null
        }
        pendingSpawn?.let { vp ->
            physics.spawnAt(vp.x, vp.z, vp.spawnYawRad)
            camera.resetOrbit()
            pendingSpawn = null
        }
        pendingRawSpawn?.let { (sx, sz, syaw) ->
            physics.spawnAt(sx, sz, syaw)
            camera.resetOrbit()
            pendingRawSpawn = null
        }
        if (pendingResetInPlace) {
            physics.resetUprightInPlace()
            camera.resetOrbit()
            pendingResetInPlace = false
        }

        // Sync WeatherSystem & Intelligent Mobile Graphics Manager (real FPS & P95 frame-time)
        val curSettings = settings
        val shouldPublishMetrics = graphicsManager.recordFrameAndUpdate(
            dtSec = dt,
            mode = curSettings.graphicsMode,
            manualPreset = curSettings.graphicsPreset
        )
        val budget = graphicsManager.budget
        if (abs(budget.resolutionScale - lastAppliedResScale) >= 0.02f) {
            lastAppliedResScale = budget.resolutionScale
            onResolutionScaleChanged(budget.resolutionScale)
        }

        weather.targetWeather = curSettings.weather
        weather.targetTimeOfDay = curSettings.timeOfDay
        weather.autoTimeCycle = curSettings.autoTimeCycle
        weather.update(dt)
        hazardFlashTimer += dt

        physics.manualTransmission = curSettings.transmissionMode == com.example.game.model.TransmissionMode.MANUAL
        physics.steeringSensitivity = curSettings.steeringSensitivity
        camera.cameraSensitivity = curSettings.cameraSensitivity

        // Step Fixed-Timestep 90Hz Physics (STRICTLY independent of graphics quality/mode!)
        // In single-player, opening the Pause menu freezes local physics cleanly.
        // In online multiplayer, Pause is strictly local UI — physics & network sync stay live!
        val curMode = screenMode
        val isMultiplayerActive = multiplayerInterpolator != null && multiplayerLocalUid.isNotBlank()
        val pausePhysics = isLocallyPaused && !isMultiplayerActive
        val physStart = System.nanoTime()
        if (curMode == ScreenMode.PLAYING) {
            if (!pausePhysics) {
                val activeInput = if (isLocallyPaused) idleInput else input
                physics.step(dt, activeInput, weather, isMenuIdle = false)
                checkViewpointDiscovery()
                updateMudPatina(dt)
            }
        } else {
            physics.step(dt, idleInput, weather, isMenuIdle = true)
            if (curMode == ScreenMode.GARAGE) {
                mudDirtiness = (mudDirtiness - dt * 0.4f).coerceAtLeast(0.05f)
            }
        }
        graphicsManager.recordPhysicsTimeNs(System.nanoTime() - physStart)

        // Update Camera & Environmental Particles (scaled by graphics manager budget)
        val aspect = viewportW.toFloat() / viewportH.toFloat()
        camera.update(dt, curMode, physics, terrain, aspect, (budget.drawDistance + 290f).coerceAtLeast(520f))
        if (!pausePhysics) {
            particles.update(
                dt = dt,
                vehicle = physics,
                camPos = camera.position,
                weather = weather,
                maxBudget = budget.maxParticles,
                waterfalls = terrain.waterfalls,
                rainParticleScale = budget.rainParticleScale,
                waterfallMistEnabled = budget.waterfallMistEnabled
            )
        }

        // Update Audio Engine
        val avgSlip = (physics.suspension.wheels[0].slipIntensity + physics.suspension.wheels[1].slipIntensity +
            physics.suspension.wheels[2].slipIntensity + physics.suspension.wheels[3].slipIntensity) * 0.25f
        val brakeAudioLevel = when {
            input.handbrake -> 1f
            physics.conditionedBrake > 0.05f -> physics.conditionedBrake
            physics.forwardSpeedMs > 0.35f && (physics.conditionedReverse > 0.05f || physics.conditionedBrakeReverse > 0.05f) ->
                maxOf(physics.conditionedReverse, physics.conditionedBrakeReverse)
            else -> 0f
        }
        audio.masterVolume = curSettings.masterVolume
        audio.engineVolume = curSettings.engineVolume
        audio.effectsVolume = curSettings.effectsVolume
        audio.ambienceVolume = curSettings.ambienceVolume
        audio.musicVolume = curSettings.musicVolume
        audio.updateState(
            rpm = physics.rpm,
            throttle = if (isLocallyPaused) 0f else physics.conditionedThrottle,
            braking = if (isLocallyPaused) 0f else brakeAudioLevel,
            speedKmh = physics.speedKmh,
            slip = avgSlip,
            terrain = physics.dominantTerrain,
            waterDepth = physics.waterDepth,
            rainIntensity = weather.rainIntensity,
            windStrength = weather.windStrength,
            thunderCount = weather.thunderTriggerCount,
            isDriving = curMode == ScreenMode.PLAYING && !pausePhysics,
            engineRunning = physics.engineRunning,
            hornActive = !isLocallyPaused && input.hornActive
        )

        // Advance smooth remote multiplayer vehicles (no-op in single-player)
        val mpInterp = multiplayerInterpolator
        val remoteList = if (mpInterp != null && curMode == ScreenMode.PLAYING && multiplayerLocalUid.isNotBlank()) {
            mpInterp.stepAndBuildRenderList(multiplayerLocalUid, dt)
        } else {
            emptyList()
        }
        activeRemoteVehicles = remoteList

        // Emit UI telemetry at 15 Hz during gameplay, 1 Hz on main menu, paused on static menus
        val telemetryInterval = if (curMode == ScreenMode.PLAYING) 0.066f else 1.0f
        telemetryTimer += dt
        if (telemetryTimer >= telemetryInterval) {
            telemetryTimer = 0f
            if (curMode == ScreenMode.PLAYING || curMode == ScreenMode.MAIN_MENU) {
                onTelemetry(physics.buildTelemetry(currentFps))
            }
            if (curMode == ScreenMode.PLAYING) {
                val netBrake = kotlin.math.max(input.brake, input.brakeReverse)
                onMultiplayerPhysicsTick?.invoke(physics, if (isLocallyPaused) 0f else input.throttle, if (isLocallyPaused) 0f else netBrake)
                if (remoteList.isNotEmpty()) {
                    onRemoteTagsProjected?.invoke(projectRemotePlayerTags(remoteList, camera.viewProjMatrix))
                } else {
                    onRemoteTagsProjected?.invoke(emptyList())
                }
            }
        }

        val shadowStrength = when (budget.shadowQuality) {
            0 -> 0f
            1 -> 0.72f
            2 -> 0.88f
            else -> 1.0f
        }
        val shadowTapMode = if (budget.shadowQuality >= 2) 2.0f else 1.0f
        val shaderQualityF = budget.shaderQuality.toFloat()

        // ====== PASS 1: FRUSTUM-CULLED DIRECTIONAL SHADOW DEPTH PASS ======
        shadowMap.updateLightMatrix(physics.position, weather.sunDirection, budget.shadowQuality)
        graphicsManager.activeShadowSize = shadowMap.activeSize
        if (shadowStrength > 0.05f) {
            renderShadowPass(sh, budget.treeDensity, budget.shadowQuality)
        }
        val shadowUvScale = shadowMap.uvScale

        // ====== PASS 2: MAIN STYLIZED PAINTERLY RENDER PASS ======
        GLES30.glViewport(0, 0, viewportW, viewportH)
        GLES30.glClearColor(weather.fogColor.x, weather.fogColor.y, weather.fogColor.z, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        shadowMap.bindForSampling(0)
        val vp = camera.viewProjMatrix
        val lightVp = shadowMap.lightViewProjMatrix

        // 1. 64-Chunk Frustum-Culled 2-Tier LOD Painterly Green Valley Terrain
        drawTerrain(sh, vp, lightVp, budget.drawDistance, shaderQualityF, shadowStrength, shadowUvScale, shadowTapMode)

        // 1B. Multi-Layered Distant Alpine Mountain Range Panorama
        drawDistantMountains(sh, vp)

        // 2. Single-Draw-Call Merged Static World Architecture
        drawStaticWorldProps(sh, vp, lightVp, curMode, shadowStrength, shadowUvScale, shadowTapMode)

        // 3. Frustum-Culled 3-Tier LOD Instanced Pine/Birch Forests, Thinned Golden Grass & Boulders
        drawInstancedEnvironment(sh, vp, lightVp, budget, shadowStrength, shadowUvScale, shadowTapMode)

        // 4. Stylized Satin-Painterly 4x4 Vehicle + 4 Articulating Wheels + Suspension Struts + Remote Players
        drawVehicle(sh, vp, lightVp, curMode, shadowStrength, shadowUvScale, shadowTapMode)

        // 5. Painterly Atmospheric Sky Dome
        drawSkyDome(vp, shaderQualityF)

        // 6. Sparse Wet-Only Turquoise Lake & River Water
        drawWater(sh, vp, lightVp, shaderQualityF, shadowStrength, shadowUvScale, shadowTapMode)

        // 6B. Multi-Tier Animated 3D Cliff Waterfalls
        drawWaterfalls(sh, vp)

        // 7. Pooled 3D Particles
        val activeParts = particles.currentActiveCount
        graphicsManager.activeParticles = activeParts
        if (activeParts > 0) {
            particles.draw(sh, vp, camera.camRight, camera.camUp)
            graphicsManager.recordDraw(activeParts * 2)
        }

        // Publish real measured GPU/CPU metrics at 2 Hz for Developer Settings & Performance Panel
        if (shouldPublishMetrics) {
            onPerformanceMetrics(
                graphicsManager.buildMetricsSnapshot(
                    mode = curSettings.graphicsMode,
                    manualPreset = curSettings.graphicsPreset,
                    viewportW = viewportW,
                    viewportH = viewportH
                )
            )
        }
    }

    private fun updateMudPatina(dt: Float) {
        val speedNorm = (physics.speedKmh / 40f).coerceIn(0f, 1f)
        when {
            physics.waterDepth > 0.15f -> mudDirtiness = (mudDirtiness - dt * 0.45f).coerceAtLeast(0.05f)
            physics.dominantTerrain == TerrainType.MUD -> mudDirtiness = (mudDirtiness + dt * 0.28f * (0.25f + speedNorm)).coerceAtMost(1f)
            physics.dominantTerrain == TerrainType.GRAVEL -> mudDirtiness = (mudDirtiness + dt * 0.05f * speedNorm).coerceAtMost(0.55f)
            weather.rainIntensity > 0.3f -> mudDirtiness = (mudDirtiness - dt * 0.08f).coerceAtLeast(0.10f)
        }
    }

    private fun renderShadowPass(sh: ShaderPrograms, treeDensity: Float, shadowQuality: Int) {
        shadowMap.beginShadowPass()
        val lightVp = shadowMap.lightViewProjMatrix

        // 1. Solid shadow casters (Single merged architecture draw + Vehicle + 4 Wheels)
        GLES30.glUseProgram(sh.shadowSolidProgram)
        GLES30.glUniformMatrix4fv(sh.locShadowSolidLightVp, 1, false, lightVp, 0)

        GLES30.glUniformMatrix4fv(sh.locShadowSolidModel, 1, false, matIdentity, 0)
        staticArchMesh?.let { it.draw(); graphicsManager.recordDraw(it.indexCount / 3) }

        // Vehicle chassis & 4 wheels cast crisp real-time silhouette shadows
        physics.orientation.toMatrix4(matModel, physics.position.x, physics.position.y, physics.position.z)
        GLES30.glUniformMatrix4fv(sh.locShadowSolidModel, 1, false, matModel, 0)
        (bodyMeshes[physics.spec.bodyType] ?: bodyMeshes.values.firstOrNull())?.let {
            it.draw(); graphicsManager.recordDraw(it.indexCount / 3)
        }

        val wheelMesh = wheelMeshes[selectedWheelStyle] ?: wheelMeshes.values.firstOrNull()
        if (wheelMesh != null) {
            val wheelScale = physics.spec.wheelRadius / 0.48f
            for (w in physics.suspension.wheels) {
                Matrix.setIdentityM(matTemp, 0)
                Matrix.translateM(matTemp, 0, w.localAttach.x, w.localAttach.y - w.currentLength, w.localAttach.z)
                if (w.isFront) {
                    Matrix.rotateM(matTemp, 0, Math.toDegrees(w.steerAngleRad.toDouble()).toFloat(), 0f, 1f, 0f)
                }
                Matrix.scaleM(matTemp, 0, wheelScale, wheelScale, wheelScale)
                Matrix.multiplyMM(matWheel, 0, matModel, 0, matTemp, 0)
                GLES30.glUniformMatrix4fv(sh.locShadowSolidModel, 1, false, matWheel, 0)
                wheelMesh.draw()
                graphicsManager.recordDraw(wheelMesh.indexCount / 3)
            }
        }

        for (rv in activeRemoteVehicles) {
            rv.orientation.toMatrix4(matModel, rv.position.x, rv.position.y, rv.position.z)
            GLES30.glUniformMatrix4fv(sh.locShadowSolidModel, 1, false, matModel, 0)
            (bodyMeshes[rv.vehicleSpec.bodyType] ?: bodyMeshes.values.firstOrNull())?.let {
                it.draw(); graphicsManager.recordDraw(it.indexCount / 3)
            }
        }

        // 2. Shadow-frustum culled instanced trees/rocks (prefers ultra-light LOD2 silhouettes on MEDIUM!)
        GLES30.glUseProgram(sh.shadowInstancedProgram)
        GLES30.glUniformMatrix4fv(sh.locShadowInstLightVp, 1, false, lightVp, 0)
        val focusX = physics.position.x
        val focusZ = physics.position.z
        val shadowHalf = shadowMap.orthoHalfSize + 4f
        val ultraLightShadow = shadowQuality <= 1

        pineBatch?.let { b ->
            val tris = b.cullAndDrawShadow(focusX, focusZ, shadowHalf, treeDensity, 120, cullScratch, ultraLightShadow)
            if (tris > 0) graphicsManager.recordDraw(tris)
        }
        birchBatch?.let { b ->
            val tris = b.cullAndDrawShadow(focusX, focusZ, shadowHalf, treeDensity, 50, cullScratch, ultraLightShadow)
            if (tris > 0) graphicsManager.recordDraw(tris)
        }
        if (shadowQuality >= 2) {
            rockBatch?.let { b ->
                val tris = b.cullAndDrawShadow(focusX, focusZ, shadowHalf, 1.0f, 0, cullScratch, false)
                if (tris > 0) graphicsManager.recordDraw(tris)
            }
            logBatch?.let { b ->
                val tris = b.cullAndDrawShadow(focusX, focusZ, shadowHalf, 1.0f, 0, cullScratch, false)
                if (tris > 0) graphicsManager.recordDraw(tris)
            }
        }

        shadowMap.endShadowPass(viewportW, viewportH)
    }

    private fun checkViewpointDiscovery() {
        val vx = physics.position.x
        val vz = physics.position.z
        val known = discoveredViewpointIds
        for (vp in terrain.viewpoints) {
            if (vp.id in known) continue
            val dx = vx - vp.x
            val dz = vz - vp.z
            if (dx * dx + dz * dz < 16f * 16f) {
                discoveredViewpointIds = known + vp.id
                onViewpointDiscovered(vp)
                break
            }
        }
    }

    private fun drawSkyDome(vp: FloatArray, shaderQuality: Float) {
        val sh = shaders ?: return
        val mesh = skyMesh ?: return
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(false)
        GLES30.glUseProgram(sh.skyProgram)
        GLES30.glUniformMatrix4fv(sh.locSkyVp, 1, false, vp, 0)
        GLES30.glUniform3f(sh.locSkyCamPos, camera.position.x, camera.position.y, camera.position.z)
        GLES30.glUniform3f(sh.locSkyZenith, weather.skyZenithColor.x, weather.skyZenithColor.y, weather.skyZenithColor.z)
        GLES30.glUniform3f(sh.locSkyHorizon, weather.skyHorizonColor.x, weather.skyHorizonColor.y, weather.skyHorizonColor.z)
        GLES30.glUniform3f(sh.locSkySunDir, weather.sunDirection.x, weather.sunDirection.y, weather.sunDirection.z)
        GLES30.glUniform3f(sh.locSkySunColor, weather.sunColor.x, weather.sunColor.y, weather.sunColor.z)
        GLES30.glUniform1f(sh.locSkyCloudCov, weather.cloudCoverage)
        GLES30.glUniform1f(sh.locSkyTime, weather.elapsedTime)
        GLES30.glUniform1f(sh.locSkyStarVis, weather.starVisibility)
        GLES30.glUniform1f(sh.locSkyQuality, shaderQuality)
        mesh.draw()
        graphicsManager.recordDraw(mesh.indexCount / 3)
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    private fun drawDistantMountains(sh: ShaderPrograms, vp: FloatArray) {
        val mesh = distantMountainsMesh ?: return
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glUseProgram(sh.mountainProgram)
        GLES30.glUniformMatrix4fv(sh.locMtnVp, 1, false, vp, 0)
        GLES30.glUniform3f(sh.locMtnCamPos, camera.position.x, camera.position.y, camera.position.z)
        GLES30.glUniform3f(sh.locMtnSunDir, weather.sunDirection.x, weather.sunDirection.y, weather.sunDirection.z)
        GLES30.glUniform3f(sh.locMtnSunColor, weather.sunColor.x, weather.sunColor.y, weather.sunColor.z)
        GLES30.glUniform3f(sh.locMtnSkyZenith, weather.skyZenithColor.x, weather.skyZenithColor.y, weather.skyZenithColor.z)
        GLES30.glUniform3f(sh.locMtnSkyHorizon, weather.skyHorizonColor.x, weather.skyHorizonColor.y, weather.skyHorizonColor.z)
        GLES30.glUniform3f(sh.locMtnFogColor, weather.fogColor.x, weather.fogColor.y, weather.fogColor.z)
        GLES30.glUniform1f(sh.locMtnSunset, weather.sunsetFactor)
        mesh.draw()
        graphicsManager.recordDraw(mesh.indexCount / 3)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    private fun drawTerrain(
        sh: ShaderPrograms,
        vp: FloatArray,
        lightVp: FloatArray,
        drawDistance: Float,
        shaderQuality: Float,
        shadowStrength: Float,
        shadowUvScale: Float,
        shadowTapMode: Float
    ) {
        val mesh = terrainChunkedMesh ?: return
        GLES30.glUseProgram(sh.terrainProgram)
        GLES30.glUniform1i(sh.locTerrShadowMap, 0)
        GLES30.glUniformMatrix4fv(sh.locTerrVp, 1, false, vp, 0)
        GLES30.glUniformMatrix4fv(sh.locTerrLightVp, 1, false, lightVp, 0)
        GLES30.glUniform3f(sh.locTerrCamPos, camera.position.x, camera.position.y, camera.position.z)
        GLES30.glUniform3f(sh.locTerrSunDir, weather.sunDirection.x, weather.sunDirection.y, weather.sunDirection.z)
        GLES30.glUniform3f(sh.locTerrSunColor, weather.sunColor.x, weather.sunColor.y, weather.sunColor.z)
        GLES30.glUniform3f(sh.locTerrAmbSky, weather.ambientSkyColor.x, weather.ambientSkyColor.y, weather.ambientSkyColor.z)
        GLES30.glUniform3f(sh.locTerrAmbGround, weather.ambientGroundColor.x, weather.ambientGroundColor.y, weather.ambientGroundColor.z)
        GLES30.glUniform3f(sh.locTerrFogColor, weather.fogColor.x, weather.fogColor.y, weather.fogColor.z)
        GLES30.glUniform1f(sh.locTerrFogDensity, weather.fogDensity)
        GLES30.glUniform1f(sh.locTerrWetness, weather.wetness)
        GLES30.glUniform1f(sh.locTerrSunset, weather.sunsetFactor)

        val vehPos = physics.position
        physics.orientation.forwardInto(scratchVehFwd)
        physics.orientation.rightInto(scratchVehRight)
        val lightsActive = if (physics.headlightsOn || weather.isLowLight()) 1f else 0f
        GLES30.glUniform3f(sh.locTerrVehPos, vehPos.x, vehPos.y, vehPos.z)
        GLES30.glUniform3f(sh.locTerrVehFwd, scratchVehFwd.x, scratchVehFwd.y, scratchVehFwd.z)
        GLES30.glUniform3f(sh.locTerrVehRight, scratchVehRight.x, scratchVehRight.y, scratchVehRight.z)
        GLES30.glUniform1f(sh.locTerrHeadlights, lightsActive)
        GLES30.glUniform1f(sh.locTerrShadowStr, shadowStrength)
        GLES30.glUniform1f(sh.locTerrShadowUvScale, shadowUvScale)
        GLES30.glUniform1f(sh.locTerrShadowTapMode, shadowTapMode)
        GLES30.glUniform1f(sh.locTerrQuality, shaderQuality)

        val lodSwitchDist = (drawDistance * 0.42f).coerceIn(68f, 115f)
        mesh.drawVisible(
            camX = camera.position.x,
            camY = camera.position.y,
            camZ = camera.position.z,
            fwdX = camera.camForward.x,
            fwdY = camera.camForward.y,
            fwdZ = camera.camForward.z,
            cosHalfCone = camera.cullCosHalfCone,
            maxDist = drawDistance + 125f,
            lodSwitchDist = lodSwitchDist
        )
        graphicsManager.visibleTerrainChunks = mesh.lastChunksDrawn
        graphicsManager.totalTerrainChunks = mesh.chunks.size
        graphicsManager.recordDraw(mesh.lastTrianglesDrawn, mesh.lastChunksDrawn)
    }

    private fun drawInstancedEnvironment(
        sh: ShaderPrograms,
        vp: FloatArray,
        lightVp: FloatArray,
        budget: EffectiveQualityBudget,
        shadowStrength: Float,
        shadowUvScale: Float,
        shadowTapMode: Float
    ) {
        GLES30.glUseProgram(sh.instancedProgram)
        GLES30.glUniform1i(sh.locInstShadowMap, 0)
        GLES30.glUniformMatrix4fv(sh.locInstVp, 1, false, vp, 0)
        GLES30.glUniformMatrix4fv(sh.locInstLightVp, 1, false, lightVp, 0)
        GLES30.glUniform3f(sh.locInstCamPos, camera.position.x, camera.position.y, camera.position.z)
        GLES30.glUniform3f(sh.locInstSunDir, weather.sunDirection.x, weather.sunDirection.y, weather.sunDirection.z)
        GLES30.glUniform3f(sh.locInstSunColor, weather.sunColor.x, weather.sunColor.y, weather.sunColor.z)
        GLES30.glUniform3f(sh.locInstAmbSky, weather.ambientSkyColor.x, weather.ambientSkyColor.y, weather.ambientSkyColor.z)
        GLES30.glUniform3f(sh.locInstAmbGround, weather.ambientGroundColor.x, weather.ambientGroundColor.y, weather.ambientGroundColor.z)
        GLES30.glUniform3f(sh.locInstFogColor, weather.fogColor.x, weather.fogColor.y, weather.fogColor.z)
        GLES30.glUniform1f(sh.locInstFogDensity, weather.fogDensity)
        GLES30.glUniform1f(sh.locInstTime, weather.elapsedTime)
        GLES30.glUniform1f(sh.locInstWind, weather.windStrength * budget.foliageWindScale)
        GLES30.glUniform1f(sh.locInstSunset, weather.sunsetFactor)
        GLES30.glUniform1f(sh.locInstShadowStr, shadowStrength)
        GLES30.glUniform1f(sh.locInstShadowUvScale, shadowUvScale)
        GLES30.glUniform1f(sh.locInstShadowTapMode, shadowTapMode)

        val cx = camera.position.x; val cy = camera.position.y; val cz = camera.position.z
        val fx = camera.camForward.x; val fy = camera.camForward.y; val fz = camera.camForward.z
        val cone = camera.cullCosHalfCone

        val treeDensity = budget.treeDensity
        val grassDensity = budget.grassDensity
        val bushFernDensity = budget.bushAndFernDensity
        val treeMaxDist = budget.treeMaxDist
        val treeLod0Dist = budget.treeLod0Dist
        val treeLod1Dist = budget.treeLod1Dist
        val propMaxDist = (budget.drawDistance * 0.58f).coerceIn(82f, 145f)
        val grassMaxDist = budget.grassMaxDist
        val grassLod0Dist = grassMaxDist * 0.34f
        val grassLod1Dist = grassMaxDist * 0.66f
        val grassThinStart = grassMaxDist * 0.42f

        // 1. Rigid landscape props: Painterly Boulders, Fallen Logs & Trailside Fence Posts (Mode 0)
        GLES30.glUniform1f(sh.locInstFoliageMode, 0f)
        GLES30.glUniform1f(sh.locInstSway, 0f)
        GLES30.glUniform1f(sh.locInstAutumn, 0f)
        GLES30.glUniform1f(sh.locInstSubsurf, 0f)
        GLES30.glUniform1f(sh.locInstFadeStart, treeMaxDist - 24f)
        GLES30.glUniform1f(sh.locInstFadeEnd, treeMaxDist)
        rockBatch?.let { b ->
            b.cullAndDrawMain(cx, cy, cz, fx, fy, fz, cone, 1.0f, 0, treeMaxDist, treeMaxDist, cullScratch)
            graphicsManager.recordDraw(b.lastTrianglesDrawn, b.lastDrawCalls)
        }

        GLES30.glUniform1f(sh.locInstFadeStart, propMaxDist - 16f)
        GLES30.glUniform1f(sh.locInstFadeEnd, propMaxDist)
        logBatch?.let { b ->
            b.cullAndDrawMain(cx, cy, cz, fx, fy, fz, cone, 1.0f, 0, propMaxDist, propMaxDist, cullScratch)
            graphicsManager.recordDraw(b.lastTrianglesDrawn, b.lastDrawCalls)
        }
        postBatch?.let { b ->
            b.cullAndDrawMain(cx, cy, cz, fx, fy, fz, cone, 1.0f, 0, propMaxDist, propMaxDist, cullScratch)
            graphicsManager.recordDraw(b.lastTrianglesDrawn, b.lastDrawCalls)
        }

        // 2. Slender Feathery Alpine Pines + Golden Larches (Mode 1, 3-Tier LOD0/LOD1/LOD2!)
        GLES30.glUniform1f(sh.locInstFoliageMode, 1f)
        GLES30.glUniform1f(sh.locInstSway, 0.44f * budget.foliageWindScale)
        GLES30.glUniform1f(sh.locInstAutumn, 0f)
        GLES30.glUniform1f(sh.locInstSubsurf, 0.85f)
        GLES30.glUniform1f(sh.locInstFadeStart, treeMaxDist - 26f)
        GLES30.glUniform1f(sh.locInstFadeEnd, treeMaxDist)
        var treesDrawn = 0
        pineBatch?.let { b ->
            b.cullAndDrawMain(
                cx, cy, cz, fx, fy, fz, cone, treeDensity, 120,
                treeMaxDist, treeLod0Dist, cullScratch,
                lod1To2Dist = treeLod1Dist
            )
            graphicsManager.recordDraw(b.lastTrianglesDrawn, b.lastDrawCalls)
            treesDrawn += b.lastLod0Drawn + b.lastLod1Drawn + b.lastLod2Drawn
        }

        // 3. Sunlit Golden-Amber Valley Birches (Mode 3, 2-Tier LOD0/LOD1!)
        GLES30.glUniform1f(sh.locInstFoliageMode, 3f)
        GLES30.glUniform1f(sh.locInstSway, 0.56f * budget.foliageWindScale)
        GLES30.glUniform1f(sh.locInstAutumn, 1.0f)
        GLES30.glUniform1f(sh.locInstSubsurf, 0.95f)
        birchBatch?.let { b ->
            b.cullAndDrawMain(cx, cy, cz, fx, fy, fz, cone, treeDensity, 50, treeMaxDist, treeLod0Dist, cullScratch)
            graphicsManager.recordDraw(b.lastTrianglesDrawn, b.lastDrawCalls)
            treesDrawn += b.lastLod0Drawn + b.lastLod1Drawn
        }
        graphicsManager.visibleTrees = treesDrawn

        // 4. Woodland Shrubs & Bushes (Mode 3, scaled by environmental effects density)
        GLES30.glUniform1f(sh.locInstSway, 0.72f * budget.foliageWindScale)
        GLES30.glUniform1f(sh.locInstAutumn, 0f)
        GLES30.glUniform1f(sh.locInstSubsurf, 0.85f)
        GLES30.glUniform1f(sh.locInstFadeStart, propMaxDist - 18f)
        GLES30.glUniform1f(sh.locInstFadeEnd, propMaxDist)
        bushBatch?.let { b ->
            b.cullAndDrawMain(
                cx, cy, cz, fx, fy, fz, cone, bushFernDensity, 50, propMaxDist, propMaxDist, cullScratch,
                thinStartDist = propMaxDist * 0.55f, farKeepFraction = 0.45f
            )
            graphicsManager.recordDraw(b.lastTrianglesDrawn, b.lastDrawCalls)
        }

        // 5. Lakeside & Riverbank Reeds
        GLES30.glUniform1f(sh.locInstSway, 1.15f * budget.foliageWindScale)
        reedBatch?.let { b ->
            b.cullAndDrawMain(cx, cy, cz, fx, fy, fz, cone, bushFernDensity, 45, propMaxDist, propMaxDist, cullScratch)
            graphicsManager.recordDraw(b.lastTrianglesDrawn, b.lastDrawCalls)
        }

        // 6. Two-sided ground cover: Arching Ferns + 3-Tier LOD Distance-Thinned Golden/Burnt-Orange Grass!
        // Skip multi-tap PCF shadow sampling on two-sided grass blades below ULTRA -> huge mobile GPU fill-rate savings!
        if (grassDensity > 0.02f) {
            GLES30.glDisable(GLES30.GL_CULL_FACE)
            if (budget.shaderQuality < 3) {
                GLES30.glUniform1f(sh.locInstShadowStr, 0f)
            }
            GLES30.glUniform1f(sh.locInstSubsurf, 1.0f)
            GLES30.glUniform1f(sh.locInstFadeStart, grassMaxDist - 16f)
            GLES30.glUniform1f(sh.locInstFadeEnd, grassMaxDist)

            GLES30.glUniform1f(sh.locInstFoliageMode, 3f)
            GLES30.glUniform1f(sh.locInstSway, 1.05f * budget.foliageWindScale)
            fernBatch?.let { b ->
                b.cullAndDrawMain(
                    cx, cy, cz, fx, fy, fz, cone, bushFernDensity, 0,
                    grassMaxDist * 0.78f, grassMaxDist, cullScratch,
                    thinStartDist = grassMaxDist * 0.45f, farKeepFraction = 0.40f
                )
                graphicsManager.recordDraw(b.lastTrianglesDrawn, b.lastDrawCalls)
            }

            GLES30.glUniform1f(sh.locInstFoliageMode, 2f)
            GLES30.glUniform1f(sh.locInstSway, 1.38f * budget.foliageWindScale)
            grassBatch?.let { b ->
                b.cullAndDrawMain(
                    cx, cy, cz, fx, fy, fz, cone, grassDensity, 0,
                    grassMaxDist, grassLod0Dist, cullScratch,
                    lod1To2Dist = grassLod1Dist,
                    thinStartDist = grassThinStart,
                    farKeepFraction = budget.grassFarKeepFraction
                )
                graphicsManager.recordDraw(b.lastTrianglesDrawn, b.lastDrawCalls)
                graphicsManager.visibleGrass = b.lastLod0Drawn + b.lastLod1Drawn + b.lastLod2Drawn
            }
            GLES30.glEnable(GLES30.GL_CULL_FACE)
        }
    }

    private fun setupSolidUniforms(
        sh: ShaderPrograms,
        vp: FloatArray,
        lightVp: FloatArray,
        paintRgb: FloatArray,
        hlEmissive: Float,
        brkEmissive: Float,
        revEmissive: Float,
        shadowStrength: Float,
        shadowUvScale: Float,
        shadowTapMode: Float,
        dirtiness: Float
    ) {
        GLES30.glUseProgram(sh.solidProgram)
        GLES30.glUniform1i(sh.locSolidShadowMap, 0)
        GLES30.glUniformMatrix4fv(sh.locSolidVp, 1, false, vp, 0)
        GLES30.glUniformMatrix4fv(sh.locSolidLightVp, 1, false, lightVp, 0)
        GLES30.glUniform3f(sh.locSolidCamPos, camera.position.x, camera.position.y, camera.position.z)
        GLES30.glUniform3f(sh.locSolidSunDir, weather.sunDirection.x, weather.sunDirection.y, weather.sunDirection.z)
        GLES30.glUniform3f(sh.locSolidSunColor, weather.sunColor.x, weather.sunColor.y, weather.sunColor.z)
        GLES30.glUniform3f(sh.locSolidAmbSky, weather.ambientSkyColor.x, weather.ambientSkyColor.y, weather.ambientSkyColor.z)
        GLES30.glUniform3f(sh.locSolidAmbGround, weather.ambientGroundColor.x, weather.ambientGroundColor.y, weather.ambientGroundColor.z)
        GLES30.glUniform3f(sh.locSolidFogColor, weather.fogColor.x, weather.fogColor.y, weather.fogColor.z)
        GLES30.glUniform1f(sh.locSolidFogDensity, weather.fogDensity)
        GLES30.glUniform3f(sh.locSolidPaint, paintRgb[0], paintRgb[1], paintRgb[2])
        GLES30.glUniform1f(sh.locSolidHlEm, hlEmissive)
        GLES30.glUniform1f(sh.locSolidBrkEm, brkEmissive)
        GLES30.glUniform1f(sh.locSolidRevEm, revEmissive)
        GLES30.glUniform1f(sh.locSolidWetness, weather.wetness)
        GLES30.glUniform1f(sh.locSolidShadowStr, shadowStrength)
        GLES30.glUniform1f(sh.locSolidShadowUvScale, shadowUvScale)
        GLES30.glUniform1f(sh.locSolidShadowTapMode, shadowTapMode)
        GLES30.glUniform1f(sh.locSolidMud, dirtiness)
    }

    private fun drawStaticWorldProps(
        sh: ShaderPrograms,
        vp: FloatArray,
        lightVp: FloatArray,
        curMode: ScreenMode,
        shadowStrength: Float,
        shadowUvScale: Float,
        shadowTapMode: Float
    ) {
        setupSolidUniforms(sh, vp, lightVp, selectedPaint.rgb, 0f, 0f, 0f, shadowStrength, shadowUvScale, shadowTapMode, 0f)

        // Single batched draw call for all 3 bridges, 3 cabins, Fire Lookout Tower, pier & 9 viewpoints!
        GLES30.glUniformMatrix4fv(sh.locSolidModel, 1, false, matIdentity, 0)
        staticArchMesh?.let { it.draw(); graphicsManager.recordDraw(it.indexCount / 3) }

        // Garage Timber & Stone Showcase Turntable
        if (curMode == ScreenMode.GARAGE) {
            val groundY = terrain.sampleDriveSurfaceHeight(physics.position.x, physics.position.z)
            Matrix.setIdentityM(matModel, 0)
            Matrix.translateM(matModel, 0, physics.position.x, groundY + 0.04f, physics.position.z)
            GLES30.glUniformMatrix4fv(sh.locSolidModel, 1, false, matModel, 0)
            garagePlatformMesh?.let { it.draw(); graphicsManager.recordDraw(it.indexCount / 3) }
        }
    }

    private fun drawVehicle(
        sh: ShaderPrograms,
        vp: FloatArray,
        lightVp: FloatArray,
        curMode: ScreenMode,
        shadowStrength: Float,
        shadowUvScale: Float,
        shadowTapMode: Float
    ) {
        val hazardPulse = physics.hazardsOn && ((hazardFlashTimer * 2.2f).toInt() % 2 == 0)
        val hlOn = if (physics.headlightsOn || hazardPulse || weather.isLowLight() || curMode == ScreenMode.GARAGE) 1f else 0f
        val brkOn = if (input.handbrake || input.brake > 0.1f || hazardPulse || (input.brakeReverse > 0.1f && physics.forwardSpeedMs > 0.5f)) 1f else 0f
        val revOn = if (physics.forwardSpeedMs < -0.4f || physics.currentGear == "R") 1f else 0f

        setupSolidUniforms(sh, vp, lightVp, selectedPaint.rgb, hlOn, brkOn, revOn, shadowStrength, shadowUvScale, shadowTapMode, mudDirtiness)

        // 1. Vehicle Chassis Body
        physics.orientation.toMatrix4(matModel, physics.position.x, physics.position.y, physics.position.z)
        GLES30.glUniformMatrix4fv(sh.locSolidModel, 1, false, matModel, 0)
        (bodyMeshes[physics.spec.bodyType] ?: bodyMeshes.values.firstOrNull())?.let {
            it.draw(); graphicsManager.recordDraw(it.indexCount / 3)
        }

        // 2. Interior Rotating Steering Wheel (Cockpit Cam)
        if (curMode == ScreenMode.PLAYING && camera.mode == CameraMode.DASHBOARD) {
            Matrix.setIdentityM(matTemp, 0)
            Matrix.translateM(matTemp, 0, -0.36f, 0.98f, 0.25f)
            Matrix.rotateM(matTemp, 0, 22f, 1f, 0f, 0f)
            Matrix.rotateM(matTemp, 0, -physics.currentSteerVisual * 140f, 0f, 0f, 1f)
            Matrix.multiplyMM(matWheel, 0, matModel, 0, matTemp, 0)
            GLES30.glUniformMatrix4fv(sh.locSolidModel, 1, false, matWheel, 0)
            steeringWheelMesh?.let { it.draw(); graphicsManager.recordDraw(it.indexCount / 3) }
        }

        // 3. 4 Independently Articulating Wheels + Visible Coilover Suspension Struts
        val wheelMesh = wheelMeshes[selectedWheelStyle] ?: wheelMeshes.values.firstOrNull() ?: return
        val strut = strutMesh ?: return
        val wheelScale = physics.spec.wheelRadius / 0.48f

        for (w in physics.suspension.wheels) {
            val strutLen = w.currentLength.coerceIn(0.14f, 0.95f)
            Matrix.setIdentityM(matTemp, 0)
            Matrix.translateM(matTemp, 0, w.localAttach.x * 0.86f, w.localAttach.y - strutLen, w.localAttach.z)
            Matrix.scaleM(matTemp, 0, 1f, strutLen, 1f)
            Matrix.multiplyMM(matWheel, 0, matModel, 0, matTemp, 0)
            GLES30.glUniformMatrix4fv(sh.locSolidModel, 1, false, matWheel, 0)
            strut.draw()
            graphicsManager.recordDraw(strut.indexCount / 3)

            Matrix.setIdentityM(matTemp, 0)
            Matrix.translateM(matTemp, 0, w.localAttach.x, w.localAttach.y - w.currentLength, w.localAttach.z)
            if (w.isFront) {
                Matrix.rotateM(matTemp, 0, Math.toDegrees(w.steerAngleRad.toDouble()).toFloat(), 0f, 1f, 0f)
            }
            Matrix.rotateM(matTemp, 0, Math.toDegrees(w.spinAngleRad.toDouble()).toFloat(), 1f, 0f, 0f)
            Matrix.scaleM(matTemp, 0, wheelScale, wheelScale, wheelScale)
            Matrix.multiplyMM(matWheel, 0, matModel, 0, matTemp, 0)
            GLES30.glUniformMatrix4fv(sh.locSolidModel, 1, false, matWheel, 0)
            wheelMesh.draw()
            graphicsManager.recordDraw(wheelMesh.indexCount / 3)
        }

        // 4. Remote Online Multiplayer Players
        if (activeRemoteVehicles.isNotEmpty()) {
            drawRemoteVehicles(sh, vp, lightVp, shadowStrength, shadowUvScale, shadowTapMode)
        }
    }

    private fun drawRemoteVehicles(
        sh: ShaderPrograms,
        vp: FloatArray,
        lightVp: FloatArray,
        shadowStrength: Float,
        shadowUvScale: Float,
        shadowTapMode: Float
    ) {
        val strut = strutMesh ?: return
        val lowLight = weather.isLowLight()
        for (rv in activeRemoteVehicles) {
            val hlOn = if (rv.headlightsOn || lowLight) 1f else 0f
            val brkOn = if (rv.braking) 1f else 0f
            setupSolidUniforms(
                sh, vp, lightVp,
                rv.paint.rgb,
                hlOn, brkOn, 0f,
                shadowStrength, shadowUvScale, shadowTapMode,
                0.22f
            )

            rv.orientation.toMatrix4(matModel, rv.position.x, rv.position.y, rv.position.z)
            GLES30.glUniformMatrix4fv(sh.locSolidModel, 1, false, matModel, 0)
            (bodyMeshes[rv.vehicleSpec.bodyType] ?: bodyMeshes.values.firstOrNull())?.let {
                it.draw(); graphicsManager.recordDraw(it.indexCount / 3)
            }

            val wheelMesh = wheelMeshes[rv.wheelStyle] ?: wheelMeshes.values.firstOrNull() ?: continue
            val spec = rv.vehicleSpec
            val wheelScale = spec.wheelRadius / 0.48f
            val attachY = 0.08f
            for (i in 0..3) {
                val isFront = i < 2
                val isLeft = (i % 2) == 0
                val ax = if (isLeft) -spec.trackHalf else spec.trackHalf
                val az = if (isFront) spec.wheelbaseHalf else -spec.wheelbaseHalf
                val comp = rv.wheelCompressions.getOrElse(i) { 0.35f }.coerceIn(0f, 1f)
                val currentLen = (spec.suspensionRestLength * (1f - comp * 0.65f)).coerceIn(0.16f, 0.92f)

                Matrix.setIdentityM(matTemp, 0)
                Matrix.translateM(matTemp, 0, ax * 0.86f, attachY - currentLen, az)
                Matrix.scaleM(matTemp, 0, 1f, currentLen, 1f)
                Matrix.multiplyMM(matWheel, 0, matModel, 0, matTemp, 0)
                GLES30.glUniformMatrix4fv(sh.locSolidModel, 1, false, matWheel, 0)
                strut.draw()
                graphicsManager.recordDraw(strut.indexCount / 3)

                Matrix.setIdentityM(matTemp, 0)
                Matrix.translateM(matTemp, 0, ax, attachY - currentLen, az)
                if (isFront) {
                    Matrix.rotateM(matTemp, 0, Math.toDegrees(rv.steerAngleRad.toDouble()).toFloat(), 0f, 1f, 0f)
                }
                Matrix.rotateM(matTemp, 0, Math.toDegrees(rv.wheelSpinRad.toDouble()).toFloat(), 1f, 0f, 0f)
                Matrix.scaleM(matTemp, 0, wheelScale, wheelScale, wheelScale)
                Matrix.multiplyMM(matWheel, 0, matModel, 0, matTemp, 0)
                GLES30.glUniformMatrix4fv(sh.locSolidModel, 1, false, matWheel, 0)
                wheelMesh.draw()
                graphicsManager.recordDraw(wheelMesh.indexCount / 3)
            }
        }
    }

    private fun projectRemotePlayerTags(
        remotes: List<InterpolatedRemoteVehicle>,
        vp: FloatArray
    ): List<ProjectedPlayerTag> {
        val out = ArrayList<ProjectedPlayerTag>(remotes.size)
        val cx = camera.position.x
        val cy = camera.position.y
        val cz = camera.position.z
        for (rv in remotes) {
            val wx = rv.position.x
            val wy = rv.position.y + 2.45f
            val wz = rv.position.z
            val clipX = vp[0] * wx + vp[4] * wy + vp[8] * wz + vp[12]
            val clipY = vp[1] * wx + vp[5] * wy + vp[9] * wz + vp[13]
            val clipW = vp[3] * wx + vp[7] * wy + vp[11] * wz + vp[15]
            if (clipW <= 0.25f) continue
            val ndcX = clipX / clipW
            val ndcY = clipY / clipW
            if (ndcX < -1.05f || ndcX > 1.05f || ndcY < -1.05f || ndcY > 1.05f) continue
            val dx = wx - cx; val dy = wy - cy; val dz = wz - cz
            val dist = sqrt(dx * dx + dy * dy + dz * dz).roundToInt()
            if (dist > 240) continue
            out.add(
                ProjectedPlayerTag(
                    uid = rv.uid,
                    displayName = rv.displayName,
                    vehicleName = rv.vehicleSpec.name,
                    isHost = rv.isHost,
                    helpRequested = rv.helpRequested,
                    normalizedX = (ndcX * 0.5f + 0.5f).coerceIn(0.04f, 0.96f),
                    normalizedY = (0.5f - ndcY * 0.5f).coerceIn(0.06f, 0.90f),
                    distanceMeters = dist
                )
            )
        }
        return out
    }

    private fun drawWater(
        sh: ShaderPrograms,
        vp: FloatArray,
        lightVp: FloatArray,
        shaderQuality: Float,
        shadowStrength: Float,
        shadowUvScale: Float,
        shadowTapMode: Float
    ) {
        val mesh = waterMesh ?: return
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glUseProgram(sh.waterProgram)
        GLES30.glUniform1i(sh.locWaterShadowMap, 0)
        GLES30.glUniformMatrix4fv(sh.locWaterVp, 1, false, vp, 0)
        GLES30.glUniformMatrix4fv(sh.locWaterLightVp, 1, false, lightVp, 0)
        GLES30.glUniform3f(sh.locWaterCamPos, camera.position.x, camera.position.y, camera.position.z)
        GLES30.glUniform3f(sh.locWaterSunDir, weather.sunDirection.x, weather.sunDirection.y, weather.sunDirection.z)
        GLES30.glUniform3f(sh.locWaterSunColor, weather.sunColor.x, weather.sunColor.y, weather.sunColor.z)
        GLES30.glUniform3f(sh.locWaterSkyZenith, weather.skyZenithColor.x, weather.skyZenithColor.y, weather.skyZenithColor.z)
        GLES30.glUniform3f(sh.locWaterSkyHorizon, weather.skyHorizonColor.x, weather.skyHorizonColor.y, weather.skyHorizonColor.z)
        GLES30.glUniform3f(sh.locWaterFogColor, weather.fogColor.x, weather.fogColor.y, weather.fogColor.z)
        GLES30.glUniform1f(sh.locWaterFogDensity, weather.fogDensity)
        GLES30.glUniform1f(sh.locWaterTime, weather.elapsedTime)
        GLES30.glUniform1f(sh.locWaterSunset, weather.sunsetFactor)
        GLES30.glUniform1f(sh.locWaterShadowStr, shadowStrength)
        GLES30.glUniform1f(sh.locWaterShadowUvScale, shadowUvScale)
        GLES30.glUniform1f(sh.locWaterShadowTapMode, shadowTapMode)
        GLES30.glUniform1f(sh.locWaterQuality, shaderQuality)
        mesh.draw()
        graphicsManager.recordDraw(mesh.indexCount / 3)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun drawWaterfalls(sh: ShaderPrograms, vp: FloatArray) {
        if (terrain.waterfalls.isEmpty()) return
        val mesh = waterfallsMesh ?: return
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(false)
        GLES30.glUseProgram(sh.waterfallProgram)
        GLES30.glUniformMatrix4fv(sh.locWfVp, 1, false, vp, 0)
        GLES30.glUniform3f(sh.locWfCamPos, camera.position.x, camera.position.y, camera.position.z)
        GLES30.glUniform3f(sh.locWfSunDir, weather.sunDirection.x, weather.sunDirection.y, weather.sunDirection.z)
        GLES30.glUniform3f(sh.locWfSunColor, weather.sunColor.x, weather.sunColor.y, weather.sunColor.z)
        GLES30.glUniform3f(sh.locWfAmbSky, weather.ambientSkyColor.x, weather.ambientSkyColor.y, weather.ambientSkyColor.z)
        GLES30.glUniform3f(sh.locWfFogColor, weather.fogColor.x, weather.fogColor.y, weather.fogColor.z)
        GLES30.glUniform1f(sh.locWfFogDensity, weather.fogDensity)
        GLES30.glUniform1f(sh.locWfTime, weather.elapsedTime)
        mesh.draw()
        graphicsManager.recordDraw(mesh.indexCount / 3)
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_BLEND)
    }
}

package com.example.game.state

import android.app.Application
import android.view.KeyEvent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.game.audio.AudioManager
import com.example.game.camera.CameraController
import com.example.game.graphics.GameRenderer
import com.example.game.graphics.PerformanceMetrics
import com.example.game.model.CameraMode
import com.example.game.model.ControlInput
import com.example.game.model.GameCatalog
import com.example.game.model.GameSettings
import com.example.game.model.GraphicsMode
import com.example.game.model.GraphicsPreset
import com.example.game.model.PaintOption
import com.example.game.model.ScreenMode
import com.example.game.model.SteeringMode
import com.example.game.model.TimeOfDay
import com.example.game.model.VehicleSpec
import com.example.game.model.VehicleTelemetry
import com.example.game.model.Viewpoint
import com.example.game.model.WeatherType
import com.example.game.model.WheelStyle
import com.example.game.physics.VehiclePhysics
import com.example.game.world.TerrainGenerator
import com.example.game.world.WeatherSystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class WorldSession(
    val terrain: TerrainGenerator,
    val physics: VehiclePhysics,
    val renderer: GameRenderer
)

/**
 * Central MVVM ViewModel bridging the real-time OpenGL ES 3.0 GameRenderer,
 * VehiclePhysics, AudioManager, SaveSystem, keyboard input, and Jetpack Compose UI.
 * Procedural world generation runs asynchronously on Dispatchers.Default so
 * MainActivity finishes its initial SurfaceSyncGroup frame in milliseconds.
 */
class GameViewModel(application: Application) : AndroidViewModel(application) {
    private val saveSystem = SaveSystem(application.applicationContext)
    private val initialProfile = saveSystem.load()

    val weather = WeatherSystem()
    val camera = CameraController()
    val controlInput = ControlInput()
    val audio = AudioManager()

    private val initialVehicle = GameCatalog.vehicles.find { it.id == initialProfile.selectedVehicleId }
        ?: GameCatalog.vehicles.first()
    private val initialPaint = GameCatalog.paintOptions.find { it.id == initialProfile.selectedPaintId }
        ?: GameCatalog.paintOptions.first()

    private val _worldSession = MutableStateFlow<WorldSession?>(null)
    val worldSession: StateFlow<WorldSession?> = _worldSession.asStateFlow()

    private val _screenMode = MutableStateFlow(ScreenMode.MAIN_MENU)
    val screenMode: StateFlow<ScreenMode> = _screenMode.asStateFlow()

    private val _telemetry = MutableStateFlow(
        VehicleTelemetry(totalDistanceKm = initialProfile.totalDistanceKm)
    )
    val telemetry: StateFlow<VehicleTelemetry> = _telemetry.asStateFlow()

    private val _cameraMode = MutableStateFlow(CameraMode.CHASE)
    val cameraMode: StateFlow<CameraMode> = _cameraMode.asStateFlow()

    private val _settings = MutableStateFlow(initialProfile.settings)
    val settings: StateFlow<GameSettings> = _settings.asStateFlow()

    private val _selectedVehicle = MutableStateFlow(initialVehicle)
    val selectedVehicle: StateFlow<VehicleSpec> = _selectedVehicle.asStateFlow()

    private val _selectedPaint = MutableStateFlow(initialPaint)
    val selectedPaint: StateFlow<PaintOption> = _selectedPaint.asStateFlow()

    private val _selectedWheelStyle = MutableStateFlow(initialProfile.selectedWheelStyle)
    val selectedWheelStyle: StateFlow<WheelStyle> = _selectedWheelStyle.asStateFlow()

    private val _discoveredViewpoints = MutableStateFlow(initialProfile.discoveredViewpoints)
    val discoveredViewpoints: StateFlow<Set<String>> = _discoveredViewpoints.asStateFlow()

    private val _discoveryToast = MutableStateFlow<Viewpoint?>(null)
    val discoveryToast: StateFlow<Viewpoint?> = _discoveryToast.asStateFlow()

    private val _performanceMetrics = MutableStateFlow(
        PerformanceMetrics(
            renderScale = (initialProfile.settings.graphicsMode.toManualPresetOrNull() ?: GraphicsPreset.MEDIUM).resolutionScale,
            adaptiveEnabled = initialProfile.settings.graphicsMode == GraphicsMode.AUTO,
            presetLabel = initialProfile.settings.graphicsMode.label,
            activeQualityLabel = (initialProfile.settings.graphicsMode.toManualPresetOrNull() ?: GraphicsPreset.MEDIUM).label,
            transitionStateLabel = if (initialProfile.settings.graphicsMode == GraphicsMode.AUTO) "CALIBRATING" else "LOCKED"
        )
    )
    val performanceMetrics: StateFlow<PerformanceMetrics> = _performanceMetrics.asStateFlow()

    private val _targetResolutionScale = MutableStateFlow(
        (initialProfile.settings.graphicsMode.toManualPresetOrNull() ?: GraphicsPreset.MEDIUM).resolutionScale
    )
    val targetResolutionScale: StateFlow<Float> = _targetResolutionScale.asStateFlow()

    // Separate touch vs keyboard state so they combine cleanly
    private var touchThrottle = 0f
    private var touchBrakeReverse = 0f
    private var touchBrake = 0f
    private var touchReverse = 0f
    private var touchSteer = 0f
    private var touchHandbrake = false
    private var touchHorn = false

    private var keyW = false
    private var keyS = false
    private var keyA = false
    private var keyD = false
    private var keySpace = false
    private var keyH = false

    init {
        viewModelScope.launch(Dispatchers.Default) {
            val terrain = TerrainGenerator()
            val physics = VehiclePhysics(_selectedVehicle.value, terrain).apply {
                totalDistanceKm = initialProfile.totalDistanceKm
            }
            val renderer = GameRenderer(
                terrain = terrain,
                weather = weather,
                physics = physics,
                camera = camera,
                input = controlInput,
                audio = audio,
                onTelemetry = { t -> _telemetry.value = t },
                onViewpointDiscovered = { vp -> handleViewpointDiscovered(vp) },
                onPerformanceMetrics = { m -> _performanceMetrics.value = m },
                onResolutionScaleChanged = { scale -> _targetResolutionScale.value = scale }
            ).apply {
                screenMode = _screenMode.value
                settings = _settings.value
                selectedVehicle = _selectedVehicle.value
                selectedPaint = _selectedPaint.value
                selectedWheelStyle = _selectedWheelStyle.value
                discoveredViewpointIds = _discoveredViewpoints.value
            }
            _worldSession.value = WorldSession(terrain, physics, renderer)
        }
    }

    private fun handleViewpointDiscovered(vp: Viewpoint) {
        val updated = _discoveredViewpoints.value + vp.id
        _discoveredViewpoints.value = updated
        persistProfile()
        _discoveryToast.value = vp
        viewModelScope.launch {
            delay(3600)
            if (_discoveryToast.value?.id == vp.id) {
                _discoveryToast.value = null
            }
        }
    }

    fun navigateTo(mode: ScreenMode) {
        _screenMode.value = mode
        _worldSession.value?.renderer?.screenMode = mode
        if (mode != ScreenMode.PLAYING) {
            clearControls()
            persistProfile()
        }
    }

    fun deployAtViewpoint(vp: Viewpoint) {
        _worldSession.value?.renderer?.queueSpawnAt(vp)
        navigateTo(ScreenMode.PLAYING)
    }

    fun cycleCameraMode() {
        val all = CameraMode.entries
        val next = all[(camera.mode.ordinal + 1) % all.size]
        camera.mode = next
        camera.resetOrbit()
        _cameraMode.value = next
    }

    fun toggleAwd() {
        _worldSession.value?.physics?.let { it.isAwd = !it.isAwd }
    }

    fun toggleDiffLock() {
        _worldSession.value?.physics?.toggleDiffLock()
    }

    fun toggleLowRange() {
        _worldSession.value?.physics?.toggleLowRange()
    }

    fun toggleHeadlights() {
        _worldSession.value?.physics?.let { it.headlightsOn = !it.headlightsOn }
    }

    fun toggleHazards() {
        _worldSession.value?.physics?.toggleHazards()
    }

    fun toggleWinch() {
        _worldSession.value?.physics?.toggleWinch()
    }

    fun toggleEngine() {
        _worldSession.value?.physics?.toggleEngine()
    }

    fun shiftGearUp() {
        _worldSession.value?.physics?.shiftUp()
    }

    fun shiftGearDown() {
        _worldSession.value?.physics?.shiftDown()
    }

    fun setLocallyPaused(paused: Boolean) {
        _worldSession.value?.renderer?.isLocallyPaused = paused
        if (paused) clearControls()
    }

    fun setControlLayout(layout: com.example.game.model.ControlLayoutConfig, activeSlotIndex: Int? = null) {
        updateSettings {
            it.copy(
                controlLayout = layout.sanitized(),
                activeCustomSlotIndex = activeSlotIndex
            )
        }
    }

    fun saveCustomLayoutSlot(
        slotIndex: Int,
        layout: com.example.game.model.ControlLayoutConfig,
        customName: String? = null
    ) {
        if (slotIndex !in 0 until com.example.game.model.CustomLayoutSlot.SLOT_COUNT) return
        val safeLayout = layout.sanitized()
        updateSettings { cur ->
            val updatedSlots = com.example.game.model.CustomLayoutSlot.emptySlots().map { empty ->
                val existing = cur.customLayoutSlots.find { it.slotIndex == empty.slotIndex } ?: empty
                if (empty.slotIndex == slotIndex) {
                    val label = customName?.trim()?.takeIf { it.isNotEmpty() } ?: existing.name
                    existing.copy(
                        name = label,
                        layout = safeLayout,
                        savedAtEpochMs = System.currentTimeMillis()
                    )
                } else {
                    existing
                }
            }
            cur.copy(
                controlLayout = safeLayout,
                customLayoutSlots = updatedSlots,
                activeCustomSlotIndex = slotIndex
            )
        }
    }

    fun loadCustomLayoutSlot(slotIndex: Int) {
        val slot = _settings.value.customLayoutSlots.find { it.slotIndex == slotIndex }
        val savedLayout = slot?.layout ?: return
        setControlLayout(savedLayout, activeSlotIndex = slotIndex)
    }

    fun clearCustomLayoutSlot(slotIndex: Int) {
        if (slotIndex !in 0 until com.example.game.model.CustomLayoutSlot.SLOT_COUNT) return
        updateSettings { cur ->
            val updatedSlots = com.example.game.model.CustomLayoutSlot.emptySlots().map { empty ->
                val existing = cur.customLayoutSlots.find { it.slotIndex == empty.slotIndex } ?: empty
                if (empty.slotIndex == slotIndex) {
                    empty
                } else {
                    existing
                }
            }
            cur.copy(
                customLayoutSlots = updatedSlots,
                activeCustomSlotIndex = if (cur.activeCustomSlotIndex == slotIndex) null else cur.activeCustomSlotIndex
            )
        }
    }

    fun resetControlLayoutToDefault() {
        setControlLayout(
            com.example.game.model.ControlLayoutConfig.forPreset(
                com.example.game.model.ControlLayoutPreset.BALANCED,
                com.example.game.model.ControlHandedness.RIGHT_HANDED
            ),
            activeSlotIndex = null
        )
    }

    fun resetVehicle() {
        _worldSession.value?.renderer?.queueResetInPlace()
    }

    fun selectVehicle(spec: VehicleSpec) {
        _selectedVehicle.value = spec
        _worldSession.value?.renderer?.queueVehicleChange(spec)
        persistProfile()
    }

    fun selectPaint(paint: PaintOption) {
        _selectedPaint.value = paint
        _worldSession.value?.renderer?.selectedPaint = paint
        persistProfile()
    }

    fun selectWheelStyle(style: WheelStyle) {
        _selectedWheelStyle.value = style
        _worldSession.value?.renderer?.selectedWheelStyle = style
        persistProfile()
    }

    fun updateSettings(transform: (GameSettings) -> GameSettings) {
        val prev = _settings.value
        val raw = transform(prev)
        val synced = raw.copy(
            graphicsPreset = raw.graphicsMode.toManualPresetOrNull() ?: raw.graphicsPreset,
            adaptivePerformance = raw.graphicsMode == GraphicsMode.AUTO
        )
        _settings.value = synced
        _worldSession.value?.renderer?.settings = synced
        if (synced.graphicsMode != prev.graphicsMode || synced.graphicsPreset != prev.graphicsPreset) {
            val targetPreset = synced.graphicsMode.toManualPresetOrNull() ?: GraphicsPreset.MEDIUM
            _targetResolutionScale.value = targetPreset.resolutionScale
        }
        persistProfile()
    }

    fun cycleWeather() {
        val all = WeatherType.entries
        val next = all[(_settings.value.weather.ordinal + 1) % all.size]
        updateSettings { it.copy(weather = next) }
    }

    fun cycleTimeOfDay() {
        val all = TimeOfDay.entries
        val next = all[(_settings.value.timeOfDay.ordinal + 1) % all.size]
        updateSettings { it.copy(timeOfDay = next, autoTimeCycle = false) }
    }

    fun setGraphicsMode(mode: GraphicsMode) {
        updateSettings {
            it.copy(
                graphicsMode = mode,
                graphicsPreset = mode.toManualPresetOrNull() ?: it.graphicsPreset,
                adaptivePerformance = mode == GraphicsMode.AUTO
            )
        }
    }

    fun setGraphicsPreset(preset: GraphicsPreset) {
        setGraphicsMode(GraphicsMode.fromPreset(preset))
    }
    fun setSteeringMode(mode: SteeringMode) = updateSettings { it.copy(steeringMode = mode) }
    fun toggleDevPanel() = updateSettings { it.copy(showDevPanel = !it.showDevPanel) }

    // Touch controls
    fun setTouchThrottle(v: Float) { touchThrottle = v.coerceIn(0f, 1f); syncInput() }
    fun setTouchBrakeReverse(v: Float) { touchBrakeReverse = v.coerceIn(0f, 1f); syncInput() }
    fun setTouchBrake(v: Float) { touchBrake = v.coerceIn(0f, 1f); syncInput() }
    fun setTouchReverse(v: Float) { touchReverse = v.coerceIn(0f, 1f); syncInput() }
    fun setTouchSteer(v: Float) { touchSteer = v.coerceIn(-1f, 1f); syncInput() }
    fun setTouchHandbrake(active: Boolean) { touchHandbrake = active; syncInput() }
    fun setTouchHorn(active: Boolean) { touchHorn = active; syncInput() }

    fun clearControls() {
        touchThrottle = 0f; touchBrakeReverse = 0f; touchBrake = 0f; touchReverse = 0f
        touchSteer = 0f; touchHandbrake = false; touchHorn = false
        keyW = false; keyS = false; keyA = false; keyD = false; keySpace = false; keyH = false
        syncInput()
    }

    // Desktop / Hardware Keyboard support: WASD, Arrow Keys, Space (Handbrake), C (Camera), R (Reset), L (Lights), H (Horn)
    fun onKeyDown(keyCode: Int): Boolean {
        if (_screenMode.value != ScreenMode.PLAYING) return false
        return when (keyCode) {
            KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_DPAD_UP -> { keyW = true; syncInput(); true }
            KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_DPAD_DOWN -> { keyS = true; syncInput(); true }
            KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_DPAD_LEFT -> { keyA = true; syncInput(); true }
            KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_DPAD_RIGHT -> { keyD = true; syncInput(); true }
            KeyEvent.KEYCODE_SPACE -> { keySpace = true; syncInput(); true }
            KeyEvent.KEYCODE_H -> { keyH = true; syncInput(); true }
            KeyEvent.KEYCODE_C -> { cycleCameraMode(); true }
            KeyEvent.KEYCODE_R -> { resetVehicle(); true }
            KeyEvent.KEYCODE_L -> { toggleHeadlights(); true }
            else -> false
        }
    }

    fun onKeyUp(keyCode: Int): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_DPAD_UP -> { keyW = false; syncInput(); true }
            KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_DPAD_DOWN -> { keyS = false; syncInput(); true }
            KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_DPAD_LEFT -> { keyA = false; syncInput(); true }
            KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_DPAD_RIGHT -> { keyD = false; syncInput(); true }
            KeyEvent.KEYCODE_SPACE -> { keySpace = false; syncInput(); true }
            KeyEvent.KEYCODE_H -> { keyH = false; syncInput(); true }
            else -> false
        }
    }

    private fun syncInput() {
        controlInput.throttle = maxOf(touchThrottle, if (keyW) 1f else 0f)
        controlInput.brakeReverse = maxOf(touchBrakeReverse, if (keyS) 1f else 0f)
        controlInput.brake = touchBrake
        controlInput.reverse = touchReverse
        val keySteer = (if (keyD) 1f else 0f) - (if (keyA) 1f else 0f)
        controlInput.steer = if (keySteer != 0f) keySteer else touchSteer
        controlInput.handbrake = touchHandbrake || keySpace
        controlInput.hornActive = touchHorn || keyH
    }

    fun onResumeAudio() = audio.start()
    fun onPauseAudio() {
        persistProfile()
        audio.stop()
    }

    private fun persistProfile() {
        val distKm = _worldSession.value?.physics?.totalDistanceKm ?: initialProfile.totalDistanceKm
        saveSystem.save(
            SavedProfile(
                selectedVehicleId = _selectedVehicle.value.id,
                selectedPaintId = _selectedPaint.value.id,
                selectedWheelStyle = _selectedWheelStyle.value,
                discoveredViewpoints = _discoveredViewpoints.value,
                totalDistanceKm = distKm,
                settings = _settings.value
            )
        )
    }

    override fun onCleared() {
        persistProfile()
        audio.stop()
        super.onCleared()
    }
}

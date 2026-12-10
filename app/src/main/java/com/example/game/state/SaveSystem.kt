package com.example.game.state

import android.content.Context
import com.example.game.model.ControlHandedness
import com.example.game.model.ControlLayoutConfig
import com.example.game.model.ControlLayoutPreset
import com.example.game.model.ControlSlotPosition
import com.example.game.model.CustomLayoutSlot
import com.example.game.model.GameCatalog
import com.example.game.model.GameSettings
import com.example.game.model.GraphicsMode
import com.example.game.model.GraphicsPreset
import com.example.game.model.SpeedUnit
import com.example.game.model.SteeringMode
import com.example.game.model.TimeOfDay
import com.example.game.model.TransmissionMode
import com.example.game.model.WeatherType
import com.example.game.model.WheelStyle
import org.json.JSONArray
import org.json.JSONObject

data class SavedProfile(
    val selectedVehicleId: String = GameCatalog.vehicles.first().id,
    val selectedPaintId: String = GameCatalog.paintOptions.first().id,
    val selectedWheelStyle: WheelStyle = WheelStyle.ALLOY,
    val discoveredViewpoints: Set<String> = setOf("vp_basecamp"),
    val totalDistanceKm: Float = 0f,
    val settings: GameSettings = GameSettings()
)

/**
 * Lightweight persistent save manager storing garage customization, graphics/audio/gameplay settings,
 * complete mobile control layout configuration, custom save slots (Slot 1-3), discovered viewpoints, and odometer.
 */
class SaveSystem(context: Context) {
    private val prefs = context.getSharedPreferences("offroad_odyssey_save_v1", Context.MODE_PRIVATE)

    fun load(): SavedProfile {
        val vehId = prefs.getString("vehicle_id", GameCatalog.vehicles.first().id) ?: GameCatalog.vehicles.first().id
        val paintId = prefs.getString("paint_id", GameCatalog.paintOptions.first().id) ?: GameCatalog.paintOptions.first().id
        val wheelName = prefs.getString("wheel_style", WheelStyle.ALLOY.name) ?: WheelStyle.ALLOY.name
        val wheelStyle = runCatching { WheelStyle.valueOf(wheelName) }.getOrDefault(WheelStyle.ALLOY)
        val discovered = prefs.getStringSet("viewpoints", setOf("vp_basecamp"))?.toSet() ?: setOf("vp_basecamp")
        val distanceKm = prefs.getFloat("distance_km", 0f)

        val gfxName = prefs.getString("gfx_preset", GraphicsPreset.MEDIUM.name) ?: GraphicsPreset.MEDIUM.name
        val gfx = runCatching { GraphicsPreset.valueOf(gfxName) }.getOrDefault(GraphicsPreset.MEDIUM)
        val savedAdaptive = prefs.getBoolean("adaptive_perf", true)
        val gfxModeName = prefs.getString("gfx_mode", null)
        val gfxMode = if (gfxModeName != null) {
            runCatching { GraphicsMode.valueOf(gfxModeName) }.getOrDefault(GraphicsMode.AUTO)
        } else {
            if (savedAdaptive) GraphicsMode.AUTO else GraphicsMode.fromPreset(gfx)
        }

        val steerName = prefs.getString("steer_mode", SteeringMode.WHEEL.name) ?: SteeringMode.WHEEL.name
        val steer = runCatching { SteeringMode.valueOf(steerName) }.getOrDefault(SteeringMode.WHEEL)
        val weatherName = prefs.getString("weather", WeatherType.SUNNY.name) ?: WeatherType.SUNNY.name
        val weather = runCatching { WeatherType.valueOf(weatherName) }.getOrDefault(WeatherType.SUNNY)
        val todName = prefs.getString("time_of_day", TimeOfDay.DAY.name) ?: TimeOfDay.DAY.name
        val tod = runCatching { TimeOfDay.valueOf(todName) }.getOrDefault(TimeOfDay.DAY)

        val speedUnitName = prefs.getString("speed_unit", SpeedUnit.KMH.name) ?: SpeedUnit.KMH.name
        val speedUnit = runCatching { SpeedUnit.valueOf(speedUnitName) }.getOrDefault(SpeedUnit.KMH)
        val transName = prefs.getString("transmission_mode", TransmissionMode.AUTOMATIC.name) ?: TransmissionMode.AUTOMATIC.name
        val transmissionMode = runCatching { TransmissionMode.valueOf(transName) }.getOrDefault(TransmissionMode.AUTOMATIC)

        val controlLayout = loadControlLayout()
        val customSlots = loadCustomLayoutSlots()
        val activeSlotRaw = prefs.getInt("ctrl_active_slot", -1)
        val activeSlotIndex = if (activeSlotRaw in 0 until CustomLayoutSlot.SLOT_COUNT && customSlots[activeSlotRaw].isOccupied) {
            activeSlotRaw
        } else {
            null
        }

        val settings = GameSettings(
            graphicsMode = gfxMode,
            graphicsPreset = gfxMode.toManualPresetOrNull() ?: gfx,
            adaptivePerformance = gfxMode == GraphicsMode.AUTO,
            showFps = prefs.getBoolean("show_fps", true),
            showDevPanel = prefs.getBoolean("show_dev_panel", false),
            masterVolume = prefs.getFloat("vol_master", 0.80f),
            engineVolume = prefs.getFloat("vol_engine", 0.85f),
            effectsVolume = prefs.getFloat("vol_effects", 0.80f),
            ambienceVolume = prefs.getFloat("vol_ambience", 0.70f),
            musicVolume = prefs.getFloat("vol_music", 0.55f),
            steeringMode = steer,
            steeringSensitivity = prefs.getFloat("steer_sensitivity", 1.0f).coerceIn(0.5f, 1.8f),
            cameraSensitivity = prefs.getFloat("cam_sensitivity", 1.0f).coerceIn(0.4f, 2.0f),
            speedUnit = speedUnit,
            vibrationEnabled = prefs.getBoolean("vibration_enabled", true),
            transmissionMode = transmissionMode,
            controlLayout = controlLayout,
            customLayoutSlots = customSlots,
            activeCustomSlotIndex = activeSlotIndex,
            weather = weather,
            timeOfDay = tod,
            autoTimeCycle = prefs.getBoolean("auto_time", false)
        )

        return SavedProfile(
            selectedVehicleId = vehId,
            selectedPaintId = paintId,
            selectedWheelStyle = wheelStyle,
            discoveredViewpoints = discovered,
            totalDistanceKm = distanceKm,
            settings = settings
        )
    }

    fun save(profile: SavedProfile) {
        val layout = profile.settings.controlLayout.sanitized()
        val slotsJson = serializeCustomSlots(profile.settings.customLayoutSlots)
        prefs.edit()
            .putString("vehicle_id", profile.selectedVehicleId)
            .putString("paint_id", profile.selectedPaintId)
            .putString("wheel_style", profile.selectedWheelStyle.name)
            .putStringSet("viewpoints", profile.discoveredViewpoints)
            .putFloat("distance_km", profile.totalDistanceKm)
            .putString("gfx_mode", profile.settings.graphicsMode.name)
            .putString("gfx_preset", profile.settings.graphicsPreset.name)
            .putBoolean("adaptive_perf", profile.settings.graphicsMode == GraphicsMode.AUTO)
            .putBoolean("show_fps", profile.settings.showFps)
            .putBoolean("show_dev_panel", profile.settings.showDevPanel)
            .putFloat("vol_master", profile.settings.masterVolume)
            .putFloat("vol_engine", profile.settings.engineVolume)
            .putFloat("vol_effects", profile.settings.effectsVolume)
            .putFloat("vol_ambience", profile.settings.ambienceVolume)
            .putFloat("vol_music", profile.settings.musicVolume)
            .putString("steer_mode", profile.settings.steeringMode.name)
            .putFloat("steer_sensitivity", profile.settings.steeringSensitivity)
            .putFloat("cam_sensitivity", profile.settings.cameraSensitivity)
            .putString("speed_unit", profile.settings.speedUnit.name)
            .putBoolean("vibration_enabled", profile.settings.vibrationEnabled)
            .putString("transmission_mode", profile.settings.transmissionMode.name)
            .putString("ctrl_layout_json", serializeLayout(layout).toString())
            .putString("ctrl_custom_slots_json", slotsJson)
            .putInt("ctrl_active_slot", profile.settings.activeCustomSlotIndex ?: -1)
            .putString("weather", profile.settings.weather.name)
            .putString("time_of_day", profile.settings.timeOfDay.name)
            .putBoolean("auto_time", profile.settings.autoTimeCycle)
            .apply()
    }

    private fun loadControlLayout(): ControlLayoutConfig {
        val jsonStr = prefs.getString("ctrl_layout_json", null)
        if (!jsonStr.isNullOrBlank()) {
            val parsed = runCatching { deserializeLayout(JSONObject(jsonStr)) }.getOrNull()
            if (parsed != null) return parsed.sanitized()
        }

        // Backward-compatible fallback for legacy flat SharedPreferences keys
        val layoutPresetName = prefs.getString("ctrl_preset", ControlLayoutPreset.BALANCED.name) ?: ControlLayoutPreset.BALANCED.name
        val layoutPreset = runCatching { ControlLayoutPreset.valueOf(layoutPresetName) }.getOrDefault(ControlLayoutPreset.BALANCED)
        val defaults = ControlLayoutConfig.forPreset(layoutPreset)

        return ControlLayoutConfig(
            preset = layoutPreset,
            handedness = ControlHandedness.RIGHT_HANDED,
            steeringSize = prefs.getFloat("ctrl_steer_size", defaults.steeringSize),
            acceleratorSize = prefs.getFloat("ctrl_accel_size", defaults.acceleratorSize),
            brakeSize = prefs.getFloat("ctrl_brake_size", defaults.brakeSize),
            controlOpacity = prefs.getFloat("ctrl_opacity", defaults.controlOpacity),
            buttonSpacing = prefs.getFloat("ctrl_spacing", defaults.buttonSpacing),
            steeringPos = ControlSlotPosition(
                prefs.getFloat("ctrl_pos_steer_x", defaults.steeringPos.x),
                prefs.getFloat("ctrl_pos_steer_y", defaults.steeringPos.y)
            ),
            acceleratorPos = ControlSlotPosition(
                prefs.getFloat("ctrl_pos_accel_x", defaults.acceleratorPos.x),
                prefs.getFloat("ctrl_pos_accel_y", defaults.acceleratorPos.y)
            ),
            brakePos = ControlSlotPosition(
                prefs.getFloat("ctrl_pos_brake_x", defaults.brakePos.x),
                prefs.getFloat("ctrl_pos_brake_y", defaults.brakePos.y)
            ),
            reversePos = ControlSlotPosition(
                prefs.getFloat("ctrl_pos_rev_x", defaults.reversePos.x),
                prefs.getFloat("ctrl_pos_rev_y", defaults.reversePos.y)
            ),
            handbrakePos = ControlSlotPosition(
                prefs.getFloat("ctrl_pos_hb_x", defaults.handbrakePos.x),
                prefs.getFloat("ctrl_pos_hb_y", defaults.handbrakePos.y)
            ),
            cameraPos = defaults.cameraPos,
            gearPos = ControlSlotPosition(
                prefs.getFloat("ctrl_pos_gear_x", defaults.gearPos.x),
                prefs.getFloat("ctrl_pos_gear_y", defaults.gearPos.y)
            ),
            vehicleBarPos = ControlSlotPosition(
                prefs.getFloat("ctrl_pos_vbar_x", defaults.vehicleBarPos.x),
                prefs.getFloat("ctrl_pos_vbar_y", defaults.vehicleBarPos.y)
            )
        ).sanitized()
    }

    private fun loadCustomLayoutSlots(): List<CustomLayoutSlot> {
        val raw = prefs.getString("ctrl_custom_slots_json", null)
        if (raw.isNullOrBlank()) return CustomLayoutSlot.emptySlots()
        return runCatching {
            val arr = JSONArray(raw)
            val result = CustomLayoutSlot.emptySlots().toMutableList()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val idx = obj.optInt("slotIndex", i)
                if (idx !in 0 until CustomLayoutSlot.SLOT_COUNT) continue
                val name = obj.optString("name", "Slot ${idx + 1}").ifBlank { "Slot ${idx + 1}" }
                val savedAt = obj.optLong("savedAt", 0L)
                val layoutObj = obj.optJSONObject("layout")
                val layout = layoutObj?.let { deserializeLayout(it).sanitized() }
                result[idx] = CustomLayoutSlot(
                    slotIndex = idx,
                    name = name,
                    layout = layout,
                    savedAtEpochMs = savedAt
                )
            }
            result.toList()
        }.getOrDefault(CustomLayoutSlot.emptySlots())
    }

    private fun serializeCustomSlots(slots: List<CustomLayoutSlot>): String {
        val normalized = CustomLayoutSlot.emptySlots().map { empty ->
            slots.find { it.slotIndex == empty.slotIndex } ?: empty
        }
        val arr = JSONArray()
        for (slot in normalized) {
            val obj = JSONObject()
            obj.put("slotIndex", slot.slotIndex)
            obj.put("name", slot.name)
            obj.put("savedAt", slot.savedAtEpochMs)
            if (slot.layout != null) {
                obj.put("layout", serializeLayout(slot.layout.sanitized()))
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun serializeLayout(layout: ControlLayoutConfig): JSONObject {
        return JSONObject().apply {
            put("preset", layout.preset.name)
            put("handedness", layout.handedness.name)
            put("globalButtonSize", layout.globalButtonSize.toDouble())
            put("steeringSize", layout.steeringSize.toDouble())
            put("acceleratorSize", layout.acceleratorSize.toDouble())
            put("brakeSize", layout.brakeSize.toDouble())
            put("reverseSize", layout.reverseSize.toDouble())
            put("handbrakeSize", layout.handbrakeSize.toDouble())
            put("cameraSize", layout.cameraSize.toDouble())
            put("gearSize", layout.gearSize.toDouble())
            put("vehicleBarSize", layout.vehicleBarSize.toDouble())
            put("controlOpacity", layout.controlOpacity.toDouble())
            put("buttonSpacing", layout.buttonSpacing.toDouble())
            put("steerX", layout.steeringPos.x.toDouble())
            put("steerY", layout.steeringPos.y.toDouble())
            put("accelX", layout.acceleratorPos.x.toDouble())
            put("accelY", layout.acceleratorPos.y.toDouble())
            put("brakeX", layout.brakePos.x.toDouble())
            put("brakeY", layout.brakePos.y.toDouble())
            put("revX", layout.reversePos.x.toDouble())
            put("revY", layout.reversePos.y.toDouble())
            put("hbX", layout.handbrakePos.x.toDouble())
            put("hbY", layout.handbrakePos.y.toDouble())
            put("camX", layout.cameraPos.x.toDouble())
            put("camY", layout.cameraPos.y.toDouble())
            put("gearX", layout.gearPos.x.toDouble())
            put("gearY", layout.gearPos.y.toDouble())
            put("vbarX", layout.vehicleBarPos.x.toDouble())
            put("vbarY", layout.vehicleBarPos.y.toDouble())
        }
    }

    private fun deserializeLayout(obj: JSONObject): ControlLayoutConfig {
        val preset = runCatching {
            ControlLayoutPreset.valueOf(obj.optString("preset", ControlLayoutPreset.BALANCED.name))
        }.getOrDefault(ControlLayoutPreset.BALANCED)
        val handedness = runCatching {
            ControlHandedness.valueOf(obj.optString("handedness", ControlHandedness.RIGHT_HANDED.name))
        }.getOrDefault(ControlHandedness.RIGHT_HANDED)
        val d = ControlLayoutConfig.forPreset(preset, handedness)

        fun f(key: String, def: Float): Float =
            if (obj.has(key)) obj.optDouble(key, def.toDouble()).toFloat() else def

        return ControlLayoutConfig(
            preset = preset,
            handedness = handedness,
            globalButtonSize = f("globalButtonSize", d.globalButtonSize),
            steeringSize = f("steeringSize", d.steeringSize),
            acceleratorSize = f("acceleratorSize", d.acceleratorSize),
            brakeSize = f("brakeSize", d.brakeSize),
            reverseSize = f("reverseSize", d.reverseSize),
            handbrakeSize = f("handbrakeSize", d.handbrakeSize),
            cameraSize = f("cameraSize", d.cameraSize),
            gearSize = f("gearSize", d.gearSize),
            vehicleBarSize = f("vehicleBarSize", d.vehicleBarSize),
            controlOpacity = f("controlOpacity", d.controlOpacity),
            buttonSpacing = f("buttonSpacing", d.buttonSpacing),
            steeringPos = ControlSlotPosition(f("steerX", d.steeringPos.x), f("steerY", d.steeringPos.y)),
            acceleratorPos = ControlSlotPosition(f("accelX", d.acceleratorPos.x), f("accelY", d.acceleratorPos.y)),
            brakePos = ControlSlotPosition(f("brakeX", d.brakePos.x), f("brakeY", d.brakePos.y)),
            reversePos = ControlSlotPosition(f("revX", d.reversePos.x), f("revY", d.reversePos.y)),
            handbrakePos = ControlSlotPosition(f("hbX", d.handbrakePos.x), f("hbY", d.handbrakePos.y)),
            cameraPos = ControlSlotPosition(f("camX", d.cameraPos.x), f("camY", d.cameraPos.y)),
            gearPos = ControlSlotPosition(f("gearX", d.gearPos.x), f("gearY", d.gearPos.y)),
            vehicleBarPos = ControlSlotPosition(f("vbarX", d.vehicleBarPos.x), f("vbarY", d.vehicleBarPos.y))
        )
    }
}

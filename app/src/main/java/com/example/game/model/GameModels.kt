package com.example.game.model

import androidx.compose.ui.graphics.Color

enum class ScreenMode {
    MAIN_MENU,
    PLAYING,
    MULTIPLAYER,
    GARAGE,
    MAPS,
    SETTINGS,
    ABOUT
}

enum class TerrainType(
    val label: String,
    val grip: Float,
    val drag: Float,
    val bumpiness: Float,
    val badgeColor: Color
) {
    GRASS("GRASS", 0.92f, 0.06f, 0.04f, Color(0xFF5D9B5E)),
    MUD("MUD", 0.44f, 0.34f, 0.12f, Color(0xFF8C5835)),
    GRAVEL("GRAVEL", 0.78f, 0.09f, 0.07f, Color(0xFF9C9688)),
    ROCK("ROCKS", 1.02f, 0.05f, 0.18f, Color(0xFF7B858C)),
    WATER("WATER", 0.48f, 0.48f, 0.05f, Color(0xFF3A94A3)),
    SAND("SAND", 0.60f, 0.22f, 0.05f, Color(0xFFD2B27A)),
    SNOW("SNOW", 0.38f, 0.16f, 0.04f, Color(0xFFDCEBF5)),
    WOOD_BRIDGE("BRIDGE", 1.05f, 0.03f, 0.02f, Color(0xFFA87849))
}

enum class CameraMode(val label: String, val shortLabel: String) {
    CHASE("Third-Person Chase", "CHASE"),
    CLOSE_CHASE("Close Action", "CLOSE"),
    DASHBOARD("First-Person Dash", "COCKPIT"),
    HOOD("Trail Hood Cam", "HOOD"),
    CINEMATIC("Cinematic Vista", "CINE")
}

enum class WeatherType(val label: String) {
    SUNNY("Sunny"),
    CLOUDY("Cloudy"),
    RAIN("Rain"),
    FOG("Dense Fog"),
    THUNDERSTORM("Thunderstorm")
}

enum class TimeOfDay(val label: String, val normalizedHour: Float) {
    DAWN("Dawn", 6.5f),
    DAY("Sunny Day", 13.2f),
    GOLDEN_HOUR("Sunset", 17.55f),
    NIGHT("Alpine Night", 22.5f)
}

enum class EnvironmentalEffectsLevel(val label: String) {
    MINIMAL("Minimal"),
    BALANCED("Balanced"),
    RICH("Rich"),
    CINEMATIC("Cinematic")
}

enum class GraphicsMode(
    val label: String,
    val shortLabel: String,
    val description: String
) {
    AUTO("AUTO", "AUTO", "Intelligent real-time scaling targeting smooth 30–60 FPS with stable transitions"),
    LOW("LOW", "LOW", "72% resolution, minimal shadows, lean foliage & essential environmental effects"),
    MEDIUM("MEDIUM", "MED", "84% resolution, 512px shadows, balanced mobile foliage & effects"),
    HIGH("HIGH", "HIGH", "94% resolution, 768px soft shadows, dense pine/grass & rich effects"),
    ULTRA("ULTRA", "ULTRA", "100% native scale, 1024px PCF shadows, full forest & cinematic effects");

    fun toManualPresetOrNull(): GraphicsPreset? = when (this) {
        AUTO -> null
        LOW -> GraphicsPreset.LOW
        MEDIUM -> GraphicsPreset.MEDIUM
        HIGH -> GraphicsPreset.HIGH
        ULTRA -> GraphicsPreset.ULTRA
    }

    companion object {
        fun fromPreset(preset: GraphicsPreset): GraphicsMode = when (preset) {
            GraphicsPreset.LOW -> LOW
            GraphicsPreset.MEDIUM -> MEDIUM
            GraphicsPreset.HIGH -> HIGH
            GraphicsPreset.ULTRA -> ULTRA
        }
    }
}

enum class GraphicsPreset(
    val label: String,
    val description: String,
    val resolutionScale: Float,
    val treeDensity: Float,
    val grassDensity: Float,
    val maxParticles: Int,
    val drawDistance: Float,
    val shadowQuality: Int,
    val environmentalEffects: EnvironmentalEffectsLevel
) {
    LOW("LOW", "72% resolution, minimal shadows, lean foliage & fog", 0.72f, 0.42f, 0.30f, 90, 145f, 0, EnvironmentalEffectsLevel.MINIMAL),
    MEDIUM("MEDIUM", "84% resolution, 512px shadows, balanced mobile foliage", 0.84f, 0.68f, 0.58f, 180, 195f, 1, EnvironmentalEffectsLevel.BALANCED),
    HIGH("HIGH", "94% resolution, 768px soft shadows, dense pine & grass", 0.94f, 0.88f, 0.82f, 280, 240f, 2, EnvironmentalEffectsLevel.RICH),
    ULTRA("ULTRA", "100% native scale, 1024px PCF shadows & full forest", 1.0f, 1.0f, 1.0f, 400, 290f, 3, EnvironmentalEffectsLevel.CINEMATIC)
}

enum class SteeringMode(val label: String, val shortLabel: String) {
    WHEEL("Steering Wheel", "WHEEL"),
    BUTTONS("Left / Right Buttons", "BUTTONS"),
    JOYSTICK("Steering Joystick", "JOYSTICK")
}

enum class WheelStyle(
    val id: String,
    val label: String,
    val rimColorRgb: FloatArray,
    val tireScale: Float
) {
    ALLOY("alloy", "Alpine Alloy", floatArrayOf(0.76f, 0.78f, 0.80f), 1.0f),
    BEADLOCK("beadlock", "Mud Beadlock", floatArrayOf(0.24f, 0.25f, 0.24f), 1.07f),
    STEELIE("steelie", "Classic Steelie", floatArrayOf(0.86f, 0.82f, 0.72f), 0.98f)
}

data class PaintOption(
    val id: String,
    val name: String,
    val hexColor: Long,
    val rgb: FloatArray
)

enum class VehicleBodyType {
    EXPEDITION_SUV,
    OVERLAND_TRUCK,
    ROCK_CRAWLER
}

data class VehicleSpec(
    val id: String,
    val name: String,
    val tagline: String,
    val bodyType: VehicleBodyType,
    val massKg: Float,
    val engineTorque: Float,
    val maxSpeedKmh: Float,
    val suspensionRestLength: Float,
    val suspensionStiffness: Float,
    val suspensionDamping: Float,
    val wheelRadius: Float,
    val wheelbaseHalf: Float,
    val trackHalf: Float,
    val gripBonus: Float,
    val powerRating: Float,      // 0..1 for UI bars
    val gripRating: Float,       // 0..1
    val suspensionRating: Float, // 0..1
    val weightRating: Float,     // 0..1
    val requiredViewpoints: Int = 0
)

data class Viewpoint(
    val id: String,
    val name: String,
    val description: String,
    val x: Float,
    val z: Float,
    val spawnYawRad: Float,
    val terrainHighlight: TerrainType
)

data class VehicleTelemetry(
    val speedKmh: Float = 0f,
    val rpm: Float = 850f,
    val maxRpm: Float = 6200f,
    val gear: String = "1",
    val isAwd: Boolean = true,
    val diffLock: Boolean = false,
    val lowRange: Boolean = false,
    val engineRunning: Boolean = true,
    val headlightsOn: Boolean = false,
    val hazardsOn: Boolean = false,
    val winchActive: Boolean = false,
    val manualTransmission: Boolean = false,
    val terrainType: TerrainType = TerrainType.GRAVEL,
    val posX: Float = 0f,
    val posY: Float = 0f,
    val posZ: Float = 0f,
    val headingRad: Float = 0f,
    val pitchDeg: Float = 0f,
    val rollDeg: Float = 0f,
    val isFlipped: Boolean = false,
    val inWaterDepth: Float = 0f,
    val suspensionCompression: FloatArray = FloatArray(4),
    val fps: Int = 60,
    val totalDistanceKm: Float = 0f
)

data class ControlInput(
    @Volatile var throttle: Float = 0f,
    @Volatile var brakeReverse: Float = 0f, // Legacy / keyboard combined brake+reverse input
    @Volatile var brake: Float = 0f,        // Dedicated service brake pedal (never engages reverse)
    @Volatile var reverse: Float = 0f,      // Dedicated reverse pedal (protected at forward speed)
    @Volatile var steer: Float = 0f,
    @Volatile var handbrake: Boolean = false,
    @Volatile var hornActive: Boolean = false
)

data class GameSettings(
    val graphicsMode: GraphicsMode = GraphicsMode.AUTO,
    val graphicsPreset: GraphicsPreset = GraphicsPreset.MEDIUM,
    val adaptivePerformance: Boolean = true,
    val showFps: Boolean = true,
    val showDevPanel: Boolean = false,
    val masterVolume: Float = 0.80f,
    val engineVolume: Float = 0.85f,
    val effectsVolume: Float = 0.80f,
    val ambienceVolume: Float = 0.70f,
    val musicVolume: Float = 0.55f,
    val steeringMode: SteeringMode = SteeringMode.WHEEL,
    val steeringSensitivity: Float = 1.0f,
    val cameraSensitivity: Float = 1.0f,
    val speedUnit: SpeedUnit = SpeedUnit.KMH,
    val vibrationEnabled: Boolean = true,
    val transmissionMode: TransmissionMode = TransmissionMode.AUTOMATIC,
    val controlLayout: ControlLayoutConfig = ControlLayoutConfig.forPreset(ControlLayoutPreset.BALANCED),
    val customLayoutSlots: List<CustomLayoutSlot> = CustomLayoutSlot.emptySlots(),
    val activeCustomSlotIndex: Int? = null,
    val weather: WeatherType = WeatherType.SUNNY,
    val timeOfDay: TimeOfDay = TimeOfDay.DAY,
    val autoTimeCycle: Boolean = false
)

object GameCatalog {
    val paintOptions = listOf(
        PaintOption("alpine_blue", "Alpine Sky Blue", 0xFF1E88CC, floatArrayOf(0.12f, 0.53f, 0.80f)),
        PaintOption("ochre", "Canyon Ochre", 0xFFD96B27, floatArrayOf(0.85f, 0.42f, 0.15f)),
        PaintOption("pine", "Alpine Pine", 0xFF2F5E45, floatArrayOf(0.18f, 0.37f, 0.27f)),
        PaintOption("sand", "Dune Khaki", 0xFFC7B28B, floatArrayOf(0.78f, 0.70f, 0.54f)),
        PaintOption("cobalt", "Glacier Blue", 0xFF2D648A, floatArrayOf(0.18f, 0.39f, 0.54f)),
        PaintOption("crimson", "Summit Red", 0xFFAD312B, floatArrayOf(0.68f, 0.19f, 0.17f)),
        PaintOption("cream", "Overland Cream", 0xFFE6DEC8, floatArrayOf(0.90f, 0.87f, 0.78f)),
        PaintOption("slate", "Granite Slate", 0xFF424B50, floatArrayOf(0.26f, 0.29f, 0.31f)),
        PaintOption("mustard", "Harvest Gold", 0xFFD8A42C, floatArrayOf(0.85f, 0.64f, 0.17f))
    )

    val vehicles = listOf(
        VehicleSpec(
            id = "trailblazer_4x4",
            name = "TRAILBLAZER 4X4",
            tagline = "Balanced vintage expedition SUV built for Green Valley trails",
            bodyType = VehicleBodyType.EXPEDITION_SUV,
            massKg = 1950f,
            engineTorque = 15200f,
            maxSpeedKmh = 92f,
            suspensionRestLength = 0.62f,
            suspensionStiffness = 38000f,
            suspensionDamping = 5200f,
            wheelRadius = 0.47f,
            wheelbaseHalf = 1.48f,
            trackHalf = 0.96f,
            gripBonus = 1.0f,
            powerRating = 0.74f,
            gripRating = 0.80f,
            suspensionRating = 0.82f,
            weightRating = 0.68f,
            requiredViewpoints = 0
        ),
        VehicleSpec(
            id = "ridge_runner",
            name = "RIDGE RUNNER",
            tagline = "Heavy-duty V8 overland pickup with deep-mud torque & lift kit",
            bodyType = VehicleBodyType.OVERLAND_TRUCK,
            massKg = 2280f,
            engineTorque = 18600f,
            maxSpeedKmh = 104f,
            suspensionRestLength = 0.72f,
            suspensionStiffness = 43500f,
            suspensionDamping = 5900f,
            wheelRadius = 0.52f,
            wheelbaseHalf = 1.66f,
            trackHalf = 1.02f,
            gripBonus = 1.06f,
            powerRating = 0.90f,
            gripRating = 0.84f,
            suspensionRating = 0.88f,
            weightRating = 0.86f,
            requiredViewpoints = 0
        ),
        VehicleSpec(
            id = "apex_crawler",
            name = "APEX CRAWLER",
            tagline = "Wide-track boulder crawler with extreme articulation & grip",
            bodyType = VehicleBodyType.ROCK_CRAWLER,
            massKg = 1620f,
            engineTorque = 16900f,
            maxSpeedKmh = 86f,
            suspensionRestLength = 0.78f,
            suspensionStiffness = 34500f,
            suspensionDamping = 4900f,
            wheelRadius = 0.55f,
            wheelbaseHalf = 1.38f,
            trackHalf = 1.12f,
            gripBonus = 1.22f,
            powerRating = 0.82f,
            gripRating = 0.98f,
            suspensionRating = 0.98f,
            weightRating = 0.52f,
            requiredViewpoints = 0
        )
    )
}

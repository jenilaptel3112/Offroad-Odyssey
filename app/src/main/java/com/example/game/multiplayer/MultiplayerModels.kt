package com.example.game.multiplayer

import androidx.annotation.Keep
import com.example.game.math.Quat
import com.example.game.math.Vec3
import com.example.game.model.GameCatalog
import com.example.game.model.PaintOption
import com.example.game.model.TerrainType
import com.example.game.model.TimeOfDay
import com.example.game.model.VehicleSpec
import com.example.game.model.WeatherType
import com.example.game.model.WheelStyle
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.random.Random

enum class MultiplayerRoute {
    HUB,
    CREATE_ROOM,
    JOIN_ROOM,
    LOBBY,
    FRIENDS
}

enum class MultiplayerGameMode(val label: String, val description: String) {
    FREE_ROAM("Free Roam", "Explore Green Valley together at your own pace"),
    CHECKPOINT_RACE("Checkpoint Race", "Race friends to host-selected mountain viewpoints"),
    TRAIL_CONVOY("Trail Convoy", "Stick together, tackle mud bogs & help recover rigs")
}

enum class VehicleRestriction(val label: String, val allowedVehicleId: String?) {
    ALL("All 4x4 Vehicles", null),
    SUV_ONLY("Trailblazer SUV Only", "trailblazer_4x4"),
    TRUCK_ONLY("Ridge Runner Only", "ridge_runner"),
    CRAWLER_ONLY("Apex Crawler Only", "apex_crawler")
}

enum class RoomStatus {
    WAITING,
    PLAYING,
    CLOSED
}

enum class ConnectionStatus(val label: String) {
    DISCONNECTED("OFFLINE"),
    CONNECTING("CONNECTING"),
    CONNECTED("ONLINE"),
    RECONNECTING("RECONNECTING"),
    ERROR("CONNECTION ERROR")
}

inline fun <reified T : Enum<T>> safeEnumOf(raw: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == raw } ?: default

// ==================== FIRESTORE CANONICAL MODELS ====================
// All properties have defaults, @Keep, @IgnoreExtraProperties, nullable @ServerTimestamp,
// and ZERO `is`-prefixed Booleans for strict 1:1 parity with firestore.rules.

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "Trail Driver",
    val avatarSeed: Long = 0L,
    val friendCode: String = "",
    val online: Boolean = false,
    val currentRoomCode: String = "",
    val selectedVehicleId: String = "trailblazer_4x4",
    val selectedPaintId: String = "ochre",
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FriendCodeDoc(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "Trail Driver",
    val avatarSeed: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FriendRecordDoc(
    @DocumentId val id: String = "",
    val friendUid: String = "",
    val friendName: String = "",
    val friendCode: String = "",
    val avatarSeed: Long = 0L,
    @ServerTimestamp val addedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RoomCodeDoc(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val hostUid: String = "",
    val publicRoom: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MultiplayerRoomDoc(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val roomName: String = "Green Valley Expedition",
    val hostUid: String = "",
    val maxPlayers: Long = 4L,
    val mapId: String = "green_valley",
    val weather: String = WeatherType.SUNNY.name,
    val timeOfDay: String = TimeOfDay.GOLDEN_HOUR.name,
    val gameMode: String = MultiplayerGameMode.FREE_ROAM.name,
    val publicRoom: Boolean = true,
    val passwordProtected: Boolean = false,
    val passwordHash: String = "",
    val vehicleRestriction: String = VehicleRestriction.ALL.name,
    val status: String = RoomStatus.WAITING.name,
    val memberUids: List<String> = emptyList(),
    val activeCheckpointId: String = "",
    val challengeWinnerUid: String = "",
    val challengeWinnerName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedWeather(): WeatherType = safeEnumOf(weather, WeatherType.SUNNY)
    fun resolvedTimeOfDay(): TimeOfDay = safeEnumOf(timeOfDay, TimeOfDay.GOLDEN_HOUR)
    fun resolvedGameMode(): MultiplayerGameMode = safeEnumOf(gameMode, MultiplayerGameMode.FREE_ROAM)
    fun resolvedRestriction(): VehicleRestriction = safeEnumOf(vehicleRestriction, VehicleRestriction.ALL)
    fun resolvedStatus(): RoomStatus = safeEnumOf(status, RoomStatus.WAITING)
}

@Keep
@IgnoreExtraProperties
data class RoomMemberDoc(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "Trail Driver",
    val avatarSeed: Long = 0L,
    val vehicleId: String = "trailblazer_4x4",
    val paintId: String = "ochre",
    val wheelStyleId: String = "alloy",
    val ready: Boolean = false,
    val connected: Boolean = true,
    val helpRequested: Boolean = false,
    @ServerTimestamp val joinedAt: Timestamp? = null,
    @ServerTimestamp val lastHeartbeatAt: Timestamp? = null
) {
    fun resolvedVehicle(): VehicleSpec =
        GameCatalog.vehicles.firstOrNull { it.id == vehicleId } ?: GameCatalog.vehicles.first()

    fun resolvedPaint(): PaintOption =
        GameCatalog.paintOptions.firstOrNull { it.id == paintId } ?: GameCatalog.paintOptions.first()

    fun resolvedWheelStyle(): WheelStyle =
        WheelStyle.entries.firstOrNull { it.id == wheelStyleId } ?: WheelStyle.ALLOY
}

@Keep
@IgnoreExtraProperties
data class VehicleSyncStateDoc(
    @DocumentId val id: String = "",
    val uid: String = "",
    val x: Double = 0.0,
    val y: Double = 0.0,
    val z: Double = 0.0,
    val qx: Double = 0.0,
    val qy: Double = 0.0,
    val qz: Double = 0.0,
    val qw: Double = 1.0,
    val vx: Double = 0.0,
    val vy: Double = 0.0,
    val vz: Double = 0.0,
    val avx: Double = 0.0,
    val avy: Double = 0.0,
    val avz: Double = 0.0,
    val steerAngle: Double = 0.0,
    val wheelSpin: Double = 0.0,
    val compFL: Double = 0.35,
    val compFR: Double = 0.35,
    val compRL: Double = 0.35,
    val compRR: Double = 0.35,
    val throttle: Double = 0.0,
    val brake: Double = 0.0,
    val speedKmh: Double = 0.0,
    val headlightsOn: Boolean = false,
    val awd: Boolean = true,
    val terrainType: String = TerrainType.GRAVEL.name,
    val seq: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessageDoc(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val text: String = "",
    val quickMessage: Boolean = false,
    val systemNotice: Boolean = false,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

// ==================== RUNTIME & UI MODELS ====================

data class CreateRoomConfig(
    val roomName: String = "Mountain Explorers",
    val maxPlayers: Int = 4,
    val mapId: String = "green_valley",
    val weather: WeatherType = WeatherType.SUNNY,
    val timeOfDay: TimeOfDay = TimeOfDay.GOLDEN_HOUR,
    val gameMode: MultiplayerGameMode = MultiplayerGameMode.FREE_ROAM,
    val publicRoom: Boolean = true,
    val passwordProtected: Boolean = false,
    val password: String = "",
    val vehicleRestriction: VehicleRestriction = VehicleRestriction.ALL
)

data class FriendWithPresence(
    val record: FriendRecordDoc,
    val online: Boolean = false,
    val currentRoomCode: String = "",
    val vehicleName: String = "Trailblazer 4x4"
)

data class InterpolatedRemoteVehicle(
    val uid: String,
    val displayName: String,
    val isHost: Boolean,
    val helpRequested: Boolean,
    val vehicleSpec: VehicleSpec,
    val paint: PaintOption,
    val wheelStyle: WheelStyle,
    val position: Vec3,
    val orientation: Quat,
    val linearVelocity: Vec3,
    val steerAngleRad: Float,
    val wheelSpinRad: Float,
    val wheelCompressions: FloatArray,
    val braking: Boolean,
    val headlightsOn: Boolean,
    val speedKmh: Float
)

data class ProjectedPlayerTag(
    val uid: String,
    val displayName: String,
    val vehicleName: String,
    val isHost: Boolean,
    val helpRequested: Boolean,
    val normalizedX: Float, // 0..1 across viewport width
    val normalizedY: Float, // 0..1 across viewport height
    val distanceMeters: Int
)

object MultiplayerQuickChats {
    val presets = listOf(
        "Follow me!",
        "Wait for me!",
        "Let's explore!",
        "Help me!",
        "Meet at checkpoint!",
        "Nice driving!"
    )
}

sealed class JoinRoomFailure(val userMessage: String) : Exception(userMessage) {
    class RoomNotFound : JoinRoomFailure("Room not found. Double-check the room code.")
    class RoomFull : JoinRoomFailure("Room is full.")
    class IncorrectPassword : JoinRoomFailure("Incorrect password.")
    class RoomAlreadyStarted : JoinRoomFailure("Room has already started.")
    class ConnectionFailed(detail: String) : JoinRoomFailure("Connection failed: $detail")
}

object MultiplayerCrypto {
    private const val CODE_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"

    /** Generates a short human-friendly unique room code like OFF472 or OFF8K3. */
    fun generateRoomCode(): String {
        val sb = StringBuilder("OFF")
        repeat(3) {
            sb.append(CODE_ALPHABET[Random.nextInt(CODE_ALPHABET.length)])
        }
        return sb.toString()
    }

    /** Deterministically derives a clean 7-char friend code like OD-7K4M from a Firebase UID. */
    fun deriveFriendCode(uid: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(uid.toByteArray())
        val sb = StringBuilder("OD-")
        for (i in 0 until 4) {
            val idx = abs(digest[i].toInt()) % CODE_ALPHABET.length
            sb.append(CODE_ALPHABET[idx])
        }
        return sb.toString()
    }

    /** Hashes room passwords with SHA-256 salted by normalized roomCode so plaintext never hits Firestore. */
    fun hashRoomPassword(roomCode: String, rawPassword: String): String {
        val trimmed = rawPassword.trim()
        if (trimmed.isEmpty()) return ""
        val input = "${roomCode.uppercase().trim()}:$trimmed"
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun normalizeRoomCode(input: String): String =
        input.uppercase().replace(Regex("[^A-Z0-9]"), "").take(10)

    fun normalizeFriendCode(input: String): String =
        input.uppercase().replace(Regex("[^A-Z0-9\\-]"), "").take(12)

    fun buildInviteLink(roomCode: String): String =
        "offroadodyssey://join?code=${normalizeRoomCode(roomCode)}"

    fun parseRoomCodeFromUri(rawUri: String?): String? {
        if (rawUri.isNullOrBlank()) return null
        val match = Regex("[?&]code=([A-Za-z0-9]{4,10})").find(rawUri)
        return match?.groupValues?.getOrNull(1)?.uppercase()
    }
}

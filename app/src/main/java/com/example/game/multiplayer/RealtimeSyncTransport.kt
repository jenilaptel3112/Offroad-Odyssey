package com.example.game.multiplayer

import android.util.Log
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.round

/**
 * Clean transport abstraction separating room management from real-time vehicle state sync.
 * Supports:
 * 1. Dedicated WebSocket Realtime Server (when a custom ws:// or wss:// endpoint is configured)
 * 2. Zero-config Cloud State Channel over dedicated Firestore vehicle_states docs with mobile
 *    adaptive throttling (~4-5 Hz moving, ~1.2 Hz idle) so friends play immediately out of the box.
 */
interface RealtimeSyncTransport {
    val transportLabel: String
    fun start(memberUids: List<String>)
    fun updateMembers(memberUids: List<String>)
    fun publishLocalState(state: VehicleSyncStateDoc)
    fun stop()
}

/**
 * Dedicated low-latency WebSocket transport (20 Hz) for external authoritative multiplayer servers.
 * Includes automatic exponential-backoff reconnection and compact JSON state framing.
 */
class WebSocketRealtimeTransport(
    private val serverUrl: String,
    private val roomId: String,
    private val localUid: String,
    private val scope: CoroutineScope,
    private val onRemoteState: (VehicleSyncStateDoc) -> Unit,
    private val onStatusChange: (ConnectionStatus) -> Unit
) : RealtimeSyncTransport {

    override val transportLabel: String = "WS RELAY"

    private val client = OkHttpClient.Builder()
        .pingInterval(12, TimeUnit.SECONDS)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    @Volatile private var webSocket: WebSocket? = null
    @Volatile private var active = false
    private var reconnectJob: Job? = null
    private var reconnectAttempt = 0
    private var lastPublishMs = 0L

    override fun start(memberUids: List<String>) {
        active = true
        reconnectAttempt = 0
        connectInternal()
    }

    override fun updateMembers(memberUids: List<String>) {
        // Server handles room broadcast fan-out automatically
    }

    private fun connectInternal() {
        if (!active) return
        onStatusChange(if (reconnectAttempt == 0) ConnectionStatus.CONNECTING else ConnectionStatus.RECONNECTING)
        val sep = if (serverUrl.contains("?")) "&" else "?"
        val url = "$serverUrl${sep}roomId=$roomId&uid=$localUid"
        val req = Request.Builder().url(url).build()
        webSocket = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                reconnectAttempt = 0
                onStatusChange(ConnectionStatus.CONNECTED)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val json = JSONObject(text)
                    val uid = json.optString("uid", "")
                    if (uid.isBlank() || uid == localUid) return
                    onRemoteState(
                        VehicleSyncStateDoc(
                            uid = uid,
                            x = json.optDouble("x", 0.0),
                            y = json.optDouble("y", 0.0),
                            z = json.optDouble("z", 0.0),
                            qx = json.optDouble("qx", 0.0),
                            qy = json.optDouble("qy", 0.0),
                            qz = json.optDouble("qz", 0.0),
                            qw = json.optDouble("qw", 1.0),
                            vx = json.optDouble("vx", 0.0),
                            vy = json.optDouble("vy", 0.0),
                            vz = json.optDouble("vz", 0.0),
                            avx = json.optDouble("avx", 0.0),
                            avy = json.optDouble("avy", 0.0),
                            avz = json.optDouble("avz", 0.0),
                            steerAngle = json.optDouble("st", 0.0),
                            wheelSpin = json.optDouble("ws", 0.0),
                            compFL = json.optDouble("c0", 0.35),
                            compFR = json.optDouble("c1", 0.35),
                            compRL = json.optDouble("c2", 0.35),
                            compRR = json.optDouble("c3", 0.35),
                            throttle = json.optDouble("th", 0.0),
                            brake = json.optDouble("br", 0.0),
                            speedKmh = json.optDouble("sp", 0.0),
                            headlightsOn = json.optBoolean("hl", false),
                            awd = json.optBoolean("awd", true),
                            terrainType = json.optString("tr", "GRAVEL"),
                            seq = json.optLong("seq", 0L)
                        )
                    )
                } catch (e: Exception) {
                    Log.w("WsSync", "Malformed WS telemetry packet: ${e.message}")
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!active) return
                scheduleReconnect()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!active) return
                scheduleReconnect()
            }
        })
    }

    private fun scheduleReconnect() {
        reconnectJob?.cancel()
        reconnectAttempt++
        val backoffMs = (1000L shl reconnectAttempt.coerceAtMost(4)).coerceAtMost(15000L)
        onStatusChange(ConnectionStatus.RECONNECTING)
        reconnectJob = scope.launch {
            delay(backoffMs)
            if (active) connectInternal()
        }
    }

    override fun publishLocalState(state: VehicleSyncStateDoc) {
        val ws = webSocket ?: return
        val now = System.currentTimeMillis()
        if (now - lastPublishMs < 50L) return // 20 Hz cap
        lastPublishMs = now
        val payload = JSONObject().apply {
            put("t", "state")
            put("roomId", roomId)
            put("uid", localUid)
            put("x", q2(state.x)); put("y", q2(state.y)); put("z", q2(state.z))
            put("qx", q3(state.qx)); put("qy", q3(state.qy)); put("qz", q3(state.qz)); put("qw", q3(state.qw))
            put("vx", q2(state.vx)); put("vy", q2(state.vy)); put("vz", q2(state.vz))
            put("avx", q2(state.avx)); put("avy", q2(state.avy)); put("avz", q2(state.avz))
            put("st", q3(state.steerAngle)); put("ws", q2(state.wheelSpin))
            put("c0", q2(state.compFL)); put("c1", q2(state.compFR)); put("c2", q2(state.compRL)); put("c3", q2(state.compRR))
            put("th", q2(state.throttle)); put("br", q2(state.brake)); put("sp", q1(state.speedKmh))
            put("hl", state.headlightsOn); put("awd", state.awd); put("tr", state.terrainType)
            put("seq", state.seq)
        }.toString()
        ws.send(payload)
    }

    override fun stop() {
        active = false
        reconnectJob?.cancel()
        reconnectJob = null
        webSocket?.close(1000, "Session ended")
        webSocket = null
        onStatusChange(ConnectionStatus.DISCONNECTED)
    }
}

/**
 * Built-in zero-config real-time state channel over dedicated Firestore vehicle_states documents.
 * Uses adaptive mobile bandwidth throttling (220ms moving / 850ms stationary) and quantized floats,
 * attaching individual DocumentReference listeners only for active remote peers (max 3 listeners).
 */
class FirestoreStateChannelTransport(
    private val db: FirebaseFirestore,
    private val roomId: String,
    private val localUid: String,
    private val onRemoteState: (VehicleSyncStateDoc) -> Unit,
    private val onStatusChange: (ConnectionStatus) -> Unit
) : RealtimeSyncTransport {

    override val transportLabel: String = "CLOUD SYNC"

    private val peerListeners = ConcurrentHashMap<String, ListenerRegistration>()
    @Volatile private var active = false
    @Volatile private var lastPublishMs = 0L
    @Volatile private var inFlightWrite = false

    override fun start(memberUids: List<String>) {
        active = true
        onStatusChange(ConnectionStatus.CONNECTED)
        updateMembers(memberUids)
    }

    override fun updateMembers(memberUids: List<String>) {
        if (!active) return
        val remoteUids = memberUids.filter { it != localUid }.toSet()

        // Remove listeners for peers who left
        val stale = peerListeners.keys.filter { it !in remoteUids }
        for (uid in stale) {
            peerListeners.remove(uid)?.remove()
        }

        // Attach individual document listeners for newly joined peers (uses `allow get`, max 3 peers)
        for (uid in remoteUids) {
            if (peerListeners.containsKey(uid)) continue
            val path = "rooms/$roomId/vehicle_states/$uid"
            val reg = db.collection("rooms").document(roomId)
                .collection("vehicle_states").document(uid)
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        handleFirestoreError(err, OperationType.GET, path)
                        return@addSnapshotListener
                    }
                    if (snap != null && snap.exists()) {
                        val doc = snap.toObject(
                            VehicleSyncStateDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                        if (doc != null && doc.uid.isNotBlank()) {
                            onRemoteState(doc)
                        }
                    }
                }
            peerListeners[uid] = reg
        }
    }

    override fun publishLocalState(state: VehicleSyncStateDoc) {
        if (!active || inFlightWrite) return
        val now = System.currentTimeMillis()
        val moving = state.speedKmh > 0.8 || state.throttle > 0.05 || state.brake > 0.05
        val minIntervalMs = if (moving) 220L else 850L
        if (now - lastPublishMs < minIntervalMs) return

        lastPublishMs = now
        inFlightWrite = true

        val path = "rooms/$roomId/vehicle_states/$localUid"
        val payload = hashMapOf<String, Any>(
            "uid" to localUid,
            "x" to q2(state.x).coerceIn(-219.0, 219.0),
            "y" to q2(state.y).coerceIn(-39.0, 139.0),
            "z" to q2(state.z).coerceIn(-219.0, 219.0),
            "qx" to q3(state.qx),
            "qy" to q3(state.qy),
            "qz" to q3(state.qz),
            "qw" to q3(state.qw),
            "vx" to q2(state.vx),
            "vy" to q2(state.vy),
            "vz" to q2(state.vz),
            "avx" to q2(state.avx),
            "avy" to q2(state.avy),
            "avz" to q2(state.avz),
            "steerAngle" to q3(state.steerAngle).coerceIn(-1.19, 1.19),
            "wheelSpin" to q2(state.wheelSpin),
            "compFL" to q2(state.compFL),
            "compFR" to q2(state.compFR),
            "compRL" to q2(state.compRL),
            "compRR" to q2(state.compRR),
            "throttle" to q2(state.throttle).coerceIn(0.0, 1.0),
            "brake" to q2(state.brake).coerceIn(0.0, 1.0),
            "speedKmh" to q1(state.speedKmh).coerceIn(0.0, 179.0),
            "headlightsOn" to state.headlightsOn,
            "awd" to state.awd,
            "terrainType" to state.terrainType,
            "seq" to state.seq,
            "updatedAt" to FieldValue.serverTimestamp()
        )

        db.collection("rooms").document(roomId)
            .collection("vehicle_states").document(localUid)
            .set(payload)
            .addOnCompleteListener { task ->
                inFlightWrite = false
                if (!task.isSuccessful) {
                    task.exception?.let { handleFirestoreError(it, OperationType.WRITE, path) }
                }
            }
    }

    override fun stop() {
        active = false
        for (reg in peerListeners.values) reg.remove()
        peerListeners.clear()
        onStatusChange(ConnectionStatus.DISCONNECTED)
    }
}

private fun q1(v: Double): Double = round(v * 10.0) / 10.0
private fun q2(v: Double): Double = round(v * 100.0) / 100.0
private fun q3(v: Double): Double = round(v * 1000.0) / 1000.0

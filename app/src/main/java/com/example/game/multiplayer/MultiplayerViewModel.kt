package com.example.game.multiplayer

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.game.model.GameCatalog
import com.example.game.model.TimeOfDay
import com.example.game.model.Viewpoint
import com.example.game.model.WeatherType
import com.example.game.physics.VehiclePhysics
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.hypot

/**
 * Authenticated Multiplayer ViewModel keyed by `currentUserId` so account switching or sign-out
 * tears down all Firestore listeners, sync transports, and heartbeats cleanly.
 */
class MultiplayerViewModel(
    private val repository: MultiplayerRepository,
    val currentUserId: String,
    initialDisplayName: String,
    private val wsServerUrl: String = ""
) : ViewModel() {

    private val _route = MutableStateFlow(MultiplayerRoute.HUB)
    val route: StateFlow<MultiplayerRoute> = _route.asStateFlow()

    private val _connectionStatus = MutableStateFlow(ConnectionStatus.CONNECTING)
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus.asStateFlow()

    private val _profile = MutableStateFlow<UserProfileDoc?>(null)
    val profile: StateFlow<UserProfileDoc?> = _profile.asStateFlow()

    private val _publicRooms = MutableStateFlow<List<MultiplayerRoomDoc>>(emptyList())
    val publicRooms: StateFlow<List<MultiplayerRoomDoc>> = _publicRooms.asStateFlow()

    private val _activeRoom = MutableStateFlow<MultiplayerRoomDoc?>(null)
    val activeRoom: StateFlow<MultiplayerRoomDoc?> = _activeRoom.asStateFlow()

    private val _members = MutableStateFlow<List<RoomMemberDoc>>(emptyList())
    val members: StateFlow<List<RoomMemberDoc>> = _members.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<ChatMessageDoc>>(emptyList())
    val chatMessages: StateFlow<List<ChatMessageDoc>> = _chatMessages.asStateFlow()

    private val _friends = MutableStateFlow<List<FriendWithPresence>>(emptyList())
    val friends: StateFlow<List<FriendWithPresence>> = _friends.asStateFlow()

    private val _mutedUids = MutableStateFlow<Set<String>>(emptySet())
    val mutedUids: StateFlow<Set<String>> = _mutedUids.asStateFlow()

    private val _unreadChatCount = MutableStateFlow(0)
    val unreadChatCount: StateFlow<Int> = _unreadChatCount.asStateFlow()

    private val _isChatOpen = MutableStateFlow(false)
    val isChatOpen: StateFlow<Boolean> = _isChatOpen.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    private val _noticeBanner = MutableStateFlow<String?>(null)
    val noticeBanner: StateFlow<String?> = _noticeBanner.asStateFlow()

    private val _pendingJoinCode = MutableStateFlow("")
    val pendingJoinCode: StateFlow<String> = _pendingJoinCode.asStateFlow()

    private val _transportLabel = MutableStateFlow("CLOUD SYNC")
    val transportLabel: StateFlow<String> = _transportLabel.asStateFlow()

    val interpolator = RemoteVehicleInterpolator()

    private val memberMap = ConcurrentHashMap<String, RoomMemberDoc>()
    private val memberJobs = ConcurrentHashMap<String, Job>()
    private var roomObserveJob: Job? = null
    private var chatObserveJob: Job? = null
    private var friendsObserveJob: Job? = null
    private var heartbeatJob: Job? = null
    private var syncTransport: RealtimeSyncTransport? = null
    private val packetSeq = AtomicLong(0L)
    private var lastSeenChatCount = 0
    private var lastKnownHostUid: String = ""
    private var lastKnownMembers: Set<String> = emptySet()

    init {
        bootstrapProfile(initialDisplayName)
        startFriendsObserver()
    }

    private fun bootstrapProfile(initialDisplayName: String) {
        viewModelScope.launch {
            _connectionStatus.value = ConnectionStatus.CONNECTING
            val res = repository.ensureUserProfile(
                preferredName = initialDisplayName,
                vehicleId = GameCatalog.vehicles.first().id,
                paintId = GameCatalog.paintOptions.first().id
            )
            res.onSuccess { prof ->
                _profile.value = prof
                _connectionStatus.value = ConnectionStatus.CONNECTED
                refreshPublicRooms()
            }.onFailure { err ->
                _connectionStatus.value = ConnectionStatus.ERROR
                _errorBanner.value = err.localizedMessage ?: "Failed to connect to multiplayer backend"
            }
        }
    }

    private fun startFriendsObserver() {
        friendsObserveJob?.cancel()
        friendsObserveJob = viewModelScope.launch {
            repository.observeFriends(currentUserId)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    Log.w(TAG, "Friends stream error", fsErr ?: error)
                    emit(emptyList())
                }
                .collect { records ->
                    val enriched = records.map { rec ->
                        val prof = repository.fetchFriendPresence(rec.friendUid)
                        val freshOnline = prof != null && prof.online &&
                            (prof.lastSeenAt == null || (System.currentTimeMillis() - prof.lastSeenAt.toDate().time) < 45_000L)
                        val vName = GameCatalog.vehicles.firstOrNull { it.id == prof?.selectedVehicleId }?.name
                            ?: "Trailblazer 4x4"
                        FriendWithPresence(
                            record = rec,
                            online = freshOnline,
                            currentRoomCode = if (freshOnline) prof?.currentRoomCode.orEmpty() else "",
                            vehicleName = vName
                        )
                    }
                    _friends.value = enriched
                }
        }
    }

    fun navigateTo(target: MultiplayerRoute) {
        _errorBanner.value = null
        _route.value = target
        if (target == MultiplayerRoute.JOIN_ROOM || target == MultiplayerRoute.HUB) {
            refreshPublicRooms()
        }
    }

    fun prefillInviteCode(code: String) {
        _pendingJoinCode.value = MultiplayerCrypto.normalizeRoomCode(code)
        _route.value = MultiplayerRoute.JOIN_ROOM
    }

    fun clearError() { _errorBanner.value = null }

    fun postNotice(message: String) {
        _noticeBanner.value = message
        viewModelScope.launch {
            delay(3600L)
            if (_noticeBanner.value == message) _noticeBanner.value = null
        }
    }

    fun refreshPublicRooms() {
        viewModelScope.launch {
            repository.listPublicWaitingRooms().onSuccess { list ->
                _publicRooms.value = list
            }
        }
    }

    fun updateDisplayName(newName: String) {
        val prof = _profile.value ?: return
        viewModelScope.launch {
            repository.updateDisplayName(newName, prof.friendCode, prof.avatarSeed).onSuccess { clean ->
                _profile.value = prof.copy(displayName = clean)
                _activeRoom.value?.let { room ->
                    repository.updateMyMember(room.id, displayName = clean)
                }
                postNotice("Driver name updated to $clean")
            }.onFailure { err ->
                _errorBanner.value = err.localizedMessage ?: "Failed to update name"
            }
        }
    }

    // ==================== ROOM LIFECYCLE ====================

    fun createRoom(
        config: CreateRoomConfig,
        vehicleId: String,
        paintId: String,
        wheelStyleId: String
    ) {
        val prof = _profile.value ?: UserProfileDoc(
            id = currentUserId,
            uid = currentUserId,
            displayName = "Driver ${currentUserId.take(4).uppercase()}",
            friendCode = MultiplayerCrypto.deriveFriendCode(currentUserId)
        )
        viewModelScope.launch {
            _isBusy.value = true
            _errorBanner.value = null
            _connectionStatus.value = ConnectionStatus.CONNECTING
            val res = repository.createRoom(config, prof, vehicleId, paintId, wheelStyleId)
            _isBusy.value = false
            res.onSuccess { room ->
                attachToRoom(room)
                _route.value = MultiplayerRoute.LOBBY
                postNotice("Room ${room.roomCode} created! Share code with friends.")
            }.onFailure { err ->
                _connectionStatus.value = ConnectionStatus.ERROR
                _errorBanner.value = err.localizedMessage ?: "Failed to create room"
            }
        }
    }

    fun joinRoomByCode(
        code: String,
        password: String,
        vehicleId: String,
        paintId: String,
        wheelStyleId: String
    ) {
        val prof = _profile.value ?: UserProfileDoc(
            id = currentUserId,
            uid = currentUserId,
            displayName = "Driver ${currentUserId.take(4).uppercase()}",
            friendCode = MultiplayerCrypto.deriveFriendCode(currentUserId)
        )
        viewModelScope.launch {
            _isBusy.value = true
            _errorBanner.value = null
            _connectionStatus.value = ConnectionStatus.CONNECTING
            val res = repository.joinRoomByCode(code, password, prof, vehicleId, paintId, wheelStyleId)
            _isBusy.value = false
            res.onSuccess { room ->
                _pendingJoinCode.value = ""
                attachToRoom(room)
                _route.value = MultiplayerRoute.LOBBY
                postNotice("Joined ${room.roomName} (${room.roomCode})")
                repository.sendChatMessage(
                    roomId = room.id,
                    senderName = prof.displayName,
                    text = "${prof.displayName} joined the expedition.",
                    memberUids = room.memberUids,
                    systemNotice = true
                )
            }.onFailure { err ->
                _connectionStatus.value = ConnectionStatus.CONNECTED
                _errorBanner.value = (err as? JoinRoomFailure)?.userMessage
                    ?: err.localizedMessage
                    ?: "Connection failed."
            }
        }
    }

    fun quickJoin(vehicleId: String, paintId: String, wheelStyleId: String) {
        val prof = _profile.value ?: UserProfileDoc(
            id = currentUserId,
            uid = currentUserId,
            displayName = "Driver ${currentUserId.take(4).uppercase()}",
            friendCode = MultiplayerCrypto.deriveFriendCode(currentUserId)
        )
        viewModelScope.launch {
            _isBusy.value = true
            _errorBanner.value = null
            val res = repository.quickJoinPublicRoom(prof, vehicleId, paintId, wheelStyleId)
            _isBusy.value = false
            res.onSuccess { room ->
                attachToRoom(room)
                _route.value = MultiplayerRoute.LOBBY
                postNotice("Quick-joined ${room.roomName}!")
            }.onFailure { err ->
                _errorBanner.value = err.localizedMessage ?: "No public rooms available."
            }
        }
    }

    private fun attachToRoom(initialRoom: MultiplayerRoomDoc) {
        detachRoomListenersOnly()
        _activeRoom.value = initialRoom
        lastKnownHostUid = initialRoom.hostUid
        lastKnownMembers = initialRoom.memberUids.toSet()
        _connectionStatus.value = ConnectionStatus.CONNECTED

        // Observe authoritative room state
        roomObserveJob = viewModelScope.launch {
            repository.observeRoom(initialRoom.id)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    _connectionStatus.value = ConnectionStatus.RECONNECTING
                    _errorBanner.value = "Connection interrupted: ${(fsErr ?: error).localizedMessage}"
                }
                .collect { room ->
                    if (room == null || room.resolvedStatus() == RoomStatus.CLOSED) {
                        postNotice("The host closed the multiplayer room.")
                        detachRoomListenersOnly()
                        _activeRoom.value = null
                        _route.value = MultiplayerRoute.HUB
                        return@collect
                    }

                    // Detect if local player was kicked by the host
                    if (currentUserId !in room.memberUids) {
                        postNotice("You were removed from the room by the host.")
                        detachRoomListenersOnly()
                        _activeRoom.value = null
                        _route.value = MultiplayerRoute.HUB
                        return@collect
                    }

                    // Detect host migration
                    if (lastKnownHostUid.isNotBlank() && lastKnownHostUid != room.hostUid) {
                        val newHostName = memberMap[room.hostUid]?.displayName ?: "Another driver"
                        if (room.hostUid == currentUserId) {
                            postNotice("Host disconnected — you are now the room Host!")
                        } else {
                            postNotice("Host transferred to $newHostName")
                        }
                    }
                    lastKnownHostUid = room.hostUid

                    // Detect peer disconnect / departure notifications
                    val currentSet = room.memberUids.toSet()
                    val departed = lastKnownMembers - currentSet
                    for (depUid in departed) {
                        val name = memberMap[depUid]?.displayName
                        if (name != null) postNotice("$name left the session")
                    }
                    lastKnownMembers = currentSet

                    _activeRoom.value = room
                    syncMemberListeners(room.id, room.memberUids, room.hostUid)

                    // Start or stop real-time vehicle sync transport when room enters PLAYING
                    if (room.resolvedStatus() == RoomStatus.PLAYING) {
                        ensureSyncTransportStarted(room.id, room.memberUids)
                    } else {
                        stopSyncTransport()
                    }
                }
        }

        // Observe room chat (filtered by memberUids arrayContains -> 1:1 rule match)
        chatObserveJob = viewModelScope.launch {
            repository.observeChatMessages(initialRoom.id)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    Log.w(TAG, "Chat listener error", fsErr ?: error)
                }
                .collect { msgs ->
                    val muted = _mutedUids.value
                    val filtered = msgs.filter { it.senderUid !in muted || it.systemNotice }
                    if (!_isChatOpen.value && filtered.size > lastSeenChatCount) {
                        val latest = filtered.lastOrNull()
                        if (latest != null && latest.senderUid != currentUserId) {
                            _unreadChatCount.value += (filtered.size - lastSeenChatCount)
                            if (latest.quickMessage) {
                                postNotice("${latest.senderName}: ${latest.text}")
                            }
                        }
                    }
                    lastSeenChatCount = filtered.size
                    _chatMessages.value = filtered
                }
        }

        // Heartbeat & stale-host migration monitor (runs every 4.5s)
        heartbeatJob = viewModelScope.launch {
            while (true) {
                delay(4500L)
                val room = _activeRoom.value ?: break
                repository.updateMyMember(room.id, connected = true)
                repository.updatePresence(online = true, currentRoomCode = room.roomCode)

                // Check for unresponsive host (> 18s stale heartbeat) -> graceful host migration
                if (room.hostUid != currentUserId && room.memberUids.size >= 2) {
                    val hostMember = memberMap[room.hostUid]
                    val hostHeartbeatMs = hostMember?.lastHeartbeatAt?.toDate()?.time
                    val now = System.currentTimeMillis()
                    if (hostHeartbeatMs != null && now - hostHeartbeatMs > 18_000L) {
                        val eligibleNext = room.memberUids.firstOrNull { it != room.hostUid }
                        if (eligibleNext == currentUserId) {
                            repository.claimHostMigration(room, room.hostUid)
                        }
                    }
                }
            }
        }
    }

    private fun syncMemberListeners(roomId: String, memberUids: List<String>, hostUid: String) {
        val activeSet = memberUids.toSet()
        // Cancel listeners for removed members
        val toRemove = memberJobs.keys.filter { it !in activeSet }
        for (uid in toRemove) {
            memberJobs.remove(uid)?.cancel()
            memberMap.remove(uid)
        }
        // Attach individual doc listeners for active members (max 4)
        for (uid in memberUids) {
            if (memberJobs.containsKey(uid)) continue
            memberJobs[uid] = viewModelScope.launch {
                repository.observeRoomMember(roomId, uid)
                    .catch { error ->
                        val fsErr = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (fsErr == null && error is CancellationException) throw error
                    }
                    .collect { member ->
                        if (member != null) {
                            memberMap[uid] = member
                        } else {
                            memberMap.remove(uid)
                        }
                        publishOrderedMembers(memberUids, hostUid)
                    }
            }
        }
        publishOrderedMembers(memberUids, hostUid)
        syncTransport?.updateMembers(memberUids)
    }

    private fun publishOrderedMembers(memberUids: List<String>, hostUid: String) {
        val ordered = memberUids.mapNotNull { memberMap[it] }
        _members.value = ordered
        interpolator.updateMemberRoster(memberMap, hostUid)
    }

    private fun ensureSyncTransportStarted(roomId: String, memberUids: List<String>) {
        val existing = syncTransport
        if (existing != null) {
            existing.updateMembers(memberUids)
            return
        }
        val transport: RealtimeSyncTransport = if (wsServerUrl.startsWith("ws://") || wsServerUrl.startsWith("wss://")) {
            WebSocketRealtimeTransport(
                serverUrl = wsServerUrl,
                roomId = roomId,
                localUid = currentUserId,
                scope = viewModelScope,
                onRemoteState = { state -> interpolator.onRemotePacket(state) },
                onStatusChange = { st -> _connectionStatus.value = st }
            )
        } else {
            FirestoreStateChannelTransport(
                db = repository.db,
                roomId = roomId,
                localUid = currentUserId,
                onRemoteState = { state -> interpolator.onRemotePacket(state) },
                onStatusChange = { st -> _connectionStatus.value = st }
            )
        }
        _transportLabel.value = transport.transportLabel
        syncTransport = transport
        transport.start(memberUids)
    }

    private fun stopSyncTransport() {
        syncTransport?.stop()
        syncTransport = null
        interpolator.clear()
    }

    private fun detachRoomListenersOnly() {
        roomObserveJob?.cancel(); roomObserveJob = null
        chatObserveJob?.cancel(); chatObserveJob = null
        heartbeatJob?.cancel(); heartbeatJob = null
        memberJobs.values.forEach { it.cancel() }
        memberJobs.clear()
        memberMap.clear()
        _members.value = emptyList()
        _chatMessages.value = emptyList()
        _unreadChatCount.value = 0
        lastSeenChatCount = 0
        stopSyncTransport()
    }

    // ==================== LOBBY ACTIONS ====================

    fun updateMyVehicleChoice(vehicleId: String, paintId: String, wheelStyleId: String) {
        val room = _activeRoom.value ?: return
        val allowed = room.resolvedRestriction().allowedVehicleId
        val effective = allowed ?: vehicleId
        viewModelScope.launch {
            repository.updateMyMember(
                roomId = room.id,
                vehicleId = effective,
                paintId = paintId,
                wheelStyleId = wheelStyleId
            )
        }
    }

    fun toggleReady() {
        val room = _activeRoom.value ?: return
        val me = memberMap[currentUserId] ?: return
        viewModelScope.launch {
            repository.updateMyMember(room.id, ready = !me.ready)
        }
    }

    fun updateHostSettings(
        weather: WeatherType? = null,
        timeOfDay: TimeOfDay? = null,
        gameMode: MultiplayerGameMode? = null,
        vehicleRestriction: VehicleRestriction? = null,
        publicRoom: Boolean? = null,
        maxPlayers: Int? = null
    ) {
        val room = _activeRoom.value ?: return
        if (room.hostUid != currentUserId) return
        viewModelScope.launch {
            repository.updateHostRoomSettings(
                roomId = room.id,
                weather = weather,
                timeOfDay = timeOfDay,
                gameMode = gameMode,
                vehicleRestriction = vehicleRestriction,
                publicRoom = publicRoom,
                maxPlayers = maxPlayers
            )
        }
    }

    fun kickPlayer(targetUid: String) {
        val room = _activeRoom.value ?: return
        if (room.hostUid != currentUserId) return
        val targetName = memberMap[targetUid]?.displayName ?: "Player"
        viewModelScope.launch {
            repository.kickPlayer(room.id, targetUid, room.memberUids).onSuccess {
                postNotice("$targetName was removed from the lobby")
            }
        }
    }

    fun startSession(defaultCheckpointId: String = "vp_snow_pass") {
        val room = _activeRoom.value ?: return
        if (room.hostUid != currentUserId) return
        viewModelScope.launch {
            _isBusy.value = true
            val cpId = if (room.resolvedGameMode() == MultiplayerGameMode.CHECKPOINT_RACE) {
                room.activeCheckpointId.ifBlank { defaultCheckpointId }
            } else {
                ""
            }
            val res = repository.startGameSession(room.id, cpId)
            _isBusy.value = false
            res.onFailure { err ->
                _errorBanner.value = err.localizedMessage ?: "Could not start multiplayer session"
            }
        }
    }

    fun closeRoomAsHost() {
        val room = _activeRoom.value ?: return
        if (room.hostUid != currentUserId) return
        viewModelScope.launch {
            repository.closeRoom(room.id, room.roomCode)
            detachRoomListenersOnly()
            _activeRoom.value = null
            _route.value = MultiplayerRoute.HUB
        }
    }

    fun leaveActiveRoom() {
        val room = _activeRoom.value ?: return
        detachRoomListenersOnly()
        _activeRoom.value = null
        _route.value = MultiplayerRoute.HUB
        viewModelScope.launch {
            repository.leaveRoom(room)
        }
    }

    // ==================== REAL-TIME VEHICLE PHYSICS SYNC & AUTHORITATIVE CHALLENGES ====================

    fun publishLocalPhysicsState(physics: VehiclePhysics, inputThrottle: Float, inputBrake: Float) {
        val transport = syncTransport ?: return
        val room = _activeRoom.value ?: return
        if (room.resolvedStatus() != RoomStatus.PLAYING) return

        val wheels = physics.suspension.wheels
        val avgSteer = (wheels[0].steerAngleRad + wheels[1].steerAngleRad) * 0.5f
        val state = VehicleSyncStateDoc(
            uid = currentUserId,
            x = physics.position.x.toDouble(),
            y = physics.position.y.toDouble(),
            z = physics.position.z.toDouble(),
            qx = physics.orientation.x.toDouble(),
            qy = physics.orientation.y.toDouble(),
            qz = physics.orientation.z.toDouble(),
            qw = physics.orientation.w.toDouble(),
            vx = physics.velocity.x.toDouble(),
            vy = physics.velocity.y.toDouble(),
            vz = physics.velocity.z.toDouble(),
            avx = physics.angularVelocity.x.toDouble(),
            avy = physics.angularVelocity.y.toDouble(),
            avz = physics.angularVelocity.z.toDouble(),
            steerAngle = avgSteer.toDouble(),
            wheelSpin = wheels[0].spinAngleRad.toDouble(),
            compFL = wheels[0].compression.toDouble(),
            compFR = wheels[1].compression.toDouble(),
            compRL = wheels[2].compression.toDouble(),
            compRR = wheels[3].compression.toDouble(),
            throttle = inputThrottle.toDouble(),
            brake = inputBrake.toDouble(),
            speedKmh = physics.speedKmh.toDouble(),
            headlightsOn = physics.headlightsOn,
            awd = physics.isAwd,
            terrainType = physics.dominantTerrain.name,
            seq = packetSeq.incrementAndGet()
        )
        transport.publishLocalState(state)
    }

    /** Host-authoritative checkpoint verification: validates real positions against the active checkpoint. */
    fun checkAuthoritativeCheckpointRace(
        localPhysics: VehiclePhysics,
        viewpoints: List<Viewpoint>
    ) {
        val room = _activeRoom.value ?: return
        if (room.hostUid != currentUserId) return
        if (room.resolvedStatus() != RoomStatus.PLAYING) return
        val cpId = room.activeCheckpointId
        if (cpId.isBlank() || room.challengeWinnerUid.isNotBlank()) return
        val targetVp = viewpoints.firstOrNull { it.id == cpId } ?: return

        // Check host distance
        val hostDist = hypot(
            (localPhysics.position.x - targetVp.x).toDouble(),
            (localPhysics.position.z - targetVp.z).toDouble()
        )
        if (hostDist < 14.0) {
            awardCheckpointWinner(room, currentUserId, memberMap[currentUserId]?.displayName ?: "Host", targetVp.name)
            return
        }

        // Check remote members' authoritative tracked positions
        for (uid in room.memberUids) {
            if (uid == currentUserId) continue
            val pos = interpolator.getTrackedPosition(uid) ?: continue
            val d = hypot((pos.x - targetVp.x).toDouble(), (pos.z - targetVp.z).toDouble())
            if (d < 14.0) {
                awardCheckpointWinner(room, uid, memberMap[uid]?.displayName ?: "Driver", targetVp.name)
                return
            }
        }
    }

    private fun awardCheckpointWinner(room: MultiplayerRoomDoc, winnerUid: String, winnerName: String, cpName: String) {
        viewModelScope.launch {
            repository.updateHostRoomSettings(
                roomId = room.id,
                challengeWinnerUid = winnerUid,
                challengeWinnerName = winnerName
            )
            repository.sendChatMessage(
                roomId = room.id,
                senderName = "EXPEDITION",
                text = "$winnerName reached $cpName first!",
                memberUids = room.memberUids,
                systemNotice = true
            )
        }
    }

    fun startCheckpointChallenge(vp: Viewpoint) {
        val room = _activeRoom.value ?: return
        if (room.hostUid != currentUserId) return
        viewModelScope.launch {
            repository.updateHostRoomSettings(
                roomId = room.id,
                gameMode = MultiplayerGameMode.CHECKPOINT_RACE,
                activeCheckpointId = vp.id,
                challengeWinnerUid = "",
                challengeWinnerName = ""
            )
            repository.sendChatMessage(
                roomId = room.id,
                senderName = "EXPEDITION",
                text = "Checkpoint Challenge started! Race to ${vp.name}!",
                memberUids = room.memberUids,
                systemNotice = true
            )
        }
    }

    fun toggleHelpRequest() {
        val room = _activeRoom.value ?: return
        val me = memberMap[currentUserId] ?: return
        val next = !me.helpRequested
        viewModelScope.launch {
            repository.updateMyMember(room.id, helpRequested = next)
            if (next) {
                repository.sendChatMessage(
                    roomId = room.id,
                    senderName = me.displayName,
                    text = "Help me! My rig is stuck — need a tow!",
                    memberUids = room.memberUids,
                    quickMessage = true
                )
            }
        }
    }

    fun assistStuckFriend(friendName: String) {
        val room = _activeRoom.value ?: return
        val me = memberMap[currentUserId] ?: return
        viewModelScope.launch {
            repository.sendChatMessage(
                roomId = room.id,
                senderName = me.displayName,
                text = "Winching $friendName back onto the trail!",
                memberUids = room.memberUids,
                quickMessage = true
            )
            postNotice("Assisted $friendName with recovery winch!")
        }
    }

    // ==================== CHAT, MUTE, REPORT & FRIENDS ====================

    fun setChatOpen(open: Boolean) {
        _isChatOpen.value = open
        if (open) _unreadChatCount.value = 0
    }

    fun sendChat(text: String, quickMessage: Boolean = false) {
        val room = _activeRoom.value ?: return
        val senderName = memberMap[currentUserId]?.displayName
            ?: _profile.value?.displayName
            ?: "Driver"
        viewModelScope.launch {
            repository.sendChatMessage(
                roomId = room.id,
                senderName = senderName,
                text = text,
                memberUids = room.memberUids,
                quickMessage = quickMessage
            )
        }
    }

    fun toggleMutePlayer(targetUid: String) {
        if (targetUid == currentUserId) return
        val cur = _mutedUids.value
        _mutedUids.value = if (targetUid in cur) cur - targetUid else cur + targetUid
        val name = memberMap[targetUid]?.displayName ?: "Player"
        postNotice(if (targetUid in _mutedUids.value) "Muted $name" else "Unmuted $name")
    }

    fun reportPlayer(targetUid: String, targetName: String, reason: String) {
        val roomId = _activeRoom.value?.id ?: "general"
        viewModelScope.launch {
            repository.reportPlayer(targetUid, targetName, roomId, reason).onSuccess {
                postNotice("Report submitted for $targetName")
            }
        }
    }

    fun addFriendByCode(code: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _errorBanner.value = null
            val res = repository.addFriendByCode(code)
            _isBusy.value = false
            res.onSuccess { rec ->
                postNotice("Added ${rec.friendName} to Friends!")
            }.onFailure { err ->
                _errorBanner.value = err.localizedMessage ?: "Could not add friend"
            }
        }
    }

    fun removeFriend(friendUid: String) {
        viewModelScope.launch {
            repository.removeFriend(friendUid)
        }
    }

    suspend fun teardownBeforeSignOut() {
        val room = _activeRoom.value
        detachRoomListenersOnly()
        friendsObserveJob?.cancel(); friendsObserveJob = null
        _activeRoom.value = null
        if (room != null) {
            runCatching { repository.leaveRoom(room) }
        } else {
            runCatching { repository.updatePresence(online = false, currentRoomCode = "") }
        }
    }

    override fun onCleared() {
        detachRoomListenersOnly()
        friendsObserveJob?.cancel()
        super.onCleared()
    }

    private companion object {
        const val TAG = "MultiplayerVM"
    }
}

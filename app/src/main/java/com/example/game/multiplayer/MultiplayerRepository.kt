package com.example.game.multiplayer

import android.content.Context
import com.example.R
import com.example.game.model.TimeOfDay
import com.example.game.model.WeatherType
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID
import kotlin.math.abs

/**
 * Zero-trust Cloud Firestore repository for Offroad Odyssey Online Multiplayer.
 * Always initializes with the custom database ID from R.string.firestore_database_id.
 */
class MultiplayerRepository(
    val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing multiplayer.")

    // ==================== PROFILE & PRESENCE ====================

    suspend fun ensureUserProfile(
        preferredName: String,
        vehicleId: String,
        paintId: String
    ): Result<UserProfileDoc> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val userRef = db.collection("users").document(uid)
            val snap = userRef.get().await()
            val friendCode = MultiplayerCrypto.deriveFriendCode(uid)
            val safeName = sanitizeDisplayName(preferredName, uid)
            val avatarSeed = (abs(uid.hashCode()) % 8).toLong()

            if (!snap.exists()) {
                val payload = mapOf(
                    "uid" to uid,
                    "displayName" to safeName,
                    "avatarSeed" to avatarSeed,
                    "friendCode" to friendCode,
                    "online" to true,
                    "currentRoomCode" to "",
                    "selectedVehicleId" to vehicleId,
                    "selectedPaintId" to paintId,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userRef.set(payload).await()
                registerFriendCode(uid, friendCode, safeName, avatarSeed)
                Result.success(
                    UserProfileDoc(
                        id = uid,
                        uid = uid,
                        displayName = safeName,
                        avatarSeed = avatarSeed,
                        friendCode = friendCode,
                        online = true,
                        currentRoomCode = "",
                        selectedVehicleId = vehicleId,
                        selectedPaintId = paintId
                    )
                )
            } else {
                userRef.update(
                    mapOf(
                        "online" to true,
                        "selectedVehicleId" to vehicleId,
                        "selectedPaintId" to paintId,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                val existing = snap.toObject(
                    UserProfileDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfileDoc(id = uid, uid = uid, displayName = safeName, friendCode = friendCode)
                registerFriendCode(uid, existing.friendCode.ifBlank { friendCode }, existing.displayName, existing.avatarSeed)
                Result.success(existing.copy(online = true))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private suspend fun registerFriendCode(uid: String, code: String, displayName: String, avatarSeed: Long) {
        val path = "friend_codes/$code"
        try {
            val ref = db.collection("friend_codes").document(code)
            val snap = ref.get().await()
            if (!snap.exists()) {
                ref.set(
                    mapOf(
                        "uid" to uid,
                        "displayName" to displayName,
                        "avatarSeed" to avatarSeed,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else if (snap.getString("uid") == uid) {
                ref.update(
                    mapOf(
                        "displayName" to displayName,
                        "avatarSeed" to avatarSeed
                    )
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
        }
    }

    suspend fun updateDisplayName(newName: String, friendCode: String, avatarSeed: Long): Result<String> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val clean = sanitizeDisplayName(newName, uid)
            path = "users/$uid"
            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to clean,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (friendCode.isNotBlank()) {
                registerFriendCode(uid, friendCode, clean, avatarSeed)
            }
            Result.success(clean)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePresence(online: Boolean, currentRoomCode: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            db.collection("users").document(uid).update(
                mapOf(
                    "online" to online,
                    "currentRoomCode" to currentRoomCode.take(10),
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ==================== FRIENDS SYSTEM ====================

    fun observeFriends(userId: String): Flow<List<FriendRecordDoc>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user friend stream" }
        val path = "users/$uid/friends"
        emitAll(
            db.collection("users").document(uid).collection("friends")
                .snapshots()
                .map { qs ->
                    qs.toObjects(FriendRecordDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.friendName.lowercase() }
                }
                .catch { err ->
                    val fsErr = generateSequence(err) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && err is CancellationException) throw err
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: err, OperationType.LIST, path)
                    }
                    throw err
                }
        )
    }

    suspend fun addFriendByCode(rawCode: String): Result<FriendRecordDoc> {
        var path = "friend_codes"
        return try {
            val uid = requireUserId()
            val code = MultiplayerCrypto.normalizeFriendCode(rawCode)
            require(code.length >= 4) { "Enter a valid friend code (e.g. OD-4K9M)." }
            path = "friend_codes/$code"
            val codeSnap = db.collection("friend_codes").document(code).get().await()
            if (!codeSnap.exists()) {
                return Result.failure(IllegalArgumentException("No player found with friend code $code."))
            }
            val entry = codeSnap.toObject(FriendCodeDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalArgumentException("Invalid friend entry."))
            if (entry.uid == uid) {
                return Result.failure(IllegalArgumentException("You cannot add yourself as a friend."))
            }

            path = "users/$uid/friends/${entry.uid}"
            val payload = mapOf(
                "friendUid" to entry.uid,
                "friendName" to entry.displayName.take(24),
                "friendCode" to code,
                "avatarSeed" to entry.avatarSeed.coerceIn(0L, 7L),
                "addedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid).collection("friends").document(entry.uid)
                .set(payload).await()
            Result.success(
                FriendRecordDoc(
                    id = entry.uid,
                    friendUid = entry.uid,
                    friendName = entry.displayName,
                    friendCode = code,
                    avatarSeed = entry.avatarSeed
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun removeFriend(friendUid: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid/friends/$friendUid"
            db.collection("users").document(uid).collection("friends").document(friendUid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchFriendPresence(friendUid: String): UserProfileDoc? {
        val path = "users/$friendUid"
        return try {
            requireUserId()
            val snap = db.collection("users").document(friendUid).get().await()
            if (!snap.exists()) return null
            snap.toObject(UserProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            null
        }
    }

    // ==================== ROOM CREATION, DISCOVERY & JOINING ====================

    suspend fun createRoom(
        config: CreateRoomConfig,
        hostProfile: UserProfileDoc,
        vehicleId: String,
        paintId: String,
        wheelStyleId: String
    ): Result<MultiplayerRoomDoc> {
        var path = "rooms"
        return try {
            val uid = requireUserId()
            val roomName = config.roomName.trim().ifBlank { "Green Valley Expedition" }.take(36)
            require(roomName.length >= 2) { "Room name must be at least 2 characters." }
            val maxPlayers = config.maxPlayers.coerceIn(2, 4).toLong()
            val roomId = "room_${UUID.randomUUID().toString().replace("-", "").take(16)}"

            // Reserve a backend-verified unique short room code (retries if collision)
            var reservedCode = ""
            for (attempt in 0 until 6) {
                val candidate = MultiplayerCrypto.generateRoomCode()
                val codePath = "room_codes/$candidate"
                path = codePath
                val codeRef = db.collection("room_codes").document(candidate)
                val existsSnap = codeRef.get().await()
                if (!existsSnap.exists()) {
                    codeRef.set(
                        mapOf(
                            "roomId" to roomId,
                            "hostUid" to uid,
                            "publicRoom" to config.publicRoom,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    reservedCode = candidate
                    break
                }
            }
            if (reservedCode.isBlank()) {
                return Result.failure(IllegalStateException("Could not allocate a unique room code. Please retry."))
            }

            val passwordHash = if (config.passwordProtected && config.password.isNotBlank()) {
                MultiplayerCrypto.hashRoomPassword(reservedCode, config.password)
            } else {
                ""
            }
            val passwordProtected = passwordHash.isNotEmpty()
            val allowedVehicle = config.vehicleRestriction.allowedVehicleId ?: vehicleId

            path = "rooms/$roomId"
            val roomPayload = mapOf(
                "roomCode" to reservedCode,
                "roomName" to roomName,
                "hostUid" to uid,
                "maxPlayers" to maxPlayers,
                "mapId" to "green_valley",
                "weather" to config.weather.name,
                "timeOfDay" to config.timeOfDay.name,
                "gameMode" to config.gameMode.name,
                "publicRoom" to config.publicRoom,
                "passwordProtected" to passwordProtected,
                "passwordHash" to passwordHash,
                "vehicleRestriction" to config.vehicleRestriction.name,
                "status" to RoomStatus.WAITING.name,
                "memberUids" to listOf(uid),
                "activeCheckpointId" to "",
                "challengeWinnerUid" to "",
                "challengeWinnerName" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("rooms").document(roomId).set(roomPayload).await()

            // Create host member document AFTER room exists (satisfies Parent Gate isRoomMember)
            path = "rooms/$roomId/members/$uid"
            val memberPayload = mapOf(
                "uid" to uid,
                "displayName" to sanitizeDisplayName(hostProfile.displayName, uid),
                "avatarSeed" to hostProfile.avatarSeed.coerceIn(0L, 7L),
                "vehicleId" to allowedVehicle,
                "paintId" to paintId,
                "wheelStyleId" to wheelStyleId,
                "ready" to true,
                "connected" to true,
                "helpRequested" to false,
                "joinedAt" to FieldValue.serverTimestamp(),
                "lastHeartbeatAt" to FieldValue.serverTimestamp()
            )
            db.collection("rooms").document(roomId).collection("members").document(uid).set(memberPayload).await()
            updatePresence(online = true, currentRoomCode = reservedCode)

            Result.success(
                MultiplayerRoomDoc(
                    id = roomId,
                    roomCode = reservedCode,
                    roomName = roomName,
                    hostUid = uid,
                    maxPlayers = maxPlayers,
                    mapId = "green_valley",
                    weather = config.weather.name,
                    timeOfDay = config.timeOfDay.name,
                    gameMode = config.gameMode.name,
                    publicRoom = config.publicRoom,
                    passwordProtected = passwordProtected,
                    passwordHash = passwordHash,
                    vehicleRestriction = config.vehicleRestriction.name,
                    status = RoomStatus.WAITING.name,
                    memberUids = listOf(uid)
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun lookupRoomByCode(rawCode: String): Result<MultiplayerRoomDoc> {
        var path = "room_codes"
        return try {
            requireUserId()
            val code = MultiplayerCrypto.normalizeRoomCode(rawCode)
            if (code.length < 4) return Result.failure(JoinRoomFailure.RoomNotFound())

            path = "room_codes/$code"
            val codeSnap = db.collection("room_codes").document(code).get().await()
            if (!codeSnap.exists()) return Result.failure(JoinRoomFailure.RoomNotFound())
            val codeDoc = codeSnap.toObject(RoomCodeDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(JoinRoomFailure.RoomNotFound())

            path = "rooms/${codeDoc.roomId}"
            val roomSnap = db.collection("rooms").document(codeDoc.roomId).get().await()
            if (!roomSnap.exists()) return Result.failure(JoinRoomFailure.RoomNotFound())
            val room = roomSnap.toObject(MultiplayerRoomDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(JoinRoomFailure.RoomNotFound())
            if (room.resolvedStatus() == RoomStatus.CLOSED) {
                return Result.failure(JoinRoomFailure.RoomNotFound())
            }
            Result.success(room)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(JoinRoomFailure.ConnectionFailed(e.localizedMessage ?: "Network error"))
        }
    }

    suspend fun joinRoomByCode(
        rawCode: String,
        password: String,
        profile: UserProfileDoc,
        vehicleId: String,
        paintId: String,
        wheelStyleId: String
    ): Result<MultiplayerRoomDoc> {
        val lookup = lookupRoomByCode(rawCode)
        val room = lookup.getOrElse { return Result.failure(it) }
        return joinRoomInternal(room, password, profile, vehicleId, paintId, wheelStyleId)
    }

    suspend fun listPublicWaitingRooms(): Result<List<MultiplayerRoomDoc>> {
        val path = "rooms"
        return try {
            requireUserId()
            val qs = db.collection("rooms")
                .whereEqualTo("publicRoom", true)
                .whereEqualTo("status", RoomStatus.WAITING.name)
                .limit(15)
                .get()
                .await()
            val rooms = qs.toObjects(MultiplayerRoomDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { it.memberUids.size < it.maxPlayers }
                .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            Result.success(rooms)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun quickJoinPublicRoom(
        profile: UserProfileDoc,
        vehicleId: String,
        paintId: String,
        wheelStyleId: String
    ): Result<MultiplayerRoomDoc> {
        val listRes = listPublicWaitingRooms()
        val rooms = listRes.getOrElse { return Result.failure(it) }
        val openRoom = rooms.firstOrNull { !it.passwordProtected && it.memberUids.size < it.maxPlayers }
            ?: return Result.failure(IllegalStateException("No open public rooms waiting right now. Create a room to host friends!"))
        return joinRoomInternal(openRoom, "", profile, vehicleId, paintId, wheelStyleId)
    }

    private suspend fun joinRoomInternal(
        room: MultiplayerRoomDoc,
        password: String,
        profile: UserProfileDoc,
        vehicleId: String,
        paintId: String,
        wheelStyleId: String
    ): Result<MultiplayerRoomDoc> {
        var path = "rooms/${room.id}"
        return try {
            val uid = requireUserId()
            val alreadyMember = uid in room.memberUids
            if (!alreadyMember) {
                when {
                    room.resolvedStatus() == RoomStatus.CLOSED ->
                        return Result.failure(JoinRoomFailure.RoomNotFound())
                    room.resolvedStatus() == RoomStatus.PLAYING ->
                        return Result.failure(JoinRoomFailure.RoomAlreadyStarted())
                    room.memberUids.size >= room.maxPlayers ->
                        return Result.failure(JoinRoomFailure.RoomFull())
                    room.passwordProtected -> {
                        val expectedHash = MultiplayerCrypto.hashRoomPassword(room.roomCode, password)
                        if (expectedHash.isEmpty() || expectedHash != room.passwordHash) {
                            return Result.failure(JoinRoomFailure.IncorrectPassword())
                        }
                    }
                }
            }

            val roomRef = db.collection("rooms").document(room.id)
            val updatedMembers = if (alreadyMember) room.memberUids else (room.memberUids + uid)
            if (!alreadyMember) {
                db.runTransaction { tx ->
                    val snap = tx.get(roomRef)
                    val cur = snap.toObject(MultiplayerRoomDoc::class.java)
                        ?: throw JoinRoomFailure.RoomNotFound()
                    if (cur.resolvedStatus() == RoomStatus.CLOSED) throw JoinRoomFailure.RoomNotFound()
                    if (cur.resolvedStatus() == RoomStatus.PLAYING) throw JoinRoomFailure.RoomAlreadyStarted()
                    if (uid !in cur.memberUids) {
                        if (cur.memberUids.size >= cur.maxPlayers) throw JoinRoomFailure.RoomFull()
                        tx.update(
                            roomRef,
                            mapOf(
                                "memberUids" to (cur.memberUids + uid),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }.await()
            }

            // Upsert member document inside rooms/{roomId}/members/{uid}
            val effectiveVehicle = room.resolvedRestriction().allowedVehicleId ?: vehicleId
            path = "rooms/${room.id}/members/$uid"
            val memberRef = roomRef.collection("members").document(uid)
            val memberSnap = memberRef.get().await()
            if (!memberSnap.exists()) {
                memberRef.set(
                    mapOf(
                        "uid" to uid,
                        "displayName" to sanitizeDisplayName(profile.displayName, uid),
                        "avatarSeed" to profile.avatarSeed.coerceIn(0L, 7L),
                        "vehicleId" to effectiveVehicle,
                        "paintId" to paintId,
                        "wheelStyleId" to wheelStyleId,
                        "ready" to false,
                        "connected" to true,
                        "helpRequested" to false,
                        "joinedAt" to FieldValue.serverTimestamp(),
                        "lastHeartbeatAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                memberRef.update(
                    mapOf(
                        "connected" to true,
                        "vehicleId" to effectiveVehicle,
                        "paintId" to paintId,
                        "wheelStyleId" to wheelStyleId,
                        "lastHeartbeatAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            updatePresence(online = true, currentRoomCode = room.roomCode)
            Result.success(room.copy(memberUids = updatedMembers))
        } catch (e: JoinRoomFailure) {
            Result.failure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(JoinRoomFailure.ConnectionFailed(e.localizedMessage ?: "Unable to join room"))
        }
    }

    // ==================== REAL-TIME ROOM & CHAT STREAMS ====================

    fun observeRoom(roomId: String): Flow<MultiplayerRoomDoc?> = flow {
        val uid = requireUserId()
        val path = "rooms/$roomId"
        emitAll(
            db.collection("rooms").document(roomId)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(MultiplayerRoomDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { err ->
                    val fsErr = generateSequence(err) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && err is CancellationException) throw err
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: err, OperationType.GET, path)
                    }
                    throw err
                }
        )
    }

    fun observeRoomMember(roomId: String, memberUid: String): Flow<RoomMemberDoc?> = flow {
        val uid = requireUserId()
        val path = "rooms/$roomId/members/$memberUid"
        emitAll(
            db.collection("rooms").document(roomId)
                .collection("members").document(memberUid)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(RoomMemberDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { err ->
                    val fsErr = generateSequence(err) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && err is CancellationException) throw err
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: err, OperationType.GET, path)
                    }
                    throw err
                }
        )
    }

    fun observeChatMessages(roomId: String): Flow<List<ChatMessageDoc>> = flow {
        val uid = requireUserId()
        val path = "rooms/$roomId/chat"
        emitAll(
            db.collection("rooms").document(roomId).collection("chat")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { qs ->
                    qs.toObjects(ChatMessageDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                        .takeLast(60)
                }
                .catch { err ->
                    val fsErr = generateSequence(err) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && err is CancellationException) throw err
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: err, OperationType.LIST, path)
                    }
                    throw err
                }
        )
    }

    // ==================== LOBBY & HOST CONTROLS ====================

    suspend fun updateMyMember(
        roomId: String,
        displayName: String? = null,
        vehicleId: String? = null,
        paintId: String? = null,
        wheelStyleId: String? = null,
        ready: Boolean? = null,
        connected: Boolean? = null,
        helpRequested: Boolean? = null
    ): Result<Unit> {
        var path = "rooms/$roomId/members"
        return try {
            val uid = requireUserId()
            path = "rooms/$roomId/members/$uid"
            val updates = hashMapOf<String, Any>("lastHeartbeatAt" to FieldValue.serverTimestamp())
            displayName?.let { updates["displayName"] = sanitizeDisplayName(it, uid) }
            vehicleId?.let { updates["vehicleId"] = it }
            paintId?.let { updates["paintId"] = it }
            wheelStyleId?.let { updates["wheelStyleId"] = it }
            ready?.let { updates["ready"] = it }
            connected?.let { updates["connected"] = it }
            helpRequested?.let { updates["helpRequested"] = it }
            db.collection("rooms").document(roomId).collection("members").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateHostRoomSettings(
        roomId: String,
        weather: WeatherType? = null,
        timeOfDay: TimeOfDay? = null,
        gameMode: MultiplayerGameMode? = null,
        vehicleRestriction: VehicleRestriction? = null,
        publicRoom: Boolean? = null,
        maxPlayers: Int? = null,
        activeCheckpointId: String? = null,
        challengeWinnerUid: String? = null,
        challengeWinnerName: String? = null
    ): Result<Unit> {
        val path = "rooms/$roomId"
        return try {
            requireUserId()
            val updates = hashMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            weather?.let { updates["weather"] = it.name }
            timeOfDay?.let { updates["timeOfDay"] = it.name }
            gameMode?.let { updates["gameMode"] = it.name }
            vehicleRestriction?.let { updates["vehicleRestriction"] = it.name }
            publicRoom?.let { updates["publicRoom"] = it }
            maxPlayers?.let { updates["maxPlayers"] = it.coerceIn(2, 4).toLong() }
            activeCheckpointId?.let { updates["activeCheckpointId"] = it.take(40) }
            challengeWinnerUid?.let { updates["challengeWinnerUid"] = it.take(128) }
            challengeWinnerName?.let { updates["challengeWinnerName"] = it.take(30) }
            db.collection("rooms").document(roomId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun kickPlayer(roomId: String, targetUid: String, currentMembers: List<String>): Result<Unit> {
        val path = "rooms/$roomId"
        return try {
            val uid = requireUserId()
            require(targetUid != uid) { "Host cannot kick themselves." }
            val updated = currentMembers.filter { it != targetUid }
            db.collection("rooms").document(roomId).update(
                mapOf(
                    "memberUids" to updated,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            // Clean up kicked player's member & vehicle state docs
            runCatching {
                db.collection("rooms").document(roomId).collection("members").document(targetUid).delete().await()
                db.collection("rooms").document(roomId).collection("vehicle_states").document(targetUid).delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun startGameSession(roomId: String, initialCheckpointId: String = ""): Result<Unit> {
        val path = "rooms/$roomId"
        return try {
            requireUserId()
            db.collection("rooms").document(roomId).update(
                mapOf(
                    "status" to RoomStatus.PLAYING.name,
                    "activeCheckpointId" to initialCheckpointId.take(40),
                    "challengeWinnerUid" to "",
                    "challengeWinnerName" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun closeRoom(roomId: String, roomCode: String): Result<Unit> {
        val path = "rooms/$roomId"
        return try {
            requireUserId()
            db.collection("rooms").document(roomId).update(
                mapOf(
                    "status" to RoomStatus.CLOSED.name,
                    "memberUids" to emptyList<String>(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            runCatching {
                db.collection("room_codes").document(roomCode).delete().await()
            }
            updatePresence(online = true, currentRoomCode = "")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Leaves the room cleanly. If the leaving player is the Host and other players remain,
     * transfers host authority to the next member in `memberUids` and updates `room_codes/{code}`.
     * If no players remain, marks the room CLOSED and releases the room code.
     */
    suspend fun leaveRoom(room: MultiplayerRoomDoc): Result<Unit> {
        val path = "rooms/${room.id}"
        return try {
            val uid = requireUserId()
            val roomRef = db.collection("rooms").document(room.id)
            runCatching {
                roomRef.collection("vehicle_states").document(uid).delete().await()
                roomRef.collection("members").document(uid).delete().await()
            }

            val remaining = room.memberUids.filter { it != uid }
            if (room.hostUid == uid) {
                if (remaining.isEmpty()) {
                    roomRef.update(
                        mapOf(
                            "status" to RoomStatus.CLOSED.name,
                            "memberUids" to emptyList<String>(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    runCatching { db.collection("room_codes").document(room.roomCode).delete().await() }
                } else {
                    val nextHost = remaining.first()
                    roomRef.update(
                        mapOf(
                            "hostUid" to nextHost,
                            "memberUids" to remaining,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    runCatching {
                        db.collection("room_codes").document(room.roomCode).update(
                            mapOf("hostUid" to nextHost)
                        ).await()
                    }
                }
            } else if (uid in room.memberUids) {
                roomRef.update(
                    mapOf(
                        "memberUids" to remaining,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            updatePresence(online = true, currentRoomCode = "")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /** Called by the next remaining member if the host's heartbeat goes stale (disconnected). */
    suspend fun claimHostMigration(room: MultiplayerRoomDoc, staleHostUid: String): Result<Unit> {
        val path = "rooms/${room.id}"
        return try {
            val uid = requireUserId()
            val updatedMembers = room.memberUids.filter { it != staleHostUid }
            if (uid !in updatedMembers) return Result.failure(IllegalStateException("Not a member"))
            db.collection("rooms").document(room.id).update(
                mapOf(
                    "hostUid" to uid,
                    "memberUids" to updatedMembers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            runCatching {
                db.collection("room_codes").document(room.roomCode).update(
                    mapOf("hostUid" to uid)
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ==================== CHAT & MODERATION ====================

    suspend fun sendChatMessage(
        roomId: String,
        senderName: String,
        text: String,
        memberUids: List<String>,
        quickMessage: Boolean = false,
        systemNotice: Boolean = false
    ): Result<Unit> {
        val path = "rooms/$roomId/chat"
        return try {
            val uid = requireUserId()
            val clean = text.trim().take(200)
            require(clean.isNotEmpty()) { "Message cannot be empty" }
            val safeMembers = (memberUids + uid).distinct().take(4)
            val msgRef = db.collection("rooms").document(roomId).collection("chat").document()
            msgRef.set(
                mapOf(
                    "senderUid" to uid,
                    "senderName" to sanitizeDisplayName(senderName, uid),
                    "text" to clean,
                    "quickMessage" to quickMessage,
                    "systemNotice" to systemNotice,
                    "memberUids" to safeMembers,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun reportPlayer(
        reportedUid: String,
        reportedName: String,
        roomId: String,
        reason: String
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid/reports"
            val reportRef = db.collection("users").document(uid).collection("reports").document()
            reportRef.set(
                mapOf(
                    "reporterUid" to uid,
                    "reportedUid" to reportedUid.take(128),
                    "reportedName" to reportedName.take(30),
                    "roomId" to roomId.take(128),
                    "reason" to reason.trim().ifBlank { "Inappropriate behavior" }.take(200),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    companion object {
        fun sanitizeDisplayName(raw: String?, uid: String): String {
            val cleaned = raw.orEmpty().trim().replace(Regex("\\s+"), " ").take(24)
            return if (cleaned.length >= 2) cleaned else "Driver ${uid.take(4).uppercase()}"
        }
    }
}

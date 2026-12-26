package com.example.data

import com.google.firebase.auth.FirebaseAuth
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
import kotlin.random.Random

class GameRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    // --- USER PROFILE ---

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val loggable = fsError ?: (error as? Exception)
                    if (loggable != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(loggable, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureProfile(defaultCallsign: String): Result<UserProfile> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (existing != null) return Result.success(existing)
            }
            val cleanCallsign = defaultCallsign.trim().take(24).ifEmpty { "Pilot${uid.take(4).uppercase()}" }
            val safeCallsign = if (cleanCallsign.length < 2) "${cleanCallsign}X" else cleanCallsign
            val payload = mapOf(
                "userId" to uid,
                "callsign" to safeCallsign,
                "totalScore" to 0L,
                "tagsCount" to 0L,
                "merchFound" to 0L,
                "unlockedMerchIds" to listOf("neon_jacket"),
                "equippedSkinId" to "neon_jacket",
                "equippedAccentHex" to MerchCatalog.byId("neon_jacket").accentHex,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(
                UserProfile(
                    id = uid,
                    userId = uid,
                    callsign = safeCallsign,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun equipMerch(merchId: String): Result<Unit> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val item = MerchCatalog.byId(merchId)
            db.collection("users").document(uid).update(
                mapOf(
                    "equippedSkinId" to item.id,
                    "equippedAccentHex" to item.accentHex,
                    "updatedAt" to FieldValue.serverTimestamp(),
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

    suspend fun recordMatchProgress(
        addedScore: Long,
        addedTags: Long,
        newMerchIds: List<String>,
        currentUnlocked: List<String>,
    ): Result<Unit> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val mergedMerch = (currentUnlocked + newMerchIds).distinct().take(20)
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (addedScore > 0L) updates["totalScore"] = FieldValue.increment(addedScore)
            if (addedTags > 0L) updates["tagsCount"] = FieldValue.increment(addedTags)
            if (newMerchIds.isNotEmpty()) {
                updates["merchFound"] = FieldValue.increment(newMerchIds.size.toLong())
                updates["unlockedMerchIds"] = mergedMerch
            }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCallsign(callsign: String): Result<Unit> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val cleaned = callsign.trim().take(24)
            require(cleaned.length >= 2) { "Callsign must be at least 2 characters" }
            db.collection("users").document(uid).update(
                mapOf(
                    "callsign" to cleaned,
                    "updatedAt" to FieldValue.serverTimestamp(),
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

    // --- MULTIPLAYER ROOMS ---

    fun observeMyRooms(userId: String): Flow<List<MatchRoom>> = flow {
        val path = "rooms"
        emitAll(
            db.collection(path)
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(MatchRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.status != "ENDED" }
                        .sortedByDescending { it.updatedAt ?: it.createdAt }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val loggable = fsError ?: (error as? Exception)
                    if (loggable != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(loggable, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeRoom(roomCode: String): Flow<MatchRoom?> = flow {
        val code = roomCode.uppercase()
        val path = "rooms/$code"
        emitAll(
            db.collection("rooms").document(code)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(MatchRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val loggable = fsError ?: (error as? Exception)
                    if (loggable != null && auth.currentUser != null) {
                        handleFirestoreError(loggable, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createRoom(mapId: String): Result<MatchRoom> {
        var path = "rooms"
        return try {
            val uid = requireUserId()
            val prefix = when (mapId) {
                "miami_bay" -> "MIA"
                "tokyo_harbor" -> "TYO"
                "sydney_cove" -> "SYD"
                "sf_bay" -> "SFO"
                else -> "OPS"
            }
            val code = "$prefix${Random.nextInt(100, 999)}"
            path = "rooms/$code"
            val payload = mapOf(
                "hostUid" to uid,
                "roomCode" to code,
                "mapId" to mapId,
                "status" to "LOBBY",
                "openJoin" to true,
                "maxPlayers" to 6L,
                "memberUids" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("rooms").document(code).set(payload).await()
            Result.success(
                MatchRoom(
                    id = code,
                    hostUid = uid,
                    roomCode = code,
                    mapId = mapId,
                    status = "LOBBY",
                    openJoin = true,
                    maxPlayers = 6L,
                    memberUids = listOf(uid),
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinRoomByCode(rawCode: String): Result<MatchRoom> {
        val code = rawCode.trim().uppercase().replace("-", "").replace(" ", "")
        val path = "rooms/$code"
        return try {
            val uid = requireUserId()
            require(code.matches(Regex("^[A-Z0-9]{4,10}$"))) { "Enter a valid room code (e.g. MIA427)" }
            val docRef = db.collection("rooms").document(code)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalArgumentException("Room $code not found"))
            }
            val room = snap.toObject(MatchRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Could not read room $code"))
            if (room.status == "ENDED") {
                return Result.failure(IllegalStateException("Room $code has already ended"))
            }
            if (uid !in room.memberUids) {
                if (!room.openJoin) {
                    return Result.failure(IllegalStateException("Room $code is closed"))
                }
                if (room.memberUids.size >= room.maxPlayers) {
                    return Result.failure(IllegalStateException("Room $code is full"))
                }
                val newMembers = room.memberUids + uid
                docRef.update(
                    mapOf(
                        "memberUids" to newMembers,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
                Result.success(room.copy(memberUids = newMembers))
            } else {
                Result.success(room)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateRoomStatus(roomCode: String, status: String): Result<Unit> {
        val code = roomCode.uppercase()
        val path = "rooms/$code"
        return try {
            requireUserId()
            db.collection("rooms").document(code).update(
                mapOf(
                    "status" to status,
                    "updatedAt" to FieldValue.serverTimestamp(),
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

    suspend fun updateRoomMap(roomCode: String, mapId: String): Result<Unit> {
        val code = roomCode.uppercase()
        val path = "rooms/$code"
        return try {
            requireUserId()
            db.collection("rooms").document(code).update(
                mapOf(
                    "mapId" to mapId,
                    "updatedAt" to FieldValue.serverTimestamp(),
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

    suspend fun leaveRoom(room: MatchRoom): Result<Unit> {
        val path = "rooms/${room.roomCode}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("rooms").document(room.roomCode)
            if (room.hostUid == uid) {
                docRef.update(
                    mapOf(
                        "status" to "ENDED",
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val updatedMembers = room.memberUids.filterNot { it == uid }
                if (updatedMembers.isNotEmpty()) {
                    docRef.update(
                        mapOf(
                            "memberUids" to updatedMembers,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- LIVE PLAYER PRESENCE ---

    fun observePlayersInRoom(roomCode: String, userId: String): Flow<List<PlayerPresence>> = flow {
        val code = roomCode.uppercase()
        val path = "rooms/$code/players"
        emitAll(
            db.collection("rooms").document(code).collection("players")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PlayerPresence::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val loggable = fsError ?: (error as? Exception)
                    if (loggable != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(loggable, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun publishPresence(
        roomCode: String,
        memberUids: List<String>,
        presence: PlayerPresence,
    ): Result<Unit> {
        val code = roomCode.uppercase()
        var path = "rooms/$code/players"
        return try {
            val uid = requireUserId()
            path = "rooms/$code/players/$uid"
            val effectiveMembers = if (uid in memberUids) memberUids else (memberUids + uid)
            val payload = mapOf(
                "playerUid" to uid,
                "roomCode" to code,
                "callsign" to presence.callsign.trim().take(24).ifEmpty { "Agent" },
                "x" to presence.x.coerceIn(0.0, 2500.0),
                "y" to presence.y.coerceIn(0.0, 2500.0),
                "heading" to presence.heading.coerceIn(-7.0, 7.0),
                "mode" to presence.mode,
                "hp" to presence.hp.coerceIn(0L, 100L),
                "shield" to presence.shield.coerceIn(0L, 100L),
                "score" to presence.score.coerceIn(0L, 1000000L),
                "accentHex" to presence.accentHex,
                "emote" to presence.emote.take(16),
                "emoteSeq" to presence.emoteSeq.coerceIn(0L, 1000000L),
                "memberUids" to effectiveMembers.take(8),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("rooms").document(code).collection("players").document(uid)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- MERCH DROP CLAIMS ---

    fun observeDropClaims(roomCode: String, userId: String): Flow<List<DropClaim>> = flow {
        val code = roomCode.uppercase()
        val path = "rooms/$code/drops"
        emitAll(
            db.collection("rooms").document(code).collection("drops")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(DropClaim::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val loggable = fsError ?: (error as? Exception)
                    if (loggable != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(loggable, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun claimDrop(
        roomCode: String,
        dropId: String,
        merchId: String,
        callsign: String,
        memberUids: List<String>,
    ): Result<Unit> {
        val code = roomCode.uppercase()
        val path = "rooms/$code/drops/$dropId"
        return try {
            val uid = requireUserId()
            val effectiveMembers = if (uid in memberUids) memberUids else (memberUids + uid)
            val payload = mapOf(
                "roomCode" to code,
                "merchId" to merchId,
                "claimedByUid" to uid,
                "claimedByCallsign" to callsign.trim().take(24).ifEmpty { "Agent" },
                "memberUids" to effectiveMembers.take(8),
                "claimedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("rooms").document(code).collection("drops").document(dropId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }
}

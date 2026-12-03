package com.example.data.firebase

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Immutable
import com.example.core.chess.engine.AiDifficulty
import com.example.core.chess.model.PieceColor
import com.example.core.chess.model.TimeControl
import com.example.data.preferences.UserPreferences
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.security.SecureRandom

enum class OnlineRoomPhase {
    WAITING,
    ACTIVE,
    FINISHED
}

@Immutable
data class OnlineMatchSession(
    val roomCode: String,
    val timeControlId: String = TimeControl.RAPID_10_0.id,
    val phase: OnlineRoomPhase = OnlineRoomPhase.WAITING,
    val whiteUid: String = "",
    val whiteName: String = "White Player",
    val whiteCountryCode: String = "INTL",
    val whiteAvatarUrl: String = "",
    val whiteElo: Int = 1200,
    val whiteConnected: Boolean = true,
    val whiteLastSeenMs: Long = System.currentTimeMillis(),
    val blackUid: String = "",
    val blackName: String = "Waiting for Opponent...",
    val blackCountryCode: String = "INTL",
    val blackAvatarUrl: String = "",
    val blackElo: Int = 1200,
    val blackConnected: Boolean = false,
    val blackLastSeenMs: Long = 0L,
    val moveUciList: List<String> = emptyList(),
    val whiteTimeMillis: Long = TimeControl.RAPID_10_0.minutes * 60_000L,
    val blackTimeMillis: Long = TimeControl.RAPID_10_0.minutes * 60_000L,
    val winnerColor: String? = null,
    val endReason: String? = null,
    val isFromCache: Boolean = false,
    val isCloudBacked: Boolean = false,
    val isPrivateRoom: Boolean = false,
    val isAiFallback: Boolean = false,
    val aiDifficultyId: String = AiDifficulty.MEDIUM.id
)

sealed interface RoomJoinResult {
    data class Success(
        val roomCode: String,
        val assignedColor: PieceColor,
        val isCloudBacked: Boolean,
        val isPrivateRoom: Boolean = true
    ) : RoomJoinResult
    data class Error(val message: String) : RoomJoinResult
}

@Immutable
data class RealisticOpponentProfile(
    val displayName: String,
    val countryCode: String,
    val elo: Int,
    val difficulty: AiDifficulty,
    val avatarUrl: String = ""
)

data class GlobalMatchFound(
    val roomCode: String,
    val assignedColor: PieceColor,
    val opponentName: String,
    val opponentCountryCode: String = "INTL",
    val opponentElo: Int,
    val isAiFallback: Boolean,
    val isPrivateRoom: Boolean = false
)

/**
 * Manages:
 * 1. Global Online Matchmaking (`matchmaking_queue` -> `online_matches/{roomCode}`) with a
 *    15-second automatic AI Bot fallback (realistic player name, country badge, 1150-1300 ELO).
 * 2. Play with Friend private rooms stored in Cloud Firestore (`private_rooms/{roomCode}`)
 *    so two players connect immediately via a 6-character Room Code.
 */
class OnlineMatchRepository(
    private val context: Context,
    private val authRepository: AuthRepository
) {
    companion object {
        private const val TAG = "RoyalChessOnlineRepo"
        const val COLLECTION_ONLINE_MATCHES = "online_matches"
        const val COLLECTION_PRIVATE_ROOMS = "private_rooms"
        private const val COLLECTION_MATCHMAKING_QUEUE = "matchmaking_queue"
        private const val ROOM_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private const val ROOM_CODE_LENGTH = 6
        const val GLOBAL_MATCHMAKING_TIMEOUT_SECONDS = 15
        private const val QUEUE_STALE_MS = 45_000L
        private val secureRandom = SecureRandom()

        private val realisticBotRoster: List<Pair<String, String>> = listOf(
            "Daniel K." to "US",
            "Sofia M." to "ES",
            "Arjun P." to "IN",
            "Elena V." to "DE",
            "Liam O." to "GB",
            "Kenji T." to "JP",
            "Nadia R." to "FR",
            "Mateo S." to "BR",
            "Zainab A." to "PK",
            "Lukas B." to "CA",
            "Chloe D." to "AU",
            "Omar H." to "TR",
            "Hannah W." to "NL",
            "Viktor N." to "SE"
        )

        // Process-local store for AI Bot fallback matches and offline preview rooms
        private val localRooms = MutableStateFlow<Map<String, OnlineMatchSession>>(emptyMap())

        fun generateRoomCode(): String = buildString(ROOM_CODE_LENGTH) {
            repeat(ROOM_CODE_LENGTH) {
                append(ROOM_CODE_ALPHABET[secureRandom.nextInt(ROOM_CODE_ALPHABET.length)])
            }
        }

        fun generateRealisticOpponent(): RealisticOpponentProfile {
            val (displayName, countryCode) = realisticBotRoster[secureRandom.nextInt(realisticBotRoster.size)]
            val opponentElo = 1150 + secureRandom.nextInt(151) // 1150..1300 rating range
            val difficulty = if (opponentElo < 1210) AiDifficulty.EASY else AiDifficulty.MEDIUM
            return RealisticOpponentProfile(
                displayName = displayName,
                countryCode = countryCode,
                elo = opponentElo,
                difficulty = difficulty,
                avatarUrl = ""
            )
        }

        fun collectionFor(isPrivateRoom: Boolean): String =
            if (isPrivateRoom) COLLECTION_PRIVATE_ROOMS else COLLECTION_ONLINE_MATCHES
    }

    val isCloudOnlineEnabled: Boolean
        get() = FirebaseAvailability.isConfigured(context)

    fun resolvePlayerId(preferences: UserPreferences): String {
        return authRepository.currentCloudUid()
            ?: preferences.authEmail.takeIf { it.isNotBlank() }?.hashCode()?.toUInt()?.toString()
            ?: "local_${preferences.displayName.lowercase().replace(Regex("[^a-z0-9]"), "")}"
    }

    private fun shareableAvatarForMatch(preferences: UserPreferences): String {
        return ProfileAvatarRepository.normalizeAvatarForCloud(preferences.avatarUrl)
    }

    suspend fun createFriendRoom(
        preferences: UserPreferences,
        timeControl: TimeControl
    ): RoomJoinResult {
        val code = generateRoomCode()
        val uid = resolvePlayerId(preferences)
        val initialMillis = timeControl.minutes * 60_000L
        val now = System.currentTimeMillis()
        val avatar = shareableAvatarForMatch(preferences)

        val db = firestoreOrNull()
        if (db == null) {
            val session = OnlineMatchSession(
                roomCode = code,
                timeControlId = timeControl.id,
                phase = OnlineRoomPhase.ACTIVE,
                whiteUid = uid,
                whiteName = preferences.displayName,
                whiteCountryCode = preferences.regionCode,
                whiteAvatarUrl = preferences.avatarUrl,
                whiteElo = preferences.localElo,
                whiteConnected = true,
                whiteLastSeenMs = now,
                blackUid = "friend_preview_peer",
                blackName = "Friend (Room $code)",
                blackCountryCode = "INTL",
                blackAvatarUrl = "",
                blackElo = preferences.localElo,
                blackConnected = true,
                blackLastSeenMs = now,
                whiteTimeMillis = initialMillis,
                blackTimeMillis = initialMillis,
                isCloudBacked = false,
                isPrivateRoom = true
            )
            localRooms.update { it + (code to session) }
            return RoomJoinResult.Success(
                roomCode = code,
                assignedColor = PieceColor.WHITE,
                isCloudBacked = false,
                isPrivateRoom = true
            )
        }

        val docData = mapOf(
            "roomCode" to code,
            "timeControlId" to timeControl.id,
            "phase" to OnlineRoomPhase.WAITING.name,
            "isPrivateRoom" to true,
            "whiteUid" to uid,
            "whitePlayerId" to uid,
            "whiteName" to preferences.displayName,
            "whiteCountryCode" to preferences.regionCode,
            "whiteAvatarUrl" to avatar,
            "whiteElo" to preferences.localElo,
            "whiteConnected" to true,
            "whiteLastSeenMs" to now,
            "blackUid" to "",
            "blackPlayerId" to "",
            "blackName" to "Waiting for Opponent...",
            "blackCountryCode" to "INTL",
            "blackAvatarUrl" to "",
            "blackElo" to 1200,
            "blackConnected" to false,
            "blackLastSeenMs" to 0L,
            "moveUciList" to emptyList<String>(),
            "whiteTimeMillis" to initialMillis,
            "blackTimeMillis" to initialMillis,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        return try {
            db.collection(COLLECTION_PRIVATE_ROOMS).document(code).set(docData).awaitResult()
            RoomJoinResult.Success(
                roomCode = code,
                assignedColor = PieceColor.WHITE,
                isCloudBacked = true,
                isPrivateRoom = true
            )
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to create Firestore private room: ${t.message}")
            RoomJoinResult.Error("Could not create private room. Please check your connection.")
        }
    }

    /**
     * Watches a newly created `private_rooms/{code}` document so the host is automatically
     * launched into the live match the moment their friend joins with the 6-character code.
     */
    fun observePrivateRoomActivated(roomCode: String): Flow<Boolean> {
        val code = roomCode.trim().uppercase()
        val db = firestoreOrNull() ?: return localRooms.map { it[code]?.phase == OnlineRoomPhase.ACTIVE }
        return callbackFlow {
            val registration = db.collection(COLLECTION_PRIVATE_ROOMS)
                .document(code)
                .addSnapshotListener { snap, error ->
                    if (error != null || snap == null || !snap.exists()) return@addSnapshotListener
                    val phase = snap.getString("phase")
                    val blackUid = snap.getString("blackUid").orEmpty()
                        .ifBlank { snap.getString("blackPlayerId").orEmpty() }
                    if (phase == OnlineRoomPhase.ACTIVE.name && blackUid.isNotBlank()) {
                        trySend(true)
                    }
                }
            awaitClose { registration.remove() }
        }
    }

    suspend fun joinFriendRoom(
        rawCode: String,
        preferences: UserPreferences
    ): RoomJoinResult {
        val code = rawCode.trim().uppercase()
        if (code.length != ROOM_CODE_LENGTH) {
            return RoomJoinResult.Error("Please enter a valid 6-character room code.")
        }
        val uid = resolvePlayerId(preferences)
        val now = System.currentTimeMillis()
        val avatar = shareableAvatarForMatch(preferences)
        val db = firestoreOrNull()

        if (db == null) {
            val existing = localRooms.value[code]
            val session = existing?.copy(
                phase = OnlineRoomPhase.ACTIVE,
                blackUid = uid,
                blackName = preferences.displayName,
                blackCountryCode = preferences.regionCode,
                blackAvatarUrl = preferences.avatarUrl,
                blackElo = preferences.localElo,
                blackConnected = true,
                blackLastSeenMs = now,
                isPrivateRoom = true
            ) ?: OnlineMatchSession(
                roomCode = code,
                timeControlId = preferences.defaultTimeControl.id,
                phase = OnlineRoomPhase.ACTIVE,
                whiteUid = "host_friend_$code",
                whiteName = "Host ($code)",
                whiteCountryCode = "INTL",
                whiteAvatarUrl = "",
                whiteElo = 1250,
                whiteConnected = true,
                whiteLastSeenMs = now,
                blackUid = uid,
                blackName = preferences.displayName,
                blackCountryCode = preferences.regionCode,
                blackAvatarUrl = preferences.avatarUrl,
                blackElo = preferences.localElo,
                blackConnected = true,
                blackLastSeenMs = now,
                whiteTimeMillis = preferences.defaultTimeControl.minutes * 60_000L,
                blackTimeMillis = preferences.defaultTimeControl.minutes * 60_000L,
                isCloudBacked = false,
                isPrivateRoom = true
            )
            localRooms.update { it + (code to session) }
            val color = if (existing?.whiteUid == uid) PieceColor.WHITE else PieceColor.BLACK
            return RoomJoinResult.Success(
                roomCode = code,
                assignedColor = color,
                isCloudBacked = false,
                isPrivateRoom = true
            )
        }

        return try {
            val docRef = db.collection(COLLECTION_PRIVATE_ROOMS).document(code)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) {
                    throw IllegalStateException("NOT_FOUND")
                }
                if (snap.getString("phase") == OnlineRoomPhase.FINISHED.name) {
                    throw IllegalStateException("ROOM_FINISHED")
                }
                val whiteUid = snap.getString("whiteUid").orEmpty()
                    .ifBlank { snap.getString("whitePlayerId").orEmpty() }
                val blackUid = snap.getString("blackUid").orEmpty()
                    .ifBlank { snap.getString("blackPlayerId").orEmpty() }

                when {
                    whiteUid == uid -> {
                        tx.set(
                            docRef,
                            mapOf("whiteConnected" to true, "whiteLastSeenMs" to now),
                            SetOptions.merge()
                        )
                        PieceColor.WHITE
                    }
                    blackUid == uid -> {
                        tx.set(
                            docRef,
                            mapOf("blackConnected" to true, "blackLastSeenMs" to now),
                            SetOptions.merge()
                        )
                        PieceColor.BLACK
                    }
                    blackUid.isNotBlank() -> {
                        throw IllegalStateException("ROOM_FULL")
                    }
                    else -> {
                        tx.set(
                            docRef,
                            mapOf(
                                "phase" to OnlineRoomPhase.ACTIVE.name,
                                "blackUid" to uid,
                                "blackPlayerId" to uid,
                                "blackName" to preferences.displayName,
                                "blackCountryCode" to preferences.regionCode,
                                "blackAvatarUrl" to avatar,
                                "blackElo" to preferences.localElo,
                                "blackConnected" to true,
                                "blackLastSeenMs" to now,
                                "updatedAt" to FieldValue.serverTimestamp()
                            ),
                            SetOptions.merge()
                        )
                        PieceColor.BLACK
                    }
                }
            }.awaitResult().let { assignedColor ->
                RoomJoinResult.Success(
                    roomCode = code,
                    assignedColor = assignedColor,
                    isCloudBacked = true,
                    isPrivateRoom = true
                )
            }
        } catch (t: Throwable) {
            when (t.message) {
                "NOT_FOUND" -> RoomJoinResult.Error("Room \"$code\" was not found. Double-check the code with your friend.")
                "ROOM_FINISHED" -> RoomJoinResult.Error("Room \"$code\" has already ended. Ask your friend to create a new room code.")
                "ROOM_FULL" -> RoomJoinResult.Error("Room \"$code\" is already full.")
                else -> {
                    Log.w(TAG, "Failed to join Firestore private room: ${t.message}")
                    RoomJoinResult.Error("Unable to join room \"$code\". Please check your connection.")
                }
            }
        }
    }

    /**
     * Checks Firestore `matchmaking_queue` for a waiting human player worldwide with the same
     * time control. If found, claims the ticket atomically inside a Firestore transaction and
     * pairs both players (queued player = White, joiner = Black).
     */
    suspend fun tryClaimWaitingHumanMatch(
        preferences: UserPreferences,
        timeControl: TimeControl
    ): GlobalMatchFound? {
        val db = firestoreOrNull() ?: return null
        val myUid = resolvePlayerId(preferences)
        val now = System.currentTimeMillis()
        val myAvatar = shareableAvatarForMatch(preferences)

        return try {
            val waitingDocs = db.collection(COLLECTION_MATCHMAKING_QUEUE)
                .whereEqualTo("status", "WAITING")
                .whereEqualTo("timeControlId", timeControl.id)
                .limit(10)
                .get()
                .awaitResult()

            val candidate = waitingDocs.documents.firstOrNull { doc ->
                val peerUid = doc.getString("uid").orEmpty()
                val createdAt = doc.getLong("createdAtMs") ?: 0L
                peerUid.isNotBlank() && peerUid != myUid && (now - createdAt) <= QUEUE_STALE_MS
            } ?: return null

            val roomCode = generateRoomCode()
            val initialMillis = timeControl.minutes * 60_000L
            val candidateRef = candidate.reference
            val matchRef = db.collection(COLLECTION_ONLINE_MATCHES).document(roomCode)

            db.runTransaction { tx ->
                val freshCandidate = tx.get(candidateRef)
                if (!freshCandidate.exists() || freshCandidate.getString("status") != "WAITING") {
                    throw IllegalStateException("TICKET_CLAIMED")
                }
                val peerUid = freshCandidate.getString("uid").orEmpty()
                if (peerUid.isBlank() || peerUid == myUid) {
                    throw IllegalStateException("INVALID_CANDIDATE")
                }
                val peerName = freshCandidate.getString("displayName").orEmpty().ifBlank { "Global Player" }
                val peerCountry = freshCandidate.getString("countryCode").orEmpty().ifBlank { "INTL" }
                val peerAvatar = freshCandidate.getString("avatarUrl").orEmpty()
                val peerElo = (freshCandidate.getLong("elo") ?: 1200L).toInt()

                val matchDoc = mapOf(
                    "roomCode" to roomCode,
                    "timeControlId" to timeControl.id,
                    "phase" to OnlineRoomPhase.ACTIVE.name,
                    "isPrivateRoom" to false,
                    "whiteUid" to peerUid,
                    "whitePlayerId" to peerUid,
                    "whiteName" to peerName,
                    "whiteCountryCode" to peerCountry,
                    "whiteAvatarUrl" to peerAvatar,
                    "whiteElo" to peerElo,
                    "whiteConnected" to true,
                    "whiteLastSeenMs" to now,
                    "blackUid" to myUid,
                    "blackPlayerId" to myUid,
                    "blackName" to preferences.displayName,
                    "blackCountryCode" to preferences.regionCode,
                    "blackAvatarUrl" to myAvatar,
                    "blackElo" to preferences.localElo,
                    "blackConnected" to true,
                    "blackLastSeenMs" to now,
                    "moveUciList" to emptyList<String>(),
                    "whiteTimeMillis" to initialMillis,
                    "blackTimeMillis" to initialMillis,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                tx.set(matchRef, matchDoc)
                tx.set(
                    candidateRef,
                    mapOf(
                        "status" to "MATCHED",
                        "roomCode" to roomCode,
                        "opponentName" to preferences.displayName,
                        "opponentCountryCode" to preferences.regionCode,
                        "opponentElo" to preferences.localElo,
                        "matchedAtMs" to now
                    ),
                    SetOptions.merge()
                )

                GlobalMatchFound(
                    roomCode = roomCode,
                    assignedColor = PieceColor.BLACK,
                    opponentName = peerName,
                    opponentCountryCode = peerCountry,
                    opponentElo = peerElo,
                    isAiFallback = false,
                    isPrivateRoom = false
                )
            }.awaitResult()
        } catch (t: Throwable) {
            Log.w(TAG, "Global matchmaking claim attempt skipped: ${t.message}")
            null
        }
    }

    /**
     * Enqueues the local player in Firestore `matchmaking_queue` so another worldwide player
     * can claim and pair with them during the 15-second search window.
     */
    suspend fun enqueueGlobalTicket(
        preferences: UserPreferences,
        timeControl: TimeControl
    ): String? {
        val db = firestoreOrNull() ?: return null
        val myUid = resolvePlayerId(preferences)
        val ticketId = "${myUid}_${System.currentTimeMillis()}"
        val payload = mapOf(
            "uid" to myUid,
            "displayName" to preferences.displayName,
            "countryCode" to preferences.regionCode,
            "avatarUrl" to shareableAvatarForMatch(preferences),
            "elo" to preferences.localElo,
            "timeControlId" to timeControl.id,
            "status" to "WAITING",
            "createdAtMs" to System.currentTimeMillis()
        )
        return try {
            db.collection(COLLECTION_MATCHMAKING_QUEUE).document(ticketId).set(payload).awaitResult()
            ticketId
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to enqueue matchmaking ticket: ${t.message}")
            null
        }
    }

    fun observeGlobalQueueTicket(ticketId: String): Flow<GlobalMatchFound?> {
        val db = firestoreOrNull() ?: return callbackFlow {
            trySend(null)
            awaitClose { }
        }
        return callbackFlow {
            val registration = db.collection(COLLECTION_MATCHMAKING_QUEUE)
                .document(ticketId)
                .addSnapshotListener { snap, error ->
                    if (error != null || snap == null || !snap.exists()) return@addSnapshotListener
                    if (snap.getString("status") == "MATCHED") {
                        val code = snap.getString("roomCode").orEmpty()
                        if (code.isNotBlank()) {
                            trySend(
                                GlobalMatchFound(
                                    roomCode = code,
                                    assignedColor = PieceColor.WHITE,
                                    opponentName = snap.getString("opponentName").orEmpty().ifBlank { "Global Opponent" },
                                    opponentCountryCode = snap.getString("opponentCountryCode").orEmpty().ifBlank { "INTL" },
                                    opponentElo = (snap.getLong("opponentElo") ?: 1200L).toInt(),
                                    isAiFallback = false,
                                    isPrivateRoom = false
                                )
                            )
                        }
                    }
                }
            awaitClose { registration.remove() }
        }
    }

    suspend fun cancelGlobalQueueTicket(ticketId: String?) {
        if (ticketId.isNullOrBlank()) return
        val db = firestoreOrNull() ?: return
        runCatching {
            db.collection(COLLECTION_MATCHMAKING_QUEUE).document(ticketId).delete().awaitResult()
        }
    }

    /**
     * Seamless 15-second matchmaking timeout fallback: pairs the user with a realistic AI Bot
     * opponent (realistic name, country badge, 1150-1300 rating) so the match starts immediately.
     */
    fun createRealisticAiFallbackMatch(
        preferences: UserPreferences,
        timeControl: TimeControl
    ): GlobalMatchFound {
        val code = generateRoomCode()
        val myUid = resolvePlayerId(preferences)
        val opponent = generateRealisticOpponent()
        val now = System.currentTimeMillis()
        val initialMillis = timeControl.minutes * 60_000L

        val session = OnlineMatchSession(
            roomCode = code,
            timeControlId = timeControl.id,
            phase = OnlineRoomPhase.ACTIVE,
            whiteUid = myUid,
            whiteName = preferences.displayName,
            whiteCountryCode = preferences.regionCode,
            whiteAvatarUrl = preferences.avatarUrl,
            whiteElo = preferences.localElo,
            whiteConnected = true,
            whiteLastSeenMs = now,
            blackUid = "ai_bot_$code",
            blackName = opponent.displayName,
            blackCountryCode = opponent.countryCode,
            blackAvatarUrl = opponent.avatarUrl,
            blackElo = opponent.elo,
            blackConnected = true,
            blackLastSeenMs = now,
            whiteTimeMillis = initialMillis,
            blackTimeMillis = initialMillis,
            isCloudBacked = false,
            isPrivateRoom = false,
            isAiFallback = true,
            aiDifficultyId = opponent.difficulty.id
        )
        localRooms.update { it + (code to session) }

        return GlobalMatchFound(
            roomCode = code,
            assignedColor = PieceColor.WHITE,
            opponentName = opponent.displayName,
            opponentCountryCode = opponent.countryCode,
            opponentElo = opponent.elo,
            isAiFallback = true,
            isPrivateRoom = false
        )
    }

    fun observeRoom(roomCode: String, isPrivateRoom: Boolean = false): Flow<OnlineMatchSession?> {
        val code = roomCode.trim().uppercase()
        // AI Bot fallback matches and offline preview rooms always live in localRooms, even when Firestore is configured!
        val db = firestoreOrNull()
        if (db == null || localRooms.value.containsKey(code)) {
            return localRooms.map { it[code] }
        }

        val collection = collectionFor(isPrivateRoom)
        return callbackFlow {
            val registration = db.collection(collection)
                .document(code)
                .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Online room listener error ($collection/$code): ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot != null && snapshot.exists()) {
                        trySend(snapshot.toOnlineMatchSession(isPrivateRoom = isPrivateRoom))
                    }
                }
            awaitClose { registration.remove() }
        }
    }

    suspend fun submitMove(
        roomCode: String,
        updatedMoveUciList: List<String>,
        whiteTimeMillis: Long,
        blackTimeMillis: Long,
        winnerColor: String? = null,
        endReason: String? = null,
        isPrivateRoom: Boolean = false
    ) {
        val code = roomCode.trim().uppercase()
        val db = firestoreOrNull()
        if (db == null || localRooms.value.containsKey(code)) {
            localRooms.update { rooms ->
                val current = rooms[code] ?: return@update rooms
                rooms + (code to current.copy(
                    moveUciList = updatedMoveUciList,
                    whiteTimeMillis = whiteTimeMillis,
                    blackTimeMillis = blackTimeMillis,
                    phase = if (endReason != null) OnlineRoomPhase.FINISHED else current.phase,
                    winnerColor = winnerColor ?: current.winnerColor,
                    endReason = endReason ?: current.endReason
                ))
            }
            return
        }

        val patch = mutableMapOf<String, Any>(
            "moveUciList" to updatedMoveUciList,
            "whiteTimeMillis" to whiteTimeMillis,
            "blackTimeMillis" to blackTimeMillis,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (endReason != null) {
            patch["phase"] = OnlineRoomPhase.FINISHED.name
            patch["endReason"] = endReason
            if (winnerColor != null) patch["winnerColor"] = winnerColor
        }

        val collection = collectionFor(isPrivateRoom)
        runCatching {
            db.collection(collection)
                .document(code)
                .set(patch, SetOptions.merge())
                .awaitResult()
        }.onFailure { error ->
            Log.w(TAG, "Failed to submit move to Firestore ($collection/$code): ${error.message}")
        }
    }

    suspend fun updatePresence(
        roomCode: String,
        color: PieceColor,
        connected: Boolean,
        isPrivateRoom: Boolean = false
    ) {
        val code = roomCode.trim().uppercase()
        val now = System.currentTimeMillis()
        val db = firestoreOrNull()
        if (db == null || localRooms.value.containsKey(code)) {
            localRooms.update { rooms ->
                val current = rooms[code] ?: return@update rooms
                val updated = if (color == PieceColor.WHITE) {
                    current.copy(whiteConnected = connected, whiteLastSeenMs = now)
                } else {
                    current.copy(blackConnected = connected, blackLastSeenMs = now)
                }
                rooms + (code to updated)
            }
            return
        }

        val fields = if (color == PieceColor.WHITE) {
            mapOf("whiteConnected" to connected, "whiteLastSeenMs" to now)
        } else {
            mapOf("blackConnected" to connected, "blackLastSeenMs" to now)
        }
        val collection = collectionFor(isPrivateRoom)
        runCatching {
            db.collection(collection)
                .document(code)
                .set(fields, SetOptions.merge())
                .awaitResult()
        }
    }

    suspend fun finishMatch(
        roomCode: String,
        winnerColor: String?,
        endReason: String,
        isPrivateRoom: Boolean = false
    ) {
        val code = roomCode.trim().uppercase()
        val db = firestoreOrNull()
        if (db == null || localRooms.value.containsKey(code)) {
            localRooms.update { rooms ->
                val current = rooms[code] ?: return@update rooms
                rooms + (code to current.copy(
                    phase = OnlineRoomPhase.FINISHED,
                    winnerColor = winnerColor,
                    endReason = endReason
                ))
            }
            return
        }

        val patch = mutableMapOf<String, Any>(
            "phase" to OnlineRoomPhase.FINISHED.name,
            "endReason" to endReason,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (winnerColor != null) patch["winnerColor"] = winnerColor

        val collection = collectionFor(isPrivateRoom)
        runCatching {
            db.collection(collection)
                .document(code)
                .set(patch, SetOptions.merge())
                .awaitResult()
        }
    }

    private fun firestoreOrNull(): FirebaseFirestore? {
        if (!isCloudOnlineEnabled) return null
        return runCatching { FirebaseFirestore.getInstance() }.getOrNull()
    }

    @Suppress("UNCHECKED_CAST")
    private fun DocumentSnapshot.toOnlineMatchSession(isPrivateRoom: Boolean): OnlineMatchSession {
        val rawMoves = (get("moveUciList") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
        val phaseName = getString("phase") ?: OnlineRoomPhase.WAITING.name
        val phase = runCatching { OnlineRoomPhase.valueOf(phaseName) }.getOrDefault(OnlineRoomPhase.WAITING)
        return OnlineMatchSession(
            roomCode = getString("roomCode") ?: id,
            timeControlId = getString("timeControlId") ?: TimeControl.RAPID_10_0.id,
            phase = phase,
            whiteUid = getString("whiteUid").orEmpty().ifBlank { getString("whitePlayerId").orEmpty() },
            whiteName = getString("whiteName") ?: "White Player",
            whiteCountryCode = getString("whiteCountryCode") ?: "INTL",
            whiteAvatarUrl = getString("whiteAvatarUrl").orEmpty(),
            whiteElo = (getLong("whiteElo") ?: 1200L).toInt(),
            whiteConnected = getBoolean("whiteConnected") ?: true,
            whiteLastSeenMs = getLong("whiteLastSeenMs") ?: 0L,
            blackUid = getString("blackUid").orEmpty().ifBlank { getString("blackPlayerId").orEmpty() },
            blackName = getString("blackName") ?: "Waiting for Opponent...",
            blackCountryCode = getString("blackCountryCode") ?: "INTL",
            blackAvatarUrl = getString("blackAvatarUrl").orEmpty(),
            blackElo = (getLong("blackElo") ?: 1200L).toInt(),
            blackConnected = getBoolean("blackConnected") ?: false,
            blackLastSeenMs = getLong("blackLastSeenMs") ?: 0L,
            moveUciList = rawMoves,
            whiteTimeMillis = getLong("whiteTimeMillis") ?: (10 * 60_000L),
            blackTimeMillis = getLong("blackTimeMillis") ?: (10 * 60_000L),
            winnerColor = getString("winnerColor"),
            endReason = getString("endReason"),
            isFromCache = metadata.isFromCache,
            isCloudBacked = true,
            isPrivateRoom = getBoolean("isPrivateRoom") ?: isPrivateRoom
        )
    }
}

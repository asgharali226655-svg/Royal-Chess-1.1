package com.example.core.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.util.Log
import androidx.compose.runtime.Immutable
import com.example.data.firebase.FirebaseAvailability
import com.example.data.firebase.OnlineMatchRepository
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.Logging
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

enum class VoiceConnectionStatus {
    IDLE,
    WAITING_FOR_PEER,
    CONNECTING,
    CONNECTED,
    DISCONNECTED,
    FAILED,
    BOT_MATCH,
    PERMISSION_DENIED,
    UNAVAILABLE
}

@Immutable
data class VoiceIceConfig(
    val stunUrls: List<String> = VoiceChatManager.DEFAULT_STUN_URLS,
    val turnUrl: String = VoiceChatManager.DEFAULT_TURN_URL,
    val turnUsername: String = VoiceChatManager.DEFAULT_TURN_USERNAME,
    val turnCredential: String = VoiceChatManager.DEFAULT_TURN_CREDENTIAL
)

@Immutable
data class VoiceChatUiState(
    val isConnected: Boolean = false,
    val isConnecting: Boolean = false,
    val isMicMuted: Boolean = true,
    val isSpeakerOn: Boolean = true,
    val isOpponentMuted: Boolean = false,
    val isBotMatch: Boolean = false,
    val isPermissionDenied: Boolean = false,
    val remotePeerInVoice: Boolean = false,
    val connectionStatus: VoiceConnectionStatus = VoiceConnectionStatus.IDLE,
    val statusText: String = "Muted — tap mic to talk"
)

/**
 * Real-time two-way WebRTC voice chat manager using native `org.webrtc.*` PeerConnection
 * with Firebase Firestore match documents for WebRTC signaling (SDP offer, SDP answer,
 * and trickle ICE candidates).
 *
 * Signaling path:
 *   `{online_matches|private_rooms}/{roomCode}/webrtc/signaling`
 *     - fields: `offer` { type, sdp, sessionToken }, `answer` { type, sdp, forOfferToken }
 *     - subcollections: `caller_candidates`, `callee_candidates`
 */
class VoiceChatManager(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val _state = MutableStateFlow(VoiceChatUiState())
    val state: StateFlow<VoiceChatUiState> = _state.asStateFlow()

    private val executor = Executors.newSingleThreadExecutor()
    private val stateLock = Any()

    private var peerConnection: PeerConnection? = null
    private var audioTransceiver: RtpTransceiver? = null
    private var localAudioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var remoteAudioTrack: AudioTrack? = null
    private var audioDeviceModule: JavaAudioDeviceModule? = null

    private var signalingDocRef: DocumentReference? = null
    private var signalingListener: ListenerRegistration? = null
    private var remoteCandidatesListener: ListenerRegistration? = null

    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    private val addedCandidateKeys = mutableSetOf<String>()
    private var hasSetRemoteDescription = false
    private var lastAppliedAnswerKey: String? = null
    private var lastHandledOfferKey: String? = null
    private var iceRestartAttemptedForSession = false

    private var activeRoomCode: String? = null
    private var activeIsPrivateRoom: Boolean = false
    private var activeIsCaller: Boolean = true
    private var activeUserId: String = ""
    private var activeSessionToken: Long = 0L
    private var activeHasAudioPermission: Boolean = false
    private var isRoomWaitingForOpponent: Boolean = false

    private var audioFocusRequest: AudioFocusRequest? = null
    private var hasAudioFocus = false

    companion object {
        private const val TAG = "RoyalChessWebRTC"
        private val factoryInitialized = AtomicBoolean(false)
        @Volatile
        private var sharedFactory: PeerConnectionFactory? = null
        @Volatile
        private var sharedAudioDeviceModule: JavaAudioDeviceModule? = null
        private val factoryLock = Any()

        // Public STUN servers + TURN placeholders/hooks for carrier-NAT mobile networks.
        // Configure TURN credentials at startup or runtime via configureTurnServer(...).
        val DEFAULT_STUN_URLS: List<String> = listOf(
            "stun:stun.l.google.com:19302",
            "stun:stun1.l.google.com:19302",
            "stun:stun2.l.google.com:19302",
            "stun:stun3.l.google.com:19302",
            "stun:stun4.l.google.com:19302"
        )
        const val TURN_URL_PLACEHOLDER = "turn:your-turn-server.example.com:3478?transport=udp"
        const val DEFAULT_TURN_URL = ""
        const val DEFAULT_TURN_USERNAME = ""
        const val DEFAULT_TURN_CREDENTIAL = ""

        @Volatile
        private var iceConfig = VoiceIceConfig()

        fun configureTurnServer(
            turnUrl: String,
            username: String,
            credential: String,
            extraStunUrls: List<String> = DEFAULT_STUN_URLS
        ) {
            iceConfig = VoiceIceConfig(
                stunUrls = extraStunUrls.ifEmpty { DEFAULT_STUN_URLS },
                turnUrl = turnUrl.trim(),
                turnUsername = username.trim(),
                turnCredential = credential
            )
        }

        fun currentIceConfig(): VoiceIceConfig = iceConfig

        fun buildIceServers(config: VoiceIceConfig = iceConfig): List<PeerConnection.IceServer> {
            val servers = mutableListOf<PeerConnection.IceServer>()
            config.stunUrls
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .forEach { stunUrl ->
                    servers.add(PeerConnection.IceServer.builder(stunUrl).createIceServer())
                }

            val rawTurnUrls = config.turnUrl
                .split(',')
                .map { it.trim() }
                .filter {
                    it.isNotBlank() &&
                        it != TURN_URL_PLACEHOLDER &&
                        !it.contains("your-turn-server", ignoreCase = true)
                }

            rawTurnUrls.forEach { turnEntry ->
                val builder = PeerConnection.IceServer.builder(turnEntry)
                if (config.turnUsername.isNotBlank()) {
                    builder.setUsername(config.turnUsername)
                }
                if (config.turnCredential.isNotBlank()) {
                    builder.setPassword(config.turnCredential)
                }
                servers.add(builder.createIceServer())
            }
            return servers
        }

        private fun ensureFactory(appContext: Context): Pair<PeerConnectionFactory, JavaAudioDeviceModule>? {
            synchronized(factoryLock) {
                sharedFactory?.let { f ->
                    sharedAudioDeviceModule?.let { adm -> return f to adm }
                }
                return try {
                    if (factoryInitialized.compareAndSet(false, true)) {
                        val initOptions = PeerConnectionFactory.InitializationOptions.builder(appContext)
                            .setEnableInternalTracer(false)
                            .createInitializationOptions()
                        PeerConnectionFactory.initialize(initOptions)
                    }
                    runCatching {
                        Logging.enableLogToDebugOutput(Logging.Severity.LS_NONE)
                    }
                    val useHwAec = runCatching { AcousticEchoCanceler.isAvailable() }.getOrDefault(false)
                    val useHwNs = runCatching { NoiseSuppressor.isAvailable() }.getOrDefault(false)
                    val adm = JavaAudioDeviceModule.builder(appContext)
                        .setUseHardwareAcousticEchoCanceler(useHwAec)
                        .setUseHardwareNoiseSuppressor(useHwNs)
                        .createAudioDeviceModule()
                    val factory = PeerConnectionFactory.builder()
                        .setAudioDeviceModule(adm)
                        .createPeerConnectionFactory()
                    sharedAudioDeviceModule = adm
                    sharedFactory = factory
                    factory to adm
                } catch (t: Throwable) {
                    Log.e(TAG, "Failed to initialize WebRTC PeerConnectionFactory: ${t.message}")
                    null
                }
            }
        }

        private fun applySpeakerRouting(am: AudioManager?, speakerOn: Boolean) {
            if (am == null) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (speakerOn) {
                    val speakerDevice = am.availableCommunicationDevices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                    }
                    if (speakerDevice != null) {
                        am.setCommunicationDevice(speakerDevice)
                    }
                } else {
                    am.clearCommunicationDevice()
                }
            } else {
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = speakerOn
            }
        }

        fun destroyEngineOnAppExit(context: Context) {
            synchronized(factoryLock) {
                runCatching {
                    val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                    applySpeakerRouting(am, false)
                    am?.mode = AudioManager.MODE_NORMAL
                }
                runCatching { sharedFactory?.dispose() }
                runCatching { sharedAudioDeviceModule?.release() }
                sharedFactory = null
                sharedAudioDeviceModule = null
            }
        }
    }

    fun enterBotMatchMode() {
        leaveRoom(resetState = false)
        _state.value = VoiceChatUiState(
            isBotMatch = true,
            isMicMuted = true,
            isConnected = false,
            isConnecting = false,
            connectionStatus = VoiceConnectionStatus.BOT_MATCH,
            statusText = "Bot Match — Voice unavailable"
        )
    }

    fun markPermissionDenied() {
        _state.update { current ->
            current.copy(
                isMicMuted = true,
                isPermissionDenied = true,
                connectionStatus = if (current.isConnected) current.connectionStatus else VoiceConnectionStatus.PERMISSION_DENIED,
                statusText = buildStatusLabel(
                    connectionStatus = if (current.isConnected) VoiceConnectionStatus.CONNECTED else VoiceConnectionStatus.PERMISSION_DENIED,
                    isMicMuted = true,
                    isOpponentMuted = current.isOpponentMuted,
                    isPermissionDenied = true
                )
            )
        }
    }

    fun setRoomWaitingForOpponent(waiting: Boolean) {
        executor.execute {
            if (isRoomWaitingForOpponent == waiting) return@execute
            isRoomWaitingForOpponent = waiting
            val current = _state.value
            if (current.isBotMatch || current.isConnected) return@execute
            if (current.connectionStatus == VoiceConnectionStatus.FAILED ||
                current.connectionStatus == VoiceConnectionStatus.UNAVAILABLE
            ) {
                return@execute
            }
            val nextStatus = if (waiting) {
                VoiceConnectionStatus.WAITING_FOR_PEER
            } else {
                VoiceConnectionStatus.CONNECTING
            }
            _state.update { state ->
                state.copy(
                    isConnecting = !waiting,
                    connectionStatus = nextStatus,
                    statusText = buildStatusLabel(
                        connectionStatus = nextStatus,
                        isMicMuted = state.isMicMuted,
                        isOpponentMuted = state.isOpponentMuted,
                        isPermissionDenied = state.isPermissionDenied
                    )
                )
            }
        }
    }

    fun joinRoom(
        roomCode: String,
        userId: String,
        isCaller: Boolean,
        isPrivateRoom: Boolean,
        hasAudioPermission: Boolean,
        waitingForOpponent: Boolean = false
    ) {
        val cleanRoom = roomCode.trim().uppercase()
        if (cleanRoom.isBlank()) return

        executor.execute {
            activeHasAudioPermission = hasAudioPermission
            isRoomWaitingForOpponent = waitingForOpponent

            val currentStatus = _state.value.connectionStatus
            val isSameLiveRoom = activeRoomCode == cleanRoom &&
                activeIsPrivateRoom == isPrivateRoom &&
                peerConnection != null &&
                currentStatus != VoiceConnectionStatus.FAILED &&
                currentStatus != VoiceConnectionStatus.UNAVAILABLE

            if (isSameLiveRoom) {
                if (hasAudioPermission && localAudioTrack == null) {
                    attachLocalAudioTrackLocked(cleanRoom, userId.ifBlank { activeUserId })
                }
                return@execute
            }

            val preserveMicUnmuted = !_state.value.isMicMuted && hasAudioPermission
            val preserveSpeakerMuted = _state.value.isOpponentMuted
            teardownPeerLocked()

            activeRoomCode = cleanRoom
            activeIsPrivateRoom = isPrivateRoom
            activeIsCaller = isCaller
            activeUserId = userId.ifBlank { "player_${System.currentTimeMillis()}" }
            activeSessionToken = System.currentTimeMillis()
            activeHasAudioPermission = hasAudioPermission
            isRoomWaitingForOpponent = waitingForOpponent
            val token = activeSessionToken

            if (!FirebaseAvailability.isConfigured(appContext)) {
                _state.value = VoiceChatUiState(
                    isConnected = false,
                    isConnecting = false,
                    isMicMuted = true,
                    isOpponentMuted = preserveSpeakerMuted,
                    isBotMatch = false,
                    connectionStatus = VoiceConnectionStatus.UNAVAILABLE,
                    statusText = "Voice unavailable offline"
                )
                return@execute
            }

            val factoryPair = ensureFactory(appContext)
            if (factoryPair == null) {
                _state.value = VoiceChatUiState(
                    isConnected = false,
                    isConnecting = false,
                    isMicMuted = true,
                    isOpponentMuted = preserveSpeakerMuted,
                    connectionStatus = VoiceConnectionStatus.UNAVAILABLE,
                    statusText = "Voice engine unavailable"
                )
                return@execute
            }

            val (factory, adm) = factoryPair
            audioDeviceModule = adm
            adm.setMicrophoneMute(!preserveMicUnmuted)
            adm.setSpeakerMute(preserveSpeakerMuted)
            configureAudioFocusForVoice(speakerOn = _state.value.isSpeakerOn)

            val initialConnStatus = if (waitingForOpponent) {
                VoiceConnectionStatus.WAITING_FOR_PEER
            } else {
                VoiceConnectionStatus.CONNECTING
            }
            _state.update {
                it.copy(
                    isBotMatch = false,
                    isMicMuted = !preserveMicUnmuted,
                    isOpponentMuted = preserveSpeakerMuted,
                    isConnecting = !waitingForOpponent,
                    isConnected = false,
                    isPermissionDenied = false,
                    connectionStatus = initialConnStatus,
                    statusText = buildStatusLabel(
                        connectionStatus = initialConnStatus,
                        isMicMuted = !preserveMicUnmuted,
                        isOpponentMuted = preserveSpeakerMuted,
                        isPermissionDenied = false
                    )
                )
            }

            val db = runCatching { FirebaseFirestore.getInstance() }.getOrNull()
            if (db == null) {
                _state.update {
                    it.copy(
                        isConnecting = false,
                        connectionStatus = VoiceConnectionStatus.UNAVAILABLE,
                        statusText = "Voice signaling unavailable"
                    )
                }
                return@execute
            }

            val collectionName = OnlineMatchRepository.collectionFor(isPrivateRoom)
            val docRef = db.collection(collectionName)
                .document(cleanRoom)
                .collection("webrtc")
                .document("signaling")
            signalingDocRef = docRef

            val rtcConfig = PeerConnection.RTCConfiguration(buildIceServers()).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
                iceTransportsType = PeerConnection.IceTransportsType.ALL
                tcpCandidatePolicy = PeerConnection.TcpCandidatePolicy.ENABLED
                bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
                rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            }

            val pc = factory.createPeerConnection(rtcConfig, createPeerObserver(token, docRef, isCaller))
            if (pc == null) {
                _state.update {
                    it.copy(
                        isConnecting = false,
                        connectionStatus = VoiceConnectionStatus.FAILED,
                        statusText = "Could not start voice connection"
                    )
                }
                return@execute
            }
            peerConnection = pc

            // Always create a SEND_RECV audio transceiver so SDP negotiates two-way audio
            // immediately without waiting for a manual connect step or failing if mic
            // permission is granted mid-match.
            audioTransceiver = runCatching {
                pc.addTransceiver(
                    MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO,
                    RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.SEND_RECV)
                )
            }.getOrNull()

            if (hasAudioPermission) {
                attachLocalAudioTrackLocked(cleanRoom, activeUserId)
            }

            if (isCaller) {
                startCallerSignalingLocked(pc, docRef, token)
            } else {
                startCalleeSignalingLocked(pc, docRef, token)
            }
        }
    }

    fun setMicMuted(muted: Boolean, hasAudioPermission: Boolean) {
        if (_state.value.isBotMatch) return
        if (!muted && !hasAudioPermission) {
            markPermissionDenied()
            return
        }

        executor.execute {
            activeHasAudioPermission = hasAudioPermission
            val room = activeRoomCode
            val currentConnStatus = _state.value.connectionStatus

            if (!muted && hasAudioPermission && room != null &&
                (peerConnection == null || currentConnStatus == VoiceConnectionStatus.FAILED || currentConnStatus == VoiceConnectionStatus.DISCONNECTED)
            ) {
                val caller = activeIsCaller
                val isPrivate = activeIsPrivateRoom
                val uid = activeUserId
                val waiting = isRoomWaitingForOpponent
                _state.update {
                    it.copy(
                        isMicMuted = false,
                        isPermissionDenied = false,
                        isConnecting = true,
                        connectionStatus = VoiceConnectionStatus.CONNECTING,
                        statusText = buildStatusLabel(
                            connectionStatus = VoiceConnectionStatus.CONNECTING,
                            isMicMuted = false,
                            isOpponentMuted = it.isOpponentMuted,
                            isPermissionDenied = false
                        )
                    )
                }
                teardownPeerLocked()
                joinRoom(
                    roomCode = room,
                    userId = uid,
                    isCaller = caller,
                    isPrivateRoom = isPrivate,
                    hasAudioPermission = true,
                    waitingForOpponent = waiting
                )
                return@execute
            }

            if (!muted && hasAudioPermission && localAudioTrack == null && room != null && peerConnection != null) {
                val attached = attachLocalAudioTrackLocked(room, activeUserId)
                if (!attached) {
                    val caller = activeIsCaller
                    val isPrivate = activeIsPrivateRoom
                    val uid = activeUserId
                    val waiting = isRoomWaitingForOpponent
                    _state.update { it.copy(isMicMuted = false, isPermissionDenied = false) }
                    teardownPeerLocked()
                    joinRoom(
                        roomCode = room,
                        userId = uid,
                        isCaller = caller,
                        isPrivateRoom = isPrivate,
                        hasAudioPermission = true,
                        waitingForOpponent = waiting
                    )
                    return@execute
                }
            }

            localAudioTrack?.setEnabled(!muted)
            audioDeviceModule?.setMicrophoneMute(muted)
            if (!muted) {
                configureAudioFocusForVoice(speakerOn = _state.value.isSpeakerOn)
            }

            _state.update { current ->
                current.copy(
                    isMicMuted = muted,
                    isPermissionDenied = false,
                    statusText = buildStatusLabel(
                        connectionStatus = current.connectionStatus,
                        isMicMuted = muted,
                        isOpponentMuted = current.isOpponentMuted,
                        isPermissionDenied = false
                    )
                )
            }
        }
    }

    /**
     * Toggles incoming opponent speaker mute independently of outgoing microphone state.
     */
    fun toggleIncomingSpeakerMute() {
        val nextMuted = !_state.value.isOpponentMuted
        setOpponentAudioMuted(nextMuted)
    }

    fun toggleSpeaker() {
        toggleIncomingSpeakerMute()
    }

    fun setOpponentAudioMuted(muted: Boolean) {
        executor.execute {
            remoteAudioTrack?.setEnabled(!muted)
            audioDeviceModule?.setSpeakerMute(muted)
            if (!muted) {
                configureAudioFocusForVoice(speakerOn = _state.value.isSpeakerOn)
            }
            _state.update { current ->
                current.copy(
                    isOpponentMuted = muted,
                    statusText = buildStatusLabel(
                        connectionStatus = current.connectionStatus,
                        isMicMuted = current.isMicMuted,
                        isOpponentMuted = muted,
                        isPermissionDenied = current.isPermissionDenied
                    )
                )
            }
        }
    }

    fun leaveRoom(resetState: Boolean = true) {
        executor.execute {
            teardownPeerLocked()
            if (resetState) {
                _state.value = VoiceChatUiState()
            }
        }
    }

    private fun attachLocalAudioTrackLocked(roomCode: String, userId: String): Boolean {
        val pc = peerConnection ?: return false
        val factory = sharedFactory ?: return false
        return runCatching {
            val constraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
            }
            val source = factory.createAudioSource(constraints)
            val trackId = "royal_audio_${roomCode}_${userId}"
            val track = factory.createAudioTrack(trackId, source)
            val muted = _state.value.isMicMuted
            track.setEnabled(!muted)
            audioDeviceModule?.setMicrophoneMute(muted)

            val transceiver = audioTransceiver ?: pc.transceivers.firstOrNull {
                it.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO
            }
            val attachedToSender = if (transceiver != null) {
                transceiver.direction = RtpTransceiver.RtpTransceiverDirection.SEND_RECV
                transceiver.sender.setTrack(track, false)
            } else {
                pc.addTrack(track, listOf("royal_stream_${roomCode}_${userId}"))
                true
            }

            if (attachedToSender) {
                localAudioSource = source
                localAudioTrack = track
                true
            } else {
                runCatching { track.dispose() }
                runCatching { source.dispose() }
                false
            }
        }.onFailure { error ->
            Log.w(TAG, "Failed to attach local audio track: ${error.message}")
        }.getOrDefault(false)
    }

    private fun startCallerSignalingLocked(
        pc: PeerConnection,
        docRef: DocumentReference,
        token: Long,
        iceRestart: Boolean = false
    ) {
        val offerConstraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
            if (iceRestart) {
                mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
            }
        }

        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(sdp: SessionDescription?) {
                if (sdp == null || token != activeSessionToken) return
                executor.execute {
                    if (token != activeSessionToken) return@execute
                    pc.setLocalDescription(object : SimpleSdpObserver() {
                        override fun onSetSuccess() {
                            val offerPayload = mapOf(
                                "offer" to mapOf(
                                    "type" to sdp.type.canonicalForm(),
                                    "sdp" to sdp.description,
                                    "sessionToken" to token
                                ),
                                "callerUid" to activeUserId,
                                "sessionToken" to token,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                            docRef.set(offerPayload, SetOptions.merge())
                                .addOnFailureListener { e ->
                                    Log.w(TAG, "Failed to publish WebRTC offer: ${e.message}")
                                }
                        }
                    }, sdp)
                }
            }

            override fun onCreateFailure(error: String?) {
                Log.w(TAG, "WebRTC createOffer failed: $error")
            }
        }, offerConstraints)

        if (signalingListener == null) {
            // Listen for opponent's SDP answer (supports reconnects / fresh answers)
            signalingListener = docRef.addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null || !snapshot.exists()) return@addSnapshotListener
                executor.execute {
                    if (token != activeSessionToken) return@execute
                    @Suppress("UNCHECKED_CAST")
                    val answerMap = snapshot.get("answer") as? Map<String, Any?> ?: return@execute
                    val sdpText = answerMap["sdp"] as? String ?: return@execute
                    val forOfferToken = (answerMap["forOfferToken"] as? Number)?.toLong()
                    if (forOfferToken != null && forOfferToken != token) {
                        // Ignore stale answer from a previous caller session
                        return@execute
                    }
                    val answerKey = "${forOfferToken ?: 0L}:${sdpText.hashCode()}"
                    if (lastAppliedAnswerKey == answerKey) return@execute

                    val typeStr = answerMap["type"] as? String ?: "answer"
                    val type = SessionDescription.Type.fromCanonicalForm(typeStr)
                    val remoteDesc = SessionDescription(type, sdpText)
                    lastAppliedAnswerKey = answerKey
                    hasSetRemoteDescription = true
                    peerConnection?.setRemoteDescription(object : SimpleSdpObserver() {
                        override fun onSetSuccess() {
                            executor.execute { flushPendingRemoteCandidatesLocked() }
                        }
                    }, remoteDesc)
                }
            }
        }

        if (remoteCandidatesListener == null) {
            listenForRemoteCandidatesLocked(docRef.collection("callee_candidates"), token)
        }
    }

    private fun startCalleeSignalingLocked(
        pc: PeerConnection,
        docRef: DocumentReference,
        token: Long
    ) {
        signalingListener = docRef.addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null || !snapshot.exists()) return@addSnapshotListener
            executor.execute {
                if (token != activeSessionToken) return@execute
                @Suppress("UNCHECKED_CAST")
                val offerMap = snapshot.get("offer") as? Map<String, Any?> ?: return@execute
                val sdpText = offerMap["sdp"] as? String ?: return@execute
                val offerToken = (offerMap["sessionToken"] as? Number)?.toLong()
                    ?: snapshot.getLong("sessionToken")
                    ?: 0L
                val offerKey = "$offerToken:${sdpText.hashCode()}"
                if (lastHandledOfferKey == offerKey) return@execute

                lastHandledOfferKey = offerKey
                hasSetRemoteDescription = true
                val typeStr = offerMap["type"] as? String ?: "offer"
                val type = SessionDescription.Type.fromCanonicalForm(typeStr)
                val remoteOffer = SessionDescription(type, sdpText)

                pc.setRemoteDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        executor.execute {
                            if (token != activeSessionToken) return@execute
                            flushPendingRemoteCandidatesLocked()
                            val answerConstraints = MediaConstraints().apply {
                                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
                            }
                            pc.createAnswer(object : SimpleSdpObserver() {
                                override fun onCreateSuccess(sdp: SessionDescription?) {
                                    if (sdp == null || token != activeSessionToken) return
                                    executor.execute {
                                        if (token != activeSessionToken) return@execute
                                        pc.setLocalDescription(object : SimpleSdpObserver() {
                                            override fun onSetSuccess() {
                                                val answerPayload = mapOf(
                                                    "answer" to mapOf(
                                                        "type" to sdp.type.canonicalForm(),
                                                        "sdp" to sdp.description,
                                                        "forOfferToken" to offerToken
                                                    ),
                                                    "calleeUid" to activeUserId,
                                                    "updatedAt" to FieldValue.serverTimestamp()
                                                )
                                                docRef.set(answerPayload, SetOptions.merge())
                                                    .addOnFailureListener { e ->
                                                        Log.w(TAG, "Failed to publish WebRTC answer: ${e.message}")
                                                    }
                                            }
                                        }, sdp)
                                    }
                                }
                            }, answerConstraints)
                        }
                    }
                }, remoteOffer)
            }
        }

        listenForRemoteCandidatesLocked(docRef.collection("caller_candidates"), token)
    }

    private fun listenForRemoteCandidatesLocked(
        collectionRef: com.google.firebase.firestore.CollectionReference,
        token: Long
    ) {
        remoteCandidatesListener = collectionRef.addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            executor.execute {
                if (token != activeSessionToken) return@execute
                for (doc in snapshot.documents) {
                    if (!addedCandidateKeys.add(doc.id)) continue
                    val candidateToken = doc.getLong("sessionToken")
                    // If this is a newer match/session document from same side, skip ultra-old candidates only when mismatched?
                    // Keeping all candidates for active room unless explicitly obsolete helps avoid missed fast candidates.
                    if (candidateToken != null && candidateToken < 0L) continue
                    val sdpMid = doc.getString("sdpMid") ?: continue
                    val sdpMLineIndex = (doc.getLong("sdpMLineIndex") ?: 0L).toInt()
                    val candidateSdp = doc.getString("candidate") ?: continue
                    val candidate = IceCandidate(sdpMid, sdpMLineIndex, candidateSdp)
                    if (hasSetRemoteDescription) {
                        runCatching { peerConnection?.addIceCandidate(candidate) }
                    } else {
                        pendingRemoteCandidates.add(candidate)
                    }
                }
            }
        }
    }

    private fun flushPendingRemoteCandidatesLocked() {
        val pc = peerConnection ?: return
        val iterator = pendingRemoteCandidates.iterator()
        while (iterator.hasNext()) {
            val candidate = iterator.next()
            runCatching { pc.addIceCandidate(candidate) }
            iterator.remove()
        }
    }

    private fun createPeerObserver(
        token: Long,
        docRef: DocumentReference,
        isCaller: Boolean
    ): PeerConnection.Observer {
        val localCandidatesCollection = if (isCaller) "caller_candidates" else "callee_candidates"
        return object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate == null || token != activeSessionToken) return
                val payload = mapOf(
                    "sdpMid" to candidate.sdpMid,
                    "sdpMLineIndex" to candidate.sdpMLineIndex,
                    "candidate" to candidate.sdp,
                    "sessionToken" to token,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                docRef.collection(localCandidatesCollection).add(payload)
            }

            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                if (token != activeSessionToken || newState == null) return
                executor.execute {
                    if (token != activeSessionToken) return@execute
                    when (newState) {
                        PeerConnection.IceConnectionState.CONNECTED,
                        PeerConnection.IceConnectionState.COMPLETED -> {
                            iceRestartAttemptedForSession = false
                            _state.update { current ->
                                current.copy(
                                    isConnected = true,
                                    isConnecting = false,
                                    remotePeerInVoice = true,
                                    connectionStatus = VoiceConnectionStatus.CONNECTED,
                                    statusText = buildStatusLabel(
                                        connectionStatus = VoiceConnectionStatus.CONNECTED,
                                        isMicMuted = current.isMicMuted,
                                        isOpponentMuted = current.isOpponentMuted,
                                        isPermissionDenied = current.isPermissionDenied
                                    )
                                )
                            }
                        }
                        PeerConnection.IceConnectionState.CHECKING -> {
                            val nextStatus = if (isRoomWaitingForOpponent) {
                                VoiceConnectionStatus.WAITING_FOR_PEER
                            } else {
                                VoiceConnectionStatus.CONNECTING
                            }
                            _state.update { current ->
                                current.copy(
                                    isConnecting = !isRoomWaitingForOpponent,
                                    connectionStatus = nextStatus,
                                    statusText = buildStatusLabel(
                                        connectionStatus = nextStatus,
                                        isMicMuted = current.isMicMuted,
                                        isOpponentMuted = current.isOpponentMuted,
                                        isPermissionDenied = current.isPermissionDenied
                                    )
                                )
                            }
                        }
                        PeerConnection.IceConnectionState.DISCONNECTED -> {
                            // Automatically attempt ICE restart when caller drops between Wi-Fi / Mobile Data
                            if (isCaller && !iceRestartAttemptedForSession) {
                                iceRestartAttemptedForSession = true
                                peerConnection?.let { pc ->
                                    runCatching { pc.restartIce() }
                                    startCallerSignalingLocked(pc, docRef, token, iceRestart = true)
                                }
                            }
                            val nextStatus = if (isRoomWaitingForOpponent) {
                                VoiceConnectionStatus.WAITING_FOR_PEER
                            } else {
                                VoiceConnectionStatus.DISCONNECTED
                            }
                            _state.update { current ->
                                current.copy(
                                    isConnected = false,
                                    isConnecting = !isRoomWaitingForOpponent,
                                    remotePeerInVoice = false,
                                    connectionStatus = nextStatus,
                                    statusText = buildStatusLabel(
                                        connectionStatus = nextStatus,
                                        isMicMuted = current.isMicMuted,
                                        isOpponentMuted = current.isOpponentMuted,
                                        isPermissionDenied = current.isPermissionDenied
                                    )
                                )
                            }
                        }
                        PeerConnection.IceConnectionState.FAILED -> {
                            if (isCaller && !iceRestartAttemptedForSession) {
                                iceRestartAttemptedForSession = true
                                peerConnection?.let { pc ->
                                    runCatching { pc.restartIce() }
                                    startCallerSignalingLocked(pc, docRef, token, iceRestart = true)
                                }
                                _state.update { current ->
                                    current.copy(
                                        isConnected = false,
                                        isConnecting = true,
                                        remotePeerInVoice = false,
                                        connectionStatus = VoiceConnectionStatus.DISCONNECTED,
                                        statusText = buildStatusLabel(
                                            connectionStatus = VoiceConnectionStatus.DISCONNECTED,
                                            isMicMuted = current.isMicMuted,
                                            isOpponentMuted = current.isOpponentMuted,
                                            isPermissionDenied = current.isPermissionDenied
                                        )
                                    )
                                }
                            } else {
                                _state.update { current ->
                                    current.copy(
                                        isConnected = false,
                                        isConnecting = false,
                                        remotePeerInVoice = false,
                                        connectionStatus = VoiceConnectionStatus.FAILED,
                                        statusText = buildStatusLabel(
                                            connectionStatus = VoiceConnectionStatus.FAILED,
                                            isMicMuted = current.isMicMuted,
                                            isOpponentMuted = current.isOpponentMuted,
                                            isPermissionDenied = current.isPermissionDenied
                                        )
                                    )
                                }
                            }
                        }
                        PeerConnection.IceConnectionState.CLOSED -> {
                            _state.update { current ->
                                current.copy(
                                    isConnected = false,
                                    isConnecting = false,
                                    remotePeerInVoice = false,
                                    connectionStatus = VoiceConnectionStatus.IDLE,
                                    statusText = "Voice disconnected"
                                )
                            }
                        }
                        else -> Unit
                    }
                }
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                if (token != activeSessionToken) return
                val track = transceiver?.receiver?.track() as? AudioTrack ?: return
                executor.execute {
                    if (token != activeSessionToken) return@execute
                    remoteAudioTrack = track
                    track.setEnabled(!_state.value.isOpponentMuted)
                    _state.update { current ->
                        current.copy(
                            remotePeerInVoice = true,
                            statusText = buildStatusLabel(
                                connectionStatus = current.connectionStatus,
                                isMicMuted = current.isMicMuted,
                                isOpponentMuted = current.isOpponentMuted,
                                isPermissionDenied = current.isPermissionDenied
                            )
                        )
                    }
                }
            }

            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                if (token != activeSessionToken) return
                val track = receiver?.track() as? AudioTrack ?: return
                executor.execute {
                    if (token != activeSessionToken) return@execute
                    remoteAudioTrack = track
                    track.setEnabled(!_state.value.isOpponentMuted)
                }
            }

            override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
            override fun onAddStream(stream: MediaStream?) = Unit
            override fun onRemoveStream(stream: MediaStream?) = Unit
            override fun onDataChannel(dataChannel: DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit
        }
    }

    private fun teardownPeerLocked() {
        synchronized(stateLock) {
            activeSessionToken = System.currentTimeMillis()
            runCatching { signalingListener?.remove() }
            runCatching { remoteCandidatesListener?.remove() }
            signalingListener = null
            remoteCandidatesListener = null
            signalingDocRef = null

            runCatching { localAudioTrack?.setEnabled(false) }
            runCatching { localAudioTrack?.dispose() }
            runCatching { localAudioSource?.dispose() }
            localAudioTrack = null
            localAudioSource = null
            remoteAudioTrack = null
            audioTransceiver = null

            runCatching { peerConnection?.close() }
            runCatching { peerConnection?.dispose() }
            peerConnection = null

            pendingRemoteCandidates.clear()
            addedCandidateKeys.clear()
            hasSetRemoteDescription = false
            lastAppliedAnswerKey = null
            lastHandledOfferKey = null
            iceRestartAttemptedForSession = false
            activeRoomCode = null

            releaseAudioFocus()
        }
    }

    private fun configureAudioFocusForVoice(speakerOn: Boolean) {
        val am = audioManager ?: return
        runCatching {
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            applySpeakerRouting(am, speakerOn)
            if (!hasAudioFocus) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val attrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                    val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                        .setAudioAttributes(attrs)
                        .setAcceptsDelayedFocusGain(true)
                        .build()
                    audioFocusRequest = request
                    hasAudioFocus = am.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                } else {
                    @Suppress("DEPRECATION")
                    val res = am.requestAudioFocus(
                        null,
                        AudioManager.STREAM_VOICE_CALL,
                        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                    )
                    hasAudioFocus = res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                }
            }
        }
    }

    private fun releaseAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (hasAudioFocus) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                } else {
                    @Suppress("DEPRECATION")
                    am.abandonAudioFocus(null)
                }
                hasAudioFocus = false
                audioFocusRequest = null
            }
            applySpeakerRouting(am, false)
            am.mode = AudioManager.MODE_NORMAL
        }
    }

    private fun buildStatusLabel(
        connectionStatus: VoiceConnectionStatus,
        isMicMuted: Boolean,
        isOpponentMuted: Boolean,
        isPermissionDenied: Boolean
    ): String {
        val micPart = when {
            isPermissionDenied -> "Mic permission required"
            isMicMuted -> "Muted"
            else -> "Mic Live"
        }
        val speakerSuffix = if (isOpponentMuted) " • Speaker Muted" else ""

        return when (connectionStatus) {
            VoiceConnectionStatus.BOT_MATCH -> "Bot Match — Voice unavailable"
            VoiceConnectionStatus.UNAVAILABLE -> "Voice unavailable"
            VoiceConnectionStatus.PERMISSION_DENIED -> "Allow mic permission to talk$speakerSuffix"
            VoiceConnectionStatus.WAITING_FOR_PEER -> "$micPart • Voice ready for opponent$speakerSuffix"
            VoiceConnectionStatus.CONNECTING -> "$micPart • Connecting voice...$speakerSuffix"
            VoiceConnectionStatus.DISCONNECTED -> "$micPart • Reconnecting voice...$speakerSuffix"
            VoiceConnectionStatus.FAILED -> "Voice connection failed — tap mic to retry$speakerSuffix"
            VoiceConnectionStatus.CONNECTED -> {
                if (isOpponentMuted) {
                    "$micPart • Speaker Muted"
                } else if (isMicMuted) {
                    "Muted • Hearing opponent"
                } else {
                    "Mic Live • Two-way audio active"
                }
            }
            VoiceConnectionStatus.IDLE -> if (isOpponentMuted) "$micPart • Speaker Muted" else "$micPart — tap mic to talk"
        }
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) = Unit
        override fun onSetFailure(error: String?) = Unit
    }
}

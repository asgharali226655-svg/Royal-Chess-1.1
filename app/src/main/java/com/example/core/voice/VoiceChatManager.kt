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
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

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
    val statusText: String = "Voice muted — tap mic to talk"
)

/**
 * Real-time two-way WebRTC voice chat manager using native `org.webrtc.*` PeerConnection
 * with Firebase Firestore match documents for WebRTC signaling (SDP offer, SDP answer,
 * and trickle ICE candidates).
 *
 * Signaling path:
 *   `{online_matches|private_rooms}/{roomCode}/webrtc/signaling`
 *     - fields: `offer` { type, sdp }, `answer` { type, sdp }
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
    private var answerSubmitted = false

    private var activeRoomCode: String? = null
    private var activeIsPrivateRoom: Boolean = false
    private var activeIsCaller: Boolean = true
    private var activeUserId: String = ""
    private var activeSessionToken: Long = 0L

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

        private val STUN_SERVERS = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer()
        )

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
            statusText = "Bot Match — Voice chat unavailable"
        )
    }

    fun markPermissionDenied() {
        _state.update {
            it.copy(
                isMicMuted = true,
                isPermissionDenied = true,
                statusText = "Permission Denied — Enable Microphone to talk"
            )
        }
    }

    fun joinRoom(
        roomCode: String,
        userId: String,
        isCaller: Boolean,
        isPrivateRoom: Boolean,
        hasAudioPermission: Boolean
    ) {
        val cleanRoom = roomCode.trim().uppercase()
        if (cleanRoom.isBlank()) return

        executor.execute {
            val isSameRoom = activeRoomCode == cleanRoom &&
                activeIsPrivateRoom == isPrivateRoom &&
                peerConnection != null

            if (isSameRoom) {
                if (hasAudioPermission && localAudioTrack == null) {
                    attachLocalAudioTrackLocked(cleanRoom, userId)
                }
                return@execute
            }

            teardownPeerLocked()

            activeRoomCode = cleanRoom
            activeIsPrivateRoom = isPrivateRoom
            activeIsCaller = isCaller
            activeUserId = userId.ifBlank { "player_${System.currentTimeMillis()}" }
            activeSessionToken = System.currentTimeMillis()
            val token = activeSessionToken

            if (!FirebaseAvailability.isConfigured(appContext)) {
                _state.value = VoiceChatUiState(
                    isConnected = false,
                    isConnecting = false,
                    isMicMuted = true,
                    isBotMatch = false,
                    statusText = "Voice chat requires Firebase connection"
                )
                return@execute
            }

            val factoryPair = ensureFactory(appContext)
            if (factoryPair == null) {
                _state.value = VoiceChatUiState(
                    isConnected = false,
                    isConnecting = false,
                    isMicMuted = true,
                    statusText = "Voice engine unavailable on this device"
                )
                return@execute
            }

            val (factory, adm) = factoryPair
            audioDeviceModule = adm
            adm.setSpeakerMute(_state.value.isOpponentMuted)
            configureAudioFocusForVoice(speakerOn = _state.value.isSpeakerOn)

            _state.update {
                it.copy(
                    isBotMatch = false,
                    isConnecting = true,
                    isConnected = false,
                    isPermissionDenied = false,
                    statusText = "Connecting WebRTC voice..."
                )
            }

            val db = runCatching { FirebaseFirestore.getInstance() }.getOrNull()
            if (db == null) {
                _state.update { it.copy(isConnecting = false, statusText = "Voice signaling unavailable") }
                return@execute
            }

            val collectionName = OnlineMatchRepository.collectionFor(isPrivateRoom)
            val docRef = db.collection(collectionName)
                .document(cleanRoom)
                .collection("webrtc")
                .document("signaling")
            signalingDocRef = docRef

            val rtcConfig = PeerConnection.RTCConfiguration(STUN_SERVERS).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            }

            val pc = factory.createPeerConnection(rtcConfig, createPeerObserver(token, docRef, isCaller))
            if (pc == null) {
                _state.update { it.copy(isConnecting = false, statusText = "Could not start WebRTC connection") }
                return@execute
            }
            peerConnection = pc

            if (hasAudioPermission) {
                attachLocalAudioTrackLocked(cleanRoom, activeUserId)
            } else {
                // Still add receive-only audio transceiver so we can hear the opponent even while mic is off
                runCatching {
                    pc.addTransceiver(
                        org.webrtc.MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO,
                        RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY)
                    )
                }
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
            val room = activeRoomCode
            if (!muted && hasAudioPermission && localAudioTrack == null && room != null && peerConnection != null) {
                // Permission was just granted after joining receive-only: rebuild peer cleanly with mic track
                val caller = activeIsCaller
                val isPrivate = activeIsPrivateRoom
                val uid = activeUserId
                _state.update { it.copy(isMicMuted = false, isPermissionDenied = false) }
                teardownPeerLocked()
                executor.execute {
                    joinRoom(
                        roomCode = room,
                        userId = uid,
                        isCaller = caller,
                        isPrivateRoom = isPrivate,
                        hasAudioPermission = true
                    )
                }
                return@execute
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
                        isConnected = current.isConnected,
                        isConnecting = current.isConnecting,
                        isMicMuted = muted,
                        isOpponentMuted = current.isOpponentMuted,
                        remotePeerInVoice = current.remotePeerInVoice
                    )
                )
            }
        }
    }

    fun toggleSpeaker() {
        val nextSpeaker = !_state.value.isSpeakerOn
        _state.update { it.copy(isSpeakerOn = nextSpeaker) }
        executor.execute {
            runCatching {
                audioManager?.mode = AudioManager.MODE_IN_COMMUNICATION
                applySpeakerRouting(audioManager, nextSpeaker)
            }
        }
    }

    fun setOpponentAudioMuted(muted: Boolean) {
        executor.execute {
            remoteAudioTrack?.setEnabled(!muted)
            audioDeviceModule?.setSpeakerMute(muted)
            _state.update { current ->
                current.copy(
                    isOpponentMuted = muted,
                    statusText = buildStatusLabel(
                        isConnected = current.isConnected,
                        isConnecting = current.isConnecting,
                        isMicMuted = current.isMicMuted,
                        isOpponentMuted = muted,
                        remotePeerInVoice = current.remotePeerInVoice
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

    private fun attachLocalAudioTrackLocked(roomCode: String, userId: String) {
        val pc = peerConnection ?: return
        val factory = sharedFactory ?: return
        runCatching {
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
            pc.addTrack(track, listOf("royal_stream_${roomCode}_${userId}"))
            localAudioSource = source
            localAudioTrack = track
        }.onFailure { error ->
            Log.w(TAG, "Failed to attach local audio track: ${error.message}")
        }
    }

    private fun startCallerSignalingLocked(
        pc: PeerConnection,
        docRef: DocumentReference,
        token: Long
    ) {
        val offerConstraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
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
                                    "sdp" to sdp.description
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

        // Listen for opponent's SDP answer
        signalingListener = docRef.addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null || !snapshot.exists()) return@addSnapshotListener
            executor.execute {
                if (token != activeSessionToken || hasSetRemoteDescription) return@execute
                @Suppress("UNCHECKED_CAST")
                val answerMap = snapshot.get("answer") as? Map<String, Any?> ?: return@execute
                val sdpText = answerMap["sdp"] as? String ?: return@execute
                val typeStr = answerMap["type"] as? String ?: "answer"
                val type = SessionDescription.Type.fromCanonicalForm(typeStr)
                val remoteDesc = SessionDescription(type, sdpText)
                hasSetRemoteDescription = true
                peerConnection?.setRemoteDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        executor.execute { flushPendingRemoteCandidatesLocked() }
                    }
                }, remoteDesc)
            }
        }

        // Listen for callee ICE candidates
        listenForRemoteCandidatesLocked(docRef.collection("callee_candidates"), token)
    }

    private fun startCalleeSignalingLocked(
        pc: PeerConnection,
        docRef: DocumentReference,
        token: Long
    ) {
        signalingListener = docRef.addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null || !snapshot.exists()) return@addSnapshotListener
            executor.execute {
                if (token != activeSessionToken || answerSubmitted) return@execute
                @Suppress("UNCHECKED_CAST")
                val offerMap = snapshot.get("offer") as? Map<String, Any?> ?: return@execute
                val sdpText = offerMap["sdp"] as? String ?: return@execute
                val typeStr = offerMap["type"] as? String ?: "offer"
                val type = SessionDescription.Type.fromCanonicalForm(typeStr)
                val remoteOffer = SessionDescription(type, sdpText)
                answerSubmitted = true
                hasSetRemoteDescription = true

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
                                                        "sdp" to sdp.description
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

        // Listen for caller ICE candidates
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
                            _state.update { current ->
                                current.copy(
                                    isConnected = true,
                                    isConnecting = false,
                                    remotePeerInVoice = true,
                                    statusText = buildStatusLabel(
                                        isConnected = true,
                                        isConnecting = false,
                                        isMicMuted = current.isMicMuted,
                                        isOpponentMuted = current.isOpponentMuted,
                                        remotePeerInVoice = true
                                    )
                                )
                            }
                        }
                        PeerConnection.IceConnectionState.CHECKING -> {
                            _state.update { current ->
                                current.copy(
                                    isConnecting = true,
                                    statusText = "Connecting WebRTC audio..."
                                )
                            }
                        }
                        PeerConnection.IceConnectionState.DISCONNECTED,
                        PeerConnection.IceConnectionState.FAILED,
                        PeerConnection.IceConnectionState.CLOSED -> {
                            _state.update { current ->
                                current.copy(
                                    isConnected = false,
                                    isConnecting = false,
                                    remotePeerInVoice = false,
                                    statusText = if (current.isMicMuted) {
                                        "Waiting for opponent voice..."
                                    } else {
                                        "Mic On • Waiting for opponent"
                                    }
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
                                isConnected = current.isConnected,
                                isConnecting = current.isConnecting,
                                isMicMuted = current.isMicMuted,
                                isOpponentMuted = current.isOpponentMuted,
                                remotePeerInVoice = true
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

            runCatching { peerConnection?.close() }
            runCatching { peerConnection?.dispose() }
            peerConnection = null

            pendingRemoteCandidates.clear()
            addedCandidateKeys.clear()
            hasSetRemoteDescription = false
            answerSubmitted = false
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
        isConnected: Boolean,
        isConnecting: Boolean,
        isMicMuted: Boolean,
        isOpponentMuted: Boolean,
        remotePeerInVoice: Boolean
    ): String {
        return when {
            isOpponentMuted -> "Opponent audio muted"
            isConnected && !isMicMuted -> "Mic On • WebRTC Live"
            isConnected && isMicMuted -> "Muted • Hearing opponent"
            isConnecting && !isMicMuted -> "Mic On • Connecting peer..."
            isConnecting -> "Connecting WebRTC voice..."
            !isMicMuted -> "Mic On • Waiting for opponent"
            remotePeerInVoice -> "Muted • Opponent ready"
            else -> "Muted — tap mic to talk"
        }
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) = Unit
        override fun onSetFailure(error: String?) = Unit
    }
}

package com.example.ui

import android.app.Activity
import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ads.AdManager
import com.example.core.ads.UnityAdsManager
import com.example.core.billing.BillingManager
import com.example.core.billing.BillingUiState
import com.example.core.chess.engine.AiDifficulty
import com.example.core.chess.model.BoardTheme
import com.example.core.chess.model.OfflineOpponentMode
import com.example.core.chess.model.PieceColor
import com.example.core.chess.model.PieceStyle
import com.example.core.chess.model.PreferredSide
import com.example.core.chess.model.TimeControl
import com.example.data.firebase.AuthRepository
import com.example.data.firebase.AvatarUploadResult
import com.example.data.firebase.CloudSyncRepository
import com.example.data.firebase.FeedbackCategory
import com.example.data.firebase.FeedbackSubmitResult
import com.example.data.firebase.FirebaseAvailability
import com.example.data.firebase.FirestoreCloudSyncRepository
import com.example.data.firebase.GlobalMatchFound
import com.example.data.firebase.HybridAuthRepository
import com.example.data.firebase.LeaderboardUiState
import com.example.data.firebase.OnlineMatchRepository
import com.example.data.firebase.ProfileAvatarRepository
import com.example.data.firebase.RoomJoinResult
import com.example.data.firebase.UserFeedbackRepository
import com.example.data.firebase.UserReportReason
import com.example.data.firebase.UserReportResult
import com.example.data.firebase.UserSafetyRepository
import com.example.data.preferences.AuthResult
import com.example.data.preferences.LessonRewardResult
import com.example.data.preferences.MatchOutcome
import com.example.data.preferences.PuzzleRewardResult
import com.example.data.preferences.ThemeUnlockResult
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.google.firebase.auth.FirebaseAuth
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@Immutable
data class GlobalMatchmakingUiState(
    val isSearching: Boolean = false,
    val remainingSeconds: Int = OnlineMatchRepository.GLOBAL_MATCHMAKING_TIMEOUT_SECONDS,
    val statusMessage: String = "",
    val matchedOpponentName: String? = null,
    val matchedOpponentCountry: String? = null,
    val matchedOpponentElo: Int? = null,
    val showNoInternetDialog: Boolean = false,
    val noInternetMessage: String = ""
)

@OptIn(ExperimentalCoroutinesApi::class)
class RoyalChessViewModel(application: Application) : AndroidViewModel(application) {

    private val preferencesRepository = UserPreferencesRepository(application)
    private val authRepository: AuthRepository = HybridAuthRepository(application, preferencesRepository)
    private val cloudSyncRepository: CloudSyncRepository = FirestoreCloudSyncRepository(application, authRepository)
    private val avatarRepository = ProfileAvatarRepository(application, authRepository)
    private val onlineMatchRepository = OnlineMatchRepository(application, authRepository)
    private val userSafetyRepository = UserSafetyRepository(application, authRepository)
    private val userFeedbackRepository = UserFeedbackRepository(application, authRepository)
    private val billingManager = BillingManager(application) { isActive, productId ->
        applyVipEntitlement(isActive = isActive, productId = productId)
    }

    val isCloudSyncConfigured: Boolean
        get() = FirebaseAvailability.isConfigured(getApplication())

    private val _isCloudAuthSignedIn = MutableStateFlow(authRepository.currentCloudUid() != null)
    val isCloudAuthSignedIn: StateFlow<Boolean> = _isCloudAuthSignedIn.asStateFlow()

    private val _currentCloudUid = MutableStateFlow(authRepository.currentCloudUid().orEmpty())
    val currentCloudUid: StateFlow<String> = _currentCloudUid.asStateFlow()

    private val _isRefreshingVipStatus = MutableStateFlow(false)
    val isRefreshingVipStatus: StateFlow<Boolean> = _isRefreshingVipStatus.asStateFlow()

    private val _vipRefreshMessage = MutableStateFlow<String?>(null)
    val vipRefreshMessage: StateFlow<String?> = _vipRefreshMessage.asStateFlow()

    val billingState: StateFlow<BillingUiState> = billingManager.state

    private val _isSubmittingFeedback = MutableStateFlow(false)
    val isSubmittingFeedback: StateFlow<Boolean> = _isSubmittingFeedback.asStateFlow()

    private val _isLoaded = MutableStateFlow(false)
    val isLoaded: StateFlow<Boolean> = _isLoaded.asStateFlow()

    val preferences: StateFlow<UserPreferences> = preferencesRepository.userPreferencesFlow
        .onEach { prefs ->
            _isLoaded.value = true
            AdManager.setVipAdFree(prefs.isVipActive)
            UnityAdsManager.setVipAdFree(prefs.isVipActive)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = UserPreferences()
        )

    private var authStateListener: FirebaseAuth.AuthStateListener? = null

    init {
        billingManager.connectAndSync()
        registerFirebaseAuthListener()
        // Hydrate photoUrl, ELO, VIP status, and Royal Coins from Firestore on app startup for signed-in users
        refreshCloudProfile()
    }

    private fun registerFirebaseAuthListener() {
        if (!isCloudSyncConfigured) return
        runCatching {
            val auth = FirebaseAuth.getInstance()
            val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                val uid = firebaseAuth.currentUser?.uid.orEmpty()
                val hadUid = _currentCloudUid.value
                _currentCloudUid.value = uid
                _isCloudAuthSignedIn.value = uid.isNotBlank()
                if (uid.isNotBlank() && uid != hadUid) {
                    refreshCloudProfile()
                }
            }
            authStateListener = listener
            auth.addAuthStateListener(listener)
        }
    }

    fun refreshCloudProfile() {
        viewModelScope.launch {
            val uid = authRepository.currentCloudUid().orEmpty()
            _currentCloudUid.value = uid
            _isCloudAuthSignedIn.value = uid.isNotBlank()
            if (uid.isNotBlank()) {
                syncProfileAfterAuth()
            }
        }
    }

    private val _selectedLeaderboardDivision = MutableStateFlow("Rapid")
    val selectedLeaderboardDivision: StateFlow<String> = _selectedLeaderboardDivision.asStateFlow()

    val leaderboardState: StateFlow<LeaderboardUiState> = combine(
        _selectedLeaderboardDivision,
        preferences
    ) { division, prefs -> division to prefs }
        .flatMapLatest { (division, prefs) ->
            cloudSyncRepository.observeLeaderboard(division = division, localPreferences = prefs)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = LeaderboardUiState()
        )

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _isAuthBusy = MutableStateFlow(false)
    val isAuthBusy: StateFlow<Boolean> = _isAuthBusy.asStateFlow()

    private val _isSendingPasswordReset = MutableStateFlow(false)
    val isSendingPasswordReset: StateFlow<Boolean> = _isSendingPasswordReset.asStateFlow()

    private val _passwordResetFeedback = MutableStateFlow<String?>(null)
    val passwordResetFeedback: StateFlow<String?> = _passwordResetFeedback.asStateFlow()

    private val _passwordResetIsError = MutableStateFlow(false)
    val passwordResetIsError: StateFlow<Boolean> = _passwordResetIsError.asStateFlow()

    private val _isAvatarUploading = MutableStateFlow(false)
    val isAvatarUploading: StateFlow<Boolean> = _isAvatarUploading.asStateFlow()

    private val _avatarFeedback = MutableStateFlow<String?>(null)
    val avatarFeedback: StateFlow<String?> = _avatarFeedback.asStateFlow()

    private val _isDeletingAccount = MutableStateFlow(false)
    val isDeletingAccount: StateFlow<Boolean> = _isDeletingAccount.asStateFlow()

    private val _accountActionError = MutableStateFlow<String?>(null)
    val accountActionError: StateFlow<String?> = _accountActionError.asStateFlow()

    private val _friendRoomBusy = MutableStateFlow(false)
    val friendRoomBusy: StateFlow<Boolean> = _friendRoomBusy.asStateFlow()

    private val _friendRoomError = MutableStateFlow<String?>(null)
    val friendRoomError: StateFlow<String?> = _friendRoomError.asStateFlow()

    private val _generatedFriendRoomCode = MutableStateFlow<String?>(null)
    val generatedFriendRoomCode: StateFlow<String?> = _generatedFriendRoomCode.asStateFlow()

    private val _globalMatchmakingState = MutableStateFlow(GlobalMatchmakingUiState())
    val globalMatchmakingState: StateFlow<GlobalMatchmakingUiState> = _globalMatchmakingState.asStateFlow()

    private var matchmakingJob: Job? = null
    private var friendRoomWatcherJob: Job? = null
    private var activeQueueTicketId: String? = null

    fun selectLeaderboardDivision(division: String) {
        _selectedLeaderboardDivision.value = division
    }

    fun clearAuthError() {
        _authError.value = null
    }

    fun clearPasswordResetFeedback() {
        _passwordResetFeedback.value = null
        _passwordResetIsError.value = false
    }

    fun sendPasswordResetEmail(email: String) {
        if (_isSendingPasswordReset.value) return
        viewModelScope.launch {
            _isSendingPasswordReset.value = true
            _passwordResetFeedback.value = null
            _passwordResetIsError.value = false
            when (val result = authRepository.sendPasswordResetEmail(email)) {
                is AuthResult.Success -> {
                    _passwordResetIsError.value = false
                    _passwordResetFeedback.value =
                        "Password reset email sent to ${email.trim().lowercase()}. Check your inbox or spam folder."
                }
                is AuthResult.Error -> {
                    _passwordResetIsError.value = true
                    _passwordResetFeedback.value = result.message
                }
            }
            _isSendingPasswordReset.value = false
        }
    }

    fun clearAccountActionError() {
        _accountActionError.value = null
    }

    fun clearFriendRoomDialogState() {
        friendRoomWatcherJob?.cancel()
        friendRoomWatcherJob = null
        _friendRoomError.value = null
        _generatedFriendRoomCode.value = null
    }

    fun createFriendRoom(
        onFriendJoined: (roomCode: String, assignedColor: PieceColor, isPrivateRoom: Boolean) -> Unit = { _, _, _ -> }
    ) {
        viewModelScope.launch {
            _friendRoomBusy.value = true
            _friendRoomError.value = null
            friendRoomWatcherJob?.cancel()
            val prefs = preferencesRepository.userPreferencesFlow.first()
            when (val result = onlineMatchRepository.createFriendRoom(prefs, prefs.defaultTimeControl)) {
                is RoomJoinResult.Success -> {
                    _generatedFriendRoomCode.value = result.roomCode
                    if (result.isCloudBacked) {
                        friendRoomWatcherJob = viewModelScope.launch {
                            onlineMatchRepository.observePrivateRoomActivated(result.roomCode)
                                .first { it }
                            onFriendJoined(result.roomCode, PieceColor.WHITE, true)
                        }
                    }
                }
                is RoomJoinResult.Error -> {
                    _friendRoomError.value = result.message
                }
            }
            _friendRoomBusy.value = false
        }
    }

    fun joinFriendRoom(
        code: String,
        onJoined: (roomCode: String, assignedColor: PieceColor, isPrivateRoom: Boolean) -> Unit
    ) {
        viewModelScope.launch {
            _friendRoomBusy.value = true
            _friendRoomError.value = null
            val prefs = preferencesRepository.userPreferencesFlow.first()
            when (val result = onlineMatchRepository.joinFriendRoom(code, prefs)) {
                is RoomJoinResult.Success -> {
                    _friendRoomBusy.value = false
                    clearFriendRoomDialogState()
                    onJoined(result.roomCode, result.assignedColor, result.isPrivateRoom)
                }
                is RoomJoinResult.Error -> {
                    _friendRoomBusy.value = false
                    _friendRoomError.value = result.message
                }
            }
        }
    }

    /**
     * Global Online Matchmaking via Cloud Firestore with a 15-second countdown and automatic
     * AI Bot fallback. Verifies active internet before starting and on every countdown tick;
     * if mobile data/Wi-Fi is off or there is no active internet package, stops search & timer
     * immediately and presents the "No Internet Connection" dialog.
     */
    fun startGlobalMatchmaking(
        onMatchReady: (roomCode: String, assignedColor: PieceColor, isPrivateRoom: Boolean) -> Unit
    ) {
        if (_globalMatchmakingState.value.isSearching) return
        matchmakingJob?.cancel()

        matchmakingJob = viewModelScope.launch {
            if (!hasActiveInternetAccess()) {
                triggerNoInternetPopup()
                return@launch
            }

            val prefs = preferencesRepository.userPreferencesFlow.first()
            val timeControl = prefs.defaultTimeControl
            val timeoutSec = OnlineMatchRepository.GLOBAL_MATCHMAKING_TIMEOUT_SECONDS
            val isCloud = onlineMatchRepository.isCloudOnlineEnabled

            _globalMatchmakingState.value = GlobalMatchmakingUiState(
                isSearching = true,
                remainingSeconds = timeoutSec,
                statusMessage = if (isCloud) {
                    "Searching global players (${timeControl.category} ${timeControl.label})..."
                } else {
                    "Searching Global Arena (${timeControl.category} ${timeControl.label})..."
                }
            )

            // Step 1: Check Firestore immediately for a waiting human opponent worldwide
            val immediateHuman = onlineMatchRepository.tryClaimWaitingHumanMatch(prefs, timeControl)
            if (immediateHuman != null) {
                finalizeGlobalMatch(immediateHuman, onMatchReady)
                return@launch
            }

            if (!hasActiveInternetAccess()) {
                triggerNoInternetPopup()
                return@launch
            }

            // Step 2: Enqueue our ticket in Firestore and race a 15-second countdown against real-time match notifications
            val ticketId = onlineMatchRepository.enqueueGlobalTicket(prefs, timeControl)
            activeQueueTicketId = ticketId

            val humanMatchDeferred = CompletableDeferred<GlobalMatchFound>()
            val connectivityLostSignal = CompletableDeferred<Unit>()
            val listenerJob = if (ticketId != null) {
                launch {
                    val found = onlineMatchRepository.observeGlobalQueueTicket(ticketId)
                        .filterNotNull()
                        .first()
                    humanMatchDeferred.complete(found)
                }
            } else {
                null
            }

            val countdownJob = launch {
                for (sec in timeoutSec downTo 1) {
                    if (!isActive || humanMatchDeferred.isCompleted || connectivityLostSignal.isCompleted) break
                    if (!hasActiveInternetAccess()) {
                        connectivityLostSignal.complete(Unit)
                        break
                    }
                    _globalMatchmakingState.value = GlobalMatchmakingUiState(
                        isSearching = true,
                        remainingSeconds = sec,
                        statusMessage = if (isCloud) {
                            "Matching with players near ${prefs.localElo} ELO..."
                        } else {
                            "Finding an opponent near ${prefs.localElo} ELO..."
                        }
                    )
                    delay(1_000L)
                }
            }

            val matchedHuman = withTimeoutOrNull(timeoutSec * 1_000L) {
                val lossWatcher = launch {
                    connectivityLostSignal.await()
                }
                while (!humanMatchDeferred.isCompleted && !connectivityLostSignal.isCompleted) {
                    delay(150L)
                }
                lossWatcher.cancel()
                if (humanMatchDeferred.isCompleted) humanMatchDeferred.await() else null
            }

            // Immediately stop both countdown and ticket listener once resolved
            countdownJob.cancel()
            listenerJob?.cancel()

            val currentTicket = activeQueueTicketId
            activeQueueTicketId = null
            onlineMatchRepository.cancelGlobalQueueTicket(currentTicket)

            if (connectivityLostSignal.isCompleted || (matchedHuman == null && !hasActiveInternetAccess())) {
                triggerNoInternetPopup()
                return@launch
            }

            val resolvedMatch = matchedHuman
                ?: onlineMatchRepository.createRealisticAiFallbackMatch(prefs, timeControl)

            finalizeGlobalMatch(resolvedMatch, onMatchReady)
        }
    }

    fun dismissNoInternetDialog() {
        _globalMatchmakingState.update {
            it.copy(showNoInternetDialog = false, noInternetMessage = "")
        }
    }

    fun cancelGlobalMatchmaking() {
        matchmakingJob?.cancel()
        matchmakingJob = null
        val ticket = activeQueueTicketId
        activeQueueTicketId = null
        _globalMatchmakingState.value = GlobalMatchmakingUiState()
        if (ticket != null) {
            viewModelScope.launch {
                onlineMatchRepository.cancelGlobalQueueTicket(ticket)
            }
        }
    }

    private fun triggerNoInternetPopup() {
        val ticket = activeQueueTicketId
        activeQueueTicketId = null
        _globalMatchmakingState.value = GlobalMatchmakingUiState(
            isSearching = false,
            remainingSeconds = OnlineMatchRepository.GLOBAL_MATCHMAKING_TIMEOUT_SECONDS,
            statusMessage = "",
            showNoInternetDialog = true,
            noInternetMessage = "Mobile data or Wi-Fi is off, or there is no active internet package. Please check your internet connection and try again."
        )
        if (ticket != null) {
            viewModelScope.launch {
                onlineMatchRepository.cancelGlobalQueueTicket(ticket)
            }
        }
    }

    private fun hasUsableNetworkTransport(): Boolean {
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)
        ) {
            return false
        }
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }

    private suspend fun hasActiveInternetAccess(): Boolean {
        if (!hasUsableNetworkTransport()) return false
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
            return true
        }
        // Probe actual internet reachability when transport is up without validated capability
        // (e.g., SIM data enabled with no active data package or captive portal).
        return withContext(Dispatchers.IO) {
            runCatching {
                val url = URL("https://clients3.google.com/generate_204")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 1_500
                    readTimeout = 1_500
                    instanceFollowRedirects = false
                    useCaches = false
                    requestMethod = "GET"
                }
                try {
                    conn.connect()
                    conn.responseCode == 204
                } finally {
                    conn.disconnect()
                }
            }.getOrDefault(false)
        }
    }

    private suspend fun finalizeGlobalMatch(
        found: GlobalMatchFound,
        onMatchReady: (roomCode: String, assignedColor: PieceColor, isPrivateRoom: Boolean) -> Unit
    ) {
        _globalMatchmakingState.value = GlobalMatchmakingUiState(
            isSearching = true,
            remainingSeconds = 0,
            statusMessage = "Opponent Found! Starting match...",
            matchedOpponentName = found.opponentName,
            matchedOpponentCountry = found.opponentCountryCode,
            matchedOpponentElo = found.opponentElo
        )
        delay(550L)
        _globalMatchmakingState.value = GlobalMatchmakingUiState()
        onMatchReady(found.roomCode, found.assignedColor, found.isPrivateRoom)
    }

    fun uploadProfileAvatar(uri: Uri) {
        val tempFile = ProfileAvatarRepository.copyUriToTempCacheFile(getApplication(), uri)
        if (tempFile == null) {
            _avatarFeedback.value = "Could not read the selected image. Please choose another photo."
            return
        }
        uploadProfileAvatarFile(tempFile)
    }

    fun reportAvatarSelectionError(message: String) {
        _avatarFeedback.value = message
    }

    fun uploadProfileAvatarFile(tempCacheFile: File) {
        viewModelScope.launch {
            _isAvatarUploading.value = true
            _avatarFeedback.value = null
            when (val result = avatarRepository.uploadProfilePhotoFromCacheFile(tempCacheFile)) {
                is AvatarUploadResult.Success -> {
                    preferencesRepository.setAvatarUrl(result.avatarDataUri)
                    val updated = preferencesRepository.userPreferencesFlow.first()
                    cloudSyncRepository.pushUserProfileAndStanding(updated)
                    _avatarFeedback.value = "Profile picture saved to Cloud Firestore"
                }
                is AvatarUploadResult.Error -> {
                    _avatarFeedback.value = result.message
                }
            }
            _isAvatarUploading.value = false
        }
    }

    fun blockUser(userId: String) {
        if (userId.isBlank()) return
        viewModelScope.launch {
            preferencesRepository.blockUser(userId)
        }
    }

    fun unblockUser(userId: String) {
        if (userId.isBlank()) return
        viewModelScope.launch {
            preferencesRepository.unblockUser(userId)
        }
    }

    fun reportUser(
        reportedUserId: String,
        reportedDisplayName: String,
        reason: UserReportReason,
        details: String,
        roomCode: String? = null,
        alsoBlock: Boolean = false,
        onComplete: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            if (alsoBlock && reportedUserId.isNotBlank()) {
                preferencesRepository.blockUser(reportedUserId)
            }
            val result = userSafetyRepository.submitUserReport(
                reportedUserId = reportedUserId,
                reportedDisplayName = reportedDisplayName,
                reason = reason,
                details = details,
                roomCode = roomCode
            )
            val feedback = when (result) {
                is UserReportResult.Success -> if (result.syncedToCloud) {
                    if (alsoBlock) "Report submitted & player blocked." else "Report submitted to moderation."
                } else {
                    if (alsoBlock) "Report recorded & player blocked." else "Report recorded."
                }
                is UserReportResult.Error -> result.message
            }
            onComplete(feedback)
        }
    }

    fun signIn(email: String, password: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _isAuthBusy.value = true
            _authError.value = null
            when (val result = authRepository.signIn(email, password)) {
                is AuthResult.Success -> {
                    val uid = authRepository.currentCloudUid().orEmpty()
                    _currentCloudUid.value = uid
                    _isCloudAuthSignedIn.value = uid.isNotBlank()
                    syncProfileAfterAuth(forceAccountSync = true)
                    _isAuthBusy.value = false
                    onSuccess()
                }
                is AuthResult.Error -> {
                    _isAuthBusy.value = false
                    _authError.value = result.message
                }
            }
        }
    }

    fun createAccount(displayName: String, email: String, password: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _isAuthBusy.value = true
            _authError.value = null
            when (val result = authRepository.createAccount(displayName, email, password)) {
                is AuthResult.Success -> {
                    val uid = authRepository.currentCloudUid().orEmpty()
                    _currentCloudUid.value = uid
                    _isCloudAuthSignedIn.value = uid.isNotBlank()
                    syncProfileAfterAuth()
                    _isAuthBusy.value = false
                    onSuccess()
                }
                is AuthResult.Error -> {
                    _isAuthBusy.value = false
                    _authError.value = result.message
                }
            }
        }
    }

    fun continueAsGuest(onSuccess: () -> Unit) {
        viewModelScope.launch {
            _isAuthBusy.value = true
            _authError.value = null
            authRepository.continueAsGuest()
            _currentCloudUid.value = ""
            _isCloudAuthSignedIn.value = false
            _isAuthBusy.value = false
            onSuccess()
        }
    }

    fun signOut(onSignedOut: () -> Unit) {
        viewModelScope.launch {
            authRepository.signOut()
            _currentCloudUid.value = ""
            _isCloudAuthSignedIn.value = false
            _vipRefreshMessage.value = null
            _avatarFeedback.value = null
            _passwordResetFeedback.value = null
            _passwordResetIsError.value = false
            onSignedOut()
        }
    }

    fun deleteAccount(confirmPassword: String? = null, onDeleted: () -> Unit) {
        viewModelScope.launch {
            _isDeletingAccount.value = true
            _accountActionError.value = null
            when (
                val result = authRepository.deleteAccount(
                    cloudSyncRepository = cloudSyncRepository,
                    avatarRepository = avatarRepository,
                    confirmPassword = confirmPassword
                )
            ) {
                is AuthResult.Success -> {
                    _isCloudAuthSignedIn.value = false
                    _isDeletingAccount.value = false
                    onDeleted()
                }
                is AuthResult.Error -> {
                    _isDeletingAccount.value = false
                    _accountActionError.value = result.message
                }
            }
        }
    }

    fun updateProfile(displayName: String, regionCode: String) {
        viewModelScope.launch {
            preferencesRepository.updateProfile(displayName, regionCode)
            val updated = preferencesRepository.userPreferencesFlow.first()
            cloudSyncRepository.pushUserProfileAndStanding(updated)
        }
    }

    fun setBoardTheme(theme: BoardTheme) {
        viewModelScope.launch {
            val result = preferencesRepository.unlockAndSelectBoardTheme(theme)
            if (result is ThemeUnlockResult.Unlocked) {
                val updated = preferencesRepository.userPreferencesFlow.first()
                cloudSyncRepository.pushUserProfileAndStanding(updated)
            }
        }
    }

    fun setPieceStyle(style: PieceStyle) {
        viewModelScope.launch {
            val result = preferencesRepository.unlockAndSelectPieceStyle(style)
            if (result is ThemeUnlockResult.Unlocked) {
                val updated = preferencesRepository.userPreferencesFlow.first()
                cloudSyncRepository.pushUserProfileAndStanding(updated)
            }
        }
    }

    fun launchVipSubscription(activity: Activity?, productId: String) {
        billingManager.launchSubscriptionPurchase(activity, productId)
    }

    fun restoreVipPurchases() {
        billingManager.restorePurchases()
    }

    fun setDebugVipPreview(enabled: Boolean) {
        applyVipEntitlement(
            isActive = enabled,
            productId = if (enabled) BillingUiState.PRODUCT_ROYAL_VIP_YEARLY else ""
        )
    }

    fun clearBillingStatus() {
        billingManager.clearStatusMessage()
        _vipRefreshMessage.value = null
    }

    fun refreshVipStatusFromCloud() {
        if (_isRefreshingVipStatus.value) return
        viewModelScope.launch {
            _isRefreshingVipStatus.value = true
            _vipRefreshMessage.value = "Checking Cloud Firestore for your Royal VIP status..."
            val uid = authRepository.currentCloudUid()
            _currentCloudUid.value = uid.orEmpty()
            _isCloudAuthSignedIn.value = !uid.isNullOrBlank()

            if (!cloudSyncRepository.isCloudFirestoreAvailable) {
                _vipRefreshMessage.value = "Cloud Firestore is unavailable in this build. Please install a Firebase-configured build."
                _isRefreshingVipStatus.value = false
                return@launch
            }
            if (uid.isNullOrBlank()) {
                _vipRefreshMessage.value = "Sign in to your Royal Chess account first so we can verify and sync your VIP status from Cloud Firestore."
                _isRefreshingVipStatus.value = false
                return@launch
            }

            val remote = cloudSyncRepository.fetchUserProfile()
            if (remote == null) {
                _vipRefreshMessage.value = "Could not reach Cloud Firestore right now. Check your internet connection and tap Refresh VIP Status again."
                _isRefreshingVipStatus.value = false
                return@launch
            }

            val vipActive = remote.effectiveIsVip
            val resolvedProductId = remote.effectiveVipProductId
            preferencesRepository.hydrateFromCloudProfile(
                displayName = remote.displayName,
                regionCode = remote.regionCode,
                avatarUrl = remote.avatarUrl,
                photoUrl = remote.resolvedPhotoUrl,
                gamesPlayed = remote.gamesPlayed,
                gamesWon = remote.gamesWon,
                gamesDrawn = remote.gamesDrawn,
                gamesLost = remote.gamesLost,
                elo = remote.elo,
                puzzlesSolvedCount = remote.puzzlesSolvedCount,
                puzzleStreak = remote.puzzleStreak,
                royalCoins = remote.royalCoins,
                isVip = vipActive,
                vipProductId = resolvedProductId,
                forceAccountSync = true
            )
            AdManager.setVipAdFree(vipActive)
            UnityAdsManager.setVipAdFree(vipActive)

            _vipRefreshMessage.value = if (vipActive) {
                "Royal VIP Pass is Active! All VIP boards & pieces, VIP Crown badge, 2x puzzle coins & ad-free play are unlocked."
            } else {
                "VIP status checked: Standard plan. After sending your EasyPaisa or NBP Bank Transfer screenshot on WhatsApp, tap Refresh VIP Status once confirmed."
            }
            _isRefreshingVipStatus.value = false
        }
    }

    fun resolveVipAccountUid(): String {
        val cloudUid = _currentCloudUid.value.ifBlank { authRepository.currentCloudUid().orEmpty() }
        return cloudUid.ifBlank { resolveSupportUserId() }
    }

    fun creditRewardedAdCoins(amount: Int = UnityAdsManager.REWARDED_COINS_AMOUNT) {
        if (amount <= 0) return
        viewModelScope.launch {
            preferencesRepository.creditRewardedAdCoins(amount)
            val updated = preferencesRepository.userPreferencesFlow.first()
            cloudSyncRepository.pushUserProfileAndStanding(updated)
        }
    }

    private fun applyVipEntitlement(isActive: Boolean, productId: String) {
        viewModelScope.launch {
            preferencesRepository.setVipEntitlement(active = isActive, productId = productId)
            AdManager.setVipAdFree(isActive)
            UnityAdsManager.setVipAdFree(isActive)
            val updated = preferencesRepository.userPreferencesFlow.first()
            cloudSyncRepository.pushUserProfileAndStanding(updated, syncVipStatusToCloud = true)
        }
    }

    fun submitFeedback(
        category: FeedbackCategory,
        message: String,
        onDone: (success: Boolean, feedbackText: String) -> Unit
    ) {
        viewModelScope.launch {
            _isSubmittingFeedback.value = true
            val currentPrefs = preferencesRepository.userPreferencesFlow.first()
            when (val result = userFeedbackRepository.submitFeedback(category, message, currentPrefs)) {
                is FeedbackSubmitResult.Success -> {
                    val text = if (result.syncedToCloud) {
                        "Thank you! Your feedback was sent to the ROYAL CHESS team."
                    } else {
                        "Thank you! Your feedback has been recorded."
                    }
                    onDone(true, text)
                }
                is FeedbackSubmitResult.Error -> {
                    onDone(false, result.message)
                }
            }
            _isSubmittingFeedback.value = false
        }
    }

    fun resolveSupportUserId(): String {
        return userFeedbackRepository.resolveSupportUserId(preferences.value)
    }

    fun setShowCoordinates(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setShowCoordinates(enabled)
        }
    }

    fun setHighlightLegalMoves(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setHighlightLegalMoves(enabled)
        }
    }

    fun setSoundEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setSoundEnabled(enabled)
        }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setHapticsEnabled(enabled)
        }
    }

    fun setDefaultTimeControl(timeControl: TimeControl) {
        viewModelScope.launch {
            preferencesRepository.setDefaultTimeControl(timeControl)
        }
    }

    fun setOfflineMode(mode: OfflineOpponentMode) {
        viewModelScope.launch {
            preferencesRepository.setOfflineMode(mode)
        }
    }

    fun setPreferredSide(side: PreferredSide) {
        viewModelScope.launch {
            preferencesRepository.setPreferredSide(side)
        }
    }

    fun setAiDifficulty(difficulty: AiDifficulty) {
        viewModelScope.launch {
            preferencesRepository.setAiDifficulty(difficulty)
        }
    }

    fun recordMatchResult(
        outcome: MatchOutcome,
        opponentElo: Int,
        modeOverride: String? = null,
        opponentLabelOverride: String? = null,
        onEloDeltaCalculated: (Int) -> Unit = {}
    ) {
        viewModelScope.launch {
            val delta = preferencesRepository.recordMatchResult(outcome, opponentElo)
            onEloDeltaCalculated(delta)
            val updated = preferencesRepository.userPreferencesFlow.first()
            val resolvedMode = modeOverride?.takeIf { it.isNotBlank() } ?: updated.offlineMode.id
            val resolvedOpponentLabel = opponentLabelOverride?.takeIf { it.isNotBlank() }
                ?: if (updated.offlineMode == OfflineOpponentMode.ENGINE) {
                    "Royal AI (${updated.aiDifficulty.label})"
                } else {
                    "Pass & Play"
                }
            cloudSyncRepository.recordMatchResult(
                preferences = updated,
                mode = resolvedMode,
                opponentLabel = resolvedOpponentLabel,
                opponentElo = opponentElo,
                outcome = outcome,
                eloDelta = delta
            )
        }
    }

    fun recordPuzzleSolved(
        puzzleId: String,
        onReward: (PuzzleRewardResult) -> Unit = {}
    ) {
        viewModelScope.launch {
            val reward = preferencesRepository.recordPuzzleSolved(puzzleId)
            onReward(reward)
            val updated = preferencesRepository.userPreferencesFlow.first()
            cloudSyncRepository.pushUserProfileAndStanding(updated)
        }
    }

    fun toggleLessonCompleted(
        lessonId: String,
        onReward: (LessonRewardResult) -> Unit = {}
    ) {
        viewModelScope.launch {
            val reward = preferencesRepository.toggleLessonCompleted(lessonId)
            onReward(reward)
            if (reward.coinsEarned > 0) {
                val updated = preferencesRepository.userPreferencesFlow.first()
                cloudSyncRepository.pushUserProfileAndStanding(updated)
            }
        }
    }

    fun resetLocalStats() {
        viewModelScope.launch {
            preferencesRepository.resetLocalStats()
            val updated = preferencesRepository.userPreferencesFlow.first()
            cloudSyncRepository.pushUserProfileAndStanding(updated)
        }
    }

    private suspend fun syncProfileAfterAuth(forceAccountSync: Boolean = false) {
        if (!cloudSyncRepository.isCloudFirestoreAvailable) return
        val firebaseUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
        if (firebaseUser != null) {
            val fallbackEmail = firebaseUser.email.orEmpty()
            val fallbackName = firebaseUser.displayName?.takeIf { it.isNotBlank() }
                ?: fallbackEmail.substringBefore("@").replaceFirstChar { it.uppercase() }
            preferencesRepository.ensureCloudSessionBound(
                uid = firebaseUser.uid,
                displayName = fallbackName,
                email = fallbackEmail
            )
        }
        val remote = cloudSyncRepository.fetchUserProfile()
        if (remote != null) {
            val vipActive = remote.effectiveIsVip
            val vipProduct = remote.effectiveVipProductId
            preferencesRepository.hydrateFromCloudProfile(
                displayName = remote.displayName,
                regionCode = remote.regionCode,
                avatarUrl = remote.avatarUrl,
                photoUrl = remote.resolvedPhotoUrl,
                gamesPlayed = remote.gamesPlayed,
                gamesWon = remote.gamesWon,
                gamesDrawn = remote.gamesDrawn,
                gamesLost = remote.gamesLost,
                elo = remote.elo,
                puzzlesSolvedCount = remote.puzzlesSolvedCount,
                puzzleStreak = remote.puzzleStreak,
                royalCoins = remote.royalCoins,
                isVip = vipActive,
                vipProductId = vipProduct,
                forceAccountSync = forceAccountSync
            )
            AdManager.setVipAdFree(vipActive)
            UnityAdsManager.setVipAdFree(vipActive)
        }
        val latest = preferencesRepository.userPreferencesFlow.first()
        cloudSyncRepository.pushUserProfileAndStanding(latest)
    }

    override fun onCleared() {
        super.onCleared()
        authStateListener?.let { listener ->
            runCatching { FirebaseAuth.getInstance().removeAuthStateListener(listener) }
        }
        authStateListener = null
        matchmakingJob?.cancel()
        friendRoomWatcherJob?.cancel()
        billingManager.release()
    }
}

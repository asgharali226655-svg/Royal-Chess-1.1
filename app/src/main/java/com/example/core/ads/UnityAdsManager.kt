package com.example.core.ads

import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.Immutable
import com.unity3d.ads.IUnityAdsInitializationListener
import com.unity3d.ads.IUnityAdsLoadListener
import com.unity3d.ads.IUnityAdsShowListener
import com.unity3d.ads.UnityAds
import com.unity3d.ads.UnityAdsLoadOptions
import com.unity3d.ads.UnityAdsShowOptions
import com.unity3d.services.core.log.DeviceLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.lang.ref.WeakReference
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean

@Immutable
data class UnityAdsUiState(
    val isInitialized: Boolean = false,
    val isInterstitialReady: Boolean = false,
    val isRewardedReady: Boolean = false,
    val isLoadingRewarded: Boolean = false,
    val isShowingAd: Boolean = false,
    val rewardedStatusMessage: String? = null,
    val canRetryRewarded: Boolean = false
)

/**
 * Native Android Unity Ads SDK manager for Royal Chess v1.1.
 *
 * - Android Game ID: "800484667"
 * - Banner placement: "BP_Banner_Android" (with AdMob fallback in BannerAdView, hidden for VIP)
 * - Post-match Interstitial placement: "BP_Interstitial_Android" (loaded lazily on demand and
 *   shown smoothly after Checkmate/Draw before returning to Home/Lobby; gracefully falls back
 *   to AdMob if Unity placement is unavailable, and skipped if Royal VIP Pass is active).
 * - Rewarded Video placement: "BP_Rewarded_Android" ("Watch Ad for +25 Royal Coins" in Shop & Profile,
 *   crediting +25 Royal Coins ONLY when `UnityAdsShowCompletionState.COMPLETED` is received).
 */
object UnityAdsManager {
    private const val TAG = "RoyalChessUnityAds"

    const val UNITY_ANDROID_GAME_ID = "800484667"
    const val PLACEMENT_INTERSTITIAL = "BP_Interstitial_Android"
    const val PLACEMENT_REWARDED = "BP_Rewarded_Android"
    const val PLACEMENT_BANNER = "BP_Banner_Android"
    const val REWARDED_COINS_AMOUNT = 25
    private const val TEST_MODE = false
    private const val INTERSTITIAL_LOAD_TIMEOUT_MS = 1_600L
    private const val INIT_WAIT_TIMEOUT_MS = 8_000L
    private const val REWARDED_LOAD_TIMEOUT_MS = 10_000L
    private const val PREFS_NAME = "royal_chess_unity_ads_cache"
    private const val UNCONFIGURED_PLACEMENT_TTL_MS = 5L * 60L * 1000L

    private data class PendingRewardedRequest(
        val activityRef: WeakReference<Activity>,
        val onRewardEarned: (Int) -> Unit,
        val onStatusMessage: (String) -> Unit
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val initStarted = AtomicBoolean(false)
    private val isInitializing = AtomicBoolean(false)
    private val preloadRewardedInFlight = AtomicBoolean(false)
    private val networkObserverRegistered = AtomicBoolean(false)
    private val unconfiguredPlacements = Collections.synchronizedSet(mutableSetOf<String>())

    @Volatile
    private var appContextRef: Context? = null
    @Volatile
    private var isVipAdFree: Boolean = false
    @Volatile
    private var isInterstitialLoaded: Boolean = false
    @Volatile
    private var isRewardedLoaded: Boolean = false
    @Volatile
    private var pendingRewardedRequest: PendingRewardedRequest? = null
    private var pendingInitTimeoutRunnable: Runnable? = null
    private var preloadRewardedTimeoutRunnable: Runnable? = null

    private val _state = MutableStateFlow(UnityAdsUiState())
    val state: StateFlow<UnityAdsUiState> = _state.asStateFlow()

    fun setVipAdFree(vipActive: Boolean) {
        isVipAdFree = vipActive
    }

    fun initialize(context: Context) {
        val appContext = context.applicationContext
        appContextRef = appContext
        registerNetworkObserver(appContext)
        if (UnityAds.isInitialized) {
            isInitializing.set(false)
            _state.update { it.copy(isInitialized = true) }
            return
        }
        if (!initStarted.compareAndSet(false, true)) return
        isInitializing.set(true)
        runCatching {
            UnityAds.debugMode = false
            UnityAds.initialize(
                appContext,
                UNITY_ANDROID_GAME_ID,
                TEST_MODE,
                object : IUnityAdsInitializationListener {
                    override fun onInitializationComplete() {
                        runCatching { DeviceLog.setLogLevel(0) }
                        isInitializing.set(false)
                        Log.i(TAG, "Unity Ads initialized (Game ID $UNITY_ANDROID_GAME_ID)")
                        mainHandler.post {
                            pendingInitTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
                            pendingInitTimeoutRunnable = null
                            _state.update { it.copy(isInitialized = true) }
                            preloadInterstitial()
                            val pending = pendingRewardedRequest
                            pendingRewardedRequest = null
                            if (pending != null) {
                                val act = pending.activityRef.get()
                                if (act != null && !act.isFinishing && !act.isDestroyed) {
                                    loadAndShowRewardedAd(act, pending.onRewardEarned, pending.onStatusMessage)
                                } else {
                                    _state.update { it.copy(isLoadingRewarded = false) }
                                    preloadRewarded()
                                }
                            } else {
                                preloadRewarded()
                            }
                        }
                    }

                    override fun onInitializationFailed(
                        error: UnityAds.UnityAdsInitializationError?,
                        message: String?
                    ) {
                        isInitializing.set(false)
                        initStarted.set(false)
                        Log.w(TAG, "Unity Ads init failed ($error): $message")
                        mainHandler.post {
                            pendingInitTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
                            pendingInitTimeoutRunnable = null
                            val pending = pendingRewardedRequest
                            pendingRewardedRequest = null
                            val msg = "Unable to connect to Unity Ads right now. Check your internet connection and tap Retry."
                            _state.update {
                                it.copy(
                                    isLoadingRewarded = false,
                                    rewardedStatusMessage = if (pending != null) msg else it.rewardedStatusMessage,
                                    canRetryRewarded = if (pending != null) true else it.canRetryRewarded
                                )
                            }
                            pending?.onStatusMessage?.invoke(msg)
                        }
                    }
                }
            )
            runCatching { DeviceLog.setLogLevel(0) }
        }.onFailure { error ->
            isInitializing.set(false)
            initStarted.set(false)
            Log.w(TAG, "Unity Ads initialize threw: ${error.message}")
            mainHandler.post {
                pendingInitTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
                pendingInitTimeoutRunnable = null
                val pending = pendingRewardedRequest
                pendingRewardedRequest = null
                val msg = "Unable to initialize Unity Ads right now. Tap Retry to try again."
                _state.update {
                    it.copy(
                        isLoadingRewarded = false,
                        rewardedStatusMessage = if (pending != null) msg else it.rewardedStatusMessage,
                        canRetryRewarded = if (pending != null) true else it.canRetryRewarded
                    )
                }
                pending?.onStatusMessage?.invoke(msg)
            }
        }
    }

    private fun registerNetworkObserver(appContext: Context) {
        if (!networkObserverRegistered.compareAndSet(false, true)) return
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: run {
            networkObserverRegistered.set(false)
            return
        }
        runCatching {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(req, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val ctx = appContextRef ?: return
                    mainHandler.post {
                        unconfiguredPlacements.clear()
                        if (!UnityAds.isInitialized) {
                            initStarted.set(false)
                            initialize(ctx)
                        } else {
                            if (!isInterstitialLoaded) preloadInterstitial()
                            if (!isRewardedLoaded) preloadRewarded()
                        }
                    }
                }
            })
        }.onFailure {
            networkObserverRegistered.set(false)
        }
    }

    private fun isNetworkConnected(context: Context?): Boolean {
        val ctx = context ?: appContextRef ?: return true
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun isMissingPlacementError(
        error: UnityAds.UnityAdsLoadError?,
        message: String?
    ): Boolean {
        if (error == UnityAds.UnityAdsLoadError.INVALID_ARGUMENT) return true
        val lower = message.orEmpty().lowercase()
        return lower.contains("no placement configured") || lower.contains("placement not found")
    }

    private fun cacheKeyFor(placementId: String): String =
        "unconfigured_${UNITY_ANDROID_GAME_ID}_$placementId"

    private fun isPlacementKnownUnconfigured(context: Context?, placementId: String): Boolean {
        if (unconfiguredPlacements.contains(placementId)) return true
        val ctx = context ?: appContextRef ?: return false
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val recordedAtMs = prefs.getLong(cacheKeyFor(placementId), 0L)
        if (recordedAtMs <= 0L) return false
        val ageMs = System.currentTimeMillis() - recordedAtMs
        return if (ageMs in 0L until UNCONFIGURED_PLACEMENT_TTL_MS) {
            unconfiguredPlacements.add(placementId)
            true
        } else {
            prefs.edit().remove(cacheKeyFor(placementId)).apply()
            false
        }
    }

    private fun markPlacementUnconfigured(context: Context?, placementId: String) {
        unconfiguredPlacements.add(placementId)
        val ctx = context ?: appContextRef ?: return
        runCatching {
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(cacheKeyFor(placementId), System.currentTimeMillis())
                .apply()
        }
    }

    private fun clearPlacementUnconfigured(context: Context?, placementId: String) {
        unconfiguredPlacements.remove(placementId)
        val ctx = context ?: appContextRef ?: return
        runCatching {
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(cacheKeyFor(placementId))
                .apply()
        }
    }

    fun preloadInterstitial() {
        if (!UnityAds.isInitialized || isVipAdFree || !isNetworkConnected(null)) return
        if (isPlacementKnownUnconfigured(null, PLACEMENT_INTERSTITIAL)) return
        runCatching {
            UnityAds.load(
                PLACEMENT_INTERSTITIAL,
                UnityAdsLoadOptions(),
                object : IUnityAdsLoadListener {
                    override fun onUnityAdsAdLoaded(placementId: String?) {
                        isInterstitialLoaded = true
                        unconfiguredPlacements.remove(PLACEMENT_INTERSTITIAL)
                        _state.update { it.copy(isInterstitialReady = true) }
                    }

                    override fun onUnityAdsFailedToLoad(
                        placementId: String?,
                        error: UnityAds.UnityAdsLoadError?,
                        message: String?
                    ) {
                        isInterstitialLoaded = false
                        _state.update { it.copy(isInterstitialReady = false) }
                        if (isMissingPlacementError(error, message) && isNetworkConnected(null)) {
                            markPlacementUnconfigured(null, PLACEMENT_INTERSTITIAL)
                        }
                        Log.i(TAG, "Interstitial unavailable ($error): $message")
                    }
                }
            )
        }
    }

    fun preloadRewarded() {
        if (!UnityAds.isInitialized || !isNetworkConnected(null)) return
        if (isRewardedLoaded || isPlacementKnownUnconfigured(null, PLACEMENT_REWARDED)) return
        if (!preloadRewardedInFlight.compareAndSet(false, true)) return

        _state.update { it.copy(isLoadingRewarded = true) }
        val settled = AtomicBoolean(false)
        preloadRewardedTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        val timeoutRunnable = Runnable {
            if (settled.compareAndSet(false, true)) {
                preloadRewardedInFlight.set(false)
                _state.update { it.copy(isLoadingRewarded = false) }
            }
        }
        preloadRewardedTimeoutRunnable = timeoutRunnable
        mainHandler.postDelayed(timeoutRunnable, REWARDED_LOAD_TIMEOUT_MS)

        runCatching {
            UnityAds.load(
                PLACEMENT_REWARDED,
                UnityAdsLoadOptions(),
                object : IUnityAdsLoadListener {
                    override fun onUnityAdsAdLoaded(placementId: String?) {
                        mainHandler.removeCallbacks(timeoutRunnable)
                        settled.set(true)
                        preloadRewardedInFlight.set(false)
                        isRewardedLoaded = true
                        unconfiguredPlacements.remove(PLACEMENT_REWARDED)
                        _state.update {
                            it.copy(
                                isRewardedReady = true,
                                isLoadingRewarded = false,
                                canRetryRewarded = false,
                                rewardedStatusMessage = null
                            )
                        }
                    }

                    override fun onUnityAdsFailedToLoad(
                        placementId: String?,
                        error: UnityAds.UnityAdsLoadError?,
                        message: String?
                    ) {
                        mainHandler.removeCallbacks(timeoutRunnable)
                        settled.set(true)
                        preloadRewardedInFlight.set(false)
                        isRewardedLoaded = false
                        _state.update { it.copy(isRewardedReady = false, isLoadingRewarded = false) }
                        if (isMissingPlacementError(error, message) && isNetworkConnected(null)) {
                            markPlacementUnconfigured(null, PLACEMENT_REWARDED)
                        }
                        Log.i(TAG, "Rewarded ad unavailable ($error): $message")
                    }
                }
            )
        }.onFailure {
            mainHandler.removeCallbacks(timeoutRunnable)
            settled.set(true)
            preloadRewardedInFlight.set(false)
            _state.update { it.copy(isLoadingRewarded = false) }
        }
    }

    /**
     * Smoothly displays the Unity Interstitial Ad ("BP_Interstitial_Android") after a match ends
     * (Checkmate/Draw) before returning to the home/lobby screen.
     * Falls back seamlessly to AdMob interstitial if Unity placement is unconfigured or unavailable.
     * Always invokes [onComplete] on the main thread so navigation is never blocked.
     */
    fun showPostMatchInterstitial(
        activity: Activity?,
        onComplete: () -> Unit
    ) {
        val finishedOnce = AtomicBoolean(false)
        fun completeSafely() {
            if (finishedOnce.compareAndSet(false, true)) {
                mainHandler.post { onComplete() }
            }
        }

        fun fallbackToAdMobOrComplete() {
            if (!finishedOnce.compareAndSet(false, true)) return
            AdManager.showPostMatchInterstitialIfReady(activity) {
                mainHandler.post { onComplete() }
            }
        }

        if (isVipAdFree || activity == null || activity.isFinishing || activity.isDestroyed) {
            completeSafely()
            return
        }

        if (!UnityAds.isInitialized || isPlacementKnownUnconfigured(activity, PLACEMENT_INTERSTITIAL)) {
            if (!UnityAds.isInitialized) {
                initialize(activity.applicationContext)
            }
            fallbackToAdMobOrComplete()
            return
        }

        if (isInterstitialLoaded) {
            presentLoadedInterstitial(activity, ::completeSafely, ::fallbackToAdMobOrComplete)
            return
        }

        // Load on-demand with a short timeout so navigation back to Home is never stalled
        val loadResolved = AtomicBoolean(false)
        val timeoutRunnable = Runnable {
            if (loadResolved.compareAndSet(false, true)) {
                fallbackToAdMobOrComplete()
            }
        }
        mainHandler.postDelayed(timeoutRunnable, INTERSTITIAL_LOAD_TIMEOUT_MS)

        runCatching {
            UnityAds.load(
                PLACEMENT_INTERSTITIAL,
                UnityAdsLoadOptions(),
                object : IUnityAdsLoadListener {
                    override fun onUnityAdsAdLoaded(placementId: String?) {
                        mainHandler.removeCallbacks(timeoutRunnable)
                        isInterstitialLoaded = true
                        _state.update { it.copy(isInterstitialReady = true) }
                        if (loadResolved.compareAndSet(false, true)) {
                            presentLoadedInterstitial(
                                activity,
                                ::completeSafely,
                                ::fallbackToAdMobOrComplete
                            )
                        }
                    }

                    override fun onUnityAdsFailedToLoad(
                        placementId: String?,
                        error: UnityAds.UnityAdsLoadError?,
                        message: String?
                    ) {
                        mainHandler.removeCallbacks(timeoutRunnable)
                        isInterstitialLoaded = false
                        _state.update { it.copy(isInterstitialReady = false) }
                        if (isMissingPlacementError(error, message)) {
                            markPlacementUnconfigured(activity, PLACEMENT_INTERSTITIAL)
                        }
                        Log.i(TAG, "Post-match interstitial unavailable ($error), using AdMob fallback.")
                        if (loadResolved.compareAndSet(false, true)) {
                            fallbackToAdMobOrComplete()
                        }
                    }
                }
            )
        }.onFailure { error ->
            mainHandler.removeCallbacks(timeoutRunnable)
            Log.w(TAG, "UnityAds.load interstitial threw: ${error.message}")
            if (loadResolved.compareAndSet(false, true)) {
                fallbackToAdMobOrComplete()
            }
        }
    }

    private fun presentLoadedInterstitial(
        activity: Activity,
        completeSafely: () -> Unit,
        fallbackToAdMobOrComplete: () -> Unit
    ) {
        if (activity.isFinishing || activity.isDestroyed) {
            completeSafely()
            return
        }

        isInterstitialLoaded = false
        _state.update { it.copy(isInterstitialReady = false, isShowingAd = true) }

        mainHandler.post {
            runCatching {
                UnityAds.show(
                    activity,
                    PLACEMENT_INTERSTITIAL,
                    UnityAdsShowOptions(),
                    object : IUnityAdsShowListener {
                        override fun onUnityAdsShowFailure(
                            placementId: String?,
                            error: UnityAds.UnityAdsShowError?,
                            message: String?
                        ) {
                            Log.w(TAG, "Interstitial show failure ($error): $message")
                            _state.update { it.copy(isShowingAd = false) }
                            fallbackToAdMobOrComplete()
                        }

                        override fun onUnityAdsShowStart(placementId: String?) = Unit

                        override fun onUnityAdsShowClick(placementId: String?) = Unit

                        override fun onUnityAdsShowComplete(
                            placementId: String?,
                            state: UnityAds.UnityAdsShowCompletionState?
                        ) {
                            _state.update { it.copy(isShowingAd = false) }
                            preloadInterstitial()
                            completeSafely()
                        }
                    }
                )
            }.onFailure { error ->
                Log.w(TAG, "UnityAds.show interstitial threw: ${error.message}")
                _state.update { it.copy(isShowingAd = false) }
                fallbackToAdMobOrComplete()
            }
        }
    }

    /**
     * Explicit retry entry point that clears any stale loading/unconfigured cache and
     * re-attempts Unity Ads initialization + rewarded ad loading cleanly.
     */
    fun retryRewardedCoinsAd(
        activity: Activity?,
        onRewardEarned: (coins: Int) -> Unit,
        onStatusMessage: (String) -> Unit
    ) {
        if (!_state.value.isShowingAd) {
            preloadRewardedInFlight.set(false)
            _state.update {
                it.copy(
                    isLoadingRewarded = false,
                    canRetryRewarded = false,
                    rewardedStatusMessage = null
                )
            }
        }
        clearPlacementUnconfigured(activity, PLACEMENT_REWARDED)
        showRewardedCoinsAd(activity, onRewardEarned, onStatusMessage)
    }

    /**
     * Displays the Unity Rewarded Ad ("BP_Rewarded_Android") and invokes [onRewardEarned]
     * ONLY when the user watches the ad to completion (`UnityAdsShowCompletionState.COMPLETED`).
     */
    fun showRewardedCoinsAd(
        activity: Activity?,
        onRewardEarned: (coins: Int) -> Unit,
        onStatusMessage: (String) -> Unit
    ) {
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            val msg = "Unable to open ad right now. Tap Retry to try again."
            _state.update { it.copy(rewardedStatusMessage = msg, canRetryRewarded = true) }
            onStatusMessage(msg)
            return
        }

        if (!isNetworkConnected(activity)) {
            val msg = "No internet connection. Connect to Wi-Fi or mobile data and tap Retry."
            _state.update { it.copy(rewardedStatusMessage = msg, canRetryRewarded = true) }
            onStatusMessage(msg)
            return
        }

        if (_state.value.isShowingAd) {
            return
        }

        // Clear any stale 6-hour placement lock when the player explicitly taps Watch Ad / Retry
        clearPlacementUnconfigured(activity, PLACEMENT_REWARDED)

        if (_state.value.isLoadingRewarded && preloadRewardedInFlight.get()) {
            // Cancel background preload wait so active user tap resolves cleanly
            preloadRewardedTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
            preloadRewardedInFlight.set(false)
            _state.update { it.copy(isLoadingRewarded = false) }
        } else if (_state.value.isLoadingRewarded) {
            return
        }

        if (!UnityAds.isInitialized) {
            pendingRewardedRequest = PendingRewardedRequest(
                activityRef = WeakReference(activity),
                onRewardEarned = onRewardEarned,
                onStatusMessage = onStatusMessage
            )
            val connectingMsg = "Connecting to Unity Ads..."
            _state.update {
                it.copy(
                    isLoadingRewarded = true,
                    canRetryRewarded = false,
                    rewardedStatusMessage = connectingMsg
                )
            }
            onStatusMessage(connectingMsg)

            pendingInitTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
            val timeoutRunnable = Runnable {
                val timedOutReq = pendingRewardedRequest
                if (timedOutReq != null && !UnityAds.isInitialized) {
                    pendingRewardedRequest = null
                    isInitializing.set(false)
                    initStarted.set(false)
                    val msg = "Unity Ads is unavailable right now. Check your connection and tap Retry."
                    _state.update {
                        it.copy(
                            isLoadingRewarded = false,
                            canRetryRewarded = true,
                            rewardedStatusMessage = msg
                        )
                    }
                    timedOutReq.onStatusMessage(msg)
                }
            }
            pendingInitTimeoutRunnable = timeoutRunnable
            mainHandler.postDelayed(timeoutRunnable, INIT_WAIT_TIMEOUT_MS)

            if (!isInitializing.get()) {
                initStarted.set(false)
                initialize(activity.applicationContext)
            }
            return
        }

        loadAndShowRewardedAd(activity, onRewardEarned, onStatusMessage)
    }

    private fun loadAndShowRewardedAd(
        activity: Activity,
        onRewardEarned: (coins: Int) -> Unit,
        onStatusMessage: (String) -> Unit
    ) {
        if (activity.isFinishing || activity.isDestroyed) {
            val msg = "Unable to open ad right now. Tap Retry to try again."
            _state.update {
                it.copy(
                    isLoadingRewarded = false,
                    canRetryRewarded = true,
                    rewardedStatusMessage = msg
                )
            }
            onStatusMessage(msg)
            return
        }

        if (isRewardedLoaded) {
            _state.update {
                it.copy(
                    isLoadingRewarded = false,
                    canRetryRewarded = false,
                    rewardedStatusMessage = null
                )
            }
            presentLoadedRewardedAd(activity, onRewardEarned, onStatusMessage)
            return
        }

        val loadingMsg = "Loading rewarded video..."
        _state.update {
            it.copy(
                isLoadingRewarded = true,
                canRetryRewarded = false,
                rewardedStatusMessage = loadingMsg
            )
        }
        onStatusMessage(loadingMsg)

        val loadSettled = AtomicBoolean(false)
        val loadTimeoutRunnable = Runnable {
            if (loadSettled.compareAndSet(false, true)) {
                val msg = "No rewarded video filled right now. Tap Retry to check again."
                _state.update {
                    it.copy(
                        isLoadingRewarded = false,
                        canRetryRewarded = true,
                        rewardedStatusMessage = msg
                    )
                }
                onStatusMessage(msg)
            }
        }
        mainHandler.postDelayed(loadTimeoutRunnable, REWARDED_LOAD_TIMEOUT_MS)

        runCatching {
            UnityAds.load(
                PLACEMENT_REWARDED,
                UnityAdsLoadOptions(),
                object : IUnityAdsLoadListener {
                    override fun onUnityAdsAdLoaded(placementId: String?) {
                        mainHandler.removeCallbacks(loadTimeoutRunnable)
                        isRewardedLoaded = true
                        _state.update {
                            it.copy(
                                isRewardedReady = true,
                                isLoadingRewarded = false,
                                canRetryRewarded = false,
                                rewardedStatusMessage = null
                            )
                        }
                        if (loadSettled.compareAndSet(false, true)) {
                            presentLoadedRewardedAd(activity, onRewardEarned, onStatusMessage)
                        }
                    }

                    override fun onUnityAdsFailedToLoad(
                        placementId: String?,
                        error: UnityAds.UnityAdsLoadError?,
                        message: String?
                    ) {
                        mainHandler.removeCallbacks(loadTimeoutRunnable)
                        isRewardedLoaded = false
                        val missingPlacement = isMissingPlacementError(error, message)
                        val friendlyMsg = if (missingPlacement) {
                            "Rewarded ad placement ($PLACEMENT_REWARDED) has no fill or is still syncing for Game ID $UNITY_ANDROID_GAME_ID. Tap Retry in a moment, or earn coins in Daily Puzzles (+25) & Learn Chess (+50)."
                        } else {
                            "No rewarded video available right now (no ad fill). Tap Retry in a moment."
                        }
                        _state.update {
                            it.copy(
                                isRewardedReady = false,
                                isLoadingRewarded = false,
                                canRetryRewarded = true,
                                rewardedStatusMessage = friendlyMsg
                            )
                        }
                        Log.i(TAG, "Rewarded ad unavailable ($error): $message")
                        if (loadSettled.compareAndSet(false, true)) {
                            mainHandler.post { onStatusMessage(friendlyMsg) }
                        }
                    }
                }
            )
        }.onFailure { error ->
            mainHandler.removeCallbacks(loadTimeoutRunnable)
            val msg = "Could not load rewarded ad right now. Check your internet connection and tap Retry."
            _state.update {
                it.copy(
                    isLoadingRewarded = false,
                    canRetryRewarded = true,
                    rewardedStatusMessage = msg
                )
            }
            Log.i(TAG, "Rewarded ad load unavailable: ${error.message}")
            if (loadSettled.compareAndSet(false, true)) {
                mainHandler.post { onStatusMessage(msg) }
            }
        }
    }

    private fun presentLoadedRewardedAd(
        activity: Activity,
        onRewardEarned: (coins: Int) -> Unit,
        onStatusMessage: (String) -> Unit
    ) {
        if (activity.isFinishing || activity.isDestroyed) {
            val msg = "Unable to display rewarded ad right now. Tap Retry."
            _state.update { it.copy(canRetryRewarded = true, rewardedStatusMessage = msg) }
            onStatusMessage(msg)
            return
        }

        isRewardedLoaded = false
        _state.update {
            it.copy(
                isRewardedReady = false,
                isShowingAd = true,
                canRetryRewarded = false,
                rewardedStatusMessage = null
            )
        }

        mainHandler.post {
            runCatching {
                UnityAds.show(
                    activity,
                    PLACEMENT_REWARDED,
                    UnityAdsShowOptions(),
                    object : IUnityAdsShowListener {
                        override fun onUnityAdsShowFailure(
                            placementId: String?,
                            error: UnityAds.UnityAdsShowError?,
                            message: String?
                        ) {
                            Log.w(TAG, "Rewarded show failure ($error): $message")
                            val msg = "Ad could not be shown. Tap Retry to try again."
                            _state.update {
                                it.copy(
                                    isShowingAd = false,
                                    canRetryRewarded = true,
                                    rewardedStatusMessage = msg
                                )
                            }
                            mainHandler.post { onStatusMessage(msg) }
                        }

                        override fun onUnityAdsShowStart(placementId: String?) = Unit

                        override fun onUnityAdsShowClick(placementId: String?) = Unit

                        override fun onUnityAdsShowComplete(
                            placementId: String?,
                            state: UnityAds.UnityAdsShowCompletionState?
                        ) {
                            val completed = state == UnityAds.UnityAdsShowCompletionState.COMPLETED
                            val msg = if (completed) {
                                "+$REWARDED_COINS_AMOUNT Royal Coins credited to your balance!"
                            } else {
                                "Watch the full ad to earn +$REWARDED_COINS_AMOUNT Royal Coins."
                            }
                            _state.update {
                                it.copy(
                                    isShowingAd = false,
                                    canRetryRewarded = !completed,
                                    rewardedStatusMessage = msg
                                )
                            }
                            preloadRewarded()
                            mainHandler.post {
                                if (completed) {
                                    onRewardEarned(REWARDED_COINS_AMOUNT)
                                }
                                onStatusMessage(msg)
                            }
                        }
                    }
                )
            }.onFailure { error ->
                Log.w(TAG, "UnityAds.show rewarded threw: ${error.message}")
                val msg = "Unable to display rewarded ad right now. Tap Retry."
                _state.update {
                    it.copy(
                        isShowingAd = false,
                        canRetryRewarded = true,
                        rewardedStatusMessage = msg
                    )
                }
                mainHandler.post { onStatusMessage(msg) }
            }
        }
    }
}

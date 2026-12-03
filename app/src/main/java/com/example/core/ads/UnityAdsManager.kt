package com.example.core.ads

import android.app.Activity
import android.content.Context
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean

@Immutable
data class UnityAdsUiState(
    val isInitialized: Boolean = false,
    val isInterstitialReady: Boolean = false,
    val isRewardedReady: Boolean = false,
    val isLoadingRewarded: Boolean = false,
    val isShowingAd: Boolean = false
)

/**
 * Native Android Unity Ads SDK manager for Royal Chess v1.1.
 *
 * - Android Game ID: "800484667"
 * - Post-match Interstitial placement: "Interstitial_Android" (loaded lazily on demand and
 *   shown smoothly after Checkmate/Draw before returning to Home/Lobby; gracefully falls back
 *   to AdMob if Unity placement is unconfigured, and skipped if Royal VIP Pass is active).
 * - Rewarded Video placement: "Rewarded_Android" ("Watch Ad for +50 Royal Coins" in Shop & Profile,
 *   crediting +50 Royal Coins ONLY when `UnityAdsShowCompletionState.COMPLETED` is received).
 */
object UnityAdsManager {
    private const val TAG = "RoyalChessUnityAds"

    const val UNITY_ANDROID_GAME_ID = "800484667"
    const val PLACEMENT_INTERSTITIAL = "Interstitial_Android"
    const val PLACEMENT_REWARDED = "Rewarded_Android"
    const val REWARDED_COINS_AMOUNT = 50
    private const val TEST_MODE = false
    private const val INTERSTITIAL_LOAD_TIMEOUT_MS = 1_600L

    private val mainHandler = Handler(Looper.getMainLooper())
    private val initStarted = AtomicBoolean(false)
    private val unconfiguredPlacements = Collections.synchronizedSet(mutableSetOf<String>())

    @Volatile
    private var isVipAdFree: Boolean = false
    @Volatile
    private var isInterstitialLoaded: Boolean = false
    @Volatile
    private var isRewardedLoaded: Boolean = false

    private val _state = MutableStateFlow(UnityAdsUiState())
    val state: StateFlow<UnityAdsUiState> = _state.asStateFlow()

    fun setVipAdFree(vipActive: Boolean) {
        isVipAdFree = vipActive
    }

    fun initialize(context: Context) {
        if (!initStarted.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        runCatching {
            UnityAds.initialize(
                appContext,
                UNITY_ANDROID_GAME_ID,
                TEST_MODE,
                object : IUnityAdsInitializationListener {
                    override fun onInitializationComplete() {
                        Log.i(TAG, "Unity Ads initialized (Game ID $UNITY_ANDROID_GAME_ID)")
                        _state.update { it.copy(isInitialized = true) }
                    }

                    override fun onInitializationFailed(
                        error: UnityAds.UnityAdsInitializationError?,
                        message: String?
                    ) {
                        Log.w(TAG, "Unity Ads init failed ($error): $message")
                        initStarted.set(false)
                    }
                }
            )
        }.onFailure { error ->
            Log.w(TAG, "Unity Ads initialize threw: ${error.message}")
            initStarted.set(false)
        }
    }

    private fun isMissingPlacementError(
        error: UnityAds.UnityAdsLoadError?,
        message: String?
    ): Boolean {
        if (error == UnityAds.UnityAdsLoadError.INVALID_ARGUMENT) return true
        val lower = message.orEmpty().lowercase()
        return lower.contains("no placement configured") || lower.contains("placement not found")
    }

    fun preloadInterstitial() {
        if (!UnityAds.isInitialized || isVipAdFree) return
        if (unconfiguredPlacements.contains(PLACEMENT_INTERSTITIAL)) return
        runCatching {
            UnityAds.load(
                PLACEMENT_INTERSTITIAL,
                UnityAdsLoadOptions(),
                object : IUnityAdsLoadListener {
                    override fun onUnityAdsAdLoaded(placementId: String?) {
                        isInterstitialLoaded = true
                        _state.update { it.copy(isInterstitialReady = true) }
                    }

                    override fun onUnityAdsFailedToLoad(
                        placementId: String?,
                        error: UnityAds.UnityAdsLoadError?,
                        message: String?
                    ) {
                        isInterstitialLoaded = false
                        _state.update { it.copy(isInterstitialReady = false) }
                        if (isMissingPlacementError(error, message)) {
                            unconfiguredPlacements.add(PLACEMENT_INTERSTITIAL)
                        }
                        Log.d(TAG, "Interstitial failed to load ($error): $message")
                    }
                }
            )
        }
    }

    fun preloadRewarded() {
        if (!UnityAds.isInitialized) return
        if (unconfiguredPlacements.contains(PLACEMENT_REWARDED)) return
        _state.update { it.copy(isLoadingRewarded = true) }
        runCatching {
            UnityAds.load(
                PLACEMENT_REWARDED,
                UnityAdsLoadOptions(),
                object : IUnityAdsLoadListener {
                    override fun onUnityAdsAdLoaded(placementId: String?) {
                        isRewardedLoaded = true
                        _state.update { it.copy(isRewardedReady = true, isLoadingRewarded = false) }
                    }

                    override fun onUnityAdsFailedToLoad(
                        placementId: String?,
                        error: UnityAds.UnityAdsLoadError?,
                        message: String?
                    ) {
                        isRewardedLoaded = false
                        _state.update { it.copy(isRewardedReady = false, isLoadingRewarded = false) }
                        if (isMissingPlacementError(error, message)) {
                            unconfiguredPlacements.add(PLACEMENT_REWARDED)
                        }
                        Log.d(TAG, "Rewarded ad failed to load ($error): $message")
                    }
                }
            )
        }.onFailure {
            _state.update { it.copy(isLoadingRewarded = false) }
        }
    }

    /**
     * Smoothly displays the Unity Interstitial Ad ("Interstitial_Android") after a match ends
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

        if (!UnityAds.isInitialized || unconfiguredPlacements.contains(PLACEMENT_INTERSTITIAL)) {
            if (!UnityAds.isInitialized) {
                initialize(activity.applicationContext)
            }
            fallbackToAdMobOrComplete()
            return
        }

        if (isInterstitialLoaded) {
            presentLoadedInterstitial(activity, ::completeSafely)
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
                            presentLoadedInterstitial(activity, ::completeSafely)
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
                            unconfiguredPlacements.add(PLACEMENT_INTERSTITIAL)
                        }
                        Log.d(TAG, "Post-match interstitial load failed ($error): $message")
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
        completeSafely: () -> Unit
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
                            completeSafely()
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
                completeSafely()
            }
        }
    }

    /**
     * Displays the Unity Rewarded Ad ("Rewarded_Android") and invokes [onRewardEarned]
     * ONLY when the user watches the ad to completion (`UnityAdsShowCompletionState.COMPLETED`).
     */
    fun showRewardedCoinsAd(
        activity: Activity?,
        onRewardEarned: (coins: Int) -> Unit,
        onStatusMessage: (String) -> Unit
    ) {
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            onStatusMessage("Unable to open ad right now. Please try again.")
            return
        }

        if (!UnityAds.isInitialized) {
            initialize(activity.applicationContext)
            onStatusMessage("Initializing Unity Ads... Please tap again in a moment.")
            return
        }

        if (unconfiguredPlacements.contains(PLACEMENT_REWARDED)) {
            onStatusMessage("Rewarded ad placement '$PLACEMENT_REWARDED' is not configured yet in Unity Ads Dashboard.")
            return
        }

        if (isRewardedLoaded) {
            presentLoadedRewardedAd(activity, onRewardEarned, onStatusMessage)
            return
        }

        // Load on-demand right now and show immediately if ready
        _state.update { it.copy(isLoadingRewarded = true) }
        onStatusMessage("Loading rewarded ad...")
        runCatching {
            UnityAds.load(
                PLACEMENT_REWARDED,
                UnityAdsLoadOptions(),
                object : IUnityAdsLoadListener {
                    override fun onUnityAdsAdLoaded(placementId: String?) {
                        isRewardedLoaded = true
                        _state.update { it.copy(isRewardedReady = true, isLoadingRewarded = false) }
                        presentLoadedRewardedAd(activity, onRewardEarned, onStatusMessage)
                    }

                    override fun onUnityAdsFailedToLoad(
                        placementId: String?,
                        error: UnityAds.UnityAdsLoadError?,
                        message: String?
                    ) {
                        isRewardedLoaded = false
                        _state.update { it.copy(isRewardedReady = false, isLoadingRewarded = false) }
                        val missingPlacement = isMissingPlacementError(error, message)
                        if (missingPlacement) {
                            unconfiguredPlacements.add(PLACEMENT_REWARDED)
                        }
                        Log.w(TAG, "Rewarded ad on-demand load failed ($error): $message")
                        mainHandler.post {
                            if (missingPlacement) {
                                onStatusMessage(
                                    "Rewarded ad placement '$PLACEMENT_REWARDED' is not active in Unity Ads Dashboard for Game ID $UNITY_ANDROID_GAME_ID."
                                )
                            } else {
                                onStatusMessage("No rewarded ad available right now. Please try again shortly.")
                            }
                        }
                    }
                }
            )
        }.onFailure { error ->
            _state.update { it.copy(isLoadingRewarded = false) }
            Log.w(TAG, "Rewarded ad load threw: ${error.message}")
            mainHandler.post {
                onStatusMessage("Could not load rewarded ad. Please check your connection.")
            }
        }
    }

    private fun presentLoadedRewardedAd(
        activity: Activity,
        onRewardEarned: (coins: Int) -> Unit,
        onStatusMessage: (String) -> Unit
    ) {
        if (activity.isFinishing || activity.isDestroyed) {
            onStatusMessage("Unable to display rewarded ad right now.")
            return
        }

        isRewardedLoaded = false
        _state.update { it.copy(isRewardedReady = false, isShowingAd = true) }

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
                            _state.update { it.copy(isShowingAd = false) }
                            mainHandler.post {
                                onStatusMessage("Ad could not be shown. No coins were credited.")
                            }
                        }

                        override fun onUnityAdsShowStart(placementId: String?) = Unit

                        override fun onUnityAdsShowClick(placementId: String?) = Unit

                        override fun onUnityAdsShowComplete(
                            placementId: String?,
                            state: UnityAds.UnityAdsShowCompletionState?
                        ) {
                            _state.update { it.copy(isShowingAd = false) }
                            preloadRewarded()
                            mainHandler.post {
                                if (state == UnityAds.UnityAdsShowCompletionState.COMPLETED) {
                                    onRewardEarned(REWARDED_COINS_AMOUNT)
                                    onStatusMessage("+$REWARDED_COINS_AMOUNT Royal Coins credited to your balance!")
                                } else {
                                    onStatusMessage("Watch the full ad to earn +$REWARDED_COINS_AMOUNT Royal Coins.")
                                }
                            }
                        }
                    }
                )
            }.onFailure { error ->
                Log.w(TAG, "UnityAds.show rewarded threw: ${error.message}")
                _state.update { it.copy(isShowingAd = false) }
                mainHandler.post {
                    onStatusMessage("Unable to display rewarded ad right now.")
                }
            }
        }
    }
}

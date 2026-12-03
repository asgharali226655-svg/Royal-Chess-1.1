package com.example.core.ads

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Manages Google Mobile Ads SDK initialization, preloading, and frequency-capped
 * post-match interstitial display with safe fallback handling.
 */
object AdManager {

    private const val TAG = "RoyalChessAds"

    private val initialized = AtomicBoolean(false)
    private val isLoadingInterstitial = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var postMatchInterstitial: InterstitialAd? = null

    @Volatile
    var isVipAdFree: Boolean = false
        private set

    private var completedMatchesSinceLastAd: Int = 0
    private var lastInterstitialShownElapsedMs: Long = 0L

    private val _isSdkReady = MutableStateFlow(false)
    val isSdkReady: StateFlow<Boolean> = _isSdkReady.asStateFlow()

    fun setVipAdFree(adFree: Boolean) {
        isVipAdFree = adFree
        if (adFree) {
            postMatchInterstitial = null
        }
    }

    /**
     * Initializes Google Mobile Ads cleanly once on app startup and begins preloading
     * the post-match interstitial ad. Safe to call multiple times.
     */
    fun initialize(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        try {
            MobileAds.initialize(appContext) {
                _isSdkReady.value = true
                Log.d(TAG, "MobileAds SDK initialized.")
                preloadPostMatchInterstitial(appContext)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "MobileAds initialization unavailable on this device: ${t.message}")
            initialized.set(false)
        }
    }

    /**
     * Preloads the post-match interstitial so it can be displayed smoothly when eligible.
     */
    fun preloadPostMatchInterstitial(context: Context) {
        if (isVipAdFree) return
        val appContext = context.applicationContext
        if (postMatchInterstitial != null || !isLoadingInterstitial.compareAndSet(false, true)) {
            return
        }
        mainHandler.post {
            if (isVipAdFree) {
                isLoadingInterstitial.set(false)
                return@post
            }
            try {
                val request = AdRequest.Builder().build()
                InterstitialAd.load(
                    appContext,
                    AdConfig.INTERSTITIAL_POST_MATCH_AD_UNIT_ID,
                    request,
                    object : InterstitialAdLoadCallback() {
                        override fun onAdLoaded(ad: InterstitialAd) {
                            postMatchInterstitial = if (isVipAdFree) null else ad
                            isLoadingInterstitial.set(false)
                            Log.d(TAG, "Post-match interstitial preloaded.")
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            postMatchInterstitial = null
                            isLoadingInterstitial.set(false)
                            Log.d(TAG, "Post-match interstitial failed to load: ${error.message}")
                        }
                    }
                )
            } catch (t: Throwable) {
                isLoadingInterstitial.set(false)
                Log.w(TAG, "Failed to request interstitial ad: ${t.message}")
            }
        }
    }

    /**
     * Records a completed chess match and displays a post-match interstitial ONLY if:
     * 1. At least [AdConfig.INTERSTITIAL_MATCH_FREQUENCY] matches have finished since the last ad.
     * 2. At least [AdConfig.INTERSTITIAL_MIN_COOLDOWN_MS] has elapsed since the last ad impression.
     * 3. A valid Activity is active and an interstitial ad is preloaded.
     */
    fun onMatchCompleted(activity: Activity?) {
        if (isVipAdFree) return
        if (activity == null || activity.isFinishing || activity.isDestroyed) return

        completedMatchesSinceLastAd += 1
        val now = SystemClock.elapsedRealtime()
        val cooldownSatisfied = lastInterstitialShownElapsedMs == 0L ||
            (now - lastInterstitialShownElapsedMs) >= AdConfig.INTERSTITIAL_MIN_COOLDOWN_MS

        if (completedMatchesSinceLastAd < AdConfig.INTERSTITIAL_MATCH_FREQUENCY || !cooldownSatisfied) {
            preloadPostMatchInterstitial(activity)
            return
        }

        val ad = postMatchInterstitial
        if (ad == null) {
            preloadPostMatchInterstitial(activity)
            return
        }

        val appContext = activity.applicationContext
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                postMatchInterstitial = null
                completedMatchesSinceLastAd = 0
                lastInterstitialShownElapsedMs = SystemClock.elapsedRealtime()
                Log.d(TAG, "Post-match interstitial shown.")
            }

            override fun onAdDismissedFullScreenContent() {
                preloadPostMatchInterstitial(appContext)
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                postMatchInterstitial = null
                Log.d(TAG, "Post-match interstitial failed to show: ${adError.message}")
                preloadPostMatchInterstitial(appContext)
            }
        }

        try {
            ad.show(activity)
        } catch (t: Throwable) {
            postMatchInterstitial = null
            Log.w(TAG, "Could not show interstitial ad: ${t.message}")
            preloadPostMatchInterstitial(appContext)
        }
    }

    /**
     * Fallback post-match interstitial display that guarantees [onComplete] runs on the main thread
     * whether the AdMob interstitial is shown, dismissed, skipped (VIP/cooldown), or unavailable.
     */
    fun showPostMatchInterstitialIfReady(
        activity: Activity?,
        onComplete: () -> Unit
    ) {
        val finishedOnce = AtomicBoolean(false)
        fun completeSafely() {
            if (finishedOnce.compareAndSet(false, true)) {
                mainHandler.post { onComplete() }
            }
        }

        if (isVipAdFree || activity == null || activity.isFinishing || activity.isDestroyed) {
            completeSafely()
            return
        }

        completedMatchesSinceLastAd += 1
        val now = SystemClock.elapsedRealtime()
        val cooldownSatisfied = lastInterstitialShownElapsedMs == 0L ||
            (now - lastInterstitialShownElapsedMs) >= AdConfig.INTERSTITIAL_MIN_COOLDOWN_MS

        if (completedMatchesSinceLastAd < AdConfig.INTERSTITIAL_MATCH_FREQUENCY || !cooldownSatisfied) {
            preloadPostMatchInterstitial(activity)
            completeSafely()
            return
        }

        val ad = postMatchInterstitial
        if (ad == null) {
            preloadPostMatchInterstitial(activity)
            completeSafely()
            return
        }

        val appContext = activity.applicationContext
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                postMatchInterstitial = null
                completedMatchesSinceLastAd = 0
                lastInterstitialShownElapsedMs = SystemClock.elapsedRealtime()
                Log.d(TAG, "Fallback AdMob post-match interstitial shown.")
            }

            override fun onAdDismissedFullScreenContent() {
                preloadPostMatchInterstitial(appContext)
                completeSafely()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                postMatchInterstitial = null
                Log.d(TAG, "Fallback AdMob post-match interstitial failed to show: ${adError.message}")
                preloadPostMatchInterstitial(appContext)
                completeSafely()
            }
        }

        mainHandler.post {
            try {
                ad.show(activity)
            } catch (t: Throwable) {
                postMatchInterstitial = null
                Log.w(TAG, "Could not show fallback AdMob interstitial: ${t.message}")
                preloadPostMatchInterstitial(appContext)
                completeSafely()
            }
        }
    }
}

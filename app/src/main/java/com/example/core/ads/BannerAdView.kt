package com.example.core.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.RoyalChessThemeTokens
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.unity3d.ads.UnityAds
import com.unity3d.services.banners.BannerErrorInfo
import com.unity3d.services.banners.BannerView
import com.unity3d.services.banners.UnityBannerSize

/**
 * Reusable, layout-safe Banner Ad container supporting Unity Ads ([UnityAdsManager.PLACEMENT_BANNER]
 * = "BP_Banner_Android" on Game ID "800484667") with seamless Google AdMob fallback.
 *
 * Remains completely hidden (`View.GONE` / `0.dp` height with no visible chrome) when Royal VIP Pass
 * is active or until an actual banner fills cleanly, and cleans up native banner views on disposal.
 */
@Composable
fun RoyalBannerAdSlot(
    adUnitId: String,
    testTag: String,
    modifier: Modifier = Modifier,
    isVipAdFree: Boolean = AdManager.isVipAdFree,
    outerPadding: PaddingValues = PaddingValues(0.dp)
) {
    if (isVipAdFree || AdManager.isVipAdFree) return
    if (LocalInspectionMode.current) return

    val extended = RoyalChessThemeTokens.extendedColors
    val context = LocalContext.current
    val hostActivity = remember(context) { context.findBannerHostActivity() }
    val unityAdsState by UnityAdsManager.state.collectAsStateWithLifecycle()

    var adLoaded by remember(adUnitId) { mutableStateOf(false) }
    var unityBannerLoadRequested by remember(adUnitId) { mutableStateOf(false) }
    var adMobFallbackRequested by remember(adUnitId) { mutableStateOf(false) }

    val containerView = remember(adUnitId) {
        FrameLayout(context).apply {
            visibility = View.GONE
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
    }

    val unityBannerView = remember(adUnitId, hostActivity) {
        if (hostActivity == null) {
            null
        } else {
            runCatching {
                BannerView(
                    hostActivity,
                    UnityAdsManager.PLACEMENT_BANNER,
                    UnityBannerSize(320, 50)
                )
            }.onFailure { error ->
                Log.w("RoyalChessAds", "Unity BannerView creation skipped: ${error.message}")
            }.getOrNull()
        }
    }

    val adMobBannerView = remember(adUnitId) {
        runCatching {
            AdView(context).apply {
                setAdSize(AdSize.BANNER)
                this.adUnitId = adUnitId
                visibility = View.GONE
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
        }.onFailure { error ->
            Log.w("RoyalChessAds", "AdMob Banner AdView unavailable: ${error.message}")
        }.getOrNull()
    }

    if (unityBannerView == null && adMobBannerView == null) return

    val currentVipAdFree by rememberUpdatedState(isVipAdFree)

    fun requestAdMobFallback() {
        if (currentVipAdFree || AdManager.isVipAdFree || adLoaded) return
        val admob = adMobBannerView ?: return
        if (!adMobFallbackRequested) {
            adMobFallbackRequested = true
            runCatching {
                AdManager.initialize(context)
                admob.loadAd(AdRequest.Builder().build())
            }
        }
    }

    LaunchedEffect(unityAdsState.isInitialized, isVipAdFree) {
        if (isVipAdFree || AdManager.isVipAdFree || adLoaded) return@LaunchedEffect
        val unityBanner = unityBannerView
        if (unityBanner != null && (UnityAds.isInitialized || unityAdsState.isInitialized)) {
            if (!unityBannerLoadRequested) {
                unityBannerLoadRequested = true
                runCatching { unityBanner.load() }.onFailure {
                    requestAdMobFallback()
                }
            }
        } else if (unityBanner == null) {
            requestAdMobFallback()
        } else {
            UnityAdsManager.initialize(context)
        }
    }

    DisposableEffect(containerView, unityBannerView, adMobBannerView) {
        containerView.removeAllViews()

        unityBannerView?.let { unityBanner ->
            unityBanner.visibility = View.GONE
            unityBanner.listener = object : BannerView.IListener {
                override fun onBannerLoaded(bannerAdView: BannerView?) {
                    if (currentVipAdFree || AdManager.isVipAdFree) return
                    adMobBannerView?.visibility = View.GONE
                    unityBanner.visibility = View.VISIBLE
                    containerView.visibility = View.VISIBLE
                    adLoaded = true
                    Log.d("RoyalChessAds", "Unity Banner loaded (${UnityAdsManager.PLACEMENT_BANNER}).")
                }

                override fun onBannerClick(bannerAdView: BannerView?) = Unit

                override fun onBannerFailedToLoad(
                    bannerAdView: BannerView?,
                    errorInfo: BannerErrorInfo?
                ) {
                    unityBanner.visibility = View.GONE
                    Log.d(
                        "RoyalChessAds",
                        "Unity Banner unavailable (${UnityAdsManager.PLACEMENT_BANNER}): ${errorInfo?.errorMessage}"
                    )
                    requestAdMobFallback()
                }

                override fun onBannerLeftApplication(bannerAdView: BannerView?) = Unit

                override fun onBannerShown(bannerAdView: BannerView?) = Unit
            }
            val lp = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                android.view.Gravity.CENTER_HORIZONTAL
            )
            containerView.addView(unityBanner, lp)
        }

        adMobBannerView?.let { admob ->
            admob.adListener = object : AdListener() {
                override fun onAdLoaded() {
                    if (currentVipAdFree || AdManager.isVipAdFree) return
                    unityBannerView?.visibility = View.GONE
                    admob.visibility = View.VISIBLE
                    containerView.visibility = View.VISIBLE
                    adLoaded = true
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    admob.visibility = View.GONE
                    if (unityBannerView?.visibility != View.VISIBLE) {
                        containerView.visibility = View.GONE
                        adLoaded = false
                    }
                    Log.d("RoyalChessAds", "AdMob fallback banner failed: ${error.message}")
                }
            }
            containerView.addView(admob)
            if (unityBannerView == null) {
                requestAdMobFallback()
            }
        }

        val mainHandler = Handler(Looper.getMainLooper())
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                mainHandler.post {
                    if (!adLoaded && !currentVipAdFree && !AdManager.isVipAdFree) {
                        if (unityBannerView != null && UnityAds.isInitialized) {
                            runCatching { unityBannerView.load() }
                        } else if (unityBannerView != null) {
                            UnityAdsManager.initialize(context)
                        }
                        adMobBannerView?.let { admob ->
                            if (adMobFallbackRequested) {
                                AdManager.initialize(context)
                                runCatching { admob.loadAd(AdRequest.Builder().build()) }
                            }
                        }
                    }
                }
            }
        }
        val registered = if (cm != null) {
            runCatching {
                val req = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build()
                cm.registerNetworkCallback(req, networkCallback)
                true
            }.getOrDefault(false)
        } else {
            false
        }

        onDispose {
            if (registered && cm != null) {
                runCatching { cm.unregisterNetworkCallback(networkCallback) }
            }
            containerView.removeAllViews()
            runCatching { unityBannerView?.destroy() }
            runCatching { adMobBannerView?.destroy() }
        }
    }

    // Keep one stable tree so the banner views stay attached while loading,
    // collapsing to zero height & transparent chrome until an ad loads.
    Box(
        modifier = if (adLoaded) {
            Modifier
                .fillMaxWidth()
                .padding(outerPadding)
        } else {
            Modifier
                .fillMaxWidth()
                .height(0.dp)
        },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = if (adLoaded) {
                modifier
                    .fillMaxWidth()
                    .testTag(testTag)
            } else {
                Modifier
                    .fillMaxWidth()
                    .height(0.dp)
            },
            shape = RoundedCornerShape(12.dp),
            color = if (adLoaded) MaterialTheme.colorScheme.surface else Color.Transparent,
            border = if (adLoaded) BorderStroke(1.dp, extended.cardBorder) else null,
            shadowElevation = if (adLoaded) 1.dp else 0.dp
        ) {
            Box(
                modifier = if (adLoaded) {
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .padding(vertical = 2.dp)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .height(0.dp)
                },
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { containerView },
                    update = { view ->
                        view.visibility = if (adLoaded) View.VISIBLE else View.GONE
                    },
                    modifier = if (adLoaded) {
                        Modifier.fillMaxWidth()
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .height(0.dp)
                    }
                )
            }
        }
    }
}

private tailrec fun Context.findBannerHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findBannerHostActivity()
    else -> null
}

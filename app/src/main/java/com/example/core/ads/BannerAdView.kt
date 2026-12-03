package com.example.core.ads

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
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
import com.example.ui.theme.RoyalChessThemeTokens
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError

/**
 * Reusable, layout-safe Google AdMob Banner container.
 *
 * Remains completely hidden (View.GONE / 0.dp height with no visible wrapper chrome)
 * until AdMob's [AdListener.onAdLoaded] confirms an actual ad is ready to display,
 * and cleans up its [AdView] cleanly on disposal.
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
    var adLoaded by remember(adUnitId) { mutableStateOf(false) }

    val adView = remember(adUnitId) {
        try {
            AdView(context).apply {
                setAdSize(AdSize.BANNER)
                this.adUnitId = adUnitId
                visibility = View.GONE
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                adListener = object : AdListener() {
                    override fun onAdLoaded() {
                        visibility = View.VISIBLE
                        adLoaded = true
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        visibility = View.GONE
                        adLoaded = false
                        Log.d("RoyalChessAds", "Banner failed to load: ${error.message}")
                    }
                }
                loadAd(AdRequest.Builder().build())
            }
        } catch (t: Throwable) {
            Log.w("RoyalChessAds", "Banner AdView unavailable: ${t.message}")
            null
        }
    }

    if (adView == null) return

    val currentVipAdFree by rememberUpdatedState(isVipAdFree)

    DisposableEffect(adView) {
        val mainHandler = Handler(Looper.getMainLooper())
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                mainHandler.post {
                    if (!adLoaded && !currentVipAdFree && !AdManager.isVipAdFree) {
                        AdManager.initialize(context)
                        runCatching { adView.loadAd(AdRequest.Builder().build()) }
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
            try {
                adView.destroy()
            } catch (_: Throwable) {
                // Ignore teardown errors during process shutdown.
            }
        }
    }

    // Keep one stable tree so AndroidView stays attached while loading,
    // collapsing to zero height & transparent chrome until onAdLoaded() fires.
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
                    factory = { adView },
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

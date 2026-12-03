package com.example

import android.app.Application
import com.example.core.ads.AdManager
import com.example.core.ads.UnityAdsManager
import com.example.data.firebase.FirebaseAvailability

class RoyalChessApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Safely initialize Firebase if app/google-services.json is configured; stays in local fallback otherwise.
        FirebaseAvailability.initializeIfConfigured(this)
        // Initialize Google Mobile Ads (banners) and Unity Ads (post-match interstitial & rewarded coins) cleanly on startup.
        AdManager.initialize(this)
        UnityAdsManager.initialize(this)
    }
}

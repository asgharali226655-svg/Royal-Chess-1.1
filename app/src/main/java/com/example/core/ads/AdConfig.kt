package com.example.core.ads

/**
 * Centralized Google AdMob production configuration for ROYAL CHESS.
 */
object AdConfig {

    /** Production Google AdMob App ID (mirrored in AndroidManifest.xml). */
    const val ADMOB_APP_ID = "ca-app-pub-9310345859836338~8270013771"

    /** Production Google AdMob Banner Ad Unit ID — Home Screen bottom slot. */
    const val BANNER_HOME_AD_UNIT_ID = "ca-app-pub-9310345859836338/6719529896"

    /** Production Google AdMob Banner Ad Unit ID — Post-Match Summary slot. */
    const val BANNER_POST_MATCH_AD_UNIT_ID = "ca-app-pub-9310345859836338/6719529896"

    /** Production Google AdMob Interstitial Ad Unit ID — Post-Match transition. */
    const val INTERSTITIAL_POST_MATCH_AD_UNIT_ID = "ca-app-pub-9310345859836338/8938499127"

    /**
     * Frequency capping for post-match Interstitial ads:
     * - Show at most once every [INTERSTITIAL_MATCH_FREQUENCY] completed matches.
     * - Enforce at least [INTERSTITIAL_MIN_COOLDOWN_MS] between impressions.
     */
    const val INTERSTITIAL_MATCH_FREQUENCY = 2
    const val INTERSTITIAL_MIN_COOLDOWN_MS = 90_000L
}

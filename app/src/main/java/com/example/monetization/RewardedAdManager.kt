package com.example.monetization

import android.app.Activity
import android.content.Context
import com.example.BuildConfig
import com.example.analytics.GameTelemetryManager
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class RewardedAdLoadState {
    IDLE,
    LOADING,
    READY,
    SHOWING,
    UNAVAILABLE
}

/**
 * Real Google Mobile Ads SDK RewardedAd Manager.
 * Initializes MobileAds asynchronously, preloads Rewarded Ads, grants Neon Gems upon
 * verified reward completion, and auto-reloads for subsequent views.
 */
class RewardedAdManager(
    context: Context,
    private val telemetry: GameTelemetryManager
) {
    private val appContext = context.applicationContext
    private var rewardedAd: RewardedAd? = null
    private var initialized = false

    private val _adState = MutableStateFlow(RewardedAdLoadState.IDLE)
    val adState: StateFlow<RewardedAdLoadState> = _adState.asStateFlow()

    fun initializeAndPreload() {
        if (initialized) {
            if (rewardedAd == null && _adState.value != RewardedAdLoadState.LOADING) {
                loadRewardedAd()
            }
            return
        }
        initialized = true
        try {
            MobileAds.initialize(appContext) {
                telemetry.logEvent("ads_sdk_initialized")
                loadRewardedAd()
            }
        } catch (e: Exception) {
            _adState.value = RewardedAdLoadState.UNAVAILABLE
            telemetry.recordError("RewardedAds", "MobileAds.initialize failed", e)
        }
    }

    fun loadRewardedAd() {
        if (_adState.value == RewardedAdLoadState.LOADING) return
        _adState.value = RewardedAdLoadState.LOADING

        try {
            val request = AdRequest.Builder().build()
            RewardedAd.load(
                appContext,
                BuildConfig.ADMOB_REWARDED_AD_UNIT_ID,
                request,
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        rewardedAd = ad
                        _adState.value = RewardedAdLoadState.READY
                        telemetry.logEvent("rewarded_ad_loaded")
                    }

                    override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                        rewardedAd = null
                        _adState.value = RewardedAdLoadState.UNAVAILABLE
                        telemetry.recordError(
                            "RewardedAds",
                            "Failed to load ad: code=${loadAdError.code}, msg=${loadAdError.message}"
                        )
                    }
                }
            )
        } catch (e: Exception) {
            rewardedAd = null
            _adState.value = RewardedAdLoadState.UNAVAILABLE
            telemetry.recordError("RewardedAds", "RewardedAd.load exception", e)
        }
    }

    fun showRewardedAd(
        activity: Activity,
        rewardGemsAmount: Int,
        sourceTag: String,
        onRewardEarned: (gemsEarned: Int) -> Unit,
        onUnavailable: () -> Unit
    ) {
        val ad = rewardedAd
        if (ad == null) {
            onUnavailable()
            loadRewardedAd()
            return
        }

        _adState.value = RewardedAdLoadState.SHOWING
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                rewardedAd = null
                _adState.value = RewardedAdLoadState.IDLE
                loadRewardedAd()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                rewardedAd = null
                _adState.value = RewardedAdLoadState.UNAVAILABLE
                telemetry.recordError(
                    "RewardedAds",
                    "Ad failed to show: code=${adError.code}, msg=${adError.message}"
                )
                onUnavailable()
                loadRewardedAd()
            }

            override fun onAdShowedFullScreenContent() {
                telemetry.logEvent("rewarded_ad_shown", mapOf("source" to sourceTag))
            }
        }

        try {
            ad.show(activity) { _ ->
                telemetry.logEvent(
                    "rewarded_ad_earned",
                    mapOf("source" to sourceTag, "gems" to rewardGemsAmount)
                )
                onRewardEarned(rewardGemsAmount)
            }
        } catch (e: Exception) {
            rewardedAd = null
            _adState.value = RewardedAdLoadState.UNAVAILABLE
            telemetry.recordError("RewardedAds", "ad.show exception", e)
            onUnavailable()
            loadRewardedAd()
        }
    }
}

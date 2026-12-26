package com.floating.clock

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Unified AdMob Rewarded Video loader & presenter for 24-hour PRO trial unlocks.
 */
class RewardedAdManager private constructor(context: Context) {

    private val appContext = context.applicationContext
    private var rewardedAd: RewardedAd? = null
    private var isLoading = false

    private val _isAdReady = MutableStateFlow(false)
    val isAdReady: StateFlow<Boolean> = _isAdReady.asStateFlow()

    private val _isLoadingAd = MutableStateFlow(false)
    val isLoadingAd: StateFlow<Boolean> = _isLoadingAd.asStateFlow()

    init {
        preloadAd()
    }

    companion object {
        private const val TAG = "RewardedAdManager"
        const val REWARDED_AD_UNIT_ID = "ca-app-pub-6181843121379628/7761527091"

        @Volatile
        private var INSTANCE: RewardedAdManager? = null

        fun getInstance(context: Context): RewardedAdManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: RewardedAdManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    fun preloadAd(onLoaded: ((Boolean) -> Unit)? = null) {
        if (rewardedAd != null) {
            _isAdReady.value = true
            onLoaded?.invoke(true)
            return
        }
        if (isLoading) return
        isLoading = true
        _isLoadingAd.value = true

        val request = AdRequest.Builder().build()
        RewardedAd.load(
            appContext,
            REWARDED_AD_UNIT_ID,
            request,
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    isLoading = false
                    _isLoadingAd.value = false
                    rewardedAd = ad
                    _isAdReady.value = true
                    Log.d(TAG, "Rewarded ad loaded")
                    onLoaded?.invoke(true)
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    isLoading = false
                    _isLoadingAd.value = false
                    rewardedAd = null
                    _isAdReady.value = false
                    Log.w(TAG, "Rewarded ad failed to load: ${error.code} ${error.message}")
                    onLoaded?.invoke(false)
                }
            }
        )
    }

    fun showRewardedAd(
        activity: Activity,
        onRewardEarned: () -> Unit,
        onAdUnavailable: () -> Unit
    ) {
        val currentAd = rewardedAd
        if (currentAd != null) {
            presentAd(activity, currentAd, onRewardEarned, onAdUnavailable)
            return
        }
        // Attempt an immediate load and show as soon as ready
        preloadAd { success ->
            val loaded = rewardedAd
            if (success && loaded != null && !activity.isFinishing && !activity.isDestroyed) {
                presentAd(activity, loaded, onRewardEarned, onAdUnavailable)
            } else {
                onAdUnavailable()
            }
        }
    }

    private fun presentAd(
        activity: Activity,
        ad: RewardedAd,
        onRewardEarned: () -> Unit,
        onAdUnavailable: () -> Unit
    ) {
        var earned = false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                rewardedAd = null
                _isAdReady.value = false
                preloadAd()
                if (earned) {
                    onRewardEarned()
                }
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                Log.w(TAG, "Rewarded ad failed to show: ${adError.message}")
                rewardedAd = null
                _isAdReady.value = false
                preloadAd()
                onAdUnavailable()
            }
        }
        ad.show(activity) {
            earned = true
        }
    }
}

package com.turbobrowser.downloader.ads

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.appopen.AppOpenAd
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Manages safe initialization and startup presentation of Google AdMob ads.
 * Supports Interstitial and App Open full-screen formats (Banner Card is rendered
 * inside StartupAdDialog via AdView).
 */
object AdMobManager {
    private const val TAG = "TurboAdMob"
    private val initStarted = AtomicBoolean(false)
    @Volatile
    private var initCompleted = false
    private val initCallbacks = mutableListOf<() -> Unit>()
    private val lock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val initScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var isShowingFullScreen = false
    @Volatile
    private var isLoadingFullScreen = false

    fun initialize(context: Context) {
        val appContext = context.applicationContext
        if (!initStarted.compareAndSet(false, true)) return
        initScope.launch {
            runCatching {
                MobileAds.initialize(appContext) {
                    markInitialized()
                }
            }.onFailure { err ->
                Log.w(TAG, "MobileAds.initialize failed: ${err.message}")
                markInitialized()
            }
        }
    }

    private fun markInitialized() {
        val pending: List<() -> Unit>
        synchronized(lock) {
            initCompleted = true
            pending = initCallbacks.toList()
            initCallbacks.clear()
        }
        mainHandler.post {
            pending.forEach { it() }
        }
    }

    fun runWhenReady(context: Context, action: () -> Unit) {
        initialize(context)
        val readyNow = synchronized(lock) {
            if (initCompleted) {
                true
            } else {
                initCallbacks.add(action)
                false
            }
        }
        if (readyNow) {
            mainHandler.post(action)
        }
    }

    fun loadAndShowFullScreen(
        activity: Activity,
        format: StartupAdFormat,
        adUnitId: String,
        onError: (String) -> Unit,
        onComplete: () -> Unit
    ) {
        if (isShowingFullScreen || isLoadingFullScreen) {
            onComplete()
            return
        }
        isLoadingFullScreen = true

        runWhenReady(activity) {
            if (activity.isFinishing || activity.isDestroyed) {
                isLoadingFullScreen = false
                onComplete()
                return@runWhenReady
            }

            val adRequest = AdRequest.Builder().build()
            when (format) {
                StartupAdFormat.APP_OPEN -> loadAppOpen(activity, adUnitId, adRequest, onError, onComplete)
                else -> loadInterstitial(activity, adUnitId, adRequest, onError, onComplete)
            }
        }
    }

    private fun loadInterstitial(
        activity: Activity,
        adUnitId: String,
        adRequest: AdRequest,
        onError: (String) -> Unit,
        onComplete: () -> Unit
    ) {
        InterstitialAd.load(
            activity,
            adUnitId,
            adRequest,
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    isLoadingFullScreen = false
                    if (activity.isFinishing || activity.isDestroyed) {
                        onComplete()
                        return
                    }
                    ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                        override fun onAdShowedFullScreenContent() {
                            isShowingFullScreen = true
                        }

                        override fun onAdDismissedFullScreenContent() {
                            isShowingFullScreen = false
                            onComplete()
                        }

                        override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                            isShowingFullScreen = false
                            onError("AdMob failed to show: ${adError.message} (code ${adError.code})")
                            onComplete()
                        }
                    }
                    ad.show(activity)
                }

                override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                    isLoadingFullScreen = false
                    Log.w(TAG, "Interstitial load failed: ${loadAdError.code} ${loadAdError.message}")
                    onError(friendlyLoadError(loadAdError))
                    onComplete()
                }
            }
        )
    }

    private fun loadAppOpen(
        activity: Activity,
        adUnitId: String,
        adRequest: AdRequest,
        onError: (String) -> Unit,
        onComplete: () -> Unit
    ) {
        AppOpenAd.load(
            activity,
            adUnitId,
            adRequest,
            object : AppOpenAd.AppOpenAdLoadCallback() {
                override fun onAdLoaded(ad: AppOpenAd) {
                    isLoadingFullScreen = false
                    if (activity.isFinishing || activity.isDestroyed) {
                        onComplete()
                        return
                    }
                    ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                        override fun onAdShowedFullScreenContent() {
                            isShowingFullScreen = true
                        }

                        override fun onAdDismissedFullScreenContent() {
                            isShowingFullScreen = false
                            onComplete()
                        }

                        override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                            isShowingFullScreen = false
                            onError("AdMob failed to show: ${adError.message} (code ${adError.code})")
                            onComplete()
                        }
                    }
                    ad.show(activity)
                }

                override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                    isLoadingFullScreen = false
                    Log.w(TAG, "AppOpen load failed: ${loadAdError.code} ${loadAdError.message}")
                    onError(friendlyLoadError(loadAdError))
                    onComplete()
                }
            }
        )
    }

    fun friendlyLoadError(error: LoadAdError): String = when (error.code) {
        AdRequest.ERROR_CODE_NETWORK_ERROR -> "AdMob: No internet connection"
        AdRequest.ERROR_CODE_NO_FILL -> "AdMob: No ad fill right now (new units take time; try Test Ads)"
        AdRequest.ERROR_CODE_INVALID_REQUEST -> "AdMob: Invalid Ad Unit ID format"
        else -> "AdMob error (${error.code}): ${error.message}"
    }
}

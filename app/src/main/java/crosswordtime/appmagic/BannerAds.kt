package crosswordtime.appmagic

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.widget.FrameLayout
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.FormError
import com.google.android.ump.UserMessagingPlatform
import com.google.firebase.analytics.FirebaseAnalytics
import crosswordtime.magicapp.BuildConfig

internal class BannerAds(private val activity: MainActivity, private val container: FrameLayout) {
    private val consent = UserMessagingPlatform.getConsentInformation(activity)
    private val analytics = FirebaseAnalytics.getInstance(activity)
    private val handler = Handler(Looper.getMainLooper())
    private var checkingConsent = false
    private var consentChecked = false
    private var initializing = false
    private var initialized = false
    private var closed = false
    private var resumed = false
    private var mayShowAds = false
    private var banner: AdView? = null
    private var loaded = false
    private var requests = 0
    private var impressions = 0
    private var lastError: String? = null
    private val loadTimeout = Runnable {
        if (banner != null && !loaded && resumed && !closed) {
            lastError = "No response from the ad SDK after 90 seconds"
            track("banner_load_timeout")
            removeBanner()
            scheduleRetry()
        }
    }
    private var retryDelay = INITIAL_DELAY
    private var retryPending = false
    private val retry = Runnable {
        retryPending = false
        loadIfAllowed()
    }

    init {
        // Measure the available width after system insets, even before the first ad.
        container.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            if (right - left != oldRight - oldLeft) {
                removeBanner()
                loadIfAllowed()
            }
        }
    }

    fun status(ownership: RemoveAdsBilling.Ownership): String {
        val unit = BuildConfig.ADMOB_BANNER_ID
        val mode = when {
            unit.isBlank() -> "Missing ad unit"
            unit.startsWith("ca-app-pub-3940256099942544/") -> "Google demo unit"
            else -> "Production unit ending in ${unit.takeLast(4)}"
        }
        val state = when {
            ownership == RemoveAdsBilling.Ownership.OWNED -> "Ad-free purchase active"
            ownership == RemoveAdsBilling.Ownership.UNKNOWN -> "Waiting for Google Play purchase check"
            unit.isBlank() -> "Missing configuration"
            container.width == 0 -> "Waiting for screen layout"
            checkingConsent -> "Checking privacy settings"
            retryPending -> "Retry scheduled"
            !consent.canRequestAds() -> "Privacy SDK has not cleared ad requests"
            !initialized -> "Starting ad SDK"
            loaded -> "Loaded (${container.width} × ${container.height} px)"
            banner != null -> "Waiting for ad response"
            else -> "Waiting to request an ad"
        }
        return buildString {
            appendLine("Version code ${BuildConfig.VERSION_CODE} · ${BuildConfig.BUILD_TYPE}")
            appendLine(mode)
            appendLine()
            appendLine(state)
            append("Load attempts: $requests · Impressions: $impressions")
            lastError?.let { append("\n\nLast error: $it") }
        }
    }

    val privacyOptionsRequired: Boolean
        get() = consent.privacyOptionsRequirementStatus ==
            com.google.android.ump.ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    fun setEligible(eligible: Boolean) {
        mayShowAds = eligible
        if (!eligible) {
            cancelRetry()
            removeBanner()
            return
        }
        loadIfAllowed()
    }

    private fun requestConsent() {
        checkingConsent = true
        consent.requestConsentInfoUpdate(
            activity,
            ConsentRequestParameters.Builder().build(),
            {
                if (!closed && resumed && mayShowAds) {
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                        finishConsent(it)
                    }
                } else {
                    checkingConsent = false
                }
            },
            { finishConsent(it) },
        )
    }

    private fun finishConsent(error: FormError?) {
        checkingConsent = false
        if (closed) return
        if (error != null) {
            lastError = "Privacy SDK ${error.errorCode} — ${error.message}"
            Log.w(TAG, "Consent error ${error.errorCode}: ${error.message}")
            track("banner_consent_failed", error.errorCode)
        }
        consentChecked = error == null || consent.canRequestAds()
        if (!consentChecked) {
            scheduleRetry()
            return
        }
        if (!consent.canRequestAds()) track("banner_consent_blocked")
        loadIfAllowed()
    }

    fun showPrivacyOptions() {
        if (!privacyOptionsRequired || checkingConsent || closed) return
        checkingConsent = true
        cancelRetry()
        removeBanner()
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { finishConsent(it) }
    }

    private fun loadIfAllowed() {
        if (closed || !resumed || !mayShowAds || checkingConsent || retryPending || banner != null) return
        if (BuildConfig.ADMOB_BANNER_ID.isBlank() || container.width == 0) return
        if (!consentChecked) {
            requestConsent()
            return
        }
        if (!consent.canRequestAds()) return
        if (!initialized) {
            if (!initializing) {
                initializing = true
                MobileAds.initialize(activity) {
                    activity.runOnUiThread {
                        initialized = true
                        loadIfAllowed()
                    }
                }
            }
            return
        }

        val widthDp = (container.width / container.resources.displayMetrics.density).toInt()
        val view = AdView(activity)
        view.adUnitId = BuildConfig.ADMOB_BANNER_ID
        view.setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(activity, widthDp))
        view.adListener = object : AdListener() {
            override fun onAdLoaded() {
                if (banner !== view) return
                handler.removeCallbacks(loadTimeout)
                loaded = true
                retryDelay = INITIAL_DELAY
                track("banner_loaded")
            }

            override fun onAdFailedToLoad(error: LoadAdError) {
                if (banner !== view) return
                lastError = "${error.domain} ${error.code} — ${error.message}"
                Log.w(TAG, "Banner error ${error.domain}/${error.code}: ${error.message}")
                track("banner_load_failed", error.code, error.domain)
                // A visible banner can still refresh through the SDK.
                if (loaded) return
                removeBanner()
                scheduleRetry()
            }

            override fun onAdImpression() {
                if (banner !== view) return
                impressions++
                track("banner_impression")
            }
        }
        banner = view
        container.addView(
            view,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER,
            ),
        )
        requests++
        handler.postDelayed(loadTimeout, LOAD_TIMEOUT_MS)
        track("banner_request")
        view.loadAd(AdRequest.Builder().build())
    }

    private fun track(name: String, code: Int? = null, domain: String? = null) {
        analytics.logEvent(name, Bundle().apply {
            putString("build_type", BuildConfig.BUILD_TYPE)
            if (code != null) putLong("error_code", code.toLong())
            if (domain != null) putString("error_domain", domain)
        })
    }

    private fun scheduleRetry() {
        if (closed || !mayShowAds || retryPending) return
        retryPending = true
        handler.postDelayed(retry, retryDelay)
        retryDelay = (retryDelay * 2).coerceAtMost(300_000L)
    }

    private fun cancelRetry() {
        handler.removeCallbacks(retry)
        retryPending = false
        retryDelay = INITIAL_DELAY
    }

    private fun removeBanner() {
        handler.removeCallbacks(loadTimeout)
        loaded = false
        val view = banner ?: return
        banner = null
        container.removeView(view)
        view.destroy()
    }

    fun pause() {
        resumed = false
        handler.removeCallbacks(loadTimeout)
        banner?.pause()
    }

    fun resume() {
        resumed = true
        if (banner != null && !loaded) handler.postDelayed(loadTimeout, LOAD_TIMEOUT_MS)
        banner?.resume()
        loadIfAllowed()
    }

    fun close() {
        closed = true
        cancelRetry()
        removeBanner()
    }

    private companion object {
        const val TAG = "CrosswordBanner"
        const val INITIAL_DELAY = 30_000L
        const val LOAD_TIMEOUT_MS = 90_000L
    }
}

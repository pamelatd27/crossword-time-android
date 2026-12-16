package crosswordtime.appmagic

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.FormError
import com.google.android.ump.UserMessagingPlatform
import com.google.firebase.analytics.FirebaseAnalytics
import crosswordtime.magicapp.BuildConfig

internal class InterstitialAds(private val activity: MainActivity) {
    private val prefs = activity.getSharedPreferences("ad_spacing", Context.MODE_PRIVATE)
    private val clock = PlayClock(prefs.getLong("played", 0L), SystemClock::elapsedRealtime)
    private val consent = UserMessagingPlatform.getConsentInformation(activity)
    private val analytics = FirebaseAnalytics.getInstance(activity)
    private val handler = Handler(Looper.getMainLooper())
    private var foreground = false
    private var inPuzzle = false
    private var eligible = false
    private var closed = false
    private var checking = false
    private var checked = false
    private var initializing = false
    private var initialized = false
    private var loading = false
    private var showing = false
    private var generation = 0
    private var cached: InterstitialAd? = null
    private var loadedAt = 0L
    private var retryAt = 0L
    private val retry = Runnable { prepare() }

    private var requests = 0
    private var loads = 0
    private var shows = 0
    private var lastBreak = "None yet"
    private var lastAdError = "None"
    private var lastConsentError: String? = null

    private fun remaining(): String {
        val seconds = (clock.remainingMs + 999) / 1000
        return "%d:%02d".format(seconds / 60, seconds % 60)
    }

    private fun state(): String = when {
        !eligible -> "Blocked by purchase check"
        BuildConfig.ADMOB_INTERSTITIAL_ID.isBlank() -> "Missing ad unit"
        checking -> "Checking consent"
        retryAt > SystemClock.elapsedRealtime() -> "Waiting to retry"
        !checked -> "Waiting for consent update"
        !consent.canRequestAds() -> "Consent SDK blocked requests"
        initializing -> "Starting SDK"
        !initialized -> "SDK not started"
        showing -> "Showing"
        loading -> "Loading"
        fresh() -> "Ad ready"
        cached != null -> "Ad expired"
        else -> "No ad loaded"
    }

    // Read-only snapshot. Opening or refreshing never triggers a request or resets the clock.
    fun diagnostics(ownership: RemoveAdsBilling.Ownership): String = buildString {
        val unit = BuildConfig.ADMOB_INTERSTITIAL_ID.takeLast(4)
        val sdk = if (initialized) "Initialized" else if (initializing) "Starting" else "Not started"
        val status = when (consent.consentStatus) {
            ConsentInformation.ConsentStatus.NOT_REQUIRED -> "Not required"
            ConsentInformation.ConsentStatus.REQUIRED -> "Required"
            ConsentInformation.ConsentStatus.OBTAINED -> "Obtained"
            else -> "Unknown"
        }
        appendLine("Version code ${BuildConfig.VERSION_CODE} · ${BuildConfig.BUILD_TYPE}")
        appendLine(if (BuildConfig.DEBUG) "Google test unit" else "Production unit ending in $unit")
        appendLine("Remove Ads: $ownership")
        appendLine("AdMob SDK: $sdk")
        appendLine("Consent: $status")
        appendLine("Can request ads: ${consent.canRequestAds()}")
        appendLine()
        appendLine("Status: ${state()}")
        appendLine("Play time left: ${remaining()}")
        appendLine("Last puzzle break: $lastBreak")
        appendLine()
        appendLine("This session")
        appendLine("Requests: $requests · Loaded: $loads · Shown: $shows")
        appendLine("Last ad error: $lastAdError")
        lastConsentError?.let { appendLine("Last consent error: $it") }
    }

    val privacyOptionsRequired: Boolean
        get() = consent.privacyOptionsRequirementStatus ==
            com.google.android.ump.ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    private fun track(event: String, code: Int? = null) {
        analytics.logEvent("interstitial_$event", Bundle().apply {
            putString("build_type", BuildConfig.BUILD_TYPE)
            if (code != null) putLong("error_code", code.toLong())
        })
    }

    private fun updateClock() {
        val active = foreground && inPuzzle && !checking && !showing && !closed
        clock.running(active)
        if (!active) prefs.edit().putLong("played", clock.savedMs).apply()
    }

    fun playing(active: Boolean) {
        if (closed) return
        inPuzzle = active
        updateClock()
        if (active) prepare()
    }

    fun resume() {
        foreground = true
        updateClock()
        prepare()
    }

    fun pause() {
        foreground = false
        updateClock()
        handler.removeCallbacks(retry)
    }

    fun close() {
        closed = true
        pause()
        cached = null
    }

    fun setEligible(value: Boolean) {
        if (closed) return
        eligible = value
        if (!value) {
            generation++
            cached = null
            handler.removeCallbacks(retry)
        } else prepare()
    }

    fun showPrivacyOptions() {
        if (!privacyOptionsRequired || checking || closed || showing) return
        generation++
        cached = null
        checking = true
        updateClock()
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { finishConsent(it) }
    }

    private fun finishConsent(error: FormError?) {
        if (closed) return
        checking = false
        updateClock()
        if (error != null) {
            lastConsentError = "${error.errorCode} — ${error.message}"
            track("consent_failed", error.errorCode)
        }
        checked = error == null || consent.canRequestAds()
        if (!checked) scheduleRetry() else prepare()
    }

    private fun scheduleRetry() {
        retryAt = SystemClock.elapsedRealtime() + 60_000L
        handler.removeCallbacks(retry)
        if (foreground && !closed) handler.postDelayed(retry, 60_000L)
    }

    private fun canShow() = foreground && eligible && !closed && !showing &&
        !checking && checked && consent.canRequestAds() && !activity.isFinishing

    private fun fresh() = cached != null && SystemClock.elapsedRealtime() - loadedAt < 55 * 60_000L

    private fun prepare() {
        if (!foreground || !eligible || closed || showing || checking || loading ||
            initializing || BuildConfig.ADMOB_INTERSTITIAL_ID.isBlank()) return
        val remaining = retryAt - SystemClock.elapsedRealtime()
        if (remaining > 0) {
            handler.removeCallbacks(retry)
            handler.postDelayed(retry, remaining)
            return
        }
        if (!checked) {
            checking = true
            updateClock()
            consent.requestConsentInfoUpdate(activity, ConsentRequestParameters.Builder().build(), {
                if (!closed && foreground && eligible) {
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { finishConsent(it) }
                } else {
                    checking = false
                    if (!closed) updateClock()
                }
            }, { finishConsent(it) })
            return
        }
        if (!canShow() || fresh()) return
        if (!initialized) {
            initializing = true
            MobileAds.initialize(activity) {
                handler.post {
                    initializing = false
                    initialized = true
                    prepare()
                }
            }
            return
        }
        cached = null
        loading = true
        val request = generation
        requests++
        track("request")
        InterstitialAd.load(activity, BuildConfig.ADMOB_INTERSTITIAL_ID, AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    loading = false
                    if (closed) return
                    if (request != generation || !eligible || !consent.canRequestAds()) {
                        prepare()
                        return
                    }
                    cached = ad
                    loadedAt = SystemClock.elapsedRealtime()
                    loads++
                    track("loaded")
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    loading = false
                    if (closed) return
                    lastAdError = "load — ${error.domain} ${error.code} — ${error.message}"
                    track("load_failed", error.code)
                    scheduleRetry()
                }
            })
    }

    // Only a result-screen action can call show. A late load is saved for a future break.
    fun atBreak(next: () -> Unit) {
        if (closed || showing) return
        val ad = cached
        if (inPuzzle || !clock.due || !canShow() || ad == null || !fresh()) {
            lastBreak = when {
                inPuzzle -> "Still playing"
                !clock.due -> "Timer had ${remaining()} left"
                !canShow() -> "Unavailable — ${state()}"
                else -> state()
            }
            next()
            prepare()
            return
        }
        lastBreak = "Show requested"
        showing = true
        cached = null
        fun complete() {
            if (closed || !showing) return
            showing = false
            next()
            prepare()
        }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                clock.shown()
                updateClock()
                lastBreak = "Shown"
                shows++
                track("shown")
            }

            override fun onAdDismissedFullScreenContent() = complete()
            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                lastBreak = "Show failed"
                lastAdError = "show — ${error.domain} ${error.code} — ${error.message}"
                track("show_failed", error.code)
                complete()
            }
        }
        try {
            ad.show(activity)
        } catch (error: RuntimeException) {
            lastBreak = "Show failed"
            lastAdError = "show — ${error.message}"
            track("show_failed")
            complete()
        }
    }
}

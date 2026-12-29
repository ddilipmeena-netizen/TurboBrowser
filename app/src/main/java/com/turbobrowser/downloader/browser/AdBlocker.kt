package com.turbobrowser.downloader.browser

import java.net.URI

/**
 * Fast, zero-allocation-friendly Ad & Tracker Blocker for WebView requests.
 * Matches exact hostnames and parent domains (e.g. "pagead2.googlesyndication.com" matches
 * "googlesyndication.com") plus common ad/tracking URL path signatures.
 */
object AdBlocker {

    private val DEFAULT_BLOCKED_DOMAINS: Set<String> = setOf(
        // Google / DoubleClick Ads
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "google-analytics.com",
        "googletagmanager.com",
        "googletagservices.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "tpc.googlesyndication.com",
        // Major ad networks & SSPs
        "adnxs.com",
        "adsrvr.org",
        "advertising.com",
        "adform.net",
        "adcolony.com",
        "admob.com",
        "adroll.com",
        "adsafeprotected.com",
        "amazon-adsystem.com",
        "applovin.com",
        "appnexus.com",
        "bidswitch.net",
        "casalemedia.com",
        "chartboost.com",
        "criteo.com",
        "criteo.net",
        "exoclick.com",
        "exosrv.com",
        "flashtalking.com",
        "inmobi.com",
        "ironsrc.com",
        "lijit.com",
        "media.net",
        "mgid.com",
        "moatads.com",
        "mopub.com",
        "outbrain.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "pubmatic.com",
        "quantserve.com",
        "revcontent.com",
        "rubiconproject.com",
        "scorecardresearch.com",
        "serving-sys.com",
        "sharethrough.com",
        "smartadserver.com",
        "taboola.com",
        "tapjoy.com",
        "teads.tv",
        "trafficjunky.net",
        "unityads.unity3d.com",
        "vungle.com",
        "yieldmo.com",
        "zedo.com",
        // Pop-under / redirect / file-host ad networks
        "adsterra.com",
        "highperformanceformat.com",
        "effectivegatecpm.com",
        "profitabledisplaynetwork.com",
        "a-ads.com",
        "yllix.com",
        "hilltopads.net",
        "clickadu.com",
        "juicyads.com",
        "adcash.com",
        "onclickads.net",
        "acint.net",
        "directrev.com",
        "monetag.com",
        "richads.com",
        "pushwoosh.com",
        "onesignal.com",
        "realsrv.com",
        "syndication.realsrv.com",
        "tsyndicate.com",
        "trafficstars.com",
        "traffichaus.com",
        "adspyglass.com",
        "acscdn.com",
        "alwingulla.com",
        "upskittyan.com",
        "ouo.io",
        "shrinkearn.com",
        "cuty.io",
        "exe.io",
        "bc.vc",
        "adf.ly",
        "shorte.st",
        "admaven.com",
        "popunder.net",
        "popmyads.com",
        "ero-advertising.com",
        "plugrush.com",
        "galaksion.com",
        "bidvertiser.com",
        "infolinks.com",
        "revenuehits.com",
        "propellerclick.com",
        "onclickmax.com",
        "deloton.com",
        "dolohen.com",
        "pussl48.com",
        "bvtpk.com",
        "pemsrv.com",
        "magsrv.com",
        "ad-delivery.net",
        "cdn4ads.com",
        "a.magsrv.com",
        // Analytics / tracking
        "hotjar.com",
        "mixpanel.com",
        "segment.io",
        "branch.io",
        "adjust.com",
        "appsflyer.com",
        "amplitude.com",
        "clarity.ms",
        "connect.facebook.net",
        "pixel.facebook.com",
        "bat.bing.com",
        "mc.yandex.ru",
        "statcounter.com"
    )

    private val AD_PATH_MARKERS = listOf(
        "/pagead/",
        "/ads/banner",
        "/adserver/",
        "/adview?",
        "/popunder",
        "/doubleclick/",
        "/googlesyndication/",
        "/gpt/pubads",
        "/show_ads.js",
        "/adsbygoogle.js"
    )

    /**
     * Returns true when [requestUrl] should be blocked as an ad or tracker.
     * Never blocks top-level navigation to a first-party main page unless the host itself is explicitly blocked.
     */
    fun shouldBlock(
        requestUrl: String,
        isMainFrame: Boolean = false,
        customBlockedDomains: Set<String> = emptySet()
    ): Boolean {
        if (requestUrl.isBlank()) return false
        val lower = requestUrl.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false

        val host = extractHost(lower) ?: return false

        // Always allow blocking explicit custom domains, including top-level pop-under redirects.
        if (matchesDomainSet(host, customBlockedDomains)) return true

        // Block known ad/pop-under domains.
        if (matchesDomainSet(host, DEFAULT_BLOCKED_DOMAINS)) return true

        // For sub-resources only, also check common ad script/image path markers.
        if (!isMainFrame && AD_PATH_MARKERS.any { lower.contains(it) }) {
            return true
        }

        return false
    }

    /**
     * Minimal CSS injection to collapse empty ad containers cleanly after page load.
     */
    val COSMETIC_FILTER_JS: String = """
        (function() {
          try {
            if (document.getElementById('turbo-adblock-style')) return;
            var style = document.createElement('style');
            style.id = 'turbo-adblock-style';
            style.textContent = [
              'ins.adsbygoogle',
              '[id^="google_ads_iframe"]',
              '[id^="div-gpt-ad"]',
              '.adsbygoogle',
              '.ad-banner',
              '.ad-container',
              '.taboola-widget',
              '.outbrain-widget',
              'iframe[src*="doubleclick.net"]',
              'iframe[src*="googlesyndication.com"]'
            ].join(',') + ' { display: none !important; height: 0 !important; min-height: 0 !important; }';
            (document.head || document.documentElement).appendChild(style);
          } catch (e) {}
        })();
    """.trimIndent()

    fun extractHost(url: String): String? {
        return runCatching {
            val host = URI(url).host?.lowercase()?.trim('.') ?: return@runCatching null
            host.removePrefix("www.")
        }.getOrNull()
    }

    private fun matchesDomainSet(host: String, domainSet: Set<String>): Boolean {
        if (domainSet.isEmpty()) return false
        var candidate = host
        while (true) {
            if (candidate in domainSet) return true
            val dot = candidate.indexOf('.')
            if (dot < 0 || dot >= candidate.length - 1) return false
            candidate = candidate.substring(dot + 1)
        }
    }
}

package com.turbobrowser.downloader.browser

import java.net.URI
import java.net.URLDecoder

/**
 * Protects normal browsing against multi-click cross-site ad/pop-under redirects
 * WITHOUT breaking Google Drive, MediaFire, Pixeldrain, GoFile, or other legitimate download buttons.
 */
object RedirectGuard {

    private val TWO_PART_TLDS = setOf(
        "co.in", "co.uk", "org.uk", "ac.uk", "gov.uk",
        "com.au", "net.au", "org.au", "co.jp", "co.kr",
        "com.br", "com.mx", "co.nz", "co.za", "com.sg"
    )

    private val TRUSTED_DOWNLOAD_DOMAINS = setOf(
        "google.com",
        "googleusercontent.com",
        "googleapis.com",
        "gstatic.com",
        "mediafire.com",
        "mega.nz",
        "gofile.io",
        "pixeldrain.com",
        "dropbox.com",
        "onedrive.live.com",
        "github.com",
        "githubusercontent.com",
        "archive.org",
        "sourceforce.net",
        "sourceforge.net",
        "krakenfiles.com",
        "buzzheavier.com",
        "terabox.com",
        "1024tera.com"
    )

    private val REDIRECT_URL_MARKERS = listOf(
        "/click.php",
        "/pop.php",
        "/popunder",
        "/redirect.php",
        "/out.php",
        "/go.php",
        "subid=",
        "clickid=",
        "zoneid=",
        "banid=",
        "adid=",
        "campaignid="
    )

    fun extractHost(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val lower = url.trim().lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return null
        return runCatching {
            URI(lower).host?.trim('.')?.removePrefix("www.")?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    /**
     * Returns the registrable base domain so subdomains like `cdn.1desiremovies.beer`
     * match `1desiremovies.beer` as the same website.
     */
    fun baseDomain(hostOrUrl: String?): String? {
        val raw = hostOrUrl?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val host: String = (if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) {
            extractHost(raw)
        } else {
            raw.lowercase().trim('.').removePrefix("www.").takeIf { it.isNotBlank() }
        }) ?: return null

        val parts = host.split('.').filter { it.isNotBlank() }
        if (parts.size <= 2) return parts.joinToString(".")
        val lastTwo = "${parts[parts.size - 2]}.${parts.last()}"
        return if (lastTwo in TWO_PART_TLDS && parts.size >= 3) {
            parts.takeLast(3).joinToString(".")
        } else {
            lastTwo
        }
    }

    fun isSameSite(urlA: String?, urlB: String?): Boolean {
        val domainA = baseDomain(urlA) ?: return false
        val domainB = baseDomain(urlB) ?: return false
        return domainA == domainB
    }

    fun isTrustedDownloadHost(url: String?): Boolean {
        val base = baseDomain(url) ?: return false
        return base in TRUSTED_DOWNLOAD_DOMAINS
    }

    fun looksLikeAdRedirectUrl(url: String): Boolean {
        val lower = url.lowercase()
        return REDIRECT_URL_MARKERS.any { lower.contains(it) }
    }

    /**
     * Extracts browser_fallback_url from Android `intent://` URLs so downloads/redirects
     * don't get silently swallowed when an external app isn't installed.
     */
    fun parseIntentFallbackUrl(intentUrl: String): String? {
        if (!intentUrl.startsWith("intent://", ignoreCase = true)) return null
        val fallback = Regex("S\\.browser_fallback_url=([^;]+)", RegexOption.IGNORE_CASE)
            .find(intentUrl)
            ?.groupValues
            ?.getOrNull(1)
            ?: return null
        return runCatching { URLDecoder.decode(fallback, "UTF-8") }
            .getOrNull()
            ?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
    }

    data class RedirectDecision(
        val shouldBlock: Boolean,
        val reason: String? = null,
        val targetHost: String? = null
    )

    fun evaluateNavigation(
        currentUrl: String?,
        targetUrl: String,
        isHttpRedirect: Boolean,
        adBlockEnabled: Boolean,
        redirectGuardEnabled: Boolean,
        customBlockedDomains: Set<String>
    ): RedirectDecision {
        val lower = targetUrl.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return RedirectDecision(shouldBlock = false)
        }

        val targetHost = extractHost(targetUrl) ?: return RedirectDecision(shouldBlock = false)

        // Never block trusted cloud/download hosts like Google Drive or GitHub.
        if (isTrustedDownloadHost(targetUrl) && !matchesDomainSet(targetHost, customBlockedDomains)) {
            return RedirectDecision(shouldBlock = false, targetHost = targetHost)
        }

        // 1. Always block explicit ad/pop-under/custom-blocked domains when Ad Block is on.
        if (adBlockEnabled && AdBlocker.shouldBlock(targetUrl, isMainFrame = true, customBlockedDomains = customBlockedDomains)) {
            return RedirectDecision(
                shouldBlock = true,
                reason = "Blocked ad/redirect domain: $targetHost",
                targetHost = targetHost
            )
        }

        // 2. When Redirect Guard is on, block suspicious cross-domain ad/tracker redirects.
        if (redirectGuardEnabled && !currentUrl.isNullOrBlank() && !isSameSite(currentUrl, targetUrl)) {
            if (isHttpRedirect && looksLikeAdRedirectUrl(targetUrl)) {
                return RedirectDecision(
                    shouldBlock = true,
                    reason = "Blocked auto-redirect to $targetHost",
                    targetHost = targetHost
                )
            }
            if (looksLikeAdRedirectUrl(targetUrl)) {
                return RedirectDecision(
                    shouldBlock = true,
                    reason = "Blocked ad-click redirect to $targetHost",
                    targetHost = targetHost
                )
            }
        }

        return RedirectDecision(shouldBlock = false, targetHost = targetHost)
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

    /**
     * Lightweight JS guard injected into pages when Redirect Guard is enabled:
     * - NEVER breaks window.open() on Google Drive / cloud download hosts!
     * - Allows window.open(url) targeting trusted cloud/download hosts (navigates current tab).
     * - Blocks popup ad windows & invisible full-screen click-jack overlay anchors.
     */
    val POPUP_AND_REDIRECT_GUARD_JS: String = """
        (function() {
          try {
            if (window.__turboRedirectGuardInstalled) return;
            window.__turboRedirectGuardInstalled = true;

            function getBaseDomain(host) {
              if (!host) return '';
              var parts = host.toLowerCase().replace(/^www\./, '').split('.');
              if (parts.length <= 2) return parts.join('.');
              return parts.slice(-2).join('.');
            }

            var trusted = [
              'google.com', 'googleusercontent.com', 'googleapis.com', 'gstatic.com',
              'mediafire.com', 'mega.nz', 'gofile.io', 'pixeldrain.com', 'dropbox.com',
              'onedrive.live.com', 'github.com', 'githubusercontent.com', 'archive.org'
            ];

            var pageDomain = getBaseDomain(location.hostname);
            // Leave trusted download/cloud sites completely untouched so Drive/MediaFire buttons always work!
            if (trusted.indexOf(pageDomain) >= 0) {
              return;
            }

            var origOpen = window.open;
            window.open = function(url) {
              try {
                if (typeof url === 'string' && url.length > 0) {
                  var abs = new URL(url, location.href).href;
                  var h = getBaseDomain(new URL(abs).hostname);
                  var low = abs.toLowerCase();
                  var isDownload = low.indexOf('export=download') >= 0 ||
                    low.indexOf('usercontent.google.com') >= 0 ||
                    low.indexOf('drive.google.com') >= 0 ||
                    /\.(zip|rar|7z|apk|mp4|mkv|mp3|pdf|iso)(\?|$)/i.test(low);
                  if (trusted.indexOf(h) >= 0 || isDownload) {
                    window.location.href = abs;
                    return window;
                  }
                }
              } catch (e) {}
              return null;
            };

            document.addEventListener('click', function(ev) {
              try {
                var target = ev.target;
                if (!target) return;

                // Neutralize invisible fixed/absolute full-screen overlay click-jackers
                var el = target;
                for (var depth = 0; depth < 3 && el && el !== document.body; depth++) {
                  var cs = window.getComputedStyle(el);
                  var isOverlay = (cs.position === 'fixed' || cs.position === 'absolute') &&
                    parseInt(cs.zIndex || '0', 10) >= 999 &&
                    el.offsetWidth >= window.innerWidth * 0.7 &&
                    el.offsetHeight >= window.innerHeight * 0.5;
                  if (isOverlay && (parseFloat(cs.opacity || '1') < 0.15 || cs.backgroundColor === 'rgba(0, 0, 0, 0)')) {
                    ev.preventDefault();
                    ev.stopImmediatePropagation();
                    el.style.pointerEvents = 'none';
                    el.style.display = 'none';
                    return false;
                  }
                  el = el.parentElement;
                }

                // Prevent target="_blank" cross-domain hijack traps from silently replacing this page
                var anchor = target.closest ? target.closest('a[href]') : null;
                if (anchor && anchor.getAttribute('target') === '_blank') {
                  var href = anchor.getAttribute('href') || '';
                  if (/^https?:\/\//i.test(href)) {
                    var linkHost = new URL(href, location.href).hostname;
                    var linkDomain = getBaseDomain(linkHost);
                    if (linkDomain && pageDomain && linkDomain !== pageDomain && trusted.indexOf(linkDomain) < 0) {
                      var lowHref = href.toLowerCase();
                      var isAdParam = lowHref.indexOf('clickid=') >= 0 ||
                        lowHref.indexOf('zoneid=') >= 0 ||
                        lowHref.indexOf('subid=') >= 0 ||
                        lowHref.indexOf('/pop') >= 0;
                      if (isAdParam) {
                        ev.preventDefault();
                        ev.stopImmediatePropagation();
                        return false;
                      }
                    }
                  }
                }
              } catch (inner) {}
            }, true);
          } catch (e) {}
        })();
    """.trimIndent()
}

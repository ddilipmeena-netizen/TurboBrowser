package com.turbobrowser.downloader.browser

import java.net.URI

/**
 * Protects normal browsing against multi-click cross-site ad/pop-under redirects
 * (common on streaming & download sites that bounce users through 2-3 external domains).
 */
object RedirectGuard {

    private val TWO_PART_TLDS = setOf(
        "co.in", "co.uk", "org.uk", "ac.uk", "gov.uk",
        "com.au", "net.au", "org.au", "co.jp", "co.kr",
        "com.br", "com.mx", "co.nz", "co.za", "com.sg"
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
        val host = if (hostOrUrl.isNullOrBlank()) {
            null
        } else if (hostOrUrl.startsWith("http://", true) || hostOrUrl.startsWith("https://", true)) {
            extractHost(hostOrUrl)
        } else {
            hostOrUrl.trim().lowercase().trim('.').removePrefix("www.").takeIf { it.isNotBlank() }
        } ?: return null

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

    fun looksLikeAdRedirectUrl(url: String): Boolean {
        val lower = url.lowercase()
        return REDIRECT_URL_MARKERS.any { lower.contains(it) }
    }

    data class RedirectDecision(
        val shouldBlock: Boolean,
        val reason: String? = null,
        val targetHost: String? = null
    )

    /**
     * Evaluates whether a top-level navigation should be blocked to keep the user on their main website.
     * Deliberately allows normal same-site navigation and legitimate external destinations while
     * blocking known ad/pop-under domains, custom-blocked domains, and suspicious cross-site redirect traps.
     */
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

    /**
     * Lightweight JS guard injected into pages when Redirect Guard is enabled:
     * - Neutralizes window.open() pop-unders/new-tab ad traps.
     * - Blocks invisible full-screen click-jack overlay anchors targeting external domains.
     * - Keeps same-site clicks, buttons, video players, and direct downloads working normally.
     */
    val POPUP_AND_REDIRECT_GUARD_JS: String = """
        (function() {
          try {
            if (window.__turboRedirectGuardInstalled) return;
            window.__turboRedirectGuardInstalled = true;

            window.open = function() {
              return null;
            };

            function getBaseDomain(host) {
              if (!host) return '';
              var parts = host.toLowerCase().replace(/^www\./, '').split('.');
              if (parts.length <= 2) return parts.join('.');
              return parts.slice(-2).join('.');
            }

            var pageDomain = getBaseDomain(location.hostname);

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
                    if (linkDomain && pageDomain && linkDomain !== pageDomain) {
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

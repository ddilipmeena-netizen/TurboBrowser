package com.turbobrowser.downloader.browser

import java.net.URI

/**
 * Pure-Kotlin helper deciding whether a specific website URL should use Desktop Mode.
 * Supports exact subdomain rules (e.g., "drive.google.com") and parent domain rules
 * (e.g., "google.com" covering docs.google.com and drive.google.com).
 */
object DesktopModePolicy {

    fun normalizeDomain(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim().lowercase()
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        val host = runCatching { URI(withScheme).host?.lowercase()?.trim('.') }
            .getOrNull()
            ?: trimmed
                .substringAfter("://")
                .substringBefore('/')
                .substringBefore('?')
                .substringBefore('#')
                .substringBefore(':')
                .trim('.')
        val cleaned = host.removePrefix("www.")
        return cleaned.takeIf { it.contains('.') && !it.contains(' ') }
    }

    fun matchesDomain(urlOrHost: String?, desktopModeDomains: Set<String>): Boolean {
        if (desktopModeDomains.isEmpty()) return false
        val host = normalizeDomain(urlOrHost) ?: return false
        var candidate = host
        while (true) {
            if (candidate in desktopModeDomains) return true
            val dot = candidate.indexOf('.')
            if (dot < 0 || dot >= candidate.length - 1) return false
            candidate = candidate.substring(dot + 1)
        }
    }

    fun isDesktopEnabled(
        url: String?,
        globalDesktop: Boolean,
        desktopModeDomains: Set<String>
    ): Boolean {
        if (globalDesktop) return true
        return matchesDomain(url, desktopModeDomains)
    }
}

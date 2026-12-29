package com.turbobrowser.downloader.engine

/**
 * Pure-Kotlin retry & redirect-prompt policy used after a download link expires
 * or exhausts segment retries.
 */
object ExpiredLinkRetryPolicy {
    const val MAX_AUTO_EXPIRE_RETRIES = 2

    /**
     * Returns how many automatic retries should run before showing the
     * redirect-to-source-site popup, bounded by the user's configured maxRetries.
     */
    fun allowedAutoRetries(userMaxRetries: Int): Int {
        return userMaxRetries.coerceIn(0, MAX_AUTO_EXPIRE_RETRIES)
    }

    fun shouldAutoRetryBeforePrompt(attemptsSoFar: Int, userMaxRetries: Int): Boolean {
        return attemptsSoFar < allowedAutoRetries(userMaxRetries)
    }

    fun retryDelayMs(attemptNumber: Int): Long {
        return when {
            attemptNumber <= 1 -> 1500L
            attemptNumber == 2 -> 3000L
            else -> 4500L
        }
    }

    /**
     * Decides whether the redirect-to-source-site popup should be shown once retries finish.
     */
    fun shouldShowRedirectPopup(
        isExpired: Boolean,
        hasSourcePage: Boolean,
        promptEnabled: Boolean
    ): Boolean {
        if (!promptEnabled) return false
        return isExpired || hasSourcePage
    }
}

package com.turbobrowser.downloader

import com.turbobrowser.downloader.engine.ExpiredLinkRetryPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpiredLinkRetryPolicyTest {

    @Test
    fun capsAutoRetriesAtTwoEvenWhenUserMaxRetriesIsHigher() {
        assertEquals(0, ExpiredLinkRetryPolicy.allowedAutoRetries(0))
        assertEquals(1, ExpiredLinkRetryPolicy.allowedAutoRetries(1))
        assertEquals(2, ExpiredLinkRetryPolicy.allowedAutoRetries(2))
        assertEquals(2, ExpiredLinkRetryPolicy.allowedAutoRetries(5))
        assertEquals(2, ExpiredLinkRetryPolicy.allowedAutoRetries(10))
    }

    @Test
    fun retriesOnlyBeforeThresholdAndBacksOff() {
        assertTrue(ExpiredLinkRetryPolicy.shouldAutoRetryBeforePrompt(attemptsSoFar = 0, userMaxRetries = 5))
        assertTrue(ExpiredLinkRetryPolicy.shouldAutoRetryBeforePrompt(attemptsSoFar = 1, userMaxRetries = 5))
        assertFalse(ExpiredLinkRetryPolicy.shouldAutoRetryBeforePrompt(attemptsSoFar = 2, userMaxRetries = 5))
        assertFalse(ExpiredLinkRetryPolicy.shouldAutoRetryBeforePrompt(attemptsSoFar = 0, userMaxRetries = 0))

        assertEquals(1500L, ExpiredLinkRetryPolicy.retryDelayMs(1))
        assertEquals(3000L, ExpiredLinkRetryPolicy.retryDelayMs(2))
    }

    @Test
    fun redirectPopupRespectsSettingAndSourcePage() {
        assertFalse(ExpiredLinkRetryPolicy.shouldShowRedirectPopup(isExpired = true, hasSourcePage = true, promptEnabled = false))
        assertTrue(ExpiredLinkRetryPolicy.shouldShowRedirectPopup(isExpired = true, hasSourcePage = true, promptEnabled = true))
        assertTrue(ExpiredLinkRetryPolicy.shouldShowRedirectPopup(isExpired = true, hasSourcePage = false, promptEnabled = true))
        assertTrue(ExpiredLinkRetryPolicy.shouldShowRedirectPopup(isExpired = false, hasSourcePage = true, promptEnabled = true))
        assertFalse(ExpiredLinkRetryPolicy.shouldShowRedirectPopup(isExpired = false, hasSourcePage = false, promptEnabled = true))
    }
}

package com.turbobrowser.downloader

import com.turbobrowser.downloader.ads.AdMobConfig
import com.turbobrowser.downloader.ads.StartupAdFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdMobConfigTest {

    @Test
    fun validatesAppIdAndUnitIdFormats() {
        assertTrue(AdMobConfig.isValidAppId("ca-app-pub-3940256099942544~3347511713"))
        assertFalse(AdMobConfig.isValidAppId("ca-app-pub-3940256099942544/1033173712"))
        assertFalse(AdMobConfig.isValidAppId("ca-pub-8612204889921958"))

        assertTrue(AdMobConfig.isValidUnitId("ca-app-pub-3940256099942544/1033173712"))
        assertTrue(AdMobConfig.isValidUnitId("  ca-app-pub-1234567890123456/0987654321  "))
        assertFalse(AdMobConfig.isValidUnitId("ca-app-pub-3940256099942544~3347511713"))
        assertFalse(AdMobConfig.isValidUnitId("ca-pub-8612204889921958"))
        assertFalse(AdMobConfig.isValidUnitId("1307263951"))
    }

    @Test
    fun resolvesSampleIdsWhenTestModeOnOrInputInvalid() {
        val liveUnit = "ca-app-pub-1234567890123456/0987654321"

        assertEquals(
            AdMobConfig.SAMPLE_INTERSTITIAL_ID,
            AdMobConfig.resolveUnitId(liveUnit, StartupAdFormat.INTERSTITIAL, useTestAds = true)
        )
        assertEquals(
            AdMobConfig.SAMPLE_APP_OPEN_ID,
            AdMobConfig.resolveUnitId("", StartupAdFormat.APP_OPEN, useTestAds = false)
        )
        assertEquals(
            AdMobConfig.SAMPLE_BANNER_ID,
            AdMobConfig.resolveUnitId("ca-pub-8612204889921958", StartupAdFormat.BANNER_CARD, useTestAds = false)
        )
        assertEquals(
            liveUnit,
            AdMobConfig.resolveUnitId(" $liveUnit ", StartupAdFormat.INTERSTITIAL, useTestAds = false)
        )
    }

    @Test
    fun providesHelpfulValidationHints() {
        assertNull(AdMobConfig.validationHint(""))
        assertNull(AdMobConfig.validationHint("ca-app-pub-1234567890123456/0987654321"))
        assertTrue(AdMobConfig.validationHint("ca-app-pub-1234567890123456~0987654321")!!.contains("App ID"))
        assertTrue(AdMobConfig.validationHint("ca-pub-8612204889921958")!!.contains("AdSense"))
        assertNotNull(AdMobConfig.validationHint("12345"))
    }

    @Test
    fun detectsSampleIdsAndStoredFormats() {
        assertTrue(AdMobConfig.isSampleAppId(AdMobConfig.SAMPLE_APP_ID))
        assertFalse(AdMobConfig.isSampleAppId("ca-app-pub-1234567890123456~0987654321"))
        assertTrue(AdMobConfig.isSampleUnitId(AdMobConfig.SAMPLE_BANNER_ID))
        assertFalse(AdMobConfig.isSampleUnitId("ca-app-pub-1234567890123456/0987654321"))

        assertEquals(StartupAdFormat.APP_OPEN, StartupAdFormat.fromStored("APP_OPEN"))
        assertEquals(StartupAdFormat.BANNER_CARD, StartupAdFormat.fromStored("banner_card"))
        assertEquals(StartupAdFormat.INTERSTITIAL, StartupAdFormat.fromStored("UNKNOWN"))
    }

    @Test
    fun verifiesConfiguredLiveIds() {
        assertTrue(AdMobConfig.isValidAppId(AdMobConfig.DEFAULT_LIVE_APP_ID))
        assertTrue(AdMobConfig.isValidUnitId(AdMobConfig.DEFAULT_LIVE_AD_UNIT_ID))
        assertFalse(AdMobConfig.isSampleAppId(AdMobConfig.DEFAULT_LIVE_APP_ID))
        assertFalse(AdMobConfig.isSampleUnitId(AdMobConfig.DEFAULT_LIVE_AD_UNIT_ID))
    }
}

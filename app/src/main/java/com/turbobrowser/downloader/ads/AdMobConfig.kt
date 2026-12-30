package com.turbobrowser.downloader.ads

enum class StartupAdFormat(val label: String) {
    INTERSTITIAL("Interstitial"),
    APP_OPEN("App Open"),
    BANNER_CARD("Banner Card");

    companion object {
        fun fromStored(value: String?): StartupAdFormat {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: INTERSTITIAL
        }
    }
}

/**
 * Pure Kotlin validation & ID resolution helpers for Google AdMob.
 * Keeps official Google sample/test IDs in one place so test builds never trigger invalid traffic.
 */
object AdMobConfig {
    const val SAMPLE_APP_ID = "ca-app-pub-3940256099942544~3347511713"
    const val SAMPLE_INTERSTITIAL_ID = "ca-app-pub-3940256099942544/1033173712"
    const val SAMPLE_APP_OPEN_ID = "ca-app-pub-3940256099942544/9257395921"
    const val SAMPLE_BANNER_ID = "ca-app-pub-3940256099942544/6300978111"

    const val DEFAULT_LIVE_APP_ID = "ca-app-pub-8612204889921958~5819149218"
    const val DEFAULT_LIVE_AD_UNIT_ID = "ca-app-pub-8612204889921958/4314495858"

    private val APP_ID_REGEX = Regex("^ca-app-pub-\\d{16}~\\d{10}$")
    private val UNIT_ID_REGEX = Regex("^ca-app-pub-\\d{16}/\\d{10}$")

    fun isValidAppId(raw: String): Boolean = APP_ID_REGEX.matches(raw.trim())

    fun isValidUnitId(raw: String): Boolean = UNIT_ID_REGEX.matches(raw.trim())

    fun sampleUnitIdFor(format: StartupAdFormat): String = when (format) {
        StartupAdFormat.INTERSTITIAL -> SAMPLE_INTERSTITIAL_ID
        StartupAdFormat.APP_OPEN -> SAMPLE_APP_OPEN_ID
        StartupAdFormat.BANNER_CARD -> SAMPLE_BANNER_ID
    }

    /**
     * Resolves the Ad Unit ID to actually request from Google Mobile Ads SDK.
     * Uses Google's official sample/test unit ID whenever [useTestAds] is enabled
     * or when [configuredUnitId] is blank or invalid.
     */
    fun resolveUnitId(
        configuredUnitId: String,
        format: StartupAdFormat,
        useTestAds: Boolean
    ): String {
        val cleaned = configuredUnitId.trim()
        if (useTestAds || !isValidUnitId(cleaned)) {
            return sampleUnitIdFor(format)
        }
        return cleaned
    }

    fun isSampleUnitId(unitId: String): Boolean = unitId.trim().startsWith("ca-app-pub-3940256099942544/")

    fun isSampleAppId(appId: String): Boolean = appId.trim() == SAMPLE_APP_ID

    fun validationHint(raw: String): String? {
        val trimmed = raw.trim()
        return when {
            trimmed.isEmpty() -> null
            isValidUnitId(trimmed) -> null
            isValidAppId(trimmed) -> "That's an App ID (~). Ad Unit IDs use a slash (/)."
            trimmed.startsWith("ca-pub-") -> "That's a web AdSense ID. AdMob Unit IDs start with ca-app-pub- and use /."
            else -> "Expected format: ca-app-pub-1234567890123456/1234567890"
        }
    }
}

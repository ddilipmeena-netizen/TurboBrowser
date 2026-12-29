package com.turbobrowser.downloader.engine

object LinkExpirationDetector {

    data class ExpirationVerdict(
        val isExpired: Boolean,
        val reason: String? = null,
        val httpCode: Int? = null
    )

    private val EXPIRED_HTTP_CODES = setOf(401, 403, 410, 451)

    fun evaluate(
        httpCode: Int,
        contentType: String?,
        expectedMimeType: String?,
        isResuming: Boolean,
        requestedRangeStart: Long = 0L,
        expectedTotalBytes: Long = -1L
    ): ExpirationVerdict {
        if (httpCode in EXPIRED_HTTP_CODES) {
            val message = when (httpCode) {
                401 -> "HTTP 401 • Authorization expired or missing"
                403 -> "HTTP 403 • Link expired or access denied"
                410 -> "HTTP 410 • Download link is gone/expired"
                451 -> "HTTP 451 • Resource unavailable"
                else -> "HTTP $httpCode • Link expired"
            }
            return ExpirationVerdict(isExpired = true, reason = message, httpCode = httpCode)
        }

        if (httpCode == 416 && isResuming && expectedTotalBytes > 0L && requestedRangeStart < expectedTotalBytes) {
            return ExpirationVerdict(
                isExpired = true,
                reason = "HTTP 416 • File changed or range no longer valid",
                httpCode = httpCode
            )
        }

        val cleanMime = contentType?.substringBefore(';')?.trim()?.lowercase()
        val cleanExpected = expectedMimeType?.substringBefore(';')?.trim()?.lowercase()
        if (
            cleanMime == "text/html" &&
            cleanExpected != null &&
            cleanExpected != "text/html" &&
            !cleanExpected.startsWith("text/")
        ) {
            return ExpirationVerdict(
                isExpired = true,
                reason = "Server returned an HTML page instead of file (link expired or login required)",
                httpCode = httpCode
            )
        }

        return ExpirationVerdict(isExpired = false)
    }

    fun isRetryableHttpCode(httpCode: Int): Boolean {
        return httpCode == 408 || httpCode == 429 || httpCode == 500 || httpCode == 502 || httpCode == 503 || httpCode == 504
    }

    fun hasSignedUrlHints(url: String): Boolean {
        val lower = url.lowercase()
        return listOf(
            "expires=",
            "expire=",
            "x-amz-expires=",
            "x-amz-signature=",
            "signature=",
            "sig=",
            "token=",
            "auth=",
            "hdnts=",
            "exp="
        ).any { lower.contains(it) }
    }
}

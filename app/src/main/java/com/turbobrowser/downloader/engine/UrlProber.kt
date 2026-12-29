package com.turbobrowser.downloader.engine

import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLDecoder

data class ProbeResult(
    val finalUrl: String,
    val fileName: String,
    val mimeType: String?,
    val totalBytes: Long,
    val supportsRanges: Boolean,
    val eTag: String?,
    val lastModified: String?,
    val httpCode: Int,
    val isExpired: Boolean = false,
    val expirationReason: String? = null
)

class UrlProber(private val client: OkHttpClient) {

    fun probe(
        url: String,
        userAgent: String? = null,
        referer: String? = null,
        cookies: String? = null,
        expectedMimeType: String? = null
    ): ProbeResult {
        val resolvedInputUrl = if (GoogleDriveResolver.isGoogleDriveUrl(url)) {
            GoogleDriveResolver.toDirectDownloadUrl(url)
        } else {
            url
        }
        return probeInternal(
            url = resolvedInputUrl,
            userAgent = userAgent,
            referer = referer,
            cookies = cookies,
            expectedMimeType = expectedMimeType,
            allowDriveRetry = true
        )
    }

    private fun probeInternal(
        url: String,
        userAgent: String?,
        referer: String?,
        cookies: String?,
        expectedMimeType: String?,
        allowDriveRetry: Boolean
    ): ProbeResult {
        // First try HEAD to avoid unnecessary body transfer.
        val headRequest = buildRequest(url, userAgent, referer, cookies) {
            head()
        }
        val headResult = runCatching {
            client.newCall(headRequest).execute().use { response ->
                val code = response.code
                val contentType = response.header("Content-Type")
                val expiration = LinkExpirationDetector.evaluate(
                    httpCode = code,
                    contentType = contentType,
                    expectedMimeType = expectedMimeType,
                    isResuming = false
                )
                if (expiration.isExpired) {
                    return ProbeResult(
                        finalUrl = response.request.url.toString(),
                        fileName = guessFileName(response.request.url.toString(), response.header("Content-Disposition"), contentType),
                        mimeType = contentType?.substringBefore(';')?.trim(),
                        totalBytes = -1L,
                        supportsRanges = false,
                        eTag = response.header("ETag"),
                        lastModified = response.header("Last-Modified"),
                        httpCode = code,
                        isExpired = true,
                        expirationReason = expiration.reason
                    )
                }

                if (code in 200..299) {
                    val contentLength = response.header("Content-Length")?.toLongOrNull() ?: -1L
                    val acceptRanges = response.header("Accept-Ranges")?.lowercase()
                    val supportsRanges = acceptRanges == "bytes"
                    val finalUrl = response.request.url.toString()
                    val fileName = guessFileName(finalUrl, response.header("Content-Disposition"), contentType)
                    ProbeResult(
                        finalUrl = finalUrl,
                        fileName = fileName,
                        mimeType = contentType?.substringBefore(';')?.trim(),
                        totalBytes = contentLength,
                        supportsRanges = supportsRanges,
                        eTag = response.header("ETag"),
                        lastModified = response.header("Last-Modified"),
                        httpCode = code
                    )
                } else {
                    null
                }
            }
        }.getOrNull()

        // If HEAD succeeded AND gave us both size and range confirmation (and not a Google Drive HTML page), return right away.
        val headIsHtml = headResult?.mimeType?.contains("text/html", ignoreCase = true) == true
        if (headResult != null && headResult.totalBytes > 0L && headResult.supportsRanges && !headIsHtml) {
            return headResult
        }

        // Fallback: GET with Range: bytes=0-0 (many CDNs omit Accept-Ranges on HEAD or reject HEAD).
        val rangeRequest = buildRequest(url, userAgent, referer, cookies) {
            if (!GoogleDriveResolver.isGoogleDriveUrl(url) || !headIsHtml) {
                header("Range", "bytes=0-0")
            }
            get()
        }
        return client.newCall(rangeRequest).execute().use { response ->
            val code = response.code
            val contentType = response.header("Content-Type")
            val finalUrl = response.request.url.toString()

            // Handle Google Drive large-file HTML virus-scan warning page automatically.
            if (allowDriveRetry &&
                GoogleDriveResolver.isGoogleDriveUrl(finalUrl) &&
                contentType?.contains("text/html", ignoreCase = true) == true &&
                code in 200..299
            ) {
                val html = runCatching { response.body?.string().orEmpty() }.getOrDefault("")
                val confirmedUrl = GoogleDriveResolver.parseConfirmationUrl(html, finalUrl)
                if (!confirmedUrl.isNullOrBlank() && confirmedUrl != finalUrl) {
                    val setCookies = response.headers("Set-Cookie")
                        .map { it.substringBefore(';') }
                        .filter { it.isNotBlank() }
                    val mergedCookies = listOfNotNull(cookies?.takeIf { it.isNotBlank() }, setCookies.joinToString("; ").takeIf { it.isNotBlank() })
                        .joinToString("; ")
                        .takeIf { it.isNotBlank() }
                    return@use probeInternal(
                        url = confirmedUrl,
                        userAgent = userAgent,
                        referer = finalUrl,
                        cookies = mergedCookies,
                        expectedMimeType = expectedMimeType,
                        allowDriveRetry = false
                    )
                }
            }

            val fileName = guessFileName(finalUrl, response.header("Content-Disposition"), contentType)
            val eTag = response.header("ETag") ?: headResult?.eTag
            val lastModified = response.header("Last-Modified") ?: headResult?.lastModified

            val expiration = LinkExpirationDetector.evaluate(
                httpCode = code,
                contentType = contentType,
                expectedMimeType = expectedMimeType,
                isResuming = false
            )
            if (expiration.isExpired) {
                return@use ProbeResult(
                    finalUrl = finalUrl,
                    fileName = fileName,
                    mimeType = contentType?.substringBefore(';')?.trim(),
                    totalBytes = -1L,
                    supportsRanges = false,
                    eTag = eTag,
                    lastModified = lastModified,
                    httpCode = code,
                    isExpired = true,
                    expirationReason = expiration.reason
                )
            }

            if (code == 206) {
                val contentRange = response.header("Content-Range")
                val totalFromRange = parseTotalFromContentRange(contentRange)
                ProbeResult(
                    finalUrl = finalUrl,
                    fileName = fileName,
                    mimeType = contentType?.substringBefore(';')?.trim(),
                    totalBytes = totalFromRange ?: headResult?.totalBytes ?: -1L,
                    supportsRanges = true,
                    eTag = eTag,
                    lastModified = lastModified,
                    httpCode = code
                )
            } else {
                val contentLength = response.header("Content-Length")?.toLongOrNull()
                    ?: headResult?.totalBytes
                    ?: -1L
                val acceptRanges = response.header("Accept-Ranges")?.lowercase() == "bytes"
                ProbeResult(
                    finalUrl = finalUrl,
                    fileName = fileName,
                    mimeType = contentType?.substringBefore(';')?.trim(),
                    totalBytes = contentLength,
                    supportsRanges = acceptRanges,
                    eTag = eTag,
                    lastModified = lastModified,
                    httpCode = code
                )
            }
        }
    }

    private inline fun buildRequest(
        url: String,
        userAgent: String?,
        referer: String?,
        cookies: String?,
        customize: Request.Builder.() -> Unit
    ): Request {
        val builder = Request.Builder()
            .url(url)
            .header("Accept-Encoding", "identity")
            .header("User-Agent", userAgent?.takeIf { it.isNotBlank() } ?: HttpClientProvider.DEFAULT_MOBILE_USER_AGENT)
        referer?.takeIf { it.isNotBlank() }?.let { builder.header("Referer", it) }
        cookies?.takeIf { it.isNotBlank() }?.let { builder.header("Cookie", it) }
        builder.customize()
        return builder.build()
    }

    companion object {
        fun parseTotalFromContentRange(header: String?): Long? {
            if (header.isNullOrBlank()) return null
            // Format: bytes 0-0/12345 or bytes 0-0/*
            val slashIdx = header.lastIndexOf('/')
            if (slashIdx < 0 || slashIdx >= header.length - 1) return null
            val totalStr = header.substring(slashIdx + 1).trim()
            if (totalStr == "*") return null
            return totalStr.toLongOrNull()
        }

        fun guessFileName(url: String, contentDisposition: String?, mimeType: String?): String {
            // 1. RFC 5987 filename*=UTF-8''...
            if (!contentDisposition.isNullOrBlank()) {
                val rfc5987 = Regex("filename\\*\\s*=\\s*UTF-8''([^;]+)", RegexOption.IGNORE_CASE)
                    .find(contentDisposition)
                    ?.groupValues
                    ?.getOrNull(1)
                if (!rfc5987.isNullOrBlank()) {
                    val decoded = runCatching { URLDecoder.decode(rfc5987.trim('"'), "UTF-8") }.getOrDefault(rfc5987)
                    val safe = sanitizeFileName(decoded)
                    if (safe.isNotBlank()) return safe
                }

                // 2. Standard filename="..."
                val standard = Regex("filename\\s*=\\s*\"?([^\";]+)\"?", RegexOption.IGNORE_CASE)
                    .find(contentDisposition)
                    ?.groupValues
                    ?.getOrNull(1)
                if (!standard.isNullOrBlank()) {
                    val safe = sanitizeFileName(standard.trim())
                    if (safe.isNotBlank()) return safe
                }
            }

            // 3. URL path segment
            val pathPart = url.substringBefore('?').substringBefore('#')
            val rawSegment = pathPart.substringAfterLast('/')
            if (rawSegment.isNotBlank()) {
                val decoded = runCatching { URLDecoder.decode(rawSegment, "UTF-8") }.getOrDefault(rawSegment)
                val safe = sanitizeFileName(decoded)
                if (safe.isNotBlank() && safe.contains('.')) return safe
                if (safe.isNotBlank()) {
                    val ext = extensionForMimeType(mimeType)
                    return if (ext != null) "$safe.$ext" else safe
                }
            }

            // 4. Fallback name
            val ext = extensionForMimeType(mimeType) ?: "bin"
            return "download_${System.currentTimeMillis()}.$ext"
        }

        fun sanitizeFileName(name: String): String {
            return name
                .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
                .trim()
                .trim('.')
                .take(180)
        }

        fun extensionForMimeType(mimeType: String?): String? {
            val clean = mimeType?.substringBefore(';')?.trim()?.lowercase() ?: return null
            return when (clean) {
                "video/mp4" -> "mp4"
                "video/x-matroska" -> "mkv"
                "video/webm" -> "webm"
                "audio/mpeg" -> "mp3"
                "audio/mp4" -> "m4a"
                "audio/ogg" -> "ogg"
                "application/pdf" -> "pdf"
                "application/zip" -> "zip"
                "application/x-rar-compressed", "application/vnd.rar" -> "rar"
                "application/x-7z-compressed" -> "7z"
                "application/vnd.android.package-archive" -> "apk"
                "image/jpeg" -> "jpg"
                "image/png" -> "png"
                "image/webp" -> "webp"
                "application/gzip" -> "gz"
                else -> null
            }
        }
    }
}

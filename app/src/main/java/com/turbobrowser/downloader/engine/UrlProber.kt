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

            val probedName = guessFileName(finalUrl, response.header("Content-Disposition"), contentType)
            val fileName = chooseBestFileName(
                existingName = headResult?.fileName,
                probedName = probedName,
                mimeType = contentType
            )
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

        private val GENERIC_BASE_NAMES = setOf(
            "download", "uc", "file", "index", "view", "get",
            "open", "stream", "export", "attachment", "content",
            "media", "dl", "unknown", "redirect", "bin"
        )

        fun isGenericFileName(name: String?): Boolean {
            if (name.isNullOrBlank()) return true
            val clean = sanitizeFileName(name).lowercase()
            if (clean.isEmpty()) return true
            val base = clean.substringBeforeLast('.')
            if (base in GENERIC_BASE_NAMES) return true
            return base.startsWith("download_") && base.removePrefix("download_").all { it.isDigit() }
        }

        fun chooseBestFileName(
            existingName: String?,
            probedName: String?,
            mimeType: String?
        ): String {
            val cleanExisting = existingName?.takeIf { it.isNotBlank() }?.let { sanitizeFileName(it) }
            val cleanProbed = probedName?.takeIf { it.isNotBlank() }?.let { sanitizeFileName(it) }
            val chosen = when {
                !cleanExisting.isNullOrBlank() && !isGenericFileName(cleanExisting) -> cleanExisting
                !cleanProbed.isNullOrBlank() && !isGenericFileName(cleanProbed) -> cleanProbed
                !cleanExisting.isNullOrBlank() -> cleanExisting
                !cleanProbed.isNullOrBlank() -> cleanProbed
                else -> "download_${System.currentTimeMillis()}.${extensionForMimeType(mimeType) ?: "bin"}"
            }
            if (!chosen.contains('.')) {
                val ext = extensionForMimeType(mimeType)
                if (ext != null) return "$chosen.$ext"
            }
            return chosen
        }

        fun guessFileName(url: String, contentDisposition: String?, mimeType: String?): String {
            // 1. Direct HTTP Content-Disposition header
            extractFromContentDisposition(contentDisposition)?.let { return it }

            // 2. Signed URL response-content-disposition / rscd / filename query parameters
            listOf("response-content-disposition", "rscd").forEach { key ->
                val raw = extractQueryParam(url, key)
                if (!raw.isNullOrBlank()) {
                    extractFromContentDisposition(raw)?.let { return it }
                }
            }
            listOf("filename", "file", "name", "title", "attname", "fn", "dl").forEach { key ->
                val raw = extractQueryParam(url, key)
                if (!raw.isNullOrBlank()) {
                    val safe = sanitizeFileName(raw)
                    if (safe.isNotBlank() && !isGenericFileName(safe)) {
                        if (safe.contains('.')) return safe
                        val ext = extensionForMimeType(mimeType)
                        return if (ext != null) "$safe.$ext" else safe
                    }
                }
            }

            // 3. URL path segment (avoid returning generic "/download" or "/uc" when possible)
            val pathPart = url.substringBefore('?').substringBefore('#')
            val rawSegment = pathPart.substringAfterLast('/')
            if (rawSegment.isNotBlank()) {
                val decoded = runCatching { URLDecoder.decode(rawSegment, "UTF-8") }.getOrDefault(rawSegment)
                val safe = sanitizeFileName(decoded)
                if (safe.isNotBlank() && !isGenericFileName(safe)) {
                    if (safe.contains('.')) return safe
                    val ext = extensionForMimeType(mimeType)
                    return if (ext != null) "$safe.$ext" else safe
                }
            }

            // 4. Fallback name
            val ext = extensionForMimeType(mimeType) ?: "bin"
            return "download_${System.currentTimeMillis()}.$ext"
        }

        private fun extractFromContentDisposition(header: String?): String? {
            if (header.isNullOrBlank()) return null

            // RFC 5987: filename*=utf-8'en'Encoded%20Name.mp4 OR filename*=UTF-8''Encoded%20Name.mp4
            val rfc5987 = Regex("filename\\*\\s*=\\s*[a-zA-Z0-9_-]*'[^']*'([^;]+)", RegexOption.IGNORE_CASE)
                .find(header)
                ?.groupValues
                ?.getOrNull(1)
            if (!rfc5987.isNullOrBlank()) {
                val decoded = runCatching { URLDecoder.decode(rfc5987.trim().trim('"'), "UTF-8") }.getOrDefault(rfc5987)
                val safe = sanitizeFileName(decoded)
                if (safe.isNotBlank()) return safe
            }

            // Standard: filename="My File.mp4" or filename=My_File.mp4 (also decode %20 if present)
            val standard = Regex("filename\\s*=\\s*\"?([^\";]+)\"?", RegexOption.IGNORE_CASE)
                .find(header)
                ?.groupValues
                ?.getOrNull(1)
            if (!standard.isNullOrBlank()) {
                val trimmed = standard.trim().trim('"')
                val decoded = if (trimmed.contains('%')) {
                    runCatching { URLDecoder.decode(trimmed, "UTF-8") }.getOrDefault(trimmed)
                } else {
                    trimmed
                }
                val safe = sanitizeFileName(decoded)
                if (safe.isNotBlank()) return safe
            }
            return null
        }

        private fun extractQueryParam(url: String, key: String): String? {
            val query = url.substringAfter('?', "").substringBefore('#')
            if (query.isEmpty()) return null
            for (pair in query.split('&')) {
                val idx = pair.indexOf('=')
                if (idx <= 0) continue
                val k = pair.substring(0, idx)
                if (k.equals(key, ignoreCase = true)) {
                    val v = pair.substring(idx + 1)
                    return runCatching { URLDecoder.decode(v, "UTF-8") }.getOrDefault(v)
                }
            }
            return null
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
                "video/x-msvideo" -> "avi"
                "video/quicktime" -> "mov"
                "audio/mpeg" -> "mp3"
                "audio/mp4" -> "m4a"
                "audio/ogg" -> "ogg"
                "audio/flac" -> "flac"
                "audio/wav", "audio/x-wav" -> "wav"
                "application/pdf" -> "pdf"
                "application/epub+zip" -> "epub"
                "application/zip" -> "zip"
                "application/x-rar-compressed", "application/vnd.rar" -> "rar"
                "application/x-7z-compressed" -> "7z"
                "application/vnd.android.package-archive" -> "apk"
                "image/jpeg" -> "jpg"
                "image/png" -> "png"
                "image/webp" -> "webp"
                "application/gzip" -> "gz"
                "text/plain" -> "txt"
                else -> null
            }
        }
    }
}

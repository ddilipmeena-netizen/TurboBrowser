package com.turbobrowser.downloader.engine

import com.turbobrowser.downloader.data.model.DownloadTaskEntity

sealed class RefreshValidationResult {
    data class Compatible(
        val probe: ProbeResult,
        val exactMatch: Boolean,
        val note: String
    ) : RefreshValidationResult()

    data class Mismatch(
        val probe: ProbeResult,
        val reason: String
    ) : RefreshValidationResult()

    data class NoRangeSupport(
        val probe: ProbeResult,
        val reason: String
    ) : RefreshValidationResult()

    data class StillExpired(
        val reason: String,
        val httpCode: Int?
    ) : RefreshValidationResult()

    data class NetworkError(
        val message: String
    ) : RefreshValidationResult()
}

object RefreshValidator {

    fun validate(existingTask: DownloadTaskEntity, probe: ProbeResult): RefreshValidationResult {
        if (probe.isExpired) {
            return RefreshValidationResult.StillExpired(
                reason = probe.expirationReason ?: "The new link also appears expired or blocked",
                httpCode = probe.httpCode
            )
        }

        if (probe.httpCode !in 200..299) {
            return RefreshValidationResult.NetworkError("Server returned HTTP ${probe.httpCode}")
        }

        if (existingTask.totalBytes > 0L && probe.totalBytes > 0L && existingTask.totalBytes != probe.totalBytes) {
            return RefreshValidationResult.Mismatch(
                probe = probe,
                reason = "File size changed (expected ${existingTask.totalBytes} bytes, new link has ${probe.totalBytes} bytes)."
            )
        }

        val eTagKnown = !existingTask.eTag.isNullOrBlank() && !probe.eTag.isNullOrBlank()
        val eTagMatches = eTagKnown && normalizeETag(existingTask.eTag!!) == normalizeETag(probe.eTag!!)
        if (eTagKnown && !eTagMatches) {
            // If size matches and ETag differs (some CDNs emit per-edge ETags), warn the user explicitly
            // only if it's a strong ETag; weak ETags can vary across servers.
            val bothStrong = !existingTask.eTag!!.startsWith("W/") && !probe.eTag!!.startsWith("W/")
            if (bothStrong && existingTask.totalBytes <= 0L) {
                return RefreshValidationResult.Mismatch(
                    probe = probe,
                    reason = "Server ETag changed and total size could not be confirmed."
                )
            }
        }

        if (existingTask.downloadedBytes > 0L && !probe.supportsRanges) {
            return RefreshValidationResult.NoRangeSupport(
                probe = probe,
                reason = "This new link does not support byte-range resuming (Accept-Ranges: bytes). You can restart from 0% or try another mirror."
            )
        }

        val exactMatch = (existingTask.totalBytes > 0L && probe.totalBytes == existingTask.totalBytes) &&
            (!eTagKnown || eTagMatches)

        val note = when {
            exactMatch && eTagMatches -> "Verified exact match (size + ETag). Ready to resume!"
            exactMatch -> "File size matches (${probe.totalBytes} bytes). Ready to resume!"
            else -> "Link is active and supports resuming."
        }

        return RefreshValidationResult.Compatible(
            probe = probe,
            exactMatch = exactMatch,
            note = note
        )
    }

    private fun normalizeETag(value: String): String =
        value.trim().removePrefix("W/").trim('"')
}

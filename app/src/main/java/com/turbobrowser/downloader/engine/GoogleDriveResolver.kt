package com.turbobrowser.downloader.engine

import java.net.URLEncoder

/**
 * Resolves Google Drive share links and large-file virus-scan confirmation HTML pages
 * into direct downloadable URLs compatible with multi-connection HTTP Range requests.
 */
object GoogleDriveResolver {

    private val DRIVE_HOST_MARKERS = listOf(
        "drive.google.com",
        "drive.usercontent.google.com",
        "docs.google.com"
    )

    private val FILE_ID_PATH_REGEX = Regex("/file/d/([a-zA-Z0-9_-]{10,})")
    private val FILE_ID_QUERY_REGEX = Regex("[?&]id=([a-zA-Z0-9_-]{10,})")
    private val FORM_ACTION_REGEX = Regex(
        "<form[^>]*action=\"([^\"]+)\"[^>]*>(.*?)</form>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val HIDDEN_INPUT_REGEX = Regex(
        "<input[^>]*name=\"([^\"]+)\"[^>]*value=\"([^\"]*)\"[^>]*>",
        RegexOption.IGNORE_CASE
    )
    private val HIDDEN_INPUT_REVERSED_REGEX = Regex(
        "<input[^>]*value=\"([^\"]*)\"[^>]*name=\"([^\"]+)\"[^>]*>",
        RegexOption.IGNORE_CASE
    )
    private val CONFIRM_HREF_REGEX = Regex(
        "href=\"(/uc\\?export=download[^\"]+)\"",
        RegexOption.IGNORE_CASE
    )

    fun isGoogleDriveUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.lowercase()
        return DRIVE_HOST_MARKERS.any { lower.contains(it) }
    }

    fun extractFileId(url: String?): String? {
        if (url.isNullOrBlank()) return null
        if (!isGoogleDriveUrl(url)) return null
        return FILE_ID_PATH_REGEX.find(url)?.groupValues?.getOrNull(1)
            ?: FILE_ID_QUERY_REGEX.find(url)?.groupValues?.getOrNull(1)
    }

    /**
     * Converts a Google Drive view/share/open URL into a direct download URL.
     * Leaves non-Drive URLs and already-confirmed usercontent URLs untouched.
     */
    fun toDirectDownloadUrl(url: String): String {
        if (!isGoogleDriveUrl(url)) return url
        val lower = url.lowercase()
        // Already a direct usercontent URL with confirm token
        if (lower.contains("drive.usercontent.google.com/download") && lower.contains("confirm=")) {
            return url
        }
        val fileId = extractFileId(url) ?: return url
        return "https://drive.usercontent.google.com/download?id=$fileId&export=download&confirm=t"
    }

    /**
     * Parses Google Drive's large-file "Google Drive can't scan this file for viruses" HTML page
     * and returns the confirmed direct download URL, or null if not a confirmation page.
     */
    fun parseConfirmationUrl(html: String, originalUrl: String): String? {
        if (html.isBlank()) return null

        // 1. Modern Google Drive <form id="download-form" action="https://drive.usercontent.google.com/download">
        FORM_ACTION_REGEX.findAll(html).forEach { formMatch ->
            val rawAction = formMatch.groupValues[1].replace("&amp;", "&")
            val formBody = formMatch.groupValues[2]
            if (rawAction.contains("download", ignoreCase = true) || rawAction.contains("usercontent", ignoreCase = true)) {
                val params = LinkedHashMap<String, String>()
                HIDDEN_INPUT_REGEX.findAll(formBody).forEach { m ->
                    params[m.groupValues[1]] = m.groupValues[2].replace("&amp;", "&")
                }
                HIDDEN_INPUT_REVERSED_REGEX.findAll(formBody).forEach { m ->
                    val key = m.groupValues[2]
                    if (!params.containsKey(key)) {
                        params[key] = m.groupValues[1].replace("&amp;", "&")
                    }
                }
                if (params.containsKey("id") || params.containsKey("confirm") || params.containsKey("uuid")) {
                    val base = if (rawAction.startsWith("http", ignoreCase = true)) {
                        rawAction.substringBefore('?')
                    } else {
                        "https://drive.usercontent.google.com/download"
                    }
                    val query = params.entries.joinToString("&") { (k, v) ->
                        "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
                    }
                    return "$base?$query"
                }
            }
        }

        // 2. Legacy /uc?export=download&confirm=... link
        CONFIRM_HREF_REGEX.find(html)?.let { match ->
            val path = match.groupValues[1].replace("&amp;", "&")
            return "https://drive.google.com$path"
        }

        // 3. Fallback using extracted fileId if Google returned the virus-scan warning text
        if (html.contains("uc-download-link", ignoreCase = true) ||
            html.contains("download-form", ignoreCase = true) ||
            html.contains("can't scan this file", ignoreCase = true) ||
            html.contains("cannot scan this file", ignoreCase = true)
        ) {
            val fileId = extractFileId(originalUrl)
            if (fileId != null) {
                return "https://drive.usercontent.google.com/download?id=$fileId&export=download&confirm=t"
            }
        }

        return null
    }
}

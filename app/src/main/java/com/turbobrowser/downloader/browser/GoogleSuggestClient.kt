package com.turbobrowser.downloader.browser

import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

/**
 * Fetches live Google search autocomplete suggestions using the lightweight
 * Firefox-format suggest endpoint: ["query", ["suggestion 1", "suggestion 2", ...]].
 */
class GoogleSuggestClient(private val client: OkHttpClient) {

    fun fetchSuggestions(query: String, languageCode: String = "en", maxResults: Int = 6): List<String> {
        val clean = query.trim()
        if (clean.length < 2) return emptyList()
        // Don't send raw URLs to Google autocomplete.
        if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) return emptyList()

        val encoded = URLEncoder.encode(clean, "UTF-8")
        val hl = if (languageCode == "hi") "hi" else "en"
        val url = "https://suggestqueries.google.com/complete/search?client=firefox&hl=$hl&q=$encoded"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/128.0.0.0 Mobile Safari/537.36")
            .get()
            .build()

        return runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val body = response.body?.string().orEmpty()
                parseResponse(body, maxResults)
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        /**
         * Pure-Kotlin parser for Google Suggest JSON array:
         * `["query",["s1","s2","s3"],...]`
         * Avoids org.json so it runs cleanly in JVM unit tests as well as on Android.
         */
        fun parseResponse(json: String, maxResults: Int = 6): List<String> {
            if (json.isBlank()) return emptyList()
            // Find the start of the second array: `["...", [`
            val firstCommaBracket = findSecondArrayStart(json) ?: return emptyList()
            val results = ArrayList<String>(maxResults)
            var i = firstCommaBracket + 1
            val n = json.length

            while (i < n && results.size < maxResults) {
                // Skip whitespace and commas
                while (i < n && (json[i] == ' ' || json[i] == '\t' || json[i] == '\n' || json[i] == '\r' || json[i] == ',')) {
                    i++
                }
                if (i >= n || json[i] == ']') break
                if (json[i] != '"') break

                i++ // skip opening quote
                val sb = StringBuilder()
                while (i < n) {
                    val ch = json[i]
                    if (ch == '\\' && i + 1 < n) {
                        val next = json[i + 1]
                        when (next) {
                            '"' -> { sb.append('"'); i += 2 }
                            '\\' -> { sb.append('\\'); i += 2 }
                            '/' -> { sb.append('/'); i += 2 }
                            'n' -> { sb.append(' '); i += 2 }
                            'r' -> { sb.append(' '); i += 2 }
                            't' -> { sb.append(' '); i += 2 }
                            'u' -> {
                                if (i + 5 < n) {
                                    val hex = json.substring(i + 2, i + 6)
                                    val codePoint = hex.toIntOrNull(16)
                                    if (codePoint != null) {
                                        sb.append(codePoint.toChar())
                                    }
                                    i += 6
                                } else {
                                    i += 2
                                }
                            }
                            else -> { sb.append(next); i += 2 }
                        }
                    } else if (ch == '"') {
                        i++ // skip closing quote
                        break
                    } else {
                        sb.append(ch)
                        i++
                    }
                }
                val item = sb.toString().trim()
                if (item.isNotEmpty()) {
                    results.add(item)
                }
            }
            return results
        }

        private fun findSecondArrayStart(json: String): Int? {
            var i = 0
            val n = json.length
            var inString = false
            var escaped = false
            var depth = 0
            while (i < n) {
                val c = json[i]
                if (inString) {
                    if (escaped) {
                        escaped = false
                    } else if (c == '\\') {
                        escaped = true
                    } else if (c == '"') {
                        inString = false
                    }
                } else {
                    when (c) {
                        '"' -> inString = true
                        '[' -> {
                            depth++
                            if (depth == 2) return i
                        }
                        ']' -> depth--
                    }
                }
                i++
            }
            return null
        }
    }
}

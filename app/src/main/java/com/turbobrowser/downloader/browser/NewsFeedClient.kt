package com.turbobrowser.downloader.browser

import okhttp3.OkHttpClient
import okhttp3.Request

enum class NewsLanguage(val code: String, val label: String, val rssUrl: String) {
    ENGLISH("en", "English", "https://news.google.com/rss?hl=en-IN&gl=IN&ceid=IN:en"),
    HINDI("hi", "हिन्दी", "https://news.google.com/rss?hl=hi&gl=IN&ceid=IN:hi")
}

data class NewsArticle(
    val title: String,
    val url: String,
    val source: String,
    val publishedAt: String
)

/**
 * Fetches and parses latest India news headlines from Google News RSS
 * in both English and Hindi with zero API key requirement.
 */
class NewsFeedClient(private val client: OkHttpClient) {

    fun fetchNews(language: NewsLanguage, maxItems: Int = 15): List<NewsArticle> {
        val request = Request.Builder()
            .url(language.rssUrl)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/128.0.0.0 Mobile Safari/537.36")
            .get()
            .build()

        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("News feed returned HTTP ${response.code}")
            }
            val xml = response.body?.string().orEmpty()
            parseRss(xml, maxItems)
        }
    }

    companion object {
        private val ITEM_REGEX = Regex("<item\\b[^>]*>(.*?)</item>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        private val TITLE_REGEX = Regex("<title\\b[^>]*>(.*?)</title>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        private val LINK_REGEX = Regex("<link\\b[^>]*>(.*?)</link>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        private val SOURCE_REGEX = Regex("<source\\b[^>]*>(.*?)</source>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        private val PUBDATE_REGEX = Regex("<pubDate\\b[^>]*>(.*?)</pubDate>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

        fun parseRss(xml: String, maxItems: Int = 15): List<NewsArticle> {
            if (xml.isBlank()) return emptyList()
            val items = ArrayList<NewsArticle>(maxItems)
            val seenLinks = HashSet<String>()
            for (match in ITEM_REGEX.findAll(xml)) {
                if (items.size >= maxItems) break
                val block = match.groupValues[1]
                val rawTitle = extractTag(TITLE_REGEX, block)
                val link = extractTag(LINK_REGEX, block)
                val source = extractTag(SOURCE_REGEX, block)
                val pubDate = extractTag(PUBDATE_REGEX, block)

                if (rawTitle.isBlank() || link.isBlank()) continue
                if (!link.startsWith("http://", true) && !link.startsWith("https://", true)) continue
                if (!seenLinks.add(link)) continue

                // Google News RSS often appends " - Source Name" at the end of <title>
                val cleanTitle = if (source.isNotBlank() && rawTitle.endsWith(" - $source")) {
                    rawTitle.removeSuffix(" - $source").trim()
                } else {
                    rawTitle
                }

                items.add(
                    NewsArticle(
                        title = cleanTitle,
                        url = link,
                        source = source.ifBlank { RedirectGuard.baseDomain(link) ?: "News" },
                        publishedAt = formatShortPubDate(pubDate)
                    )
                )
            }
            return items
        }

        private fun extractTag(regex: Regex, block: String): String {
            val raw = regex.find(block)?.groupValues?.getOrNull(1) ?: return ""
            val unwrapped = raw.trim()
                .removePrefix("<![CDATA[")
                .removeSuffix("]]>")
                .trim()
            return decodeHtmlEntities(unwrapped)
        }

        fun formatShortPubDate(pubDate: String): String {
            if (pubDate.isBlank()) return ""
            // Format: "Tue, 29 Dec 2026 07:10:00 GMT" -> "29 Dec, 07:10"
            val parts = pubDate.substringAfter(',').trim().split(' ').filter { it.isNotBlank() }
            return if (parts.size >= 4) {
                val timeShort = parts[3].take(5)
                "${parts[0]} ${parts[1]}, $timeShort"
            } else {
                pubDate.take(20)
            }
        }

        fun decodeHtmlEntities(text: String): String {
            return text
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&#x27;", "'")
                .replace("&#8217;", "’")
                .replace("&#8216;", "‘")
                .replace("&#8220;", "“")
                .replace("&#8221;", "”")
                .replace("&#8211;", "–")
                .replace("&#8212;", "—")
                .replace("&nbsp;", " ")
        }
    }
}

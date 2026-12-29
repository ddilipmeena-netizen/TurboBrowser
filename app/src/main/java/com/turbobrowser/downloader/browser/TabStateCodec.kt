package com.turbobrowser.downloader.browser

import java.net.URLDecoder
import java.net.URLEncoder

data class PersistedTab(
    val id: String,
    val title: String,
    val url: String,
    val mainSiteUrl: String?,
    val mainSiteDomain: String?
)

data class PersistedSession(
    val activeTabId: String,
    val tabs: List<PersistedTab>
)

/**
 * Pure-Kotlin serializer for restoring non-incognito open tabs after Android
 * kills the background process due to memory pressure or long inactivity.
 * Avoids org.json so it runs cleanly in JVM unit tests.
 */
object TabStateCodec {
    private const val FIELD_SEP = "\t"
    private const val LINE_SEP = "\n"

    private fun enc(value: String?): String =
        if (value.isNullOrEmpty()) "" else URLEncoder.encode(value, "UTF-8")

    private fun dec(value: String): String =
        if (value.isEmpty()) "" else runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

    fun encode(activeTabId: String, tabs: List<PersistedTab>): String {
        val sb = StringBuilder()
        sb.append(enc(activeTabId))
        for (t in tabs) {
            sb.append(LINE_SEP)
            sb.append(enc(t.id)).append(FIELD_SEP)
            sb.append(enc(t.title)).append(FIELD_SEP)
            sb.append(enc(t.url)).append(FIELD_SEP)
            sb.append(enc(t.mainSiteUrl)).append(FIELD_SEP)
            sb.append(enc(t.mainSiteDomain))
        }
        return sb.toString()
    }

    fun decode(raw: String?): PersistedSession? {
        if (raw.isNullOrBlank()) return null
        val lines = raw.split(LINE_SEP)
        if (lines.size < 2) return null
        val activeId = dec(lines[0]).trim()
        val tabs = ArrayList<PersistedTab>(lines.size - 1)
        for (idx in 1 until lines.size) {
            val line = lines[idx]
            if (line.isBlank()) continue
            val parts = line.split(FIELD_SEP)
            if (parts.size < 3) continue
            val id = dec(parts[0]).trim()
            val title = dec(parts[1])
            val url = dec(parts[2]).trim()
            val mainSiteUrl = parts.getOrNull(3)?.let { dec(it).takeIf(String::isNotBlank) }
            val mainSiteDomain = parts.getOrNull(4)?.let { dec(it).takeIf(String::isNotBlank) }
            if (id.isNotEmpty() && url.isNotEmpty()) {
                tabs.add(
                    PersistedTab(
                        id = id,
                        title = title.ifBlank { "Speed Dial" },
                        url = url,
                        mainSiteUrl = mainSiteUrl,
                        mainSiteDomain = mainSiteDomain
                    )
                )
            }
        }
        if (tabs.isEmpty()) return null
        val resolvedActive = if (tabs.any { it.id == activeId }) activeId else tabs.first().id
        return PersistedSession(activeTabId = resolvedActive, tabs = tabs)
    }
}

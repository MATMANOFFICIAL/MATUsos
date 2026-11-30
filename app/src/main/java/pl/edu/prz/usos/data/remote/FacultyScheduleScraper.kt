package pl.edu.prz.usos.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

enum class FacultyResourceKind(val badge: String) {
    PDF("PDF"),
    USOS("USOS"),
    XLS("XLS"),
    DOC("DOC"),
    WEB("WWW")
}

data class FacultyResourceItem(
    val title: String,
    val url: String,
    val kind: FacultyResourceKind,
    val section: String
)

object FacultyScheduleScraper {

    suspend fun fetchResources(pages: List<Pair<String, String>>): List<FacultyResourceItem> =
        withContext(Dispatchers.IO) {
            val all = mutableListOf<FacultyResourceItem>()
            val seenUrls = mutableSetOf<String>()
            for ((sectionLabel, pageUrl) in pages) {
                runCatching {
                    val html = downloadHtml(pageUrl)
                    val baseUri = URL(pageUrl)
                    val parsed = parseLinks(html, baseUri, sectionLabel)
                    for (item in parsed) {
                        if (seenUrls.add(item.url)) {
                            all.add(item)
                        }
                    }
                }
            }
            all
        }

    fun parseLinks(html: String, baseUri: URL, section: String): List<FacultyResourceItem> {
        val result = mutableListOf<FacultyResourceItem>()
        val linkRegex = Regex("<a[^>]+href=\"([^\"]+)\"[^>]*>(.*?)</a>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        for (m in linkRegex.findAll(html)) {
            val rawHref = m.groupValues[1].replace("&amp;", "&").trim()
            if (rawHref.isBlank() || rawHref.startsWith("#") || rawHref.startsWith("mailto:")) continue
            val text = m.groupValues[2]
                .replace(Regex("<[^>]+>"), " ")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace(Regex("\\s+"), " ")
                .trim()

            val lowerHref = rawHref.lowercase()
            val kind = when {
                ".pdf" in lowerHref -> FacultyResourceKind.PDF
                "pokazplangrupyprzedmiotow" in lowerHref -> FacultyResourceKind.USOS
                ".xlsx" in lowerHref || ".xls" in lowerHref -> FacultyResourceKind.XLS
                ".docx" in lowerHref || ".doc" in lowerHref -> FacultyResourceKind.DOC
                "plan.prz.edu.pl" in lowerHref -> FacultyResourceKind.WEB
                else -> null
            } ?: continue

            val absUrl = runCatching { URL(baseUri, rawHref).toString() }.getOrNull() ?: continue
            val fallbackName = absUrl.substringAfterLast('/').substringBefore('#').substringBefore('?')
            val title = text.ifBlank { fallbackName }.take(90)
            if (title.equals("a", ignoreCase = true) || title.isBlank()) continue

            result.add(
                FacultyResourceItem(
                    title = title,
                    url = absUrl,
                    kind = kind,
                    section = section
                )
            )
        }
        return result
    }

    private fun downloadHtml(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000
            readTimeout = 15000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "MATUsos-Android/1.0")
        }
        val code = conn.responseCode
        if (code !in 200..299) {
            throw IllegalStateException("HTTP $code")
        }
        return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }
}

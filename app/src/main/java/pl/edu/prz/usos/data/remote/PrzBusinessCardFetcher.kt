package pl.edu.prz.usos.data.remote

import android.text.Html
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pl.edu.prz.usos.data.model.PersonProfile
import java.net.HttpURLConnection
import java.net.URL

object PrzBusinessCardFetcher {

    private val academicTitles = setOf(
        "prof", "dr", "hab", "inż", "inz", "mgr", "lic", "doc", "lek", "ks", "zw", "nadzw"
    )

    suspend fun enrichFromBusinessCard(profile: PersonProfile): PersonProfile = withContext(Dispatchers.IO) {
        val candidateUrls = buildCandidateUrls(profile)
        for (candidate in candidateUrls) {
            val fetched = runCatching { fetchAndParseCard(candidate, profile.displayName) }.getOrNull()
            if (fetched != null) {
                return@withContext profile.copy(
                    photoUrl = profile.photoUrl ?: fetched.photoUrl,
                    email = profile.email ?: fetched.email,
                    room = profile.room ?: fetched.room,
                    officeHours = profile.officeHours ?: fetched.officeHours,
                    homepageUrl = profile.homepageUrl ?: fetched.cardUrl,
                    phone = profile.phone ?: fetched.phone,
                    position = profile.position ?: fetched.position,
                    department = profile.department ?: fetched.department,
                    bio = profile.bio ?: fetched.bio
                )
            }
        }
        profile
    }

    private fun buildCandidateUrls(profile: PersonProfile): List<String> {
        val urls = linkedSetOf<String>()

        profile.homepageUrl?.trim()?.takeIf {
            it.contains("v.prz.edu.pl", ignoreCase = true)
        }?.let { raw ->
            val normalized = if (raw.startsWith("http")) raw else "https://$raw"
            urls.add(normalized.trimEnd('/') + "/")
        }

        val emailPrefix = profile.email?.trim()?.lowercase()
            ?.takeIf { it.endsWith("@prz.edu.pl") }
            ?.substringBefore('@')
            ?.trim()
        if (!emailPrefix.isNullOrBlank()) {
            urls.add("https://v.prz.edu.pl/$emailPrefix")
        }

        val nameTokens = stripTitles(profile.displayName).map(::asciiFold).filter { it.isNotBlank() }
        if (nameTokens.size >= 2) {
            val first = nameTokens.first()
            val last = nameTokens.last()
            val initial = first.first()
            urls.add("https://$last$initial.v.prz.edu.pl/")
            urls.add("https://v.prz.edu.pl/$initial$last")
        }

        return urls.toList()
    }

    private data class ParsedBusinessCard(
        val cardUrl: String,
        val email: String?,
        val department: String?,
        val position: String?,
        val room: String?,
        val phone: String?,
        val photoUrl: String?,
        val bio: String?,
        val officeHours: String?
    )

    private fun fetchAndParseCard(urlString: String, expectedName: String): ParsedBusinessCard? {
        val (finalUrl, html) = downloadHtml(urlString) ?: return null
        if (!html.contains("owner-data-ul", ignoreCase = true) &&
            !html.contains("block-userinfo", ignoreCase = true)
        ) {
            return null
        }

        val ownerBlock = Regex(
            """<div[^>]*id=["']owner-content["'][^>]*>(.*?)</div>\s*</div>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        ).find(html)?.groupValues?.getOrNull(1) ?: html

        val ownerNameRaw = Regex(
            """<h2[^>]*class=["'][^"']*owner-label[^"']*["'][^>]*>(.*?)</h2>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        ).find(html)?.groupValues?.getOrNull(1)
            ?: Regex("""<li[^>]*>\s*<label>\s*</label>\s*<strong>(.*?)</strong>""", RegexOption.DOT_MATCHES_ALL)
                .find(ownerBlock)?.groupValues?.getOrNull(1)
            ?: ""

        val ownerNameClean = htmlToText(ownerNameRaw)
        if (!namesMatch(expectedName, ownerNameClean)) {
            return null
        }

        val email = Regex("""mailto:([^"'\s<>?]+)""", RegexOption.IGNORE_CASE)
            .find(ownerBlock)?.groupValues?.getOrNull(1)?.trim()

        val department = Regex(
            """<h4[^>]*>(.*?)</h4>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        ).find(ownerBlock)?.groupValues?.getOrNull(1)?.let(::htmlToText)?.takeIf { it.isNotBlank() }

        val position = extractLabeledBold(ownerBlock, "stanowisko")
        val room = extractLabeledBold(ownerBlock, "pokój") ?: extractLabeledBold(ownerBlock, "pokoj")
        val phone = extractLabeledBold(ownerBlock, "telefon")

        val rawPhotoSrc = Regex(
            """<div[^>]*class=["'][^"']*owner_image[^"']*["'][^>]*>.*?<img[^>]*src=["']([^"']+)["']""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        ).find(ownerBlock)?.groupValues?.getOrNull(1)?.trim()
        val photoUrl = rawPhotoSrc?.takeIf {
            it.isNotBlank() &&
                !it.contains("avatar_m", ignoreCase = true) &&
                !it.contains("avatar_k", ignoreCase = true)
        }?.let { src ->
            runCatching { URL(URL(finalUrl), src).toString() }.getOrNull()
        }

        val bioBlock = Regex(
            """<div[^>]*class=["'][^"']*block-description[^"']*["'][^>]*>(.*?)</div>\s*</div>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        ).find(html)?.groupValues?.getOrNull(1)
            ?: Regex(
                """<div[^>]*id=["']block-2["'][^>]*>(.*?)</div>""",
                setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
            ).find(html)?.groupValues?.getOrNull(1)

        val bio = bioBlock?.let { block ->
            val withoutHeadline = block.replace(
                Regex("""<h3[^>]*class=["'][^"']*headline[^"']*["'][^>]*>.*?</h3>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)),
                ""
            )
            htmlBlockToReadableText(withoutHeadline).takeIf { it.isNotBlank() }
        }

        var officeHours: String? = null
        val consultLink = Regex(
            """href=["']([^"']*konsultacje[^"']*)["']""",
            RegexOption.IGNORE_CASE
        ).find(html)?.groupValues?.getOrNull(1)
        if (!consultLink.isNullOrBlank()) {
            val consultUrl = runCatching { URL(URL(finalUrl), consultLink).toString() }.getOrNull()
            if (consultUrl != null) {
                val (_, consultHtml) = downloadHtml(consultUrl) ?: (consultUrl to "")
                val consultContent = Regex(
                    """<div[^>]*id=["']skip_content["'][^>]*>(.*?)<div[^>]*id=["']footer["']""",
                    setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
                ).find(consultHtml)?.groupValues?.getOrNull(1)
                if (!consultContent.isNullOrBlank()) {
                    val cleaned = consultContent
                        .replace(Regex("""<h3[^>]*class=["'][^"']*headline[^"']*["'][^>]*>.*?</h3>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)), "")
                    val text = htmlBlockToReadableText(cleaned)
                    if (text.isNotBlank() && text.length > 5 && !text.contains("Brak wpisów", ignoreCase = true)) {
                        officeHours = text
                    }
                }
            }
        }

        return ParsedBusinessCard(
            cardUrl = finalUrl,
            email = email,
            department = department,
            position = position,
            room = room,
            phone = phone,
            photoUrl = photoUrl,
            bio = bio,
            officeHours = officeHours
        )
    }

    private fun extractLabeledBold(block: String, labelPrefix: String): String? {
        val pattern = Regex(
            """<label[^>]*>\s*$labelPrefix[^<]*</label>\s*<b[^>]*>(.*?)</b>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        return pattern.find(block)?.groupValues?.getOrNull(1)?.let(::htmlToText)?.takeIf { it.isNotBlank() }
    }

    private fun downloadHtml(urlString: String): Pair<String, String>? {
        var currentUrl = urlString
        var conn: HttpURLConnection? = null
        try {
            var redirects = 0
            while (true) {
                conn?.disconnect()
                conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    connectTimeout = 5_000
                    readTimeout = 6_000
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Android) MATUsos")
                }
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location") ?: return null
                    if (++redirects > 4) return null
                    currentUrl = URL(URL(currentUrl), loc).toString()
                    continue
                }
                if (code !in 200..299) return null
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                return currentUrl to body
            }
        } finally {
            conn?.disconnect()
        }
    }

    private fun namesMatch(expected: String, found: String): Boolean {
        val exp = stripTitles(expected).map(::asciiFold).filter { it.isNotBlank() }
        val fnd = stripTitles(found).map(::asciiFold).filter { it.isNotBlank() }
        if (exp.isEmpty() || fnd.isEmpty()) return false
        return exp.all { token -> fnd.any { it == token } } ||
            fnd.all { token -> exp.any { it == token } }
    }

    private fun stripTitles(raw: String): List<String> = raw.trim()
        .split(Regex("""\s+"""))
        .map { it.trim().trimEnd('.', ',') }
        .filter { it.isNotBlank() && it.lowercase() !in academicTitles }

    private fun asciiFold(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input.lowercase()) {
            sb.append(
                when (ch) {
                    'ą' -> 'a'
                    'ć' -> 'c'
                    'ę' -> 'e'
                    'ł' -> 'l'
                    'ń' -> 'n'
                    'ó' -> 'o'
                    'ś' -> 's'
                    'ź', 'ż' -> 'z'
                    else -> ch
                }
            )
        }
        return sb.toString().filter { it in 'a'..'z' || it in '0'..'9' }
    }

    private fun htmlToText(rawHtml: String): String {
        return Html.fromHtml(rawHtml, Html.FROM_HTML_MODE_LEGACY)
            .toString()
            .replace('\u00A0', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun htmlBlockToReadableText(rawHtml: String): String {
        val withBullets = rawHtml
            .replace(Regex("""<li[^>]*>""", RegexOption.IGNORE_CASE), "\n• ")
            .replace(Regex("""</li>""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""</p>""", RegexOption.IGNORE_CASE), "\n")
        return Html.fromHtml(withBullets, Html.FROM_HTML_MODE_LEGACY)
            .toString()
            .replace('\u00A0', ' ')
            .lines()
            .map { it.trim().replace(Regex("""\s+"""), " ") }
            .filter { it.isNotBlank() }
            .joinToString("\n")
    }
}

package pl.edu.prz.usos.data.remote

import android.content.Context
import android.text.Html
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pl.edu.prz.usos.data.local.PrzFaculty
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class KrkCycle(
    val code: String,
    val label: String
)

data class KrkProgram(
    val facultyCode: String,
    val cycleCode: String,
    val courseCode: String,
    val name: String,
    val href: String
)

data class KrkSpecialty(
    val name: String,
    val href: String,
    val studyMode: String = "",
    val degreeLevel: String = ""
)

data class KrkPlanSubject(
    val semester: Int,
    val unitShort: String,
    val unitFull: String,
    val name: String,
    val kartaUrl: String,
    val selectionUrl: String? = null,
    val hoursW: Int,
    val hoursC: Int,
    val hoursL: Int,
    val hoursP: Int,
    val hoursSum: Int,
    val ects: String,
    val hasExam: Boolean
)

data class KrkKartaTable(
    val caption: String?,
    val headers: List<String>,
    val rows: List<List<String>>
)

data class KrkKartaSection(
    val title: String,
    val body: String,
    val tables: List<KrkKartaTable>
)

data class KrkKartaDetails(
    val title: String,
    val kartaUrl: String,
    val basicInfo: List<Pair<String, String>>,
    val sections: List<KrkKartaSection>
)

object KrkSyllabusRepository {
    private const val BASE = "https://krk.prz.edu.pl/"

    fun facultyCodeFor(faculty: PrzFaculty): String = when (faculty) {
        PrzFaculty.WEII -> "E"
        PrzFaculty.WBMIL -> "M"
        PrzFaculty.WBISIA -> "B"
        PrzFaculty.WCH -> "C"
        PrzFaculty.WMIFS -> "F"
        PrzFaculty.WZ -> "Z"
        PrzFaculty.WMT -> "K"
    }

    suspend fun fetchCycles(context: Context, facultyCode: String, forceRefresh: Boolean = false): List<KrkCycle> =
        withContext(Dispatchers.IO) {
            val url = "${BASE}plany.pl?lng=PL&W=$facultyCode&TK=html&C=T"
            val html = fetchCachedHtml(context, "krk_cycles_$facultyCode", url, forceRefresh)
            val seen = mutableSetOf<String>()
            val list = mutableListOf<KrkCycle>()
            val regex = Regex("""<a[^>]*href=["']([^"']*plany\.pl[^"']*C=(\d+)[^"']*)["'][^>]*>(.*?)</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            for (m in regex.findAll(html)) {
                val code = m.groupValues[2].trim()
                val label = cleanHtml(m.groupValues[3])
                if (code.isNotBlank() && label.isNotBlank() && seen.add(code)) {
                    list.add(KrkCycle(code = code, label = label))
                }
            }
            list
        }

    suspend fun fetchPrograms(
        context: Context,
        facultyCode: String,
        cycleCode: String,
        forceRefresh: Boolean = false
    ): List<KrkProgram> = withContext(Dispatchers.IO) {
        val url = "${BASE}plany.pl?lng=PL&W=$facultyCode&TK=html&C=$cycleCode"
        val html = fetchCachedHtml(context, "krk_progs_${facultyCode}_$cycleCode", url, forceRefresh)
        val seen = mutableSetOf<String>()
        val list = mutableListOf<KrkProgram>()
        val regex = Regex("""<a[^>]*href=["']([^"']*plany\.pl[^"']*K=([^&"']+)[^"']*)["'][^>]*>(.*?)</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        for (m in regex.findAll(html)) {
            val href = m.groupValues[1].replace("&amp;", "&").trim()
            val courseCode = m.groupValues[2].trim()
            val name = cleanHtml(m.groupValues[3])
            if (name.isBlank() || name.equals("powrót", ignoreCase = true)) continue
            if (seen.add("$courseCode|$name")) {
                list.add(
                    KrkProgram(
                        facultyCode = facultyCode,
                        cycleCode = cycleCode,
                        courseCode = courseCode,
                        name = name,
                        href = normalizeUrl(href)
                    )
                )
            }
        }
        list
    }

    suspend fun fetchSpecialties(
        context: Context,
        program: KrkProgram,
        forceRefresh: Boolean = false
    ): List<KrkSpecialty> = withContext(Dispatchers.IO) {
        val cacheKey = "krk_spec_${program.facultyCode}_${program.cycleCode}_${program.courseCode}"
        val html = fetchCachedHtml(context, cacheKey, program.href, forceRefresh)
        if (html.contains("<table class=\"analiza\"", ignoreCase = true)) {
            return@withContext listOf(KrkSpecialty(name = "Plan główny (${program.name})", href = program.href))
        }
        val list = mutableListOf<KrkSpecialty>()
        val seen = mutableSetOf<String>()
        var currentMode = ""
        var currentDegree = ""
        val tokenRegex = Regex(
            """(<h4[^>]*>.*?</h4>|<p[^>]*>\s*<strong>.*?</strong>\s*</p>|<a[^>]*href=["']([^"']*plany\.pl[^"']*S=\d+[^"']*)["'][^>]*>(.*?)</a>)""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        for (m in tokenRegex.findAll(html)) {
            val full = m.groupValues[1]
            if (full.startsWith("<h4", ignoreCase = true)) {
                currentMode = cleanHtml(full).replaceFirstChar { it.uppercase() }
                currentDegree = ""
            } else if (full.startsWith("<p", ignoreCase = true)) {
                val deg = cleanHtml(full)
                if (deg.isNotBlank()) currentDegree = deg
            } else {
                val href = m.groupValues[2].replace("&amp;", "&").trim()
                val name = cleanHtml(m.groupValues[3])
                if (name.isBlank() || name.equals("powrót", ignoreCase = true)) continue
                if (href.contains("EFK=T", ignoreCase = true)) continue
                if (name.equals("Efekty uczenia się", ignoreCase = true)) continue
                if (seen.add(href)) {
                    list.add(
                        KrkSpecialty(
                            name = name,
                            href = normalizeUrl(href),
                            studyMode = currentMode,
                            degreeLevel = currentDegree
                        )
                    )
                }
            }
        }
        list
    }

    suspend fun fetchStudyPlanSubjects(
        context: Context,
        specialty: KrkSpecialty,
        forceRefresh: Boolean = false
    ): List<KrkPlanSubject> = withContext(Dispatchers.IO) {
        val cacheKey = "krk_plan_${specialty.href.hashCode()}"
        val html = fetchCachedHtml(context, cacheKey, specialty.href, forceRefresh)
        val tableMatch = Regex("""<table[^>]*class=["']analiza["'][^>]*>(.*?)</table>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)?.groupValues?.getOrNull(1) ?: return@withContext emptyList()

        val rowRegex = Regex("""<tr[^>]*>(.*?)</tr>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val cellRegex = Regex("""<td[^>]*>(.*?)</td>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val out = mutableListOf<KrkPlanSubject>()

        for (rowM in rowRegex.findAll(tableMatch)) {
            val rowHtml = rowM.groupValues[1]
            if (rowHtml.contains("<th", ignoreCase = true)) continue
            val cells = cellRegex.findAll(rowHtml).map { it.groupValues[1] }.toList()
            if (cells.size < 9) continue
            val sem = cleanHtml(cells[0]).toIntOrNull() ?: continue
            val unitShort = cleanHtml(cells[1])
            val unitFull = Regex("""title=["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(cells[1])?.groupValues?.getOrNull(1).orEmpty()
            val subjectName = cleanHtml(cells[2])
            val linkHref = Regex("""href=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                .find(cells[2])?.groupValues?.getOrNull(1).orEmpty()
            val kartaRaw = Regex("""href=["']([^"']*karta\.pl[^"']*)["']""", RegexOption.IGNORE_CASE)
                .find(cells[2])?.groupValues?.getOrNull(1)?.replace("&amp;", "&").orEmpty()
            val kartaUrl = if (kartaRaw.isNotBlank()) normalizeUrl(kartaRaw).replace("http://", "https://") else ""
            val selectionUrl = extractSelectionPageUrl(linkHref)
            if (subjectName.isBlank()) continue
            out.add(
                KrkPlanSubject(
                    semester = sem,
                    unitShort = unitShort,
                    unitFull = unitFull,
                    name = subjectName,
                    kartaUrl = kartaUrl,
                    selectionUrl = selectionUrl,
                    hoursW = cleanHtml(cells[3]).toIntOrNull() ?: 0,
                    hoursC = cleanHtml(cells[4]).toIntOrNull() ?: 0,
                    hoursL = cleanHtml(cells[5]).toIntOrNull() ?: 0,
                    hoursP = cleanHtml(cells[6]).toIntOrNull() ?: 0,
                    hoursSum = cleanHtml(cells[7]).toIntOrNull() ?: 0,
                    ects = cleanHtml(cells[8]),
                    hasExam = cells.getOrNull(9)?.let { cleanHtml(it).equals("T", ignoreCase = true) } ?: false
                )
            )
        }
        out
    }

    suspend fun fetchKartaDetails(
        context: Context,
        kartaUrl: String,
        forceRefresh: Boolean = false
    ): KrkKartaDetails? = withContext(Dispatchers.IO) {
        if (kartaUrl.isBlank()) return@withContext null
        val safeUrl = kartaUrl.replace("http://", "https://")
        val html = runCatching {
            fetchCachedHtml(context, "krk_karta_${safeUrl.hashCode()}", safeUrl, forceRefresh)
        }.getOrNull() ?: return@withContext null

        val title = Regex("""<h[1-3][^>]*>(.*?)</h[1-3]>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .findAll(html)
            .map { cleanHtml(it.groupValues[1]) }
            .firstOrNull { it.isNotBlank() && !it.equals("Karta zajęć", ignoreCase = true) }
            .orEmpty()

        val basicInfo = mutableListOf<Pair<String, String>>()
        val basicInfoRegex = Regex(
            """<span[^>]*class=["'][^"']*\binfoval\b[^"']*["'][^>]*>(.*?)</span>.*?<b[^>]*>(.*?)</b>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        for (m in basicInfoRegex.findAll(html)) {
            val key = cleanHtml(m.groupValues[1]).trimEnd(':')
            val value = cleanHtml(m.groupValues[2])
            if (key.isNotBlank() && value.isNotBlank()) basicInfo.add(key to value)
        }

        if (basicInfo.isEmpty()) {
            val rowRegex = Regex("""<tr[^>]*>(.*?)</tr>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            val pairRegex = Regex("""<t[hd][^>]*>(.*?)</t[hd]>\s*<t[hd][^>]*>(.*?)</t[hd]>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            for (r in rowRegex.findAll(html)) {
                val pm = pairRegex.find(r.groupValues[1]) ?: continue
                val key = cleanHtml(pm.groupValues[1]).trimEnd(':')
                val value = cleanHtml(pm.groupValues[2])
                if (key.isNotBlank() && value.isNotBlank() && key.length < 80 && value.length < 220) {
                    basicInfo.add(key to value)
                }
            }
        }

        val sections = mutableListOf<KrkKartaSection>()
        val headingRegex = Regex("""<h4[^>]*>(.*?)</h4>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val headings = headingRegex.findAll(html).toList()
        val tableRegex = Regex("""<table\b[^>]*>(.*?)</table>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        for ((index, heading) in headings.withIndex()) {
            val sectionTitle = cleanHtml(heading.groupValues[1])
            if (sectionTitle.isBlank() || sectionTitle.contains("Podstawowe informacje", ignoreCase = true)) continue
            val bodyStart = heading.range.last + 1
            val bodyEnd = headings.getOrNull(index + 1)?.range?.first ?: html.length
            val sectionHtml = html.substring(bodyStart, bodyEnd)
            val tables = tableRegex.findAll(sectionHtml).map { parseKartaTable(it.groupValues[1]) }.filter {
                it.rows.isNotEmpty()
            }.toList()
            val textHtml = tableRegex.replace(sectionHtml, " ")
            val body = htmlBlockToText(textHtml)
            if (body.isNotBlank() || tables.isNotEmpty()) {
                sections.add(KrkKartaSection(sectionTitle, body, tables))
            }
        }

        if (basicInfo.isEmpty() && sections.isEmpty()) return@withContext null
        KrkKartaDetails(
            title = title.ifBlank { "Karta przedmiotu" },
            kartaUrl = safeUrl,
            basicInfo = basicInfo,
            sections = sections
        )
    }

    private fun parseKartaTable(tableHtml: String): KrkKartaTable {
        val caption = Regex("""<caption[^>]*>(.*?)</caption>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(tableHtml)?.groupValues?.getOrNull(1)?.let(::cleanHtml)?.takeIf { it.isNotBlank() }
        val cellRegex = Regex(
            """<(th|td)\b[^>]*>(.*?)</\1\s*>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val thead = Regex("""<thead\b[^>]*>(.*?)</thead>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(tableHtml)?.groupValues?.getOrNull(1)
        val headers = thead?.let { head ->
            cellRegex.findAll(head).filter { it.groupValues[1].equals("th", ignoreCase = true) }
                .map { cleanHtml(it.groupValues[2]) }.toList()
        }.orEmpty()
        val rows = Regex("""<tr\b[^>]*>(.*?)</tr>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .findAll(tableHtml)
            .filter { !it.groupValues[1].contains("<th", ignoreCase = true) }
            .map { row ->
                cellRegex.findAll(row.groupValues[1])
                    .map { cleanHtml(it.groupValues[2]) }
                    .filter { it.isNotBlank() }
                    .toList()
            }
            .filter { it.isNotEmpty() }
            .toList()
        return KrkKartaTable(caption, headers, rows)
    }

    internal fun extractSelectionPageUrl(href: String): String? {
        val rawUrl = Regex(
            """plany_getLnk\(['"]([^'"]+)['"]\)""",
            RegexOption.IGNORE_CASE
        ).find(href)?.groupValues?.getOrNull(1) ?: return null
        return normalizeUrl(rawUrl.replace("&amp;", "&").replace("\\&", "&"))
    }

    suspend fun findKartaForCourseName(
        context: Context,
        courseName: String,
        faculty: PrzFaculty
    ): KrkKartaDetails? = withContext(Dispatchers.IO) {
        val target = courseName.trim().lowercase()
        if (target.isBlank()) return@withContext null

        // Najpierw przeszukaj lokalnie zapisane plany KRK (bardzo szybkie, offline-friendly)
        val cachedPlanFiles = context.filesDir.listFiles { f ->
            f.name.startsWith("krk_plan_") && f.name.endsWith(".html")
        }.orEmpty()
        for (file in cachedPlanFiles) {
            val html = runCatching { file.readText() }.getOrNull() ?: continue
            val match = Regex(
                """<a[^>]*href=["']([^"']*karta\.pl[^"']*)["'][^>]*>(.*?)</a>""",
                setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
            ).findAll(html).firstOrNull { m ->
                val text = cleanHtml(m.groupValues[2]).lowercase()
                text == target || text.contains(target) || target.contains(text)
            }
            if (match != null) {
                val url = normalizeUrl(match.groupValues[1].replace("&amp;", "&"))
                return@withContext fetchKartaDetails(context, url)
            }
        }

        // Fallback: spróbuj szybkie sprawdzenie 1. specjalności na wybranym wydziale dla najnowszego cyklu
        val facCode = facultyCodeFor(faculty)
        val cycles = runCatching { fetchCycles(context, facCode) }.getOrDefault(emptyList())
        val cycle = cycles.firstOrNull { it.code.toIntOrNull()?.let { y -> y <= 2026 } == true } ?: cycles.firstOrNull()
        if (cycle != null) {
            val progs = runCatching { fetchPrograms(context, facCode, cycle.code) }.getOrDefault(emptyList())
            for (prog in progs.take(6)) {
                val specs = runCatching { fetchSpecialties(context, prog) }.getOrDefault(emptyList())
                val firstSpec = specs.firstOrNull() ?: continue
                val subjects = runCatching { fetchStudyPlanSubjects(context, firstSpec) }.getOrDefault(emptyList())
                val hit = subjects.firstOrNull {
                    val low = it.name.lowercase()
                    low == target || low.contains(target) || target.contains(low)
                }
                if (hit != null && hit.kartaUrl.isNotBlank()) {
                    return@withContext fetchKartaDetails(context, hit.kartaUrl)
                }
            }
        }
        null
    }

    private fun normalizeUrl(href: String): String {
        val clean = href.replace("&amp;", "&").trim()
        return when {
            clean.startsWith("https://") -> clean
            clean.startsWith("http://") -> clean.replaceFirst("http://", "https://")
            else -> BASE + clean.trimStart('/')
        }
    }

    private fun fetchCachedHtml(
        context: Context,
        cacheKey: String,
        url: String,
        forceRefresh: Boolean
    ): String {
        val safeKey = cacheKey.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val file = File(context.filesDir, "$safeKey.html")
        if (!forceRefresh && file.exists() && file.length() > 200L) {
            return file.readText(Charsets.UTF_8)
        }
        return runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 10_000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android) MATUsos")
            }
            try {
                if (conn.responseCode !in 200..299) {
                    throw IllegalStateException("HTTP ${conn.responseCode}")
                }
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                if (body.length > 200) {
                    file.writeText(body, Charsets.UTF_8)
                }
                body
            } finally {
                conn.disconnect()
            }
        }.getOrElse { err ->
            if (file.exists() && file.length() > 200L) {
                file.readText(Charsets.UTF_8)
            } else {
                throw err
            }
        }
    }

    private fun cleanHtml(raw: String): String {
        return Html.fromHtml(raw, Html.FROM_HTML_MODE_LEGACY)
            .toString()
            .replace('\u00A0', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun htmlBlockToText(raw: String): String {
        val formatted = raw
            .replace(Regex("""<li[^>]*>""", RegexOption.IGNORE_CASE), "\n• ")
            .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""</p>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""</tr>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""</t[hd]>""", RegexOption.IGNORE_CASE), " | ")
            .replace(Regex("""</(?:h[1-6]|caption)>""", RegexOption.IGNORE_CASE), "\n")
        return Html.fromHtml(formatted, Html.FROM_HTML_MODE_LEGACY)
            .toString()
            .replace('\u00A0', ' ')
            .lines()
            .map { it.trim().trim('|').trim().replace(Regex("""\s+"""), " ") }
            .filter { it.isNotBlank() }
            .joinToString("\n")
    }
}

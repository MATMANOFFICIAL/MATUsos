package pl.edu.prz.usos.data.remote

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.zip.Inflater

data class CalendarPdfLink(
    val title: String,
    val url: String
)

data class AcademicPeriod(
    val title: String,
    val startDate: String,
    val endDate: String,
    val isTeaching: Boolean,
    val category: String
)

data class PrzAcademicCalendarData(
    val academicYear: String,
    val periods: List<AcademicPeriod>,
    val weekTypeByMonday: Map<String, String>,
    val pdfLinks: List<CalendarPdfLink>,
    val sourceLabel: String
) {
    fun isTeachingDay(date: LocalDate): Boolean {
        if (date.dayOfWeek.value !in 1..5) return false
        if (isPolishPublicHoliday(date)) return false
        val ymd = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val teachingPeriods = periods.filter { it.isTeaching }
        if (teachingPeriods.isEmpty()) return true
        return teachingPeriods.any { ymd >= it.startDate && ymd <= it.endDate }
    }

    fun semesterBoundsFor(date: LocalDate): Pair<LocalDate, LocalDate> {
        val ymd = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val isWinter = date.monthValue >= 9 || date.monthValue <= 2
        val matchingTeaching = periods.filter { p ->
            p.isTeaching && if (isWinter) {
                p.title.contains("zimow", ignoreCase = true) || p.startDate.substring(5, 7).toIntOrNull() in listOf(9, 10, 11, 12, 1, 2)
            } else {
                p.title.contains("letni", ignoreCase = true) || p.startDate.substring(5, 7).toIntOrNull() in listOf(2, 3, 4, 5, 6, 7)
            }
        }
        val relevant = matchingTeaching.filter { p ->
            val yr = p.startDate.substring(0, 4).toIntOrNull() ?: date.year
            kotlin.math.abs(yr - date.year) <= 1
        }
        if (relevant.isNotEmpty()) {
            val minStart = relevant.minOf { LocalDate.parse(it.startDate) }
            val maxEnd = relevant.maxOf { LocalDate.parse(it.endDate) }
            if (!date.isAfter(maxEnd.plusDays(14))) {
                return minStart to maxEnd
            }
        }
        return if (isWinter) {
            val startYear = if (date.monthValue >= 9) date.year else date.year - 1
            LocalDate.of(startYear, 10, 1) to LocalDate.of(startYear + 1, 2, 28)
        } else {
            LocalDate.of(date.year, 2, 20) to LocalDate.of(date.year, 6, 30)
        }
    }

    fun weekTypeFor(date: LocalDate, fallbackTodayWeekType: String, today: LocalDate = LocalDate.now()): String {
        val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val mondayYmd = monday.format(DateTimeFormatter.ISO_LOCAL_DATE)
        weekTypeByMonday[mondayYmd]?.let { return it }

        // Count teaching weeks between today's Monday and target Monday, skipping break/non-teaching weeks
        val todayMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val otherWeek = if (fallbackTodayWeekType == "A") "B" else "A"
        if (monday == todayMonday) return fallbackTodayWeekType

        var teachingWeeksDiff = 0
        var cursor = todayMonday
        if (monday.isAfter(todayMonday)) {
            while (cursor.isBefore(monday)) {
                cursor = cursor.plusWeeks(1)
                if (hasAnyTeachingDayInWeek(cursor)) teachingWeeksDiff++
            }
        } else {
            while (cursor.isAfter(monday)) {
                if (hasAnyTeachingDayInWeek(cursor)) teachingWeeksDiff++
                cursor = cursor.minusWeeks(1)
            }
        }
        return if (teachingWeeksDiff % 2 == 0) fallbackTodayWeekType else otherWeek
    }

    private fun hasAnyTeachingDayInWeek(monday: LocalDate): Boolean {
        for (offset in 0L..4L) {
            if (isTeachingDay(monday.plusDays(offset))) return true
        }
        return false
    }

    companion object {
        private fun isPolishPublicHoliday(date: LocalDate): Boolean {
            val m = date.monthValue
            val d = date.dayOfMonth
            if ((m == 1 && d == 1) || (m == 1 && d == 6) ||
                (m == 5 && d == 1) || (m == 5 && d == 3) ||
                (m == 8 && d == 15) || (m == 11 && d == 1) ||
                (m == 11 && d == 11) || (m == 12 && d == 25) || (m == 12 && d == 26)
            ) return true
            // Easter Monday & Corpus Christi
            val easter = easterSunday(date.year)
            return date == easter.plusDays(1) || date == easter.plusDays(60)
        }

        private fun easterSunday(year: Int): LocalDate {
            val a = year % 19
            val b = year / 100
            val c = year % 100
            val d = b / 4
            val e = b % 4
            val f = (b + 8) / 25
            val g = (b - f + 1) / 3
            val h = (19 * a + b - d - g + 15) % 30
            val i = c / 4
            val k = c % 4
            val l = (32 + 2 * e + 2 * i - h - k) % 7
            val m = (a + 11 * h + 22 * l) / 451
            val month = (h + l - 7 * m + 114) / 31
            val day = ((h + l - 7 * m + 114) % 31) + 1
            return LocalDate.of(year, month, day)
        }
    }
}

object PrzAcademicCalendarRepository {
    private const val CALENDAR_PAGE_URL = "https://w.prz.edu.pl/studenci_menu/kalendarz-rok-akademicki"
    private const val CACHE_FILENAME = "prz_academic_calendar_v1.json"

    fun getBuiltinFallback(today: LocalDate = LocalDate.now()): PrzAcademicCalendarData {
        val startYear = if (today.monthValue >= 9) today.year else today.year - 1
        return if (startYear >= 2026) builtin2026_2027() else builtin2025_2026()
    }

    private fun builtin2025_2026(): PrzAcademicCalendarData = PrzAcademicCalendarData(
        academicYear = "2025/2026",
        periods = listOf(
            AcademicPeriod("Semestr zimowy — zajęcia (cz. I)", "2025-10-01", "2025-12-21", true, "Zajęcia"),
            AcademicPeriod("Zimowa przerwa świąteczna", "2025-12-22", "2026-01-04", false, "Przerwa"),
            AcademicPeriod("Semestr zimowy — zajęcia (cz. II)", "2026-01-05", "2026-02-02", true, "Zajęcia"),
            AcademicPeriod("Zimowa sesja egzaminacyjna (zasadnicza)", "2026-02-03", "2026-02-16", false, "Sesja"),
            AcademicPeriod("Zimowa sesja egzaminacyjna (poprawkowa)", "2026-02-17", "2026-02-23", false, "Sesja"),
            AcademicPeriod("Przerwa międzysemestralna", "2026-02-24", "2026-02-27", false, "Przerwa"),
            AcademicPeriod("Semestr letni — zajęcia (cz. I)", "2026-02-28", "2026-04-01", true, "Zajęcia"),
            AcademicPeriod("Wiosenna przerwa świąteczna", "2026-04-02", "2026-04-07", false, "Przerwa"),
            AcademicPeriod("Semestr letni — zajęcia (cz. II)", "2026-04-08", "2026-06-22", true, "Zajęcia"),
            AcademicPeriod("Letnia sesja egzaminacyjna (zasadnicza)", "2026-06-23", "2026-07-06", false, "Sesja"),
            AcademicPeriod("Letnia sesja egzaminacyjna (poprawkowa)", "2026-07-07", "2026-07-13", false, "Sesja"),
            AcademicPeriod("Wakacje letnie", "2026-07-14", "2026-09-30", false, "Wakacje")
        ),
        weekTypeByMonday = emptyMap(),
        pdfLinks = listOf(CalendarPdfLink("Kalendarz akademicki PRz", CALENDAR_PAGE_URL)),
        sourceLabel = "Zarządzenie Nr 43/2025 Rektora PRz (2025/2026)"
    )

    private fun builtin2026_2027(): PrzAcademicCalendarData = PrzAcademicCalendarData(
        academicYear = "2026/2027",
        periods = listOf(
            AcademicPeriod("Semestr zimowy — zajęcia (cz. I)", "2026-10-01", "2026-12-22", true, "Zajęcia"),
            AcademicPeriod("Zimowa przerwa świąteczna", "2026-12-23", "2027-01-06", false, "Przerwa"),
            AcademicPeriod("Semestr zimowy — zajęcia (cz. II)", "2027-01-07", "2027-02-01", true, "Zajęcia"),
            AcademicPeriod("Zimowa sesja egzaminacyjna", "2027-02-02", "2027-02-22", false, "Sesja"),
            AcademicPeriod("Semestr letni — zajęcia (cz. I)", "2027-02-27", "2027-03-24", true, "Zajęcia"),
            AcademicPeriod("Wiosenna przerwa świąteczna", "2027-03-25", "2027-03-30", false, "Przerwa"),
            AcademicPeriod("Semestr letni — zajęcia (cz. II)", "2027-03-31", "2027-06-22", true, "Zajęcia"),
            AcademicPeriod("Letnia sesja egzaminacyjna (zasadnicza)", "2027-06-23", "2027-07-06", false, "Sesja"),
            AcademicPeriod("Letnia sesja egzaminacyjna (poprawkowa)", "2027-07-07", "2027-07-13", false, "Sesja"),
            AcademicPeriod("Wakacje letnie", "2027-07-14", "2027-09-30", false, "Wakacje")
        ),
        weekTypeByMonday = emptyMap(),
        pdfLinks = listOf(CalendarPdfLink("Kalendarz akademicki PRz", CALENDAR_PAGE_URL)),
        sourceLabel = "Zarządzenie Rektora PRz (2026/2027)"
    )

    fun loadCached(context: Context): PrzAcademicCalendarData? {
        val file = File(context.filesDir, CACHE_FILENAME)
        if (!file.exists()) return null
        return runCatching { fromJson(JSONObject(file.readText())) }.getOrNull()
    }

    suspend fun fetchAndCache(context: Context): PrzAcademicCalendarData = withContext(Dispatchers.IO) {
        val fallback = getBuiltinFallback()
        val fetched = runCatching {
            val html = downloadBytes(CALENDAR_PAGE_URL).toString(StandardCharsets.UTF_8)
            val pdfLinks = parsePdfLinksFromHtml(html)
            val weekMap = mutableMapOf<String, String>()
            val parsedPeriods = mutableListOf<AcademicPeriod>()

            parseWeekParityFromText(stripHtml(html), weekMap)

            for (pdf in pdfLinks.take(4)) {
                runCatching {
                    val bytes = downloadBytes(pdf.url)
                    val text = extractPdfText(bytes)
                    parseWeekParityFromText(text, weekMap)
                    if (parsedPeriods.isEmpty()) {
                        parsedPeriods.addAll(parsePeriodsFromText(text))
                    }
                }
            }

            PrzAcademicCalendarData(
                academicYear = fallback.academicYear,
                periods = parsedPeriods.ifEmpty { fallback.periods },
                weekTypeByMonday = weekMap,
                pdfLinks = pdfLinks.ifEmpty { fallback.pdfLinks },
                sourceLabel = if (pdfLinks.isNotEmpty()) {
                    "w.prz.edu.pl (${pdfLinks.size} PDF)"
                } else {
                    fallback.sourceLabel
                }
            )
        }.getOrNull()

        val result = fetched ?: loadCached(context) ?: fallback
        runCatching {
            File(context.filesDir, CACHE_FILENAME).writeText(toJson(result).toString())
        }
        result
    }

    private fun downloadBytes(urlString: String): ByteArray {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 12000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "MATUsos/1.0 (Android)")
        }
        if (conn.responseCode !in 200..299) throw IllegalStateException("HTTP ${conn.responseCode}")
        return conn.inputStream.use { it.readBytes() }
    }

    private fun stripHtml(html: String): String = html
        .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("""<[^>]+>"""), " ")
        .replace("&nbsp;", " ")
        .replace(Regex("""[ \t]+"""), " ")

    internal fun parsePdfLinksFromHtml(html: String): List<CalendarPdfLink> {
        val regex = Regex(
            """<a\b[^>]*href\s*=\s*["']([^"']*\.pdf(?:\?[^"']*)?)["'][^>]*>(.*?)</a>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val seen = linkedMapOf<String, CalendarPdfLink>()
        for (m in regex.findAll(html)) {
            var href = m.groupValues[1].replace("&amp;", "&").trim()
            if (href.startsWith("/")) href = "https://w.prz.edu.pl$href"
            else if (!href.startsWith("http", ignoreCase = true)) href = "https://w.prz.edu.pl/$href"
            val title = stripHtml(m.groupValues[2]).replace("\n", " ").trim()
                .ifBlank { href.substringAfterLast('/').substringBefore('?') }
            if (!seen.containsKey(href)) {
                seen[href] = CalendarPdfLink(title = title, url = href)
            }
        }
        return seen.values.toList()
    }

    internal fun parseWeekParityFromText(text: String, out: MutableMap<String, String>) {
        // Matches lines containing a date (dd.MM.yyyy or yyyy-MM-dd) and a week marker like "tydz. A", "tydzień B", or standalone " A " / " B "
        val dmyRegex = Regex("""(\d{1,2})\.(\d{1,2})\.(20\d{2})""")
        val weekRegex = Regex("""(?:tydz(?:ie[nń])?\.?\s*[:\-]?\s*|\b)([AB])\b""")
        for (line in text.lines()) {
            val dMatch = dmyRegex.find(line) ?: continue
            val wMatch = weekRegex.find(line) ?: continue
            val day = dMatch.groupValues[1].toIntOrNull() ?: continue
            val month = dMatch.groupValues[2].toIntOrNull() ?: continue
            val year = dMatch.groupValues[3].toIntOrNull() ?: continue
            val date = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: continue
            val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val weekType = wMatch.groupValues[1].uppercase()
            out[monday.format(DateTimeFormatter.ISO_LOCAL_DATE)] = weekType
        }
    }

    internal fun parsePeriodsFromText(text: String): List<AcademicPeriod> {
        val rangeRegex = Regex("""(\d{1,2})\.(\d{1,2})\.(20\d{2})\s*[-–do]+\s*(\d{1,2})\.(\d{1,2})\.(20\d{2})""")
        val result = mutableListOf<AcademicPeriod>()
        for (line in text.lines()) {
            val m = rangeRegex.find(line) ?: continue
            val start = runCatching {
                LocalDate.of(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt())
            }.getOrNull() ?: continue
            val end = runCatching {
                LocalDate.of(m.groupValues[6].toInt(), m.groupValues[5].toInt(), m.groupValues[4].toInt())
            }.getOrNull() ?: continue
            val lower = line.lowercase()
            val isTeaching = "zajęci" in lower || "zajec" in lower
            val category = when {
                "sesj" in lower -> "Sesja"
                "przerw" in lower || "świątecz" in lower || "swiatecz" in lower -> "Przerwa"
                "wakacj" in lower -> "Wakacje"
                isTeaching -> "Zajęcia"
                else -> continue
            }
            val title = line.replace(rangeRegex, "").trim().trim('-', ':', '•').ifBlank { category }
            result.add(
                AcademicPeriod(
                    title = title.take(80),
                    startDate = start.format(DateTimeFormatter.ISO_LOCAL_DATE),
                    endDate = end.format(DateTimeFormatter.ISO_LOCAL_DATE),
                    isTeaching = isTeaching,
                    category = category
                )
            )
        }
        return result.distinctBy { "${it.startDate}_${it.endDate}" }
    }

    internal fun extractPdfText(pdfBytes: ByteArray): String {
        val rawStr = String(pdfBytes, StandardCharsets.ISO_8859_1)
        val out = StringBuilder()
        var idx = 0
        while (true) {
            val sStart = rawStr.indexOf("stream", idx)
            if (sStart < 0) break
            var dataStart = sStart + 6
            if (dataStart < pdfBytes.size && pdfBytes[dataStart] == '\r'.code.toByte()) dataStart++
            if (dataStart < pdfBytes.size && pdfBytes[dataStart] == '\n'.code.toByte()) dataStart++
            val sEnd = rawStr.indexOf("endstream", dataStart)
            if (sEnd < 0) break

            val chunk = pdfBytes.copyOfRange(dataStart, sEnd)
            val decoded = tryInflate(chunk) ?: chunk
            val streamText = String(decoded, StandardCharsets.ISO_8859_1)
            extractPdfOperators(streamText, out)
            idx = sEnd + 9
        }
        return out.toString()
    }

    private fun tryInflate(data: ByteArray): ByteArray? {
        return runCatching {
            val inflater = Inflater()
            inflater.setInput(data)
            val baos = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            while (!inflater.finished()) {
                val count = inflater.inflate(buf)
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    baos.write(buf, 0, count)
                }
            }
            inflater.end()
            val bytes = baos.toByteArray()
            if (bytes.isNotEmpty()) bytes else null
        }.getOrNull()
    }

    private fun extractPdfOperators(content: String, out: StringBuilder) {
        val literalRegex = Regex("""\((?:\\.|[^\\)])*\)""")
        for (line in content.lines()) {
            if (!line.contains("Tj") && !line.contains("TJ")) continue
            var foundAny = false
            for (m in literalRegex.findAll(line)) {
                val inner = m.value.substring(1, m.value.length - 1)
                    .replace("\\(", "(")
                    .replace("\\)", ")")
                    .replace("\\\\", "\\")
                out.append(inner)
                foundAny = true
            }
            if (foundAny) out.append('\n')
        }
    }

    private fun toJson(data: PrzAcademicCalendarData): JSONObject = JSONObject().apply {
        put("academicYear", data.academicYear)
        put("sourceLabel", data.sourceLabel)
        put("periods", JSONArray().apply {
            for (p in data.periods) {
                put(JSONObject().apply {
                    put("title", p.title)
                    put("startDate", p.startDate)
                    put("endDate", p.endDate)
                    put("isTeaching", p.isTeaching)
                    put("category", p.category)
                })
            }
        })
        put("weekTypeByMonday", JSONObject().apply {
            for ((k, v) in data.weekTypeByMonday) put(k, v)
        })
        put("pdfLinks", JSONArray().apply {
            for (l in data.pdfLinks) {
                put(JSONObject().apply {
                    put("title", l.title)
                    put("url", l.url)
                })
            }
        })
    }

    private fun fromJson(obj: JSONObject): PrzAcademicCalendarData {
        val periods = buildList {
            val arr = obj.optJSONArray("periods") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                add(
                    AcademicPeriod(
                        title = p.optString("title", ""),
                        startDate = p.optString("startDate", ""),
                        endDate = p.optString("endDate", ""),
                        isTeaching = p.optBoolean("isTeaching", false),
                        category = p.optString("category", "")
                    )
                )
            }
        }
        val weekMap = mutableMapOf<String, String>()
        val wObj = obj.optJSONObject("weekTypeByMonday")
        if (wObj != null) {
            val keys = wObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                weekMap[k] = wObj.optString(k, "")
            }
        }
        val pdfs = buildList {
            val arr = obj.optJSONArray("pdfLinks") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val l = arr.optJSONObject(i) ?: continue
                add(CalendarPdfLink(title = l.optString("title", ""), url = l.optString("url", "")))
            }
        }
        return PrzAcademicCalendarData(
            academicYear = obj.optString("academicYear", ""),
            periods = periods,
            weekTypeByMonday = weekMap,
            pdfLinks = pdfs,
            sourceLabel = obj.optString("sourceLabel", "")
        )
    }
}

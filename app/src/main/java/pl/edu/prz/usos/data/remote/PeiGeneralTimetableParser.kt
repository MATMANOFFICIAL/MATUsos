package pl.edu.prz.usos.data.remote

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pl.edu.prz.usos.data.model.ScheduleEvent
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs

enum class PeiViewType(val suffix: String, val label: String) {
    SUBGROUPS("subgroups_days_horizontal.html", "Grupy"),
    TEACHERS("teachers_days_horizontal.html", "Prowadzący"),
    ROOMS("rooms_days_horizontal.html", "Sale")
}

data class PeiSemesterOption(
    val code: String,
    val label: String
) {
    fun urlFor(viewType: PeiViewType): String =
        "https://pei.prz.edu.pl/as/${code}_${viewType.suffix}"
}

data class FacultyScheduleLink(
    val shortName: String,
    val fullName: String,
    val url: String,
    val formatHint: String
)

data class PeiGroupEntry(
    val tableId: String,
    val groupName: String,
    val sectionTitle: String
)

data class PeiClassItem(
    val dayIndex: Int, // 0=Pon, 1=Wt, 2=Śr, 3=Cz, 4=Pt
    val weekType: String, // "A" or "B"
    val startTime: String,
    val endTime: String,
    val subject: String,
    val activityType: String,
    val teacher: String,
    val room: String,
    val studentsSet: String
)

data class PeiParsedIndex(
    val title: String,
    val groups: List<PeiGroupEntry>,
    val rawHtml: String
)

object PeiGeneralTimetableParser {

    fun availableSemesters(): List<PeiSemesterOption> {
        val year = LocalDate.now().year
        val month = LocalDate.now().monthValue
        // Current academic semester first, followed by adjacent semesters
        val candidates = mutableListOf<PeiSemesterOption>()
        if (month >= 9 || month <= 2) {
            val zimaYear = if (month >= 9) year else year - 1
            candidates += PeiSemesterOption("Zima$zimaYear", "Zima $zimaYear/${(zimaYear + 1) % 100}")
            candidates += PeiSemesterOption("Lato$zimaYear", "Lato $zimaYear")
            candidates += PeiSemesterOption("Lato${zimaYear + 1}", "Lato ${zimaYear + 1}")
            candidates += PeiSemesterOption("Zima${zimaYear + 1}", "Zima ${zimaYear + 1}/${(zimaYear + 2) % 100}")
        } else {
            candidates += PeiSemesterOption("Lato$year", "Lato $year")
            candidates += PeiSemesterOption("Zima$year", "Zima $year/${(year + 1) % 100}")
            candidates += PeiSemesterOption("Zima${year - 1}", "Zima ${year - 1}/${year % 100}")
            candidates += PeiSemesterOption("Lato${year + 1}", "Lato ${year + 1}")
        }
        return candidates.distinctBy { it.code }
    }

    val facultyLinks = listOf(
        FacultyScheduleLink("WEiI", "Wydział Elektrotechniki i Informatyki", "https://weii.prz.edu.pl/studenci/rozklady-zajec", "FET HTML + wszystkie kierunki"),
        FacultyScheduleLink("WMiFS", "Wydział Matematyki i Fizyki Stosowanej", "https://wmifs.prz.edu.pl/studenci/rozklady-zajec", "FET HTML / linki kierunków"),
        FacultyScheduleLink("WZ", "Wydział Zarządzania", "https://wz.prz.edu.pl/studenci/rozklad-zajec", "FET PDF (grupy i tygodnie A/B)"),
        FacultyScheduleLink("WBMiL", "Wydział Budowy Maszyn i Lotnictwa", "https://wbmil.prz.edu.pl/dla-studentow/rozklady-zajec", "PDF / XLSX / USOS"),
        FacultyScheduleLink("WBIŚiA", "Wydział Budownictwa, Inż. Środowiska i Architektury", "https://wbisia.prz.edu.pl/studenci/rozklady-zajec", "PDF / XLSX / USOS"),
        FacultyScheduleLink("WCh", "Wydział Chemiczny", "https://wch.prz.edu.pl/studenci/plan-zajec", "PDF / XLSX / USOS"),
        FacultyScheduleLink("WMT", "Wydział Mechaniczno-Technologiczny (Stalowa Wola)", "https://wmt.prz.edu.pl/studenci/rozklad-zajec", "PDF / XLSX / USOS")
    )

    suspend fun discoverWmifsFetUrl(): String = withContext(Dispatchers.IO) {
        val fallback = "http://pbednarz.strony.prz.edu.pl/rozklad/zima2026/zima2026_subgroups_days_horizontal.html"
        try {
            val html = downloadHtml("https://wmifs.prz.edu.pl/studenci/rozklady-zajec")
            val match = Regex("href=\"([^\"]*_subgroups_days_horizontal\\.html)\"", RegexOption.IGNORE_CASE).find(html)
            match?.groupValues?.get(1)?.takeIf { it.startsWith("http") } ?: fallback
        } catch (_: Exception) {
            fallback
        }
    }

    suspend fun fetchIndex(
        context: Context,
        cacheKey: String,
        url: String,
        forceRefresh: Boolean = false
    ): PeiParsedIndex = withContext(Dispatchers.IO) {
        val safeKey = cacheKey.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val cacheFile = File(context.filesDir, "pei_cache_$safeKey.html")
        val html = if (!forceRefresh && cacheFile.exists() && cacheFile.length() > 1000L) {
            cacheFile.readText(Charsets.UTF_8)
        } else {
            runCatching {
                val downloaded = downloadHtml(url)
                cacheFile.writeText(downloaded, Charsets.UTF_8)
                downloaded
            }.getOrElse { err ->
                if (cacheFile.exists() && cacheFile.length() > 1000L) {
                    cacheFile.readText(Charsets.UTF_8)
                } else {
                    throw err
                }
            }
        }
        parseIndex(html)
    }

    private fun downloadHtml(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 20000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "UsosPRz-Android/1.0")
        }
        val code = conn.responseCode
        if (code !in 200..299) {
            throw IllegalStateException("Brak planu dla wybranego semestru (HTTP $code)")
        }
        return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    fun parseIndex(html: String): PeiParsedIndex {
        // Extract semester description from top table
        val descMatch = Regex("Rozkład zajęć[^<]+").find(html)
        val title = cleanText(descMatch?.value ?: "Plan zajęć WEiI PRz")

        // Stop before the first <table id="table_
        val indexSectionEnd = html.indexOf("<table id=\"table_")
        val indexHtml = if (indexSectionEnd > 0) html.substring(0, indexSectionEnd) else html

        val groups = mutableListOf<PeiGroupEntry>()
        var currentProgram = ""

        val tokenRegex = Regex(
            "<p><strong>(.*?)</strong></p>|<a\\s+href=\"#(table_\\d+)\"[^>]*>(.*?)</a>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        for (m in tokenRegex.findAll(indexHtml)) {
            val prog = m.groupValues[1]
            val tableId = m.groupValues[2]
            val groupName = m.groupValues[3]
            if (prog.isNotBlank()) {
                currentProgram = cleanText(prog)
            } else if (tableId.isNotBlank()) {
                groups.add(
                    PeiGroupEntry(
                        tableId = tableId,
                        groupName = cleanText(groupName),
                        sectionTitle = currentProgram
                    )
                )
            }
        }
        return PeiParsedIndex(title = title, groups = groups, rawHtml = html)
    }

    fun parseGroupTable(html: String, tableId: String): List<PeiClassItem> {
        val startMarker = "id=\"$tableId\""
        val startIdx = html.indexOf(startMarker)
        if (startIdx < 0) return emptyList()
        val endIdx = html.indexOf("</table>", startIdx)
        if (endIdx < 0) return emptyList()

        val tableHtml = html.substring(startIdx, endIdx)

        // Parse xAxis column headers (e.g. "Poniedziałek A", "Poniedziałek B", ...)
        val xAxisMatches = Regex("<th\\s+class=\"xAxis\"[^>]*>(.*?)</th>", RegexOption.DOT_MATCHES_ALL)
            .findAll(tableHtml)
            .map { cleanText(it.groupValues[1]) }
            .toList()
        if (xAxisMatches.isEmpty()) return emptyList()

        val colMeta = xAxisMatches.map { header ->
            val dayIdx = when {
                header.startsWith("Pon", ignoreCase = true) -> 0
                header.startsWith("Wt", ignoreCase = true) -> 1
                header.startsWith("Śr", ignoreCase = true) || header.startsWith("Sr", ignoreCase = true) -> 2
                header.startsWith("Czw", ignoreCase = true) -> 3
                header.startsWith("Pi", ignoreCase = true) -> 4
                else -> 0
            }
            val week = if (header.trim().endsWith("B", ignoreCase = true)) "B" else "A"
            dayIdx to week
        }

        val tbodyStart = tableHtml.indexOf("<tbody>")
        val tbodyEnd = tableHtml.indexOf("</tbody>")
        if (tbodyStart < 0 || tbodyEnd < 0) return emptyList()
        val tbodyHtml = tableHtml.substring(tbodyStart, tbodyEnd)

        val rowMatches = Regex("<tr>(.*?)</tr>", RegexOption.DOT_MATCHES_ALL).findAll(tbodyHtml).toList()
        val rowTimes = rowMatches.map { rowMatch ->
            val yAxis = Regex("<th\\s+class=\"yAxis\"[^>]*>(.*?)</th>", RegexOption.DOT_MATCHES_ALL)
                .find(rowMatch.groupValues[1])?.groupValues?.get(1).orEmpty()
            parseTimeRange(cleanText(yAxis))
        }

        val items = mutableListOf<PeiClassItem>()
        val occupiedUntilRow = IntArray(colMeta.size) { -1 }
        val tdRegex = Regex("<td([^>]*)>(.*?)</td>", RegexOption.DOT_MATCHES_ALL)
        val rowspanRegex = Regex("rowspan=\"(\\d+)\"")

        for ((rowIdx, rowMatch) in rowMatches.withIndex()) {
            val rowContent = rowMatch.groupValues[1]
            val tds = tdRegex.findAll(rowContent).toList()
            var colIdx = 0

            for (td in tds) {
                while (colIdx < colMeta.size && occupiedUntilRow[colIdx] >= rowIdx) {
                    colIdx++
                }
                if (colIdx >= colMeta.size) break

                val attrs = td.groupValues[1]
                val cellHtml = td.groupValues[2]
                val rowspan = rowspanRegex.find(attrs)?.groupValues?.get(1)?.toIntOrNull() ?: 1

                if (rowspan > 1) {
                    occupiedUntilRow[colIdx] = rowIdx + rowspan - 1
                }

                val isClassCell = !attrs.contains("notAvailable") && !attrs.contains("empty") && cellHtml.contains("subject")
                if (isClassCell) {
                    val (dayIdx, weekType) = colMeta[colIdx]
                    val startTime = rowTimes.getOrNull(rowIdx)?.first ?: ""
                    val endRow = (rowIdx + rowspan - 1).coerceAtMost(rowTimes.lastIndex)
                    val endTime = rowTimes.getOrNull(endRow)?.second ?: startTime

                    val subject = extractSpanOrDiv(cellHtml, "subject")
                    val activity = extractSpanOrDiv(cellHtml, "activitytag")
                    val teacher = extractSpanOrDiv(cellHtml, "teacher")
                    val room = extractSpanOrDiv(cellHtml, "room")
                    val students = extractSpanOrDiv(cellHtml, "studentsset")

                    items.add(
                        PeiClassItem(
                            dayIndex = dayIdx,
                            weekType = weekType,
                            startTime = padTime(startTime),
                            endTime = padTime(endTime),
                            subject = subject,
                            activityType = activity,
                            teacher = teacher,
                            room = room,
                            studentsSet = students
                        )
                    )
                }
                colIdx++
            }
        }
        return items.sortedWith(compareBy({ it.dayIndex }, { it.weekType }, { it.startTime }))
    }

    private fun extractSpanOrDiv(cellHtml: String, className: String): String {
        val m = Regex(
            "<(?:span|div)[^>]*class=\"[^\"]*\\b$className\\b[^\"]*\"[^>]*>(.*?)</(?:span|div)>",
            RegexOption.DOT_MATCHES_ALL
        ).find(cellHtml)
        return cleanText(m?.groupValues?.get(1).orEmpty())
    }

    private fun parseTimeRange(raw: String): Pair<String, String> {
        val clean = raw.replace("➜", "").trim()
        val parts = clean.split("-")
        return if (parts.size == 2) parts[0].trim() to parts[1].trim() else clean to clean
    }

    private fun padTime(t: String): String {
        val parts = t.split(":")
        return if (parts.size == 2 && parts[0].length == 1) "0${parts[0]}:${parts[1]}" else t
    }

    fun buildSemesterEvents(
        groupName: String,
        classes: List<PeiClassItem>,
        currentWeekType: String,
        today: LocalDate = LocalDate.now(),
        calendar: PrzAcademicCalendarData? = null
    ): List<ScheduleEvent> {
        if (classes.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        val fmt = DateTimeFormatter.ISO_LOCAL_DATE

        val (semStart, semEnd) = calendar?.semesterBoundsFor(today)
            ?: if (today.monthValue >= 9 || today.monthValue <= 2) {
                val startYear = if (today.monthValue >= 9) today.year else today.year - 1
                LocalDate.of(startYear, 10, 1) to LocalDate.of(startYear + 1, 2, 28)
            } else {
                LocalDate.of(today.year, 2, 20) to LocalDate.of(today.year, 6, 30)
            }

        val effectiveStart = maxOf(semStart, today.minusDays(14))
        val effectiveEnd = if (effectiveStart.isAfter(semEnd)) today.plusDays(90) else semEnd

        val currentMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val otherWeek = if (currentWeekType == "A") "B" else "A"
        val result = mutableListOf<ScheduleEvent>()

        var d = effectiveStart
        while (!d.isAfter(effectiveEnd)) {
            val dow = d.dayOfWeek.value // 1=Mon .. 7=Sun
            val canTeach = dow in 1..5 && (calendar == null || calendar.isTeachingDay(d))
            if (canTeach) {
                val dayIdx = dow - 1
                val weekForDate = if (calendar != null) {
                    calendar.weekTypeFor(d, currentWeekType, today)
                } else {
                    val dMonday = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                    val weekDelta = abs(ChronoUnit.WEEKS.between(currentMonday, dMonday))
                    if (weekDelta % 2L == 0L) currentWeekType else otherWeek
                }
                val ymd = d.format(fmt)

                classes.filter { it.dayIndex == dayIdx && it.weekType == weekForDate }
                    .forEach { item ->
                        result.add(
                            ScheduleEvent(
                                id = "pei_${ymd}_${item.startTime}_${item.subject.hashCode()}",
                                courseId = groupName,
                                courseName = item.subject,
                                classType = item.activityType.ifBlank { "Zajęcia" },
                                dateYmd = ymd,
                                startTime = item.startTime,
                                endTime = item.endTime,
                                room = item.room,
                                building = "",
                                lecturer = item.teacher,
                                groupNumber = groupName,
                                source = "pei_import",
                                updatedAt = now
                            )
                        )
                    }
            }
            d = d.plusDays(1)
        }
        return result
    }

    private fun cleanText(raw: String): String {
        return raw.replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}

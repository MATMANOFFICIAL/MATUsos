package pl.edu.prz.usos.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pl.edu.prz.usos.data.model.ScheduleEvent
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

object IcalParser {

    suspend fun fetchAndParse(icalUrl: String): List<ScheduleEvent> = withContext(Dispatchers.IO) {
        val conn = (URL(icalUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 15000
            requestMethod = "GET"
        }
        val code = conn.responseCode
        if (code !in 200..299) {
            throw IllegalStateException("Błąd pobierania iCal: HTTP $code")
        }
        val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        parse(raw)
    }

    fun parse(rawIcs: String): List<ScheduleEvent> {
        // RFC 5545 line unfolding: CRLF or LF followed by space/tab
        val unfolded = rawIcs
            .replace("\r\n ", "")
            .replace("\r\n\t", "")
            .replace("\n ", "")
            .replace("\n\t", "")
        val lines = unfolded.lines()

        val events = mutableListOf<ScheduleEvent>()
        var inEvent = false
        val props = mutableMapOf<String, String>()
        val now = System.currentTimeMillis()

        for (line in lines) {
            val trimmed = line.trim()
            when {
                trimmed.equals("BEGIN:VEVENT", ignoreCase = true) -> {
                    inEvent = true
                    props.clear()
                }
                trimmed.equals("END:VEVENT", ignoreCase = true) -> {
                    if (inEvent) {
                        buildEvent(props, now)?.let { events.add(it) }
                    }
                    inEvent = false
                    props.clear()
                }
                inEvent -> {
                    val colonIdx = line.indexOf(':')
                    if (colonIdx > 0) {
                        val keyPart = line.substring(0, colonIdx).substringBefore(';').uppercase()
                        val valuePart = unescapeIcs(line.substring(colonIdx + 1))
                        props[keyPart] = valuePart
                    }
                }
            }
        }
        return events
    }

    private fun buildEvent(props: Map<String, String>, now: Long): ScheduleEvent? {
        val startRaw = props["DTSTART"] ?: return null
        val endRaw = props["DTEND"] ?: startRaw
        val startDt = parseIcsDateTime(startRaw) ?: return null
        val endDt = parseIcsDateTime(endRaw) ?: startDt

        val summary = props["SUMMARY"]?.trim().orEmpty().ifBlank { "Zajęcia" }
        val location = props["LOCATION"]?.trim().orEmpty()
        val description = props["DESCRIPTION"]?.trim().orEmpty()
        val uid = props["UID"]?.trim().orEmpty()

        val (courseName, classType) = splitSummary(summary)
        val dateYmd = startDt.toLocalDate().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
        val id = if (uid.isNotBlank()) "ical_${uid}_${dateYmd}" else "ical_${dateYmd}_${startDt.format(timeFmt)}_${courseName.hashCode()}"

        return ScheduleEvent(
            id = id,
            courseId = "ICAL",
            courseName = courseName,
            classType = classType,
            dateYmd = dateYmd,
            startTime = startDt.format(timeFmt),
            endTime = endDt.format(timeFmt),
            room = location,
            building = "",
            lecturer = description.lines().firstOrNull { it.isNotBlank() }?.take(80).orEmpty(),
            groupNumber = "",
            source = "ical",
            updatedAt = now
        )
    }

    private fun splitSummary(summary: String): Pair<String, String> {
        val match = Regex("^(.*?)\\s*[-–\\[]\\s*(Wykład|Laboratorium|Ćwiczenia|Projekt|Seminarium|Konwersatorium|Lektorat|WF)\\]?$", RegexOption.IGNORE_CASE)
            .find(summary)
        return if (match != null) {
            match.groupValues[1].trim() to match.groupValues[2].trim()
        } else {
            summary to "Zajęcia"
        }
    }

    private fun parseIcsDateTime(raw: String): LocalDateTime? {
        val clean = raw.trim()
        return try {
            when {
                clean.endsWith("Z") && clean.length >= 16 -> {
                    val utc = LocalDateTime.parse(clean.dropLast(1), DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss"))
                    ZonedDateTime.of(utc, ZoneId.of("UTC"))
                        .withZoneSameInstant(ZoneId.systemDefault())
                        .toLocalDateTime()
                }
                clean.length == 15 && clean.contains('T') -> {
                    LocalDateTime.parse(clean, DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss"))
                }
                clean.length == 8 -> {
                    LocalDateTime.parse("${clean}T080000", DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss"))
                }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun unescapeIcs(value: String): String =
        value.replace("\\n", "\n")
            .replace("\\,", ",")
            .replace("\\;", ";")
            .replace("\\\\", "\\")
}

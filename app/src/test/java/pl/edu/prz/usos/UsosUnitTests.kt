package pl.edu.prz.usos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.edu.prz.usos.data.remote.IcalParser
import pl.edu.prz.usos.data.remote.OAuth1Signer
import pl.edu.prz.usos.data.remote.PeiGeneralTimetableParser
import pl.edu.prz.usos.widget.ScheduleWidgetProvider

class UsosUnitTests {

    @Test
    fun icalParser_parsesCourseAndLocation() {
        val sampleIcs = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:prz-123
            DTSTART:20261201T080000
            DTEND:20261201T093000
            SUMMARY:Algorytmy i struktury danych - Laboratorium
            LOCATION:Budynek L, s. L-214
            DESCRIPTION:mgr inż. Anna Nowak
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val events = IcalParser.parse(sampleIcs)
        assertEquals(1, events.size)
        val e = events.first()
        assertEquals("Algorytmy i struktury danych", e.courseName)
        assertEquals("Laboratorium", e.classType)
        assertEquals("2026-12-01", e.dateYmd)
        assertEquals("08:00", e.startTime)
        assertEquals("09:30", e.endTime)
        assertEquals("Budynek L, s. L-214", e.room)
    }

    @Test
    fun oauth1Signer_buildsValidHeader() {
        val header = OAuth1Signer.buildAuthorizationHeader(
            method = "GET",
            baseUrl = "https://usosapps.prz.edu.pl/services/tt/student",
            queryParams = mapOf("start" to "2026-12-01", "days" to "7"),
            consumerKey = "testKey",
            consumerSecret = "testSecret",
            token = "tok",
            tokenSecret = "tokSec"
        )
        assertTrue(header.startsWith("OAuth "))
        assertTrue(header.contains("oauth_consumer_key=\"testKey\""))
        assertTrue(header.contains("oauth_token=\"tok\""))
        assertTrue(header.contains("oauth_signature_method=\"HMAC-SHA1\""))
        assertTrue(header.contains("oauth_signature=\""))
    }

    @Test
    fun widgetOffsetLabels_coverMultipleDaysForwardAndBackward() {
        assertEquals("Dziś (kliknij, aby wrócić)", ScheduleWidgetProvider.formatOffsetLabel(0))
        assertEquals("Jutro (+1 dzień)", ScheduleWidgetProvider.formatOffsetLabel(1))
        assertEquals("Pojutrze (+2 dni)", ScheduleWidgetProvider.formatOffsetLabel(2))
        assertEquals("Za 7 dni", ScheduleWidgetProvider.formatOffsetLabel(7))
        assertEquals("Wczoraj (-1 dzień)", ScheduleWidgetProvider.formatOffsetLabel(-1))
        assertEquals("Przedwczoraj (-2 dni)", ScheduleWidgetProvider.formatOffsetLabel(-2))
        assertEquals("14 dni temu", ScheduleWidgetProvider.formatOffsetLabel(-14))
    }

    @Test
    fun peiGeneralParser_extractsGroupsAndRowspanClasses() {
        val sampleHtml = """
            <html><body>
            <td>Rozkład zajęć dydaktycznych na semestr zimowy r. ak. 2026/27 na WEiI PRz</td>
            <ul><li><p><strong>F3 - Informatyka</strong></p><ul><li><a href="#table_127">F3T-L12</a></li></ul></li></ul>
            <table id="table_127" border="1">
              <thead><tr><td></td><th class="xAxis">Poniedziałek A</th><th class="xAxis">Poniedziałek B</th><td></td></tr></thead>
              <tbody>
                <tr>
                  <th class="yAxis">➜8:45-9:00</th>
                  <td rowspan="2" class="c_41"><div class="line1"><span class="subject">Cyberbezpieczeństwo</span><span class="activitytag"> Projekt</span></div><div class="teacher line2">Nycz Mariusz</div><div class="room line3">A113</div></td>
                  <td class="empty"><span class="empty">---</span></td>
                  <th class="yAxis">➜8:45-9:00</th>
                </tr>
                <tr>
                  <th class="yAxis">9:00-9:15</th>
                  <td class="empty"><span class="empty">---</span></td>
                  <th class="yAxis">9:00-9:15</th>
                </tr>
              </tbody>
            </table>
            </body></html>
        """.trimIndent()

        val index = PeiGeneralTimetableParser.parseIndex(sampleHtml)
        assertEquals(1, index.groups.size)
        assertEquals("F3T-L12", index.groups[0].groupName)
        assertEquals("table_127", index.groups[0].tableId)

        val classes = PeiGeneralTimetableParser.parseGroupTable(sampleHtml, "table_127")
        assertEquals(1, classes.size)
        assertEquals("08:45", classes[0].startTime)
        assertEquals("9:15", classes[0].endTime.trimStart('0'))
        assertEquals("A", classes[0].weekType)
        assertEquals("Cyberbezpieczeństwo", classes[0].subject)
        assertEquals("Projekt", classes[0].activityType)
        assertEquals("A113", classes[0].room)

        val semesterEvents = PeiGeneralTimetableParser.buildSemesterEvents(
            groupName = "F3T-L12",
            classes = classes,
            currentWeekType = "A",
            today = java.time.LocalDate.of(2026, 11, 30)
        )
        assertTrue(semesterEvents.isNotEmpty())
        assertTrue(semesterEvents.all { it.dateYmd in "2026-11-16".."2027-02-28" })
    }
}

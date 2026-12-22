package pl.edu.prz.usos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.edu.prz.usos.data.local.UsosRepository
import pl.edu.prz.usos.data.model.GradeItem
import pl.edu.prz.usos.data.model.TestItem
import pl.edu.prz.usos.data.model.termSortKey
import pl.edu.prz.usos.data.remote.FacultyResourceKind
import pl.edu.prz.usos.data.remote.FacultyScheduleScraper
import pl.edu.prz.usos.data.remote.IcalParser
import pl.edu.prz.usos.data.remote.OAuth1Signer
import pl.edu.prz.usos.data.remote.PeiGeneralTimetableParser
import pl.edu.prz.usos.data.remote.PrzAcademicCalendarRepository
import pl.edu.prz.usos.ui.theme.CustomBaseBg
import pl.edu.prz.usos.ui.theme.ThemeMode
import pl.edu.prz.usos.widget.ScheduleWidgetProvider
import pl.edu.prz.usos.widget.ScheduleWidgetTheme
import java.net.URL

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
    fun widgetPalette_followsSystemAndFixedThemeModes() {
        val systemLight = ScheduleWidgetTheme.paletteFor(
            ThemeMode.SYSTEM, false, CustomBaseBg.DARK, 0, 0, 0
        )
        val systemDark = ScheduleWidgetTheme.paletteFor(
            ThemeMode.SYSTEM, true, CustomBaseBg.LIGHT, 0, 0, 0
        )
        val forcedLight = ScheduleWidgetTheme.paletteFor(
            ThemeMode.LIGHT, true, CustomBaseBg.DARK, 0, 0, 0
        )

        assertEquals(0xFFF4F6FA.toInt(), systemLight.background)
        assertEquals(0xFF081124.toInt(), systemDark.background)
        assertEquals(systemLight.background, forcedLight.background)
    }

    @Test
    fun widgetPalette_usesCustomThemeColors() {
        val palette = ScheduleWidgetTheme.paletteFor(
            ThemeMode.CUSTOM,
            systemDark = false,
            customBg = CustomBaseBg.CREAM,
            customHeader = 0xFF123456.toInt(),
            customPrimary = 0xFFABCDEF.toInt(),
            customSecondary = 0xFF654321.toInt()
        )

        assertEquals(CustomBaseBg.CREAM.bgLong.toInt(), palette.background)
        assertEquals(0xFF123456.toInt(), palette.header)
        assertEquals(0xFFABCDEF.toInt(), palette.timeText)
        assertEquals(0xFF654321.toInt(), palette.headerSubtext)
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

    @Test
    fun facultyScraper_extractsPdfDocXlsAndUsosLinks() {
        val html = """
            <a href="/fcp/abc/i_mp-di.pdf">I MP-DI</a>
            <a href="/fcp/xyz/zbp.docx">I ZBP ZL</a>
            <a href="/fcp/qwe/plan.xls">Inżynieria w medycynie</a>
            <a href="https://usos.prz.edu.pl/kontroler.php?_action=katalog2/przedmioty/pokazPlanGrupyPrzedmiotow2&amp;grupa_kod=CH0-DI-01">CH1-DI</a>
        """.trimIndent()
        val items = FacultyScheduleScraper.parseLinks(html, URL("https://wbmil.prz.edu.pl/dla-studentow/rozklady-zajec"), "Stacjonarne")
        assertEquals(4, items.size)
        assertEquals(FacultyResourceKind.PDF, items[0].kind)
        assertEquals("https://wbmil.prz.edu.pl/fcp/abc/i_mp-di.pdf", items[0].url)
        assertEquals(FacultyResourceKind.DOC, items[1].kind)
        assertEquals(FacultyResourceKind.XLS, items[2].kind)
        assertEquals(FacultyResourceKind.USOS, items[3].kind)
    }

    @Test
    fun termSortKey_ordersSemestersNewestFirst() {
        val terms = listOf("2025/26Z", "2026/27Z", "2025/26L", "2026/27L")
        val sorted = terms.sortedByDescending { termSortKey(it) }
        assertEquals(listOf("2026/27L", "2026/27Z", "2025/26L", "2025/26Z"), sorted)
    }

    @Test
    fun przAcademicCalendar_resolvesWeekAAndWeekB() {
        val cal = PrzAcademicCalendarRepository.getBuiltinFallback(java.time.LocalDate.of(2026, 12, 8))
        assertEquals("B", cal.weekTypeFor(java.time.LocalDate.of(2026, 12, 8)))
        assertEquals("A", cal.weekTypeFor(java.time.LocalDate.of(2026, 12, 14)))
        assertEquals("A", cal.weekTypeFor(java.time.LocalDate.of(2026, 10, 5)))
        assertEquals("B", cal.weekTypeFor(java.time.LocalDate.of(2027, 1, 7)))
        assertEquals("A", cal.weekTypeFor(java.time.LocalDate.of(2027, 3, 1)))
        assertEquals("B", cal.weekTypeFor(java.time.LocalDate.of(2027, 3, 8)))
    }

    @Test
    fun unreadTracking_detectsNewAndChangedItemsWithoutBreakingOnResync() {
        val g1 = GradeItem("g1", "C1", "Algorytm", "2026/27Z", "Zimowy 26/27", "Wykład", "4.0", "", 4.0, 1, "2026-12-01", "", 100L)
        val g2 = GradeItem("g2", "C2", "Grafika", "2026/27Z", "Zimowy 26/27", "Lab", "5.0", "", 2.0, 1, "2026-12-20", "", 200L)
        val g1Updated = g1.copy(valueSymbol = "4.5", updatedAt = 300L)
        val g1ResyncedSame = g1.copy(updatedAt = 999L, dateModified = "2026-12-22")

        val seenGrades = mapOf("g1" to UsosRepository.gradeFingerprint(g1))
        assertEquals(emptySet<String>(), UsosRepository.findUnreadIds(listOf(g1ResyncedSame), seenGrades, { it.id }, UsosRepository::gradeFingerprint))
        assertEquals(setOf("g2"), UsosRepository.findUnreadIds(listOf(g1, g2), seenGrades, { it.id }, UsosRepository::gradeFingerprint))
        assertEquals(setOf("g1"), UsosRepository.findUnreadIds(listOf(g1Updated), seenGrades, { it.id }, UsosRepository::gradeFingerprint))

        val t1 = TestItem("t1", "n1", "C1", "SO", "Projekt", "Projekt", null, 20.0, null, "2026-12-01", "", false, 100L, "2026/27Z")
        val t2 = TestItem("t2", "n2", "C2", "Grafika", "Sprawdzian 1", "Kolokwium", 15.0, 20.0, "4.0", "2026-12-20", "", true, 200L, "2026/27Z")
        val t1ResyncedSame = t1.copy(dateYmd = "2026-12-22", updatedAt = 500L)
        val t1Graded = t1.copy(points = 18.0, updatedAt = 600L)

        val seenTests = mapOf("t1" to UsosRepository.testFingerprint(t1))
        assertEquals(emptySet<String>(), UsosRepository.findUnreadIds(listOf(t1ResyncedSame), seenTests, { it.id }, UsosRepository::testFingerprint))
        assertEquals(setOf("t2"), UsosRepository.findUnreadIds(listOf(t1, t2), seenTests, { it.id }, UsosRepository::testFingerprint))
        assertEquals(setOf("t1"), UsosRepository.findUnreadIds(listOf(t1Graded), seenTests, { it.id }, UsosRepository::testFingerprint))
    }
}

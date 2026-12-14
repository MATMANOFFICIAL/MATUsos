package pl.edu.prz.usos.data.remote

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ScheduleFetchResultTest {
    @Test
    fun windowStartsAtCurrentSemesterAndEndsAfterRequestedForwardDays() {
        val (start, endExclusive) = ScheduleFetchResult.windowFor(
            today = LocalDate.parse("2026-12-14"),
            includeSemesterHistory = true
        )

        assertEquals(LocalDate.parse("2026-10-01"), start)
        assertEquals(LocalDate.parse("2027-02-01"), endExclusive)
    }

    @Test
    fun normalSyncUsesRequestedBackDaysWithoutFetchingSemesterHistory() {
        val (start, endExclusive) = ScheduleFetchResult.windowFor(
            today = LocalDate.parse("2026-08-20")
        )

        assertEquals(LocalDate.parse("2026-08-13"), start)
        assertEquals(LocalDate.parse("2026-10-08"), endExclusive)
    }
}

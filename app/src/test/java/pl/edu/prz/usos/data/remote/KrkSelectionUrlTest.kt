package pl.edu.prz.usos.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KrkSelectionUrlTest {
    @Test
    fun extractsSelectableSubjectPageFromJavascriptLink() {
        val url = KrkSyllabusRepository.extractSelectionPageUrl(
            "javascript:plany_getLnk('plany.pl?lng=PL&amp;W=4&amp;K=F&amp;S=468&amp;C=2026')"
        )

        assertEquals(
            "https://krk.prz.edu.pl/plany.pl?lng=PL&W=4&K=F&S=468&C=2026",
            url
        )
    }

    @Test
    fun ordinaryCardLinkIsNotTreatedAsSelectablePage() {
        assertNull(
            KrkSyllabusRepository.extractSelectionPageUrl(
                "https://krk.prz.edu.pl/karta.pl?mk=2782"
            )
        )
    }
}

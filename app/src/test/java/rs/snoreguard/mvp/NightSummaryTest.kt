package rs.snoreguard.mvp

import org.junit.Assert.assertEquals
import org.junit.Test

class NightSummaryTest {
    @Test fun durationsReadNaturally() {
        assertEquals("14 s", NightSummary.duration(14))
        assertEquals("1 min 29 s", NightSummary.duration(89))
        assertEquals("12 min", NightSummary.duration(12 * 60 + 20))
        assertEquals("6 h 55 min", NightSummary.duration(6 * 3600 + 55 * 60))
        assertEquals("0 s", NightSummary.duration(-5))
    }

    @Test fun headlineFollowsScoreBands() {
        assertEquals("Skoro bez hrkanja", NightSummary.headline(0))
        assertEquals("Malo hrkanja", NightSummary.headline(10))
        assertEquals("Umereno hrkanje", NightSummary.headline(40))
        assertEquals("Mnogo hrkanja", NightSummary.headline(80))
        assertEquals("Noć je prekratka za procenu", NightSummary.headline(null))
    }

    @Test fun sentencesSayWhatHappenedInPlainWords() {
        assertEquals(listOf(
            "Hrkanje: oko 14 s tokom 6 h 55 min praćenja.",
            "Sat je zavibrirao 6 puta. Posle 5 od 5 vibracija hrkanje je prestalo.",
            "Bolje nego tvoj prosek poslednjih noći."),
            NightSummary.sentences(snoreSeconds = 14, monitoredSeconds = 6 * 3600 + 55 * 60,
                alertSeries = 6, settled = 5, assessed = 5, score = 2, average = 9))
    }

    @Test fun noAlarmsAndNoHistoryKeepItShort() {
        assertEquals(listOf("Hrkanje: oko 0 s tokom 7 h praćenja.", "Sat nije morao da vibrira."),
            NightSummary.sentences(0, 7 * 3600, alertSeries = 0, settled = 0, assessed = 0, score = 0, average = null))
    }

    @Test fun vibrationWithoutAssessmentDoesNotClaimAnEffect() {
        assertEquals("Sat je zavibrirao 1 put.",
            NightSummary.sentences(30, 3600, 1, 0, 0, 3, null)[1])
    }

    @Test fun worseAndEqualComparisons() {
        assertEquals("Više nego tvoj prosek poslednjih noći.", NightSummary.sentences(60, 3600, 0, 0, 0, 30, 10).last())
        assertEquals("Kao tvoj prosek poslednjih noći.", NightSummary.sentences(60, 3600, 0, 0, 0, 10, 10).last())
    }
}

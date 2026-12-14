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
        assertEquals("Skoro bez hrkanja — odlična noć", NightSummary.headline(0))
        assertEquals("Malo hrkanja", NightSummary.headline(10))
        assertEquals("Umereno hrkanje", NightSummary.headline(40))
        assertEquals("Mnogo hrkanja", NightSummary.headline(80))
        assertEquals("Nema skora za ovu noć", NightSummary.headline(null))
    }

    @Test fun sentencesNeverClaimTheWatchVibrated() {
        assertEquals(listOf(
            "Hrkanje: oko 14 s tokom 6 h 55 min praćenja.",
            "SnoreGuard je poslao 6 vibracija na sat. Posle 5 od 5 vibracija hrkanje je prestalo u roku od 30 s.",
            "Manje hrkanja nego tvoj prosek (9)."),
            NightSummary.sentences(snoreSeconds = 14, monitoredSeconds = 6 * 3600 + 55 * 60,
                alertSeries = 6, settled = 5, assessed = 5, score = 2, average = 9, watchConfirmed = true))
    }

    @Test fun noVibrationNeeded() {
        assertEquals(listOf("Hrkanje: oko 0 s tokom 7 h praćenja.", "Nije bilo potrebe za vibracijom."),
            NightSummary.sentences(0, 7 * 3600, 0, 0, 0, 0, null, watchConfirmed = false))
    }

    @Test fun vibrationCountsAreDeclinedAndUnprovenWatchIsFlagged() {
        val one = NightSummary.sentences(30, 3600, 1, 0, 0, 3, null, watchConfirmed = false)
        assertEquals("SnoreGuard je poslao 1 vibraciju na sat.", one[1])
        assertEquals("Vibracija na satu još nije proverena probom — proba je u Pripremi.", one[2])
        assertEquals("SnoreGuard je poslao 3 vibracije na sat.", NightSummary.sentences(30, 3600, 3, 0, 0, 3, null, true)[1])
    }

    @Test fun comparisonsAreParallelAndCarryTheAverage() {
        assertEquals("Više hrkanja nego tvoj prosek (10).", NightSummary.sentences(60, 3600, 0, 0, 0, 30, 10, true).last())
        assertEquals("Oko tvog proseka (10).", NightSummary.sentences(60, 3600, 0, 0, 0, 10, 10, true).last())
    }

    @Test fun missingScoreSaysWhy() {
        assertEquals("Praćenje je trajalo kraće od 30 min — premalo za skor.", NightSummary.missingScore(20 * 60, 0.95))
        assertEquals("Skor nije izračunat: analizirano je samo 52% noći. Mikrofon je možda bio zauzet ili je praćenje prekinuto.",
            NightSummary.missingScore(7 * 3600, 0.52))
        assertEquals("Skor nije dostupan za ovu noć.", NightSummary.missingScore(7 * 3600, null))
    }

    @Test fun vibrationCardShowsHowOftenItHelped() {
        val card = NightSummary.vibrationCard(settled = 5, assessed = 6, quietSeconds = listOf(8, 12, 30, 10, 15))!!
        assertEquals("Vibracija je pomogla 5 od 6 puta", card.title)
        assertEquals("●●●●●○", card.dots)
        assertEquals("Hrkanje je obično prestalo za 12 s.", card.detail)
        assertEquals(null, NightSummary.vibrationCard(0, 0, emptyList()))
        assertEquals("Vibracija je pomogla 1 od 1 put", NightSummary.vibrationCard(1, 1, emptyList())!!.title)
        assertEquals("", NightSummary.vibrationCard(1, 1, emptyList())!!.detail)
    }

    @Test fun manyVibrationsKeepTheDotsShort() {
        assertEquals("●●●●●●●●○○ +2", NightSummary.vibrationCard(9, 12, emptyList())!!.dots)
    }

    @Test fun quietGapsHaveNoHourlyRate() {
        assertEquals("Nije bilo tihih razmaka od 10 s i duže posle hrkanja.", NightSummary.quietGaps(0, null))
        assertEquals("7 tihih razmaka · najduži 24 s", NightSummary.quietGaps(7, 24))
        assertEquals("1 tihi razmak · najduži 12 s", NightSummary.quietGaps(1, 12))
        assertEquals("3 tiha razmaka · najduži 15 s", NightSummary.quietGaps(3, 15))
    }

    @Test fun scoreStatsAreShortAndCheckable() {
        assertEquals(listOf("14 s" to "hrkanja · 0%", "6" to "vibracija", "5 od 6" to "pomoglo"),
            NightSummary.scoreStats(snoreSeconds = 14, positivePercent = 0.3, alertSeries = 6, settled = 5, assessed = 6))
        assertEquals(listOf("14 min" to "hrkanja · 3%", "0" to "vibracija", "—" to "pomoglo"),
            NightSummary.scoreStats(14 * 60 + 29, 3.2, 0, 0, 0))
    }

    @Test fun doctorOverviewRowIsReadableWithoutTechnicalTerms() {
        assertEquals(listOf("6 h 55 min", "12 · malo", "14 min (3%)", "6", "5 od 6", "Alkohol, Umor"),
            NightSummary.overviewCells(monitoredSeconds = 6 * 3600 + 55 * 60, score = 12, snoreSeconds = 14 * 60,
                positivePercent = 3.2, alertSeries = 6, settled = 5, assessed = 6, factors = listOf("Alkohol", "Umor")))
        assertEquals(listOf("20 min", "—", "0 s", "0", "—", "—"),
            NightSummary.overviewCells(20 * 60, null, 0, null, 0, 0, 0, emptyList()))
    }
}

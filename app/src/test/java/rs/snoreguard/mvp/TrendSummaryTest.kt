package rs.snoreguard.mvp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrendSummaryTest {
    @Test fun headlineShowsRecentAverageAndThePreviousWeek() {
        assertEquals("Prosek poslednjih 7 noći: 32 (prethodnih 7: 41)",
            TrendSummary.headline(listOf(30, 34, 32, 31, 33, 32, 32), listOf(40, 42, 41, 41, 40, 42, 41)))
        assertEquals("Prosek poslednje 3 noći: 10", TrendSummary.headline(listOf(9, 10, 11), emptyList()))
        assertEquals("Još nema noći sa skorom", TrendSummary.headline(emptyList(), emptyList()))
    }

    @Test fun monthLineComparesWithThePreviousMonth() {
        assertEquals("Decembar: prosek 31 · novembar 44", TrendSummary.monthLine("decembar", 31, "novembar", 44))
        assertEquals("Decembar: prosek 31", TrendSummary.monthLine("decembar", 31, "novembar", null))
        assertNull(TrendSummary.monthLine("decembar", null, "novembar", 44))
    }

    @Test fun baselineChangeNeedsThreeBaselineNightsAndAWeek() {
        assertEquals("Hrkanje ovih 7 dana: −22% u odnosu na tvoju polaznu tačku (prve 3 noći).",
            TrendSummary.baselineChange(listOf(40, 50, 45), listOf(35, 35, 35)))
        assertEquals("Hrkanje ovih 7 dana: +20% u odnosu na tvoju polaznu tačku (prve 3 noći).",
            TrendSummary.baselineChange(listOf(20, 20, 20), listOf(24)))
        assertEquals("Hrkanje ovih 7 dana: kao na polaznoj tački (prve 3 noći).",
            TrendSummary.baselineChange(listOf(20, 20, 20), listOf(20)))
        assertEquals("Polazna tačka (prve 3 noći) je već bila skoro bez hrkanja.",
            TrendSummary.baselineChange(listOf(2, 3, 1), listOf(4)))
        assertNull(TrendSummary.baselineChange(listOf(40, 50), listOf(30)))
        assertNull(TrendSummary.baselineChange(listOf(40, 50, 45), emptyList()))
    }

    @Test fun factorVerdictUsesTheTenPointRule() {
        assertEquals("verovatno više hrkanja", TrendSummary.factorVerdict(18))
        assertEquals("verovatno manje hrkanja", TrendSummary.factorVerdict(-12))
        assertEquals("nema jasne razlike", TrendSummary.factorVerdict(9))
    }

    @Test fun pendingFactorsSayHowManyNightsAreMissing() {
        val nights = listOf(
            NightFactors.Night(setOf("alcohol"), 40),
            NightFactors.Night(setOf("none"), 10), NightFactors.Night(setOf("none"), 12), NightFactors.Night(setOf("none"), 11))
        assertEquals(listOf("Alkohol: još 2 noći sa ovim faktorom"), TrendSummary.pendingFactors(nights))
    }

    @Test fun spikeNoteNamesTaggedFactorsAndPointsToTheTrend() {
        assertEquals("Ova noć je dosta iznad tvog proseka. Označeno: alkohol, zapušen nos. Prati trend, ne jednu noć.",
            NightSummary.trendNote(score = 50, average = 30, factors = listOf("Alkohol", "Zapušen nos")))
        assertEquals("Ova noć je dosta iznad tvog proseka. Prati trend, ne jednu noć.",
            NightSummary.trendNote(50, 30, emptyList()))
        assertNull(NightSummary.trendNote(40, 30, emptyList()))
        assertNull(NightSummary.trendNote(50, null, emptyList()))
    }
}

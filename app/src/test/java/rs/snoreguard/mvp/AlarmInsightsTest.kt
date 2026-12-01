package rs.snoreguard.mvp

import org.junit.Assert.*
import org.junit.Test

class AlarmInsightsTest {
    private fun session(start: Long, response: AlertResponseTracker.Snapshot) =
        AlarmInsights.Session(start,"HIGH","STRONG",false,response)

    @Test fun ratesArePooledAndIncompleteExcluded() {
        val a = AlertResponseTracker.Snapshot(started=2,quiet=1,inconclusive=1,
            timing=AlertResponseTracker.Timing(returns=1,sumQuietMs=20000))
        val b = AlertResponseTracker.Snapshot(started=9,returned=2,continued=7,
            timing=AlertResponseTracker.Timing(returns=2,sumQuietMs=100000))
        val s = AlarmInsights.summarize(listOf(session(10,a),session(11,b)))
        assertEquals(10L,s.assessed)
        assertEquals(30.0,s.settledPercent!!,0.0001)
        assertEquals(40.0,s.meanQuietSeconds!!,0.0001)
        assertEquals(1L,s.inconclusive)
    }
    @Test fun missingMeasurementsAreNotZeroAndFilterIsInclusive() {
        val row = session(10,AlertResponseTracker.Snapshot())
        assertNull(AlarmInsights.summarize(listOf(row)).settledPercent)
        assertNull(AlarmInsights.summarize(emptyList()).meanQuietSeconds)
        assertEquals(1,AlarmInsights.select(listOf(row),10,10,"HIGH").size)
        assertTrue(AlarmInsights.select(listOf(row),11,20,"HIGH").isEmpty())
        assertTrue(AlarmInsights.select(listOf(row),10,10,"LOW").isEmpty())
    }
    @Test fun adaptationCountsOnlyChangedDecisions() {
        val tracker = AdaptiveDecisionStats()
        tracker.observe(0.15f,0.1f,0.2f)
        tracker.observe(0.08f,0.1f,0.05f)
        tracker.observe(0.5f,0.1f,0.2f)
        val s = tracker.snapshot(true,3)
        assertEquals(3,s.evaluated)
        assertEquals(1,s.rejected)
        assertEquals(1,s.added)
    }
    private fun modeRows(mode: String, quiet: Int, continued: Int, inconclusive: Int = 0,
                         nights: Int = 3, smart: Boolean? = false) =
        (1..nights).map { AlarmInsights.Session(it.toLong(), "HIGH", mode, smart,
            AlertResponseTracker.Snapshot(started=quiet+continued+inconclusive,
                quiet=quiet, continued=continued, inconclusive=inconclusive)) }

    @Test fun recommendationRequiresEnoughComparableData() {
        assertTrue(AlarmInsights.recommendation(modeRows("A",9,1)).contains("nema dovoljno"))
        assertTrue(AlarmInsights.recommendation(modeRows("A",9,1)+modeRows("B",5,5,nights=2)).contains("nema dovoljno"))
        assertTrue(AlarmInsights.recommendation(modeRows("A",9,1)+modeRows("B",5,5,inconclusive=5)).contains("nema dovoljno"))
        assertTrue(AlarmInsights.recommendation(modeRows("A",9,1)+modeRows("B",5,5,smart=null)).contains("nema dovoljno"))
    }

    @Test fun recommendationDoesNotPreferNearlyEqualModes() {
        assertTrue(AlarmInsights.recommendation(modeRows("A",19,1)+modeRows("B",18,2)).contains("Nema jasne prednosti"))
    }

    @Test fun recommendationReportsObservedWinnerWithoutChangingSettings() {
        val result = AlarmInsights.recommendation(modeRows("A",9,1)+modeRows("B",5,5))
        assertTrue(result.contains("A,"))
        assertTrue(result.contains("27/30"))
        assertTrue(result.contains("Podešavanja nisu promenjena"))
    }
}

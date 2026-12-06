package rs.snoreguard.mvp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NightChartsTest {
    @Test fun scoreScalesPositiveWindowsAndRespectsQualityGate() {
        assertEquals(40, NightCharts.score(10.0, 10))
        assertEquals(100, NightCharts.score(30.0, 30))
        assertEquals(0, NightCharts.score(0.0, 0))
        assertNull(NightCharts.score(10.0, null))
        assertNull(NightCharts.score(Double.NaN, 5))
    }

    @Test fun bandsUseFixedCuts() {
        assertEquals(NightCharts.Band.LOW, NightCharts.band(25))
        assertEquals(NightCharts.Band.MEDIUM, NightCharts.band(26))
        assertEquals(NightCharts.Band.MEDIUM, NightCharts.band(60))
        assertEquals(NightCharts.Band.HIGH, NightCharts.band(61))
    }

    @Test fun bucketsCountEventsPerTenMinutesAndIgnoreOutOfRange() {
        val duration = 35 * 60_000L
        val buckets = NightCharts.buckets(listOf(0, 30, 599, 600, 1_900, 2_100, 5_000, -3), duration)
        assertEquals(listOf(3, 1, 0, 1), buckets)
    }

    @Test fun bucketsAreEmptyForInvalidDuration() {
        assertTrue(NightCharts.buckets(listOf(1, 2), 0L).isEmpty())
    }

    @Test fun levelsMapFrequency() {
        assertEquals(listOf(0, 1, 1, 2, 2, 3), listOf(0, 1, 2, 3, 5, 6).map { NightCharts.level(it) })
    }

    @Test fun markersUseOutcomesWhenRecorded() {
        val start = 1_000_000L
        val end = start + 100_000L
        val series = listOf(
            AlertResponseTracker.Series(start + 10_000L, AlertResponseTracker.Outcome.QUIET),
            AlertResponseTracker.Series(start + 50_000L, AlertResponseTracker.Outcome.CONTINUED),
            AlertResponseTracker.Series(start + 60_000L, AlertResponseTracker.Outcome.RETURNED),
            AlertResponseTracker.Series(start + 70_000L, AlertResponseTracker.Outcome.INCONCLUSIVE),
            AlertResponseTracker.Series(end + 1L, AlertResponseTracker.Outcome.QUIET))
        val markers = NightCharts.markers(series, listOf(5), start, end)
        assertEquals(listOf(true, false, true, null), markers.map { it.helped })
        assertEquals(0.1f, markers.first().fraction, 0.0001f)
    }

    @Test fun markersFallBackToNotificationOffsets() {
        val markers = NightCharts.markers(null, listOf(50, 500), 0L, 100_000L)
        assertEquals(1, markers.size)
        assertEquals(0.5f, markers.single().fraction, 0.0001f)
        assertNull(markers.single().helped)
    }

    @Test fun averageRounds() {
        assertNull(NightCharts.average(emptyList()))
        assertEquals(43, NightCharts.average(listOf(NightCharts.TrendPoint(1, 42), NightCharts.TrendPoint(2, 43))))
    }
}

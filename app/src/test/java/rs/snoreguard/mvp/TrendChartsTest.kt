package rs.snoreguard.mvp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class TrendChartsTest {
    private val sunday = LocalDate.of(2026, 12, 6)

    @Test fun calendarIsMondayFirstAndEndsWithCurrentWeek() {
        val cells = TrendCharts.calendar(listOf(TrendCharts.DayScore(sunday, 42), TrendCharts.DayScore(sunday, 44)), sunday)
        assertEquals(35, cells.size)
        assertEquals(DayOfWeek.MONDAY, cells.first().first.dayOfWeek)
        assertEquals(sunday, cells.last().first)
        assertEquals(43, cells.last().second)
        assertNull(cells.first().second)
    }

    @Test fun weekdayAveragesNeedTwoNights() {
        val sat = sunday.minusDays(1)
        val avg = TrendCharts.weekdayAverages(listOf(
            TrendCharts.DayScore(sat, 60), TrendCharts.DayScore(sat.minusWeeks(1), 70), TrendCharts.DayScore(sunday, 30)))
        assertEquals(65, avg[DayOfWeek.SATURDAY.ordinal])
        assertNull(avg[DayOfWeek.SUNDAY.ordinal])
    }

    @Test fun rollingAverageUsesTrailingWindow() {
        assertEquals(listOf(10.0, 15.0, 20.0, 30.0), TrendCharts.rolling(listOf(10, 20, 30, 40), window = 3))
    }

    @Test fun hourLevelsFollowNightHoursAndThresholds() {
        val levels = TrendCharts.hourLevels(mapOf(22 to 1, 2 to 6, 3 to 16, 12 to 50))
        assertEquals(listOf(1, 0, 0, 0, 2, 3, 0, 0, 0, 0), levels)
    }

    @Test fun episodesSplitOnGapsAndDropSingles() {
        val e = TrendCharts.episodes(listOf(0, 20, 50, 200, 500, 530, 560, 1000))
        assertEquals(listOf(TrendCharts.Episode(0, 50, 3), TrendCharts.Episode(500, 560, 3)), e)
    }

    @Test fun episodeEndingUsesAlarmOutcomeInsideIt() {
        val ep = TrendCharts.Episode(100, 200, 5)
        val start = 1_000_000L
        val settled = listOf(AlertResponseTracker.Series(start + 150_000L, AlertResponseTracker.Outcome.QUIET))
        val continued = listOf(AlertResponseTracker.Series(start + 150_000L, AlertResponseTracker.Outcome.CONTINUED))
        assertEquals(true, TrendCharts.endedByAlarm(ep, start, settled))
        assertEquals(false, TrendCharts.endedByAlarm(ep, start, continued))
        assertNull(TrendCharts.endedByAlarm(ep, start, emptyList()))
    }

    @Test fun watchSummaryAddsUpNights() {
        val a = AlertResponseTracker.Snapshot(started = 4, quiet = 2, returned = 1, continued = 1,
            timing = AlertResponseTracker.Timing(noReturn10m = 2))
        val b = AlertResponseTracker.Snapshot(started = 2, quiet = 1, continued = 1)
        val s = TrendCharts.watchSummary(listOf(20, 10), listOf(a, b))
        assertEquals(30, s.episodes)
        assertEquals(6, s.series)
        assertEquals(4, s.settled)
        assertEquals(6, s.assessed)
        assertEquals(2, s.noReturn10m)
        assertEquals(67, s.settledPercent)
    }

    @Test fun medianHandlesOddEvenAndEmpty() {
        assertNull(TrendCharts.median(emptyList()))
        assertEquals(18, TrendCharts.median(listOf(30, 8, 18)))
        assertEquals(15, TrendCharts.median(listOf(10, 20, 8, 40)))
    }
}

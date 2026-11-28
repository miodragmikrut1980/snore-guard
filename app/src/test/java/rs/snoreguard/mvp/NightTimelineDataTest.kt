package rs.snoreguard.mvp

import java.time.Instant
import java.time.ZoneId
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class NightTimelineDataTest {
    private val zone = ZoneId.of("Europe/Belgrade")
    private fun time(s: String) = Instant.parse(s).toEpochMilli()

    @Test fun partialNightUsesActualHoursAcrossMidnight() {
        assertEquals(listOf("23", "00", "01"), NightTimelineData.hours(
            time("2026-11-28T22:45:00Z"), time("2026-11-29T00:15:00Z"), zone))
        assertEquals("00", NightTimelineData.hourOf(time("2026-11-28T23:01:00Z"), zone))
    }
    @Test fun endingAtHourDoesNotAddNextBucket() {
        val start = time("2026-11-28T22:45:00Z")
        val end = time("2026-11-28T23:00:00Z")
        assertEquals(listOf("23"), NightTimelineData.hours(start, end, zone))
        assertTrue(NightTimelineData.inSession(start,start,end))
        assertFalse(NightTimelineData.inSession(end,start,end))
    }
    @Test fun dailyTrendsDistinguishZeroFromMissingAndWeightSessions() {
        val today = LocalDate.of(2026,11,29)
        val at = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val rows = listOf(
            HistoryTrends.Night(at,"HIGH",0,1.0,1.0),
            HistoryTrends.Night(at+1,"HIGH",12,3.0,0.9),
            HistoryTrends.Night(at+2,"LOW",900,1.0,1.0),
            HistoryTrends.Night(at+3,"HIGH",900,1.0,0.1))
        val days = HistoryTrends.daily(rows,today,7,zone,"HIGH")
        assertEquals(7,days.size)
        assertNull(days.first().trend.eventsPerHour)
        assertEquals(3.0,days.last().trend.eventsPerHour!!,0.0001)
        val zero = HistoryTrends.daily(rows.take(1),today,1,zone,"HIGH")
        assertEquals(0.0,zero.single().trend.eventsPerHour!!,0.0001)
    }
}

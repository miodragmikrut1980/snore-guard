package rs.snoreguard.mvp

import org.junit.Assert.*
import org.junit.Test

class SleepInsightsTest {
    private fun night() = SleepTimeline.Night(1000,11000,"test",listOf(
        SleepTimeline.Stage(1000,5000,SleepTimeline.Kind.LIGHT),
        SleepTimeline.Stage(6000,11000,SleepTimeline.Kind.REM)))
    @Test fun overlapClipsDurationsAndPreservesGaps() {
        val r = SleepInsights.calculate(3000,9000,night(),
            SleepInsights.Markers(listOf(2000L,3000L,5000L,7000L,8500L),5),
            SleepInsights.Markers(null,null),null)
        assertEquals(6000L,r.overlapMs)
        assertEquals(5000L,r.knownPhaseMs)
        assertEquals(2,r.outsideEvents)
        assertEquals(1,r.phases.first { it.kind==SleepTimeline.Kind.UNKNOWN }.snoreMarkers)
        assertNull(r.phases.first { it.kind==SleepTimeline.Kind.REM }.notificationMarkers)
        assertTrue(r.eventsComplete)
    }
    @Test fun stageResponseAndIncompleteMarkers() {
        val response = AlertResponseTracker.Snapshot(started=3,quiet=1,continued=1,inconclusive=1,
            series=listOf(AlertResponseTracker.Series(2000,AlertResponseTracker.Outcome.QUIET),
                AlertResponseTracker.Series(7000,AlertResponseTracker.Outcome.CONTINUED)))
        val r = SleepInsights.calculate(1000,11000,night(),
            SleepInsights.Markers(listOf(2000L),3),SleepInsights.Markers(emptyList(),0),response)
        assertFalse(r.eventsComplete)
        assertFalse(r.seriesComplete)
        assertTrue(r.notificationsComplete)
        assertEquals(100.0,r.phases.first { it.kind==SleepTimeline.Kind.LIGHT }.settledPercent!!,0.01)
        assertEquals(0.0,r.phases.first { it.kind==SleepTimeline.Kind.REM }.settledPercent!!,0.01)
    }
    @Test fun overlappingStagesCannotBeAssigned() {
        val n=SleepTimeline.Night(1000,9000,"test",listOf(
            SleepTimeline.Stage(1000,6000,SleepTimeline.Kind.REM),
            SleepTimeline.Stage(3000,9000,SleepTimeline.Kind.DEEP)))
        val r=SleepInsights.calculate(1000,9000,n,SleepInsights.Markers(listOf(4000L),1),
            SleepInsights.Markers(emptyList(),0),null)
        assertTrue(r.stageConflict)
        assertEquals(0L,r.knownPhaseMs)
        assertEquals(SleepTimeline.Kind.UNKNOWN,r.phases.single().kind)
    }
    @Test fun trackerPreservesTimestampAndOutcome() {
        var now=0L
        val tracker=AlertResponseTracker { now }
        tracker.frame(true,true)
        tracker.firstPosted(100000L)
        while(now<60000L) { now+=250; tracker.frame(false,true) }
        val series=tracker.snapshot().series!!.single()
        assertEquals(100000L,series.postedAt)
        assertEquals(AlertResponseTracker.Outcome.QUIET,series.outcome)
        assertEquals(250L,series.quietAfterMs)
    }
}

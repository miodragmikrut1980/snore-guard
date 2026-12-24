package rs.snoreguard.mvp

import org.junit.Assert.*
import org.junit.Test

class AlarmPlanTest {
    @Test fun defaultsMatchOldStrongMode() {
        val plan = AlarmPlan(3)
        assertEquals(16_000L,plan.intervalMillis)
        assertEquals(60_000L,plan.cooldownMillis)
        assertFalse(plan.progressive)
        assertEquals(3,ProgressiveAlarm(plan).nextSeries(0))
    }
    @Test fun escalationIsBoundedAndResetsAfterQuiet() {
        val policy = ProgressiveAlarm(AlarmPlan(3,8,60,true))
        policy.observe(true,0)
        assertEquals(1,policy.nextSeries(0))
        for (t in 1..60) policy.observe(true,t*1000L)
        assertEquals(2,policy.nextSeries(60_000))
        for (t in 61..120) policy.observe(true,t*1000L)
        assertEquals(3,policy.nextSeries(120_000))
        for (t in 121..180) policy.observe(true,t*1000L)
        assertEquals(3,policy.nextSeries(180_000))
        policy.observe(false,210_000)
        policy.observe(true,240_000)
        assertEquals(1,policy.nextSeries(240_000))
    }
    @Test fun progressiveRespectsSingleStepLimit() {
        val policy = ProgressiveAlarm(AlarmPlan(1,16,60,true))
        assertEquals(1,policy.nextSeries(0))
        assertEquals(1,policy.nextSeries(60_000))
    }
    @Test(expected=IllegalArgumentException::class) fun rejectsExcessiveSteps() { AlarmPlan(7) }
    @Test fun allowsAlarmLikeSeriesOfSix() {
        val plan = AlarmPlan(6,8,60)
        assertEquals(6,plan.steps)
        assertEquals(6,ProgressiveAlarm(plan).nextSeries(0))
    }
    @Test fun sliderAllowsEverySecondFromFiveToTwenty() {
        for (s in 5..20) assertEquals(s * 1_000L, AlarmPlan(6, s, 180).intervalMillis)
    }
    @Test(expected=IllegalArgumentException::class) fun rejectsSpacingAboveTwenty() { AlarmPlan(2,21,60) }
    @Test fun allowsTenSecondSpacing() {
        assertEquals(10_000L,AlarmPlan(6,10,90).intervalMillis)
        assertEquals(90,AlarmPlan.fitted(6,10,60,false).cooldownSeconds)
    }
    @Test fun allowsFiveSecondSpacing() { assertEquals(5_000L,AlarmPlan(6,5,60).intervalMillis) }
    @Test fun fittedRaisesCooldownWhenSeriesIsLong() {
        assertEquals(120,AlarmPlan.fitted(6,20,60,false).cooldownSeconds)
        assertEquals(60,AlarmPlan.fitted(6,8,60,false).cooldownSeconds)
        assertEquals(90,AlarmPlan.fitted(3,8,90,true).cooldownSeconds)
        assertTrue(AlarmPlan.fitted(3,8,90,true).progressive)
    }
    @Test fun progressiveClimbsToSix() {
        val policy = ProgressiveAlarm(AlarmPlan(6,8,60,true))
        var last = 0
        for (i in 0..7) {
            for (t in 0 until 60) policy.observe(true,i*60_000L + t*1_000L)
            last = policy.nextSeries(i*60_000L + 59_000L)
        }
        assertEquals(6,last)
    }
    @Test(expected=IllegalArgumentException::class) fun rejectsShortCooldown() { AlarmPlan(3,8,10) }
    @Test(expected=IllegalArgumentException::class) fun rejectsUnsupportedSpacing() { AlarmPlan(3,1,60) }
}

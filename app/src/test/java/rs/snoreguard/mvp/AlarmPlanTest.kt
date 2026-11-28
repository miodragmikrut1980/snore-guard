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
    @Test(expected=IllegalArgumentException::class) fun rejectsExcessiveSteps() { AlarmPlan(4) }
    @Test(expected=IllegalArgumentException::class) fun rejectsShortCooldown() { AlarmPlan(3,8,10) }
    @Test(expected=IllegalArgumentException::class) fun rejectsUnsupportedSpacing() { AlarmPlan(3,1,60) }
}

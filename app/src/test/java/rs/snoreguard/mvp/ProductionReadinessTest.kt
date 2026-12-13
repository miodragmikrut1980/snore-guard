package rs.snoreguard.mvp

import org.junit.Assert.*
import org.junit.Test

class ProductionReadinessTest {
    @Test fun blockedAndCautionAreIndependent() {
        assertTrue(ProductionReadiness.Check(false,true,true,true,false,false,true).blocked)
        val warning=ProductionReadiness.Check(true,true,true,false,false,false,false)
        assertFalse(warning.blocked)
        assertTrue(warning.caution)
        assertFalse(ProductionReadiness.Check(true,true,true,true,false,false,true).caution)
    }
    @Test fun watchConfirmationExpiresOrBecomesInvalidWhenPlanChanges() {
        val f=ProductionReadiness.alarmFingerprint(AlarmPlan(3),false)
        val different=ProductionReadiness.alarmFingerprint(AlarmPlan(2),false)
        assertTrue(ProductionReadiness.confirmationValid(2000,1000,f,f))
        assertFalse(ProductionReadiness.confirmationValid(2000,1000,f,different))
        assertFalse(ProductionReadiness.confirmationValid(999,1000,f,f))
        assertFalse(ProductionReadiness.confirmationValid(1001+ProductionReadiness.VALID_MS,1000,f,f))
    }
    @Test fun watchdogReportsCurrentStallUntilProgress() {
        var time=0L
        val w=NightWatchdog { time }
        time=46000
        assertNotNull(w.check())
        assertNull(w.check())
        assertNotNull(w.currentStall())
        w.progress(NightWatchdog.Phase.AI)
        assertNull(w.currentStall())
    }

    @Test fun cautionReasonsNameEachProblem() {
        val all = ProductionReadiness.Check(true,true,true,false,true,true,false)
        org.junit.Assert.assertEquals(listOf("Ne uznemiravaj je uključen","štednja baterije je uključena",
            "baterija ograničava SnoreGuard","test vibracije sata nije potvrđen"), ProductionReadiness.cautionReasons(all))
        org.junit.Assert.assertEquals(emptyList<String>(), ProductionReadiness.cautionReasons(ProductionReadiness.Check(true,true,true,true,false,false,true)))
    }
}

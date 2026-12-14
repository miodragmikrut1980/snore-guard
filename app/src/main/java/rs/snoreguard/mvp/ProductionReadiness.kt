package rs.snoreguard.mvp

/** User confirmation of a manual test is not a watch-delivery receipt. */
object ProductionReadiness {
    const val VALID_MS = 7L*24*60*60*1000
    data class Check(val microphone: Boolean,val notifications: Boolean,
        val channel: Boolean,val batteryExempt: Boolean,val powerSave: Boolean,
        val dnd: Boolean,val watchConfirmed: Boolean) {
        val blocked: Boolean get() = !microphone || !notifications || !channel
        val caution: Boolean get() = !batteryExempt || powerSave || dnd || !watchConfirmed
    }
    /** Names exactly what keeps the night from being fully ready, so the warning is actionable. */
    fun cautionReasons(check: Check): List<String> = buildList {
        if (check.dnd) add("Ne uznemiravaj je uključen")
        if (check.powerSave) add("štednja baterije je uključena")
        if (!check.batteryExempt) add("baterija ograničava SnoreGuard")
        if (!check.watchConfirmed) add("test vibracije sata nije potvrđen")
    }

    fun alarmFingerprint(plan: AlarmPlan, phoneVibration: Boolean): String =
        "${plan.steps}:${plan.intervalSeconds}:${plan.cooldownSeconds}:${plan.progressive}:$phoneVibration"
    fun confirmationValid(now: Long, at: Long, stored: String?, current: String): Boolean =
        at > 0 && now >= at && now-at <= VALID_MS && stored == current
}

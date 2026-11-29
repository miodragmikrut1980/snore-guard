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
    fun alarmFingerprint(plan: AlarmPlan, phoneVibration: Boolean): String =
        "${plan.steps}:${plan.intervalSeconds}:${plan.cooldownSeconds}:${plan.progressive}:$phoneVibration"
    fun confirmationValid(now: Long, at: Long, stored: String?, current: String): Boolean =
        at > 0 && now >= at && now-at <= VALID_MS && stored == current
}

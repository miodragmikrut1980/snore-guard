package rs.snoreguard.mvp

/** The original three-step/16 s/60 s setup remains the default.
 * These controls change notification count/timing, not watch motor intensity. */
data class AlarmPlan(val steps: Int, val intervalSeconds: Int = 16,
                     val cooldownSeconds: Int = 60, val progressive: Boolean = false) {
    init {
        require(steps in 1..MAX_STEPS)
        require(intervalSeconds in INTERVALS)
        require(cooldownSeconds in COOLDOWNS)
        require(cooldownSeconds >= (steps-1)*intervalSeconds + 20)
    }
    val intervalMillis: Long get() = intervalSeconds * 1000L
    val cooldownMillis: Long get() = cooldownSeconds * 1000L
    fun description(): String = "$steps obav. · $intervalSeconds s razmak · $cooldownSeconds s između početaka" +
        if (progressive && steps > 1) " · postepeno" else ""

    companion object {
        const val MAX_STEPS = 6
        val INTERVAL_RANGE = 5..20
        val INTERVALS = INTERVAL_RANGE.toList()
        val COOLDOWNS = listOf(60, 90, 120, 180)

        /** Keeps the chosen count and spacing; raises the pause between series just enough for the series to fit. */
        fun fitted(steps: Int, intervalSeconds: Int, cooldownSeconds: Int, progressive: Boolean): AlarmPlan {
            val needed = (steps - 1) * intervalSeconds + 20
            val cooldown = COOLDOWNS.filter { it >= cooldownSeconds && it >= needed }.minOrNull() ?: COOLDOWNS.last()
            return AlarmPlan(steps, intervalSeconds, cooldown, progressive)
        }
    }
}

/** Single worker-thread policy: start gently, escalate only across new series
 * with persistent detected sound; reset after at least 30 s without detection.
 * Never exceeds the explicitly selected maximum. No extra series are created. */
class ProgressiveAlarm(private val plan: AlarmPlan) {
    private var lastPositive: Long? = null
    private var lastSeries: Long? = null
    private var level = 0

    fun observe(positive: Boolean, elapsed: Long) {
        val previous = lastPositive
        if (previous != null && elapsed - previous >= RESET_QUIET_MS) {
            level = 0
            lastSeries = null
        }
        if (positive) lastPositive = elapsed
    }

    fun nextSeries(elapsed: Long): Int {
        if (!plan.progressive) return plan.steps
        val previous = lastSeries
        level = if (previous == null || elapsed - previous > plan.cooldownMillis + 60_000L) 1
            else (level + 1).coerceAtMost(plan.steps)
        lastSeries = elapsed
        return level
    }

    companion object { const val RESET_QUIET_MS = 30_000L }
}

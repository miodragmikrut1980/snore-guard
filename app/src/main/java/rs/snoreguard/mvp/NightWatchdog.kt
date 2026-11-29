package rs.snoreguard.mvp

/** Independent observer of worker progress, using a monotonic clock.
 * A stall is counted once until progress resumes. No automatic microphone restart. */
class NightWatchdog(private val clock: () -> Long) {
    enum class Phase(val timeout: Long) { STARTUP(45_000L), MICROPHONE(15_000L), AI(15_000L), STORAGE(15_000L) }
    data class Incident(val phase: Phase, val elapsedMs: Long)
    private var phase = Phase.STARTUP
    private var lastProgress = clock()
    private var reported = false
    @Synchronized fun progress(next: Phase) {
        phase = next
        lastProgress = clock()
        reported = false
    }
    @Synchronized fun currentStall(): Incident? {
        val age = clock() - lastProgress
        return if (age >= phase.timeout) Incident(phase,age) else null
    }
    @Synchronized fun check(): Incident? {
        val age = clock() - lastProgress
        if (age < phase.timeout || reported) return null
        reported = true
        return Incident(phase, age)
    }
}

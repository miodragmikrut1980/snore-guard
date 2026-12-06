package rs.snoreguard.mvp

import java.util.ArrayDeque

/**
 * Detects repeated short snore events, rather than requiring several consecutive
 * full-second classifications. Overlapping 975 ms YAMNet windows arrive every
 * 250 ms. Multiple positive windows from one inhalation count as ONE event.
 *
 * Two separate events in 15 seconds can trigger a series, and so can one uninterrupted
 * snoring run of [CONTINUOUS_RUN_MS] (steady snoring never leaves a re-arm gap), at most once
 * per run so steady noise misread as snoring cannot repeat the alarm. Heuristic only:
 * not medically validated and not an apnea detector.
 */
class SnoreEngine(private val cooldownMillis: Long = 60_000L) {
    private val recentSnoreStarts = ArrayDeque<Long>()
    private var lastPositiveAt: Long? = null
    private var lastAlertElapsed: Long? = null
    private var runStartedAt: Long? = null
    private var runAlerted = false

    var analysedFrames: Int = 0
        private set
    var snoreFrames: Int = 0
        private set
    var episodes: Int = 0
        private set
    /** Distinct snore events inside the detector's alarm cooldown, not notification delivery. */
    var cooldownEpisodes: Int = 0
        private set
    var alerts: Int = 0
        private set

    /**
     * elapsedMillis is based on consumed AUDIO SAMPLES (not TFLite compute time),
     * so a slow inference cannot manufacture gaps between two overlapping windows.
     * The caller passes a monotonic offset or elapsed-realtime-derived sample time.
     */
    fun process(isSnore: Boolean, mayAlert: Boolean, elapsedMillis: Long): Boolean {
        analysedFrames++
        while (recentSnoreStarts.isNotEmpty() &&
            elapsedMillis - recentSnoreStarts.peekFirst() > PAIR_WINDOW_MS) {
            recentSnoreStarts.removeFirst()
        }

        if (!isSnore) return false

        snoreFrames++
        val previous = lastPositiveAt
        val distinctEvent = previous == null || elapsedMillis - previous >= REARM_GAP_MS
        lastPositiveAt = elapsedMillis
        if (distinctEvent) {
            runStartedAt = elapsedMillis
            runAlerted = false
            episodes++
            if (lastAlertElapsed?.let { elapsedMillis - it in 0 until cooldownMillis } == true) {
                cooldownEpisodes++
            }
            recentSnoreStarts.addLast(elapsedMillis)
        }

        val last = lastAlertElapsed
        val cooledDown = last == null || elapsedMillis - last >= cooldownMillis
        // One alert per unbroken run: a fan or TV misread as snoring must not vibrate all night.
        val sustained = !runAlerted && runStartedAt?.let { elapsedMillis - it >= CONTINUOUS_RUN_MS } == true
        if (mayAlert && (recentSnoreStarts.size >= 2 || sustained) && cooledDown) {
            if (sustained) runAlerted = true
            lastAlertElapsed = elapsedMillis
            alerts++
            return true
        }
        return false
    }

    companion object {
        /** 4 intervening nonpositive 250 ms hops between separate positive runs. */
        const val REARM_GAP_MS = 1_250L
        const val PAIR_WINDOW_MS = 15_000L
        /** One positive run this long (no 1.25 s quiet gap) alerts on its own. */
        const val CONTINUOUS_RUN_MS = 8_000L
    }
}

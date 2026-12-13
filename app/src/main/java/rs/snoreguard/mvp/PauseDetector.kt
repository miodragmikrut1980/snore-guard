package rs.snoreguard.mvp

/**
 * Wellness heuristic, not a diagnosis: finds quiet stretches of at least [MIN_PAUSE_MS]
 * that start right after detected snoring and end with snoring, a gasp/snort or a loud
 * sound. Fed once per analysis hop with audio time, so slow inference cannot stretch a pause.
 *
 * A "quiet" frame has no snoring, low YAMNet breathing/gasp/snort scores and a level close
 * to the room's own noise floor (tracked adaptively). Pure digital silence is treated as a
 * broken input (for example the microphone taken by a call), never as a pause.
 */
class PauseDetector {
    enum class Ending(val code: Int) { SNORE(1), GASP(2), LOUD(3) }
    data class Pause(val startElapsed: Long, val durationMs: Long, val ending: Ending)

    private var floorRms = 0.0
    private var lastSnoreAt = Long.MIN_VALUE
    private var quietStart: Long? = null
    private var lastQuietAt = Long.MIN_VALUE
    private var pendingEnd: Long? = null
    private var pendingStart = 0L
    var pauses = 0
        private set

    /**
     * Returns a finished pause when this frame confirms its ending, otherwise null.
     * [breathing], [gasp] and [snort] are YAMNet class scores (36, 39, 41).
     */
    fun process(elapsed: Long, snore: Boolean, rms: Double, breathing: Float, gasp: Float, snort: Float): Pause? {
        if (rms < DIGITAL_SILENCE_RMS) { reset(); return null }
        updateFloor(rms)
        val loud = floorRms > 0.0 && rms >= floorRms * LOUD_FACTOR
        val resumption = snore || gasp >= SOUND_SCORE || snort >= SOUND_SCORE || loud

        // A pause that just ended is confirmed if a resumption sound follows within the window.
        pendingEnd?.let { end ->
            if (resumption) {
                pendingEnd = null
                val ending = when {
                    snore -> Ending.SNORE
                    gasp >= SOUND_SCORE || snort >= SOUND_SCORE -> Ending.GASP
                    else -> Ending.LOUD
                }
                if (snore) lastSnoreAt = elapsed
                pauses++
                return Pause(pendingStart, end - pendingStart, ending)
            }
            if (elapsed - end > RESUME_WINDOW_MS) pendingEnd = null
        }

        val quiet = !snore && breathing < SOUND_SCORE && gasp < SOUND_SCORE && snort < SOUND_SCORE &&
            floorRms > 0.0 && rms <= floorRms * QUIET_FACTOR
        val start = quietStart
        if (!quiet && start != null) {
            quietStart = null
            val duration = lastQuietAt - start
            if (duration >= MIN_PAUSE_MS) {
                if (resumption) {
                    pauses++
                    if (snore) lastSnoreAt = elapsed
                    val ending = when {
                        snore -> Ending.SNORE
                        gasp >= SOUND_SCORE || snort >= SOUND_SCORE -> Ending.GASP
                        else -> Ending.LOUD
                    }
                    return Pause(start, duration, ending)
                }
                pendingStart = start
                pendingEnd = lastQuietAt
            }
        }
        if (snore) {
            lastSnoreAt = elapsed
            return null
        }
        if (quiet) {
            if (start == null && elapsed - lastSnoreAt <= AFTER_SNORE_MS) quietStart = elapsed
            lastQuietAt = elapsed
            if (start != null && elapsed - start > MAX_PAUSE_MS) quietStart = null // snoring just stopped
        }
        return null
    }

    private fun updateFloor(rms: Double) {
        // Falls quickly toward quieter levels, rises slowly, so snoring never becomes the floor.
        floorRms = when {
            floorRms <= 0.0 -> rms
            rms < floorRms -> floorRms + (rms - floorRms) * 0.2
            else -> floorRms + (rms - floorRms) * 0.002
        }
    }

    private fun reset() {
        quietStart = null
        pendingEnd = null
    }

    companion object {
        const val MIN_PAUSE_MS = 10_000L
        const val MAX_PAUSE_MS = 120_000L
        const val AFTER_SNORE_MS = 3_000L
        const val RESUME_WINDOW_MS = 3_000L
        const val SOUND_SCORE = 0.10f
        const val QUIET_FACTOR = 2.0
        const val LOUD_FACTOR = 6.0
        const val DIGITAL_SILENCE_RMS = 1e-5
        const val BREATHING_INDEX = 36
        const val GASP_INDEX = 39
        const val SNORT_INDEX = 41
    }
}

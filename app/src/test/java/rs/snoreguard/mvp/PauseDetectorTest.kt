package rs.snoreguard.mvp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PauseDetectorTest {
    private val quietRms = 0.003
    private val snoreRms = 0.05

    private fun run(d: PauseDetector, from: Long, to: Long, snore: Boolean = false, rms: Double = quietRms,
                    breathing: Float = 0f, gasp: Float = 0f): List<PauseDetector.Pause> {
        val out = mutableListOf<PauseDetector.Pause>()
        var t = from
        while (t <= to) { d.process(t, snore, rms, breathing, gasp, 0f)?.let { out += it }; t += 250 }
        return out
    }

    @Test fun pauseAfterSnoringEndedBySnoringIsCounted() {
        val d = PauseDetector()
        assertTrue(run(d, 0, 2_000, snore = true, rms = snoreRms).isEmpty())
        assertTrue(run(d, 2_250, 14_000).isEmpty())
        val found = run(d, 14_250, 15_000, snore = true, rms = snoreRms)
        assertEquals(1, found.size)
        assertEquals(2_250L, found.single().startElapsed)
        assertEquals(11_750L, found.single().durationMs)
        assertEquals(PauseDetector.Ending.SNORE, found.single().ending)
        assertEquals(1, d.pauses)
    }

    @Test fun pauseEndedByGaspIsCounted() {
        val d = PauseDetector()
        run(d, 0, 2_000, snore = true, rms = snoreRms)
        run(d, 2_250, 14_000)
        val found = run(d, 14_250, 14_250, rms = 0.02, gasp = 0.3f)
        assertEquals(PauseDetector.Ending.GASP, found.single().ending)
    }

    @Test fun shortQuietIsNotAPause() {
        val d = PauseDetector()
        run(d, 0, 2_000, snore = true, rms = snoreRms)
        run(d, 2_250, 9_000)
        assertTrue(run(d, 9_250, 10_000, snore = true, rms = snoreRms).isEmpty())
    }

    @Test fun quietWithoutSnoringBeforeIsIgnored() {
        val d = PauseDetector()
        run(d, 0, 2_000, snore = true, rms = snoreRms)
        run(d, 2_250, 60_000, rms = quietRms)
        run(d, 60_250, 61_000, rms = 0.006, breathing = 0.4f) // ordinary breathing, no snoring
        run(d, 61_250, 75_000)
        assertTrue(run(d, 75_250, 76_000, snore = true, rms = snoreRms).isEmpty())
    }

    @Test fun calmBreathingAfterQuietIsNotCounted() {
        val d = PauseDetector()
        run(d, 0, 2_000, snore = true, rms = snoreRms)
        run(d, 2_250, 14_000)
        assertTrue(run(d, 14_250, 20_000, rms = 0.004, breathing = 0.4f).isEmpty())
        assertEquals(0, d.pauses)
    }

    @Test fun digitalSilenceIsNeverAPause() {
        val d = PauseDetector()
        run(d, 0, 2_000, snore = true, rms = snoreRms)
        run(d, 2_250, 14_000, rms = 0.0)
        assertTrue(run(d, 14_250, 15_000, snore = true, rms = snoreRms).isEmpty())
    }

    @Test fun veryLongQuietMeansSnoringStoppedNotAPause() {
        val d = PauseDetector()
        run(d, 0, 2_000, snore = true, rms = snoreRms)
        run(d, 2_250, 130_000)
        assertNull(d.process(130_250, true, snoreRms, 0f, 0f, 0f))
    }
}

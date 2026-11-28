package rs.snoreguard.mvp

import org.junit.Assert.*
import org.junit.Test

class NightWatchdogTest {
    @Test fun startupAndWorkerStallsCountOnceUntilProgress() {
        var time = 0L
        val watchdog = NightWatchdog { time }
        time = 44_999
        assertNull(watchdog.check())
        time = 45_000
        assertEquals(NightWatchdog.Phase.STARTUP, watchdog.check()!!.phase)
        time = 55_000
        assertNull(watchdog.check())
        watchdog.progress(NightWatchdog.Phase.MICROPHONE)
        time += 14_999
        assertNull(watchdog.check())
        time++
        assertEquals(NightWatchdog.Phase.MICROPHONE, watchdog.check()!!.phase)
        watchdog.progress(NightWatchdog.Phase.AI)
        time += 20_000
        assertEquals(NightWatchdog.Incident(NightWatchdog.Phase.AI,20_000),watchdog.check())
        assertNull(watchdog.check())
    }

    @Test fun normalProgressDoesNotProduceIncidents() {
        var time = 0L
        val watchdog = NightWatchdog { time }
        repeat(100) {
            watchdog.progress(NightWatchdog.Phase.MICROPHONE)
            time += 250
            assertNull(watchdog.check())
            watchdog.progress(NightWatchdog.Phase.AI)
            time += 100
            assertNull(watchdog.check())
        }
    }
}

package rs.snoreguard.mvp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchProfileTest {
    @Test fun storedNamesRoundTripAndUnknownIsNull() {
        WatchProfile.values().forEach { assertEquals(it, WatchProfile.fromStored(it.name)) }
        assertNull(WatchProfile.fromStored(null))
        assertNull(WatchProfile.fromStored("PEBBLE"))
    }

    @Test fun onlyRealNightTestedWatchIsConfirmed() {
        assertEquals(listOf(WatchProfile.HUAWEI), WatchProfile.values().filter { it.confirmed })
        assertTrue(WatchProfile.SAMSUNG.statusNote.startsWith("treba proveriti"))
    }

    @Test fun everyNamedWatchPointsToItsCompanionAppAndHasGuidance() {
        WatchProfile.values().filter { it != WatchProfile.OTHER }.forEach { assertTrue(it.name, it.packages.isNotEmpty()) }
        WatchProfile.values().forEach { assertFalse(it.name, it.tip.isBlank()) }
        val all = WatchProfile.values().flatMap { it.packages }
        assertEquals(all.size, all.toSet().size)
    }
}

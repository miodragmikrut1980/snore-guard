package rs.snoreguard.mvp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NightFactorsTest {
    @Test fun toggleKeepsNoneExclusive() {
        assertEquals(setOf("none"), NightFactors.toggle(setOf("alcohol"), "none"))
        assertEquals(setOf("alcohol"), NightFactors.toggle(setOf("none"), "alcohol"))
        assertEquals(emptySet<String>(), NightFactors.toggle(setOf("none"), "none"))
        assertEquals(setOf("alcohol", "tired"), NightFactors.toggle(setOf("alcohol"), "tired"))
        assertEquals(setOf("tired"), NightFactors.toggle(setOf("alcohol", "tired"), "alcohol"))
    }

    @Test fun validationRejectsUnknownAndMixedNone() {
        assertTrue(NightFactors.isValid(listOf("alcohol", "congestion")))
        assertTrue(NightFactors.isValid(emptyList()))
        assertFalse(NightFactors.isValid(listOf("coffee")))
        assertFalse(NightFactors.isValid(listOf("none", "alcohol")))
    }

    @Test fun orderedIsCanonical() {
        assertEquals(listOf("alcohol", "tired"), NightFactors.ordered(setOf("tired", "alcohol")))
    }

    @Test fun comparisonNeedsThreeTaggedNightsOnEachSide() {
        fun n(score: Int, vararg tags: String) = NightFactors.Night(tags.toSet(), score)
        val nights = listOf(
            n(60, "alcohol"), n(70, "alcohol"), n(65, "alcohol"),
            n(30, "none"), n(40, "none"), n(35, "tired"),
            n(90), n(95), n(99)) // untagged nights never count as "without"
        val result = NightFactors.compare(nights)
        assertEquals(1, result.size)
        val alcohol = result.single()
        assertEquals(NightFactors.Factor.ALCOHOL, alcohol.factor)
        assertEquals(65, alcohol.withAverage)
        assertEquals(35, alcohol.withoutAverage)
        assertEquals(3, alcohol.withNights)
        assertEquals(3, alcohol.withoutNights)
        assertEquals(30, alcohol.difference)
    }
}

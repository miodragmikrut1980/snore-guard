package rs.snoreguard.mvp

import kotlin.math.roundToInt

/**
 * What the user says was different about a night, and how nights with and without
 * each factor compare. Only nights the user tagged (including "nothing special") are
 * compared, so an untagged night is never assumed to be a night without the factor.
 */
object NightFactors {
    const val FIELD = "factorsV1"
    const val NONE = "none"
    const val MIN_NIGHTS = 3

    enum class Factor(val key: String, val label: String) {
        ALCOHOL("alcohol", "Alkohol"),
        CONGESTION("congestion", "Zapušen nos"),
        LATE_MEAL("late_meal", "Kasna večera"),
        TIRED("tired", "Umor"),
        NASAL_SPRAY("nasal_spray", "Sprej za nos")
    }

    val allKeys: List<String> = Factor.values().map { it.key } + NONE

    fun isValid(keys: Collection<String>): Boolean =
        keys.size <= allKeys.size && keys.all { it in allKeys } && (NONE !in keys || keys.size == 1)

    /** Canonical order; NONE never mixes with real factors. */
    fun ordered(keys: Collection<String>): List<String> =
        if (NONE in keys) listOf(NONE) else Factor.values().map { it.key }.filter { it in keys }

    /** Toggle one chip: picking NONE clears the rest, picking a factor clears NONE. */
    fun toggle(current: Set<String>, key: String): Set<String> = when {
        key == NONE -> if (NONE in current) emptySet() else setOf(NONE)
        key in current -> current - key
        else -> (current - NONE) + key
    }

    data class Night(val factors: Set<String>, val score: Int)
    data class Comparison(val factor: Factor, val withAverage: Int, val withNights: Int,
                          val withoutAverage: Int, val withoutNights: Int) {
        val difference: Int get() = withAverage - withoutAverage
    }

    fun compare(nights: List<Night>): List<Comparison> {
        val tagged = nights.filter { it.factors.isNotEmpty() }
        return Factor.values().mapNotNull { factor ->
            val with = tagged.filter { factor.key in it.factors }
            val without = tagged.filter { factor.key !in it.factors }
            if (with.size < MIN_NIGHTS || without.size < MIN_NIGHTS) null
            else Comparison(factor, with.map { it.score }.average().roundToInt(), with.size,
                without.map { it.score }.average().roundToInt(), without.size)
        }.sortedByDescending { kotlin.math.abs(it.difference) }
    }
}

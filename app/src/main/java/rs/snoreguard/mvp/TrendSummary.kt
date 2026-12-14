package rs.snoreguard.mvp

import kotlin.math.roundToInt

/** Plain-language lines for the Trends screen: averages, change against a baseline, factor verdicts. */
object TrendSummary {
    private fun avg(values: List<Int>): Int? = if (values.isEmpty()) null else values.average().roundToInt()

    private fun lastNights(n: Int) = when {
        n == 1 -> "poslednje noći"
        n in 2..4 -> "poslednje $n noći"
        else -> "poslednjih $n noći"
    }

    fun headline(recent: List<Int>, previous: List<Int>): String {
        val now = avg(recent) ?: return "Još nema noći sa skorom"
        return "Prosek ${lastNights(recent.size)}: $now" + (avg(previous)?.let { " (prethodnih ${previous.size}: $it)" } ?: "")
    }

    fun monthLine(month: String, average: Int?, previousMonth: String, previousAverage: Int?): String? {
        val value = average ?: return null
        return month.replaceFirstChar { it.uppercase() } + ": prosek $value" + (previousAverage?.let { " · $previousMonth $it" } ?: "")
    }

    /** Outcome across nights: this week against the first three nights ever. */
    fun baselineChange(baseline: List<Int>, week: List<Int>): String? {
        if (baseline.size < 3 || week.isEmpty()) return null
        val base = baseline.take(3).average()
        if (base <= 5.0) return "Polazna tačka (prve 3 noći) je već bila skoro bez hrkanja."
        val change = ((week.average() - base) / base * 100).roundToInt()
        return when {
            change == 0 -> "Hrkanje ovih 7 dana: kao na polaznoj tački (prve 3 noći)."
            change < 0 -> "Hrkanje ovih 7 dana: −${-change}% u odnosu na tvoju polaznu tačku (prve 3 noći)."
            else -> "Hrkanje ovih 7 dana: +$change% u odnosu na tvoju polaznu tačku (prve 3 noći)."
        }
    }

    fun factorVerdict(difference: Int): String = when {
        difference >= 10 -> "verovatno više hrkanja"
        difference <= -10 -> "verovatno manje hrkanja"
        else -> "nema jasne razlike"
    }

    /** Factors that were tagged but do not have enough nights on both sides yet. */
    fun pendingFactors(nights: List<NightFactors.Night>): List<String> {
        val tagged = nights.filter { it.factors.isNotEmpty() }
        return NightFactors.Factor.values().mapNotNull { factor ->
            val with = tagged.count { factor.key in it.factors }
            val without = tagged.size - with
            when {
                with == 0 -> null
                with < NightFactors.MIN_NIGHTS -> "${factor.label}: još ${NightFactors.MIN_NIGHTS - with} noći sa ovim faktorom"
                without < NightFactors.MIN_NIGHTS -> "${factor.label}: još ${NightFactors.MIN_NIGHTS - without} noći bez ovog faktora"
                else -> null
            }
        }
    }
}

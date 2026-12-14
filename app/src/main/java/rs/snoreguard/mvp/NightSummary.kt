package rs.snoreguard.mvp

/** Plain-language description of one night, so the numbers explain themselves. */
object NightSummary {
    fun duration(seconds: Long): String {
        val s = seconds.coerceAtLeast(0)
        return when {
            s < 60 -> "$s s"
            s < 600 -> if (s % 60 == 0L) "${s / 60} min" else "${s / 60} min ${s % 60} s"
            s < 3600 -> "${s / 60} min"
            else -> if (s / 60 % 60 == 0L) "${s / 3600} h" else "${s / 3600} h ${s / 60 % 60} min"
        }
    }

    fun headline(score: Int?): String = when {
        score == null -> "Nema skora za ovu noć"
        score <= 5 -> "Skoro bez hrkanja — odlična noć"
        else -> when (NightCharts.band(score)) {
            NightCharts.Band.LOW -> "Malo hrkanja"
            NightCharts.Band.MEDIUM -> "Umereno hrkanje"
            NightCharts.Band.HIGH -> "Mnogo hrkanja"
        }
    }

    private fun times(n: Int) = if (n % 10 == 1 && n % 100 != 11) "put" else "puta"

    private fun vibrations(n: Int) = when {
        n % 10 == 1 && n % 100 != 11 -> "vibraciju"
        n % 10 in 2..4 && n % 100 !in 12..14 -> "vibracije"
        else -> "vibracija"
    }

    /** Why a night has no score: too short, or too little of it analysed. */
    fun missingScore(monitoredSeconds: Long, coverage: Double?): String = when {
        monitoredSeconds < 30 * 60 -> "Praćenje je trajalo kraće od 30 min — premalo za skor."
        coverage != null -> "Skor nije izračunat: analizirano je samo ${(coverage * 100).toInt()}% noći. " +
            "Mikrofon je možda bio zauzet ili je praćenje prekinuto."
        else -> "Skor nije dostupan za ovu noć."
    }

    // The app only hands notifications to Android; it cannot know whether the watch really vibrated.
    fun sentences(snoreSeconds: Long, monitoredSeconds: Long, alertSeries: Int, settled: Int, assessed: Int,
                  score: Int?, average: Int?, watchConfirmed: Boolean): List<String> = buildList {
        add("Hrkanje: oko ${duration(snoreSeconds)} tokom ${duration(monitoredSeconds)} praćenja.")
        add(when {
            alertSeries <= 0 -> "Nije bilo potrebe za vibracijom."
            assessed <= 0 -> "SnoreGuard je poslao $alertSeries ${vibrations(alertSeries)} na sat."
            else -> "SnoreGuard je poslao $alertSeries ${vibrations(alertSeries)} na sat. " +
                "Posle $settled od $assessed vibracija hrkanje je prestalo u roku od 30 s."
        })
        if (alertSeries > 0 && !watchConfirmed) add("Vibracija na satu još nije proverena probom — proba je u Pripremi.")
        if (score != null && average != null) add(when {
            score < average -> "Manje hrkanja nego tvoj prosek ($average)."
            score > average -> "Više hrkanja nego tvoj prosek ($average)."
            else -> "Oko tvog proseka ($average)."
        })
    }

    data class VibrationCard(val title: String, val dots: String, val detail: String)

    /** "Did the vibration help?" in one card; null when no vibration could be assessed. */
    fun vibrationCard(settled: Int, assessed: Int, quietSeconds: List<Int>): VibrationCard? {
        if (assessed <= 0) return null
        val shown = minOf(assessed, 10)
        val filled = if (assessed <= 10) settled.coerceIn(0, assessed)
            else kotlin.math.round(settled * 10.0 / assessed).toInt().coerceIn(0, 10)
        val dots = "●".repeat(filled) + "○".repeat(shown - filled) + if (assessed > 10) " +${assessed - 10}" else ""
        val typical = TrendCharts.median(quietSeconds)
        return VibrationCard("Vibracija je pomogla $settled od $assessed ${times(assessed)}", dots,
            typical?.let { "Hrkanje je obično prestalo za $it s." } ?: "")
    }

    /** Count and longest quiet gap after snoring; deliberately no per-hour rate. */
    fun quietGaps(count: Int, longestSeconds: Int?): String {
        if (count <= 0) return "Nije bilo tihih razmaka od 10 s i duže posle hrkanja."
        val noun = when {
            count % 10 == 1 && count % 100 != 11 -> "tihi razmak"
            count % 10 in 2..4 && count % 100 !in 12..14 -> "tiha razmaka"
            else -> "tihih razmaka"
        }
        return "$count $noun" + (longestSeconds?.let { " · najduži $it s" } ?: "")
    }

    /** Three short numbers under the score ring; the share makes the score checkable (3% × 4 = 12). */
    fun scoreStats(snoreSeconds: Long, positivePercent: Double?, alertSeries: Int, settled: Int, assessed: Int): List<Pair<String, String>> {
        val s = snoreSeconds.coerceAtLeast(0)
        val time = when {
            s < 60 -> "$s s"
            s < 3600 -> "${kotlin.math.round(s / 60.0).toLong()} min"
            else -> duration(s)
        }
        val share = positivePercent?.takeIf { it.isFinite() }?.let { " · ${kotlin.math.round(it).toInt()}%" } ?: ""
        return listOf(time to "hrkanja$share", "$alertSeries" to "vibracija",
            (if (assessed > 0) "$settled od $assessed" else "—") to "pomoglo")
    }

    /** Short band word for tables ("12 · malo"). */
    fun band(score: Int): String = when {
        score <= 5 -> "skoro bez"
        score <= 25 -> "malo"
        score <= 60 -> "umereno"
        else -> "mnogo"
    }

    /** One row of the doctor overview table: monitored, score, snoring, vibrations, helped, factors. */
    fun overviewCells(monitoredSeconds: Long, score: Int?, snoreSeconds: Long, positivePercent: Double?,
                      alertSeries: Int, settled: Int, assessed: Int, factors: List<String>): List<String> {
        val stats = scoreStats(snoreSeconds, null, alertSeries, settled, assessed)
        val share = positivePercent?.takeIf { it.isFinite() }?.let { " (${kotlin.math.round(it).toInt()}%)" } ?: ""
        return listOf(duration(monitoredSeconds), score?.let { "$it · ${band(it)}" } ?: "—", stats[0].first + share,
            stats[1].first, stats[2].first, factors.joinToString(", ").ifEmpty { "—" })
    }

    /** A night well above the user's own average gets context, not alarm. */
    fun trendNote(score: Int?, average: Int?, factors: List<String>): String? {
        if (score == null || average == null || score < average + 15) return null
        return "Ova noć je dosta iznad tvog proseka." +
            (if (factors.isEmpty()) "" else " Označeno: " + factors.joinToString(", ") { it.lowercase() } + ".") +
            " Prati trend, ne jednu noć."
    }
}

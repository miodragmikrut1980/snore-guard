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
        score <= 5 -> "Skoro bez hrkanja"
        else -> when (NightCharts.band(score)) {
            NightCharts.Band.LOW -> "Malo hrkanja"
            NightCharts.Band.MEDIUM -> "Umereno hrkanje"
            NightCharts.Band.HIGH -> "Mnogo hrkanja"
        }
    }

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
}

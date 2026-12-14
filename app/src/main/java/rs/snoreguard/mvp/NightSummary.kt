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
        score == null -> "Noć je prekratka za procenu"
        score <= 5 -> "Skoro bez hrkanja"
        else -> when (NightCharts.band(score)) {
            NightCharts.Band.LOW -> "Malo hrkanja"
            NightCharts.Band.MEDIUM -> "Umereno hrkanje"
            NightCharts.Band.HIGH -> "Mnogo hrkanja"
        }
    }

    private fun times(n: Int) = if (n % 10 == 1 && n % 100 != 11) "put" else "puta"

    fun sentences(snoreSeconds: Long, monitoredSeconds: Long, alertSeries: Int, settled: Int, assessed: Int,
                  score: Int?, average: Int?): List<String> = buildList {
        add("Hrkanje: oko ${duration(snoreSeconds)} tokom ${duration(monitoredSeconds)} praćenja.")
        add(when {
            alertSeries <= 0 -> "Sat nije morao da vibrira."
            assessed <= 0 -> "Sat je zavibrirao $alertSeries ${times(alertSeries)}."
            else -> "Sat je zavibrirao $alertSeries ${times(alertSeries)}. Posle $settled od $assessed vibracija hrkanje je prestalo."
        })
        if (score != null && average != null) add(when {
            score < average -> "Bolje nego tvoj prosek poslednjih noći."
            score > average -> "Više nego tvoj prosek poslednjih noći."
            else -> "Kao tvoj prosek poslednjih noći."
        })
    }
}

package rs.snoreguard.mvp

/** Pooled observed responses, never an average of individual percentages.
 * Interrupted/pending series do not count as failures or successes. */
object AlarmInsights {
    data class Session(val start: Long, val sensitivity: String, val mode: String,
        val smart: Boolean?, val response: AlertResponseTracker.Snapshot)
    data class Summary(val sessions: Int, val started: Long, val assessed: Long, val settled: Long,
        val quiet: Long, val returned: Long, val continued: Long, val inconclusive: Long,
        val pending: Long, val measuredReturns: Long, val quietMs: Long, val noReturn10m: Long,
        val interrupted: Long, val timingPending: Long) {
        val settledPercent: Double? get() = if (assessed == 0L) null else 100.0 * settled / assessed
        val quietPercent: Double? get() = if (assessed == 0L) null else 100.0 * quiet / assessed
        val meanQuietSeconds: Double? get() = if (measuredReturns == 0L) null else quietMs / 1000.0 / measuredReturns
    }

    fun select(rows: List<Session>, from: Long, through: Long, sensitivity: String): List<Session> =
        rows.filter { it.start in from..through && it.sensitivity == sensitivity }

    /** Descriptive comparison only; not a causal estimate of watch vibration. */
    fun recommendation(rows: List<Session>): String {
        val eligible = rows.groupBy { it.mode to it.smart }.filter { (key, sessions) ->
            val s = summarize(sessions)
            key.second != null && sessions.size >= 3 && s.assessed >= 20 &&
                s.started > 0 && s.assessed.toDouble() / s.started >= 0.8
        }.map { (key, sessions) -> key to summarize(sessions) }
            .sortedByDescending { it.second.settledPercent ?: 0.0 }
        if (eligible.size < 2) return "Još nema dovoljno uporedivih podataka: potrebna su najmanje dva režima, po 3 sesije i 20 procenjenih serija."
        val best = eligible[0]
        val next = eligible[1]
        val gap = (best.second.settledPercent ?: 0.0) - (next.second.settledPercent ?: 0.0)
        if (gap < 10.0) return "Nema jasne prednosti jednog režima. Zadrži postojeća podešavanja."
        val smart = if (best.first.second == true) "pametan nastavak uključen" else "pametan nastavak isključen"
        return "Najviša zabeležena stopa smirivanja: ${best.first.first}, $smart (${best.second.settled}/${best.second.assessed}). Razmotri ovaj režim za poređenje tokom narednih noći. Podešavanja nisu promenjena; rezultat ne dokazuje uzročni efekat."
    }

    fun summarize(rows: List<Session>): Summary {
        val s = rows.map { it.response }
        val t = s.mapNotNull { it.timing }
        return Summary(rows.size, s.sumOf { it.started.toLong() }, s.sumOf { it.assessed.toLong() },
            s.sumOf { it.settled.toLong() }, s.sumOf { it.quiet.toLong() },
            s.sumOf { it.returned.toLong() }, s.sumOf { it.continued.toLong() },
            s.sumOf { it.inconclusive.toLong() }, s.sumOf { it.pending.toLong() },
            t.sumOf { it.returns.toLong() }, t.sumOf { it.sumQuietMs },
            t.sumOf { it.noReturn10m.toLong() }, t.sumOf { it.interrupted.toLong() },
            t.sumOf { it.pending.toLong() })
    }
}

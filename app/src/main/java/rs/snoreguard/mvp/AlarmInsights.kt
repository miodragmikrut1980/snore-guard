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

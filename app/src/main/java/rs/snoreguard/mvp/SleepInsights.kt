package rs.snoreguard.mvp

/** Retrospective association only. Stage durations are clock overlap, not
 * measured microphone coverage in a stage; missing and truncated markers
 * are never interpreted as a zero count or a treatment effect. */
object SleepInsights {
    data class Markers(val timestamps: List<Long>?, val total: Int?) {
        val complete: Boolean get() = timestamps != null && total != null && total >= 0 && timestamps.size == total
    }
    data class Phase(val kind: SleepTimeline.Kind, val durationMs: Long,
        val snoreMarkers: Int?, val notificationMarkers: Int?, val assessed: Int,
        val settled: Int, val inconclusive: Int, val responseSeries: Int) {
        val settledPercent: Double? get() = if (assessed == 0) null else 100.0 * settled / assessed
    }
    data class Result(val overlapMs: Long, val phases: List<Phase>, val eventsComplete: Boolean,
        val notificationsComplete: Boolean, val seriesComplete: Boolean,
        val outsideEvents: Int?, val outsideNotifications: Int?, val outsideSeries: Int?,
        val stageConflict: Boolean, val knownPhaseMs: Long)
    fun calculate(start: Long, end: Long, night: SleepTimeline.Night,
                  events: Markers, notifications: Markers,
                  response: AlertResponseTracker.Snapshot?): Result {
        val from = maxOf(start,night.start)
        val to = minOf(end,night.end)
        val overlap = (to-from).coerceAtLeast(0L)
        val valid = night.stages.filter { it.start >= night.start && it.end <= night.end && it.end > it.start }
            .sortedBy { it.start }
        val conflict = valid.size != night.stages.size || valid.zipWithNext().any { it.first.end > it.second.start }
        val stages = if (conflict) emptyList() else valid
        val durations = stages.groupBy { it.kind }.mapValues { (_,v) ->
            v.sumOf { (minOf(it.end,to)-maxOf(it.start,from)).coerceAtLeast(0L) }
        }.toMutableMap()
        val gaps = (overlap - durations.values.sum()).coerceAtLeast(0L)
        durations[SleepTimeline.Kind.UNKNOWN] = (durations[SleepTimeline.Kind.UNKNOWN] ?: 0L) + gaps
        // One-second marker must fit within both the sleep/monitoring overlap and its stage.
        fun inside(at: Long): Boolean = overlap >= 1000L && at >= from && at <= to-1000L
        fun phase(at: Long) = SleepTimeline.kindAt(at,stages)
        val e = events.timestamps?.filter(::inside)
        val n = notifications.timestamps?.filter(::inside)
        val s = response?.series?.filter { inside(it.postedAt) }
        val phaseRows = SleepTimeline.Kind.values().mapNotNull { kind ->
            val duration = durations[kind] ?: 0L
            val ec = e?.count { phase(it) == kind }
            val nc = n?.count { phase(it) == kind }
            val series = s.orEmpty().filter { phase(it.postedAt) == kind }
            if (duration == 0L && (ec ?: 0) == 0 && (nc ?: 0) == 0 && series.isEmpty()) return@mapNotNull null
            val inconclusive = series.count { it.outcome == AlertResponseTracker.Outcome.INCONCLUSIVE }
            val settled = series.count { it.outcome == AlertResponseTracker.Outcome.QUIET || it.outcome == AlertResponseTracker.Outcome.RETURNED }
            Phase(kind,duration,ec,nc,series.size-inconclusive,settled,inconclusive,series.size)
        }
        return Result(overlap,phaseRows,events.complete,notifications.complete,
            response?.series != null && response.series.size == response.started && response.pending == 0,
            e?.let { events.timestamps!!.size-it.size },n?.let { notifications.timestamps!!.size-it.size },
            s?.let { response!!.series!!.size-it.size },conflict,
            overlap-(durations[SleepTimeline.Kind.UNKNOWN] ?: 0L))
    }
}

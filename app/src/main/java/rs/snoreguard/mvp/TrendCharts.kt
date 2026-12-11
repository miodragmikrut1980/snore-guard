package rs.snoreguard.mvp

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

/** Pure data for the multi-night charts; every value comes from stored nights. */
object TrendCharts {
    data class DayScore(val day: LocalDate, val score: Int)

    /** Monday-first grid of [weeks] weeks ending with the week of [today]; null = no tracked night. */
    fun calendar(nights: List<DayScore>, today: LocalDate, weeks: Int = 5): List<Pair<LocalDate, Int?>> {
        val lastMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val first = lastMonday.minusWeeks((weeks - 1).toLong())
        // Several sessions on one evening: the longest-scoring one is not knowable here, so average them.
        val byDay = nights.groupBy { it.day }.mapValues { (_, v) -> v.map { it.score }.average().roundToInt() }
        return (0 until weeks * 7).map { first.plusDays(it.toLong()) }.map { it to byDay[it] }
    }

    /** Average score per weekday, Monday first; null until a weekday has [minNights] nights. */
    fun weekdayAverages(nights: List<DayScore>, minNights: Int = 2): List<Int?> =
        DayOfWeek.values().map { dow ->
            val scores = nights.filter { it.day.dayOfWeek == dow }.map { it.score }
            if (scores.size < minNights) null else scores.average().roundToInt()
        }

    /** Trailing average over up to [window] values (shorter at the start). */
    fun rolling(scores: List<Int>, window: Int = 7): List<Double> =
        scores.indices.map { i -> scores.subList(maxOf(0, i - window + 1), i + 1).average() }

    val NIGHT_HOURS = listOf(22, 23, 0, 1, 2, 3, 4, 5, 6, 7)

    /** Detections per clock hour 22–07 mapped to 0–3 (none, 1–5, 6–15, 16+). */
    fun hourLevels(hourly: Map<Int, Int>): List<Int> = NIGHT_HOURS.map { h ->
        val n = hourly[h] ?: 0
        when {
            n <= 0 -> 0
            n <= 5 -> 1
            n <= 15 -> 2
            else -> 3
        }
    }

    data class Episode(val startSec: Int, val endSec: Int, val events: Int) {
        val durationSec: Int get() = endSec - startSec
    }

    /** Groups detections closer than [gapSec] into episodes; keeps runs of at least [minEvents]. */
    fun episodes(offsetsSec: List<Int>, gapSec: Int = 60, minEvents: Int = 2): List<Episode> {
        val sorted = offsetsSec.filter { it >= 0 }.sorted()
        if (sorted.isEmpty()) return emptyList()
        val out = mutableListOf<Episode>()
        var start = sorted.first(); var last = start; var count = 1
        for (s in sorted.drop(1)) {
            if (s - last <= gapSec) { last = s; count++ }
            else { if (count >= minEvents) out += Episode(start, last, count); start = s; last = s; count = 1 }
        }
        if (count >= minEvents) out += Episode(start, last, count)
        return out
    }

    /** How an episode ended: true = an alarm series settled it, false = alarm but it continued, null = no alarm. */
    fun endedByAlarm(episode: Episode, sessionStart: Long, series: List<AlertResponseTracker.Series>?): Boolean? {
        val from = sessionStart + episode.startSec * 1000L
        val to = sessionStart + episode.endSec * 1000L + 30_000L
        val inside = series.orEmpty().filter { it.postedAt in from..to && it.outcome != AlertResponseTracker.Outcome.INCONCLUSIVE }
        if (inside.isEmpty()) return null
        return inside.last().outcome != AlertResponseTracker.Outcome.CONTINUED
    }

    fun median(values: List<Int>): Int? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else ((sorted[mid - 1] + sorted[mid]) / 2.0).roundToInt()
    }

    data class WatchSummary(val episodes: Int, val series: Int, val settled: Int, val assessed: Int, val noReturn10m: Int) {
        val settledPercent: Int? get() = if (assessed == 0) null else (100.0 * settled / assessed).roundToInt()
    }

    fun watchSummary(episodeCounts: List<Int>, snapshots: List<AlertResponseTracker.Snapshot>): WatchSummary =
        WatchSummary(episodeCounts.sum(), snapshots.sumOf { it.started }, snapshots.sumOf { it.settled },
            snapshots.sumOf { it.assessed }, snapshots.sumOf { it.timing?.noReturn10m ?: 0 })
}

package rs.snoreguard.mvp

import kotlin.math.roundToInt

/**
 * Pure data for the morning report charts. Everything is derived from values the
 * app already stores (positive AI windows, event offsets, alert outcomes); nothing
 * here measures loudness or makes a medical claim.
 */
object NightCharts {
    /** Score scale: 25% positive AI windows (a quarter of the analysed night) = 100. */
    const val SCORE_FACTOR = 4.0
    const val BUCKET_MINUTES = 10

    enum class Band(val label: String) { LOW("Malo"), MEDIUM("Umereno"), HIGH("Mnogo") }

    /** Same quality gate as [NightAnalytics]: null when the night is too short or poorly covered. */
    fun score(positivePercent: Double, index: Int?): Int? {
        if (index == null || !positivePercent.isFinite() || positivePercent < 0.0) return null
        return (positivePercent * SCORE_FACTOR).roundToInt().coerceIn(0, 100)
    }

    fun band(score: Int): Band = when {
        score <= 25 -> Band.LOW
        score <= 60 -> Band.MEDIUM
        else -> Band.HIGH
    }

    /** Detected snore events per bucket. Offsets are seconds from session start. */
    fun buckets(offsetsSeconds: List<Int>, durationMs: Long, bucketMinutes: Int = BUCKET_MINUTES): List<Int> {
        if (durationMs <= 0L || bucketMinutes <= 0) return emptyList()
        val bucketMs = bucketMinutes * 60_000L
        val count = ((durationMs + bucketMs - 1) / bucketMs).toInt().coerceIn(1, 24 * 60 / bucketMinutes)
        val out = IntArray(count)
        offsetsSeconds.forEach { s ->
            if (s >= 0 && s * 1000L < durationMs) {
                val i = ((s * 1000L) / bucketMs).toInt()
                if (i in 0 until count) out[i]++
            }
        }
        return out.toList()
    }

    /** 0 = none, 1 = occasional (1–2), 2 = frequent (3–5), 3 = almost constant (6+ in ten minutes). */
    fun level(eventsInBucket: Int): Int = when {
        eventsInBucket <= 0 -> 0
        eventsInBucket <= 2 -> 1
        eventsInBucket <= 5 -> 2
        else -> 3
    }

    /** helped: true = snoring settled, false = continued, null = not assessed. */
    data class Marker(val fraction: Float, val helped: Boolean?)

    fun markers(series: List<AlertResponseTracker.Series>?, notificationOffsetsSeconds: List<Int>?,
                start: Long, end: Long): List<Marker> {
        if (end <= start) return emptyList()
        val span = (end - start).toFloat()
        if (series != null) {
            return series.filter { it.postedAt in start..end }.map {
                val helped = when (it.outcome) {
                    AlertResponseTracker.Outcome.QUIET, AlertResponseTracker.Outcome.RETURNED -> true
                    AlertResponseTracker.Outcome.CONTINUED -> false
                    AlertResponseTracker.Outcome.INCONCLUSIVE -> null
                }
                Marker(((it.postedAt - start) / span).coerceIn(0f, 1f), helped)
            }
        }
        return notificationOffsetsSeconds.orEmpty().filter { it >= 0 && it * 1000L <= end - start }
            .map { Marker((it * 1000L / span).coerceIn(0f, 1f), null) }
    }

    data class TrendPoint(val start: Long, val score: Int)

    fun average(points: List<TrendPoint>): Int? =
        if (points.isEmpty()) null else points.map { it.score }.average().roundToInt()
}

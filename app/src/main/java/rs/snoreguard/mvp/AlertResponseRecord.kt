package rs.snoreguard.mvp

import org.json.JSONObject
import org.json.JSONArray

/** Compact backward-compatible session field. Missing means not measured. */
object AlertResponseRecord {
    val columns = listOf("started", "quiet", "returned", "continued", "inconclusive",
        "pending", "smartSuppressed")
    val timingColumns = listOf("returns", "sumQuietMs", "sumAfterAlarmMs", "minQuietMs", "maxQuietMs",
        "noReturn10m", "interrupted", "pending")
    private fun encodeTiming(t: AlertResponseTracker.Timing): JSONObject = JSONObject()
        .put("returns", t.returns).put("sumQuietMs", t.sumQuietMs)
        .put("sumAfterAlarmMs", t.sumAfterAlarmMs).put("minQuietMs", t.minQuietMs)
        .put("maxQuietMs", t.maxQuietMs).put("noReturn10m", t.noReturn10m)
        .put("interrupted", t.interrupted).put("pending", t.pending)
    fun encode(s: AlertResponseTracker.Snapshot): JSONObject = JSONObject()
        .put("started", s.started).put("quiet", s.quiet).put("returned", s.returned)
        .put("continued", s.continued).put("inconclusive", s.inconclusive)
        .put("pending", s.pending).put("smartSuppressed", s.smartSuppressed)
        .apply {
            s.timing?.let { put("timing", encodeTiming(it)) }
            s.series?.let { rows ->
                val array = JSONArray()
                rows.forEach { row ->
                    array.put(JSONObject().put("at",row.postedAt).put("outcome",row.outcome.name)
                        .apply { row.quietAfterMs?.let { put("quietMs", it) } })
                }
                put("seriesV1",array)
            }
        }

    fun read(item: JSONObject?): AlertResponseTracker.Snapshot? {
        val obj = item?.optJSONObject("alertResponse") ?: return null
        val values = columns.map { key ->
            val number = obj.opt(key) as? Number ?: return null
            val value = number.toDouble()
            if (!value.isFinite() || value !in 0.0..100_000.0 || value % 1.0 != 0.0) return null
            value.toInt()
        }
        var s = AlertResponseTracker.Snapshot(values[0], values[1], values[2], values[3],
            values[4], values[5], values[6])
        if (s.pending !in 0..1 || s.started != s.assessed + s.inconclusive + s.pending ||
            s.smartSuppressed > 2L * s.started) return null
        if (obj.has("seriesV1")) {
            val array = obj.optJSONArray("seriesV1") ?: return null
            if (array.length() > AlertResponseTracker.SERIES_LIMIT || array.length() > s.started - s.pending) return null
            val rows = (0 until array.length()).map { i ->
                val row = array.optJSONObject(i) ?: return null
                val at = (row.opt("at") as? Number)?.toDouble() ?: return null
                if (!at.isFinite() || at !in 1.0..253402300799999.0 || at % 1.0 != 0.0) return null
                val outcome = AlertResponseTracker.Outcome.values().firstOrNull { it.name == row.optString("outcome") } ?: return null
                // Optional since rc.24; an implausible value is dropped, never trusted.
                val quietMs = (row.opt("quietMs") as? Number)?.toDouble()
                    ?.takeIf { it.isFinite() && it % 1.0 == 0.0 && it in 0.0..AlertResponseTracker.OBSERVE_MS.toDouble() }?.toLong()
                AlertResponseTracker.Series(at.toLong(), outcome,
                    quietMs.takeIf { outcome == AlertResponseTracker.Outcome.QUIET || outcome == AlertResponseTracker.Outcome.RETURNED })
            }
            if (rows.zipWithNext().any { it.first.postedAt > it.second.postedAt }) return null
            val totals = rows.groupingBy { it.outcome }.eachCount()
            if ((totals[AlertResponseTracker.Outcome.QUIET] ?: 0) > s.quiet ||
                (totals[AlertResponseTracker.Outcome.RETURNED] ?: 0) > s.returned ||
                (totals[AlertResponseTracker.Outcome.CONTINUED] ?: 0) > s.continued ||
                (totals[AlertResponseTracker.Outcome.INCONCLUSIVE] ?: 0) > s.inconclusive) return null
            s = s.copy(series = rows)
        }
        if (!obj.has("timing")) return s
        val raw = obj.optJSONObject("timing") ?: return null
        val v = timingColumns.map { key ->
            val n = (raw.opt(key) as? Number)?.toDouble() ?: return null
            if (!n.isFinite() || n !in 0.0..63_000_000_000.0 || n % 1 != 0.0) return null
            n.toLong()
        }
        if (listOf(v[0], v[5], v[6], v[7]).any { it > 100_000 } ||
            v[7] > 1 || v[0] + v[5] + v[6] + v[7] != s.settled.toLong() ||
            v[3] > v[4] || v[4] > 600_000 ||
            v[1] !in (v[3] * v[0])..(v[4] * v[0]) ||
            v[2] !in v[1]..(630_000L * v[0]) ||
            (v[0] == 0L && (v[3] != 0L || v[4] != 0L)) ||
            (v[0] > 0L && v[3] < 10_000L)) return null
        return s.copy(timing = AlertResponseTracker.Timing(v[0].toInt(), v[1], v[2],
            v[3], v[4], v[5].toInt(), v[6].toInt(), v[7].toInt()))
    }
    fun finishInterrupted(item: JSONObject) {
        val s = read(item) ?: return
        val timing = s.timing?.let { it.copy(interrupted = it.interrupted + it.pending, pending = 0) }
        if (s.pending > 0 || s.timing?.pending == 1) item.put("alertResponse", encode(s.copy(
            inconclusive = s.inconclusive + s.pending, pending = 0, timing = timing)))
    }
}

package rs.snoreguard.mvp

/** Weighted rate avoids comparing raw totals from different monitoring durations. */
object HistoryTrends {
    data class Night(val start: Long, val sensitivity: String, val events: Int,
        val analysedHours: Double, val coverage: Double)
    data class Trend(val sessions: Int, val events: Long, val hours: Double) {
        val eventsPerHour: Double? get() = if (hours > 0) events / hours else null
    }
    data class Day(val date: java.time.LocalDate, val trend: Trend)
    fun daily(nights: List<Night>, today: java.time.LocalDate, days: Int,
              zone: java.time.ZoneId, sensitivity: String): List<Day> {
        require(days in 1..30)
        return (days - 1 downTo 0).map { offset ->
            val date = today.minusDays(offset.toLong())
            val from = date.atStartOfDay(zone).toInstant().toEpochMilli()
            val through = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
            Day(date, summarize(nights, from, through, sensitivity))
        }
    }
    fun summarize(nights: List<Night>, from: Long, through: Long, sensitivity: String): Trend {
        val valid = nights.filter {
            it.start in from..through && it.sensitivity == sensitivity &&
            it.events >= 0 && it.analysedHours.isFinite() && it.analysedHours >= 0.5 &&
            it.coverage.isFinite() && it.coverage in 0.8..1.0
        }
        return Trend(valid.size, valid.sumOf { it.events.toLong() }, valid.sumOf { it.analysedHours })
    }
}

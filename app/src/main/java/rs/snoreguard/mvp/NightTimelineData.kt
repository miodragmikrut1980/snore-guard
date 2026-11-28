package rs.snoreguard.mvp

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Hour buckets match the persisted local hour histograms. Repeated DST hours
 * share one bucket, as in the source records. No coverage claim is made. */
object NightTimelineData {
    fun hours(start: Long, end: Long, zone: ZoneId): List<String> {
        if (start <= 0L || end <= start) return emptyList()
        val labels = linkedSetOf<String>()
        var cursor = Instant.ofEpochMilli(start).atZone(zone).truncatedTo(ChronoUnit.HOURS)
        repeat(26) {
            if (cursor.toInstant().toEpochMilli() >= end) return labels.toList()
            labels.add(String.format(Locale.ROOT, "%02d", cursor.hour))
            cursor = cursor.plusHours(1)
        }
        return labels.toList()
    }

    fun hourOf(timestamp: Long, zone: ZoneId): String =
        String.format(Locale.ROOT, "%02d", Instant.ofEpochMilli(timestamp).atZone(zone).hour)

    fun inSession(timestamp: Long, start: Long, end: Long): Boolean =
        start > 0L && end > start && timestamp >= start && timestamp < end
}

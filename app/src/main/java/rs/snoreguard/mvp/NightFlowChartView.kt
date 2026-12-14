package rs.snoreguard.mvp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * How often snoring was detected in each 10-minute slice of the night, with alarm
 * markers above: filled = snoring settled afterwards, ring = it continued.
 * Frequency of detections, not loudness.
 */
class NightFlowChartView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {
    private val d = resources.displayMetrics.density
    private val sp = resources.displayMetrics.scaledDensity
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var levels: List<Int> = emptyList()
    private var markers: List<NightCharts.Marker> = emptyList()
    private var start = 0L
    private var end = 0L
    private val legend = listOf(
        R.color.chart_band1 to "Ponekad", R.color.chart_band2 to "Često", R.color.chart_band3 to "Skoro stalno")

    /** Called with the start and end time of the tapped 10-minute slot. */
    var onSlotTap: ((Long, Long) -> Unit)? = null

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        val tap = onSlotTap ?: return super.onTouchEvent(event)
        if (levels.isEmpty() || end <= start) return super.onTouchEvent(event)
        if (event.action == android.view.MotionEvent.ACTION_DOWN) return true
        if (event.action != android.view.MotionEvent.ACTION_UP) return super.onTouchEvent(event)
        val left = paddingLeft.toFloat(); val right = (width - paddingRight).toFloat()
        if (right <= left) return true
        val index = (((event.x - left) / (right - left)) * levels.size).toInt().coerceIn(0, levels.size - 1)
        val slot = (end - start) / levels.size
        tap(start + slot * index, start + slot * (index + 1))
        performClick()
        return true
    }

    override fun performClick(): Boolean { super.performClick(); return true }

    fun show(bucketCounts: List<Int>, alarmMarkers: List<NightCharts.Marker>, from: Long, to: Long) {
        val newLevels = bucketCounts.map { NightCharts.level(it) }
        if (newLevels == levels && alarmMarkers == markers && from == start && to == end) return
        levels = newLevels; markers = alarmMarkers; start = from; end = to
        val busiest = bucketCounts.withIndex().maxByOrNull { it.value }
        val helped = alarmMarkers.count { it.helped == true }
        val assessed = alarmMarkers.count { it.helped != null }
        contentDescription = if (bucketCounts.isEmpty()) "Tok noći nije dostupan" else buildString {
            append("Tok noći u isečcima od 10 minuta. ")
            if (busiest != null && busiest.value > 0) {
                val at = Instant.ofEpochMilli(from + busiest.index * NightCharts.BUCKET_MINUTES * 60_000L)
                    .atZone(ZoneId.systemDefault())
                append("Najviše hrkanja oko ").append(String.format(java.util.Locale.ROOT, "%02d:%02d", at.hour, at.minute)).append(". ")
            } else append("Hrkanje nije detektovano. ")
            if (alarmMarkers.isNotEmpty()) append("Vibracija ${alarmMarkers.size}")
            if (assessed > 0) append(", smirilo se posle $helped od $assessed")
            append('.')
        }
        requestLayout(); invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = (14 * d + 8 * d + 110 * d + 8 * d + 12 * sp + 14 * d + 3 * (16 * sp + 6 * d)).toInt()
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), resolveSize(h, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val left = 0f
        val right = width.toFloat()
        val secondary = context.getColor(R.color.text_secondary)
        if (levels.isEmpty() || end <= start || right <= left) {
            paint.color = secondary; paint.textSize = 13 * sp
            canvas.drawText("Nema podataka o toku noći.", left, 40 * d, paint)
            return
        }
        val markerY = 7 * d
        val chartTop = 14 * d + 8 * d
        val chartBottom = chartTop + 110 * d
        val span = (end - start).toFloat()
        val slot = (right - left) / levels.size
        val gap = if (slot > 4 * d) 1 * d else 0f
        val heights = floatArrayOf(0.03f, 0.30f, 0.62f, 1f)
        val colors = intArrayOf(R.color.chart_band0, R.color.chart_band1, R.color.chart_band2, R.color.chart_band3)
        levels.forEachIndexed { i, level ->
            paint.color = context.getColor(colors[level])
            val top = chartBottom - (chartBottom - chartTop) * heights[level]
            canvas.drawRoundRect(RectF(left + slot * i, top, left + slot * (i + 1) - gap, chartBottom), 2 * d, 2 * d, paint)
        }
        paint.color = context.getColor(R.color.card_outline)
        canvas.drawRect(left, chartBottom, right, chartBottom + 1 * d, paint)

        val ok = context.getColor(R.color.chart_ok)
        val warn = context.getColor(R.color.chart_warn)
        markers.forEach { m ->
            val x = (left + (right - left) * m.fraction).coerceIn(left + 5 * d, right - 5 * d)
            when (m.helped) {
                true -> { paint.style = Paint.Style.FILL; paint.color = ok; canvas.drawCircle(x, markerY, 4.5f * d, paint) }
                false -> { paint.style = Paint.Style.STROKE; paint.strokeWidth = 2 * d; paint.color = warn; canvas.drawCircle(x, markerY, 3.5f * d, paint) }
                null -> { paint.style = Paint.Style.FILL; paint.color = secondary; canvas.drawCircle(x, markerY, 2.5f * d, paint) }
            }
            paint.style = Paint.Style.FILL
        }

        // Full-hour ticks, labelled every second hour.
        paint.color = secondary
        paint.textSize = 11 * sp
        val labelY = chartBottom + 8 * d + 11 * sp
        val zone = ZoneId.systemDefault()
        var hour = Instant.ofEpochMilli(start).atZone(zone).truncatedTo(ChronoUnit.HOURS).plusHours(1)
        var lastRight = -1f
        while (hour.toInstant().toEpochMilli() < end) {
            val at = hour.toInstant().toEpochMilli()
            if (hour.hour % 2 == 1) {
                val label = String.format(java.util.Locale.ROOT, "%02d", hour.hour)
                val x = left + (right - left) * ((at - start) / span)
                val w = paint.measureText(label)
                val lx = (x - w / 2).coerceIn(left, right - w)
                if (lx > lastRight + 4 * d) { canvas.drawText(label, lx, labelY, paint); lastRight = lx + w }
            }
            hour = hour.plusHours(1)
        }

        // Legend, wrapped to the available width.
        paint.textSize = 12 * sp
        var x = left
        var y = labelY + 14 * d + 12 * sp
        fun item(width: Float, draw: (Float, Float) -> Unit) {
            if (x > left && x + width > right) { x = left; y += 16 * sp + 6 * d }
            draw(x, y); x += width + 14 * d
        }
        legend.forEach { (color, label) ->
            item(14 * d + paint.measureText(label)) { ix, iy ->
                paint.color = context.getColor(color)
                canvas.drawRoundRect(RectF(ix, iy - 10 * d, ix + 10 * d, iy), 2 * d, 2 * d, paint)
                paint.color = secondary
                canvas.drawText(label, ix + 14 * d, iy, paint)
            }
        }
        val settled = "Vibracija, smirilo se"
        item(14 * d + paint.measureText(settled)) { ix, iy ->
            paint.color = ok; canvas.drawCircle(ix + 5 * d, iy - 5 * d, 4.5f * d, paint)
            paint.color = secondary; canvas.drawText(settled, ix + 14 * d, iy, paint)
        }
        val continued = "Vibracija, nastavilo"
        item(14 * d + paint.measureText(continued)) { ix, iy ->
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 2 * d; paint.color = warn
            canvas.drawCircle(ix + 5 * d, iy - 5 * d, 3.5f * d, paint)
            paint.style = Paint.Style.FILL
            paint.color = secondary; canvas.drawText(continued, ix + 14 * d, iy, paint)
        }
    }
}

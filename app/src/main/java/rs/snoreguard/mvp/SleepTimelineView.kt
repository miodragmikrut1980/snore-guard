package rs.snoreguard.mvp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Sleep stages from Health Connect as a step chart, with each detected snore drawn as a dot
 * on the stage it happened in and each alarm as a tick on the bottom lane.
 */
class SleepTimelineView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var night: SleepTimeline.Night? = null
    private var start = 0L
    private var end = 0L
    private var snores = emptyList<Long>()
    private var alerts = emptyList<Long>()
    fun show(value: SleepTimeline.Night?, from: Long = 0L, to: Long = 0L,
             events: List<Long> = emptyList(), notifications: List<Long> = emptyList()) {
        night = value; start = from; end = to; snores = events; alerts = notifications
        visibility = if (value == null) GONE else VISIBLE
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val n = night ?: return
        val from = minOf(start, n.start)
        val to = maxOf(end, n.end)
        if (to <= from) return
        val d = resources.displayMetrics.density
        val sp = resources.displayMetrics.scaledDensity
        paint.textSize = 11 * sp
        val labelWidth = listOf("Budan", "REM", "Lagan", "Dubok", "Vibracija", "Bez faze")
            .maxOf { paint.measureText(it) } + 10 * d
        val left = labelWidth
        val right = width - 4 * d
        if (right <= left) return
        fun x(ms: Long): Float = left + ((ms - from).toDouble() / (to - from)).coerceIn(0.0, 1.0).toFloat() * (right - left)
        val stages = n.stages.filter { it.start >= n.start && it.end <= n.end && it.end > it.start }
        val rows = mutableListOf(SleepTimeline.Kind.AWAKE, SleepTimeline.Kind.REM, SleepTimeline.Kind.LIGHT, SleepTimeline.Kind.DEEP)
        if (stages.any { it.kind == SleepTimeline.Kind.SLEEPING }) rows.add(SleepTimeline.Kind.SLEEPING)
        val rowGap = 26 * d
        fun rowY(kind: SleepTimeline.Kind) = 18 * d + rows.indexOf(kind) * rowGap
        val stageColor = mapOf(
            SleepTimeline.Kind.AWAKE to context.getColor(R.color.chart_warn),
            SleepTimeline.Kind.REM to context.getColor(R.color.chart_band2),
            SleepTimeline.Kind.LIGHT to context.getColor(R.color.chart_band1),
            SleepTimeline.Kind.DEEP to context.getColor(R.color.chart_band3),
            SleepTimeline.Kind.SLEEPING to context.getColor(R.color.graph_track))
        val secondary = context.getColor(R.color.text_secondary)
        rows.forEach { kind ->
            val y = rowY(kind)
            paint.color = secondary
            canvas.drawText(if (kind == SleepTimeline.Kind.SLEEPING) "Bez faze" else kind.label, 0f, y + 4 * d, paint)
            paint.color = context.getColor(R.color.card_outline)
            canvas.drawRect(left, y, right, y + 1 * d, paint)
        }
        stages.filter { it.kind in rows }.forEach {
            paint.color = stageColor.getValue(it.kind)
            val y = rowY(it.kind)
            canvas.drawRoundRect(RectF(x(it.start), y - 5 * d, maxOf(x(it.end), x(it.start) + 2 * d), y + 5 * d), 3 * d, 3 * d, paint)
        }
        // Snore dots sit just above the stage the sleeper was in; unknown stage → top lane.
        paint.color = context.getColor(R.color.text_primary)
        snores.forEach { t ->
            val kind = SleepTimeline.kindAt(t, stages)
            val y = if (kind in rows) rowY(kind) - 10 * d else 8 * d
            canvas.drawCircle(x(t), y, 2.5f * d, paint)
        }
        val laneY = 18 * d + rows.size * rowGap + 4 * d
        paint.color = secondary
        canvas.drawText("Vibracija", 0f, laneY + 4 * d, paint)
        paint.color = context.getColor(R.color.chart_ok)
        alerts.forEach { canvas.drawRoundRect(RectF(x(it) - 1 * d, laneY - 6 * d, x(it) + 1 * d, laneY + 6 * d), 1 * d, 1 * d, paint) }

        val fmt = SimpleDateFormat("HH:mm", Locale.ROOT)
        paint.color = secondary
        val timeY = laneY + 14 * d + 11 * sp
        canvas.drawText(fmt.format(Date(from)), left, timeY, paint)
        val last = fmt.format(Date(to))
        canvas.drawText(last, right - paint.measureText(last), timeY, paint)
        if (right - left > 150 * d) {
            val mid = fmt.format(Date(from + (to - from) / 2))
            canvas.drawText(mid, (left + right - paint.measureText(mid)) / 2, timeY, paint)
        }
        val legendY = timeY + 8 * d + 11 * sp
        paint.color = context.getColor(R.color.text_primary)
        canvas.drawCircle(left + 3 * d, legendY - 4 * d, 2.5f * d, paint)
        paint.color = secondary
        canvas.drawText("Detektovano hrkanje", left + 10 * d, legendY, paint)
    }
}

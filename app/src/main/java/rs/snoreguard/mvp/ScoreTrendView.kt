package rs.snoreguard.mvp

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Night score per night, oldest to newest, with a dashed average line. */
class ScoreTrendView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {
    private val d = resources.displayMetrics.density
    private val sp = resources.displayMetrics.scaledDensity
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dashed = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(6f * resources.displayMetrics.density, 4f * resources.displayMetrics.density), 0f)
    }
    private val dateFormat = SimpleDateFormat("d. MMM", Locale.forLanguageTag("sr-Latn-RS"))
    private var points: List<NightCharts.TrendPoint> = emptyList()
    private var average: Int? = null

    /** Average of the first three nights ever, drawn as a dashed reference line. */
    private var baseline: Int? = null

    fun show(nights: List<NightCharts.TrendPoint>, baseline: Int? = null) {
        val sorted = nights.sortedBy { it.start }
        if (sorted == points && baseline == this.baseline) return
        points = sorted
        this.baseline = baseline
        average = NightCharts.average(sorted)
        contentDescription = if (sorted.isEmpty()) "Još nema noći sa skorom" else
            "Skor kroz ${sorted.size} noći, prosek $average, poslednja noć ${sorted.last().score}"
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = (140 * d + 10 * d + 12 * sp + 12 * d + 16 * sp).toInt()
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), resolveSize(h, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val left = 0f
        val right = width.toFloat()
        val secondary = context.getColor(R.color.text_secondary)
        paint.textSize = 12 * sp
        if (points.isEmpty()) {
            paint.color = secondary
            canvas.drawText("Skor se prikazuje posle noći duže od 30 minuta.", left, 40 * d, paint)
            return
        }
        val top = 4 * d
        val bottom = 140 * d
        val slot = (right - left) / points.size
        val gap = (slot * 0.25f).coerceAtMost(4 * d)
        points.forEachIndexed { i, p ->
            paint.color = context.getColor(when (NightCharts.band(p.score)) {
                NightCharts.Band.LOW -> R.color.chart_band1
                NightCharts.Band.MEDIUM -> R.color.chart_band2
                NightCharts.Band.HIGH -> R.color.chart_band3
            })
            val h = ((bottom - top) * p.score / 100f).coerceAtLeast(2 * d)
            canvas.drawRoundRect(RectF(left + slot * i + gap / 2, bottom - h, left + slot * (i + 1) - gap / 2, bottom), 3 * d, 3 * d, paint)
        }
        paint.color = context.getColor(R.color.card_outline)
        canvas.drawRect(left, bottom, right, bottom + 1 * d, paint)
        baseline?.let { b ->
            val y = bottom - (bottom - top) * b.coerceIn(0, 100) / 100f
            val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 1.5f * d; color = context.getColor(R.color.text_secondary)
                pathEffect = android.graphics.DashPathEffect(floatArrayOf(6 * d, 5 * d), 0f)
            }
            canvas.drawLine(left, y, right, y, dash)
            paint.color = context.getColor(R.color.text_secondary); paint.textSize = 10 * sp; paint.textAlign = Paint.Align.RIGHT
            canvas.drawText("polazna tačka $b", right, y - 4 * d, paint)
            paint.textAlign = Paint.Align.LEFT
        }
        // Trailing 7-night average, drawn over the bars so the direction reads at a glance.
        val rolling = TrendCharts.rolling(points.map { it.score })
        if (rolling.size > 1) {
            val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 2.5f * d; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
                color = context.getColor(R.color.text_primary)
            }
            val path = android.graphics.Path()
            rolling.forEachIndexed { i, v ->
                val x = left + slot * i + slot / 2
                val y = bottom - (bottom - top) * (v / 100.0).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            canvas.drawPath(path, line)
        }
        paint.color = secondary
        paint.textSize = 11 * sp
        val labelY = bottom + 10 * d + 11 * sp
        canvas.drawText(dateFormat.format(Date(points.first().start)), left, labelY, paint)
        if (points.size > 1) {
            paint.textAlign = Paint.Align.RIGHT
            canvas.drawText(dateFormat.format(Date(points.last().start)), right, labelY, paint)
            paint.textAlign = Paint.Align.LEFT
        }
        paint.textSize = 12 * sp
        val legendY = labelY + 12 * d + 12 * sp
        paint.color = context.getColor(R.color.text_primary)
        canvas.drawRoundRect(RectF(left, legendY - 6 * d, left + 16 * d, legendY - 3 * d), 2 * d, 2 * d, paint)
        paint.color = secondary
        canvas.drawText("Prosek poslednjih 7 noći · ukupno ${average ?: "—"}", left + 22 * d, legendY, paint)
    }
}

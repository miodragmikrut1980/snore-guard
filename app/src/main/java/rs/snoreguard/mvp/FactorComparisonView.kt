package rs.snoreguard.mvp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View

/** Per factor: average score of tagged nights without it (ring) and with it (dot) on one 0–100 line. */
class FactorComparisonView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {
    private val d = resources.displayMetrics.density
    private val sp = resources.displayMetrics.scaledDensity
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var rows: List<NightFactors.Comparison> = emptyList()

    fun show(comparisons: List<NightFactors.Comparison>) {
        if (comparisons == rows) return
        rows = comparisons
        contentDescription = if (comparisons.isEmpty()) "Još nema dovoljno označenih noći za poređenje" else
            comparisons.joinToString(". ") {
                "${it.factor.label}: skor ${it.withAverage} sa, ${it.withoutAverage} bez, ${it.withNights} i ${it.withoutNights} noći, ${TrendSummary.factorVerdict(it.difference)}"
            }
        requestLayout(); invalidate()
    }

    private fun rowHeight() = 16 * sp + 6 * d + 14 * d + 16 * d + 16 * sp

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val content = if (rows.isEmpty()) 40 * d else rows.size * rowHeight() + 24 * d + 12 * sp
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), resolveSize(content.toInt(), heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val left = 7 * d
        val right = width - 7 * d
        val secondary = context.getColor(R.color.text_secondary)
        val primary = context.getColor(R.color.text_primary)
        if (rows.isEmpty()) {
            paint.color = secondary; paint.textSize = 13 * sp
            canvas.drawText("Označi bar ${NightFactors.MIN_NIGHTS} noći sa i bez faktora.", 0f, 24 * d, paint)
            return
        }
        fun x(score: Int) = left + (right - left) * score.coerceIn(0, 100) / 100f
        var y = 0f
        rows.forEach { row ->
            val textY = y + 16 * sp
            paint.style = Paint.Style.FILL
            paint.typeface = Fonts.bold(context)
            paint.textSize = 14 * sp
            paint.color = primary
            canvas.drawText(row.factor.label, 0f, textY, paint)
            val labelEnd = paint.measureText(row.factor.label)
            paint.typeface = Fonts.regular(context)
            paint.textSize = 12 * sp
            paint.color = secondary
            canvas.drawText("  · ${row.withNights} sa / ${row.withoutNights} bez", labelEnd, textY, paint)
            val diff = row.difference
            paint.typeface = Fonts.bold(context)
            paint.textSize = 14 * sp
            paint.color = if (diff >= 10) context.getColor(R.color.chart_warn)
                else if (diff <= -10) context.getColor(R.color.chart_ok) else secondary
            paint.textAlign = Paint.Align.RIGHT
            canvas.drawText((if (diff > 0) "+" else "") + diff, width.toFloat(), textY, paint)
            paint.textAlign = Paint.Align.LEFT
            paint.typeface = Fonts.regular(context)

            val lineY = textY + 6 * d + 7 * d
            paint.color = context.getColor(R.color.card_outline)
            canvas.drawRect(left, lineY - 1 * d, right, lineY + 1 * d, paint)
            val a = x(minOf(row.withAverage, row.withoutAverage))
            val b = x(maxOf(row.withAverage, row.withoutAverage))
            paint.color = context.getColor(R.color.chart_band2)
            canvas.drawRoundRect(RectF(a, lineY - 2 * d, b, lineY + 2 * d), 2 * d, 2 * d, paint)
            paint.color = context.getColor(R.color.card)
            canvas.drawCircle(x(row.withoutAverage), lineY, 7 * d, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2 * d
            paint.color = secondary
            canvas.drawCircle(x(row.withoutAverage), lineY, 6 * d, paint)
            paint.style = Paint.Style.FILL
            paint.color = context.getColor(R.color.chart_band3)
            canvas.drawCircle(x(row.withAverage), lineY, 7 * d, paint)
            paint.color = secondary; paint.textSize = 12 * sp; paint.typeface = Fonts.regular(context)
            canvas.drawText(TrendSummary.factorVerdict(row.difference), 0f, lineY + 12 * d + 12 * sp, paint)
            y += rowHeight()
        }
        paint.color = secondary
        paint.textSize = 12 * sp
        val legendY = y + 12 * d + 12 * sp
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 2 * d
        canvas.drawCircle(left, legendY - 4 * d, 5 * d, paint)
        paint.style = Paint.Style.FILL
        canvas.drawText("Bez", left + 10 * d, legendY, paint)
        val withX = left + 10 * d + paint.measureText("Bez") + 20 * d
        paint.color = context.getColor(R.color.chart_band3)
        canvas.drawCircle(withX, legendY - 4 * d, 5 * d, paint)
        paint.color = secondary
        canvas.drawText("Sa faktorom", withX + 10 * d, legendY, paint)
    }
}

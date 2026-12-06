package rs.snoreguard.mvp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View

/**
 * Night score on a banded 0–100 scale with three supporting numbers.
 * Drawn on a canvas so it stays one accessible element with a spoken summary.
 */
class NightScoreView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {
    private val d = resources.displayMetrics.density
    private val sp = resources.displayMetrics.scaledDensity
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private var score: Int? = null
    private var subtitle = ""
    private var stats: List<Pair<String, String>> = emptyList()

    fun show(value: Int?, caption: String, numbers: List<Pair<String, String>>) {
        if (value == score && caption == subtitle && numbers == stats) return
        score = value; subtitle = caption; stats = numbers.take(3)
        contentDescription = buildString {
            append(if (value == null) "Skor noći nije dostupan. " else "Skor noći $value od 100, ${NightCharts.band(value).label.lowercase()}. ")
            append(caption).append(". ")
            stats.forEach { append(it.first).append(' ').append(it.second).append(". ") }
        }
        requestLayout(); invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = (116 * d + 64 * sp + if (stats.isEmpty()) 0f else 18 * d + 40 * sp).toInt()
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), resolveSize(h, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val left = 0f
        val right = width.toFloat()
        val primary = context.getColor(R.color.text_primary)
        val secondary = context.getColor(R.color.text_secondary)

        text.color = primary
        text.typeface = Typeface.create("sans-serif", Typeface.BOLD)
        text.textSize = 56 * sp
        val big = score?.toString() ?: "—"
        val baseline = 56 * sp
        canvas.drawText(big, left, baseline, text)
        val textLeft = left + text.measureText(big) + 14 * d
        text.textSize = 18 * sp
        canvas.drawText(score?.let { NightCharts.band(it).label + " hrkanje" } ?: "Nema skora", textLeft, baseline - 24 * sp, text)
        text.typeface = Typeface.DEFAULT
        text.textSize = 13 * sp
        text.color = secondary
        canvas.drawText(ellipsize(subtitle, right - textLeft), textLeft, baseline - 4 * sp, text)

        // Banded scale with a marker at the score.
        val barTop = baseline + 22 * d
        val barH = 10 * d
        val gap = 3 * d
        val w = right - left
        val cuts = floatArrayOf(0f, 0.25f, 0.60f, 1f)
        val colors = intArrayOf(R.color.chart_band1, R.color.chart_band2, R.color.chart_band3)
        for (i in 0..2) {
            fill.color = context.getColor(colors[i])
            val a = left + w * cuts[i] + if (i > 0) gap / 2 else 0f
            val b = left + w * cuts[i + 1] - if (i < 2) gap / 2 else 0f
            canvas.drawRoundRect(RectF(a, barTop, b, barTop + barH), barH / 2, barH / 2, fill)
        }
        score?.let {
            val x = left + w * it / 100f
            fill.color = context.getColor(R.color.card)
            canvas.drawRoundRect(RectF(x - 4 * d, barTop - 7 * d, x + 4 * d, barTop + barH + 7 * d), 4 * d, 4 * d, fill)
            fill.color = primary
            canvas.drawRoundRect(RectF(x - 2 * d, barTop - 5 * d, x + 2 * d, barTop + barH + 5 * d), 2 * d, 2 * d, fill)
        }
        text.textSize = 11 * sp
        text.color = secondary
        val labelY = barTop + barH + 8 * d + 11 * sp
        canvas.drawText(NightCharts.Band.LOW.label, left, labelY, text)
        canvas.drawText(NightCharts.Band.MEDIUM.label, left + w * 0.25f + 2 * d, labelY, text)
        canvas.drawText(NightCharts.Band.HIGH.label, left + w * 0.60f + 2 * d, labelY, text)
        text.textAlign = Paint.Align.RIGHT
        canvas.drawText("100", right, labelY, text)
        text.textAlign = Paint.Align.LEFT

        if (stats.isEmpty()) return
        val lineY = labelY + 14 * d
        fill.color = context.getColor(R.color.card_outline)
        canvas.drawRect(left, lineY, right, lineY + 1 * d, fill)
        val col = w / stats.size
        stats.forEachIndexed { i, (value, label) ->
            val x = left + col * i
            text.color = primary
            text.typeface = Typeface.create("sans-serif", Typeface.BOLD)
            text.textSize = 19 * sp
            canvas.drawText(ellipsize(value, col - 8 * d), x, lineY + 12 * d + 19 * sp, text)
            text.typeface = Typeface.DEFAULT
            text.textSize = 12 * sp
            text.color = secondary
            canvas.drawText(ellipsize(label, col - 8 * d), x, lineY + 16 * d + 33 * sp, text)
        }
    }

    private fun ellipsize(value: String, max: Float): String {
        if (max <= 0f || text.measureText(value) <= max) return value
        var end = value.length
        while (end > 1 && text.measureText(value.substring(0, end) + "…") > max) end--
        return value.substring(0, end) + "…"
    }
}

package rs.snoreguard.mvp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

/**
 * Night score as a half-ring gauge on the banded 0–100 scale, with three supporting numbers.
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
            append(if (value == null) "Skor hrkanja nije dostupan. " else "Skor hrkanja $value od 100, manje je bolje. ${NightSummary.headline(value)}. ")
            append(caption).append(". ")
            stats.forEach { append(it.first).append(' ').append(it.second).append(". ") }
        }
        requestLayout(); invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val gauge = 124 * d
        val h = (gauge + 12 * d + 22 * sp + 8 * d + 16 * sp + if (stats.isEmpty()) 0f else 22 * d + 40 * sp).toInt()
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), resolveSize(h, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val cx = w / 2f
        val primary = context.getColor(R.color.text_primary)
        val secondary = context.getColor(R.color.text_secondary)

        // Half-ring gauge (direction C): banded track, progress up to the score, number in the middle.
        val stroke = 20 * d
        val radius = 110 * d - stroke / 2
        val top = 4 * d + stroke / 2
        val oval = RectF(cx - radius, top, cx + radius, top + radius * 2)
        fill.style = Paint.Style.STROKE
        fill.strokeWidth = stroke
        fill.strokeCap = Paint.Cap.BUTT
        // A quiet night reads as success: a calm green ring instead of an almost empty one.
        val quiet = score?.let { it <= 5 } == true
        fill.color = if (quiet) (context.getColor(R.color.chart_ok) and 0x00FFFFFF) or 0x40000000 else context.getColor(R.color.chart_band0)
        canvas.drawArc(oval, 180f, 180f, false, fill)
        score?.let { value ->
            val cuts = floatArrayOf(0f, 25f, 60f, 100f)
            val colors = intArrayOf(R.color.chart_band1, R.color.chart_band2, R.color.chart_band3)
            for (i in 0..2) {
                val from = cuts[i]
                val to = minOf(cuts[i + 1], value.toFloat())
                if (to <= from) break
                fill.color = context.getColor(colors[i])
                canvas.drawArc(oval, 180f + from * 1.8f, (to - from) * 1.8f, false, fill)
            }
            fill.strokeCap = Paint.Cap.ROUND
            fill.color = context.getColor(R.color.primary)
            val angle = Math.toRadians((180.0 + value * 1.8))
            val px = cx + radius * Math.cos(angle).toFloat()
            val py = top + radius + radius * Math.sin(angle).toFloat()
            fill.style = Paint.Style.FILL
            fill.color = context.getColor(R.color.card)
            canvas.drawCircle(px, py, stroke / 2 + 2 * d, fill)
            fill.color = context.getColor(if (quiet) R.color.chart_ok else R.color.primary)
            canvas.drawCircle(px, py, stroke / 2 - 3 * d, fill)
        }
        fill.style = Paint.Style.FILL

        val gaugeBottom = top + radius
        text.textAlign = Paint.Align.CENTER
        text.color = primary
        text.typeface = Fonts.extraBold(context)
        text.textSize = 12 * sp
        text.typeface = Fonts.semibold(context)
        text.color = secondary
        canvas.drawText("Skor hrkanja", cx, gaugeBottom - 58 * d, text)
        text.color = primary
        text.typeface = Fonts.extraBold(context)
        text.textSize = 48 * sp
        canvas.drawText(score?.toString() ?: "—", cx, gaugeBottom - 8 * d, text)
        text.textSize = 11 * sp
        text.typeface = Fonts.semibold(context)
        text.color = secondary
        canvas.drawText("od 100 · manje je bolje", cx, gaugeBottom + 10 * d, text)
        canvas.drawText("malo", cx - radius, gaugeBottom + stroke / 2 + 14 * sp, text)
        canvas.drawText("mnogo", cx + radius, gaugeBottom + stroke / 2 + 14 * sp, text)

        val labelY = gaugeBottom + stroke / 2 + 12 * d + 20 * sp
        text.color = primary
        text.typeface = Fonts.extraBold(context)
        text.textSize = 20 * sp
        canvas.drawText(score?.let { NightSummary.headline(it) } ?: "Nema skora", cx, labelY, text)
        text.typeface = Fonts.regular(context)
        text.textSize = 14 * sp
        text.color = secondary
        val subY = labelY + 8 * d + 14 * sp
        canvas.drawText(ellipsize(subtitle, w - 16 * d), cx, subY, text)
        text.textAlign = Paint.Align.LEFT

        if (stats.isEmpty()) return
        val lineY = subY + 14 * d
        fill.color = context.getColor(R.color.card_outline)
        canvas.drawRect(0f, lineY, w, lineY + 1 * d, fill)
        val col = w / stats.size
        stats.forEachIndexed { i, (value, label) ->
            val x = col * i
            text.color = primary
            text.typeface = Fonts.bold(context)
            text.textSize = 20 * sp
            canvas.drawText(ellipsize(value, col - 8 * d), x, lineY + 12 * d + 20 * sp, text)
            text.typeface = Fonts.regular(context)
            text.textSize = 12 * sp
            text.color = secondary
            canvas.drawText(ellipsize(label, col - 8 * d), x, lineY + 16 * d + 34 * sp, text)
        }
    }

    private fun ellipsize(value: String, max: Float): String {
        if (max <= 0f || text.measureText(value) <= max) return value
        var end = value.length
        while (end > 1 && text.measureText(value.substring(0, end) + "…") > max) end--
        return value.substring(0, end) + "…"
    }
}

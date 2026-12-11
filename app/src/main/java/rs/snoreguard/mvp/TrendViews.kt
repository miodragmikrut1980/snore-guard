package rs.snoreguard.mvp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import java.time.LocalDate
import java.util.Locale

/** Shared drawing helpers for the trend charts. */
abstract class ChartView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    protected val d = resources.displayMetrics.density
    protected val sp = resources.displayMetrics.scaledDensity
    protected val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    protected fun c(id: Int) = context.getColor(id)
    protected val primary get() = c(R.color.text_primary)
    protected val secondary get() = c(R.color.text_secondary)
    protected fun level(id: Int) = c(intArrayOf(R.color.chart_band0, R.color.chart_band1, R.color.chart_band2, R.color.chart_band3)[id.coerceIn(0, 3)])
    protected fun scoreColor(score: Int) = level(when (NightCharts.band(score)) {
        NightCharts.Band.LOW -> 1
        NightCharts.Band.MEDIUM -> 2
        NightCharts.Band.HIGH -> 3
    })
    protected fun text(size: Float, color: Int, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) {
        paint.style = Paint.Style.FILL
        paint.textSize = size * sp
        paint.color = color
        paint.typeface = if (bold) Typeface.create("sans-serif", Typeface.BOLD) else Typeface.DEFAULT
        paint.textAlign = align
    }
    protected fun empty(canvas: Canvas, message: String) {
        text(13f, secondary); canvas.drawText(message, 0f, 24 * d, paint)
    }
    protected fun measured(widthSpec: Int, heightSpec: Int, h: Float) =
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), resolveSize(h.toInt(), heightSpec))
    protected fun legendSequential(canvas: Canvas, y: Float) {
        text(12f, secondary)
        var x = 0f
        canvas.drawText("Manje", x, y, paint); x += paint.measureText("Manje") + 8 * d
        for (i in 0..3) { paint.color = level(i); canvas.drawRoundRect(RectF(x, y - 11 * d, x + 12 * d, y + 1 * d), 3 * d, 3 * d, paint); x += 16 * d }
        text(12f, secondary); canvas.drawText("Više", x + 4 * d, y, paint)
    }
}

/** Five Monday-first weeks, each day colored by its night score. */
class CalendarHeatView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : ChartView(context, attrs) {
    private var cells: List<Pair<LocalDate, Int?>> = emptyList()
    private var today: LocalDate = LocalDate.now()
    fun show(value: List<Pair<LocalDate, Int?>>, now: LocalDate) {
        if (value == cells && now == today) return
        cells = value; today = now
        val tracked = value.count { it.second != null }
        contentDescription = "Kalendar skora za poslednjih ${value.size / 7} nedelja, praćeno $tracked noći"
        requestLayout(); invalidate()
    }
    private fun cell() = ((width - 6 * 5 * d) / 7f).coerceAtLeast(10 * d)
    override fun onMeasure(w: Int, h: Int) {
        val width = MeasureSpec.getSize(w)
        val size = ((width - 6 * 5 * d) / 7f).coerceAtLeast(10 * d)
        measured(w, h, 16 * sp + 6 * d + 5 * size + 4 * 5 * d + 14 * d + 14 * sp)
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (cells.isEmpty()) return empty(canvas, "Još nema praćenih noći.")
        val size = cell(); val gap = 5 * d
        text(11f, secondary, align = Paint.Align.CENTER)
        listOf("P", "U", "S", "Č", "P", "S", "N").forEachIndexed { i, l -> canvas.drawText(l, i * (size + gap) + size / 2, 12 * sp, paint) }
        val top = 16 * sp + 6 * d
        cells.forEachIndexed { i, (day, score) ->
            val x = (i % 7) * (size + gap); val y = top + (i / 7) * (size + gap)
            val future = day.isAfter(today)
            paint.style = Paint.Style.FILL
            paint.color = if (score == null) level(0) else scoreColor(score)
            paint.alpha = if (future) 90 else 255
            canvas.drawRoundRect(RectF(x, y, x + size, y + size), 6 * d, 6 * d, paint)
            paint.alpha = 255
            if (score != null && size > 22 * d) {
                val dark = NightCharts.band(score) == NightCharts.Band.HIGH
                text(11f, if (dark) c(R.color.card) else primary, bold = true, align = Paint.Align.CENTER)
                canvas.drawText(score.toString(), x + size / 2, y + size / 2 + 4 * sp, paint)
            }
            if (day == today) {
                paint.style = Paint.Style.STROKE; paint.strokeWidth = 2 * d; paint.color = primary
                canvas.drawRoundRect(RectF(x + 1 * d, y + 1 * d, x + size - 1 * d, y + size - 1 * d), 6 * d, 6 * d, paint)
            }
        }
        legendSequential(canvas, top + 5 * size + 4 * gap + 14 * d + 12 * sp)
    }
}

/** Average night score per weekday, Monday first. */
class WeekdayBarsView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : ChartView(context, attrs) {
    private var values: List<Int?> = emptyList()
    private val labels = listOf("Pon", "Uto", "Sre", "Čet", "Pet", "Sub", "Ned")
    fun show(averages: List<Int?>) {
        if (averages == values) return
        values = averages
        contentDescription = "Prosečan skor po danu: " + labels.zip(averages).joinToString(", ") { (l, v) -> "$l ${v ?: "nema podataka"}" }
        invalidate()
    }
    override fun onMeasure(w: Int, h: Int) = measured(w, h, 14 * sp + 4 * d + 110 * d + 8 * d + 12 * sp)
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (values.none { it != null }) return empty(canvas, "Potrebne su bar 2 noći za isti dan.")
        val slot = width / 7f; val gap = 8 * d
        val top = 14 * sp + 4 * d; val bottom = top + 110 * d
        values.forEachIndexed { i, v ->
            val x = i * slot
            if (v != null) {
                val h = ((bottom - top) * v / 100f).coerceAtLeast(3 * d)
                paint.style = Paint.Style.FILL; paint.color = scoreColor(v)
                canvas.drawRoundRect(RectF(x + gap / 2, bottom - h, x + slot - gap / 2, bottom), 4 * d, 4 * d, paint)
                text(11f, primary, bold = true, align = Paint.Align.CENTER)
                canvas.drawText(v.toString(), x + slot / 2, bottom - h - 4 * d, paint)
            } else {
                text(11f, secondary, align = Paint.Align.CENTER); canvas.drawText("—", x + slot / 2, bottom - 4 * d, paint)
            }
            text(11f, secondary, align = Paint.Align.CENTER)
            canvas.drawText(labels[i], x + slot / 2, bottom + 8 * d + 11 * sp, paint)
        }
        paint.color = c(R.color.card_outline); canvas.drawRect(0f, bottom, width.toFloat(), bottom + 1 * d, paint)
    }
}

/** Last nights (rows) × clock hours 22–07 (columns), with the number of alarm series per night. */
class NightHourHeatmapView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : ChartView(context, attrs) {
    data class Row(val label: String, val levels: List<Int>, val alarms: Int)
    private var rows: List<Row> = emptyList()
    fun show(value: List<Row>) {
        if (value == rows) return
        rows = value
        contentDescription = "Hrkanje po satima za poslednjih ${value.size} noći"
        requestLayout(); invalidate()
    }
    private val rowH get() = 18 * d
    override fun onMeasure(w: Int, h: Int) =
        measured(w, h, if (rows.isEmpty()) 40 * d else 12 * sp + 8 * d + rows.size * (rowH + 3 * d) + 12 * d + 14 * sp)
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (rows.isEmpty()) return empty(canvas, "Još nema noći za prikaz.")
        text(11f, secondary)
        val labelW = rows.maxOf { paint.measureText(it.label) } + 8 * d
        val alarmW = paint.measureText("vib") + 10 * d
        val cols = TrendCharts.NIGHT_HOURS.size
        val cellW = (width - labelW - alarmW - (cols - 1) * 3 * d) / cols
        text(10f, secondary, align = Paint.Align.CENTER)
        TrendCharts.NIGHT_HOURS.forEachIndexed { i, hour ->
            if (i % 2 == 0) canvas.drawText(String.format(Locale.ROOT, "%02d", hour), labelW + i * (cellW + 3 * d) + cellW / 2, 10 * sp, paint)
        }
        canvas.drawText("vib", width - alarmW / 2, 10 * sp, paint)
        var y = 12 * sp + 8 * d
        rows.forEach { row ->
            text(11f, secondary); canvas.drawText(row.label, 0f, y + rowH / 2 + 4 * sp, paint)
            row.levels.forEachIndexed { i, l ->
                paint.style = Paint.Style.FILL; paint.color = level(l)
                val x = labelW + i * (cellW + 3 * d)
                canvas.drawRoundRect(RectF(x, y, x + cellW, y + rowH), 3 * d, 3 * d, paint)
            }
            text(11f, primary, bold = true, align = Paint.Align.CENTER)
            canvas.drawText(row.alarms.toString(), width - alarmW / 2, y + rowH / 2 + 4 * sp, paint)
            y += rowH + 3 * d
        }
        legendSequential(canvas, y + 12 * d + 12 * sp)
    }
}

/** Key numbers and the path from snoring to quiet for the selected period. */
class WatchEffectView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : ChartView(context, attrs) {
    private var summary: TrendCharts.WatchSummary? = null
    private var nights = 0
    fun show(value: TrendCharts.WatchSummary, nightCount: Int) {
        if (value == summary && nightCount == nights) return
        summary = value; nights = nightCount
        contentDescription = "Za $nightCount noći: ${value.episodes} epizoda hrkanja, ${value.series} serija vibracija, " +
            "smirilo se ${value.settled} od ${value.assessed}, bez povratka 10 minuta ${value.noReturn10m}"
        invalidate()
    }
    override fun onMeasure(w: Int, h: Int) = measured(w, h, 26 * sp + 30 * sp + 20 * d + 4 * (14 * sp + 22 * d))
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val s = summary ?: return empty(canvas, "Još nema vibracija za ocenu.")
        if (s.series == 0) return empty(canvas, "U ovom periodu nije bilo vibracija.")
        val tiles = listOf((s.settledPercent?.let { "$it%" } ?: "—") to "vibracija pomoglo",
            "${s.noReturn10m}" to "bez povratka 10 min", "${s.series}" to "serija vibracija")
        val tileW = (width - 2 * 10 * d) / 3f
        tiles.forEachIndexed { i, (value, label) ->
            val x = i * (tileW + 10 * d)
            text(26f, primary, bold = true); canvas.drawText(value, x, 26 * sp, paint)
            text(12f, secondary); canvas.drawText(label, x, 26 * sp + 8 * d + 12 * sp, paint)
        }
        val max = maxOf(s.episodes, s.series, 1).toFloat()
        val steps = listOf(Triple("Epizode hrkanja", s.episodes, level(1)), Triple("Serije vibracija", s.series, level(2)),
            Triple("Smirilo se posle vibracije", s.settled, c(R.color.chart_ok)), Triple("Bez povratka 10 min", s.noReturn10m, level(3)))
        var y = 56 * sp + 20 * d
        steps.forEach { (label, value, color) ->
            text(13f, primary); canvas.drawText(label, 0f, y + 13 * sp, paint)
            text(13f, primary, bold = true, align = Paint.Align.RIGHT); canvas.drawText(value.toString(), width.toFloat(), y + 13 * sp, paint)
            val barTop = y + 14 * sp + 6 * d
            paint.textAlign = Paint.Align.LEFT; paint.color = level(0)
            canvas.drawRoundRect(RectF(0f, barTop, width.toFloat(), barTop + 12 * d), 4 * d, 4 * d, paint)
            paint.color = color
            canvas.drawRoundRect(RectF(0f, barTop, (width * value / max).coerceAtLeast(4 * d), barTop + 12 * d), 4 * d, 4 * d, paint)
            y += 14 * sp + 22 * d
        }
    }
}

/** The night's longest snoring episodes on the night's time axis, with how each one ended. */
class EpisodesView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : ChartView(context, attrs) {
    data class Item(val label: String, val startFraction: Float, val widthFraction: Float, val minutes: Int, val endedByAlarm: Boolean?)
    private var items: List<Item> = emptyList()
    fun show(value: List<Item>) {
        if (value == items) return
        items = value
        contentDescription = if (value.isEmpty()) "Nema dužih epizoda" else value.joinToString(". ") {
            "${it.label}, ${it.minutes} min, " + when (it.endedByAlarm) { true -> "smirila vibracija"; false -> "nastavilo posle vibracije"; null -> "bez vibracije" }
        }
        requestLayout(); invalidate()
    }
    private val rowH get() = 30 * d
    override fun onMeasure(w: Int, h: Int) = measured(w, h, if (items.isEmpty()) 32 * d else items.size * rowH)
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (items.isEmpty()) return empty(canvas, "Nije bilo epizoda dužih od jednog hrkaja.")
        text(13f, primary, bold = true)
        val labelW = paint.measureText("00:00") + 10 * d
        text(13f, primary)
        val durW = paint.measureText("999 min") + 22 * d
        val barL = labelW; val barR = width - durW
        items.forEachIndexed { i, item ->
            val cy = i * rowH + rowH / 2
            text(13f, primary, bold = true); canvas.drawText(item.label, 0f, cy + 5 * sp, paint)
            paint.color = level(0); canvas.drawRoundRect(RectF(barL, cy - 5 * d, barR, cy + 5 * d), 5 * d, 5 * d, paint)
            val a = barL + (barR - barL) * item.startFraction
            val b = (a + (barR - barL) * item.widthFraction).coerceAtLeast(a + 6 * d).coerceAtMost(barR)
            paint.color = level(3); canvas.drawRoundRect(RectF(a, cy - 5 * d, b, cy + 5 * d), 5 * d, 5 * d, paint)
            val dotX = width - durW + 10 * d
            when (item.endedByAlarm) {
                true -> { paint.style = Paint.Style.FILL; paint.color = c(R.color.chart_ok); canvas.drawCircle(dotX, cy, 5 * d, paint) }
                false -> { paint.style = Paint.Style.STROKE; paint.strokeWidth = 2 * d; paint.color = c(R.color.chart_warn); canvas.drawCircle(dotX, cy, 4 * d, paint) }
                null -> { paint.style = Paint.Style.FILL; paint.color = secondary; canvas.drawCircle(dotX, cy, 3 * d, paint) }
            }
            text(13f, primary, align = Paint.Align.RIGHT); canvas.drawText("${item.minutes} min", width.toFloat(), cy + 5 * sp, paint)
        }
    }
}

/** Quiet pauses after snoring on the night's time axis; taller tick = longer pause (10–120 s). */
class PauseStripView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : ChartView(context, attrs) {
    data class Mark(val fraction: Float, val seconds: Int)
    private var marks: List<Mark> = emptyList()
    private var start = 0L
    private var end = 0L
    fun show(value: List<Mark>, from: Long, to: Long) {
        if (value == marks && from == start && to == end) return
        marks = value; start = from; end = to
        contentDescription = if (value.isEmpty()) "Nije bilo tihih pauza posle hrkanja" else
            "${value.size} tihih pauza posle hrkanja, najduža ${value.maxOf { it.seconds }} sekundi"
        invalidate()
    }
    override fun onMeasure(w: Int, h: Int) = measured(w, h, 56 * d + 8 * d + 12 * sp)
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (end <= start) return
        val bottom = 56 * d
        paint.style = Paint.Style.FILL
        paint.color = level(0)
        canvas.drawRoundRect(RectF(0f, bottom - 4 * d, width.toFloat(), bottom), 2 * d, 2 * d, paint)
        paint.color = level(3)
        marks.forEach { m ->
            val x = (width * m.fraction).coerceIn(2 * d, width - 2 * d)
            val h = 12 * d + (40 * d) * ((m.seconds - 10).coerceIn(0, 110) / 110f)
            canvas.drawRoundRect(RectF(x - 2 * d, bottom - h, x + 2 * d, bottom), 2 * d, 2 * d, paint)
        }
        text(11f, secondary)
        val zone = java.time.ZoneId.systemDefault()
        val fmt = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
        val y = bottom + 8 * d + 11 * sp
        canvas.drawText(java.time.Instant.ofEpochMilli(start).atZone(zone).format(fmt), 0f, y, paint)
        text(11f, secondary, align = Paint.Align.RIGHT)
        canvas.drawText(java.time.Instant.ofEpochMilli(end).atZone(zone).format(fmt), width.toFloat(), y, paint)
    }
}

/** One dot per alarm: seconds until snoring went quiet (0–60 s); rings on the right = it continued. */
class ReactionStripView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : ChartView(context, attrs) {
    private var settledSeconds: List<Int> = emptyList()
    private var continued = 0
    fun show(seconds: List<Int>, continuedCount: Int) {
        if (seconds == settledSeconds && continuedCount == continued) return
        settledSeconds = seconds; continued = continuedCount
        val median = TrendCharts.median(seconds)
        contentDescription = if (seconds.isEmpty() && continuedCount == 0) "Nema izmerenih reakcija na vibraciju" else
            "Smirilo se ${seconds.size} puta, medijana ${median ?: "—"} sekundi; nastavilo se $continuedCount puta"
        invalidate()
    }
    override fun onMeasure(w: Int, h: Int) = measured(w, h, 64 * d + 8 * d + 12 * sp)
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (settledSeconds.isEmpty() && continued == 0) return empty(canvas, "Nema izmerenih reakcija na vibraciju.")
        val plotR = width * 0.78f
        val zoneL = plotR + 8 * d
        val bottom = 60 * d
        paint.style = Paint.Style.FILL
        paint.color = level(0)
        canvas.drawRoundRect(RectF(zoneL, 0f, width.toFloat(), bottom), 6 * d, 6 * d, paint)
        paint.color = c(R.color.card_outline)
        canvas.drawRect(0f, bottom, plotR, bottom + 1 * d, paint)
        TrendCharts.median(settledSeconds)?.let { m ->
            val x = plotR * m / 60f
            paint.color = primary
            canvas.drawRect(x - 1 * d, 4 * d, x + 1 * d, bottom, paint)
            text(11f, primary, bold = true, align = if (x > plotR / 2) Paint.Align.RIGHT else Paint.Align.LEFT)
            canvas.drawText("medijana $m s", if (x > plotR / 2) x - 6 * d else x + 6 * d, 12 * sp, paint)
        }
        settledSeconds.forEachIndexed { i, s ->
            val x = (plotR * s.coerceIn(0, 60) / 60f).coerceIn(6 * d, plotR - 6 * d)
            val y = bottom - 12 * d - (i % 3) * 14 * d
            paint.style = Paint.Style.FILL; paint.color = c(R.color.card); canvas.drawCircle(x, y, 7 * d, paint)
            paint.color = c(R.color.chart_ok); canvas.drawCircle(x, y, 5 * d, paint)
        }
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 2 * d; paint.color = c(R.color.chart_warn)
        repeat(continued.coerceAtMost(12)) { i ->
            val x = zoneL + 10 * d + (i % 4) * 14 * d
            val y = bottom - 12 * d - (i / 4) * 14 * d
            if (x < width - 4 * d) canvas.drawCircle(x, y, 4.5f * d, paint)
        }
        paint.style = Paint.Style.FILL
        text(11f, secondary)
        val y = bottom + 8 * d + 11 * sp
        canvas.drawText("0 s", 0f, y, paint)
        text(11f, secondary, align = Paint.Align.CENTER); canvas.drawText("30 s", plotR / 2, y, paint)
        text(11f, secondary, align = Paint.Align.RIGHT); canvas.drawText("60 s", plotR, y, paint)
        text(11f, secondary, align = Paint.Align.CENTER); canvas.drawText("nastavilo", (zoneL + width) / 2, y, paint)
    }
}

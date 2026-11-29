package rs.snoreguard.mvp

import android.content.Context
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Readable native rows, including accessible buttons for each hour with recordings. */
class AnalyticsRowsView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    LinearLayout(context, attrs) {
    data class Row(val title: String, val primary: Double?, val primaryLabel: String,
        val secondary: Double? = null, val secondaryLabel: String = "",
        val actionLabel: String = "")
    private val main = context.getColor(R.color.text_primary)
    private val muted = context.getColor(R.color.text_secondary)
    private val accent = context.getColor(R.color.primary)
    private val alert = context.getColor(R.color.warning)
    private val track = context.getColor(R.color.card_outline)
    private var signature: List<Row>? = null
    private var callback: ((Int) -> Unit)? = null
    init { orientation = VERTICAL }
    private fun dp(n: Int) = (n * resources.displayMetrics.density + .5f).toInt()

    fun render(rows: List<Row>, onAction: ((Int) -> Unit)? = null) {
        callback = onAction
        if (signature == rows) return
        signature = rows.toList()
        removeAllViews()
        if (rows.isEmpty()) {
            addView(TextView(context).apply { text = "Nema podataka."; setTextColor(muted); textSize = 14f })
            return
        }
        val maxA = (rows.mapNotNull { it.primary }.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
        val maxB = (rows.mapNotNull { it.secondary }.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
        rows.forEachIndexed { index, r ->
            val panel = LinearLayout(context).apply {
                orientation = VERTICAL
                setPadding(0, dp(12), 0, dp(10))
            }
            addView(panel, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            panel.addView(TextView(context).apply {
                text = r.title
                textSize = 15f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(main)
            })
            addMetric(panel, r.primaryLabel, r.primary, maxA, accent)
            if (r.secondaryLabel.isNotEmpty()) addMetric(panel, r.secondaryLabel, r.secondary, maxB, alert)
            if (r.actionLabel.isNotEmpty()) panel.addView(Button(context).apply {
                isAllCaps = false
                text = r.actionLabel
                setTextColor(main)
                setBackgroundResource(R.drawable.bg_secondary)
                minHeight = dp(48)
                setOnClickListener { callback?.invoke(index) }
            }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
            addView(View(context).apply { setBackgroundColor(track) },
                LayoutParams(LayoutParams.MATCH_PARENT, dp(1)))
        }
    }

    private fun addMetric(panel: LinearLayout, label: String, value: Double?, max: Double, color: Int) {
        panel.addView(TextView(context).apply {
            text = label
            textSize = 13f
            setTextColor(if (value == null) muted else main)
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })
        if (value == null) return
        val fraction = (value / max).coerceIn(0.0, 1.0).toFloat()
        val bar = object : View(context) {
            private val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(canvas: android.graphics.Canvas) {
                val r=height/2f
                paint.color=context.getColor(R.color.graph_track)
                canvas.drawRoundRect(0f,0f,width.toFloat(),height.toFloat(),r,r,paint)
                if(fraction>0f) {
                    paint.color=color
                    canvas.drawRoundRect(0f,0f,width*fraction,height.toFloat(),r,r,paint)
                }
            }
        }
        bar.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
        panel.addView(bar, LayoutParams(LayoutParams.MATCH_PARENT, dp(8)).apply { topMargin = dp(6) })
    }
}

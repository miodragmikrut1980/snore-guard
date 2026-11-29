package rs.snoreguard.mvp

import android.content.Context
import android.graphics.Typeface
import android.util.AttributeSet
import android.widget.LinearLayout
import android.widget.TextView

class MorningOverviewView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    LinearLayout(context,attrs) {
    private var previous: List<Pair<String,String>>? = null
    init { orientation = VERTICAL }
    private fun dp(n: Int) = (n * resources.displayMetrics.density + .5f).toInt()
    fun render(metrics: List<Pair<String,String>>) {
        if (metrics == previous) return
        previous = metrics.toList()
        removeAllViews()
        metrics.chunked(2).forEach { entries ->
            val row = LinearLayout(context).apply { orientation = HORIZONTAL; setBaselineAligned(false) }
            addView(row,LayoutParams(-1,-2).apply { topMargin = dp(8) })
            entries.forEachIndexed { i, entry ->
                val tile = LinearLayout(context).apply {
                    orientation = VERTICAL
                    setBackgroundResource(R.drawable.bg_card)
                    setPadding(dp(12),dp(13),dp(12),dp(13))
                }
                row.addView(tile,LayoutParams(0,-2,1f).apply { if (i>0) marginStart=dp(8) })
                tile.addView(TextView(context).apply {
                    text = entry.first; textSize=26f; setTypeface(typeface,Typeface.BOLD)
                    maxLines=2
                    setTextColor(context.getColor(R.color.text_primary))
                })
                tile.addView(TextView(context).apply {
                    text = entry.second; textSize=12f
                    setTextColor(context.getColor(R.color.text_secondary))
                })
            }
        }
    }
}

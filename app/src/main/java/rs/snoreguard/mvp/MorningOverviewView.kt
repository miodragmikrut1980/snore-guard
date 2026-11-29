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
        val columns=if(resources.configuration.fontScale>=1.3f) 1 else 2
        metrics.chunked(columns).forEach { entries ->
            val row = LinearLayout(context).apply { orientation = HORIZONTAL; setBaselineAligned(false) }
            addView(row,LayoutParams(-1,-2).apply { topMargin = dp(8) })
            entries.forEachIndexed { i, entry ->
                val tile = LinearLayout(context).apply {
                    orientation = VERTICAL
                    setBackgroundResource(R.drawable.bg_card)
                    minimumHeight=dp(104)
                    setPadding(dp(14),dp(14),dp(14),dp(14))
                }
                row.addView(tile,LayoutParams(0,-2,1f).apply { if (i>0) marginStart=dp(8) })
                tile.addView(TextView(context).apply {
                    text = entry.first; textSize=30f; typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
                    setTextColor(context.getColor(if(entry.first=="—") R.color.text_secondary else R.color.primary))
                })
                tile.addView(TextView(context).apply {
                    text = entry.second; textSize=13f
                    setPadding(0,dp(6),0,0)
                    setTextColor(context.getColor(R.color.text_secondary))
                })
            }
        }
    }
}

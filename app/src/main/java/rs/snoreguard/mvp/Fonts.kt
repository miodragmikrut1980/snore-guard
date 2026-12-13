package rs.snoreguard.mvp

import android.content.Context
import android.graphics.Typeface

/** Nunito weights for views that draw text on a canvas (direction C "Lavanda"). */
object Fonts {
    private val cache = HashMap<Int, Typeface>()

    private fun get(context: Context, id: Int): Typeface =
        cache[id] ?: runCatching { context.resources.getFont(id) }.getOrDefault(Typeface.DEFAULT).also { cache[id] = it }

    fun regular(context: Context) = get(context, R.font.nunito_regular)
    fun semibold(context: Context) = get(context, R.font.nunito_semibold)
    fun bold(context: Context) = get(context, R.font.nunito_bold)
    fun extraBold(context: Context) = get(context, R.font.nunito_extrabold)
}

package rs.snoreguard.mvp

import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import org.json.JSONObject
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object NightReport {
    fun metrics(item: JSONObject, end: Long = item.optLong("end")): NightAnalytics.Result? {
        if (item.optString("detectorVersion") != "breaths_v1") return null
        val start = item.optLong("start")
        if (start <= 0 || end <= start) return null
        return NightAnalytics.calculate(item.optInt("analysedFrames", -1),
            item.optInt("snoreFrames", -1), item.optInt("episodes", -1),
            item.optInt("hopMs"), end - start)
    }
    fun decimal(value: Double): String = String.format(Locale.US, "%.1f", value)

    private fun factorLabels(item: JSONObject): List<String> {
        val tags = item.optJSONArray(NightFactors.FIELD) ?: return emptyList()
        val keys = (0 until tags.length()).map { tags.optString(it) }
        return NightFactors.Factor.values().filter { it.key in keys }.map { it.label }
    }

    private fun snoreSeconds(item: JSONObject): Long = item.optInt("snoreFrames").toLong() * item.optInt("hopMs", 975) / 1_000L

    /**
     * Readable summary for a conversation with a doctor: an overview page of up to 7 nights,
     * then one page per night. Technical counters sit in a small footnote. No audio or notes.
     */
    fun write(output: OutputStream, nights: List<JSONObject>, clips: List<SnoreClip>) {
        require(nights.isNotEmpty())
        val shown = nights.take(7)
        val document = PdfDocument()
        val day = SimpleDateFormat("EEE dd.MM.", Locale.forLanguageTag("sr-RS"))
        val date = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.forLanguageTag("sr-RS"))
        val clock = SimpleDateFormat("HH:mm", Locale.ROOT)
        try {
            var pageNo = 1
            fun newPage(): Pair<PdfDocument.Page, Paint> {
                val page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNo++).create())
                return page to Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 13f }
            }
            // Page 1: overview table.
            run {
                val (page, paint) = newPage(); val canvas = page.canvas
                var y = 50f
                fun text(t: String, size: Float, x: Float = 36f, bold: Boolean = false, grey: Boolean = false) {
                    paint.textSize = size; paint.isFakeBoldText = bold; paint.color = if (grey) Color.DKGRAY else Color.BLACK
                    canvas.drawText(t, x, y, paint)
                }
                text("Izveštaj o hrkanju — za razgovor sa lekarom", 20f, bold = true); y += 20f
                text("Nije medicinski nalaz. Pripremljeno u aplikaciji SnoreGuard, " + date.format(Date()) + ".", 11f, grey = true); y += 30f
                val cols = floatArrayOf(36f, 112f, 190f, 262f, 352f, 410f, 470f)
                val head = listOf("Noć", "Praćeno", "Skor", "Hrkanje", "Vibracije", "Pomoglo", "Faktori")
                head.forEachIndexed { i, h -> text(h, 10.5f, cols[i], bold = true) }
                y += 8f; paint.color = Color.LTGRAY; canvas.drawLine(36f, y, 559f, y, paint); y += 16f
                shown.forEach { item ->
                    val start = item.optLong("start"); val end = item.optLong("end")
                    val result = metrics(item)
                    val score = result?.let { NightCharts.score(it.positivePercent, it.score) }
                    val response = AlertResponseRecord.read(item)
                    val cells = listOf(day.format(Date(start))) + NightSummary.overviewCells((end - start).coerceAtLeast(0L) / 1_000L,
                        score, snoreSeconds(item), result?.positivePercent, item.optInt("alerts"),
                        response?.settled ?: 0, response?.assessed ?: 0, factorLabels(item))
                    cells.forEachIndexed { i, c ->
                        val limit = if (i == cells.lastIndex) 16 else 14
                        text(if (c.length > limit) c.take(limit - 1) + "…" else c, 10.5f, cols[i])
                    }
                    y += 20f
                }
                y += 16f
                listOf("Skor hrkanja (0–100) pokazuje koliki deo noći je telefon čuo hrkanje: udeo noći × 4,",
                    "četvrtina noći ili više = 100. Ne meri jačinu zvuka. 0–5 skoro bez · 6–25 malo · 26–60 umereno · 61–100 mnogo.",
                    "„Pomoglo“: posle koliko vibracija na satu je hrkanje prestalo u roku od 30 s (povezanost u vremenu, ne dokaz uzroka).",
                    "Faktori su oznake koje je korisnik sam uneo. Sledeće strane: po jedna za svaku noć.").forEach { text(it, 9.5f, grey = true); y += 14f }
                document.finishPage(page)
            }
            // One page per night.
            shown.forEach { item ->
                val (page, paint) = newPage(); val canvas = page.canvas
                var y = 50f
                fun line(t: String, size: Float = 12.5f, bold: Boolean = false, grey: Boolean = false) {
                    if (y > 826f) return
                    paint.textSize = size; paint.isFakeBoldText = bold; paint.color = if (grey) Color.DKGRAY else Color.BLACK
                    canvas.drawText(t, 36f, y, paint); y += size + 9f
                }
                val start = item.optLong("start"); val end = item.optLong("end")
                val result = metrics(item)
                val score = result?.let { NightCharts.score(it.positivePercent, it.score) }
                val response = AlertResponseRecord.read(item)
                val monitored = (end - start).coerceAtLeast(0L) / 1_000L
                line("Noć " + date.format(Date(start)) + " – " + clock.format(Date(end)), 18f, bold = true)
                line(NightSummary.headline(score), 15f, bold = true)
                if (score == null) line(NightSummary.missingScore(monitored, result?.coverage))
                else line("Skor hrkanja: $score / 100 · hrkanje u " + decimal(result.positivePercent) + "% analiziranog zvuka")
                // The PDF states facts only; the in-app watch reminder does not belong here.
                NightSummary.sentences(snoreSeconds(item), monitored, item.optInt("alerts"),
                    response?.settled ?: 0, response?.assessed ?: 0, score, null, watchConfirmed = true).forEach { line(it) }
                factorLabels(item).takeIf { it.isNotEmpty() }?.let { line("Označeno te noći: " + it.joinToString(", ")) }
                y += 6f
                NightSummary.vibrationCard(response?.settled ?: 0, response?.assessed ?: 0,
                    response?.series.orEmpty().mapNotNull { s -> s.quietAfterMs?.let { kotlin.math.round(it / 1000.0).toInt() } })
                    ?.let { card -> line(card.title, 13f, bold = true); if (card.detail.isNotEmpty()) line(card.detail) }
                if (item.has(SessionStore.PAUSE_COUNT)) {
                    val pauses = item.optJSONArray(SessionStore.PAUSES)
                    val rows = (0 until (pauses?.length() ?: 0)).mapNotNull { pauses?.optJSONArray(it) }
                    y += 6f
                    line("Tihi razmaci posle hrkanja: " + NightSummary.quietGaps(item.optInt(SessionStore.PAUSE_COUNT), rows.maxOfOrNull { it.optInt(1) }), 13f, bold = true)
                    rows.take(16).chunked(8).forEach { chunk ->
                        line(chunk.joinToString("   ") { clock.format(Date(start + it.optLong(0) * 1000L)) + " (" + it.optInt(1) + " s)" }, 10f)
                    }
                    line("Tišina od 10 s ili duže posle hrkanja; zvučni obrazac, ne merenje disanja.", 10f, grey = true)
                }
                item.optJSONObject("hourly")?.let { histogram ->
                    y += 6f
                    line("Hrkaji po satu", 13f, bold = true)
                    NightHours.labelsForWindow(item.optInt("windowStart",1320).coerceIn(0,1439), item.optInt("windowEnd",480).coerceIn(0,1439))
                        .chunked(6).forEach { group -> line(group.joinToString("    ") { it + "h: " + histogram.optInt(it) }, 11f) }
                }
                val matching = clips.filter { it.recordedAt in start..end }
                if (matching.isNotEmpty()) line("Sačuvanih zvučnih isečaka: " + matching.size + " (nisu priloženi)", 11f)
                y = maxOf(y + 10f, 760f)
                line("Tehnički podaci: analizirano " + (result?.let { decimal(it.analysedHours) + " h, pokrivenost " + decimal(it.coverage * 100) + "%" } ?: "—") +
                    " · prekidi analize: " + (if (item.has("inferenceGaps5s")) item.optInt("inferenceGaps5s").toString() else "—") +
                    " · osetljivost: " + when (item.optString("sensitivity")) { "LOW" -> "niska"; "HIGH" -> "visoka"; "NORMAL" -> "srednja"; else -> "—" } +
                    " · poslato obaveštenja: " + (if (item.has("notifications")) item.optInt("notifications").toString() else "—"), 9f, grey = true)
                line("Nije medicinski uređaj ni nalaz. Poslata obaveštenja ne dokazuju da je sat zavibrirao. Zvuk i beleške nisu u PDF-u.", 9f, grey = true)
                document.finishPage(page)
            }
            document.writeTo(output)
        } finally { document.close() }
    }
}

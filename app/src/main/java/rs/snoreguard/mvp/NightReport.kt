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

    /** One bounded A4 page per finished session; no audio or free-text notes included. */
    fun write(output: OutputStream, nights: List<JSONObject>, clips: List<SnoreClip>) {
        require(nights.isNotEmpty())
        val document = PdfDocument()
        val date = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.forLanguageTag("sr-RS"))
        try {
            nights.take(7).forEachIndexed { index, item ->
                val page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, index + 1).create())
                val canvas = page.canvas
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 13f }
                var y = 46f
                fun line(text: String, size: Float = 13f) {
                    if (y > 826f) return // one page per night; never draw past the paper
                    paint.textSize = size
                    canvas.drawText(text, 36f, y, paint)
                    y += size + 10f
                }
                val start = item.optLong("start")
                val end = item.optLong("end")
                line("SnoreGuard | Izveštaj praćenja", 22f)
                line("Sesija " + (index + 1) + " / " + nights.take(7).size)
                line(date.format(Date(start)) + " – " + date.format(Date(end)))
                line("Trajanje praćenja: " + decimal((end - start).coerceAtLeast(0L) / 3600000.0) + " h")
                line("Detektor: " + if (item.optString("detectorVersion") == "breaths_v1") "breaths_v1" else "starija verzija")
                line("Osetljivost: " + when (item.optString("sensitivity")) { "LOW" -> "niska (samo jasno hrkanje)"; "HIGH" -> "visoka (i tiše hrkanje)"; "NORMAL" -> "srednja"; else -> "nepoznata" })
                line("Prepoznati hrkaji: " + item.optInt("episodes"))
                line("Vibracije poslate na sat: " + item.optInt("alerts") + " | Poslata obaveštenja: " +
                    if (item.has("notifications")) item.optInt("notifications").toString() else "nema podatka")
                val result = metrics(item)
                if (result != null) {
                    line("Analizirani zvuk: " + decimal(result.analysedHours) + " h")
                    line("Pokrivenost analize: " + decimal(result.coverage * 100) + "%")
                    line("Hrkaji po analiziranom satu: " + decimal(result.eventsPerHour))
                    val score = NightCharts.score(result.positivePercent, result.score)
                    line("Skor hrkanja: " + (score?.let { "$it / 100 (" + NightSummary.headline(it) + ")" } ?: "nedovoljno podataka"))
                    line("Hrkanje u " + decimal(result.positivePercent) + "% analiziranog zvuka")
                    line("Skor = udeo noći sa hrkanjem × 4; četvrtina noći = 100. Ne meri jačinu zvuka.", 10f)
                } else line("Normalizovani pokazatelji nisu dostupni.")
                if (item.has("inferenceGaps5s")) line("AI zastoji preko 5 s: " + item.optInt("inferenceGaps5s"))
                if (item.has(SessionStore.PAUSE_COUNT)) {
                    val pauses = item.optJSONArray(SessionStore.PAUSES)
                    val rows = (0 until (pauses?.length() ?: 0)).mapNotNull { pauses?.optJSONArray(it) }
                    val count = item.optInt(SessionStore.PAUSE_COUNT)
                    line("Tihe pauze od 10 s i duže posle hrkanja: " + count +
                        (rows.maxOfOrNull { it.optInt(1) }?.let { " | najduža " + it + " s" } ?: "") +
                        (result?.takeIf { it.analysedHours > 0 }?.let { " | " + decimal(count / it.analysedHours) + " na analizirani sat" } ?: ""))
                    if (rows.isNotEmpty()) {
                        val time = SimpleDateFormat("HH:mm", Locale.ROOT)
                        rows.take(16).chunked(8).forEach { chunk ->
                            line(chunk.joinToString("   ") { time.format(Date(start + it.optLong(0) * 1000L)) + " (" + it.optInt(1) + " s)" }, 10f)
                        }
                    }
                    line("Pauza = tišina posle hrkanja, završena hrkom, uzdahom ili glasnim zvukom.", 10f)
                    line("Akustička procena telefona, nije medicinsko merenje disanja.", 10f)
                }
                val response = AlertResponseRecord.read(item)
                if (response != null) {
                    line("Reakcije u 60 s: procenjene " + response.assessed + ", nepouzdane " + response.inconclusive, 11f)
                    line("Smirilo se " + response.quiet + " | vratilo se " + response.returned + " | nastavilo se " + response.continued, 11f)
                    line("Smirivanje: " + (response.settledPercent?.let { decimal(it) + "%" } ?: "nema procene") +
                        " | Bez povratka 60 s: " + (response.quietPercent?.let { decimal(it) + "%" } ?: "nema procene"), 11f)
                    response.timing?.let { t ->
                        line("Povratak do 10 min: " + t.returns + " | Bez povratka: " + t.noReturn10m +
                            " | Nepotpuno: " + (t.interrupted + t.pending), 11f)
                        line("Prosečna tišina pre povratka: " +
                            (t.meanQuietSeconds?.let { decimal(it) + " s (n=" + t.returns + ")" } ?: "nema podatka"), 11f)
                    }
                    line("Smart: prekinute dodatne serije " + response.smartSuppressed, 11f)
                }
                val matching = clips.filter { it.recordedAt in start..end }
                val review = NightAnalytics.reviews(matching.map { it.label })
                line("Sačuvani WAV isečci: " + matching.size)
                line("Ocene: hrkanje " + review.snore + ", lažni " + review.falseAlarm +
                    ", nejasni " + review.uncertain + ", neocenjeni " + review.unreviewed)
                val histogram = item.optJSONObject("hourly")
                if (histogram != null) {
                    line("Događaji po satu", 15f)
                    val labels = NightHours.labelsForWindow(item.optInt("windowStart",1320).coerceIn(0,1439),
                        item.optInt("windowEnd",480).coerceIn(0,1439))
                    labels.chunked(6).forEach { group ->
                        line(group.joinToString("    ") { it + "h: " + histogram.optInt(it) }, 11f)
                    }
                }
                y += 10f
                line("Indeks = udeo pozitivnih AI prozora, nije intenzitet zvuka.", 11f)
                line("Praćenje nije merenje trajanja sna niti dijagnoza apneje.", 11f)
                line("Poslata obaveštenja ne dokazuju vibraciju sata ni efekat.", 11f)
                line("WAV audio i privatne beleške nisu uključeni u PDF.", 11f)
                document.finishPage(page)
            }
            document.writeTo(output)
        } finally { document.close() }
    }
}

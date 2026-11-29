package rs.snoreguard.mvp

import android.app.Activity
import android.app.AlertDialog
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import java.io.File
import java.util.Locale

/** Dialog owns its playback and releases on close/pause. No playback during monitoring. */
class ClipPlayer(private val activity: Activity, file: File, label: String = "",
                 onReview: (() -> Unit)? = null, onAnalysis: (() -> Unit)? = null) {
    private val handler = Handler(Looper.getMainLooper())
    private var media: MediaPlayer? = null
    private var dialog: AlertDialog? = null
    private val waveform = ClipWaveformView(activity, WaveformPeaks.read(file))
    private val seek = SeekBar(activity)
    private val time = TextView(activity)
    private val play = Button(activity)
    private var dragging = false
    private var closed = false
    private var completed = false
    private val tick = object : Runnable {
        override fun run() {
            val m = media ?: return
            if (closed) return
            try {
                if (!dragging) updatePosition(if (completed) m.duration else m.currentPosition, m.duration)
                play.text = if (m.isPlaying) "Pauza" else if (completed) "Pusti ponovo" else "Pusti"
                handler.postDelayed(this, 120)
            } catch (_: Exception) { close() }
        }
    }
    init {
        val m = MediaPlayer()
        try {
            m.setDataSource(file.absolutePath)
            m.prepare()
            media = m
            seek.max = m.duration.coerceAtLeast(1)
            updatePosition(0, m.duration)
            seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) updatePosition(progress, m.duration)
                }
                override fun onStartTrackingTouch(bar: SeekBar?) { dragging = true }
                override fun onStopTrackingTouch(bar: SeekBar?) {
                    try { completed = false; m.seekTo(seek.progress) } catch (_: Exception) { close() }
                    dragging = false
                }
            })
            play.text = "Pusti"; play.isAllCaps = false
            play.setOnClickListener {
                try {
                    if (m.isPlaying) m.pause() else {
                        if (completed || m.currentPosition >= m.duration - 50) m.seekTo(0)
                        completed = false
                        m.start()
                    }
                } catch (_: Exception) { close() }
            }
            m.setOnCompletionListener { if (!closed) { completed = true; updatePosition(m.duration, m.duration); play.text = "Pusti ponovo" } }
            m.setOnErrorListener { _, _, _ -> close(); true }
            val pad = (16 * activity.resources.displayMetrics.density).toInt()
            val panel = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(pad, pad, pad, pad)
                addView(TextView(activity).apply {
                    text=label; textSize=14f; setTextColor(activity.getColor(R.color.text_secondary))
                })
                val playerCard = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundResource(R.drawable.bg_card)
                    setPadding(pad,pad,pad,pad)
                    addView(TextView(activity).apply {
                        text = "Zvučni zapis"; textSize = 20f
                        setTypeface(typeface, android.graphics.Typeface.BOLD)
                        setTextColor(activity.getColor(R.color.text_primary))
                    })
                    addView(waveform, LinearLayout.LayoutParams(-1, pad * 5).apply { topMargin = pad })
                    seek.progressTintList = android.content.res.ColorStateList.valueOf(activity.getColor(R.color.primary))
                    seek.thumbTintList = seek.progressTintList
                    addView(seek)
                    time.setTextColor(activity.getColor(R.color.text_secondary))
                    time.gravity = android.view.Gravity.END
                    addView(time)
                    addView(play, LinearLayout.LayoutParams(-1,-2).apply { topMargin = pad })
                }
                addView(playerCard, LinearLayout.LayoutParams(-1,-2).apply { topMargin = pad/2; bottomMargin = pad/2 })
                play.setBackgroundResource(R.drawable.bg_primary)
                play.setTextColor(activity.getColor(R.color.button_text))
                listOf("Oceni snimak" to onReview, "AI analiza zvuka" to onAnalysis).forEach { (title, callback) ->
                    if (callback != null) addView(Button(activity).apply {
                        text=title; isAllCaps=false
                        setBackgroundResource(R.drawable.bg_secondary)
                        setTextColor(activity.getColor(R.color.text_primary))
                        setOnClickListener { close(); callback() }
                    },LinearLayout.LayoutParams(-1,-2).apply { topMargin=pad/2 })
                }
            }
            val scroll = android.widget.ScrollView(activity).apply { addView(panel) }
            dialog = AlertDialog.Builder(activity).setTitle("Preslušavanje WAV snimka")
                .setView(scroll).setNegativeButton("Zatvori", null).create()
            dialog?.setOnDismissListener { close() }
            dialog?.show()
            handler.post(tick)
        } catch (e: Exception) { try { m.release() } catch (_: Exception) {}; media = null; throw e }
    }
    private fun updatePosition(pos: Int, duration: Int) {
        seek.progress = pos
        waveform.progress = pos.toFloat() / duration.coerceAtLeast(1)
        time.text = String.format(Locale.US, "%.1f / %.1f s", pos / 1000.0, duration / 1000.0)
    }
    fun close() {
        if (closed) return
        closed = true
        handler.removeCallbacksAndMessages(null)
        val m = media; media = null
        try { m?.release() } catch (_: Exception) {}
        dialog?.dismiss(); dialog = null
    }
}

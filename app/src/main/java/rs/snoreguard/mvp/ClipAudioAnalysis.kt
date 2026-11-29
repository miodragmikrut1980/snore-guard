package rs.snoreguard.mvp

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.log10
import kotlin.math.sqrt

/** Descriptive, offline analysis of an existing clip. Scores are not
 * mutually exclusive probabilities; RMS is digital dBFS, not acoustic dB SPL. */
object ClipAudioAnalysis {
    const val RATE = 16_000
    const val WINDOW = 15_600
    const val HOP = 8_000
    enum class Sound(val display: String, val indices: IntArray) {
        SNORE("Hrkanje", intArrayOf(38)),
        BREATH("Disanje", intArrayOf(36,37,39,40,41)),
        COUGH("Kašalj / grlo", intArrayOf(42,43,44,45)),
        SPEECH("Govor", intArrayOf(0,1,2,3,12,63,65)),
        MUSIC("Muzika", intArrayOf(132)),
        PET("Životinje", intArrayOf(67,68,69,70,76,77,78))
    }
    data class Frame(val atMs: Long, val scores: List<Float>)
    data class Result(val durationMs: Long, val rmsDbfs: Double?, val peakDbfs: Double?,
        val frames: List<Frame>, val peaks: List<Float>, val threshold: Float) {
        val positiveWindows: Int get() = frames.count { it.scores[0] >= threshold }
    }
    fun analyse(samples: ShortArray, threshold: Float, classify: (ShortArray) -> FloatArray,
                keepGoing: () -> Boolean = { true }): Result {
        require(samples.size in WINDOW..RATE*15)
        require(threshold.isFinite() && threshold in 0f..1f)
        var sum = 0.0
        var peak = 0.0
        for (pcm in samples) {
            val v = pcm / 32768.0
            sum += v*v
            peak = maxOf(peak,kotlin.math.abs(v))
        }
        fun db(amplitude: Double) = if (amplitude > 0) 20*log10(amplitude) else null
        val frames = mutableListOf<Frame>()
        var offset = 0
        while (offset + WINDOW <= samples.size) {
            check(keepGoing()) { "Analiza je prekinuta." }
            val scores = classify(samples.copyOfRange(offset,offset+WINDOW))
            require(scores.size == 521)
            val grouped = Sound.values().map { sound ->
                sound.indices.maxOf { i -> scores[i].let { if(it.isFinite()) it.coerceIn(0f,1f) else 0f } }
            }
            frames.add(Frame(offset*1000L/RATE,grouped))
            offset += HOP
        }
        return Result(samples.size*1000L/RATE,db(sqrt(sum/samples.size)),db(peak),frames,
            Sound.values().indices.map { i -> frames.maxOf { it.scores[i] } },threshold)
    }
    fun readWav(file: File): ShortArray {
        require(file.length() in (44L+WINDOW*2L)..(44L+RATE*15L*2L))
        val bytes = file.readBytes()
        require(bytes.size >= 44 && bytes.size % 2 == 0)
        val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(40)
        require(data == bytes.size-44 && data % 2 == 0)
        require(bytes.copyOfRange(0,44).contentEquals(SnoreClipStore.wavHeader(data/2)))
        return ShortArray(data/2).also {
            ByteBuffer.wrap(bytes,44,data).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(it)
        }
    }
}

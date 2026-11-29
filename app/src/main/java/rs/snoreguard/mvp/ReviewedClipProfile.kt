package rs.snoreguard.mvp

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Rebuilds from existing private WAVs and labels at each session start.
 * The three seconds before an alarm are used instead of the post-alarm audio.
 * No cloud, no new audio persistence, and deletion/relabeling takes effect
 * at the next start. The complete ZIP backup already preserves these inputs.
 */
object ReviewedClipProfile {
    fun load(store: SnoreClipStore, classify: (ShortArray) -> FloatArray,
             keepGoing: () -> Boolean): AdaptiveSnoreProfile {
        val examples = ArrayList<AdaptiveSnoreProfile.Example>()
        val clips = store.list()
        // Round-robin across user-confirmed noise sources to avoid one common
        // source occupying every negative example. Unspecified remains usable.
        val groups = clips.filter { it.label == ClipLabel.FALSE_ALARM }
            .groupBy { it.falseSource }.values
        val negatives = (0 until 12).flatMap { index -> groups.mapNotNull { it.getOrNull(index) } }.take(12)
        val selected = clips.filter { it.label == ClipLabel.SNORE }.take(12) + negatives
        for (clip in selected) {
            if (!keepGoing()) break
            val file = store.fileFor(clip.filename) ?: continue
            try {
                val samples = readPreRoll(file) ?: continue
                var best: FloatArray? = null
                var bestScore = 0f
                var offset = 0
                while (offset + YamnetSnoreDetector.SAMPLES <= samples.size && keepGoing()) {
                    val scores = classify(samples.copyOfRange(offset, offset + YamnetSnoreDetector.SAMPLES))
                    val score = scores[YamnetSnoreDetector.SNORE_INDEX]
                    if (score > bestScore && score.isFinite()) {
                        bestScore = score
                        best = scores.copyOf()
                    }
                    offset += SnoreClipStore.SAMPLE_RATE
                }
                best?.let { examples.add(AdaptiveSnoreProfile.Example(it, clip.label == ClipLabel.SNORE)) }
            } catch (e: Exception) {
                android.util.Log.w("SnoreGuard", "Skipping unreadable feedback clip", e)
            }
        }
        return AdaptiveSnoreProfile(examples)
    }

    private fun readPreRoll(file: File): ShortArray? {
        if (file.length() < 44L + SnoreClipCapture.PRE_SAMPLES * 2L) return null
        return file.inputStream().buffered().use { input ->
            val header = ByteArray(44)
            if (!readFully(input, header)) return@use null
            val dataSize = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN).getInt(40)
            if (dataSize < SnoreClipCapture.PRE_SAMPLES * 2 ||
                dataSize.toLong() + 44L != file.length() || dataSize % 2 != 0 ||
                dataSize > SnoreClipStore.SAMPLE_RATE * 15 * 2 ||
                !header.contentEquals(SnoreClipStore.wavHeader(dataSize / 2))) return@use null
            val bytes = ByteArray(SnoreClipCapture.PRE_SAMPLES * 2)
            if (!readFully(input, bytes)) return@use null
            val result = ShortArray(bytes.size / 2)
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(result)
            result
        }
    }
    private fun readFully(input: java.io.InputStream, data: ByteArray): Boolean {
        var offset = 0
        while (offset < data.size) {
            val n = input.read(data, offset, data.size - offset)
            if (n <= 0) return false
            offset += n
        }
        return true
    }
}

package rs.snoreguard.mvp

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId

/** Rebuilds from existing private WAVs and labels at each session start.
 * The three seconds before an alarm are used instead of the post-alarm audio.
 * No cloud, no new audio persistence, and deletion/relabeling takes effect
 * at the next start. The complete ZIP backup already preserves these inputs.
 */
object ReviewedClipProfile {
    data class Sample(val night: String, val example: AdaptiveSnoreProfile.Example)
    data class Dataset(val samples: List<Sample>, val selected: Int, val duplicates: Int,
                       val unreadable: Int)
    fun load(store: SnoreClipStore, classify: (ShortArray) -> FloatArray,
             keepGoing: () -> Boolean): AdaptiveSnoreProfile =
        AdaptiveSnoreProfile(collect(store,classify,keepGoing).samples.map { it.example })

    fun collect(store: SnoreClipStore, classify: (ShortArray) -> FloatArray,
                keepGoing: () -> Boolean): Dataset {
        val candidates = ArrayList<Pair<String,Sample>>()
        val clips = store.list()
        val groups = clips.filter { it.label == ClipLabel.FALSE_ALARM }
            .groupBy { it.falseSource }.values
        val negatives = (0 until 12).flatMap { index -> groups.mapNotNull { it.getOrNull(index) } }.take(12)
        val selected = clips.filter { it.label == ClipLabel.SNORE }.take(12) + negatives
        var unreadable = 0
        val zone = ZoneId.systemDefault()
        for (clip in selected) {
            if (!keepGoing()) break
            val file = store.fileFor(clip.filename)
            if (file == null) { unreadable++; continue }
            try {
                val samples = readPreRoll(file)
                if (samples == null) { unreadable++; continue }
                var best: FloatArray? = null
                var bestScore = Float.NEGATIVE_INFINITY
                var offset = 0
                while (offset + YamnetSnoreDetector.SAMPLES <= samples.size && keepGoing()) {
                    val scores = classify(samples.copyOfRange(offset, offset + YamnetSnoreDetector.SAMPLES))
                    require(scores.size == 521)
                    val score = scores[YamnetSnoreDetector.SNORE_INDEX]
                    // For zero-snore negatives, prefer the strongest identifiable sound
                    // rather than an arbitrary first window (e.g. background noise).
                    val rank = if (score == 0f && clip.label == ClipLabel.FALSE_ALARM)
                        -1f + (scores.maxOrNull() ?: 0f) * 0.5f else score
                    if (rank > bestScore && scores.any { it > 0f } && scores.all { it.isFinite() && it in 0f..1f }) {
                        bestScore = rank
                        best = scores.copyOf()
                    }
                    offset += SnoreClipStore.SAMPLE_RATE
                }
                val vector = best
                if (vector == null) { unreadable++; continue }
                val raw = ByteBuffer.allocate(samples.size*2).order(ByteOrder.LITTLE_ENDIAN)
                samples.forEach { raw.putShort(it) }
                val fingerprint = MessageDigest.getInstance("SHA-256").digest(raw.array())
                    .joinToString("") { "%02x".format(it.toInt() and 255) }
                val local = Instant.ofEpochMilli(clip.recordedAt).atZone(zone)
                val night = if (local.hour < 12) local.toLocalDate().minusDays(1) else local.toLocalDate()
                candidates.add(fingerprint to Sample(night.toString(),
                    AdaptiveSnoreProfile.Example(vector,clip.label == ClipLabel.SNORE)))
            } catch (e: Exception) {
                unreadable++
                android.util.Log.w("SnoreGuard", "Skipping unreadable feedback clip", e)
            }
        }
        // All copies of an identical pre-roll are excluded, including conflicting labels.
        // This also prevents identical audio leaking into another validation fold.
        val unique = candidates.groupBy { it.first }.values.filter { it.size == 1 }.map { it.single().second }
        return Dataset(unique,selected.size,candidates.size-unique.size,unreadable)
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

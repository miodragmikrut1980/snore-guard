package rs.snoreguard.mvp

import kotlin.math.sqrt

/** Conservative local calibration, not retraining YAMNet or clinical validation.
 * One representative vector per reviewed clip; two distinct matching clips
 * are required before adjusting the threshold. Ambiguous evidence falls back.
 */
class AdaptiveSnoreProfile(private val examples: List<Example>) {
    data class Example(val scores: FloatArray, val isSnore: Boolean)
    val sampleCount: Int get() = examples.size

    fun threshold(scores: FloatArray, baseline: Float): Float {
        if (examples.size < 2 || scores.isEmpty() || scores.any { !it.isFinite() }) return baseline
        val positive = secondMatch(scores, true)
        val negative = secondMatch(scores, false)
        return when {
            negative >= 0.92 && negative - positive >= 0.08 ->
                (baseline + 0.12f).coerceAtMost(1f)
            positive >= 0.92 && positive - negative >= 0.08 ->
                (baseline - 0.04f).coerceAtLeast(0.05f)
            else -> baseline
        }
    }

    private fun secondMatch(scores: FloatArray, isSnore: Boolean): Double {
        var first = 0.0
        var second = 0.0
        for (example in examples) {
            if (example.isSnore != isSnore) continue
            val score = similarity(scores, example.scores)
            if (score >= first) { second = first; first = score }
            else if (score > second) second = score
        }
        return second
    }

    private fun similarity(a: FloatArray, b: FloatArray): Double {
        if (a.size != b.size) return 0.0
        var dot = 0.0
        var aa = 0.0
        var bb = 0.0
        for (i in a.indices) {
            val x = a[i].toDouble()
            val y = b[i].toDouble()
            if (!x.isFinite() || !y.isFinite()) return 0.0
            dot += x * y
            aa += x * x
            bb += y * y
        }
        return if (aa <= 0.0 || bb <= 0.0) 0.0 else
            (dot / sqrt(aa * bb)).coerceIn(0.0, 1.0)
    }
}

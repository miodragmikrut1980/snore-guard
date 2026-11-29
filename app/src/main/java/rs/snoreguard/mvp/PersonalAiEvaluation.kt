package rs.snoreguard.mvp

/** Offline leave-one-night-out evaluation of the same pre-roll representative
 * used by the live calibration. Not continuous-audio or clinical accuracy.
 * No parameter tuning on the validation sample; never changes user settings. */
object PersonalAiEvaluation {
    data class Confusion(val tp: Int = 0,val tn: Int = 0,val fp: Int = 0,val fn: Int = 0) {
        val total: Int get() = tp+tn+fp+fn
        val correct: Int get() = tp+tn
        val accuracy: Double? get() = if (total == 0) null else 100.0*correct/total
        val sensitivity: Double? get() = if (tp+fn == 0) null else 100.0*tp/(tp+fn)
        val specificity: Double? get() = if (tn+fp == 0) null else 100.0*tn/(tn+fp)
        fun add(actual: Boolean,predicted: Boolean): Confusion = when {
            actual && predicted -> copy(tp=tp+1)
            !actual && !predicted -> copy(tn=tn+1)
            !actual -> copy(fp=fp+1)
            else -> copy(fn=fn+1)
        }
    }
    data class Result(val baseline: Confusion,val personalized: Confusion,
        val corrected: Int,val worsened: Int,val unchanged: Int,
        val excluded: Int,val evaluatedNights: Int,val totalNights: Int)
    fun evaluate(samples: List<ReviewedClipProfile.Sample>,baseline: Float,
                 snoreIndex: Int = YamnetSnoreDetector.SNORE_INDEX): Result {
        require(baseline.isFinite() && baseline in 0f..1f)
        val valid = samples.filter { sample ->
            val v = sample.example.scores
            snoreIndex in v.indices && v.all { it.isFinite() && it in 0f..1f }
        }
        val groups = valid.groupBy { it.night }
        var before = Confusion()
        var after = Confusion()
        var corrected=0
        var worsened=0
        var unchanged=0
        var evaluatedNights=0
        for ((night,heldOut) in groups) {
            val training = valid.filter { it.night != night }.map { it.example }
            if (training.count { it.isSnore } < 2 || training.count { !it.isSnore } < 2) continue
            val profile = AdaptiveSnoreProfile(training)
            evaluatedNights++
            for (sample in heldOut) {
                val e = sample.example
                val score = e.scores[snoreIndex]
                val original = score >= baseline
                val adjusted = score >= profile.threshold(e.scores,baseline)
                before=before.add(e.isSnore,original)
                after=after.add(e.isSnore,adjusted)
                when {
                    original == adjusted -> unchanged++
                    adjusted == e.isSnore -> corrected++
                    else -> worsened++
                }
            }
        }
        return Result(before,after,corrected,worsened,unchanged,samples.size-before.total,evaluatedNights,groups.size)
    }
}

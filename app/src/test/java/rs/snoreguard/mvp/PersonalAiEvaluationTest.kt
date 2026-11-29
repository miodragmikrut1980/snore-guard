package rs.snoreguard.mvp

import org.junit.Assert.*
import org.junit.Test

class PersonalAiEvaluationTest {
    private fun sample(night: String,snore: Boolean,score: Float,other: Float) =
        ReviewedClipProfile.Sample(night,AdaptiveSnoreProfile.Example(floatArrayOf(score,other),snore))

    @Test fun oppositeSingleExampleVetoesAdaptation() {
        val v=floatArrayOf(.18f,.9f)
        val model=AdaptiveSnoreProfile(listOf(
            AdaptiveSnoreProfile.Example(v,false),AdaptiveSnoreProfile.Example(v,false),
            AdaptiveSnoreProfile.Example(v,true)))
        assertEquals(.10f,model.threshold(v,.10f),.0001f)
    }
    @Test fun sameNightCannotBeUsedAsTraining() {
        val rows=listOf(sample("A",true,.8f,.1f),sample("A",true,.8f,.1f),
            sample("A",false,.18f,.9f),sample("A",false,.18f,.9f))
        val r=PersonalAiEvaluation.evaluate(rows,.10f,0)
        assertEquals(0,r.baseline.total)
        assertEquals(4,r.excluded)
        assertNull(r.personalized.accuracy)
    }
    @Test fun heldOutNightsCompareBothAlgorithmsOnSameSamples() {
        val rows=listOf("A","B","C").flatMap { night ->
            listOf(sample(night,true,.8f,.1f),sample(night,false,.18f,.9f))
        }
        val r=PersonalAiEvaluation.evaluate(rows,.10f,0)
        assertEquals(6,r.baseline.total)
        assertEquals(6,r.personalized.total)
        assertEquals(3,r.evaluatedNights)
        assertEquals(3,r.baseline.fp)
        assertEquals(0,r.personalized.fp)
        assertEquals(3,r.corrected)
        assertEquals(0,r.worsened)
        assertEquals(3,r.unchanged)
    }
    @Test fun newErrorsAreReportedNotHidden() {
        val rows=listOf("A","B","C").flatMap { night ->
            listOf(sample(night,true,.8f,.1f),sample(night,false,.18f,.9f))
        } + sample("D",true,.18f,.9f)
        val r=PersonalAiEvaluation.evaluate(rows,.10f,0)
        assertTrue(r.worsened>0)
        assertEquals(r.personalized.correct-r.baseline.correct,r.corrected-r.worsened)
    }
}

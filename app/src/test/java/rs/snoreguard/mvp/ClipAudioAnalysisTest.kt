package rs.snoreguard.mvp

import org.junit.Assert.*
import org.junit.Test

class ClipAudioAnalysisTest {
    @Test fun scoresRemainIndependentAndWindowsOverlap() {
        val samples = ShortArray(32000) { 16384 }
        val result = ClipAudioAnalysis.analyse(samples,0.1f,{
            FloatArray(521).apply { this[38]=0.2f; this[42]=0.8f; this[2]=0.6f }
        })
        assertEquals(3,result.frames.size)
        assertEquals(3,result.positiveWindows)
        assertEquals(-6.0206,result.rmsDbfs!!,0.001)
        assertEquals(0.8f,result.peaks[2],0.001f)
        assertEquals(0.6f,result.peaks[3],0.001f)
        assertEquals(2000L,result.durationMs)
    }
    @Test fun silenceHasNoFiniteLevelAndNoPositives() {
        val result = ClipAudioAnalysis.analyse(ShortArray(16000),0.07f,{FloatArray(521)})
        assertNull(result.rmsDbfs)
        assertNull(result.peakDbfs)
        assertEquals(0,result.positiveWindows)
    }
    @Test(expected=IllegalStateException::class) fun cancellationStopsInference() {
        ClipAudioAnalysis.analyse(ShortArray(32000),0.1f,{error("Must not classify")},{false})
    }
    @Test fun oldFalseSourcesAreUnspecified() {
        assertEquals(FalseAlarmSource.UNSPECIFIED,FalseAlarmSource.fromStored(null))
    }
}

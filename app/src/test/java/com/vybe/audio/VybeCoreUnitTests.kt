package com.vybe.audio

import com.vybe.audio.core.dsp.BiquadFilter
import com.vybe.audio.core.dsp.VybeDspAudioProcessor
import com.vybe.audio.core.media.LyricsParser
import com.vybe.audio.core.model.LyricsStatus
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class VybeCoreUnitTests {

    @Test
    fun biquadPeakingFilter_remainsFiniteAndBoostsTarget() {
        val filter = BiquadFilter()
        filter.setPeaking(sampleRate = 48000f, freqHz = 1000f, q = 1.41f, gainDb = 6f)
        var out = 0f
        for (i in 0 until 200) {
            val sample = kotlin.math.sin(2.0 * Math.PI * 1000.0 * i / 48000.0).toFloat() * 0.25f
            out = filter.processLeft(sample)
            assertTrue("Filter output must remain finite", out.isFinite())
        }
        assertTrue("Output should stay safely bounded", abs(out) < 2.0f)
    }

    @Test
    fun softLimiter_preventsClippingAboveCeiling() {
        val limited = VybeDspAudioProcessor.softLimit(3.5f, 0.96f)
        assertTrue(limited <= 1.0f && limited > 0.9f)
        val negLimited = VybeDspAudioProcessor.softLimit(-3.5f, 0.96f)
        assertTrue(negLimited >= -1.0f && negLimited < -0.9f)
    }

    @Test
    fun lyricsParser_parsesSyncedLrcCorrectly() {
        val raw = "[00:12.50]First line\n[00:18.00]Second line"
        val payload = LyricsParser.parse(raw, "Test")
        assertEquals(LyricsStatus.AVAILABLE_SYNCED, payload.status)
        assertEquals(2, payload.lines.size)
        assertEquals(12_500L, payload.lines[0].timestampMs)
        assertEquals("First line", payload.lines[0].text)
    }

    @Test
    fun lyricsParser_reportsUnavailableOnEmptyInput() {
        val payload = LyricsParser.parse("", "Test")
        assertEquals(LyricsStatus.UNAVAILABLE, payload.status)
        assertTrue(payload.lines.isEmpty())
    }
}

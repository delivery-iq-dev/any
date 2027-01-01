package com.vybe.audio.core.dsp

import com.vybe.audio.core.model.DelayMode
import com.vybe.audio.core.model.DelaySettings
import kotlin.math.roundToInt

class StereoDelay(sampleRate: Int = 48000) {
    private var sr = sampleRate.coerceAtLeast(8000)
    private var bufL = FloatArray(sr)
    private var bufR = FloatArray(sr)
    private var writeIdx = 0
    private var lpL = 0f
    private var lpR = 0f

    fun reconfigure(sampleRate: Int) {
        sr = sampleRate.coerceAtLeast(8000)
        val size = (sr * 1.2f).roundToInt().coerceAtLeast(1024)
        bufL = FloatArray(size)
        bufR = FloatArray(size)
        writeIdx = 0
        lpL = 0f
        lpR = 0f
    }

    fun processStereo(inL: Float, inR: Float, settings: DelaySettings, out: FloatArray) {
        val baseTimeMs = if (settings.mode == DelayMode.SLAPBACK) settings.delayTimeMs.coerceIn(30f, 140f)
                         else settings.delayTimeMs.coerceIn(20f, 1000f)
        val delaySamples = ((baseTimeMs / 1000f) * sr).roundToInt().coerceIn(1, bufL.size - 1)
        val delaySamplesR = if (settings.mode == DelayMode.STEREO) (delaySamples * 0.75f).roundToInt().coerceAtLeast(1) else delaySamples

        val rIdxL = (writeIdx - delaySamples + bufL.size) % bufL.size
        val rIdxR = (writeIdx - delaySamplesR + bufR.size) % bufR.size
        var dL = bufL[rIdxL]
        var dR = bufR[rIdxR]

        if (settings.mode == DelayMode.TAPE_ECHO) {
            val alpha = 0.25f + settings.tapeTone * 0.55f
            lpL += (dL - lpL) * alpha
            lpR += (dR - lpR) * alpha
            dL = lpL
            dR = lpR
        }

        val fb = if (settings.mode == DelayMode.SLAPBACK) settings.feedback.coerceAtMost(0.25f)
                 else settings.feedback.coerceIn(0f, 0.85f)

        when (settings.mode) {
            DelayMode.PING_PONG -> {
                bufL[writeIdx] = inL + dR * fb
                bufR[writeIdx] = inR + dL * fb
            }
            else -> {
                bufL[writeIdx] = inL + dL * fb
                bufR[writeIdx] = inR + dR * fb
            }
        }
        writeIdx = (writeIdx + 1) % bufL.size

        val wet = settings.wetMix.coerceIn(0f, 1f)
        out[0] = (inL + dL * wet).coerceIn(-1.5f, 1.5f)
        out[1] = (inR + dR * wet).coerceIn(-1.5f, 1.5f)
    }

    fun reset() {
        bufL.fill(0f)
        bufR.fill(0f)
        writeIdx = 0
        lpL = 0f
        lpR = 0f
    }
}

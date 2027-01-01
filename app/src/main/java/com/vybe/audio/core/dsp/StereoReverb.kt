package com.vybe.audio.core.dsp

import com.vybe.audio.core.model.ReverbSettings
import kotlin.math.roundToInt

class StereoReverb(sampleRate: Int = 48000) {
    private var sr = sampleRate.coerceAtLeast(8000)

    private class Comb(size: Int) {
        val buffer = FloatArray(size.coerceAtLeast(16))
        var idx = 0
        var filterStore = 0f
        fun process(input: Float, feedback: Float, damp: Float): Float {
            val out = buffer[idx]
            filterStore = out * (1f - damp) + filterStore * damp
            buffer[idx] = input + filterStore * feedback
            idx = (idx + 1) % buffer.size
            return out
        }
        fun clear() { buffer.fill(0f); idx = 0; filterStore = 0f }
    }

    private class AllPass(size: Int) {
        val buffer = FloatArray(size.coerceAtLeast(8))
        var idx = 0
        fun process(input: Float): Float {
            val bufOut = buffer[idx]
            val out = -input + bufOut
            buffer[idx] = input + bufOut * 0.5f
            idx = (idx + 1) % buffer.size
            return out
        }
        fun clear() { buffer.fill(0f); idx = 0 }
    }

    private var combsL: List<Comb> = emptyList()
    private var combsR: List<Comb> = emptyList()
    private var allPassL: List<AllPass> = emptyList()
    private var allPassR: List<AllPass> = emptyList()
    private var preDelayL = FloatArray(1)
    private var preDelayR = FloatArray(1)
    private var preDelayIdx = 0

    init { reconfigure(sr) }

    fun reconfigure(sampleRate: Int) {
        sr = sampleRate.coerceAtLeast(8000)
        val scale = sr / 44100f
        val combLengths = listOf(1116, 1188, 1277, 1356)
        val allPassLengths = listOf(556, 441)
        combsL = combLengths.map { Comb((it * scale).roundToInt()) }
        combsR = combLengths.map { Comb(((it + 23) * scale).roundToInt()) }
        allPassL = allPassLengths.map { AllPass((it * scale).roundToInt()) }
        allPassR = allPassLengths.map { AllPass(((it + 23) * scale).roundToInt()) }
        val maxPre = (sr * 0.15f).roundToInt().coerceAtLeast(16)
        preDelayL = FloatArray(maxPre)
        preDelayR = FloatArray(maxPre)
        preDelayIdx = 0
    }

    fun processStereo(inL: Float, inR: Float, settings: ReverbSettings, out: FloatArray) {
        val preSamples = ((settings.preDelayMs / 1000f) * sr).roundToInt()
            .coerceIn(1, preDelayL.size - 1)
        val readIdx = (preDelayIdx - preSamples + preDelayL.size) % preDelayL.size
        val dL = preDelayL[readIdx]
        val dR = preDelayR[readIdx]
        preDelayL[preDelayIdx] = inL
        preDelayR[preDelayIdx] = inR
        preDelayIdx = (preDelayIdx + 1) % preDelayL.size

        val monoIn = (dL + dR) * 0.25f
        val feedback = (0.5f + settings.roomSize * 0.36f + settings.decay * 0.12f).coerceIn(0.1f, 0.94f)
        val damp = settings.damping.coerceIn(0f, 0.95f)

        var wetL = 0f
        var wetR = 0f
        for (i in combsL.indices) {
            wetL += combsL[i].process(monoIn, feedback, damp)
            wetR += combsR[i].process(monoIn, feedback, damp)
        }
        for (i in allPassL.indices) {
            wetL = allPassL[i].process(wetL)
            wetR = allPassR[i].process(wetR)
        }
        val wet = settings.wetMix.coerceIn(0f, 1f)
        val dry = 1f - wet * 0.45f
        out[0] = (inL * dry + wetL * wet * 0.45f).coerceIn(-1.5f, 1.5f)
        out[1] = (inR * dry + wetR * wet * 0.45f).coerceIn(-1.5f, 1.5f)
    }

    fun reset() {
        combsL.forEach { it.clear() }
        combsR.forEach { it.clear() }
        allPassL.forEach { it.clear() }
        allPassR.forEach { it.clear() }
        preDelayL.fill(0f)
        preDelayR.fill(0f)
        preDelayIdx = 0
    }
}

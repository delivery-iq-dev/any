package com.vybe.audio.core.dsp

import kotlin.math.*

class BiquadFilter {
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0

    // Per-channel state (stereo)
    private var x1L = 0.0; private var x2L = 0.0; private var y1L = 0.0; private var y2L = 0.0
    private var x1R = 0.0; private var x2R = 0.0; private var y1R = 0.0; private var y2R = 0.0

    fun setPeaking(sampleRate: Float, freqHz: Float, q: Float, gainDb: Float) {
        if (abs(gainDb) < 0.01f) { setBypass(); return }
        val w0 = 2.0 * PI * freqHz.coerceIn(15f, sampleRate * 0.48f) / sampleRate
        val a = 10.0.pow(gainDb / 40.0)
        val alpha = sin(w0) / (2.0 * q.coerceAtLeast(0.1f))
        val cosW0 = cos(w0)
        val a0 = 1.0 + alpha / a
        b0 = (1.0 + alpha * a) / a0
        b1 = (-2.0 * cosW0) / a0
        b2 = (1.0 - alpha * a) / a0
        a1 = (-2.0 * cosW0) / a0
        a2 = (1.0 - alpha / a) / a0
    }

    fun setLowShelf(sampleRate: Float, freqHz: Float, gainDb: Float, slope: Float = 1.0f) {
        if (abs(gainDb) < 0.01f) { setBypass(); return }
        val w0 = 2.0 * PI * freqHz.coerceIn(15f, sampleRate * 0.45f) / sampleRate
        val a = 10.0.pow(gainDb / 40.0)
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = (sinW0 / 2.0) * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
        val a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
        b0 = (a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)) / a0
        b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)) / a0
        b2 = (a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)) / a0
        a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cosW0)) / a0
        a2 = ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0
    }

    fun setHighShelf(sampleRate: Float, freqHz: Float, gainDb: Float, slope: Float = 1.0f) {
        if (abs(gainDb) < 0.01f) { setBypass(); return }
        val w0 = 2.0 * PI * freqHz.coerceIn(50f, sampleRate * 0.48f) / sampleRate
        val a = 10.0.pow(gainDb / 40.0)
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = (sinW0 / 2.0) * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
        val a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
        b0 = (a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)) / a0
        b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)) / a0
        b2 = (a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)) / a0
        a1 = (2.0 * ((a - 1.0) - (a + 1.0) * cosW0)) / a0
        a2 = ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0
    }

    fun setHighPass(sampleRate: Float, freqHz: Float, q: Float = 0.707f) {
        if (freqHz <= 20f) { setBypass(); return }
        val w0 = 2.0 * PI * freqHz.coerceIn(15f, sampleRate * 0.48f) / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q)
        val a0 = 1.0 + alpha
        b0 = ((1.0 + cosW0) / 2.0) / a0
        b1 = (-(1.0 + cosW0)) / a0
        b2 = ((1.0 + cosW0) / 2.0) / a0
        a1 = (-2.0 * cosW0) / a0
        a2 = (1.0 - alpha) / a0
    }

    fun setLowPass(sampleRate: Float, freqHz: Float, q: Float = 0.707f) {
        if (freqHz >= sampleRate * 0.46f) { setBypass(); return }
        val w0 = 2.0 * PI * freqHz.coerceIn(40f, sampleRate * 0.48f) / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q)
        val a0 = 1.0 + alpha
        b0 = ((1.0 - cosW0) / 2.0) / a0
        b1 = (1.0 - cosW0) / a0
        b2 = ((1.0 - cosW0) / 2.0) / a0
        a1 = (-2.0 * cosW0) / a0
        a2 = (1.0 - alpha) / a0
    }

    fun setNotch(sampleRate: Float, freqHz: Float, q: Float = 6.0f) {
        val w0 = 2.0 * PI * freqHz.coerceIn(40f, sampleRate * 0.48f) / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q)
        val a0 = 1.0 + alpha
        b0 = 1.0 / a0
        b1 = (-2.0 * cosW0) / a0
        b2 = 1.0 / a0
        a1 = (-2.0 * cosW0) / a0
        a2 = (1.0 - alpha) / a0
    }

    fun setBypass() {
        b0 = 1.0; b1 = 0.0; b2 = 0.0; a1 = 0.0; a2 = 0.0
    }

    fun processLeft(x: Float): Float {
        val y = b0 * x + b1 * x1L + b2 * x2L - a1 * y1L - a2 * y2L
        x2L = x1L; x1L = x.toDouble()
        y2L = y1L; y1L = if (y.isFinite()) y else 0.0
        return y1L.toFloat()
    }

    fun processRight(x: Float): Float {
        val y = b0 * x + b1 * x1R + b2 * x2R - a1 * y1R - a2 * y2R
        x2R = x1R; x1R = x.toDouble()
        y2R = y1R; y1R = if (y.isFinite()) y else 0.0
        return y1R.toFloat()
    }

    fun reset() {
        x1L = 0.0; x2L = 0.0; y1L = 0.0; y2L = 0.0
        x1R = 0.0; x2R = 0.0; y1R = 0.0; y2R = 0.0
    }
}

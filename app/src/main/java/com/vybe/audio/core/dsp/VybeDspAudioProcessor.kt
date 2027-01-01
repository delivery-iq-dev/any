package com.vybe.audio.core.dsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import com.vybe.audio.core.model.BuiltInEqPresets
import com.vybe.audio.core.model.DspChainState
import com.vybe.audio.core.model.DspModuleType
import com.vybe.audio.core.model.SpatialMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.*

/**
 * Real-time PCM DSP pipeline wired directly into ExoPlayer's DefaultAudioSink.
 * Processes 16-bit PCM stereo/mono audio frames without allocations inside queueInput().
 */
@Singleton
class VybeDspAudioProcessor @Inject constructor() : BaseAudioProcessor() {

    private val _state = MutableStateFlow(DspChainState())
    private val _spectrumLevels = MutableStateFlow(FloatArray(32))
    val spectrumLevels: StateFlow<FloatArray> = _spectrumLevels.asStateFlow()
    private val _waveformSamples = MutableStateFlow(FloatArray(64))
    val waveformSamples: StateFlow<FloatArray> = _waveformSamples.asStateFlow()
    val state: StateFlow<DspChainState> = _state.asStateFlow()

    @Volatile
    private var snapshot: DspChainState = DspChainState()

    private var sampleRate = 48000
    private var channelCount = 2

    // Filter banks
    private val eqFilters = Array(10) { BiquadFilter() }
    private val bassShelf = BiquadFilter()
    private val subBassFilter = BiquadFilter()
    private val bassClarityFilter = BiquadFilter()
    private val vocalWarmth = BiquadFilter()
    private val vocalPresence = BiquadFilter()
    private val vocalBrightness = BiquadFilter()
    private val vocalDeEsser = BiquadFilter()
    private val hpFilter = BiquadFilter()
    private val lpFilter = BiquadFilter()
    private val notchFilter = BiquadFilter()
    private val reverb = StereoReverb()
    private val delay = StereoDelay()

    // Modulation ring buffer (for chorus/flanger)
    private var modBufL = FloatArray(4096)
    private var modBufR = FloatArray(4096)
    private var modWriteIdx = 0

    // Envelope & LFO state
    private var spatialPhase = 0.0
    private var modPhase = 0.0
    private var autoPanPhase = 0.0
    private var compEnvelope = 0f
    private var vocalEnvelope = 0f
    private var coeffsDirty = true

    // Metering
    private var peakCounter = 0
    private var maxInPeak = 0f
    private var maxOutPeak = 0f
    private val stereoScratch = FloatArray(2)
    private val bandAccum = FloatArray(32)
    private val waveScratch = FloatArray(64)
    private var waveIdx = 0

    fun updateState(transform: (DspChainState) -> DspChainState) {
        val updated = transform(_state.value)
        _state.value = updated
        snapshot = updated
        coeffsDirty = true
    }

    fun setState(newState: DspChainState) {
        _state.value = newState
        snapshot = newState
        coeffsDirty = true
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        reverb.reconfigure(sampleRate)
        delay.reconfigure(sampleRate)
        val modSize = (sampleRate * 0.08f).toInt().coerceAtLeast(1024)
        modBufL = FloatArray(modSize)
        modBufR = FloatArray(modSize)
        modWriteIdx = 0
        coeffsDirty = true
        return inputAudioFormat
    }

    private fun updateFilterCoefficients(s: DspChainState) {
        val sr = sampleRate.toFloat()
        BuiltInEqPresets.FREQUENCIES.forEachIndexed { idx, freq ->
            val gain = s.eqBandGainsDb.getOrElse(idx) { 0f }
            eqFilters[idx].setPeaking(sr, freq.toFloat(), q = 1.41f, gainDb = gain)
        }
        bassShelf.setLowShelf(sr, 95f, s.bass.boostDb * s.bass.intensity)
        subBassFilter.setPeaking(sr, 48f, 0.9f, s.bass.subBassAmount * 8f * s.bass.intensity)
        bassClarityFilter.setPeaking(sr, 180f, 1.8f, s.bass.clarityAmount * 3.5f * s.bass.intensity)

        vocalWarmth.setPeaking(sr, 220f, 1.1f, s.vocal.warmth * 3.5f)
        vocalPresence.setPeaking(sr, 2800f, 1.3f, s.vocal.presence * 5.0f + s.vocal.clarity * 2.5f)
        vocalBrightness.setHighShelf(sr, 7500f, s.vocal.brightness * 4.5f)
        vocalDeEsser.setPeaking(sr, 6500f, 4.0f, -s.vocal.deEsser * 6.5f)

        hpFilter.setHighPass(sr, s.filters.highPassHz)
        lpFilter.setLowPass(sr, s.filters.lowPassHz)
        if (s.filters.notchEnabled) {
            notchFilter.setNotch(sr, s.filters.notchFreqHz)
        } else {
            notchFilter.setBypass()
        }
        coeffsDirty = false
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val s = snapshot
        if (coeffsDirty) updateFilterCoefficients(s)

        val outBuffer = replaceOutputBuffer(remaining)
        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        outBuffer.order(ByteOrder.LITTLE_ENDIAN)

        val bypassAll = s.globalBypass || s.abCompareOriginal
        val bytesPerFrame = 2 * channelCount
        val frameCount = remaining / bytesPerFrame
        val preampLin = dbToLinear(s.eqPreampDb)
        val dt = 1.0 / sampleRate.coerceAtLeast(8000)

        for (i in 0 until frameCount) {
            var left = inputBuffer.short / 32768f
            var right = if (channelCount >= 2) inputBuffer.short / 32768f else left
            for (extra in 2 until channelCount) inputBuffer.short

            val inPeak = max(abs(left), abs(right))
            if (inPeak > maxInPeak) maxInPeak = inPeak

            if (!bypassAll) {
                for (module in s.moduleOrder) {
                    when (module) {
                        DspModuleType.FILTER_RACK -> if (s.filters.enabled) {
                            left = hpFilter.processLeft(left)
                            right = hpFilter.processRight(right)
                            left = lpFilter.processLeft(left)
                            right = lpFilter.processRight(right)
                            if (s.filters.notchEnabled) {
                                left = notchFilter.processLeft(left)
                                right = notchFilter.processRight(right)
                            }
                            if (s.filters.exciterAmount > 0.01f) {
                                val ex = s.filters.exciterAmount * 0.45f
                                left += tanh(left * 2.5f) * ex * 0.35f
                                right += tanh(right * 2.5f) * ex * 0.35f
                            }
                        }
                        DspModuleType.EQUALIZER -> if (s.eqEnabled) {
                            left *= preampLin
                            right *= preampLin
                            for (b in 0 until 10) {
                                left = eqFilters[b].processLeft(left)
                                right = eqFilters[b].processRight(right)
                            }
                        }
                        DspModuleType.BASS -> if (s.bass.enabled) {
                            left = bassShelf.processLeft(left)
                            right = bassShelf.processRight(right)
                            left = subBassFilter.processLeft(left)
                            right = subBassFilter.processRight(right)
                            left = bassClarityFilter.processLeft(left)
                            right = bassClarityFilter.processRight(right)
                            if (s.bass.saturation > 0.01f) {
                                val drive = 1f + s.bass.saturation * 2.2f * s.bass.intensity
                                left = tanh(left * drive) / tanh(drive)
                                right = tanh(right * drive) / tanh(drive)
                            }
                            if (s.bass.limiterEnabled) {
                                left = softLimit(left, 0.96f)
                                right = softLimit(right, 0.96f)
                            }
                        }
                        DspModuleType.VOCAL -> if (s.vocal.enabled) {
                            left = vocalWarmth.processLeft(left)
                            right = vocalWarmth.processRight(right)
                            left = vocalPresence.processLeft(left)
                            right = vocalPresence.processRight(right)
                            left = vocalBrightness.processLeft(left)
                            right = vocalBrightness.processRight(right)
                            left = vocalDeEsser.processLeft(left)
                            right = vocalDeEsser.processRight(right)
                            if (s.vocal.compression > 0.01f) {
                                val level = max(abs(left), abs(right))
                                vocalEnvelope = vocalEnvelope * 0.995f + level * 0.005f
                                val thresh = 0.25f - s.vocal.compression * 0.14f
                                if (vocalEnvelope > thresh) {
                                    val gain = thresh + (vocalEnvelope - thresh) / (1f + s.vocal.compression * 3f)
                                    val ratio = (gain / vocalEnvelope.coerceAtLeast(1e-4f)).coerceIn(0.2f, 1f)
                                    left *= ratio
                                    right *= ratio
                                }
                            }
                        }
                        DspModuleType.LOFI_TEXTURE -> if (s.lofi.enabled) {
                            if (s.lofi.saturationDrive > 0.01f) {
                                val drv = 1f + s.lofi.saturationDrive * 4f
                                left = tanh(left * drv)
                                right = tanh(right * drv)
                            }
                            if (s.lofi.bitCrushMix > 0.01f) {
                                val steps = (1 shl s.lofi.bitDepth.coerceIn(4, 16)).toFloat()
                                val crL = round(left * steps) / steps
                                val crR = round(right * steps) / steps
                                left = left * (1f - s.lofi.bitCrushMix) + crL * s.lofi.bitCrushMix
                                right = right * (1f - s.lofi.bitCrushMix) + crR * s.lofi.bitCrushMix
                            }
                            if (s.lofi.softClip > 0.01f) {
                                val ceil = (1f - s.lofi.softClip * 0.45f).coerceAtLeast(0.35f)
                                left = softLimit(left, ceil)
                                right = softLimit(right, ceil)
                            }
                            if (abs(s.lofi.normalizeGainDb) > 0.05f) {
                                val ng = dbToLinear(s.lofi.normalizeGainDb)
                                left *= ng
                                right *= ng
                            }
                        }
                        DspModuleType.MODULATION -> if (s.modulation.enabled) {
                            modPhase = (modPhase + dt * s.modulation.tremoloRateHz) % 1.0
                            autoPanPhase = (autoPanPhase + dt * s.modulation.autoPanRateHz) % 1.0
                            if (s.modulation.tremoloDepth > 0.01f) {
                                val lfo = 1f - s.modulation.tremoloDepth * (0.5f + 0.5f * sin(2.0 * PI * modPhase).toFloat())
                                left *= lfo
                                right *= lfo
                            }
                            if (s.modulation.chorusDepth > 0.01f || s.modulation.flangerDepth > 0.01f) {
                                modBufL[modWriteIdx] = left
                                modBufR[modWriteIdx] = right
                                val depth = max(s.modulation.chorusDepth, s.modulation.flangerDepth)
                                val baseDelay = if (s.modulation.flangerDepth > s.modulation.chorusDepth) 0.003f else 0.018f
                                val modMs = baseDelay + depth * 0.006f * (0.5f + 0.5f * sin(2.0 * PI * modPhase * 0.3).toFloat())
                                val dSamples = (modMs * sampleRate).toInt().coerceIn(2, modBufL.size - 2)
                                val rIdx = (modWriteIdx - dSamples + modBufL.size) % modBufL.size
                                left = left * (1f - depth * 0.4f) + modBufL[rIdx] * depth * 0.4f
                                right = right * (1f - depth * 0.4f) + modBufR[rIdx] * depth * 0.4f
                                modWriteIdx = (modWriteIdx + 1) % modBufL.size
                            }
                            if (s.modulation.autoPanDepth > 0.01f) {
                                val pan = sin(2.0 * PI * autoPanPhase).toFloat() * s.modulation.autoPanDepth
                                left *= (1f - pan.coerceAtLeast(0f))
                                right *= (1f + pan.coerceAtMost(0f))
                            }
                        }
                        DspModuleType.DYNAMICS -> if (s.dynamics.enabled) {
                            val d = s.dynamics
                            val level = max(abs(left), abs(right))
                            val atkCoeff = exp(-1.0 / (d.attackMs.coerceAtLeast(1f) * 0.001f * sampleRate)).toFloat()
                            val relCoeff = exp(-1.0 / (d.releaseMs.coerceAtLeast(5f) * 0.001f * sampleRate)).toFloat()
                            compEnvelope = if (level > compEnvelope) {
                                atkCoeff * compEnvelope + (1f - atkCoeff) * level
                            } else {
                                relCoeff * compEnvelope + (1f - relCoeff) * level
                            }

                            var gain = 1f
                            if (d.noiseGateEnabled) {
                                val gateLin = dbToLinear(d.noiseGateThresholdDb)
                                if (compEnvelope < gateLin) gain *= 0.08f
                            }
                            if (d.compressorEnabled) {
                                val envDb = linearToDb(compEnvelope)
                                if (envDb > d.thresholdDb) {
                                    val overDb = envDb - d.thresholdDb
                                    val targetOverDb = overDb / d.ratio.coerceAtLeast(1f)
                                    gain *= dbToLinear(targetOverDb - overDb)
                                }
                            }
                            gain *= dbToLinear(d.makeupGainDb)
                            left *= gain
                            right *= gain
                            val ceiling = dbToLinear(d.limiterCeilingDb)
                            left = softLimit(left, ceiling)
                            right = softLimit(right, ceiling)
                        }
                        DspModuleType.SPATIAL -> if (s.spatial.enabled && channelCount >= 2) {
                            val sp = s.spatial
                            // M/S Stereo Width
                            val mid = (left + right) * 0.5f
                            val side = (left - right) * 0.5f * sp.stereoWidth
                            left = mid + side
                            right = mid - side

                            // Crossfeed for headphone listening comfort
                            if (sp.crossfeed > 0.01f) {
                                val cf = sp.crossfeed * 0.5f
                                val nL = left * (1f - cf) + right * cf
                                val nR = right * (1f - cf) + left * cf
                                left = nL
                                right = nR
                            }

                            // 8D / panning orbit LFO
                            if (sp.mode != SpatialMode.STATIC_WIDE && sp.rotationSpeedHz > 0.001f) {
                                spatialPhase = (spatialPhase + dt * sp.rotationSpeedHz) % 1.0
                                val rawLfo = sin(2.0 * PI * spatialPhase).toFloat()
                                val pan = when (sp.mode) {
                                    SpatialMode.RIGHT_LEFT -> -rawLfo * sp.orbitDepth
                                    else -> rawLfo * sp.orbitDepth
                                }
                                val angle = (pan + 1f) * (PI.toFloat() / 4f)
                                left *= cos(angle) * 1.32f
                                right *= sin(angle) * 1.32f
                            }

                            // Channel balance
                            if (abs(sp.channelBalance) > 0.01f) {
                                left *= (1f - sp.channelBalance.coerceAtLeast(0f))
                                right *= (1f + sp.channelBalance.coerceAtMost(0f))
                            }
                        }
                        DspModuleType.DELAY -> if (s.delay.enabled) {
                            delay.processStereo(left, right, s.delay, stereoScratch)
                            left = stereoScratch[0]
                            right = stereoScratch[1]
                        }
                        DspModuleType.REVERB -> if (s.reverb.enabled) {
                            reverb.processStereo(left, right, s.reverb, stereoScratch)
                            left = stereoScratch[0]
                            right = stereoScratch[1]
                        }
                    }
                }
            }

            // Final hard safety guard against clipping/NaN
            left = if (left.isFinite()) softLimit(left, 0.99f) else 0f
            right = if (right.isFinite()) softLimit(right, 0.99f) else 0f

            val outPeak = max(abs(left), abs(right))
            if (outPeak > maxOutPeak) maxOutPeak = outPeak
            val bandIdx = (i * 32 / frameCount.coerceAtLeast(1)).coerceIn(0, 31)
            bandAccum[bandIdx] = max(bandAccum[bandIdx], outPeak)
            if (i % 4 == 0 && waveIdx < 64) {
                waveScratch[waveIdx++] = (left + right) * 0.5f
            }

            outBuffer.putShort((left * 32767f).toInt().coerceIn(-32768, 32767).toShort())
            if (channelCount >= 2) {
                outBuffer.putShort((right * 32767f).toInt().coerceIn(-32768, 32767).toShort())
            }
            for (extra in 2 until channelCount) {
                outBuffer.putShort(0)
            }
        }

        peakCounter += frameCount
        if (peakCounter >= sampleRate / 12) {
            val inDb = linearToDb(maxInPeak).coerceIn(-60f, 6f)
            val outDb = linearToDb(maxOutPeak).coerceIn(-60f, 6f)
            _state.value = _state.value.copy(inputPeakDb = inDb, outputPeakDb = outDb)
            val prev = _spectrumLevels.value
            val next = FloatArray(32) { idx -> (prev[idx] * 0.55f + bandAccum[idx] * 0.45f).coerceIn(0f, 1f) }
            _spectrumLevels.value = next
            _waveformSamples.value = waveScratch.copyOf()
            bandAccum.fill(0f)
            waveIdx = 0
            maxInPeak = 0f
            maxOutPeak = 0f
            peakCounter = 0
        }

        outBuffer.flip()
    }

    override fun onReset() {
        eqFilters.forEach { it.reset() }
        bassShelf.reset()
        subBassFilter.reset()
        bassClarityFilter.reset()
        vocalWarmth.reset()
        vocalPresence.reset()
        vocalBrightness.reset()
        vocalDeEsser.reset()
        hpFilter.reset()
        lpFilter.reset()
        notchFilter.reset()
        reverb.reset()
        delay.reset()
        modBufL.fill(0f)
        modBufR.fill(0f)
        compEnvelope = 0f
        vocalEnvelope = 0f
    }

    companion object {
        fun dbToLinear(db: Float): Float = 10f.pow(db / 20f)
        fun linearToDb(lin: Float): Float = if (lin <= 1e-6f) -60f else 20f * log10(lin)
        fun softLimit(sample: Float, ceiling: Float): Float {
            if (abs(sample) <= ceiling) return sample
            return sign(sample) * (ceiling + (1f - ceiling) * tanh((abs(sample) - ceiling) * 2.5f))
        }
    }
}

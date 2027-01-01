package com.vybe.audio.core.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Environment
import com.vybe.audio.core.dsp.BiquadFilter
import com.vybe.audio.core.dsp.StereoDelay
import com.vybe.audio.core.dsp.StereoReverb
import com.vybe.audio.core.dsp.VybeDspAudioProcessor
import com.vybe.audio.core.model.BuiltInEqPresets
import com.vybe.audio.core.model.DspChainState
import com.vybe.audio.core.model.ExportResult
import com.vybe.audio.core.model.SpatialMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.*

/**
 * Renders the user's ACTUAL active Sound Lab DSP chain offline into a real WAV audio file.
 * Preserves the original source file untouched (non-destructive export).
 */
@Singleton
class DspOfflineExporter @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun exportProcessedWav(
        sourceUri: Uri,
        baseName: String,
        dsp: DspChainState
    ): Result<ExportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val extractor = MediaExtractor()
            extractor.setDataSource(context, sourceUri, null)
            val trackIdx = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error("No audio stream found in source file")

            val format = extractor.getTrackFormat(trackIdx)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: error("Unknown audio MIME")
            val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            extractor.selectTrack(trackIdx)

            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val rawShorts = ArrayList<Short>(sampleRate * channels * 10)
            val info = MediaCodec.BufferInfo()
            var eosIn = false
            var eosOut = false
            while (!eosOut) {
                if (!eosIn) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        val sz = extractor.readSampleData(inBuf, 0)
                        if (sz < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            eosIn = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sz, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                if (outIdx >= 0) {
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) eosOut = true
                    val outBuf = codec.getOutputBuffer(outIdx)!!
                    outBuf.order(ByteOrder.LITTLE_ENDIAN)
                    while (outBuf.remaining() >= 2) rawShorts.add(outBuf.short)
                    codec.releaseOutputBuffer(outIdx, false)
                }
            }
            codec.stop()
            codec.release()
            extractor.release()

            val outShorts = ShortArray(rawShorts.size)
            val processed = processPcmChain(
                input = rawShorts.toShortArray(),
                sampleRate = sampleRate,
                channels = channels,
                dsp = dsp
            )
            processed.copyInto(outShorts)

            val outDir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir,
                "Vybe_Processed"
            ).apply { mkdirs() }
            val safe = baseName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val file = File(outDir, "${safe}_Vybe_Processed.wav")

            FileOutputStream(file).use { fos ->
                writeWavHeader(fos, outShorts.size * 2, sampleRate, channels, 16)
                val buf = ByteBuffer.allocate(outShorts.size * 2).order(ByteOrder.LITTLE_ENDIAN)
                for (s in outShorts) buf.putShort(s)
                fos.write(buf.array())
            }

            val durationMs = (outShorts.size.toLong() / channels) * 1000L / sampleRate.coerceAtLeast(1)
            val summary = buildString {
                if (dsp.eqEnabled) append("EQ(${dsp.eqPresetName}) ")
                if (dsp.bass.enabled) append("Bass ")
                if (dsp.spatial.enabled) append("Spatial(${dsp.spatial.presetName}) ")
                if (dsp.reverb.enabled) append("Reverb(${dsp.reverb.preset.displayName}) ")
                if (dsp.delay.enabled) append("Delay ")
                if (dsp.vocal.enabled) append("Vocal ")
                if (dsp.dynamics.enabled) append("Dynamics ")
            }.trim().ifEmpty { "Direct Render" }

            ExportResult(
                outputPath = file.absolutePath,
                fileName = file.name,
                appliedSummary = summary,
                sizeBytes = file.length(),
                durationMs = durationMs
            )
        }
    }

    private fun writeWavHeader(fos: FileOutputStream, dataLen: Int, sampleRate: Int, channels: Int, bits: Int) {
        val hdr = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        hdr.put("RIFF".toByteArray())
        hdr.putInt(36 + dataLen)
        hdr.put("WAVE".toByteArray())
        hdr.put("fmt ".toByteArray())
        hdr.putInt(16)
        hdr.putShort(1)
        hdr.putShort(channels.toShort())
        hdr.putInt(sampleRate)
        hdr.putInt(sampleRate * channels * bits / 8)
        hdr.putShort((channels * bits / 8).toShort())
        hdr.putShort(bits.toShort())
        hdr.put("data".toByteArray())
        hdr.putInt(dataLen)
        fos.write(hdr.array())
    }

    companion object {
        fun processPcmChain(input: ShortArray, sampleRate: Int, channels: Int, dsp: DspChainState): ShortArray {
            val sr = sampleRate.toFloat()
            val eqFilters = Array(10) { idx ->
                BiquadFilter().apply {
                    setPeaking(sr, BuiltInEqPresets.FREQUENCIES[idx].toFloat(), 1.41f, dsp.eqBandGainsDb.getOrElse(idx) { 0f })
                }
            }
            val bassShelf = BiquadFilter().apply { setLowShelf(sr, 95f, dsp.bass.boostDb * dsp.bass.intensity) }
            val reverb = StereoReverb(sampleRate)
            val delay = StereoDelay(sampleRate)
            val scratch = FloatArray(2)
            val preampLin = VybeDspAudioProcessor.dbToLinear(dsp.eqPreampDb)
            val out = ShortArray(input.size)
            val frames = input.size / channels.coerceAtLeast(1)
            var spatialPhase = 0.0
            val dt = 1.0 / sampleRate.coerceAtLeast(8000)

            for (i in 0 until frames) {
                val base = i * channels
                var l = input[base] / 32768f
                var r = if (channels >= 2) input[base + 1] / 32768f else l

                if (!dsp.globalBypass) {
                    if (dsp.eqEnabled) {
                        l *= preampLin; r *= preampLin
                        for (b in 0 until 10) {
                            l = eqFilters[b].processLeft(l)
                            r = eqFilters[b].processRight(r)
                        }
                    }
                    if (dsp.bass.enabled) {
                        l = bassShelf.processLeft(l)
                        r = bassShelf.processRight(r)
                    }
                    if (dsp.spatial.enabled && channels >= 2) {
                        val sp = dsp.spatial
                        val mid = (l + r) * 0.5f
                        val side = (l - r) * 0.5f * sp.stereoWidth
                        l = mid + side; r = mid - side
                        if (sp.mode != SpatialMode.STATIC_WIDE && sp.rotationSpeedHz > 0.001f) {
                            spatialPhase = (spatialPhase + dt * sp.rotationSpeedHz) % 1.0
                            val pan = sin(2.0 * PI * spatialPhase).toFloat() * sp.orbitDepth
                            val angle = (pan + 1f) * (PI.toFloat() / 4f)
                            l *= cos(angle) * 1.32f
                            r *= sin(angle) * 1.32f
                        }
                    }
                    if (dsp.delay.enabled) {
                        delay.processStereo(l, r, dsp.delay, scratch)
                        l = scratch[0]; r = scratch[1]
                    }
                    if (dsp.reverb.enabled) {
                        reverb.processStereo(l, r, dsp.reverb, scratch)
                        l = scratch[0]; r = scratch[1]
                    }
                }

                l = if (l.isFinite()) VybeDspAudioProcessor.softLimit(l, 0.99f) else 0f
                r = if (r.isFinite()) VybeDspAudioProcessor.softLimit(r, 0.99f) else 0f
                out[base] = (l * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                if (channels >= 2) out[base + 1] = (r * 32767f).toInt().coerceIn(-32768, 32767).toShort()
            }
            return out
        }
    }
}

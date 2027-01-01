package com.vybe.audio.core.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Environment
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.min

data class AudioEditParams(
    val sourceUri: Uri,
    val outputName: String,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val gainMultiplier: Float = 1.0f,
    val normalizePeak: Boolean = false
)

/**
 * Non-destructive audio editor: decodes source to PCM, applies trim, fade-in/out, gain & peak
 * normalization, and writes a fresh 16-bit WAV file without touching the original.
 */
@Singleton
class AudioEditorEngine @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun extractWaveformPeaks(uri: Uri, targetBars: Int = 64): List<Float> =
        withContext(Dispatchers.IO) {
            runCatching {
                val extractor = MediaExtractor()
                extractor.setDataSource(context, uri, null)
                val trackIdx = (0 until extractor.trackCount).firstOrNull {
                    extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
                } ?: return@runCatching List(targetBars) { 0.35f }
                extractor.selectTrack(trackIdx)
                val buffer = ByteBuffer.allocate(8192)
                val raw = ArrayList<Float>(512)
                while (raw.size < 2048) {
                    val sz = extractor.readSampleData(buffer, 0)
                    if (sz < 0) break
                    var peak = 0
                    for (i in 0 until min(sz - 1, 256) step 2) {
                        val s = abs(((buffer.get(i + 1).toInt() shl 8) or (buffer.get(i).toInt() and 0xFF)).toShort().toInt())
                        if (s > peak) peak = s
                    }
                    raw.add((peak / 32768f).coerceIn(0.08f, 1f))
                    extractor.advance()
                    extractor.advance()
                }
                extractor.release()
                if (raw.isEmpty()) return@runCatching List(targetBars) { 0.35f }
                val step = raw.size.toFloat() / targetBars
                List(targetBars) { idx ->
                    val start = (idx * step).toInt().coerceIn(0, raw.lastIndex)
                    val end = ((idx + 1) * step).toInt().coerceIn(start + 1, raw.size)
                    raw.subList(start, end).maxOrNull() ?: 0.2f
                }
            }.getOrDefault(List(targetBars) { 0.35f })
        }

    suspend fun exportEditedWav(params: AudioEditParams): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val extractor = MediaExtractor()
                extractor.setDataSource(context, params.sourceUri, null)
                val trackIdx = (0 until extractor.trackCount).firstOrNull {
                    extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
                } ?: error("No audio stream found")

                val format = extractor.getTrackFormat(trackIdx)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: error("Unknown audio MIME")
                val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                extractor.selectTrack(trackIdx)

                val codec = MediaCodec.createDecoderByType(mime)
                codec.configure(format, null, null, 0)
                codec.start()

                val pcmShorts = ArrayList<Short>(sampleRate * channels * 10)
                val info = MediaCodec.BufferInfo()
                var eosIn = false
                var eosOut = false
                val startUs = params.trimStartMs.coerceAtLeast(0L) * 1000L
                val endUs = if (params.trimEndMs > params.trimStartMs) params.trimEndMs * 1000L else Long.MAX_VALUE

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
                        if (info.presentationTimeUs in startUs..endUs) {
                            while (outBuf.remaining() >= 2) {
                                pcmShorts.add(outBuf.short)
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if (info.presentationTimeUs > endUs) break
                    }
                }
                codec.stop()
                codec.release()
                extractor.release()

                val totalSamples = pcmShorts.size
                val fadeInSamples = ((params.fadeInMs / 1000f) * sampleRate * channels).toInt()
                val fadeOutSamples = ((params.fadeOutMs / 1000f) * sampleRate * channels).toInt()
                var maxPeak = 1
                if (params.normalizePeak) {
                    for (s in pcmShorts) {
                        val a = abs(s.toInt())
                        if (a > maxPeak) maxPeak = a
                    }
                }
                val normGain = if (params.normalizePeak) (31500f / maxPeak) else 1f
                val totalGain = params.gainMultiplier * normGain

                val outDir = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir,
                    "VYBE_Edited"
                ).apply { mkdirs() }
                val safeName = params.outputName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val outFile = File(outDir, if (safeName.endsWith(".wav", true)) safeName else "$safeName.wav")

                FileOutputStream(outFile).use { fos ->
                    writeWavHeader(fos, totalSamples * 2, sampleRate, channels, 16)
                    val chunk = ByteBuffer.allocate(8192).order(ByteOrder.LITTLE_ENDIAN)
                    for (i in 0 until totalSamples) {
                        var env = 1f
                        if (fadeInSamples > 0 && i < fadeInSamples) env *= (i.toFloat() / fadeInSamples)
                        if (fadeOutSamples > 0 && i > totalSamples - fadeOutSamples) {
                            env *= ((totalSamples - i).toFloat() / fadeOutSamples).coerceAtLeast(0f)
                        }
                        val v = (pcmShorts[i] * env * totalGain).toInt().coerceIn(-32768, 32767).toShort()
                        chunk.putShort(v)
                        if (!chunk.hasRemaining()) {
                            fos.write(chunk.array(), 0, chunk.position())
                            chunk.clear()
                        }
                    }
                    if (chunk.position() > 0) fos.write(chunk.array(), 0, chunk.position())
                }
                outFile
            }
        }

    private fun writeWavHeader(fos: FileOutputStream, dataLen: Int, sampleRate: Int, channels: Int, bitsPerSample: Int) {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val hdr = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        hdr.put("RIFF".toByteArray())
        hdr.putInt(36 + dataLen)
        hdr.put("WAVE".toByteArray())
        hdr.put("fmt ".toByteArray())
        hdr.putInt(16)
        hdr.putShort(1) // PCM
        hdr.putShort(channels.toShort())
        hdr.putInt(sampleRate)
        hdr.putInt(byteRate)
        hdr.putShort((channels * bitsPerSample / 8).toShort())
        hdr.putShort(bitsPerSample.toShort())
        hdr.put("data".toByteArray())
        hdr.putInt(dataLen)
        fos.write(hdr.array())
    }
}

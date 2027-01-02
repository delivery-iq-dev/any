package com.vybe.audio.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Environment
import android.text.TextPaint
import android.text.TextUtils
import com.vybe.audio.core.model.DspChainState
import com.vybe.audio.core.model.Track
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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class ExportMediaMode(val label: String, val description: String) {
    AUDIO_ONLY(
        label = "Audio Only",
        description = "Export as WAV with active Sound Lab effects"
    ),
    AUDIO_WITH_ARTWORK(
        label = "Audio + Artwork Video",
        description = "Centered artwork over blurred background, title, artist, and audio line"
    ),
    AUDIO_WITH_VIDEO(
        label = "Audio + Source Video",
        description = "Combine linked video with Sound Lab processed audio"
    )
}

data class MediaExportOutcome(
    val outputPath: String,
    val publicUri: Uri?,
    val fileName: String,
    val mimeType: String,
    val formatLabel: String,
    val appliedEffectsSummary: String,
    val sizeBytes: Long,
    val durationMs: Long
)

/**
 * Exports Audio Only (WAV), Audio + Artwork (1080x1920 MP4 with blurred background,
 * centered artwork, title/artist, and reactive audio waveform line), or Audio + Source Video (MP4).
 * Applies real Sound Lab DSP effects whenever any effect is active.
 */
@Singleton
class MediaCanvasExporter @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val VIDEO_W = 720
        private const val VIDEO_H = 1280
        private const val VIDEO_FPS = 15
        private const val VIDEO_BITRATE = 2_400_000
        private const val AUDIO_BITRATE = 192_000

        fun activeEffectsSummary(dsp: DspChainState): String {
            if (dsp.globalBypass) return "Original Audio (Bypassed)"
            return buildString {
                if (dsp.eqEnabled) append("EQ(${dsp.eqPresetName}) ")
                if (dsp.bass.enabled) append("Bass ")
                if (dsp.spatial.enabled) append("Spatial(${dsp.spatial.presetName}) ")
                if (dsp.reverb.enabled) append("Reverb(${dsp.reverb.preset.displayName}) ")
                if (dsp.delay.enabled) append("Delay ")
                if (dsp.vocal.enabled) append("Vocal ")
                if (dsp.dynamics.enabled) append("Dynamics ")
            }.trim().ifEmpty { "Original Audio (No FX)" }
        }

        fun hasActiveEffects(dsp: DspChainState): Boolean {
            if (dsp.globalBypass) return false
            return dsp.eqEnabled || dsp.bass.enabled || dsp.spatial.enabled ||
                dsp.reverb.enabled || dsp.delay.enabled || dsp.vocal.enabled || dsp.dynamics.enabled
        }
    }

    suspend fun exportTrack(
        track: Track,
        mode: ExportMediaMode,
        dsp: DspChainState,
        linkedVideoUri: String?
    ): Result<MediaExportOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val safeBase = track.title.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "Vybe_Track" }
            val hasFx = hasActiveEffects(dsp)
            val fxSummary = activeEffectsSummary(dsp)
            val fxTag = if (hasFx) "_FX" else ""

            val sourceAudioUri = Uri.parse(track.contentUri)
            val decoded = decodeAudioToPcm(sourceAudioUri)
            val processedPcm = if (hasFx) {
                DspOfflineExporter.processPcmChain(
                    input = decoded.pcm,
                    sampleRate = decoded.sampleRate,
                    channels = decoded.channels,
                    dsp = dsp
                )
            } else {
                decoded.pcm
            }
            val durationMs = (processedPcm.size.toLong() / decoded.channels.coerceAtLeast(1)) *
                1000L / decoded.sampleRate.coerceAtLeast(1)

            val outDir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir,
                "Vybe_Exports"
            ).apply { mkdirs() }

            when (mode) {
                ExportMediaMode.AUDIO_ONLY -> {
                    val fileName = "${safeBase}${fxTag}.wav"
                    val outFile = File(outDir, fileName)
                    writeWavFile(outFile, processedPcm, decoded.sampleRate, decoded.channels)
                    val publicUri = MediaFileOperations.saveFileToPublicMedia(
                        context = context,
                        sourceFile = outFile,
                        displayName = fileName,
                        mimeType = "audio/wav",
                        isVideo = false
                    )
                    MediaExportOutcome(
                        outputPath = outFile.absolutePath,
                        publicUri = publicUri,
                        fileName = fileName,
                        mimeType = "audio/wav",
                        formatLabel = "WAV",
                        appliedEffectsSummary = fxSummary,
                        sizeBytes = outFile.length(),
                        durationMs = durationMs
                    )
                }

                ExportMediaMode.AUDIO_WITH_ARTWORK -> {
                    val artUriStr = track.artworkUri ?: error("No artwork is available for this track.")
                    val artwork = loadBitmap(Uri.parse(artUriStr))
                        ?: error("Could not load artwork image for video export.")
                    val fileName = "${safeBase}_Artwork${fxTag}.mp4"
                    val outFile = File(outDir, fileName)
                    try {
                        renderArtworkVideoMp4(
                            outFile = outFile,
                            artwork = artwork,
                            title = track.title,
                            artist = track.artist.ifBlank { "Unknown Artist" },
                            pcm = processedPcm,
                            sampleRate = decoded.sampleRate,
                            channels = decoded.channels,
                            durationMs = durationMs
                        )
                    } finally {
                        artwork.recycle()
                    }
                    val publicUri = MediaFileOperations.saveFileToPublicMedia(
                        context = context,
                        sourceFile = outFile,
                        displayName = fileName,
                        mimeType = "video/mp4",
                        isVideo = true
                    )
                    MediaExportOutcome(
                        outputPath = outFile.absolutePath,
                        publicUri = publicUri,
                        fileName = fileName,
                        mimeType = "video/mp4",
                        formatLabel = "MP4",
                        appliedEffectsSummary = fxSummary,
                        sizeBytes = outFile.length(),
                        durationMs = durationMs
                    )
                }

                ExportMediaMode.AUDIO_WITH_VIDEO -> {
                    if (linkedVideoUri.isNullOrBlank()) {
                        error("No linked video is associated with this track.")
                    }
                    val fileName = "${safeBase}_Video${fxTag}.mp4"
                    val outFile = File(outDir, fileName)
                    muxSourceVideoWithProcessedAudio(
                        videoUri = Uri.parse(linkedVideoUri),
                        outFile = outFile,
                        pcm = processedPcm,
                        sampleRate = decoded.sampleRate,
                        channels = decoded.channels
                    )
                    val publicUri = MediaFileOperations.saveFileToPublicMedia(
                        context = context,
                        sourceFile = outFile,
                        displayName = fileName,
                        mimeType = "video/mp4",
                        isVideo = true
                    )
                    MediaExportOutcome(
                        outputPath = outFile.absolutePath,
                        publicUri = publicUri,
                        fileName = fileName,
                        mimeType = "video/mp4",
                        formatLabel = "MP4",
                        appliedEffectsSummary = fxSummary,
                        sizeBytes = outFile.length(),
                        durationMs = durationMs
                    )
                }
            }
        }
    }

    private data class DecodedPcm(val pcm: ShortArray, val sampleRate: Int, val channels: Int)

    private fun decodeAudioToPcm(sourceUri: Uri): DecodedPcm {
        val extractor = MediaExtractor()
        extractor.setDataSource(context, sourceUri, null)
        val trackIdx = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: error("No audio stream found in source file.")

        val format = extractor.getTrackFormat(trackIdx)
        val mime = format.getString(MediaFormat.KEY_MIME) ?: error("Unsupported audio format.")
        val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
        extractor.selectTrack(trackIdx)

        val codec = MediaCodec.createDecoderByType(mime)
        codec.configure(format, null, null, 0)
        codec.start()

        val rawShorts = ArrayList<Short>(sampleRate * channels * 10)
        val info = MediaCodec.BufferInfo()
        var eosIn = false
        var eosOut = false
        try {
            while (!eosOut) {
                if (!eosIn) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx) ?: continue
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
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        outBuf.order(ByteOrder.LITTLE_ENDIAN)
                        while (outBuf.remaining() >= 2) rawShorts.add(outBuf.short)
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                }
            }
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { extractor.release() }
        }
        return DecodedPcm(rawShorts.toShortArray(), sampleRate, channels)
    }

    private fun writeWavFile(file: File, pcm: ShortArray, sampleRate: Int, channels: Int) {
        val dataLen = pcm.size * 2
        FileOutputStream(file).use { fos ->
            val hdr = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            hdr.put("RIFF".toByteArray())
            hdr.putInt(36 + dataLen)
            hdr.put("WAVE".toByteArray())
            hdr.put("fmt ".toByteArray())
            hdr.putInt(16)
            hdr.putShort(1)
            hdr.putShort(channels.toShort())
            hdr.putInt(sampleRate)
            hdr.putInt(sampleRate * channels * 2)
            hdr.putShort((channels * 2).toShort())
            hdr.putShort(16)
            hdr.put("data".toByteArray())
            hdr.putInt(dataLen)
            fos.write(hdr.array())

            val chunkShorts = 8192
            val byteBuf = ByteBuffer.allocate(chunkShorts * 2).order(ByteOrder.LITTLE_ENDIAN)
            var idx = 0
            while (idx < pcm.size) {
                byteBuf.clear()
                val end = min(idx + chunkShorts, pcm.size)
                for (i in idx until end) byteBuf.putShort(pcm[i])
                fos.write(byteBuf.array(), 0, (end - idx) * 2)
                idx = end
            }
        }
    }

    private fun loadBitmap(uri: Uri): Bitmap? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        }
    }.getOrNull()

    private fun createBlurredBackground(source: Bitmap, outW: Int, outH: Int): Bitmap {
        // Scale down aggressively first, apply box blur, then scale up for a smooth blurry backdrop.
        val smallW = 72
        val smallH = (72 * outH / outW).coerceAtLeast(72)
        val small = Bitmap.createBitmap(smallW, smallH, Bitmap.Config.ARGB_8888)
        val c = Canvas(small)
        val srcRatio = source.width.toFloat() / source.height.coerceAtLeast(1)
        val dstRatio = smallW.toFloat() / smallH
        val srcRect = if (srcRatio > dstRatio) {
            val cropW = (source.height * dstRatio).toInt()
            val x = (source.width - cropW) / 2
            Rect(x, 0, x + cropW, source.height)
        } else {
            val cropH = (source.width / dstRatio).toInt()
            val y = (source.height - cropH) / 2
            Rect(0, y, source.width, y + cropH)
        }
        c.drawBitmap(source, srcRect, Rect(0, 0, smallW, smallH), Paint(Paint.FILTER_BITMAP_FLAG))

        // Fast 3-pass box blur
        val blurred = stackBoxBlur(small, radius = 6, passes = 3)
        small.recycle()

        val full = Bitmap.createScaledBitmap(blurred, outW, outH, true)
        blurred.recycle()

        // Slight dark tint so centered artwork & typography pop cleanly
        val overlay = Canvas(full)
        overlay.drawColor(Color.argb(115, 0, 0, 0))
        return full
    }

    private fun stackBoxBlur(src: Bitmap, radius: Int, passes: Int): Bitmap {
        val w = src.width
        val h = src.height
        val pix = IntArray(w * h)
        val tmp = IntArray(w * h)
        src.getPixels(pix, 0, w, 0, 0, w, h)
        repeat(passes) {
            // Horizontal pass
            for (y in 0 until h) {
                var rSum = 0; var gSum = 0; var bSum = 0
                val row = y * w
                for (x in -radius..radius) {
                    val p = pix[row + x.coerceIn(0, w - 1)]
                    rSum += (p shr 16) and 0xFF
                    gSum += (p shr 8) and 0xFF
                    bSum += p and 0xFF
                }
                val div = radius * 2 + 1
                for (x in 0 until w) {
                    tmp[row + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                    val outP = pix[row + (x - radius).coerceIn(0, w - 1)]
                    val inP = pix[row + (x + radius + 1).coerceIn(0, w - 1)]
                    rSum += ((inP shr 16) and 0xFF) - ((outP shr 16) and 0xFF)
                    gSum += ((inP shr 8) and 0xFF) - ((outP shr 8) and 0xFF)
                    bSum += (inP and 0xFF) - (outP and 0xFF)
                }
            }
            // Vertical pass
            for (x in 0 until w) {
                var rSum = 0; var gSum = 0; var bSum = 0
                for (y in -radius..radius) {
                    val p = tmp[y.coerceIn(0, h - 1) * w + x]
                    rSum += (p shr 16) and 0xFF
                    gSum += (p shr 8) and 0xFF
                    bSum += p and 0xFF
                }
                val div = radius * 2 + 1
                for (y in 0 until h) {
                    pix[y * w + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                    val outP = tmp[(y - radius).coerceIn(0, h - 1) * w + x]
                    val inP = tmp[(y + radius + 1).coerceIn(0, h - 1) * w + x]
                    rSum += ((inP shr 16) and 0xFF) - ((outP shr 16) and 0xFF)
                    gSum += ((inP shr 8) and 0xFF) - ((outP shr 8) and 0xFF)
                    bSum += (inP and 0xFF) - (outP and 0xFF)
                }
            }
        }
        return Bitmap.createBitmap(pix, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun renderBaseCard(
        artwork: Bitmap,
        title: String,
        artist: String
    ): Bitmap {
        val base = createBlurredBackground(artwork, VIDEO_W, VIDEO_H)
        val canvas = Canvas(base)

        // Centered rounded square artwork
        val artSize = (VIDEO_W * 0.68f)
        val artLeft = (VIDEO_W - artSize) / 2f
        val artTop = VIDEO_H * 0.25f
        val artRect = RectF(artLeft, artTop, artLeft + artSize, artTop + artSize)

        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(140, 0, 0, 0)
            setShadowLayer(28f, 0f, 12f, Color.argb(160, 0, 0, 0))
        }
        canvas.drawRoundRect(artRect, 28f, 28f, shadowPaint)

        val clipPath = android.graphics.Path().apply {
            addRoundRect(artRect, 28f, 28f, android.graphics.Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)
        val sRatio = artwork.width.toFloat() / artwork.height.coerceAtLeast(1)
        val srcRect = if (sRatio > 1f) {
            val crop = artwork.height
            val x = (artwork.width - crop) / 2
            Rect(x, 0, x + crop, artwork.height)
        } else {
            val crop = artwork.width
            val y = (artwork.height - crop) / 2
            Rect(0, y, artwork.width, y + crop)
        }
        canvas.drawBitmap(artwork, srcRect, artRect, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        canvas.restore()

        // Title & Artist cleanly below the artwork
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 40f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 225, 225, 225)
            textSize = 27f
            textAlign = Paint.Align.CENTER
        }
        val maxTextW = VIDEO_W * 0.84f
        val safeTitle = TextUtils.ellipsize(title, titlePaint, maxTextW, TextUtils.TruncateAt.END).toString()
        val safeArtist = TextUtils.ellipsize(artist, artistPaint, maxTextW, TextUtils.TruncateAt.END).toString()

        val textY = artRect.bottom + 72f
        canvas.drawText(safeTitle, VIDEO_W / 2f, textY, titlePaint)
        canvas.drawText(safeArtist, VIDEO_W / 2f, textY + 42f, artistPaint)

        return base
    }

    private fun drawAudioLine(canvas: Canvas, amplitudes: FloatArray, progress: Float) {
        val barCount = amplitudes.size
        val lineLeft = VIDEO_W * 0.12f
        val lineRight = VIDEO_W * 0.88f
        val lineW = lineRight - lineLeft
        val centerY = VIDEO_H * 0.78f
        val maxHalfH = 54f
        val step = lineW / barCount.coerceAtLeast(1)
        val barW = max(3f, step * 0.56f)

        val playedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = barW
        }
        val unplayedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(95, 255, 255, 255)
            strokeCap = Paint.Cap.ROUND
            strokeWidth = barW
        }

        for (i in 0 until barCount) {
            val x = lineLeft + i * step + step * 0.5f
            val h = (amplitudes[i] * maxHalfH).coerceAtLeast(5f)
            val paint = if (i.toFloat() / barCount <= progress) playedPaint else unplayedPaint
            canvas.drawLine(x, centerY - h, x, centerY + h, paint)
        }
    }

    private fun computeEnvelope(pcm: ShortArray, sampleRate: Int, channels: Int, frameIdx: Int, bars: Int = 36): FloatArray {
        val samplesPerFrame = (sampleRate * channels) / VIDEO_FPS
        val start = frameIdx * samplesPerFrame
        val out = FloatArray(bars)
        val seg = (samplesPerFrame / bars).coerceAtLeast(1)
        for (b in 0 until bars) {
            var sumSq = 0.0
            val s0 = start + b * seg
            val s1 = min(s0 + seg, pcm.size)
            var count = 0
            var i = s0
            while (i < s1) {
                val v = pcm[i] / 32768.0
                sumSq += v * v
                count++
                i += channels.coerceAtLeast(1)
            }
            val rms = if (count > 0) sqrt(sumSq / count).toFloat() else 0f
            out[b] = (rms * 3.1f).coerceIn(0.08f, 1.0f)
        }
        return out
    }

    private fun renderArtworkVideoMp4(
        outFile: File,
        artwork: Bitmap,
        title: String,
        artist: String,
        pcm: ShortArray,
        sampleRate: Int,
        channels: Int,
        durationMs: Long
    ) {
        val baseCard = renderBaseCard(artwork, title, artist)
        val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, VIDEO_W, VIDEO_H).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, VIDEO_BITRATE)
            setInteger(MediaFormat.KEY_FRAME_RATE, VIDEO_FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
        }

        val videoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        videoEncoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = videoEncoder.createInputSurface()
        videoEncoder.start()

        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false
        var videoTrackIdx = -1
        var audioTrackIdx = -1

        val audioEncoder = createAacEncoder(sampleRate, channels)
        val totalFrames = max(1, ((durationMs / 1000.0) * VIDEO_FPS).toInt())

        val vInfo = MediaCodec.BufferInfo()
        val aInfo = MediaCodec.BufferInfo()
        val frameBitmap = Bitmap.createBitmap(VIDEO_W, VIDEO_H, Bitmap.Config.ARGB_8888)
        val frameCanvas = Canvas(frameBitmap)

        try {
            // 1. Wait for both format outputs before writing samples.
            var videoOutputFormat: MediaFormat? = null
            var audioOutputFormat: MediaFormat? = null
            var frameIdx = 0
            var pcmIdx = 0
            var audioEosSent = false
            var videoEosSent = false
            var videoDone = false
            var audioDone = false

            while (!videoDone || !audioDone) {
                // Feed video frames to surface
                if (!videoEosSent && frameIdx < totalFrames) {
                    val env = computeEnvelope(pcm, sampleRate, channels, frameIdx)
                    val progress = frameIdx.toFloat() / totalFrames.coerceAtLeast(1)
                    frameCanvas.drawBitmap(baseCard, 0f, 0f, null)
                    drawAudioLine(frameCanvas, env, progress)
                    val sCanvas = inputSurface.lockCanvas(null)
                    sCanvas.drawBitmap(frameBitmap, 0f, 0f, null)
                    inputSurface.unlockCanvasAndPost(sCanvas)
                    frameIdx++
                    if (frameIdx >= totalFrames) {
                        videoEncoder.signalEndOfInputStream()
                        videoEosSent = true
                    }
                }

                // Feed audio PCM chunks
                if (!audioEosSent) {
                    val inIdx = audioEncoder.dequeueInputBuffer(5_000)
                    if (inIdx >= 0) {
                        val inBuf = audioEncoder.getInputBuffer(inIdx)!!
                        inBuf.clear()
                        if (pcmIdx >= pcm.size) {
                            audioEncoder.queueInputBuffer(
                                inIdx, 0, 0,
                                (pcmIdx.toLong() / channels) * 1_000_000L / sampleRate,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            audioEosSent = true
                        } else {
                            inBuf.order(ByteOrder.LITTLE_ENDIAN)
                            val maxShorts = min(inBuf.remaining() / 2, pcm.size - pcmIdx)
                            val ptsUs = (pcmIdx.toLong() / channels) * 1_000_000L / sampleRate
                            for (k in 0 until maxShorts) inBuf.putShort(pcm[pcmIdx + k])
                            audioEncoder.queueInputBuffer(inIdx, 0, maxShorts * 2, ptsUs, 0)
                            pcmIdx += maxShorts
                        }
                    }
                }

                // Drain video encoder
                if (!videoDone) {
                    val outIdx = videoEncoder.dequeueOutputBuffer(vInfo, 5_000)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            videoOutputFormat = videoEncoder.outputFormat
                            if (!muxerStarted && audioOutputFormat != null) {
                                videoTrackIdx = muxer.addTrack(videoOutputFormat!!)
                                audioTrackIdx = muxer.addTrack(audioOutputFormat!!)
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val data = videoEncoder.getOutputBuffer(outIdx)
                            if (muxerStarted && data != null && vInfo.size > 0 &&
                                vInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                            ) {
                                data.position(vInfo.offset)
                                data.limit(vInfo.offset + vInfo.size)
                                muxer.writeSampleData(videoTrackIdx, data, vInfo)
                            }
                            videoEncoder.releaseOutputBuffer(outIdx, false)
                            if (vInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) videoDone = true
                        }
                    }
                }

                // Drain audio encoder
                if (!audioDone) {
                    val outIdx = audioEncoder.dequeueOutputBuffer(aInfo, 5_000)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            audioOutputFormat = audioEncoder.outputFormat
                            if (!muxerStarted && videoOutputFormat != null) {
                                videoTrackIdx = muxer.addTrack(videoOutputFormat!!)
                                audioTrackIdx = muxer.addTrack(audioOutputFormat!!)
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val data = audioEncoder.getOutputBuffer(outIdx)
                            if (muxerStarted && data != null && aInfo.size > 0 &&
                                aInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                            ) {
                                data.position(aInfo.offset)
                                data.limit(aInfo.offset + aInfo.size)
                                muxer.writeSampleData(audioTrackIdx, data, aInfo)
                            }
                            audioEncoder.releaseOutputBuffer(outIdx, false)
                            if (aInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) audioDone = true
                        }
                    }
                }
            }
        } finally {
            frameBitmap.recycle()
            baseCard.recycle()
            runCatching { videoEncoder.stop() }
            runCatching { videoEncoder.release() }
            runCatching { inputSurface.release() }
            runCatching { audioEncoder.stop() }
            runCatching { audioEncoder.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private fun muxSourceVideoWithProcessedAudio(
        videoUri: Uri,
        outFile: File,
        pcm: ShortArray,
        sampleRate: Int,
        channels: Int
    ) {
        val videoExtractor = MediaExtractor()
        videoExtractor.setDataSource(context, videoUri, null)
        val srcVideoIdx = (0 until videoExtractor.trackCount).firstOrNull {
            videoExtractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
        } ?: error("No video track found in linked video.")
        val srcVideoFormat = videoExtractor.getTrackFormat(srcVideoIdx)
        videoExtractor.selectTrack(srcVideoIdx)

        val audioEncoder = createAacEncoder(sampleRate, channels)
        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false
        var muxVideoIdx = -1
        var muxAudioIdx = -1

        val aInfo = MediaCodec.BufferInfo()
        val vInfo = MediaCodec.BufferInfo()
        val vBuf = ByteBuffer.allocate(1024 * 1024)
        var pcmIdx = 0
        var audioEosSent = false
        var audioDone = false

        try {
            // Wait for audio encoder output format so both tracks are registered before muxer.start().
            while (!audioDone) {
                if (!audioEosSent) {
                    val inIdx = audioEncoder.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = audioEncoder.getInputBuffer(inIdx)!!
                        inBuf.clear()
                        if (pcmIdx >= pcm.size) {
                            audioEncoder.queueInputBuffer(
                                inIdx, 0, 0,
                                (pcmIdx.toLong() / channels) * 1_000_000L / sampleRate,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            audioEosSent = true
                        } else {
                            inBuf.order(ByteOrder.LITTLE_ENDIAN)
                            val maxShorts = min(inBuf.remaining() / 2, pcm.size - pcmIdx)
                            val ptsUs = (pcmIdx.toLong() / channels) * 1_000_000L / sampleRate
                            for (k in 0 until maxShorts) inBuf.putShort(pcm[pcmIdx + k])
                            audioEncoder.queueInputBuffer(inIdx, 0, maxShorts * 2, ptsUs, 0)
                            pcmIdx += maxShorts
                        }
                    }
                }
                val outIdx = audioEncoder.dequeueOutputBuffer(aInfo, 10_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            muxVideoIdx = muxer.addTrack(srcVideoFormat)
                            muxAudioIdx = muxer.addTrack(audioEncoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                            // Copy source video stream once muxer starts
                            while (true) {
                                vBuf.clear()
                                val sz = videoExtractor.readSampleData(vBuf, 0)
                                if (sz < 0) break
                                vInfo.offset = 0
                                vInfo.size = sz
                                vInfo.presentationTimeUs = videoExtractor.sampleTime
                                vInfo.flags = videoExtractor.sampleFlags
                                muxer.writeSampleData(muxVideoIdx, vBuf, vInfo)
                                videoExtractor.advance()
                            }
                        }
                    }
                    outIdx >= 0 -> {
                        val data = audioEncoder.getOutputBuffer(outIdx)
                        if (muxerStarted && data != null && aInfo.size > 0 &&
                            aInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                        ) {
                            data.position(aInfo.offset)
                            data.limit(aInfo.offset + aInfo.size)
                            muxer.writeSampleData(muxAudioIdx, data, aInfo)
                        }
                        audioEncoder.releaseOutputBuffer(outIdx, false)
                        if (aInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) audioDone = true
                    }
                }
            }
        } finally {
            runCatching { videoExtractor.release() }
            runCatching { audioEncoder.stop() }
            runCatching { audioEncoder.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private fun createAacEncoder(sampleRate: Int, channels: Int): MediaCodec {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, AUDIO_BITRATE)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }
        return MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
            configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            start()
        }
    }
}

package com.vybe.audio.core.media

import com.vybe.audio.core.error.VybeErrorMapper

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import com.vybe.audio.core.model.AudioFormat
import com.vybe.audio.core.model.ExtractionJob
import com.vybe.audio.core.model.ExtractionStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.nio.ByteBuffer
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/**
 * Real device-native video-to-audio stream extractor using Android MediaExtractor + MediaMuxer.
 * Supports full extraction and time-range trimming with progress & cancellation.
 * Note: For transcoding between arbitrary codecs (e.g., Opus -> FLAC), integrate an FFmpeg Kit
 * AAR or Media3 Transformer encoder on top of this interface.
 */
@Singleton
class VideoToAudioExtractor @Inject constructor(
    @ApplicationContext private val context: Context
) {
    data class VideoInfo(
        val fileName: String,
        val durationMs: Long,
        val sizeBytes: Long,
        val audioCodecInfo: String
    )

    fun inspectVideo(uri: Uri): VideoInfo {
        val retriever = MediaMetadataRetriever()
        var durationMs = 0L
        var codecInfo = "Audio track detected"
        var fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "video_${System.currentTimeMillis()}"
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) fileName = c.getString(idx)?.takeIf { it.isNotBlank() } ?: fileName
                }
            }
        }
        var sizeBytes = 0L

        runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                sizeBytes = afd.length.coerceAtLeast(0L)
            }
            retriever.setDataSource(context, uri)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        }
        runCatching { retriever.release() }

        val extractor = MediaExtractor()
        runCatching {
            extractor.setDataSource(context, uri, null)
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    val sr = if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 0
                    val ch = if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 0
                    codecInfo = "$mime · ${sr} Hz · ${ch}ch"
                    break
                }
            }
        }
        runCatching { extractor.release() }

        return VideoInfo(fileName, durationMs, sizeBytes, codecInfo)
    }

    fun extract(job: ExtractionJob, allowOverwrite: Boolean = false): Flow<ExtractionJob> = flow {
        emit(job.copy(status = ExtractionStatus.RUNNING, progress = 0f, errorMessage = null))

        val outDir = File(
            context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir,
            "VYBE_Extracted"
        ).apply { mkdirs() }

        val safeName = job.outputFileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val ext = if (job.outputFormat == AudioFormat.UNKNOWN) "m4a" else job.outputFormat.extension
        val outputFile = File(outDir, if (safeName.endsWith(".$ext", true)) safeName else "$safeName.$ext")

        if (outputFile.exists() && !allowOverwrite) {
            emit(job.copy(status = ExtractionStatus.FAILED, errorMessage = "File already exists. Choose a different filename or confirm overwrite."))
            return@flow
        }

        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null

        try {
            extractor.setDataSource(context, Uri.parse(job.sourceUri), null)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }

            if (audioTrackIndex < 0 || audioFormat == null) {
                emit(job.copy(status = ExtractionStatus.FAILED, errorMessage = "No extractable audio stream found in this video."))
                return@flow
            }

            extractor.selectTrack(audioTrackIndex)
            val startUs = (job.trimStartMs.coerceAtLeast(0L)) * 1000L
            val endUs = if (job.trimEndMs > job.trimStartMs) job.trimEndMs * 1000L else job.durationMs * 1000L
            val spanUs = (endUs - startUs).coerceAtLeast(1L)

            if (startUs > 0L) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            }

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val outTrackIdx = muxer.addTrack(audioFormat)
            muxer.start()

            val buffer = ByteBuffer.allocate(512 * 1024)
            val info = android.media.MediaCodec.BufferInfo()
            var lastProgress = -1f

            while (true) {
                coroutineContext.ensureActive()
                info.offset = 0
                info.size = extractor.readSampleData(buffer, 0)
                if (info.size < 0) break

                val sampleTimeUs = extractor.sampleTime
                if (endUs > 0L && sampleTimeUs > endUs) break

                info.presentationTimeUs = (sampleTimeUs - startUs).coerceAtLeast(0L)
                info.flags = extractor.sampleFlags
                muxer.writeSampleData(outTrackIdx, buffer, info)
                extractor.advance()

                val progress = ((sampleTimeUs - startUs).toFloat() / spanUs.toFloat()).coerceIn(0f, 1f)
                if (progress - lastProgress >= 0.03f) {
                    lastProgress = progress
                    emit(job.copy(status = ExtractionStatus.RUNNING, progress = progress))
                }
            }

            emit(
                job.copy(
                    status = ExtractionStatus.COMPLETED,
                    progress = 1f,
                    outputPath = outputFile.absolutePath
                )
            )
        } catch (ce: CancellationException) {
            runCatching { outputFile.delete() }
            emit(job.copy(status = ExtractionStatus.CANCELLED, errorMessage = "Extraction cancelled."))
            throw ce
        } catch (t: Throwable) {
            runCatching { outputFile.delete() }
            emit(
                job.copy(
                    status = ExtractionStatus.FAILED,
                    errorMessage = VybeErrorMapper.toUserMessage(t, "Could not extract audio from this video. Please try another file.")
                )
            )
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }.flowOn(Dispatchers.IO)
}

package com.vybe.audio.core.error

import android.content.ActivityNotFoundException
import android.database.SQLException
import android.media.MediaCodec
import androidx.media3.common.PlaybackException
import java.io.FileNotFoundException
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeoutException

/**
 * Converts low-level Android, IO, Media3, and database exceptions into
 * clean, user-facing English messages with no raw exception details.
 */
object VybeErrorMapper {

    fun toUserMessage(error: Throwable, fallback: String = "Something went wrong. Please try again."): String {
        if (error is PlaybackException) {
            return fromPlaybackException(error, isVideo = false)
        }

        val raw = error.message.orEmpty().lowercase()

        return when (error) {
            is SecurityException ->
                "Permission denied. Please grant storage or media access in Settings."
            is FileNotFoundException ->
                "The requested file could not be found. It may have been moved or deleted."
            is OutOfMemoryError ->
                "Not enough memory to finish this action. Close unused apps and try again."
            is SocketTimeoutException, is TimeoutException ->
                "The operation timed out. Please try again."
            is ActivityNotFoundException ->
                "No app on your device can open or share this file."
            is SQLException ->
                "Could not save changes to the library database. Please try again."
            is MediaCodec.CodecException ->
                "Your device cannot process this media codec."
            is IOException -> when {
                raw.contains("enospc") || raw.contains("no space") || raw.contains("space left") ->
                    "Not enough storage space on your device."
                raw.contains("eacces") || raw.contains("permission") ->
                    "Permission denied. Please check storage permissions in Settings."
                raw.contains("erofs") || raw.contains("read-only") ->
                    "This storage location is read-only."
                raw.contains("enoent") || raw.contains("no such file") ->
                    "The file could not be found. It may have been moved or deleted."
                else ->
                    "Could not read or write the file. Please check your storage and try again."
            }
            is IllegalArgumentException -> when {
                raw.contains("exists") ->
                    "A file with that name already exists. Please choose another name."
                raw.contains("uri") || raw.contains("path") ->
                    "The selected file path is invalid or inaccessible."
                else -> fallback
            }
            is IllegalStateException -> when {
                raw.contains("muxer") || raw.contains("extractor") ->
                    "This media format could not be processed."
                else -> fallback
            }
            else -> when {
                raw.contains("no space") || raw.contains("enospc") ->
                    "Not enough storage space on your device."
                raw.contains("permission") || raw.contains("eacces") ->
                    "Permission denied. Please grant media access in Settings."
                raw.contains("unsupported") || raw.contains("codec") ->
                    "This media format is not supported by your device."
                else -> fallback
            }
        }
    }

    fun fromPlaybackException(error: PlaybackException, isVideo: Boolean = false): String {
        val label = if (isVideo) "video" else "audio"
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
                "This $label file could not be found. It may have been moved or deleted."
            PlaybackException.ERROR_CODE_IO_NO_PERMISSION ->
                "Permission denied. Please grant media access in Settings."
            PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
                "Unable to read this $label file. Storage may be unavailable."
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ->
                "Your device cannot decode this $label format or resolution."
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ->
                "This $label file is unsupported or corrupted."
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                "Network error while loading the $label. Please check your connection."
            PlaybackException.ERROR_CODE_TIMEOUT ->
                "Playback timed out. Please try again."
            PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ->
                "Audio output failed. Check your speaker or headphone connection."
            PlaybackException.ERROR_CODE_DRM_UNSPECIFIED,
            PlaybackException.ERROR_CODE_DRM_SCHEME_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DRM_PROVISIONING_FAILED,
            PlaybackException.ERROR_CODE_DRM_CONTENT_ERROR,
            PlaybackException.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED,
            PlaybackException.ERROR_CODE_DRM_DISALLOWED_OPERATION ->
                "This $label file is protected and cannot be played."
            else ->
                "Unable to play this $label file. It may be unsupported or corrupted."
        }
    }
}

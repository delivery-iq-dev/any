package com.vybe.audio.core.media

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

object ArtworkStorageHelper {
    fun persistArtworkUri(context: Context, key: String, sourceUriStr: String?): String? {
        if (sourceUriStr.isNullOrBlank()) return null
        if (sourceUriStr.startsWith("file://")) return sourceUriStr
        return runCatching {
            val dir = File(context.filesDir, "artwork").apply { mkdirs() }
            val dest = File(dir, "art_${key}_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(Uri.parse(sourceUriStr))?.use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            Uri.fromFile(dest).toString()
        }.getOrNull()
    }
}

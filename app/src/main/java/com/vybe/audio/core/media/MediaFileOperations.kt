package com.vybe.audio.core.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream

object MediaFileOperations {

    fun deletePhysicalFile(context: Context, contentUriStr: String, filePath: String): Boolean {
        val deletedByMediaStore = runCatching {
            val uri = Uri.parse(contentUriStr)
            context.contentResolver.delete(uri, null, null) > 0
        }.getOrDefault(false)
        if (deletedByMediaStore) return true

        return runCatching {
            val f = File(filePath)
            f.exists() && f.delete()
        }.getOrDefault(false)
    }

    fun renamePhysicalFile(filePath: String, newBaseName: String): Result<File> = runCatching {
        val orig = File(filePath)
        require(orig.exists()) { "Original file not found on device" }
        val ext = orig.extension
        val safe = newBaseName.trim().replace(Regex("[^a-zA-Z0-9._ -]"), "_")
        val target = File(orig.parentFile, if (ext.isNotEmpty()) "$safe.$ext" else safe)
        require(!target.exists()) { "A file named '${target.name}' already exists" }
        check(orig.renameTo(target)) { "Android storage restricted renaming this file" }
        target
    }

    fun shareTrackViaSharesheet(
        context: Context,
        contentUriStr: String?,
        filePath: String,
        mimeType: String = "audio/*",
        displayTitle: String? = null
    ): Boolean {
        // 1. Prefer original content:// URI when available (respects Scoped Storage).
        if (!contentUriStr.isNullOrBlank()) {
            val parsed = runCatching { Uri.parse(contentUriStr) }.getOrNull()
            if (parsed != null && parsed.scheme == "content") {
                if (shareContentUri(context, parsed, mimeType, displayTitle ?: "Audio")) {
                    return true
                }
            }
        }
        // 2. Fallback to FileProvider for app-owned or directly readable files.
        return shareFileViaSharesheet(context, filePath, mimeType)
    }

    fun shareContentUri(
        context: Context,
        uri: Uri,
        mimeType: String = "audio/*",
        title: String = "Media"
    ): Boolean {
        return runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Share $title").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun shareFileViaSharesheet(context: Context, filePath: String, mimeType: String = "audio/*"): Boolean {
        val file = File(filePath)
        if (!file.exists()) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            shareContentUri(context, uri, mimeType, file.name)
        }.getOrDefault(false)
    }

    /**
     * Copies an exported file into the public MediaStore (Music/Vybe or Movies/Vybe)
     * so it shows up immediately in File Manager, Music, and Gallery apps.
     */
    fun saveFileToPublicMedia(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String,
        isVideo: Boolean
    ): Uri? {
        if (!sourceFile.exists()) return null
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val collection = if (isVideo) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                }
                val relativePath = if (isVideo) {
                    "${Environment.DIRECTORY_MOVIES}/Vybe"
                } else {
                    "${Environment.DIRECTORY_MUSIC}/Vybe"
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val itemUri = resolver.insert(collection, values) ?: return null
                resolver.openOutputStream(itemUri)?.use { out ->
                    FileInputStream(sourceFile).use { input -> input.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
                itemUri
            } else {
                val baseDir = Environment.getExternalStoragePublicDirectory(
                    if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_MUSIC
                )
                val targetDir = File(baseDir, "Vybe").apply { mkdirs() }
                val dest = File(targetDir, displayName)
                sourceFile.copyTo(dest, overwrite = true)
                Uri.fromFile(dest)
            }
        }.getOrNull()
    }
}

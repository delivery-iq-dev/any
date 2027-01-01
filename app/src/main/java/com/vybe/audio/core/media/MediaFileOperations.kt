package com.vybe.audio.core.media

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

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

    fun shareFileViaSharesheet(context: Context, filePath: String, mimeType: String = "audio/*"): Boolean {
        val file = File(filePath)
        if (!file.exists()) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Share ${file.name}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }
}

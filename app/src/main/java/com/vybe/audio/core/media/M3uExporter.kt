package com.vybe.audio.core.media

import android.content.Context
import android.os.Environment
import com.vybe.audio.core.model.Track
import java.io.File

object M3uExporter {

    fun formatM3u8(playlistName: String, tracks: List<Track>): String = buildString {
        appendLine("#EXTM3U")
        appendLine("#PLAYLIST:$playlistName")
        for (t in tracks) {
            val secs = (t.durationMs / 1000L).coerceAtLeast(0L)
            appendLine("#EXTINF:$secs,${t.artist} - ${t.title}")
            appendLine(t.filePath)
        }
    }

    fun exportToFile(context: Context, playlistName: String, tracks: List<Track>): Result<File> = runCatching {
        val dir = File(
            context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir,
            "Vybe_Playlists"
        ).apply { mkdirs() }
        val safe = playlistName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "playlist" }
        val file = File(dir, "$safe.m3u8")
        file.writeText(formatM3u8(playlistName, tracks), Charsets.UTF_8)
        file
    }
}

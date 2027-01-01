package com.vybe.audio.core.media

import com.vybe.audio.core.model.DuplicateCategory
import com.vybe.audio.core.model.DuplicateGroup
import com.vybe.audio.core.model.Track
import java.io.File
import java.security.MessageDigest

object DuplicateDetector {

    fun computeSha256(file: File): String {
        if (!file.exists() || !file.canRead()) return ""
        return runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(16 * 1024)
                var read: Int
                while (input.read(buf).also { read = it } != -1) {
                    md.update(buf, 0, read)
                }
            }
            md.digest().joinToString("") { "%02x".format(it) }
        }.getOrDefault("")
    }

    fun detectAll(tracks: List<Track>, hashByTrackId: Map<Long, String> = emptyMap()): List<DuplicateGroup> {
        val groups = mutableListOf<DuplicateGroup>()

        // 1. Exact File Duplicates (by SHA-256 hash when present, else exact path)
        tracks.groupBy { hashByTrackId[it.id]?.takeIf(String::isNotBlank) ?: "" }
            .filter { it.key.isNotBlank() && it.value.size > 1 }
            .forEach { (hash, list) ->
                groups.add(
                    DuplicateGroup(
                        id = "exact_$hash",
                        category = DuplicateCategory.EXACT_FILE,
                        label = "Identical content (${list.size} files)",
                        tracks = list
                    )
                )
            }

        // 2. Metadata Duplicates (title + artist + duration within 2s)
        tracks.groupBy { "${it.title.trim().lowercase()}|${it.artist.trim().lowercase()}|${it.durationMs / 2000L}" }
            .filter { it.value.size > 1 }
            .forEach { (key, list) ->
                groups.add(
                    DuplicateGroup(
                        id = "meta_$key",
                        category = DuplicateCategory.METADATA_DUPLICATE,
                        label = "${list.first().title} — ${list.first().artist}",
                        tracks = list
                    )
                )
            }

        // 3. Similar Audio (same title & duration bucket, different format or bitrate)
        tracks.groupBy { "${it.title.trim().lowercase()}|${it.durationMs / 3000L}" }
            .filter { it.value.size > 1 && it.value.map { t -> t.format }.distinct().size > 1 }
            .forEach { (key, list) ->
                groups.add(
                    DuplicateGroup(
                        id = "similar_$key",
                        category = DuplicateCategory.SIMILAR_AUDIO,
                        label = "${list.first().title} (${list.map { it.format.name }.distinct().joinToString("/")})",
                        tracks = list
                    )
                )
            }

        // 4. Same Filename (potentially different content)
        tracks.groupBy { File(it.filePath).name.lowercase() }
            .filter { it.key.isNotBlank() && it.value.size > 1 }
            .forEach { (name, list) ->
                groups.add(
                    DuplicateGroup(
                        id = "fname_$name",
                        category = DuplicateCategory.SAME_FILENAME,
                        label = name,
                        tracks = list
                    )
                )
            }

        return groups
    }
}

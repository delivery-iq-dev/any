package com.vybe.audio.core.model

enum class DuplicateCategory(val displayName: String, val description: String) {
    EXACT_FILE("Exact File Duplicates", "Identical file contents verified by SHA-256 hash"),
    METADATA_DUPLICATE("Metadata Duplicates", "Highly similar title, artist, and duration"),
    SIMILAR_AUDIO("Similar Audio", "Likely the same recording in different formats or quality"),
    SAME_FILENAME("Same Filename", "Matching filenames with potentially different content")
}

data class DuplicateGroup(
    val id: String,
    val category: DuplicateCategory,
    val label: String,
    val tracks: List<Track>
)

data class VideoItem(
    val id: Long,
    val contentUri: String,
    val filePath: String,
    val fileName: String,
    val title: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val mimeType: String,
    val dateAddedSec: Long,
    val customThumbnailUri: String? = null
) {
    val resolutionLabel: String
        get() = if (width > 0 && height > 0) "${width}x${height}" else "Unknown"
}

data class MediaRelationship(
    val id: Long = 0L,
    val videoId: Long,
    val trackId: Long,
    val sourceFileName: String,
    val outputFileName: String,
    val sourceLocation: String,
    val outputLocation: String,
    val extractionSettings: String,
    val videoDurationMs: Long,
    val audioDurationMs: Long,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class TrackMetadataEdit(
    val trackId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val genre: String,
    val year: Int,
    val trackNumber: Int,
    val discNumber: Int,
    val composer: String,
    val copyright: String,
    val comment: String,
    val bpm: Int,
    val customArtworkUri: String?
)

data class DeleteRequestState(
    val tracks: List<Track> = emptyList(),
    val deleteFromDevice: Boolean = false,
    val reasonLabel: String = ""
)

data class ExportResult(
    val outputPath: String,
    val fileName: String,
    val appliedSummary: String,
    val sizeBytes: Long,
    val durationMs: Long
)

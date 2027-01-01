package com.vybe.audio.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.vybe.audio.core.model.AudioFormat
import com.vybe.audio.core.model.MediaRelationship
import com.vybe.audio.core.model.Track
import com.vybe.audio.core.model.VideoItem

@Entity(
    tableName = "tracks",
    indices = [Index(value = ["filePath"], unique = false), Index(value = ["albumId"]), Index(value = ["artist"])]
)
data class TrackEntity(
    @PrimaryKey val id: Long,
    val contentUri: String,
    val filePath: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val sizeBytes: Long,
    val bitrateKbps: Int,
    val sampleRateHz: Int,
    val formatName: String,
    val artworkUri: String?,
    val folderPath: String,
    val dateAddedSec: Long,
    val playCount: Int = 0,
    val lastPlayedMs: Long = 0L,
    val isFavorite: Boolean = false,
    val isHidden: Boolean = false,
    val trackNumber: Int = 0,
    val year: Int = 0,
    val genre: String = "",
    val sourceType: String = "LOCAL",
    // Extended metadata & identity fields
    val albumArtist: String = "",
    val discNumber: Int = 1,
    val composer: String = "",
    val copyright: String = "",
    val comment: String = "",
    val bpm: Int = 0,
    val contentHash: String = "",
    val customArtworkUri: String? = null,
    val processingStatus: String = "ORIGINAL",
    val originalTrackId: Long? = null
) {
    fun toDomain(): Track = Track(
        id = id,
        contentUri = contentUri,
        filePath = filePath,
        title = title,
        artist = artist,
        album = album,
        albumId = albumId,
        durationMs = durationMs,
        sizeBytes = sizeBytes,
        bitrateKbps = bitrateKbps,
        sampleRateHz = sampleRateHz,
        format = runCatching { AudioFormat.valueOf(formatName) }.getOrDefault(AudioFormat.UNKNOWN),
        artworkUri = customArtworkUri ?: artworkUri,
        folderPath = folderPath,
        dateAddedSec = dateAddedSec,
        playCount = playCount,
        lastPlayedMs = lastPlayedMs,
        isFavorite = isFavorite,
        isHidden = isHidden,
        trackNumber = trackNumber,
        year = year,
        genre = genre,
        sourceType = sourceType
    )

    companion object {
        fun fromDomain(t: Track): TrackEntity = TrackEntity(
            id = t.id,
            contentUri = t.contentUri,
            filePath = t.filePath,
            title = t.title,
            artist = t.artist,
            album = t.album,
            albumId = t.albumId,
            durationMs = t.durationMs,
            sizeBytes = t.sizeBytes,
            bitrateKbps = t.bitrateKbps,
            sampleRateHz = t.sampleRateHz,
            formatName = t.format.name,
            artworkUri = t.artworkUri,
            folderPath = t.folderPath,
            dateAddedSec = t.dateAddedSec,
            playCount = t.playCount,
            lastPlayedMs = t.lastPlayedMs,
            isFavorite = t.isFavorite,
            isHidden = t.isHidden,
            trackNumber = t.trackNumber,
            year = t.year,
            genre = t.genre,
            sourceType = t.sourceType
        )
    }
}

@Entity(tableName = "albums")
data class AlbumEntity(
    @PrimaryKey val id: Long,
    val title: String,
    val albumArtist: String,
    val genre: String = "",
    val year: Int = 0,
    val artworkUri: String? = null,
    val customArtworkUri: String? = null,
    val isCustom: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "artists")
data class ArtistEntity(
    @PrimaryKey val name: String,
    val bio: String = "",
    val customImageUri: String? = null,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "videos")
data class VideoEntity(
    @PrimaryKey val id: Long,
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
    fun toDomain(): VideoItem = VideoItem(
        id = id,
        contentUri = contentUri,
        filePath = filePath,
        fileName = fileName,
        title = title,
        durationMs = durationMs,
        width = width,
        height = height,
        sizeBytes = sizeBytes,
        mimeType = mimeType,
        dateAddedSec = dateAddedSec,
        customThumbnailUri = customThumbnailUri
    )
}

@Entity(tableName = "media_relationships", indices = [Index("videoId"), Index("trackId")])
data class MediaRelationshipEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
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
) {
    fun toDomain(): MediaRelationship = MediaRelationship(
        id = id,
        videoId = videoId,
        trackId = trackId,
        sourceFileName = sourceFileName,
        outputFileName = outputFileName,
        sourceLocation = sourceLocation,
        outputLocation = outputLocation,
        extractionSettings = extractionSettings,
        videoDurationMs = videoDurationMs,
        audioDurationMs = audioDurationMs,
        createdAtMs = createdAtMs
    )
}

@Entity(tableName = "edit_history")
data class EditHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val trackId: Long,
    val action: String,
    val details: String,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "exported_media")
data class ExportedMediaEntity(
    @PrimaryKey val outputPath: String,
    val originalTrackId: Long,
    val fileName: String,
    val format: String,
    val appliedEffectsSummary: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String = "",
    val artworkUri: String? = null,
    val isSmart: Boolean = false,
    val smartRule: String? = null,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "playlist_tracks", primaryKeys = ["playlistId", "trackId"])
data class PlaylistTrackCrossRef(
    val playlistId: Long,
    val trackId: Long,
    val position: Int = 0
)

@Entity(tableName = "excluded_folders")
data class ExcludedFolderEntity(
    @PrimaryKey val folderPath: String,
    val addedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "eq_presets")
data class EqPresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val gainsCsv: String,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "lyrics_cache")
data class LyricsCacheEntity(
    @PrimaryKey val trackId: Long,
    val rawLyrics: String,
    val source: String,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "managed_files")
data class ManagedFileEntity(
    @PrimaryKey val path: String,
    val displayName: String,
    val category: String,
    val format: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val createdAtMs: Long = System.currentTimeMillis()
)

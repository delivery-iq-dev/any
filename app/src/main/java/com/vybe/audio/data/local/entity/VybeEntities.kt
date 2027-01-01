package com.vybe.audio.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.vybe.audio.core.model.AudioFormat
import com.vybe.audio.core.model.Track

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
    val sourceType: String = "LOCAL"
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
        artworkUri = artworkUri,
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
    val category: String, // EXTRACTED, CONVERTED, EDITED, DOWNLOADED
    val format: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val createdAtMs: Long = System.currentTimeMillis()
)

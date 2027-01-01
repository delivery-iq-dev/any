package com.vybe.audio.data.local.dao

import androidx.room.*
import com.vybe.audio.data.local.entity.*
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks WHERE isHidden = 0 ORDER BY title COLLATE NOCASE ASC")
    fun observeVisibleTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE isHidden = 0 AND isFavorite = 1 ORDER BY title COLLATE NOCASE ASC")
    fun observeFavorites(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE isHidden = 0 ORDER BY dateAddedSec DESC LIMIT :limit")
    fun observeRecentlyAdded(limit: Int = 30): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE isHidden = 0 AND lastPlayedMs > 0 ORDER BY lastPlayedMs DESC LIMIT :limit")
    fun observeRecentlyPlayed(limit: Int = 25): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE isHidden = 0 AND playCount > 0 ORDER BY playCount DESC LIMIT :limit")
    fun observeMostPlayed(limit: Int = 25): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE isHidden = 0 AND (title LIKE '%' || :q || '%' OR artist LIKE '%' || :q || '%' OR album LIKE '%' || :q || '%') ORDER BY title COLLATE NOCASE ASC")
    fun searchTracks(q: String): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks")
    suspend fun getAllOnce(): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TrackEntity?

    @Upsert
    suspend fun upsertAll(tracks: List<TrackEntity>)

    @Upsert
    suspend fun upsert(track: TrackEntity)

    @Query("DELETE FROM tracks WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("UPDATE tracks SET isFavorite = :favorite WHERE id = :trackId")
    suspend fun setFavorite(trackId: Long, favorite: Boolean)

    @Query("UPDATE tracks SET isHidden = :hidden WHERE id = :trackId")
    suspend fun setHidden(trackId: Long, hidden: Boolean)

    @Query("UPDATE tracks SET playCount = playCount + 1, lastPlayedMs = :timestampMs WHERE id = :trackId")
    suspend fun recordPlay(trackId: Long, timestampMs: Long)

    @Query("UPDATE tracks SET title = :title, artist = :artist, album = :album, albumArtist = :albumArtist, genre = :genre, year = :year, trackNumber = :trackNumber, discNumber = :discNumber, composer = :composer, copyright = :copyright, comment = :comment, bpm = :bpm, customArtworkUri = :customArtworkUri WHERE id = :trackId")
    suspend fun updateMetadata(trackId: Long, title: String, artist: String, album: String, albumArtist: String, genre: String, year: Int, trackNumber: Int, discNumber: Int, composer: String, copyright: String, comment: String, bpm: Int, customArtworkUri: String?)

    @Query("UPDATE tracks SET artist = :newArtist WHERE artist = :oldArtist")
    suspend fun renameArtistEverywhere(oldArtist: String, newArtist: String)

    @Query("UPDATE tracks SET albumId = :targetAlbumId, album = :targetAlbumTitle WHERE id IN (:trackIds)")
    suspend fun moveTracksToAlbum(trackIds: List<Long>, targetAlbumId: Long, targetAlbumTitle: String)

    @Query("UPDATE tracks SET genre = :genre WHERE id IN (:trackIds)")
    suspend fun batchUpdateGenre(trackIds: List<Long>, genre: String)

    @Query("UPDATE tracks SET artist = :artist WHERE id IN (:trackIds)")
    suspend fun batchUpdateArtist(trackIds: List<Long>, artist: String)

    @Query("UPDATE tracks SET customArtworkUri = :artworkUri WHERE id IN (:trackIds)")
    suspend fun batchUpdateArtwork(trackIds: List<Long>, artworkUri: String?)

    @Query("UPDATE tracks SET contentHash = :hash WHERE id = :trackId")
    suspend fun updateContentHash(trackId: Long, hash: String)

    @Query("UPDATE tracks SET filePath = :newPath, contentUri = :newUri WHERE id = :trackId")
    suspend fun updateFilePath(trackId: Long, newPath: String, newUri: String)
}

@Dao
interface MediaManagementDao {
    @Query("SELECT * FROM albums ORDER BY title COLLATE NOCASE ASC")
    fun observeAlbums(): Flow<List<AlbumEntity>>

    @Upsert
    suspend fun upsertAlbum(album: AlbumEntity)

    @Query("DELETE FROM albums WHERE id = :albumId")
    suspend fun deleteAlbum(albumId: Long)

    @Query("SELECT * FROM artists ORDER BY name COLLATE NOCASE ASC")
    fun observeArtists(): Flow<List<ArtistEntity>>

    @Upsert
    suspend fun upsertArtist(artist: ArtistEntity)

    @Query("DELETE FROM artists WHERE name = :name")
    suspend fun deleteArtist(name: String)

    @Query("SELECT * FROM videos ORDER BY dateAddedSec DESC")
    fun observeVideos(): Flow<List<VideoEntity>>

    @Query("SELECT * FROM videos WHERE id = :id LIMIT 1")
    suspend fun getVideoById(id: Long): VideoEntity?

    @Upsert
    suspend fun upsertVideos(videos: List<VideoEntity>)

    @Query("DELETE FROM videos WHERE id = :id")
    suspend fun deleteVideoById(id: Long)

    @Query("SELECT * FROM media_relationships ORDER BY createdAtMs DESC")
    fun observeRelationships(): Flow<List<MediaRelationshipEntity>>

    @Query("SELECT * FROM media_relationships WHERE videoId = :videoId LIMIT 1")
    suspend fun getRelationshipForVideo(videoId: Long): MediaRelationshipEntity?

    @Query("SELECT * FROM media_relationships WHERE trackId = :trackId LIMIT 1")
    suspend fun getRelationshipForTrack(trackId: Long): MediaRelationshipEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRelationship(rel: MediaRelationshipEntity): Long

    @Query("DELETE FROM media_relationships WHERE id = :id")
    suspend fun deleteRelationship(id: Long)

    @Query("SELECT * FROM edit_history WHERE trackId = :trackId ORDER BY timestampMs DESC")
    fun observeEditHistory(trackId: Long): Flow<List<EditHistoryEntity>>

    @Insert
    suspend fun addEditHistory(entry: EditHistoryEntity)

    @Query("SELECT * FROM exported_media ORDER BY createdAtMs DESC")
    fun observeExportedMedia(): Flow<List<ExportedMediaEntity>>

    @Upsert
    suspend fun upsertExportedMedia(entity: ExportedMediaEntity)

    @Query("DELETE FROM exported_media WHERE outputPath = :path")
    suspend fun deleteExportedMedia(path: String)
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY isSmart DESC, createdAtMs DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Delete
    suspend fun deletePlaylist(playlist: PlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addTrackToPlaylist(ref: PlaylistTrackCrossRef)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long)

    @Query("SELECT t.* FROM tracks t INNER JOIN playlist_tracks pt ON pt.trackId = t.id WHERE pt.playlistId = :playlistId AND t.isHidden = 0 ORDER BY pt.position ASC")
    fun observeTracksForPlaylist(playlistId: Long): Flow<List<TrackEntity>>
}

@Dao
interface StudioDao {
    @Query("SELECT * FROM excluded_folders ORDER BY folderPath ASC")
    fun observeExcludedFolders(): Flow<List<ExcludedFolderEntity>>

    @Query("SELECT folderPath FROM excluded_folders")
    suspend fun getExcludedFolderPaths(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun excludeFolder(entity: ExcludedFolderEntity)

    @Query("DELETE FROM excluded_folders WHERE folderPath = :path")
    suspend fun includeFolder(path: String)

    @Query("SELECT * FROM eq_presets ORDER BY updatedAtMs DESC")
    fun observeCustomEqPresets(): Flow<List<EqPresetEntity>>

    @Upsert
    suspend fun upsertEqPreset(preset: EqPresetEntity)

    @Query("DELETE FROM eq_presets WHERE id = :id")
    suspend fun deleteEqPreset(id: String)

    @Query("SELECT * FROM lyrics_cache WHERE trackId = :trackId LIMIT 1")
    suspend fun getLyrics(trackId: Long): LyricsCacheEntity?

    @Upsert
    suspend fun saveLyrics(entity: LyricsCacheEntity)

    @Query("SELECT * FROM managed_files ORDER BY createdAtMs DESC")
    fun observeManagedFiles(): Flow<List<ManagedFileEntity>>

    @Upsert
    suspend fun upsertManagedFile(entity: ManagedFileEntity)

    @Query("DELETE FROM managed_files WHERE path = :path")
    suspend fun deleteManagedFile(path: String)
}

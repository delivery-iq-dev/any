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

    @Query("DELETE FROM tracks WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("UPDATE tracks SET isFavorite = :favorite WHERE id = :trackId")
    suspend fun setFavorite(trackId: Long, favorite: Boolean)

    @Query("UPDATE tracks SET isHidden = :hidden WHERE id = :trackId")
    suspend fun setHidden(trackId: Long, hidden: Boolean)

    @Query("UPDATE tracks SET playCount = playCount + 1, lastPlayedMs = :timestampMs WHERE id = :trackId")
    suspend fun recordPlay(trackId: Long, timestampMs: Long)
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

    @Query("
        SELECT t.* FROM tracks t INNER JOIN playlist_tracks pt ON pt.trackId = t.id WHERE pt.playlistId = :playlistId AND t.isHidden = 0 ORDER BY pt.position ASC")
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

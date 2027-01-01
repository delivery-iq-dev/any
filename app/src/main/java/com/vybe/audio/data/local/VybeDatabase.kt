package com.vybe.audio.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.vybe.audio.data.local.dao.MediaManagementDao
import com.vybe.audio.data.local.dao.PlaylistDao
import com.vybe.audio.data.local.dao.StudioDao
import com.vybe.audio.data.local.dao.TrackDao
import com.vybe.audio.data.local.entity.*

@Database(
    entities = [
        TrackEntity::class,
        AlbumEntity::class,
        ArtistEntity::class,
        VideoEntity::class,
        MediaRelationshipEntity::class,
        EditHistoryEntity::class,
        ExportedMediaEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        ExcludedFolderEntity::class,
        EqPresetEntity::class,
        LyricsCacheEntity::class,
        ManagedFileEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class VybeDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun mediaManagementDao(): MediaManagementDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun studioDao(): StudioDao
}

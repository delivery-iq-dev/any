package com.vybe.audio.di

import android.content.Context
import androidx.room.Room
import com.vybe.audio.data.local.VybeDatabase
import com.vybe.audio.data.local.dao.MediaManagementDao
import com.vybe.audio.data.local.dao.PlaylistDao
import com.vybe.audio.data.local.dao.StudioDao
import com.vybe.audio.data.local.dao.TrackDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object VybeModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): VybeDatabase =
        Room.databaseBuilder(context, VybeDatabase::class.java, "vybe_music.db")
            .fallbackToDestructiveMigration()
            .build()

    @Provides
    fun provideTrackDao(db: VybeDatabase): TrackDao = db.trackDao()

    @Provides
    fun provideMediaManagementDao(db: VybeDatabase): MediaManagementDao = db.mediaManagementDao()

    @Provides
    fun providePlaylistDao(db: VybeDatabase): PlaylistDao = db.playlistDao()

    @Provides
    fun provideStudioDao(db: VybeDatabase): StudioDao = db.studioDao()
}

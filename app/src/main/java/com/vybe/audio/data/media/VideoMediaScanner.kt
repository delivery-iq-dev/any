package com.vybe.audio.data.media

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import com.vybe.audio.data.local.dao.MediaManagementDao
import com.vybe.audio.data.local.entity.VideoEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VideoMediaScanner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaDao: MediaManagementDao
) {
    suspend fun scanVideos(): Int = withContext(Dispatchers.IO) {
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.DATE_ADDED
        )
        val found = ArrayList<VideoEntity>()
        runCatching {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val titleCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
                val durCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val wCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val hCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val mimeCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val dataCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATA)
                val addedCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id).toString()
                    found.add(
                        VideoEntity(
                            id = id,
                            contentUri = uri,
                            filePath = c.getString(dataCol).orEmpty(),
                            fileName = c.getString(nameCol).orEmpty(),
                            title = c.getString(titleCol).orEmpty().ifBlank { c.getString(nameCol).orEmpty() },
                            durationMs = c.getLong(durCol).coerceAtLeast(0L),
                            width = c.getInt(wCol),
                            height = c.getInt(hCol),
                            sizeBytes = c.getLong(sizeCol).coerceAtLeast(0L),
                            mimeType = c.getString(mimeCol).orEmpty(),
                            dateAddedSec = c.getLong(addedCol)
                        )
                    )
                }
            }
            if (found.isNotEmpty()) mediaDao.upsertVideos(found)
        }
        found.size
    }
}

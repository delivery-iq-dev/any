package com.vybe.audio.data.media

import com.vybe.audio.core.error.VybeErrorMapper

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import com.vybe.audio.core.model.AudioFormat
import com.vybe.audio.core.model.ScanProgress
import com.vybe.audio.data.local.dao.StudioDao
import com.vybe.audio.data.local.dao.TrackDao
import com.vybe.audio.data.local.entity.TrackEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalMediaScanner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val trackDao: TrackDao,
    private val studioDao: StudioDao
) {
    fun scanLibrary(fullRescan: Boolean = false): Flow<ScanProgress> = flow {
        emit(ScanProgress(isScanning = true, currentFile = "Initializing scan…"))

        val excludedFolders = studioDao.getExcludedFolderPaths().toSet()
        val existingMap = trackDao.getAllOnce().associateBy { it.id }

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.YEAR
        )

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 3000"
        val discovered = ArrayList<TrackEntity>()
        val discoveredIds = HashSet<Long>()
        val seenSignatures = HashSet<String>()
        var duplicates = 0
        var added = 0

        try {
            val cursor = context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                "${MediaStore.Audio.Media.DATE_ADDED} DESC"
            )

            cursor?.use { c ->
                val total = c.count
                val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val mimeCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val dataCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val addedCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val trackCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
                val yearCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)

                var idx = 0
                while (c.moveToNext()) {
                    idx++
                    val id = c.getLong(idCol)
                    val path = c.getString(dataCol).orEmpty()
                    val folder = runCatching { File(path).parent.orEmpty() }.getOrDefault("")
                    if (excludedFolders.any { ex -> folder.startsWith(ex, ignoreCase = true) }) {
                        continue
                    }

                    val existing = existingMap[id]
                    if (existing != null && !fullRescan) {
                        discoveredIds.add(id)
                        continue
                    }

                    val title = c.getString(titleCol)?.takeIf { it.isNotBlank() } ?: File(path).nameWithoutExtension
                    val artist = c.getString(artistCol)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown Artist"
                    val album = c.getString(albumCol)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown Album"
                    val albumId = c.getLong(albumIdCol)
                    val durationMs = c.getLong(durCol).coerceAtLeast(0L)
                    val sizeBytes = c.getLong(sizeCol).coerceAtLeast(0L)
                    val mime = c.getString(mimeCol)
                    val format = AudioFormat.fromMimeOrPath(mime, path)
                    val dateAdded = c.getLong(addedCol)
                    val trackNum = c.getInt(trackCol) % 1000
                    val year = c.getInt(yearCol)

                    val sig = "${title.lowercase()}|${artist.lowercase()}|${durationMs / 1000}"
                    if (!seenSignatures.add(sig)) duplicates++

                    val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString()
                    val artworkUri = ContentUris.withAppendedId(
                        Uri.parse("content://media/external/audio/albumart"),
                        albumId
                    ).toString()

                    var bitrate = 0
                    var sampleRate = 0
                    if (fullRescan || existing == null) {
                        val mmr = MediaMetadataRetriever()
                        runCatching {
                            mmr.setDataSource(context, Uri.parse(contentUri))
                            bitrate = (mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0) / 1000
                            sampleRate = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull() ?: 0
                        }
                        runCatching { mmr.release() }
                    }

                    val entity = TrackEntity(
                        id = id,
                        contentUri = contentUri,
                        filePath = path,
                        title = title,
                        artist = artist,
                        album = album,
                        albumId = albumId,
                        durationMs = durationMs,
                        sizeBytes = sizeBytes,
                        bitrateKbps = if (bitrate > 0) bitrate else existing?.bitrateKbps ?: 0,
                        sampleRateHz = if (sampleRate > 0) sampleRate else existing?.sampleRateHz ?: 0,
                        formatName = format.name,
                        artworkUri = artworkUri,
                        folderPath = folder,
                        dateAddedSec = dateAdded,
                        playCount = existing?.playCount ?: 0,
                        lastPlayedMs = existing?.lastPlayedMs ?: 0L,
                        isFavorite = existing?.isFavorite ?: false,
                        isHidden = existing?.isHidden ?: false,
                        trackNumber = trackNum,
                        year = year,
                        genre = existing?.genre ?: "",
                        sourceType = if (path.contains("VYBE_Extracted")) "EXTRACTED"
                        else if (path.contains("VYBE_Edited")) "EDITED"
                        else "LOCAL"
                    )
                    discovered.add(entity)
                    discoveredIds.add(id)
                    if (existing == null) added++

                    if (idx % 12 == 0 || idx == total) {
                        emit(
                            ScanProgress(
                                isScanning = true,
                                scannedCount = idx,
                                totalCount = total,
                                addedCount = added,
                                duplicateCount = duplicates,
                                currentFile = title
                            )
                        )
                    }
                }
            }

            if (discovered.isNotEmpty()) {
                trackDao.upsertAll(discovered)
            }

            val removedIds = existingMap.keys - discoveredIds
            if (removedIds.isNotEmpty()) {
                trackDao.deleteByIds(removedIds.toList())
            }

            emit(
                ScanProgress(
                    isScanning = false,
                    scannedCount = discoveredIds.size,
                    totalCount = discoveredIds.size,
                    addedCount = added,
                    removedCount = removedIds.size,
                    duplicateCount = duplicates,
                    currentFile = "Scan complete"
                )
            )
        } catch (se: SecurityException) {
            emit(ScanProgress(isScanning = false, error = "Audio permission denied. Grant media access in Settings."))
        } catch (t: Throwable) {
            emit(ScanProgress(isScanning = false, error = VybeErrorMapper.toUserMessage(t, "Could not scan your media library. Please try again.")))
        }
    }.flowOn(Dispatchers.IO)
}

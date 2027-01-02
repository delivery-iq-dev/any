package com.vybe.audio.ui

import com.vybe.audio.core.error.VybeErrorMapper

import android.content.Context
import android.net.Uri
import com.vybe.audio.core.media.DspOfflineExporter
import com.vybe.audio.core.media.ExportMediaMode
import com.vybe.audio.core.media.MediaCanvasExporter
import com.vybe.audio.core.media.DuplicateDetector
import com.vybe.audio.core.media.M3uExporter
import com.vybe.audio.core.media.MediaFileOperations
import com.vybe.audio.data.local.dao.MediaManagementDao
import com.vybe.audio.data.media.VideoMediaScanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vybe.audio.core.dsp.VybeDspAudioProcessor
import com.vybe.audio.core.media.AudioEditParams
import com.vybe.audio.core.media.AudioEditorEngine
import com.vybe.audio.core.media.LyricsParser
import com.vybe.audio.core.media.VideoToAudioExtractor
import com.vybe.audio.core.model.*
import com.vybe.audio.core.playback.PlaybackUiState
import com.vybe.audio.core.playback.VybePlaybackController
import com.vybe.audio.data.local.dao.PlaylistDao
import com.vybe.audio.data.local.dao.StudioDao
import com.vybe.audio.data.local.dao.TrackDao
import com.vybe.audio.data.local.entity.*
import com.vybe.audio.data.media.LocalMediaScanner
import com.vybe.audio.data.preferences.VybePreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
class VybeViewModel @Inject constructor(
    private val trackDao: TrackDao,
    private val playlistDao: PlaylistDao,
    private val studioDao: StudioDao,
    private val scanner: LocalMediaScanner,
    private val preferencesRepo: VybePreferencesRepository,
    private val playbackController: VybePlaybackController,
    private val dspProcessor: VybeDspAudioProcessor,
    private val extractor: VideoToAudioExtractor,
    private val editorEngine: AudioEditorEngine,
    private val mediaDao: MediaManagementDao,
    private val videoScanner: VideoMediaScanner,
    private val dspExporter: DspOfflineExporter,
    private val mediaCanvasExporter: MediaCanvasExporter
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = preferencesRepo.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    val playbackState: StateFlow<PlaybackUiState> = playbackController.state
    val dspState: StateFlow<DspChainState> = dspProcessor.state

    val tracks: StateFlow<List<Track>> = trackDao.observeVisibleTracks()
        .map { list -> list.map { it.toDomain() } }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val favorites: StateFlow<List<Track>> = trackDao.observeFavorites()
        .map { list -> list.map { it.toDomain() } }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val recentlyPlayed: StateFlow<List<Track>> = trackDao.observeRecentlyPlayed()
        .map { list -> list.map { it.toDomain() } }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val recentlyAdded: StateFlow<List<Track>> = trackDao.observeRecentlyAdded()
        .map { list -> list.map { it.toDomain() } }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val mostPlayed: StateFlow<List<Track>> = trackDao.observeMostPlayed()
        .map { list -> list.map { it.toDomain() } }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val albums: StateFlow<List<Album>> = tracks.map { list ->
        list.groupBy { it.albumId to it.album }.map { (key, items) ->
            Album(
                id = key.first,
                title = key.second,
                artist = items.first().artist,
                artworkUri = items.firstOrNull { it.artworkUri != null }?.artworkUri,
                trackCount = items.size,
                year = items.maxOfOrNull { it.year } ?: 0
            )
        }.sortedBy { it.title.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val artists: StateFlow<List<Artist>> = tracks.map { list ->
        list.groupBy { it.artist }.map { (name, items) ->
            Artist(
                name = name,
                albumCount = items.map { it.albumId }.distinct().size,
                trackCount = items.size,
                sampleArtworkUri = items.firstOrNull { it.artworkUri != null }?.artworkUri
            )
        }.sortedByDescending { it.trackCount }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val customEqPresets: StateFlow<List<EqPreset>> = studioDao.observeCustomEqPresets()
        .map { list ->
            list.map { e ->
                EqPreset(
                    id = e.id,
                    name = e.name,
                    bandGainsDb = e.gainsCsv.split(",").mapNotNull { it.toFloatOrNull() }.take(10).let {
                        if (it.size == 10) it else List(10) { 0f }
                    },
                    isBuiltIn = false
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val excludedFolders: StateFlow<List<String>> = studioDao.observeExcludedFolders()
        .map { it.map { f -> f.folderPath } }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val managedFiles: StateFlow<List<ManagedFileEntity>> = studioDao.observeManagedFiles()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _scanProgress = MutableStateFlow(ScanProgress())
    val scanProgress: StateFlow<ScanProgress> = _scanProgress.asStateFlow()

    private val _extractionJobs = MutableStateFlow<List<ExtractionJob>>(emptyList())
    val extractionJobs: StateFlow<List<ExtractionJob>> = _extractionJobs.asStateFlow()

    private val _activeWaveform = MutableStateFlow<List<Float>>(emptyList())
    val activeWaveform: StateFlow<List<Float>> = _activeWaveform.asStateFlow()

    private val _lyrics = MutableStateFlow(LyricsPayload(LyricsStatus.UNAVAILABLE))
    val lyrics: StateFlow<LyricsPayload> = _lyrics.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private var scanJob: Job? = null
    private val extractionJobMap = mutableMapOf<String, Job>()

    init {
        playbackController.connect()
        viewModelScope.launch {
            playbackState.map { it.currentTrack }.distinctUntilChangedBy { it?.id }.collect { track ->
                if (track != null) {
                    _activeWaveform.value = editorEngine.extractWaveformPeaks(Uri.parse(track.contentUri), 56)
                    val cached = studioDao.getLyrics(track.id)
                    _lyrics.value = LyricsParser.parse(cached?.rawLyrics, cached?.source ?: "Local Cache")
                }
            }
        }
    }


    val videos: StateFlow<List<VideoItem>> = mediaDao.observeVideos()
        .map { list -> list.map { it.toDomain() } }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val relationships: StateFlow<List<MediaRelationship>> = mediaDao.observeRelationships()
        .map { list -> list.map { it.toDomain() } }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val exportedMedia: StateFlow<List<ExportedMediaEntity>> = mediaDao.observeExportedMedia()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _duplicateGroups = MutableStateFlow<List<DuplicateGroup>>(emptyList())
    val duplicateGroups: StateFlow<List<DuplicateGroup>> = _duplicateGroups.asStateFlow()

    private val _activeVideo = MutableStateFlow<VideoItem?>(null)
    val activeVideo: StateFlow<VideoItem?> = _activeVideo.asStateFlow()

    private val _lastExportedPath = MutableStateFlow<String?>(null)
    val lastExportedPath: StateFlow<String?> = _lastExportedPath.asStateFlow()

    fun scanVideos() = viewModelScope.launch {
        val count = videoScanner.scanVideos()
        _statusMessage.value = "Indexed $count videos from device."
    }

    fun openVideoPlayer(video: VideoItem) {
        _activeVideo.value = video
    }

    fun closeVideoPlayer() {
        _activeVideo.value = null
    }

    fun continueVideoAsAudio(video: VideoItem, positionMs: Long) = viewModelScope.launch {
        val rel = mediaDao.getRelationshipForVideo(video.id)
        val track = rel?.let { r -> tracks.value.firstOrNull { it.id == r.trackId } }
        if (track != null) {
            _activeVideo.value = null
            playTrack(track)
            seekTo(positionMs)
        } else {
            _statusMessage.value = "No extracted audio linked to this video yet."
        }
    }

    fun runDuplicateScan() = viewModelScope.launch {
        val list = tracks.value
        val hashes = withContext(Dispatchers.IO) {
            val map = HashMap<Long, String>(list.size)
            for (t in list) {
                val h = DuplicateDetector.computeSha256(File(t.filePath))
                if (h.isNotEmpty()) {
                    map[t.id] = h
                    trackDao.updateContentHash(t.id, h)
                }
            }
            map
        }
        val groups = DuplicateDetector.detectAll(list, hashes)
        _duplicateGroups.value = groups
        _statusMessage.value = "Found ${groups.size} duplicate group(s)."
    }

    fun saveTrackMetadata(edit: TrackMetadataEdit) = viewModelScope.launch {
        trackDao.updateMetadata(
            trackId = edit.trackId,
            title = edit.title,
            artist = edit.artist,
            album = edit.album,
            albumArtist = edit.albumArtist,
            genre = edit.genre,
            year = edit.year,
            trackNumber = edit.trackNumber,
            discNumber = edit.discNumber,
            composer = edit.composer,
            copyright = edit.copyright,
            comment = edit.comment,
            bpm = edit.bpm,
            customArtworkUri = edit.customArtworkUri
        )
        mediaDao.addEditHistory(
            EditHistoryEntity(
                trackId = edit.trackId,
                action = "METADATA_EDIT",
                details = "Updated title/artist/album metadata"
            )
        )
        _statusMessage.value = "Metadata saved."
    }

    fun renameArtistEverywhere(oldName: String, newName: String) = viewModelScope.launch {
        val clean = newName.trim()
        if (clean.isEmpty()) return@launch
        trackDao.renameArtistEverywhere(oldName, clean)
        mediaDao.upsertArtist(ArtistEntity(name = clean))
        _statusMessage.value = "Renamed artist to $clean."
    }

    fun moveTracksToAlbum(trackIds: List<Long>, albumId: Long, albumTitle: String) = viewModelScope.launch {
        trackDao.moveTracksToAlbum(trackIds, albumId, albumTitle)
        _statusMessage.value = "Moved ${trackIds.size} track(s) to $albumTitle."
    }

    fun deleteTrack(context: Context, track: Track, deleteFromDevice: Boolean) = viewModelScope.launch {
        var physicalDeleted = true
        if (deleteFromDevice) {
            physicalDeleted = withContext(Dispatchers.IO) {
                MediaFileOperations.deletePhysicalFile(context, track.contentUri, track.filePath)
            }
        }
        if (playbackState.value.currentTrack?.id == track.id) {
            playbackController.togglePlayPause()
        }
        if (!deleteFromDevice || physicalDeleted) {
            trackDao.deleteByIds(listOf(track.id))
            _statusMessage.value = if (deleteFromDevice) "Deleted from device: ${track.title}" else "Removed from Vybe library."
        } else {
            _statusMessage.value = "Android prevented deleting the physical file."
        }
    }

    fun renameTrackPhysicalFile(track: Track, newBaseName: String) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            MediaFileOperations.renamePhysicalFile(track.filePath, newBaseName)
        }
        result.onSuccess { file ->
            trackDao.updateFilePath(track.id, file.absolutePath, Uri.fromFile(file).toString())
            mediaDao.addEditHistory(EditHistoryEntity(trackId = track.id, action = "RENAME_FILE", details = file.name))
            _statusMessage.value = "Renamed to ${file.name}"
        }.onFailure { err ->
            _statusMessage.value = VybeErrorMapper.toUserMessage(err, "Could not rename the file. Please check the name and try again.")
        }
    }

    fun shareTrack(context: Context, track: Track) {
        val ok = MediaFileOperations.shareTrackViaSharesheet(
            context = context,
            contentUriStr = track.contentUri,
            filePath = track.filePath,
            mimeType = track.format.mimeType,
            displayTitle = track.title
        )
        if (!ok) _statusMessage.value = "Could not share this audio file."
    }

    fun getLinkedVideoForTrack(trackId: Long): VideoItem? {
        val videoIds = relationships.value
            .filter { it.trackId == trackId }
            .map { it.videoId }
            .toSet()
        return videos.value.firstOrNull { it.id in videoIds }
    }

    fun activeEffectsSummary(): String = MediaCanvasExporter.activeEffectsSummary(dspState.value)

    fun exportAndShareTrack(
        context: Context,
        track: Track,
        mode: ExportMediaMode,
        shareAfter: Boolean
    ) = viewModelScope.launch {
        val linkedVideo = if (mode == ExportMediaMode.AUDIO_WITH_VIDEO) {
            getLinkedVideoForTrack(track.id)
        } else null

        _statusMessage.value = when (mode) {
            ExportMediaMode.AUDIO_ONLY -> "Exporting audio..."
            ExportMediaMode.AUDIO_WITH_ARTWORK -> "Rendering artwork video..."
            ExportMediaMode.AUDIO_WITH_VIDEO -> "Combining video with audio..."
        }

        val result = mediaCanvasExporter.exportTrack(
            track = track,
            mode = mode,
            dsp = dspState.value,
            linkedVideoUri = linkedVideo?.contentUri
        )

        result.onSuccess { exported ->
            _lastExportedPath.value = exported.outputPath
            mediaDao.upsertExportedMedia(
                ExportedMediaEntity(
                    outputPath = exported.outputPath,
                    originalTrackId = track.id,
                    fileName = exported.fileName,
                    format = exported.formatLabel,
                    appliedEffectsSummary = exported.appliedEffectsSummary,
                    sizeBytes = exported.sizeBytes,
                    durationMs = exported.durationMs
                )
            )
            studioDao.upsertManagedFile(
                ManagedFileEntity(
                    path = exported.outputPath,
                    displayName = exported.fileName,
                    category = "PROCESSED",
                    format = exported.formatLabel,
                    sizeBytes = exported.sizeBytes,
                    durationMs = exported.durationMs
                )
            )
            val savedFolder = if (exported.mimeType.startsWith("video/")) "Movies/Vybe" else "Music/Vybe"
            _statusMessage.value = "Saved to $savedFolder: ${exported.fileName}"

            if (shareAfter) {
                val shared = if (exported.publicUri != null) {
                    MediaFileOperations.shareContentUri(
                        context = context,
                        uri = exported.publicUri,
                        mimeType = exported.mimeType,
                        title = exported.fileName
                    )
                } else {
                    MediaFileOperations.shareFileViaSharesheet(
                        context = context,
                        filePath = exported.outputPath,
                        mimeType = exported.mimeType
                    )
                }
                if (!shared) {
                    _statusMessage.value = "Saved to $savedFolder, but sharing could not be opened."
                }
            }
        }.onFailure { err ->
            _statusMessage.value = VybeErrorMapper.toUserMessage(
                err,
                "Could not export this media file. Please check available storage and try again."
            )
        }
    }

    fun shareFileByPath(context: Context, path: String, mimeType: String = "audio/wav") {
        val ok = MediaFileOperations.shareFileViaSharesheet(context, path, mimeType)
        if (!ok) _statusMessage.value = "Could not share exported file."
    }

    fun exportProcessedCurrentTrack() = viewModelScope.launch {
        val track = playbackState.value.currentTrack
        if (track == null) {
            _statusMessage.value = "Play or select a track first."
            return@launch
        }
        _statusMessage.value = "Rendering processed WAV…"
        val result = dspExporter.exportProcessedWav(Uri.parse(track.contentUri), track.title, dspState.value)
        result.onSuccess { exported ->
            _lastExportedPath.value = exported.outputPath
            mediaDao.upsertExportedMedia(
                ExportedMediaEntity(
                    outputPath = exported.outputPath,
                    originalTrackId = track.id,
                    fileName = exported.fileName,
                    format = "WAV",
                    appliedEffectsSummary = exported.appliedSummary,
                    sizeBytes = exported.sizeBytes,
                    durationMs = exported.durationMs
                )
            )
            studioDao.upsertManagedFile(
                ManagedFileEntity(
                    path = exported.outputPath,
                    displayName = exported.fileName,
                    category = "PROCESSED",
                    format = "WAV",
                    sizeBytes = exported.sizeBytes,
                    durationMs = exported.durationMs
                )
            )
            _statusMessage.value = "Exported: ${exported.fileName}"
        }.onFailure { err ->
            _statusMessage.value = VybeErrorMapper.toUserMessage(err, "Could not export the file. Please check available storage and try again.")
        }
    }


    fun playNext(track: Track) {
        playbackController.playNext(track)
        _statusMessage.value = "Queued next: ${track.title}"
    }

    fun addToQueue(track: Track) {
        playbackController.addToQueue(track)
        _statusMessage.value = "Added to queue: ${track.title}"
    }

    fun setCustomTrackArtwork(trackId: Long, artworkUri: String?) = viewModelScope.launch {
        val current = trackDao.getById(trackId) ?: return@launch
        trackDao.upsert(current.copy(customArtworkUri = artworkUri))
        playbackController.updateTrackInQueue(current.copy(customArtworkUri = artworkUri).toDomain())
        mediaDao.addEditHistory(EditHistoryEntity(trackId = trackId, action = "ARTWORK_CHANGE", details = if (artworkUri != null) "Custom artwork set" else "Restored original"))
        _statusMessage.value = if (artworkUri != null) "Artwork updated." else "Original artwork restored."
    }

    fun setCustomAlbumArtwork(albumId: Long, artworkUri: String?) = viewModelScope.launch {
        val list = tracks.value.filter { it.albumId == albumId }.map { it.id }
        if (list.isNotEmpty()) trackDao.batchUpdateArtwork(list, artworkUri)
        _statusMessage.value = "Album artwork updated."
    }

    fun renameAlbum(albumId: Long, newTitle: String, newArtist: String) = viewModelScope.launch {
        val ids = tracks.value.filter { it.albumId == albumId }.map { it.id }
        if (ids.isNotEmpty()) {
            trackDao.moveTracksToAlbum(ids, albumId, newTitle)
            trackDao.batchUpdateArtist(ids, newArtist)
        }
        mediaDao.upsertAlbum(AlbumEntity(id = albumId, title = newTitle, albumArtist = newArtist, isCustom = true))
        _statusMessage.value = "Album updated."
    }

    fun createCustomAlbum(title: String, artist: String, year: Int, genre: String) = viewModelScope.launch {
        val newId = -System.currentTimeMillis()
        mediaDao.upsertAlbum(AlbumEntity(id = newId, title = title.trim(), albumArtist = artist.trim(), genre = genre.trim(), year = year, isCustom = true))
        _statusMessage.value = "Created album: $title"
    }

    fun swapAlbumTrackOrder(first: Track, second: Track) = viewModelScope.launch {
        val e1 = trackDao.getById(first.id) ?: return@launch
        val e2 = trackDao.getById(second.id) ?: return@launch
        val n1 = if (e1.trackNumber == e2.trackNumber) 1 else e1.trackNumber
        val n2 = if (e1.trackNumber == e2.trackNumber) 2 else e2.trackNumber
        trackDao.upsert(e1.copy(trackNumber = n2))
        trackDao.upsert(e2.copy(trackNumber = n1))
    }

    fun createPlaylistAndAddTrack(name: String, trackId: Long) = viewModelScope.launch {
        val id = playlistDao.insertPlaylist(PlaylistEntity(name = name.trim()))
        playlistDao.addTrackToPlaylist(PlaylistTrackCrossRef(playlistId = id, trackId = trackId, position = 0))
        _statusMessage.value = "Added to '$name'"
    }


    fun associateVideoUriWithTrack(uri: Uri, name: String, track: Track) = viewModelScope.launch {
        val vidId = -kotlin.math.abs(uri.toString().hashCode().toLong())
        val video = VideoEntity(
            id = vidId,
            contentUri = uri.toString(),
            filePath = uri.toString(),
            fileName = name,
            title = name.substringBeforeLast('.').ifBlank { "Linked Video" },
            durationMs = track.durationMs,
            width = 0,
            height = 0,
            sizeBytes = 0L,
            mimeType = "video/*",
            dateAddedSec = System.currentTimeMillis() / 1000L
        )
        mediaDao.upsertVideos(listOf(video))
        mediaDao.insertRelationship(
            MediaRelationshipEntity(
                videoId = vidId,
                trackId = track.id,
                sourceFileName = name,
                outputFileName = File(track.filePath).name,
                sourceLocation = uri.toString(),
                outputLocation = track.filePath,
                extractionSettings = "Manual Link",
                videoDurationMs = track.durationMs,
                audioDurationMs = track.durationMs
            )
        )
        _statusMessage.value = "Linked video to '${track.title}'"
    }

    fun associateVideoWithTrack(video: VideoItem, track: Track) = viewModelScope.launch {
        mediaDao.insertRelationship(
            MediaRelationshipEntity(
                videoId = video.id,
                trackId = track.id,
                sourceFileName = video.fileName,
                outputFileName = File(track.filePath).name,
                sourceLocation = video.filePath,
                outputLocation = track.filePath,
                extractionSettings = "Manual Association",
                videoDurationMs = video.durationMs,
                audioDurationMs = track.durationMs
            )
        )
        _statusMessage.value = "Linked '${video.title}' ↔ '${track.title}'"
    }

    fun batchDeleteTracks(context: Context, targets: List<Track>, deleteFromDevice: Boolean) = viewModelScope.launch {
        targets.forEach { t ->
            if (deleteFromDevice) {
                withContext(Dispatchers.IO) { MediaFileOperations.deletePhysicalFile(context, t.contentUri, t.filePath) }
            }
            playbackController.removeTrackFromQueue(t.id)
        }
        trackDao.deleteByIds(targets.map { it.id })
        _statusMessage.value = if (deleteFromDevice) "Deleted ${targets.size} file(s)." else "Removed ${targets.size} from Vybe."
    }

    fun batchUpdateArtist(trackIds: List<Long>, artist: String) = viewModelScope.launch {
        trackDao.batchUpdateArtist(trackIds, artist.trim())
        _statusMessage.value = "Updated artist for ${trackIds.size} track(s)."
    }


    val spectrumLevels: StateFlow<FloatArray> = dspProcessor.spectrumLevels
    val waveformSamples: StateFlow<FloatArray> = dspProcessor.waveformSamples

    val playlists: StateFlow<List<PlaylistEntity>> = playlistDao.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val visualizerConfig: StateFlow<VisualizerConfig> = preferencesRepo.visualizerConfig
        .stateIn(viewModelScope, SharingStarted.Eagerly, VisualizerConfig())

    val headphoneSettings: StateFlow<HeadphoneSettings> = preferencesRepo.headphoneSettings
        .stateIn(viewModelScope, SharingStarted.Eagerly, HeadphoneSettings())

    private val _automationCurves = MutableStateFlow<List<AutomationCurve>>(emptyList())
    val automationCurves: StateFlow<List<AutomationCurve>> = _automationCurves.asStateFlow()

    fun updateVisualizerConfig(config: VisualizerConfig) = viewModelScope.launch {
        preferencesRepo.saveVisualizerConfig(config)
    }

    fun updateHeadphoneSettings(settings: HeadphoneSettings) = viewModelScope.launch {
        preferencesRepo.saveHeadphoneSettings(settings)
        _statusMessage.value = "Headphone controls saved."
    }

    fun applySoundLabPreset(preset: SoundLabPreset) {
        dspProcessor.updateState { s ->
            s.copy(
                eqEnabled = true,
                eqPresetName = preset.name,
                eqBandGainsDb = preset.eqBandGainsDb,
                bass = s.bass.copy(enabled = preset.bassBoostDb > 0f, boostDb = preset.bassBoostDb),
                spatial = s.spatial.copy(enabled = preset.spatialEnabled),
                reverb = s.reverb.copy(enabled = preset.reverbWet > 0f, wetMix = preset.reverbWet)
            )
        }
        _statusMessage.value = "Applied preset: ${preset.name}"
    }

    fun addAutomationCurve(curve: AutomationCurve) {
        _automationCurves.value = _automationCurves.value + curve
        _statusMessage.value = "Added automation: ${curve.name}"
    }

    fun removeAutomationCurve(id: String) {
        _automationCurves.value = _automationCurves.value.filterNot { it.id == id }
    }

    fun observeTracksForPlaylist(playlistId: Long): Flow<List<Track>> =
        playlistDao.observeTracksForPlaylist(playlistId).map { list -> list.map { it.toDomain() } }

    fun createPlaylist(name: String, description: String = "") = viewModelScope.launch {
        playlistDao.insertPlaylist(PlaylistEntity(name = name.trim(), description = description.trim()))
        _statusMessage.value = "Created playlist: $name"
    }

    fun renamePlaylist(playlist: PlaylistEntity, newName: String) = viewModelScope.launch {
        playlistDao.insertPlaylist(playlist.copy(name = newName.trim().ifEmpty { playlist.name }))
        _statusMessage.value = "Playlist updated."
    }

    fun deletePlaylist(playlist: PlaylistEntity) = viewModelScope.launch {
        playlistDao.deletePlaylist(playlist)
        _statusMessage.value = "Playlist removed (audio files preserved)."
    }

    fun exportPlaylistM3u8(context: Context, playlist: PlaylistEntity, tracks: List<Track>) {
        M3uExporter.exportToFile(context, playlist.name, tracks)
            .onSuccess { file ->
                MediaFileOperations.shareFileViaSharesheet(context, file.absolutePath, "audio/x-mpegurl")
                _statusMessage.value = "Exported ${file.name}"
            }
            .onFailure { err ->
                _statusMessage.value = VybeErrorMapper.toUserMessage(err, "Could not export the file. Please check available storage and try again.")
            }
    }

    fun removeRelationship(id: Long) = viewModelScope.launch {
        mediaDao.deleteRelationship(id)
        _statusMessage.value = "Link removed (files preserved)."
    }

    // Library
    fun scanLibrary(full: Boolean = false) {
        if (scanJob?.isActive == true) return
        scanJob = viewModelScope.launch {
            scanner.scanLibrary(full).collect { progress ->
                _scanProgress.value = progress
                if (!progress.isScanning && progress.error != null) {
                    _statusMessage.value = progress.error
                }
            }
        }
    }

    fun excludeFolder(path: String) = viewModelScope.launch {
        studioDao.excludeFolder(ExcludedFolderEntity(path))
        scanLibrary(false)
    }

    fun includeFolder(path: String) = viewModelScope.launch {
        studioDao.includeFolder(path)
        scanLibrary(false)
    }

    fun hideTrack(trackId: Long) = viewModelScope.launch {
        trackDao.setHidden(trackId, true)
    }

    // Playback
    fun playTrack(track: Track, contextQueue: List<Track> = tracks.value) {
        val queue = if (contextQueue.isEmpty()) listOf(track) else contextQueue
        val idx = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        playbackController.playQueue(queue, idx)
        viewModelScope.launch {
            trackDao.recordPlay(track.id, System.currentTimeMillis())
            preferencesRepo.savePlaybackAnchor(track.id, 0L)
        }
    }

    fun togglePlayPause() = playbackController.togglePlayPause()
    fun skipNext() = playbackController.skipNext()
    fun skipPrevious() = playbackController.skipPrevious()
    fun seekTo(posMs: Long) = playbackController.seekTo(posMs)
    fun toggleShuffle() = playbackController.toggleShuffle()
    fun cycleRepeat() = playbackController.cycleRepeatMode()
    fun setPlaybackSpeed(speed: Float) = playbackController.setPlaybackSpeed(speed)
    fun startSleepTimer(minutes: Int) = playbackController.startSleepTimer(minutes)

    fun toggleFavorite(track: Track) = viewModelScope.launch {
        trackDao.setFavorite(track.id, !track.isFavorite)
    }

    fun saveManualLyrics(trackId: Long, rawText: String) = viewModelScope.launch {
        studioDao.saveLyrics(LyricsCacheEntity(trackId, rawText, "Manual"))
        _lyrics.value = LyricsParser.parse(rawText, "Manual")
        _statusMessage.value = "Lyrics saved offline."
    }

    // DSP Studio
    fun updateDsp(transform: (DspChainState) -> DspChainState) = dspProcessor.updateState(transform)

    fun applyEqPreset(preset: EqPreset) = dspProcessor.updateState {
        it.copy(eqEnabled = true, eqPresetName = preset.name, eqBandGainsDb = preset.bandGainsDb)
    }

    fun saveCustomEqPreset(name: String) = viewModelScope.launch {
        val clean = name.trim().ifEmpty { "Custom EQ" }
        val gains = dspState.value.eqBandGainsDb
        val entity = EqPresetEntity(
            id = "custom_${System.currentTimeMillis()}",
            name = clean,
            gainsCsv = gains.joinToString(",")
        )
        studioDao.upsertEqPreset(entity)
        dspProcessor.updateState { it.copy(eqPresetName = clean) }
        _statusMessage.value = "Saved EQ preset: $clean"
    }

    fun deleteCustomEqPreset(id: String) = viewModelScope.launch {
        studioDao.deleteEqPreset(id)
    }

    fun moveDspModule(fromIndex: Int, toIndex: Int) {
        dspProcessor.updateState { s ->
            val list = s.moduleOrder.toMutableList()
            if (fromIndex in list.indices && toIndex in list.indices) {
                val item = list.removeAt(fromIndex)
                list.add(toIndex, item)
            }
            s.copy(moduleOrder = list)
        }
    }

    // Video to Audio Extraction
    fun queueVideoForExtraction(uri: Uri) {
        val info = extractor.inspectVideo(uri)
        val baseName = info.fileName.substringBeforeLast('.').ifBlank { "extracted_${System.currentTimeMillis()}" }
        val job = ExtractionJob(
            sourceUri = uri.toString(),
            sourceName = info.fileName,
            durationMs = info.durationMs,
            sizeBytes = info.sizeBytes,
            audioCodecInfo = info.audioCodecInfo,
            outputFileName = baseName,
            outputFormat = AudioFormat.M4A
        )
        _extractionJobs.value = listOf(job) + _extractionJobs.value
    }

    fun startExtraction(jobId: String, format: AudioFormat, outputName: String, trimStartMs: Long, trimEndMs: Long) {
        val job = _extractionJobs.value.firstOrNull { it.id == jobId } ?: return
        val configured = job.copy(
            outputFormat = format,
            outputFileName = outputName.ifBlank { job.outputFileName },
            trimStartMs = trimStartMs,
            trimEndMs = trimEndMs
        )
        val coroutineJob = viewModelScope.launch {
            extractor.extract(configured).collect { updated ->
                _extractionJobs.value = _extractionJobs.value.map { if (it.id == updated.id) updated else it }
                if (updated.status == ExtractionStatus.COMPLETED && updated.outputPath != null) {
                    val file = File(updated.outputPath)
                    val trackId = -kotlin.math.abs(file.absolutePath.hashCode().toLong())
                    val durMs = if (updated.trimEndMs > updated.trimStartMs) updated.trimEndMs - updated.trimStartMs else updated.durationMs
                    trackDao.upsert(
                        TrackEntity(
                            id = trackId,
                            contentUri = Uri.fromFile(file).toString(),
                            filePath = file.absolutePath,
                            title = file.nameWithoutExtension,
                            artist = "Extracted Audio",
                            album = "Vybe Extracted",
                            albumId = -9001L,
                            durationMs = durMs,
                            sizeBytes = file.length(),
                            bitrateKbps = updated.outputBitrateKbps,
                            sampleRateHz = updated.outputSampleRateHz,
                            formatName = updated.outputFormat.name,
                            artworkUri = null,
                            folderPath = file.parent.orEmpty(),
                            dateAddedSec = System.currentTimeMillis() / 1000L,
                            sourceType = "EXTRACTED"
                        )
                    )
                    val videoId = -kotlin.math.abs(updated.sourceUri.hashCode().toLong())
                    mediaDao.upsertVideos(
                        listOf(
                            VideoEntity(
                                id = videoId,
                                contentUri = updated.sourceUri,
                                filePath = updated.sourceUri,
                                fileName = updated.sourceName,
                                title = updated.sourceName.substringBeforeLast('.'),
                                durationMs = updated.durationMs,
                                width = 0,
                                height = 0,
                                sizeBytes = updated.sizeBytes,
                                mimeType = "video/*",
                                dateAddedSec = System.currentTimeMillis() / 1000L
                            )
                        )
                    )
                    mediaDao.insertRelationship(
                        MediaRelationshipEntity(
                            videoId = videoId,
                            trackId = trackId,
                            sourceFileName = updated.sourceName,
                            outputFileName = file.name,
                            sourceLocation = updated.sourceUri,
                            outputLocation = file.absolutePath,
                            extractionSettings = "Extracted ${updated.outputFormat.name}",
                            videoDurationMs = updated.durationMs,
                            audioDurationMs = durMs
                        )
                    )
                    studioDao.upsertManagedFile(
                        ManagedFileEntity(
                            path = file.absolutePath,
                            displayName = file.name,
                            category = "EXTRACTED",
                            format = updated.outputFormat.name,
                            sizeBytes = file.length(),
                            durationMs = if (updated.trimEndMs > updated.trimStartMs) updated.trimEndMs - updated.trimStartMs else updated.durationMs
                        )
                    )
                    _statusMessage.value = "Extracted: ${file.name}"
                    scanLibrary(false)
                }
            }
        }
        extractionJobMap[jobId] = coroutineJob
    }

    fun cancelExtraction(jobId: String) {
        extractionJobMap[jobId]?.cancel()
        extractionJobMap.remove(jobId)
    }

    // Audio Editor Export
    fun exportEditedTrack(track: Track, outputName: String, trimStartMs: Long, trimEndMs: Long, fadeInMs: Long, fadeOutMs: Long, gain: Float, normalize: Boolean) {
        viewModelScope.launch {
            _statusMessage.value = "Rendering edited WAV…"
            val result = editorEngine.exportEditedWav(
                AudioEditParams(
                    sourceUri = Uri.parse(track.contentUri),
                    outputName = outputName,
                    trimStartMs = trimStartMs,
                    trimEndMs = trimEndMs,
                    fadeInMs = fadeInMs,
                    fadeOutMs = fadeOutMs,
                    gainMultiplier = gain,
                    normalizePeak = normalize
                )
            )
            result.onSuccess { file ->
                studioDao.upsertManagedFile(
                    ManagedFileEntity(
                        path = file.absolutePath,
                        displayName = file.name,
                        category = "EDITED",
                        format = "WAV",
                        sizeBytes = file.length(),
                        durationMs = if (trimEndMs > trimStartMs) trimEndMs - trimStartMs else track.durationMs
                    )
                )
                _statusMessage.value = "Exported: ${file.name}"
            }.onFailure { err ->
                _statusMessage.value = VybeErrorMapper.toUserMessage(err, "Could not export the file. Please check available storage and try again.")
            }
        }
    }

    // File Management

    fun playManagedFile(managed: ManagedFileEntity) = viewModelScope.launch {
        val file = File(managed.path)
        if (!file.exists()) {
            _statusMessage.value = "File not found on device."
            return@launch
        }
        val track = tracks.value.firstOrNull { it.filePath == managed.path } ?: Track(
            id = -kotlin.math.abs(managed.path.hashCode().toLong()),
            contentUri = Uri.fromFile(file).toString(),
            filePath = managed.path,
            title = file.nameWithoutExtension,
            artist = when (managed.category) {
                "EXTRACTED" -> "Extracted Audio"
                "PROCESSED" -> "Sound Lab Render"
                else -> "Edited Audio"
            },
            album = "Vybe Studio",
            albumId = -9002L,
            durationMs = managed.durationMs,
            sizeBytes = managed.sizeBytes,
            bitrateKbps = 256,
            sampleRateHz = 48000,
            format = runCatching { AudioFormat.valueOf(managed.format) }.getOrDefault(AudioFormat.M4A),
            artworkUri = null,
            folderPath = file.parent.orEmpty(),
            dateAddedSec = managed.createdAtMs / 1000L,
            sourceType = managed.category
        )
        playTrack(track, listOf(track))
    }

    fun clearCompletedExtractions() {
        _extractionJobs.value = _extractionJobs.value.filter { it.status == ExtractionStatus.RUNNING || it.status == ExtractionStatus.PENDING }
    }

    fun renameManagedFile(managed: ManagedFileEntity, newBaseName: String) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            MediaFileOperations.renamePhysicalFile(managed.path, newBaseName)
        }
        result.onSuccess { newFile ->
            studioDao.deleteManagedFile(managed.path)
            studioDao.upsertManagedFile(managed.copy(path = newFile.absolutePath, displayName = newFile.name))
            tracks.value.firstOrNull { it.filePath == managed.path }?.let { t ->
                trackDao.updateFilePath(t.id, newFile.absolutePath, Uri.fromFile(newFile).toString())
            }
            _statusMessage.value = "Renamed to ${newFile.name}"
        }.onFailure { err ->
            _statusMessage.value = VybeErrorMapper.toUserMessage(err, "Could not rename the file. Please check the name and try again.")
        }
    }

    fun deleteManagedFile(path: String) = viewModelScope.launch {
        runCatching { File(path).delete() }
        studioDao.deleteManagedFile(path)
        _statusMessage.value = "File removed."
    }

    // Preferences
    fun setThemeMode(mode: VybeThemeMode) = viewModelScope.launch { preferencesRepo.setThemeMode(mode) }
    fun setArtworkBgMode(mode: ArtworkBackgroundMode) = viewModelScope.launch { preferencesRepo.setArtworkBackgroundMode(mode) }
    fun setAnimationIntensity(intensity: AnimationIntensity) = viewModelScope.launch { preferencesRepo.setAnimationIntensity(intensity) }
    fun setCustomTheme(config: CustomThemeConfig) = viewModelScope.launch { preferencesRepo.setCustomTheme(config) }
    fun setGapless(enabled: Boolean) = viewModelScope.launch { preferencesRepo.setGapless(enabled) }
    fun setKeepPlayingOnSwipe(enabled: Boolean) = viewModelScope.launch { preferencesRepo.setKeepPlayingOnSwipe(enabled) }
    fun setNormalize(enabled: Boolean) = viewModelScope.launch { preferencesRepo.setNormalize(enabled) }
    fun setAutoScan(enabled: Boolean) = viewModelScope.launch { preferencesRepo.setAutoScan(enabled) }
    fun clearStatusMessage() { _statusMessage.value = null }

    override fun onCleared() {
        playbackController.release()
        super.onCleared()
    }
}

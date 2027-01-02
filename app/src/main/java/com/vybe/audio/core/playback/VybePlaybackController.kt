package com.vybe.audio.core.playback

import com.vybe.audio.core.error.VybeErrorMapper

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.vybe.audio.core.model.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class PlaybackUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val playbackSpeed: Float = 1.0f,
    val sleepTimerRemainingSec: Int = 0,
    val errorMessage: String? = null
)

@Singleton
class VybePlaybackController @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var progressJob: Job? = null
    private var sleepJob: Job? = null

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.value = _state.value.copy(isPlaying = isPlaying, errorMessage = null)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val idx = controller?.currentMediaItemIndex ?: -1
            val queue = _state.value.queue
            val track = queue.getOrNull(idx)
            _state.value = _state.value.copy(
                currentIndex = idx,
                currentTrack = track,
                durationMs = controller?.duration?.coerceAtLeast(0L) ?: track?.durationMs ?: 0L
            )
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.value = _state.value.copy(
                errorMessage = VybeErrorMapper.fromPlaybackException(error, isVideo = false)
            )
        }
    }

    fun connect() {
        if (controllerFuture != null) return
        val token = SessionToken(context, ComponentName(context, VybePlaybackService::class.java))
        controllerFuture = MediaController.Builder(context, token).buildAsync().also { future ->
            future.addListener({
                runCatching {
                    controller = future.get().apply {
                        addListener(playerListener)
                        startProgressLoop()
                    }
                }
            }, MoreExecutors.directExecutor())
        }
    }

    fun playQueue(tracks: List<Track>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        val safeIdx = startIndex.coerceIn(0, tracks.lastIndex)
        val items = tracks.map { it.toMediaItem() }
        _state.value = _state.value.copy(
            queue = tracks,
            currentIndex = safeIdx,
            currentTrack = tracks[safeIdx],
            durationMs = tracks[safeIdx].durationMs,
            errorMessage = null
        )
        controller?.apply {
            setMediaItems(items, safeIdx, 0L)
            prepare()
            play()
        }
    }


    fun playNext(track: Track) {
        val c = controller
        val q = _state.value.queue.toMutableList()
        if (c == null || q.isEmpty()) {
            playQueue(listOf(track), 0)
            return
        }
        val insertIdx = (c.currentMediaItemIndex + 1).coerceIn(0, q.size)
        q.add(insertIdx, track)
        _state.value = _state.value.copy(queue = q)
        c.addMediaItem(insertIdx, track.toMediaItem())
    }

    fun addToQueue(track: Track) {
        val c = controller
        val q = _state.value.queue.toMutableList()
        if (c == null || q.isEmpty()) {
            playQueue(listOf(track), 0)
            return
        }
        q.add(track)
        _state.value = _state.value.copy(queue = q)
        c.addMediaItem(track.toMediaItem())
    }

    fun updateTrackInQueue(track: Track) {
        val updated = _state.value.queue.map { if (it.id == track.id) track else it }
        val current = if (_state.value.currentTrack?.id == track.id) track else _state.value.currentTrack
        _state.value = _state.value.copy(queue = updated, currentTrack = current)
    }

    fun removeTrackFromQueue(trackId: Long) {
        val q = _state.value.queue
        val idx = q.indexOfFirst { it.id == trackId }
        if (idx >= 0) {
            val nextQ = q.toMutableList().apply { removeAt(idx) }
            controller?.removeMediaItem(idx)
            val nextCurrent = if (_state.value.currentTrack?.id == trackId) nextQ.getOrNull(idx.coerceAtMost(nextQ.lastIndex)) else _state.value.currentTrack
            _state.value = _state.value.copy(queue = nextQ, currentTrack = nextCurrent)
        }
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else c.play()
    }

    fun skipNext() {
        controller?.seekToNextMediaItem()
    }

    fun skipPrevious() {
        val c = controller ?: return
        if (c.currentPosition > 3000L) c.seekTo(0L) else c.seekToPreviousMediaItem()
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0L))
        _state.value = _state.value.copy(positionMs = positionMs.coerceAtLeast(0L))
    }

    fun toggleShuffle() {
        val c = controller ?: return
        val next = !c.shuffleModeEnabled
        c.shuffleModeEnabled = next
        _state.value = _state.value.copy(shuffleEnabled = next)
    }

    fun cycleRepeatMode() {
        val c = controller ?: return
        val next = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        c.repeatMode = next
        _state.value = _state.value.copy(repeatMode = next)
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        controller?.setPlaybackSpeed(clamped)
        _state.value = _state.value.copy(playbackSpeed = clamped)
    }

    fun startSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        if (minutes <= 0) {
            _state.value = _state.value.copy(sleepTimerRemainingSec = 0)
            return
        }
        var remaining = minutes * 60
        _state.value = _state.value.copy(sleepTimerRemainingSec = remaining)
        sleepJob = scope.launch {
            while (remaining > 0) {
                delay(1000L)
                remaining--
                _state.value = _state.value.copy(sleepTimerRemainingSec = remaining)
            }
            controller?.pause()
        }
    }

    fun clearError() {
        _state.value = _state.value.copy(errorMessage = null)
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                controller?.let { c ->
                    _state.value = _state.value.copy(
                        positionMs = c.currentPosition.coerceAtLeast(0L),
                        durationMs = c.duration.coerceAtLeast(_state.value.currentTrack?.durationMs ?: 0L)
                    )
                }
                delay(250L)
            }
        }
    }

    private fun Track.toMediaItem(): MediaItem =
        MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(Uri.parse(contentUri))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    .setArtworkUri(artworkUri?.let(Uri::parse))
                    .build()
            )
            .build()

    fun release() {
        progressJob?.cancel()
        sleepJob?.cancel()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
    }
}

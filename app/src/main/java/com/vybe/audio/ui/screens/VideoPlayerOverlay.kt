package com.vybe.audio.ui.screens

import android.net.Uri
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.vybe.audio.core.designsystem.VybePillButton
import com.vybe.audio.core.designsystem.VybeStatusBadge
import com.vybe.audio.core.error.VybeErrorMapper
import com.vybe.audio.core.model.VideoItem

@androidx.annotation.OptIn(UnstableApi::class)
enum class VideoScaleMode(
    val label: String,
    val description: String,
    val resizeMode: Int
) {
    FIT(
        label = "Fit",
        description = "Original aspect ratio, no cropping",
        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
    ),
    ZOOM(
        label = "Zoom",
        description = "Crop edges to fill screen",
        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    ),
    FILL(
        label = "Fill",
        description = "Stretch to fill screen",
        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
    ),
    FIXED_WIDTH(
        label = "Width",
        description = "Match screen width",
        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
    ),
    FIXED_HEIGHT(
        label = "Height",
        description = "Match screen height",
        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT
    );

    fun next(): VideoScaleMode {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

private fun formatVideoErrorMessage(error: PlaybackException): String =
    VybeErrorMapper.fromPlaybackException(error, isVideo = true)

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun VideoPlayerOverlay(
    video: VideoItem,
    hasLinkedAudio: Boolean,
    onContinueAsAudio: (positionMs: Long) -> Unit,
    onExtractAudio: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var speed by remember { mutableFloatStateOf(1.0f) }
    var scaleMode by remember { mutableStateOf(VideoScaleMode.FIT) }
    var isBuffering by remember { mutableStateOf(true) }
    var errorMessage by remember(video.id) { mutableStateOf<String?>(null) }
    var showScaleMenu by remember { mutableStateOf(true) }

    val exoPlayer = remember(video.id) {
        ExoPlayer.Builder(context).build().apply {
            if (video.contentUri.isBlank()) {
                errorMessage = "Invalid video source: missing file URI."
                isBuffering = false
            } else {
                runCatching {
                    val uri = Uri.parse(video.contentUri)
                    setMediaItem(MediaItem.fromUri(uri))
                    prepare()
                    playWhenReady = true
                }.onFailure { err ->
                    errorMessage = VybeErrorMapper.toUserMessage(err, "Unable to initialize video playback.")
                    isBuffering = false
                }
            }
        }
    }

    DisposableEffect(exoPlayer, video.id) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING && errorMessage == null
                if (playbackState == Player.STATE_READY) {
                    errorMessage = null
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                errorMessage = formatVideoErrorMessage(error)
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            runCatching { exoPlayer.release() }
        }
    }

    fun retryPlayback() {
        if (video.contentUri.isBlank()) {
            errorMessage = "Invalid video source: missing file URI."
            return
        }
        errorMessage = null
        isBuffering = true
        runCatching {
            val uri = Uri.parse(video.contentUri)
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            exoPlayer.setMediaItem(MediaItem.fromUri(uri))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        }.onFailure { err ->
            isBuffering = false
            errorMessage = VybeErrorMapper.toUserMessage(err, "Unable to restart video playback.")
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = true
                        resizeMode = scaleMode.resizeMode
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { playerView ->
                    if (playerView.resizeMode != scaleMode.resizeMode) {
                        playerView.resizeMode = scaleMode.resizeMode
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Buffering indicator
            if (isBuffering && errorMessage == null) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = Color.White,
                    strokeWidth = 2.dp
                )
            }

            // Full error overlay (English only)
            errorMessage?.let { message ->
                Surface(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 28.dp)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF141414).copy(alpha = 0.96f),
                    tonalElevation = 0.dp
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = "Playback error",
                            tint = Color.White,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "Playback Error",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFB5B5B5),
                            textAlign = TextAlign.Center
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            VybePillButton(
                                label = "Close",
                                active = false,
                                onClick = onDismiss,
                                modifier = Modifier.weight(1f)
                            )
                            VybePillButton(
                                label = "Retry",
                                active = true,
                                onClick = { retryPlayback() },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Top monochrome overlay bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.6f))
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close video", tint = Color.White)
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    VybeStatusBadge(text = "${video.resolutionLabel} · ${scaleMode.label}")
                }
                VybePillButton(
                    label = scaleMode.label,
                    active = scaleMode != VideoScaleMode.FIT,
                    onClick = { scaleMode = scaleMode.next() }
                )
                VybePillButton(
                    label = "${"%.2f".format(speed)}x",
                    active = speed != 1.0f,
                    onClick = {
                        speed = when {
                            speed < 1.0f -> 1.0f
                            speed < 1.5f -> 1.5f
                            speed < 2.0f -> 2.0f
                            else -> 0.75f
                        }
                        runCatching { exoPlayer.setPlaybackSpeed(speed) }
                    }
                )
            }

            // Bottom scale options + Video -> Audio switch bar
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.7f))
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (showScaleMenu) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ASPECT",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF9E9E9E),
                            modifier = Modifier.padding(end = 2.dp)
                        )
                        VideoScaleMode.entries.forEach { mode ->
                            VybePillButton(
                                label = mode.label,
                                active = scaleMode == mode,
                                onClick = { scaleMode = mode }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasLinkedAudio) {
                        VybePillButton(
                            label = "Continue as Audio",
                            active = true,
                            onClick = {
                                val pos = runCatching { exoPlayer.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
                                runCatching { exoPlayer.pause() }
                                onContinueAsAudio(pos)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    VybePillButton(
                        label = "Extract Audio",
                        active = !hasLinkedAudio,
                        onClick = onExtractAudio,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { showScaleMenu = !showScaleMenu }) {
                        Icon(
                            imageVector = if (showScaleMenu) Icons.Rounded.AspectRatio else Icons.Rounded.FitScreen,
                            contentDescription = "Toggle aspect ratio options",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}

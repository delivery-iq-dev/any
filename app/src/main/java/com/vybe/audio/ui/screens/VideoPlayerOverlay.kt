package com.vybe.audio.ui.screens

import android.net.Uri
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.vybe.audio.core.designsystem.VybePillButton
import com.vybe.audio.core.designsystem.VybeStatusBadge
import com.vybe.audio.core.designsystem.VybeThemeAccess
import com.vybe.audio.core.model.VideoItem

@Composable
fun VideoPlayerOverlay(
    video: VideoItem,
    hasLinkedAudio: Boolean,
    onContinueAsAudio: (positionMs: Long) -> Unit,
    onExtractAudio: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = VybeThemeAccess.colors
    var speed by remember { mutableFloatStateOf(1.0f) }

    val exoPlayer = remember(video.id) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.parse(video.contentUri)))
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(video.id) {
        onDispose { exoPlayer.release() }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = true
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Top monochrome overlay bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close video", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(video.title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1)
                    VybeStatusBadge(text = video.resolutionLabel)
                }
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
                        exoPlayer.setPlaybackSpeed(speed)
                    }
                )
            }

            // Bottom contextual Video -> Audio switch bar
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (hasLinkedAudio) {
                    VybePillButton(
                        label = "Continue as Audio",
                        active = true,
                        onClick = {
                            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                            exoPlayer.pause()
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
            }
        }
    }
}

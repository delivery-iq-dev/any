package com.vybe.audio.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.vybe.audio.core.designsystem.*
import com.vybe.audio.core.model.LyricsStatus
import com.vybe.audio.ui.VybeViewModel

@Composable
fun FullPlayerOverlay(
    viewModel: VybeViewModel,
    ambientColor: Color?,
    onDismiss: () -> Unit,
    onOpenSoundLab: () -> Unit
) {
    val colors = VybeThemeAccess.colors
    val playback by viewModel.playbackState.collectAsState()
    val waveform by viewModel.activeWaveform.collectAsState()
    val lyrics by viewModel.lyrics.collectAsState()
    val dsp by viewModel.dspState.collectAsState()
    val spectrum by viewModel.spectrumLevels.collectAsState()
    val liveWave by viewModel.waveformSamples.collectAsState()
    val vizConfig by viewModel.visualizerConfig.collectAsState()
    var showVisualizer by remember { mutableStateOf(false) }
    var showVizStudio by remember { mutableStateOf(false) }

    val track = playback.currentTrack ?: return
    var showLyrics by remember { mutableStateOf(false) }
    var editingLyrics by remember { mutableStateOf(false) }
    var lyricsDraft by remember { mutableStateOf("") }

    val progress = if (playback.durationMs > 0) playback.positionMs.toFloat() / playback.durationMs else 0f
    val bgBrush = Brush.verticalGradient(
        colors = listOf(
            ambientColor?.copy(alpha = 0.25f) ?: colors.ambientGlow,
            colors.background,
            colors.background
        )
    )

    Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Collapse", tint = colors.textPrimary, modifier = Modifier.size(30.dp))
                }
                VybeStatusBadge(
                    text = if (dsp.globalBypass) "DIRECT SIGNAL" else "SOUND LAB · ${dsp.activeModuleCount} FX",
                    highlighted = !dsp.globalBypass && dsp.activeModuleCount > 0
                )
                IconButton(onClick = onOpenSoundLab) {
                    Icon(Icons.Rounded.Tune, contentDescription = "Sound Lab", tint = colors.accent)
                }
            }

            Spacer(Modifier.height(18.dp))

            // Artwork or Lyrics View
            if (showVisualizer) {
                VybeSurfaceCard(
                    modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                    onClick = { showVizStudio = true }
                ) {
                    VybeVisualizerCanvas(
                        spectrum = spectrum,
                        waveform = liveWave,
                        config = vizConfig,
                        isPlaying = playback.isPlaying,
                        modifier = Modifier.fillMaxSize().weight(1f)
                    )
                    Text("TAP TO CUSTOMIZE · ${vizConfig.style.displayName.uppercase()}", style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                }
            } else if (!showLyrics) {
                AsyncImage(
                    model = track.artworkUri,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(22.dp))
                        .background(colors.surface)
                        .border(0.75.dp, colors.border, RoundedCornerShape(22.dp))
                )
            } else {
                VybeSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("LYRICS · ${lyrics.source.ifEmpty { "OFFLINE" }}", style = MaterialTheme.typography.labelLarge, color = colors.textTertiary)
                        TextButton(onClick = { editingLyrics = !editingLyrics }) {
                            Text(if (editingLyrics) "CANCEL" else "EDIT", color = colors.accent, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    if (editingLyrics) {
                        OutlinedTextField(
                            value = lyricsDraft,
                            onValueChange = { lyricsDraft = it },
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            placeholder = { Text("Paste LRC or plain lyrics…") }
                        )
                        Button(onClick = {
                            viewModel.saveManualLyrics(track.id, lyricsDraft)
                            editingLyrics = false
                        }) { Text("Save Offline") }
                    } else {
                        Spacer(Modifier.height(8.dp))
                        if (lyrics.status == LyricsStatus.UNAVAILABLE || lyrics.status == LyricsStatus.FAILED) {
                            Text(lyrics.message ?: "No lyrics available.", color = colors.textTertiary, style = MaterialTheme.typography.bodyLarge)
                        } else {
                            lyrics.lines.take(12).forEach { line ->
                                Text(line.text, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, modifier = Modifier.padding(vertical = 3.dp))
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(22.dp))

            // Metadata
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(2.dp))
                    Text("${track.artist} — ${track.album}", style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.technicalLabel, style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                }
                IconButton(onClick = { viewModel.toggleFavorite(track) }) {
                    Icon(
                        imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (track.isFavorite) colors.accent else colors.textSecondary
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // Interactive Waveform Scrubber
            VybeWaveformScrubber(
                amplitudes = waveform,
                progress = progress,
                onSeek = { ratio -> viewModel.seekTo((ratio * playback.durationMs).toLong()) }
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatMs(playback.positionMs), style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                Text(formatMs(playback.durationMs), style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
            }

            Spacer(Modifier.height(18.dp))

            // Main Transport Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { viewModel.toggleShuffle() }) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle", tint = if (playback.shuffleEnabled) colors.accent else colors.textTertiary)
                }
                IconButton(onClick = { viewModel.skipPrevious() }) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = colors.textPrimary, modifier = Modifier.size(34.dp))
                }
                IconButton(
                    onClick = { viewModel.togglePlayPause() },
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(colors.accent)
                ) {
                    Icon(
                        imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = colors.onAccent,
                        modifier = Modifier.size(34.dp)
                    )
                }
                IconButton(onClick = { viewModel.skipNext() }) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = colors.textPrimary, modifier = Modifier.size(34.dp))
                }
                IconButton(onClick = { viewModel.cycleRepeat() }) {
                    Icon(
                        imageVector = if (playback.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = "Repeat",
                        tint = if (playback.repeatMode != Player.REPEAT_MODE_OFF) colors.accent else colors.textTertiary
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            // Bottom utility bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                VybePillButton(label = if (showVisualizer) "Artwork" else "Visualizer", active = showVisualizer, onClick = { showVisualizer = !showVisualizer; if (showVisualizer) showLyrics = false })
                VybePillButton(label = if (showLyrics) "Artwork" else "Lyrics", active = showLyrics, onClick = { showLyrics = !showLyrics; if (showLyrics) showVisualizer = false })
                VybePillButton(label = "${"%.1f".format(playback.playbackSpeed)}x", active = playback.playbackSpeed != 1f, onClick = {
                    val next = when {
                        playback.playbackSpeed < 1.0f -> 1.0f
                        playback.playbackSpeed < 1.25f -> 1.25f
                        playback.playbackSpeed < 1.5f -> 1.5f
                        else -> 0.8f
                    }
                    viewModel.setPlaybackSpeed(next)
                })
                VybePillButton(
                    label = if (playback.sleepTimerRemainingSec > 0) "${playback.sleepTimerRemainingSec / 60}m" else "Sleep",
                    active = playback.sleepTimerRemainingSec > 0,
                    onClick = {
                        viewModel.startSleepTimer(if (playback.sleepTimerRemainingSec > 0) 0 else 30)
                    }
                )
            }
        }
    }

    if (showVizStudio) {
        VisualizerStudioSheet(
            config = vizConfig,
            spectrum = spectrum,
            waveform = liveWave,
            isPlaying = playback.isPlaying,
            onUpdate = { viewModel.updateVisualizerConfig(it) },
            onDismiss = { showVizStudio = false }
        )
    }

}


private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    return "%d:%02d".format(totalSec / 60, totalSec % 60)
}

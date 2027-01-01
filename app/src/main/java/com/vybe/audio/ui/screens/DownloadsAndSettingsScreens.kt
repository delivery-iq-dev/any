package com.vybe.audio.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.vybe.audio.core.designsystem.*
import com.vybe.audio.core.model.*
import com.vybe.audio.ui.VybeViewModel

@Composable
fun DownloadsScreen(viewModel: VybeViewModel) {
    val colors = VybeThemeAccess.colors
    val jobs by viewModel.extractionJobs.collectAsState()
    val managedFiles by viewModel.managedFiles.collectAsState()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { viewModel.queueVideoForExtraction(it) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            VybeSectionHeader(
                title = "Downloads & Studio Files",
                subtitle = "Video-to-audio extraction & exported renders"
            )
        }

        item {
            VybeSurfaceCard(elevated = true, onClick = { picker.launch(arrayOf("video/*")) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.VideoFile, contentDescription = null, tint = colors.accent, modifier = Modifier.size(30.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Extract Audio from Video", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                        Text("Pick local video files to extract clean audio streams via MediaExtractor/Muxer. DRM-protected streams are unsupported.", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                    }
                    Icon(Icons.Rounded.Add, contentDescription = "Pick video", tint = colors.accent)
                }
            }
        }

        if (jobs.isNotEmpty()) {
            item { Text("EXTRACTION QUEUE", style = MaterialTheme.typography.labelLarge, color = colors.textTertiary) }
            items(jobs, key = { it.id }) { job ->
                VybeSurfaceCard {
                    Text(job.sourceName, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Text("${job.audioCodecInfo} · ${job.durationMs / 1000}s", style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                    Spacer(Modifier.height(8.dp))
                    when (job.status) {
                        ExtractionStatus.PENDING -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { viewModel.startExtraction(job.id, AudioFormat.M4A, job.outputFileName, 0L, 0L) }) {
                                    Text("Extract M4A")
                                }
                            }
                        }
                        ExtractionStatus.RUNNING -> {
                            LinearProgressIndicator(progress = { job.progress }, modifier = Modifier.fillMaxWidth(), color = colors.accent)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text("${(job.progress * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                                TextButton(onClick = { viewModel.cancelExtraction(job.id) }) { Text("CANCEL", color = colors.accent) }
                            }
                        }
                        ExtractionStatus.COMPLETED -> VybeStatusBadge("Completed · ${job.outputPath?.substringAfterLast('/')}", highlighted = true)
                        ExtractionStatus.CANCELLED -> VybeStatusBadge("Cancelled")
                        ExtractionStatus.FAILED -> Text(job.errorMessage ?: "Extraction failed", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        item { VybeSectionHeader("Managed Files", subtitle = "${managedFiles.size} extracted / edited exports") }
        items(managedFiles, key = { it.path }) { f ->
            VybeSurfaceCard {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(f.displayName, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Text("${f.category} · ${f.format} · ${f.sizeBytes / 1024} KB", style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                    }
                    IconButton(onClick = { viewModel.deleteManagedFile(f.path) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = colors.textSecondary)
                    }
                }
            }
        }

        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
fun SettingsScreen(viewModel: VybeViewModel) {
    val colors = VybeThemeAccess.colors
    val prefs by viewModel.preferences.collectAsState()
    val context = LocalContext.current
    var activeIcon by remember { mutableStateOf(VybeAppIconManager.getActiveIcon(context)) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            VybeSectionHeader("Settings", subtitle = "Theme engine, audio preferences & performance")
        }

        item {
            VybeSurfaceCard {
                Text("THEME ENGINE", style = MaterialTheme.typography.labelLarge, color = colors.textTertiary)
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(VybeThemeMode.entries) { mode ->
                        VybePillButton(mode.displayName, prefs.themeMode == mode, { viewModel.setThemeMode(mode) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(prefs.themeMode.subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
            }
        }


        item {
            VybeSurfaceCard {
                Text("APP ICON (BLACK EDITIONS)", style = MaterialTheme.typography.labelLarge, color = colors.textTertiary)
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(VybeAppIcon.entries) { icon ->
                        VybePillButton(icon.displayName, activeIcon == icon, {
                            VybeAppIconManager.setActiveIcon(context, icon)
                            activeIcon = icon
                        })
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("Launcher updates the icon in a few seconds.", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
            }
        }

        item {
            VybeSurfaceCard {
                Text("ARTWORK BACKGROUND", style = MaterialTheme.typography.labelLarge, color = colors.textTertiary)
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ArtworkBackgroundMode.entries) { mode ->
                        VybePillButton(mode.displayName, prefs.artworkBackgroundMode == mode, { viewModel.setArtworkBgMode(mode) })
                    }
                }
            }
        }

        item {
            VybeSurfaceCard {
                Text("MOTION & PERFORMANCE", style = MaterialTheme.typography.labelLarge, color = colors.textTertiary)
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AnimationIntensity.entries) { level ->
                        VybePillButton(level.displayName, prefs.animationIntensity == level, { viewModel.setAnimationIntensity(level) })
                    }
                }
            }
        }

        item {
            VybeSurfaceCard {
                Text("PLAYBACK & LIBRARY", style = MaterialTheme.typography.labelLarge, color = colors.textTertiary)
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Gapless Playback", style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                    Switch(checked = prefs.gaplessPlayback, onCheckedChange = { viewModel.setGapless(it) })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Audio Normalization", style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                    Switch(checked = prefs.normalizeAudio, onCheckedChange = { viewModel.setNormalize(it) })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto-Scan on Launch", style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                    Switch(checked = prefs.autoScanOnLaunch, onCheckedChange = { viewModel.setAutoScan(it) })
                }
            }
        }

        item {
            VybeSurfaceCard {
                Text("AUDIO HONESTY & PRIVACY", style = MaterialTheme.typography.labelLarge, color = colors.textTertiary)
                Spacer(Modifier.height(6.dp))
                Text(
                    "All DSP processing runs locally in-memory on 16-bit PCM frames via ExoPlayer's AudioSink. Actual output resolution depends on your Android device DAC and Bluetooth codec.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }
        }

        item { Spacer(Modifier.height(80.dp)) }
    }
}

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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.vybe.audio.core.designsystem.*
import com.vybe.audio.core.model.*
import com.vybe.audio.data.local.entity.ManagedFileEntity
import com.vybe.audio.ui.VybeViewModel

@Composable
fun DownloadsScreen(viewModel: VybeViewModel) {
    val context = LocalContext.current
    val colors = VybeThemeAccess.colors
    val jobs by viewModel.extractionJobs.collectAsState()
    val managedFiles by viewModel.managedFiles.collectAsState()
    var selectedFilter by remember { mutableStateOf("All") }
    var renameTarget by remember { mutableStateOf<ManagedFileEntity?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<ManagedFileEntity?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { viewModel.queueVideoForExtraction(it) }
    }

    val filteredFiles = remember(managedFiles, selectedFilter) {
        if (selectedFilter == "All") managedFiles
        else managedFiles.filter { it.category.equals(selectedFilter, ignoreCase = true) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Downloads", style = MaterialTheme.typography.headlineLarge, color = colors.textPrimary)
                    Text("${managedFiles.size} audio file(s)", style = MaterialTheme.typography.bodyMedium, color = colors.textTertiary)
                }
                VybePillButton(
                    label = "+ Video",
                    active = true,
                    onClick = { picker.launch(arrayOf("video/*")) }
                )
            }
        }

        // Category filters
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("All", "Extracted", "Edited", "Processed")) { tab ->
                    VybePillButton(label = tab, active = selectedFilter == tab, onClick = { selectedFilter = tab })
                }
            }
        }

        // Active / Pending Extraction Queue (only shown when non-empty)
        if (jobs.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("QUEUE", style = MaterialTheme.typography.labelLarge, color = colors.textTertiary)
                    if (jobs.any { it.status == ExtractionStatus.COMPLETED || it.status == ExtractionStatus.FAILED || it.status == ExtractionStatus.CANCELLED }) {
                        TextButton(onClick = { viewModel.clearCompletedExtractions() }) {
                            Text("CLEAR", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
                        }
                    }
                }
            }
            items(jobs, key = { it.id }) { job ->
                VybeSurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(job.sourceName, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${job.durationMs / 1000}s · ${job.outputFormat.name}", style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                        }
                        when (job.status) {
                            ExtractionStatus.PENDING -> {
                                VybePillButton("Extract", active = true, onClick = {
                                    viewModel.startExtraction(job.id, AudioFormat.M4A, job.outputFileName, 0L, 0L)
                                })
                            }
                            ExtractionStatus.RUNNING -> {
                                TextButton(onClick = { viewModel.cancelExtraction(job.id) }) {
                                    Text("CANCEL", color = colors.accent, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                            ExtractionStatus.COMPLETED -> VybeStatusBadge("DONE", highlighted = true)
                            ExtractionStatus.CANCELLED -> VybeStatusBadge("CANCELLED")
                            ExtractionStatus.FAILED -> VybeStatusBadge("FAILED")
                        }
                    }
                    if (job.status == ExtractionStatus.RUNNING) {
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(progress = { job.progress }, modifier = Modifier.fillMaxWidth(), color = colors.accent)
                    }
                    if (job.status == ExtractionStatus.FAILED && !job.errorMessage.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(job.errorMessage, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        // Playable, controllable audio files
        if (filteredFiles.isEmpty()) {
            item {
                VybeSurfaceCard(onClick = { picker.launch(arrayOf("video/*")) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.VideoFile, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("No files yet", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            Text("Tap + Video to extract audio or export from Sound Lab.", style = MaterialTheme.typography.bodyMedium, color = colors.textTertiary)
                        }
                    }
                }
            }
        } else {
            items(filteredFiles, key = { it.path }) { f ->
                VybeSurfaceCard(onClick = { viewModel.playManagedFile(f) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        IconButton(onClick = { viewModel.playManagedFile(f) }) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = colors.accent)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(f.displayName, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${f.format} · ${f.sizeBytes / 1024} KB · ${f.durationMs / 1000}s", style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                        }
                        IconButton(onClick = { viewModel.shareFileByPath(context, f.path, "audio/*") }) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share", tint = colors.textSecondary)
                        }
                        IconButton(onClick = {
                            renameText = f.displayName.substringBeforeLast('.')
                            renameTarget = f
                        }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Rename", tint = colors.textSecondary)
                        }
                        IconButton(onClick = { deleteTarget = f }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = colors.textTertiary)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(80.dp)) }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename file") },
            text = {
                OutlinedTextField(value = renameText, onValueChange = { renameText = it }, singleLine = true, label = { Text("Filename") })
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.renameManagedFile(target, renameText)
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete '${target.displayName}'?") },
            text = { Text("This permanently deletes the file from Vybe.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteManagedFile(target.path)
                    deleteTarget = null
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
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



        if (prefs.themeMode == VybeThemeMode.CUSTOM) {
            item {
                val cfg = prefs.customTheme
                VybeSurfaceCard(elevated = true) {
                    Text("CUSTOM THEME COLORS", style = MaterialTheme.typography.labelLarge, color = colors.textTertiary)
                    Spacer(Modifier.height(10.dp))
                    Text("Starter Palettes", style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val starters = listOf(
                            "Monolith" to CustomThemeConfig(0xFF050505, 0xFF161616, 0xFFF5F5F5, 0xFFC7C7C7, 1f),
                            "Warm Bone" to CustomThemeConfig(0xFF0E0D0B, 0xFF1C1A16, 0xFFF2ECE2, 0xFFD9C7A3, 0.85f),
                            "Slate Mist" to CustomThemeConfig(0xFF0A0D10, 0xFF151B20, 0xFFE8EEF2, 0xFF9EB3C2, 0.9f),
                            "Carbon Rose" to CustomThemeConfig(0xFF0B0809, 0xFF1B1416, 0xFFF5ECEF, 0xFFD4A5B2, 0.8f),
                            "Deep Forest" to CustomThemeConfig(0xFF070B09, 0xFF121A16, 0xFFEAF2ED, 0xFF8FB89E, 0.8f),
                            "Amber Ink" to CustomThemeConfig(0xFF0A0805, 0xFF1A150E, 0xFFF5EFE4, 0xFFE0B06A, 0.9f)
                        )
                        items(starters) { (name, palette) ->
                            VybePillButton(name, false, { viewModel.setCustomTheme(palette) })
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    CustomColorChannelEditor("Background", cfg.backgroundHex) { viewModel.setCustomTheme(cfg.copy(backgroundHex = it)) }
                    Spacer(Modifier.height(10.dp))
                    CustomColorChannelEditor("Surface / Cards", cfg.surfaceHex) { viewModel.setCustomTheme(cfg.copy(surfaceHex = it)) }
                    Spacer(Modifier.height(10.dp))
                    CustomColorChannelEditor("Text & Typography", cfg.textHex) { viewModel.setCustomTheme(cfg.copy(textHex = it)) }
                    Spacer(Modifier.height(10.dp))
                    CustomColorChannelEditor("Accent Color", cfg.accentHex) { viewModel.setCustomTheme(cfg.copy(accentHex = it)) }
                    Spacer(Modifier.height(10.dp))
                    VybePrecisionSlider(
                        label = "Ambient Glow Intensity",
                        value = cfg.visualIntensity,
                        valueRange = 0f..1.5f,
                        onValueChange = { viewModel.setCustomTheme(cfg.copy(visualIntensity = it)) },
                        valueText = "${(cfg.visualIntensity * 100).toInt()}%"
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { viewModel.setCustomTheme(CustomThemeConfig()) }) {
                        Text("RESET TO OBSIDIAN DEFAULT", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
                    }
                }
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
            val hp by viewModel.headphoneSettings.collectAsState()
            var editBluetooth by remember { mutableStateOf(true) }
            val profile = if (editBluetooth) hp.bluetooth else hp.wired
            VybeSurfaceCard {
                Text("HEADPHONE CONTROLS", style = MaterialTheme.typography.labelLarge, color = colors.textTertiary)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VybePillButton("Bluetooth", editBluetooth, { editBluetooth = true })
                    VybePillButton("Wired", !editBluetooth, { editBluetooth = false })
                }
                Spacer(Modifier.height(10.dp))
                Text("Single Press: ${profile.singlePress.displayName}", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                Text("Double Press: ${profile.doublePress.displayName}", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                Text("Triple Press: ${profile.triplePress.displayName}", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto-Pause on Disconnect", style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                    Switch(checked = profile.autoPauseOnDisconnect, onCheckedChange = { checked ->
                        val updated = profile.copy(autoPauseOnDisconnect = checked)
                        viewModel.updateHeadphoneSettings(if (editBluetooth) hp.copy(bluetooth = updated) else hp.copy(wired = updated))
                    })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto-Resume on Reconnect", style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                    Switch(checked = profile.autoResumeOnReconnect, onCheckedChange = { checked ->
                        val updated = profile.copy(autoResumeOnReconnect = checked)
                        viewModel.updateHeadphoneSettings(if (editBluetooth) hp.copy(bluetooth = updated) else hp.copy(wired = updated))
                    })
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Keep playing on swipe", style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                        Text(
                            "Keep audio playing when the app is swiped away from recents",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textTertiary
                        )
                    }
                    Switch(checked = prefs.keepPlayingOnSwipe, onCheckedChange = { viewModel.setKeepPlayingOnSwipe(it) })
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

@Composable
private fun CustomColorChannelEditor(
    label: String,
    colorLong: Long,
    onColorChange: (Long) -> Unit
) {
    val colors = VybeThemeAccess.colors
    val r = ((colorLong shr 16) and 0xFF).toFloat()
    val g = ((colorLong shr 8) and 0xFF).toFloat()
    val b = (colorLong and 0xFF).toFloat()
    val hex = "#%06X".format(colorLong and 0xFFFFFF)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color(colorLong))
                    .border(1.dp, colors.border, CircleShape)
            )
            Text(label, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, modifier = Modifier.weight(1f))
            Text(hex, style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Slider(
                value = r,
                onValueChange = { nr -> onColorChange((0xFFL shl 24) or (nr.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()) },
                valueRange = 0f..255f,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(thumbColor = Color(0xFFFF6B6B), activeTrackColor = Color(0xFFFF6B6B))
            )
            Slider(
                value = g,
                onValueChange = { ng -> onColorChange((0xFFL shl 24) or (r.toLong() shl 16) or (ng.toLong() shl 8) or b.toLong()) },
                valueRange = 0f..255f,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(thumbColor = Color(0xFF6BCB77), activeTrackColor = Color(0xFF6BCB77))
            )
            Slider(
                value = b,
                onValueChange = { nb -> onColorChange((0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or nb.toLong()) },
                valueRange = 0f..255f,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(thumbColor = Color(0xFF4D96FF), activeTrackColor = Color(0xFF4D96FF))
            )
        }
    }
}

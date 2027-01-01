package com.vybe.audio.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.vybe.audio.core.model.Track
import com.vybe.audio.core.designsystem.*
import com.vybe.audio.ui.VybeViewModel

@Composable
fun LibraryScreen(viewModel: VybeViewModel) {
    val colors = VybeThemeAccess.colors
    val context = LocalContext.current
    val tracks by viewModel.tracks.collectAsState()
    val videos by viewModel.videos.collectAsState()
    val relationships by viewModel.relationships.collectAsState()
    val duplicateGroups by viewModel.duplicateGroups.collectAsState()
    val activeVideo by viewModel.activeVideo.collectAsState()
    var pendingDeleteTrack by remember { mutableStateOf<Track?>(null) }
    val albums by viewModel.albums.collectAsState()
    val artists by viewModel.artists.collectAsState()
    val excludedFolders by viewModel.excludedFolders.collectAsState()
    val scanProgress by viewModel.scanProgress.collectAsState()
    val playback by viewModel.playbackState.collectAsState()

    var selectedTab by remember { mutableStateOf("Tracks") }
    var searchQuery by remember { mutableStateOf("") }

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.scanLibrary(full = true)
    }

    val filteredTracks = remember(tracks, searchQuery) {
        if (searchQuery.isBlank()) tracks
        else tracks.filter {
            it.title.contains(searchQuery, true) ||
                it.artist.contains(searchQuery, true) ||
                it.album.contains(searchQuery, true)
        }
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
                    Text("Library", style = MaterialTheme.typography.headlineLarge, color = colors.textPrimary)
                    Text("${tracks.size} indexed files · ${albums.size} albums", style = MaterialTheme.typography.bodyMedium, color = colors.textTertiary)
                }
                Row {
                    IconButton(onClick = { permissionLauncher.launch(audioPermission) }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Scan library", tint = colors.accent)
                    }
                }
            }
        }

        if (scanProgress.isScanning) {
            item {
                VybeSurfaceCard(elevated = true) {
                    Text("SCANNING DEVICE MEDIA", style = MaterialTheme.typography.labelLarge, color = colors.accent)
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = {
                            if (scanProgress.totalCount > 0) scanProgress.scannedCount.toFloat() / scanProgress.totalCount else 0f
                        },
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.accent,
                        trackColor = colors.border
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("${scanProgress.scannedCount}/${scanProgress.totalCount} · ${scanProgress.currentFile}", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search tracks, artists, albums…", color = colors.textTertiary) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.textTertiary) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.border,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                )
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("Tracks", "Albums", "Artists", "Videos", "Duplicates", "Folders")) { tab ->
                    VybePillButton(label = tab, active = selectedTab == tab, onClick = { selectedTab = tab })
                }
            }
        }

        when (selectedTab) {
            "Tracks" -> {
                if (filteredTracks.isEmpty()) {
                    item {
                        VybeSurfaceCard(onClick = { permissionLauncher.launch(audioPermission) }) {
                            Text("No tracks found", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            Text("Tap here to grant audio permission and scan device storage.", style = MaterialTheme.typography.bodyMedium, color = colors.textTertiary)
                        }
                    }
                } else {
                    items(filteredTracks, key = { it.id }) { track ->
                        CompactTrackRow(
                            track = track,
                            isCurrent = playback.currentTrack?.id == track.id,
                            onClick = { viewModel.playTrack(track, filteredTracks) },
                            onFavorite = { viewModel.toggleFavorite(track) }
                        )
                    }
                }
            }
            "Albums" -> {
                items(albums, key = { "${it.id}_${it.title}" }) { album ->
                    VybeSurfaceCard(onClick = {
                        val list = tracks.filter { it.albumId == album.id }
                        list.firstOrNull()?.let { viewModel.playTrack(it, list) }
                    }) {
                        Text(album.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Text("${album.artist} · ${album.trackCount} tracks", style = MaterialTheme.typography.bodyMedium, color = colors.textTertiary)
                    }
                }
            }
            "Artists" -> {
                items(artists, key = { it.name }) { artist ->
                    VybeSurfaceCard(onClick = {
                        val list = tracks.filter { it.artist == artist.name }
                        list.firstOrNull()?.let { viewModel.playTrack(it, list) }
                    }) {
                        Text(artist.name, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Text("${artist.albumCount} albums · ${artist.trackCount} tracks", style = MaterialTheme.typography.bodyMedium, color = colors.textTertiary)
                    }
                }
            }

            "Videos" -> {
                item {
                    VybePillButton(label = "Scan Device Videos", active = true, onClick = { viewModel.scanVideos() })
                }
                if (videos.isEmpty()) {
                    item {
                        VybeSurfaceCard(onClick = { viewModel.scanVideos() }) {
                            Text("No videos indexed yet", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            Text("Tap to discover local videos via MediaStore.", style = MaterialTheme.typography.bodyMedium, color = colors.textTertiary)
                        }
                    }
                } else {
                    items(videos, key = { it.id }) { video ->
                        val linked = relationships.any { it.videoId == video.id }
                        VybeSurfaceCard(onClick = { viewModel.openVideoPlayer(video) }) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(video.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                    Text("${video.resolutionLabel} · ${video.durationMs / 1000}s · ${video.sizeBytes / (1024 * 1024)} MB", style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                                }
                                if (linked) VybeStatusBadge("LINKED AUDIO", highlighted = true)
                            }
                        }
                    }
                }
            }
            "Duplicates" -> {
                item {
                    VybePillButton(label = "Run SHA-256 Duplicate Scan", active = true, onClick = { viewModel.runDuplicateScan() })
                }
                if (duplicateGroups.isEmpty()) {
                    item {
                        VybeSurfaceCard {
                            Text("No duplicate groups detected", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            Text("Run a scan to inspect exact hash, metadata, similar audio, and same-filename groups.", style = MaterialTheme.typography.bodyMedium, color = colors.textTertiary)
                        }
                    }
                } else {
                    items(duplicateGroups, key = { it.id }) { grp ->
                        VybeSurfaceCard {
                            VybeStatusBadge(grp.category.displayName, highlighted = true)
                            Spacer(Modifier.height(6.dp))
                            Text(grp.label, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            Spacer(Modifier.height(6.dp))
                            grp.tracks.forEach { t ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("${t.format.name} · ${t.bitrateKbps}k · ${t.filePath.substringAfterLast('/')}", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { pendingDeleteTrack = t }) {
                                        Text("DELETE", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            "Folders" -> {
                val folders = tracks.groupBy { it.folderPath }
                items(folders.entries.toList(), key = { it.key }) { (path, list) ->
                    VybeSurfaceCard(onClick = {
                        list.firstOrNull()?.let { viewModel.playTrack(it, list) }
                    }) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(path.substringAfterLast('/').ifEmpty { path }, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Text("${list.size} tracks · $path", style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                            }
                            TextButton(onClick = { viewModel.excludeFolder(path) }) {
                                Text("EXCLUDE", color = colors.textSecondary, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
                if (excludedFolders.isNotEmpty()) {
                    item {
                        Text("EXCLUDED FOLDERS", style = MaterialTheme.typography.labelLarge, color = colors.textTertiary)
                        excludedFolders.forEach { ex ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(ex, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, modifier = Modifier.weight(1f))
                                TextButton(onClick = { viewModel.includeFolder(ex) }) {
                                    Text("RESTORE", color = colors.accent)
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(80.dp)) }
    }

    pendingDeleteTrack?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTrack = null },
            title = { Text("Manage '${target.title}'") },
            text = { Text("Choose whether to remove this entry only from Vybe or delete the physical file from your device.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteTrack(context, target, deleteFromDevice = true)
                    pendingDeleteTrack = null
                }) { Text("Delete from Device", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.deleteTrack(context, target, deleteFromDevice = false)
                    pendingDeleteTrack = null
                }) { Text("Remove from Vybe Only") }
            }
        )
    }

    activeVideo?.let { vid ->
        val hasLinked = relationships.any { it.videoId == vid.id }
        VideoPlayerOverlay(
            video = vid,
            hasLinkedAudio = hasLinked,
            onContinueAsAudio = { posMs -> viewModel.continueVideoAsAudio(vid, posMs) },
            onExtractAudio = {
                viewModel.queueVideoForExtraction(android.net.Uri.parse(vid.contentUri))
                viewModel.closeVideoPlayer()
            },
            onDismiss = { viewModel.closeVideoPlayer() }
        )
    }

}

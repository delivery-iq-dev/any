package com.vybe.audio.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.vybe.audio.core.designsystem.*
import com.vybe.audio.core.model.Album
import com.vybe.audio.core.model.Artist
import com.vybe.audio.core.model.Track
import com.vybe.audio.core.model.VideoItem
import com.vybe.audio.ui.VybeViewModel

@Composable
fun LibraryScreen(
    viewModel: VybeViewModel,
    onOpenSoundLab: () -> Unit = {}
) {
    val context = LocalContext.current
    val colors = VybeThemeAccess.colors
    val tracks by viewModel.tracks.collectAsState()
    val albums by viewModel.albums.collectAsState()
    val artists by viewModel.artists.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    var activePlaylist by remember { mutableStateOf<com.vybe.audio.data.local.entity.PlaylistEntity?>(null) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var newPlaylistTitle by remember { mutableStateOf("") }
    val videos by viewModel.videos.collectAsState()
    val relationships by viewModel.relationships.collectAsState()
    val duplicateGroups by viewModel.duplicateGroups.collectAsState()
    val excludedFolders by viewModel.excludedFolders.collectAsState()
    val scanProgress by viewModel.scanProgress.collectAsState()
    val playback by viewModel.playbackState.collectAsState()
    val activeVideo by viewModel.activeVideo.collectAsState()

    var selectedTab by remember { mutableStateOf("Tracks") }
    var searchQuery by remember { mutableStateOf("") }
    var sortBy by remember { mutableStateOf("Title") }
    var filterBy by remember { mutableStateOf("All") }
    var showToolbarMenu by remember { mutableStateOf(false) }

    // Selection & modal state
    var selectMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var contextTrack by remember { mutableStateOf<Track?>(null) }
    var detailTrack by remember { mutableStateOf<Track?>(null) }
    var activeAlbum by remember { mutableStateOf<Album?>(null) }
    var activeArtist by remember { mutableStateOf<Artist?>(null) }
    var pendingDeleteTrack by remember { mutableStateOf<Track?>(null) }
    var renameTrack by remember { mutableStateOf<Track?>(null) }
    var renameText by remember { mutableStateOf("") }
    var assocTrack by remember { mutableStateOf<Track?>(null) }
    var showCreateAlbum by remember { mutableStateOf(false) }
    var newAlbumTitle by remember { mutableStateOf("") }
    var newAlbumArtist by remember { mutableStateOf("") }

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.scanLibrary(full = true)
    }
    val videoPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_VIDEO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val videoPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.scanVideos()
    }
    val directVideoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = assocTrack
        if (uri != null && target != null) {
            viewModel.associateVideoUriWithTrack(uri, uri.lastPathSegment?.substringAfterLast('/') ?: "video", target)
            assocTrack = null
        }
    }

    val displayedTracks = remember(tracks, searchQuery, sortBy, filterBy) {
        val base = tracks.filter { t ->
            val matchesQ = searchQuery.isBlank() || t.title.contains(searchQuery, true) || t.artist.contains(searchQuery, true) || t.album.contains(searchQuery, true)
            val matchesF = when (filterBy) {
                "Favorites" -> t.isFavorite
                "MP3", "FLAC", "WAV", "M4A", "OPUS", "OGG" -> t.format.name == filterBy
                "Extracted" -> t.sourceType == "EXTRACTED"
                else -> true
            }
            matchesQ && matchesF
        }
        when (sortBy) {
            "Artist" -> base.sortedBy { it.artist.lowercase() }
            "Album" -> base.sortedBy { it.album.lowercase() }
            "Date Added" -> base.sortedByDescending { it.dateAddedSec }
            "Duration" -> base.sortedByDescending { it.durationMs }
            "File Size" -> base.sortedByDescending { it.sizeBytes }
            "Recently Played" -> base.sortedByDescending { it.lastPlayedMs }
            else -> base.sortedBy { it.title.lowercase() }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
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
                        Text(if (selectMode) "${selectedIds.size} selected" else "Library", style = MaterialTheme.typography.headlineLarge, color = colors.textPrimary)
                        Text("${tracks.size} indexed files · ${albums.size} albums", style = MaterialTheme.typography.bodyMedium, color = colors.textTertiary)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (selectMode) {
                            TextButton(onClick = { selectMode = false; selectedIds = emptySet() }) {
                                Text("DONE", color = colors.accent, style = MaterialTheme.typography.labelLarge)
                            }
                        } else {
                            IconButton(onClick = { permissionLauncher.launch(audioPermission) }) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Scan library", tint = colors.accent)
                            }
                            Box {
                                IconButton(onClick = { showToolbarMenu = true }) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "Library menu", tint = colors.textSecondary)
                                }
                                DropdownMenu(expanded = showToolbarMenu, onDismissRequest = { showToolbarMenu = false }) {
                                    DropdownMenuItem(text = { Text("Select Multiple") }, onClick = { selectMode = true; showToolbarMenu = false })
                                    DropdownMenuItem(text = { Text("Create Album") }, onClick = { showCreateAlbum = true; showToolbarMenu = false })
                                    DropdownMenuItem(text = { Text("Sort: Title") }, onClick = { sortBy = "Title"; showToolbarMenu = false })
                                    DropdownMenuItem(text = { Text("Sort: Artist") }, onClick = { sortBy = "Artist"; showToolbarMenu = false })
                                    DropdownMenuItem(text = { Text("Sort: Date Added") }, onClick = { sortBy = "Date Added"; showToolbarMenu = false })
                                    DropdownMenuItem(text = { Text("Sort: Duration") }, onClick = { sortBy = "Duration"; showToolbarMenu = false })
                                    DropdownMenuItem(text = { Text("Filter: All") }, onClick = { filterBy = "All"; showToolbarMenu = false })
                                    DropdownMenuItem(text = { Text("Filter: Favorites") }, onClick = { filterBy = "Favorites"; showToolbarMenu = false })
                                    DropdownMenuItem(text = { Text("Filter: Extracted") }, onClick = { filterBy = "Extracted"; showToolbarMenu = false })
                                    DropdownMenuItem(text = { Text("Rescan Library") }, onClick = { permissionLauncher.launch(audioPermission); showToolbarMenu = false })
                                }
                            }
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
                            progress = { if (scanProgress.totalCount > 0) scanProgress.scannedCount.toFloat() / scanProgress.totalCount else 0f },
                            modifier = Modifier.fillMaxWidth(), color = colors.accent, trackColor = colors.border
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
                    items(listOf("Tracks", "Albums", "Artists", "Playlists", "Videos", "Duplicates", "Folders")) { tab ->
                        VybePillButton(label = tab, active = selectedTab == tab, onClick = { selectedTab = tab })
                    }
                }
            }

            when (selectedTab) {
                "Tracks" -> {
                    if (displayedTracks.isEmpty()) {
                        item {
                            VybeSurfaceCard(onClick = { permissionLauncher.launch(audioPermission) }) {
                                Text("No tracks found", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Text("Tap here to grant audio permission and scan device storage.", style = MaterialTheme.typography.bodyMedium, color = colors.textTertiary)
                            }
                        }
                    } else {
                        items(displayedTracks, key = { it.id }) { track ->
                            val isSel = selectedIds.contains(track.id)
                            CompactTrackRow(
                                track = track,
                                isCurrent = playback.currentTrack?.id == track.id,
                                isSelected = isSel,
                                onClick = {
                                    if (selectMode) {
                                        selectedIds = if (isSel) selectedIds - track.id else selectedIds + track.id
                                    } else {
                                        viewModel.playTrack(track, displayedTracks)
                                    }
                                },
                                onLongClick = {
                                    if (!selectMode) contextTrack = track
                                },
                                onMoreClick = { contextTrack = track },
                                onFavorite = { viewModel.toggleFavorite(track) }
                            )
                        }
                    }
                }
                "Albums" -> {
                    item {
                        VybePillButton("+ Create Album", active = true, onClick = { showCreateAlbum = true })
                    }
                    items(albums, key = { "${it.id}_${it.title}" }) { album ->
                        VybeSurfaceCard(onClick = { activeAlbum = album }) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(album.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                    Text("${album.artist} · ${album.trackCount} tracks", style = MaterialTheme.typography.bodyMedium, color = colors.textTertiary)
                                }
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.textTertiary)
                            }
                        }
                    }
                }
                "Artists" -> {
                    items(artists, key = { it.name }) { artist ->
                        VybeSurfaceCard(onClick = { activeArtist = artist }) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(artist.name, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                    Text("${artist.albumCount} albums · ${artist.trackCount} tracks", style = MaterialTheme.typography.bodyMedium, color = colors.textTertiary)
                                }
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.textTertiary)
                            }
                        }
                    }
                }
                "Playlists" -> {
                    playlistsTabItems(
                        playlists = playlists,
                        onCreateClick = { showCreatePlaylist = true },
                        onOpenPlaylist = { activePlaylist = it }
                    )
                }
                "Videos" -> {
                    item { VybePillButton(label = "Scan Device Videos", active = true, onClick = { videoPermLauncher.launch(videoPermission) }) }
                    if (videos.isEmpty()) {
                        item {
                            VybeSurfaceCard(onClick = { viewModel.scanVideos() }) {
                                Text("No videos indexed yet", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Text("Tap to discover local videos on your device.", style = MaterialTheme.typography.bodyMedium, color = colors.textTertiary)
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
                                    IconButton(onClick = {
                                        viewModel.queueVideoForExtraction(android.net.Uri.parse(video.contentUri))
                                    }) { Icon(Icons.Rounded.AudioFile, contentDescription = "Extract audio", tint = colors.accent) }
                                }
                            }
                        }
                    }
                }
                "Duplicates" -> {
                    item { VybePillButton(label = "Run SHA-256 Duplicate Scan", active = true, onClick = { viewModel.runDuplicateScan() }) }
                    if (duplicateGroups.isEmpty()) {
                        item {
                            VybeSurfaceCard {
                                Text("No duplicate groups detected", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Text("Scan to compare exact hashes, metadata, similar audio, and same filenames.", style = MaterialTheme.typography.bodyMedium, color = colors.textTertiary)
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
                        VybeSurfaceCard(onClick = { list.firstOrNull()?.let { viewModel.playTrack(it, list) } }) {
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
                                    TextButton(onClick = { viewModel.includeFolder(ex) }) { Text("RESTORE", color = colors.accent) }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(100.dp)) }
        }

        // Batch Selection bottom bar
        if (selectMode && selectedIds.isNotEmpty()) {
            val selectedTracks = tracks.filter { it.id in selectedIds }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(16.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.elevatedSurface)
                    .border(0.75.dp, colors.border, RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                TextButton(onClick = {
                    viewModel.batchDeleteTracks(context, selectedTracks, deleteFromDevice = false)
                    selectMode = false; selectedIds = emptySet()
                }) { Text("REMOVE", color = colors.textPrimary, style = MaterialTheme.typography.labelLarge) }
                TextButton(onClick = {
                    viewModel.batchDeleteTracks(context, selectedTracks, deleteFromDevice = true)
                    selectMode = false; selectedIds = emptySet()
                }) { Text("DELETE", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge) }
            }
        }
    }

    // Sheets & Dialogs
    contextTrack?.let { t ->
        TrackContextActionSheet(
            track = t,
            viewModel = viewModel,
            onDismiss = { contextTrack = null },
            onOpenDetails = { detailTrack = t },
            onOpenSoundLab = onOpenSoundLab,
            onRequestDelete = { pendingDeleteTrack = it },
            onRequestRename = { renameText = it.filePath.substringAfterLast('/').substringBeforeLast('.'); renameTrack = it },
            onRequestAssociateVideo = { assocTrack = it }
        )
    }

    detailTrack?.let { t ->
        TrackDetailAndEditSheet(track = t, viewModel = viewModel, onDismiss = { detailTrack = null })
    }

    activeAlbum?.let { a ->
        AlbumDetailSheet(album = a, allTracks = tracks, viewModel = viewModel, onDismiss = { activeAlbum = null })
    }

    activeArtist?.let { ar ->
        ArtistDetailSheet(artist = ar, allTracks = tracks, viewModel = viewModel, onDismiss = { activeArtist = null })
    }

    pendingDeleteTrack?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTrack = null },
            title = { Text("Manage '${target.title}'") },
            text = { Text("Remove this entry only from Vybe, or permanently delete the physical file from your device?") },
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

    renameTrack?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTrack = null },
            title = { Text("Rename file") },
            text = { OutlinedTextField(value = renameText, onValueChange = { renameText = it }, singleLine = true, label = { Text("Filename") }) },
            confirmButton = {
                TextButton(onClick = { viewModel.renameTrackPhysicalFile(target, renameText); renameTrack = null }) { Text("Rename") }
            },
            dismissButton = { TextButton(onClick = { renameTrack = null }) { Text("Cancel") } }
        )
    }

    assocTrack?.let { target ->
        AlertDialog(
            onDismissRequest = { assocTrack = null },
            title = { Text("Link Video") },
            text = {
                VybePillButton("Pick Video from Device", active = true, onClick = { directVideoPicker.launch(arrayOf("video/*")) })
                Spacer(Modifier.height(8.dp))
                if (videos.isNotEmpty()) {
                    Column {
                        videos.take(6).forEach { vid ->
                            TextButton(onClick = {
                                viewModel.associateVideoWithTrack(vid, target)
                                assocTrack = null
                            }) { Text(vid.title, maxLines = 1) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { assocTrack = null }) { Text("Close") } }
        )
    }

    if (showCreateAlbum) {
        AlertDialog(
            onDismissRequest = { showCreateAlbum = false },
            title = { Text("Create Album") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(newAlbumTitle, { newAlbumTitle = it }, label = { Text("Album title") }, singleLine = true)
                    OutlinedTextField(newAlbumArtist, { newAlbumArtist = it }, label = { Text("Album artist") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newAlbumTitle.isNotBlank()) viewModel.createCustomAlbum(newAlbumTitle, newAlbumArtist, 0, "")
                    newAlbumTitle = ""; newAlbumArtist = ""; showCreateAlbum = false
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateAlbum = false }) { Text("Cancel") } }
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

    activePlaylist?.let { pl ->
        PlaylistDetailSheet(playlist = pl, viewModel = viewModel, onDismiss = { activePlaylist = null })
    }

    if (showCreatePlaylist) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            title = { Text("New Playlist") },
            text = { OutlinedTextField(newPlaylistTitle, { newPlaylistTitle = it }, label = { Text("Playlist name") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    if (newPlaylistTitle.isNotBlank()) viewModel.createPlaylist(newPlaylistTitle)
                    newPlaylistTitle = ""; showCreatePlaylist = false
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreatePlaylist = false }) { Text("Cancel") } }
        )
    }

}

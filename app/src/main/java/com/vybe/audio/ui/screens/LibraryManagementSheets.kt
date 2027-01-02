package com.vybe.audio.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vybe.audio.core.designsystem.*
import com.vybe.audio.core.media.ArtworkStorageHelper
import com.vybe.audio.core.media.ExportMediaMode
import com.vybe.audio.core.model.*
import com.vybe.audio.ui.VybeViewModel

@Composable
fun TrackContextActionSheet(
    track: Track,
    viewModel: VybeViewModel,
    onDismiss: () -> Unit,
    onOpenDetails: () -> Unit,
    onOpenSoundLab: () -> Unit,
    onRequestDelete: (Track) -> Unit,
    onRequestRename: (Track) -> Unit,
    onRequestAssociateVideo: (Track) -> Unit
) {
    val context = LocalContext.current
    val colors = VybeThemeAccess.colors
    var showPlaylistDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    val artworkPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            val saved = ArtworkStorageHelper.persistArtworkUri(context, "track_${track.id}", it.toString())
            if (saved != null) viewModel.setCustomTrackArtwork(track.id, saved)
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.obsidian,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .navigationBarsPadding()
        ) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                AsyncImage(
                    model = track.artworkUri,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.elevatedSurface)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${track.artist} · ${track.format.name}", style = MaterialTheme.typography.bodyMedium, color = colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(14.dp))

            // Playback group
            Text("PLAYBACK", style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
            SheetActionRow(Icons.Rounded.PlayArrow, "Play") { viewModel.playTrack(track); onDismiss() }
            SheetActionRow(Icons.Rounded.PlaylistPlay, "Play Next") { viewModel.playNext(track); onDismiss() }
            SheetActionRow(Icons.Rounded.QueueMusic, "Add to Queue") { viewModel.addToQueue(track); onDismiss() }
            SheetActionRow(
                if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                if (track.isFavorite) "Remove from Favorites" else "Add to Favorites"
            ) { viewModel.toggleFavorite(track); onDismiss() }
            SheetActionRow(Icons.Rounded.PlaylistAdd, "Add to Playlist") { showPlaylistDialog = true }

            Spacer(Modifier.height(10.dp))
            Text("MANAGE & EDIT", style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
            SheetActionRow(Icons.Rounded.Info, "Track Details & Edit Metadata") { onDismiss(); onOpenDetails() }
            SheetActionRow(Icons.Rounded.Image, "Change Artwork") { artworkPicker.launch("image/*") }
            SheetActionRow(Icons.Rounded.Tune, "Open in Sound Lab") { viewModel.playTrack(track); onDismiss(); onOpenSoundLab() }
            SheetActionRow(Icons.Rounded.VideoLibrary, "Associate Source Video") { onDismiss(); onRequestAssociateVideo(track) }
            SheetActionRow(Icons.Rounded.DriveFileRenameOutline, "Rename Physical File") { onDismiss(); onRequestRename(track) }

            Spacer(Modifier.height(10.dp))
            Text("EXPORT & SHARE", style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
            SheetActionRow(Icons.Rounded.Share, "Share Original Audio") { viewModel.shareTrack(context, track); onDismiss() }
            SheetActionRow(Icons.Rounded.GraphicEq, "Export / Share (Sound Lab)") {
                showExportDialog = true
            }

            Spacer(Modifier.height(10.dp))
            Text("REMOVE", style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
            SheetActionRow(Icons.Rounded.RemoveCircleOutline, "Remove from Library") {
                viewModel.deleteTrack(context, track, deleteFromDevice = false)
                onDismiss()
            }
            SheetActionRow(Icons.Rounded.DeleteForever, "Delete from Device", destructive = true) {
                onDismiss()
                onRequestDelete(track)
            }
            Spacer(Modifier.height(12.dp))
        }
    }


    if (showExportDialog) {
        val hasArtwork = !track.artworkUri.isNullOrBlank()
        val hasVideo = viewModel.getLinkedVideoForTrack(track.id) != null
        val fxSummary = viewModel.activeEffectsSummary()
        var selectedMode by remember {
            mutableStateOf(ExportMediaMode.AUDIO_ONLY)
        }
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Export & Share") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Sound Lab: $fxSummary",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    ExportMediaMode.entries.forEach { mode ->
                        val enabled = when (mode) {
                            ExportMediaMode.AUDIO_ONLY -> true
                            ExportMediaMode.AUDIO_WITH_ARTWORK -> hasArtwork
                            ExportMediaMode.AUDIO_WITH_VIDEO -> hasVideo
                        }
                        val hint = when {
                            mode == ExportMediaMode.AUDIO_WITH_ARTWORK && !hasArtwork -> "No artwork available for this track"
                            mode == ExportMediaMode.AUDIO_WITH_VIDEO && !hasVideo -> "No linked video for this track"
                            else -> mode.description
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = enabled) { selectedMode = mode },
                            shape = RoundedCornerShape(12.dp),
                            color = when {
                                !enabled -> colors.surface.copy(alpha = 0.35f)
                                selectedMode == mode -> colors.accent.copy(alpha = 0.18f)
                                else -> colors.surface
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                RadioButton(
                                    selected = selectedMode == mode,
                                    onClick = if (enabled) ({ selectedMode = mode }) else null,
                                    enabled = enabled
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (enabled) colors.textPrimary else colors.textTertiary
                                    )
                                    Text(
                                        text = hint,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textTertiary
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        viewModel.exportAndShareTrack(context, track, selectedMode, shareAfter = false)
                        showExportDialog = false
                        onDismiss()
                    }) { Text("Save") }
                    TextButton(onClick = {
                        viewModel.exportAndShareTrack(context, track, selectedMode, shareAfter = true)
                        showExportDialog = false
                        onDismiss()
                    }) { Text("Save & Share") }
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showPlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showPlaylistDialog = false },
            title = { Text("Add to Playlist") },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text("Playlist name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.createPlaylistAndAddTrack(newPlaylistName.ifBlank { "My Playlist" }, track.id)
                    showPlaylistDialog = false
                    onDismiss()
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showPlaylistDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun TrackDetailAndEditSheet(
    track: Track,
    viewModel: VybeViewModel,
    onDismiss: () -> Unit
) {
    val colors = VybeThemeAccess.colors
    val relationships by viewModel.relationships.collectAsState()
    val videos by viewModel.videos.collectAsState()
    val linkedRel = relationships.firstOrNull { it.trackId == track.id }
    val linkedVideo = linkedRel?.let { rel -> videos.firstOrNull { it.id == rel.videoId } }

    var editing by remember { mutableStateOf(false) }
    var title by remember(track.id) { mutableStateOf(track.title) }
    var artist by remember(track.id) { mutableStateOf(track.artist) }
    var album by remember(track.id) { mutableStateOf(track.album) }
    var albumArtist by remember(track.id) { mutableStateOf(track.artist) }
    var genre by remember(track.id) { mutableStateOf(track.genre) }
    var year by remember(track.id) { mutableStateOf(if (track.year > 0) track.year.toString() else "") }
    var trackNumber by remember(track.id) { mutableStateOf(if (track.trackNumber > 0) track.trackNumber.toString() else "") }
    var discNumber by remember(track.id) { mutableStateOf("1") }
    var composer by remember(track.id) { mutableStateOf("") }
    var comment by remember(track.id) { mutableStateOf("") }
    var bpm by remember(track.id) { mutableStateOf("") }
    var customArtwork by remember(track.id) { mutableStateOf(track.artworkUri) }

    val ctxForArt = LocalContext.current
    val artworkPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            val saved = ArtworkStorageHelper.persistArtworkUri(ctxForArt, "track_${track.id}", it.toString())
            if (saved != null) {
                customArtwork = saved
                viewModel.setCustomTrackArtwork(track.id, saved)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.obsidian,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (editing) "Edit Metadata" else "Track Details", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                VybePillButton(if (editing) "Cancel" else "Edit", editing, { editing = !editing })
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                AsyncImage(
                    model = customArtwork,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(88.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.elevatedSurface)
                        .border(0.75.dp, colors.border, RoundedCornerShape(14.dp))
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    VybePillButton("Change Art", true, { artworkPicker.launch("image/*") })
                    VybePillButton("Restore Original", false, {
                        customArtwork = null
                        viewModel.setCustomTrackArtwork(track.id, null)
                    })
                }
            }

            if (editing) {
                OutlinedTextField(title, { title = it }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(artist, { artist = it }, label = { Text("Artist") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(album, { album = it }, label = { Text("Album") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(albumArtist, { albumArtist = it }, label = { Text("Album Artist") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(genre, { genre = it }, label = { Text("Genre") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(year, { year = it }, label = { Text("Year") }, modifier = Modifier.weight(0.6f), singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(trackNumber, { trackNumber = it }, label = { Text("Track #") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(discNumber, { discNumber = it }, label = { Text("Disc #") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(bpm, { bpm = it }, label = { Text("BPM") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                OutlinedTextField(composer, { composer = it }, label = { Text("Composer") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(comment, { comment = it }, label = { Text("Comment") }, modifier = Modifier.fillMaxWidth(), singleLine = true)

                Button(
                    onClick = {
                        viewModel.saveTrackMetadata(
                            TrackMetadataEdit(
                                trackId = track.id,
                                title = title.trim().ifEmpty { track.title },
                                artist = artist.trim().ifEmpty { "Unknown Artist" },
                                album = album.trim().ifEmpty { "Unknown Album" },
                                albumArtist = albumArtist.trim(),
                                genre = genre.trim(),
                                year = year.toIntOrNull() ?: 0,
                                trackNumber = trackNumber.toIntOrNull() ?: 0,
                                discNumber = discNumber.toIntOrNull() ?: 1,
                                composer = composer.trim(),
                                copyright = "",
                                comment = comment.trim(),
                                bpm = bpm.toIntOrNull() ?: 0,
                                customArtworkUri = customArtwork
                            )
                        )
                        editing = false
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save Changes") }
            } else {
                VybeSurfaceCard {
                    InfoLine("Format", track.format.name)
                    InfoLine("Bitrate", if (track.bitrateKbps > 0) "${track.bitrateKbps} kbps" else "Unknown")
                    InfoLine("Sample Rate", if (track.sampleRateHz > 0) "${track.sampleRateHz} Hz" else "Unknown")
                    InfoLine("Duration", "${track.durationMs / 60000}:${"%02d".format((track.durationMs / 1000) % 60)}")
                    InfoLine("File Size", "${track.sizeBytes / 1024} KB")
                    InfoLine("Plays", "${track.playCount}")
                    InfoLine("Location", track.filePath)
                }
                if (linkedVideo != null) {
                    VybeSurfaceCard(onClick = { viewModel.openVideoPlayer(linkedVideo); onDismiss() }) {
                        VybeStatusBadge("LINKED SOURCE VIDEO", highlighted = true)
                        Spacer(Modifier.height(6.dp))
                        Text(linkedVideo.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Text("Tap to open original video", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
fun AlbumDetailSheet(
    album: Album,
    allTracks: List<Track>,
    viewModel: VybeViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = VybeThemeAccess.colors
    val albumTracks = remember(allTracks, album.id) { allTracks.filter { it.albumId == album.id }.sortedBy { it.trackNumber } }
    var editing by remember { mutableStateOf(false) }
    var newTitle by remember(album.id) { mutableStateOf(album.title) }
    var newArtist by remember(album.id) { mutableStateOf(album.artist) }

    val artworkPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            val saved = ArtworkStorageHelper.persistArtworkUri(context, "album_${album.id}", it.toString())
            if (saved != null) viewModel.setCustomAlbumArtwork(album.id, saved)
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.obsidian, contentColor = colors.textPrimary) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                AsyncImage(
                    model = album.artworkUri,
                    contentDescription = album.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(80.dp).clip(RoundedCornerShape(14.dp)).background(colors.elevatedSurface)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(album.title, style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                    Text("${album.artist} · ${albumTracks.size} tracks", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VybePillButton("Play All", true, { albumTracks.firstOrNull()?.let { viewModel.playTrack(it, albumTracks) }; onDismiss() })
                VybePillButton("Change Art", false, { artworkPicker.launch("image/*") })
                VybePillButton("Edit", editing, { editing = !editing })
            }
            if (editing) {
                OutlinedTextField(newTitle, { newTitle = it }, label = { Text("Album title") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(newArtist, { newArtist = it }, label = { Text("Album artist") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Button(onClick = {
                    viewModel.renameAlbum(album.id, newTitle.trim().ifEmpty { album.title }, newArtist.trim().ifEmpty { album.artist })
                    editing = false
                }, modifier = Modifier.fillMaxWidth()) { Text("Save Album") }
            }
            albumTracks.forEachIndexed { idx, t ->
                VybeSurfaceCard {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("${idx + 1}", style = MaterialTheme.typography.labelLarge, color = colors.textTertiary, modifier = Modifier.width(24.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(t.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(t.artist, style = MaterialTheme.typography.bodyMedium, color = colors.textTertiary)
                        }
                        IconButton(onClick = {
                            if (idx > 0) viewModel.swapAlbumTrackOrder(t, albumTracks[idx - 1])
                        }) { Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move up", tint = colors.textSecondary) }
                        IconButton(onClick = { viewModel.deleteTrack(context, t, deleteFromDevice = false) }) {
                            Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = "Remove from album", tint = colors.textTertiary)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
fun ArtistDetailSheet(
    artist: Artist,
    allTracks: List<Track>,
    viewModel: VybeViewModel,
    onDismiss: () -> Unit
) {
    val colors = VybeThemeAccess.colors
    val artistTracks = remember(allTracks, artist.name) { allTracks.filter { it.artist == artist.name } }
    var newName by remember(artist.name) { mutableStateOf(artist.name) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.obsidian, contentColor = colors.textPrimary) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(artist.name, style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
            Text("${artist.albumCount} albums · ${artistTracks.size} tracks", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(newName, { newName = it }, label = { Text("Rename artist everywhere") }, modifier = Modifier.weight(1f), singleLine = true)
                VybePillButton("Rename", true, {
                    viewModel.renameArtistEverywhere(artist.name, newName)
                    onDismiss()
                })
            }
            artistTracks.forEach { t ->
                CompactTrackRow(t, false, { viewModel.playTrack(t, artistTracks); onDismiss() }, { viewModel.toggleFavorite(t) })
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    label: String,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val colors = VybeThemeAccess.colors
    val tint = if (destructive) MaterialTheme.colorScheme.error else colors.textPrimary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = tint)
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    val colors = VybeThemeAccess.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

package com.vybe.audio.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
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
import com.vybe.audio.data.local.entity.PlaylistEntity
import com.vybe.audio.ui.VybeViewModel

fun LazyListScope.playlistsTabItems(
    playlists: List<PlaylistEntity>,
    onCreateClick: () -> Unit,
    onOpenPlaylist: (PlaylistEntity) -> Unit
) {
    item {
        VybePillButton("+ New Playlist", active = true, onClick = onCreateClick)
    }
    if (playlists.isEmpty()) {
        item {
            VybeSurfaceCard(onClick = onCreateClick) {
                Text("No playlists yet", style = MaterialTheme.typography.titleMedium, color = VybeThemeAccess.colors.textPrimary)
                Text("Create a playlist or add tracks from any song's menu.", style = MaterialTheme.typography.bodyMedium, color = VybeThemeAccess.colors.textTertiary)
            }
        }
    } else {
        items(playlists, key = { it.id }) { pl ->
            VybeSurfaceCard(onClick = { onOpenPlaylist(pl) }) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = VybeThemeAccess.colors.accent)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(pl.name, style = MaterialTheme.typography.titleMedium, color = VybeThemeAccess.colors.textPrimary)
                        if (pl.description.isNotBlank()) {
                            Text(pl.description, style = MaterialTheme.typography.bodyMedium, color = VybeThemeAccess.colors.textTertiary)
                        }
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = VybeThemeAccess.colors.textTertiary)
                }
            }
        }
    }
}

@Composable
fun PlaylistDetailSheet(
    playlist: PlaylistEntity,
    viewModel: VybeViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = VybeThemeAccess.colors
    val playlistTracks by viewModel.observeTracksForPlaylist(playlist.id).collectAsState(initial = emptyList())
    var renameText by remember(playlist.id) { mutableStateOf(playlist.name) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.obsidian, contentColor = colors.textPrimary) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(playlist.name, style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
            Text("${playlistTracks.size} tracks", style = MaterialTheme.typography.bodyMedium, color = colors.textTertiary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VybePillButton("Play", true, { playlistTracks.firstOrNull()?.let { viewModel.playTrack(it, playlistTracks) }; onDismiss() })
                VybePillButton("Shuffle", false, {
                    val shuffled = playlistTracks.shuffled()
                    shuffled.firstOrNull()?.let { viewModel.playTrack(it, shuffled) }
                    onDismiss()
                })
                VybePillButton("Export M3U8", false, { viewModel.exportPlaylistM3u8(context, playlist, playlistTracks) })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(renameText, { renameText = it }, label = { Text("Rename") }, modifier = Modifier.weight(1f), singleLine = true)
                TextButton(onClick = { viewModel.renamePlaylist(playlist, renameText); onDismiss() }) { Text("SAVE") }
                IconButton(onClick = { viewModel.deletePlaylist(playlist); onDismiss() }) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete playlist", tint = MaterialTheme.colorScheme.error)
                }
            }
            playlistTracks.forEach { t ->
                CompactTrackRow(t, false, { viewModel.playTrack(t, playlistTracks) }, { viewModel.toggleFavorite(t) })
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

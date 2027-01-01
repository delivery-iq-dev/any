package com.vybe.audio.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vybe.audio.core.designsystem.*
import com.vybe.audio.core.model.Album
import com.vybe.audio.core.model.Track
import com.vybe.audio.ui.VybeDestination
import com.vybe.audio.ui.VybeViewModel
import java.util.Calendar

@Composable
fun HomeScreen(
    viewModel: VybeViewModel,
    onNavigate: (VybeDestination) -> Unit,
    onOpenPlayer: () -> Unit
) {
    val colors = VybeThemeAccess.colors
    val tracks by viewModel.tracks.collectAsState()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsState()
    val recentlyAdded by viewModel.recentlyAdded.collectAsState()
    val albums by viewModel.albums.collectAsState()
    val artists by viewModel.artists.collectAsState()
    val playback by viewModel.playbackState.collectAsState()
    val dsp by viewModel.dspState.collectAsState()

    val greeting = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Good Morning"
        in 12..17 -> "Good Afternoon"
        else -> "Good Evening"
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        item {
            Column {
                Text(
                    text = greeting.uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textTertiary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Precision Listening.",
                    style = MaterialTheme.typography.displayLarge,
                    color = colors.textPrimary
                )
            }
        }

        // Studio & Playback Hero Panel
        item {
            VybeSurfaceCard(elevated = true, cornerRadius = 18.dp, onClick = {
                if (playback.currentTrack != null) onOpenPlayer() else onNavigate(VybeDestination.LIBRARY)
            }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(
                        model = playback.currentTrack?.artworkUri ?: albums.firstOrNull()?.artworkUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.background)
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        VybeStatusBadge(
                            text = if (playback.isPlaying) "NOW PLAYING" else "SOUND LAB · ${dsp.activeModuleCount} ACTIVE",
                            highlighted = playback.isPlaying
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = playback.currentTrack?.title ?: if (tracks.isEmpty()) "Scan Your Local Library" else "Resume Listening",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = playback.currentTrack?.let { "${it.artist} · ${it.technicalLabel}" }
                                ?: "${tracks.size} indexed tracks ready for studio playback",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { onNavigate(VybeDestination.SOUND_LAB) }) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Open Sound Lab", tint = colors.accent)
                    }
                }
            }
        }

        if (tracks.isEmpty()) {
            item {
                VybeSurfaceCard(onClick = { onNavigate(VybeDestination.LIBRARY) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = colors.accent, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Discover Local Audio", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            Text("Open Library to grant audio access and index MP3, FLAC, WAV, M4A, OGG & OPUS files.", style = MaterialTheme.typography.bodyMedium, color = colors.textTertiary)
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.textSecondary)
                    }
                }
            }
        }

        if (recentlyPlayed.isNotEmpty()) {
            item {
                VybeSectionHeader("Continue Listening", actionLabel = "Library", onAction = { onNavigate(VybeDestination.LIBRARY) })
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(recentlyPlayed.take(10), key = { it.id }) { track ->
                        EditorialTrackTile(track = track, onClick = { viewModel.playTrack(track, recentlyPlayed) })
                    }
                }
            }
        }

        if (albums.isNotEmpty()) {
            item {
                VybeSectionHeader("Featured Albums", subtitle = "Monochrome curated shelf")
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(albums.take(12), key = { "${it.id}_${it.title}" }) { album ->
                        AlbumShelfCard(album = album, onClick = {
                            val albumTracks = tracks.filter { it.albumId == album.id }
                            albumTracks.firstOrNull()?.let { viewModel.playTrack(it, albumTracks) }
                        })
                    }
                }
            }
        }

        if (recentlyAdded.isNotEmpty()) {
            item {
                VybeSectionHeader("Recently Added")
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    recentlyAdded.take(6).forEach { track ->
                        CompactTrackRow(
                            track = track,
                            isCurrent = playback.currentTrack?.id == track.id,
                            onClick = { viewModel.playTrack(track, recentlyAdded) },
                            onFavorite = { viewModel.toggleFavorite(track) }
                        )
                    }
                }
            }
        }

        if (artists.isNotEmpty()) {
            item {
                VybeSectionHeader("Artists")
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(artists.take(10), key = { it.name }) { artist ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(84.dp)
                                .clickable {
                                    val artistTracks = tracks.filter { it.artist == artist.name }
                                    artistTracks.firstOrNull()?.let { viewModel.playTrack(it, artistTracks) }
                                }
                        ) {
                            AsyncImage(
                                model = artist.sampleArtworkUri,
                                contentDescription = artist.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(colors.elevatedSurface)
                                    .border(0.75.dp, colors.border, CircleShape)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(artist.name, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${artist.trackCount} tracks", style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun EditorialTrackTile(track: Track, onClick: () -> Unit) {
    val colors = VybeThemeAccess.colors
    Column(
        modifier = Modifier
            .width(152.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        AsyncImage(
            model = track.artworkUri,
            contentDescription = track.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(152.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surface)
                .border(0.75.dp, colors.border, RoundedCornerShape(14.dp))
        )
        Spacer(Modifier.height(8.dp))
        Text(track.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(track.artist, style = MaterialTheme.typography.bodyMedium, color = colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AlbumShelfCard(album: Album, onClick: () -> Unit) {
    val colors = VybeThemeAccess.colors
    Column(
        modifier = Modifier
            .width(168.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        AsyncImage(
            model = album.artworkUri,
            contentDescription = album.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(168.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.elevatedSurface)
                .border(0.75.dp, colors.border, RoundedCornerShape(12.dp))
        )
        Spacer(Modifier.height(8.dp))
        Text(album.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${album.artist} · ${album.trackCount} tracks", style = MaterialTheme.typography.bodyMedium, color = colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CompactTrackRow(
    track: Track,
    isCurrent: Boolean,
    onClick: () -> Unit,
    onFavorite: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null,
    isSelected: Boolean = false
) {
    val colors = VybeThemeAccess.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isSelected) colors.accent.copy(alpha = 0.14f) else if (isCurrent) colors.elevatedSurface else colors.surface.copy(alpha = 0.6f))
            .border(0.5.dp, if (isCurrent) colors.accent.copy(alpha = 0.4f) else colors.border, RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = track.artworkUri,
            contentDescription = track.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.elevatedSurface)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                track.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isCurrent) colors.accent else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "${track.artist} · ${track.format.name}",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onFavorite) {
            Icon(
                imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = "Favorite",
                tint = if (track.isFavorite) colors.accent else colors.textTertiary,
                modifier = Modifier.size(20.dp)
            )
        }
        if (onMoreClick != null) {
            IconButton(onClick = onMoreClick) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "More actions", tint = colors.textTertiary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
fun ExploreScreen(viewModel: VybeViewModel) {
    val colors = VybeThemeAccess.colors
    val tracks by viewModel.tracks.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    val mostPlayed by viewModel.mostPlayed.collectAsState()
    val lossless = tracks.filter { !it.format.lossy }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            VybeSectionHeader(
                title = "Explore",
                subtitle = "Smart discovery across your local library"
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                VybeSurfaceCard(modifier = Modifier.weight(1f), onClick = {
                    favorites.firstOrNull()?.let { viewModel.playTrack(it, favorites) }
                }) {
                    Text("FAVORITES", style = MaterialTheme.typography.labelLarge, color = colors.textTertiary)
                    Spacer(Modifier.height(6.dp))
                    Text("${favorites.size}", style = MaterialTheme.typography.headlineLarge, color = colors.textPrimary)
                    Text("Curated tracks", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                }
                VybeSurfaceCard(modifier = Modifier.weight(1f), onClick = {
                    lossless.firstOrNull()?.let { viewModel.playTrack(it, lossless) }
                }) {
                    Text("LOSSLESS", style = MaterialTheme.typography.labelLarge, color = colors.textTertiary)
                    Spacer(Modifier.height(6.dp))
                    Text("${lossless.size}", style = MaterialTheme.typography.headlineLarge, color = colors.textPrimary)
                    Text("FLAC / WAV / ALAC", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                }
            }
        }
        item {
            VybeSectionHeader("Most Played")
            Spacer(Modifier.height(10.dp))
            if (mostPlayed.isEmpty()) {
                Text("Play tracks to build your rotation insights.", style = MaterialTheme.typography.bodyMedium, color = colors.textTertiary)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    mostPlayed.take(10).forEach { track ->
                        CompactTrackRow(track, false, { viewModel.playTrack(track, mostPlayed) }, { viewModel.toggleFavorite(track) })
                    }
                }
            }
        }
        item {
            VybeSurfaceCard {
                Text("ONLINE STREAMING SOURCES", style = MaterialTheme.typography.labelLarge, color = colors.textTertiary)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Vybe only connects to official APIs and licensed audio providers. Unauthorized scraping of protected platforms is intentionally disabled.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

package com.vybe.audio.ui

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.vybe.audio.core.designsystem.VybeThemeAccess
import com.vybe.audio.ui.screens.*
import kotlinx.coroutines.launch

enum class VybeDestination(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    EXPLORE("Explore", Icons.Rounded.Explore),
    LIBRARY("Library", Icons.Rounded.LibraryMusic),
    PLAYER("Player", Icons.Rounded.GraphicEq),
    SOUND_LAB("Sound Lab", Icons.Rounded.Tune),
    DOWNLOADS("Downloads", Icons.Rounded.Download),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

@Composable
fun VybeAppShell(
    viewModel: VybeViewModel,
    dynamicAmbientColor: Color?
) {
    val colors = VybeThemeAccess.colors
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var currentDest by remember { mutableStateOf(VybeDestination.HOME) }
    var showFullPlayer by remember { mutableStateOf(false) }

    val playback by viewModel.playbackState.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        scrimColor = Color.Black.copy(alpha = 0.72f),
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = colors.obsidian,
                drawerContentColor = colors.textPrimary,
                modifier = Modifier
                    .width(268.dp)
                    .border(0.75.dp, colors.border)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 28.dp)
                ) {
                    Text(
                        text = "Vybe",
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Light,
                        letterSpacing = 8.sp,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    Text(
                        text = "AUDIO ECOSYSTEM · STUDIO",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textTertiary,
                        modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 28.dp)
                    )

                    VybeDestination.entries.forEach { dest ->
                        val selected = currentDest == dest
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) colors.elevatedSurface else Color.Transparent)
                                .clickable {
                                    if (dest == VybeDestination.PLAYER) {
                                        showFullPlayer = true
                                    } else {
                                        currentDest = dest
                                    }
                                    scope.launch { drawerState.close() }
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = dest.icon,
                                contentDescription = dest.label,
                                tint = if (selected) colors.accent else colors.textTertiary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(14.dp))
                            Text(
                                text = dest.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (selected) colors.textPrimary else colors.textSecondary
                            )
                        }
                    }

                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "VYBE STUDIO",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textTertiary,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }
        }
    ) {
        Scaffold(
            containerColor = colors.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = { scope.launch { drawerState.open() } }) {
                        Icon(
                            imageVector = Icons.Rounded.Menu,
                            contentDescription = "Open navigation",
                            tint = colors.textPrimary
                        )
                    }
                    Text(
                        text = if (currentDest == VybeDestination.HOME) "Vybe" else currentDest.label.uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        letterSpacing = 3.sp,
                        color = colors.textPrimary
                    )
                    IconButton(onClick = { currentDest = VybeDestination.SOUND_LAB }) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Sound Lab",
                            tint = if (currentDest == VybeDestination.SOUND_LAB) colors.accent else colors.textSecondary
                        )
                    }
                }
            },
            bottomBar = {
                playback.currentTrack?.let { track ->
                    VybeMiniPlayer(
                        trackTitle = track.title,
                        artist = track.artist,
                        artworkUri = track.artworkUri,
                        isPlaying = playback.isPlaying,
                        progress = if (playback.durationMs > 0) playback.positionMs.toFloat() / playback.durationMs else 0f,
                        onPlayPause = { viewModel.togglePlayPause() },
                        onNext = { viewModel.skipNext() },
                        onExpand = { showFullPlayer = true }
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                AnimatedContent(targetState = currentDest, label = "screen") { dest ->
                    when (dest) {
                        VybeDestination.HOME -> HomeScreen(
                            viewModel = viewModel,
                            onNavigate = { currentDest = it },
                            onOpenPlayer = { showFullPlayer = true }
                        )
                        VybeDestination.EXPLORE -> ExploreScreen(viewModel = viewModel)
                        VybeDestination.LIBRARY -> LibraryScreen(viewModel = viewModel, onOpenSoundLab = { currentDest = VybeDestination.SOUND_LAB })
                        VybeDestination.SOUND_LAB -> SoundLabScreen(viewModel = viewModel)
                        VybeDestination.DOWNLOADS -> DownloadsScreen(viewModel = viewModel)
                        VybeDestination.SETTINGS -> SettingsScreen(viewModel = viewModel)
                        VybeDestination.PLAYER -> HomeScreen(viewModel, { currentDest = it }, { showFullPlayer = true })
                    }
                }
            }
        }
    }

    AnimatedVisibility(
        visible = showFullPlayer,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut()
    ) {
        FullPlayerOverlay(
            viewModel = viewModel,
            ambientColor = dynamicAmbientColor,
            onDismiss = { showFullPlayer = false },
            onOpenSoundLab = {
                showFullPlayer = false
                currentDest = VybeDestination.SOUND_LAB
            }
        )
    }
}

@Composable
private fun VybeMiniPlayer(
    trackTitle: String,
    artist: String,
    artworkUri: String?,
    isPlaying: Boolean,
    progress: Float,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onExpand: () -> Unit
) {
    val colors = VybeThemeAccess.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.elevatedSurface)
            .border(0.75.dp, colors.border, RoundedCornerShape(16.dp))
            .clickable(onClick = onExpand)
    ) {
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp),
            color = colors.accent,
            trackColor = colors.border
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = artworkUri,
                contentDescription = trackTitle,
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surface)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(trackTitle, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(artist, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onPlayPause) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Play or pause",
                    tint = colors.accent,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.surface)
                        .padding(5.dp)
                )
            }
            IconButton(onClick = onNext) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = colors.textPrimary)
            }
        }
    }
}

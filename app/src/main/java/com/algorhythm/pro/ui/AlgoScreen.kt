package com.algorhythm.pro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import coil.compose.AsyncImage
import com.algorhythm.pro.R
import com.algorhythm.pro.player.PlaybackSnapshot
import com.algorhythm.pro.model.UserDiscovery
import com.algorhythm.pro.ui.screens.DiscoverScreen
import com.algorhythm.pro.ui.screens.LibraryScreen
import com.algorhythm.pro.ui.screens.ListenScreen
import com.algorhythm.pro.ui.screens.NowPlayingScreen
import com.algorhythm.pro.ui.screens.ProfileScreen
import com.algorhythm.pro.ui.screens.SearchScreen
import com.algorhythm.pro.ui.screens.VisualScanScreen
import com.algorhythm.pro.ui.theme.RhythmRed

object Routes {
    const val LISTEN = "listen"
    const val LIBRARY = "library"
    const val DISCOVER = "discover"
    const val PROFILE = "profile"
    const val NOW_PLAYING = "now_playing"
    const val SEARCH = "search"
    const val VISUAL_SCAN = "visual_scan"
}

private data class TopDestination(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector
)

private val topDestinations = listOf(
    TopDestination(Routes.LISTEN, R.string.tab_listen, Icons.Filled.GraphicEq),
    TopDestination(Routes.LIBRARY, R.string.tab_library, Icons.Filled.LibraryMusic),
    TopDestination(Routes.DISCOVER, R.string.tab_discover, Icons.Filled.Explore),
    TopDestination(Routes.PROFILE, R.string.tab_profile, Icons.Filled.Person)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlgoApp(viewModel: AlgoViewModel, autoStart: Boolean) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val listenPhase by viewModel.listenPhase.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()

    Scaffold(
        bottomBar = {
            Column {
                if (playback.hasQueue && currentRoute != Routes.NOW_PLAYING) {
                    NowPlayingBar(
                        playback = playback,
                        onClick = { navController.navigate(Routes.NOW_PLAYING) { launchSingleTop = true } },
                        onToggle = { viewModel.togglePlayback() },
                        onNext = { viewModel.nextTrack() }
                    )
                }
                NavigationBar {
                topDestinations.forEach { destination ->
                    NavigationBarItem(
                        selected = currentRoute == destination.route,
                        onClick = {
                            navController.navigate(destination.route) {
                                popUpTo(Routes.LISTEN) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(destination.icon, contentDescription = null) },
                        label = { Text(stringResource(destination.labelRes)) }
                    )
                }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.LISTEN,
            modifier = Modifier.padding(padding)
        ) {
            composable(Routes.LISTEN) {
                ListenScreen(
                    viewModel = viewModel,
                    autoStart = autoStart,
                    onOpenSearch = {
                        navController.navigate(Routes.SEARCH) { launchSingleTop = true }
                    }
                )
            }
            composable(Routes.LIBRARY) {
                LibraryScreen(viewModel = viewModel)
            }
            composable(Routes.DISCOVER) {
                DiscoverScreen(viewModel = viewModel)
            }
            composable(Routes.PROFILE) {
                ProfileScreen(viewModel = viewModel)
            }
            composable(Routes.NOW_PLAYING) {
                NowPlayingScreen(viewModel = viewModel)
            }
            composable(Routes.SEARCH) {
                SearchScreen(
                    viewModel = viewModel,
                    onOpenCamera = {
                        navController.navigate(Routes.VISUAL_SCAN) { launchSingleTop = true }
                    }
                )
            }
            composable(Routes.VISUAL_SCAN) {
                VisualScanScreen(
                    viewModel = viewModel,
                    onClose = {
                        viewModel.clearVisualMatch()
                        navController.popBackStack()
                    }
                )
            }
        }
    }

    val matched = listenPhase as? ListenPhase.Matched
    if (matched != null) {
        ModalBottomSheet(onDismissRequest = { viewModel.dismissMatch() }) {
            MatchResultContent(
                discovery = matched.discovery,
                isPlaying = viewModel.nowPlayingId.collectAsStateWithLifecycle().value == matched.discovery.trackId,
                onPlay = { viewModel.playPreview(matched.discovery) },
                onPause = { viewModel.pausePreview() },
                onDownload = { viewModel.downloadTrack(matched.discovery) },
                onFindSimilar = {
                    viewModel.dismissMatch()
                    navController.navigate(Routes.DISCOVER) { launchSingleTop = true }
                }
            )
        }
    }
}

@Composable
private fun NowPlayingBar(
    playback: PlaybackSnapshot,
    onClick: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DiscoveryArtwork(
                artworkUrl = playback.artworkUrl,
                title = playback.title.orEmpty(),
                modifier = Modifier.size(40.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playback.title.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = playback.artist.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(onClick = onToggle) {
            Icon(
                imageVector = if (playback.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = stringResource(
                    if (playback.isPlaying) R.string.action_pause else R.string.action_play
                )
            )
        }
        IconButton(onClick = onNext) {
            Icon(
                imageVector = Icons.Filled.SkipNext,
                contentDescription = stringResource(R.string.action_next)
            )
        }
    }
}

@Composable
fun MatchResultContent(
    discovery: UserDiscovery,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onDownload: () -> Unit,
    onFindSimilar: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AsyncImage(
            model = discovery.artworkUrl,
            contentDescription = discovery.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth(0.55f)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.match_identified),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = discovery.title,
            style = MaterialTheme.typography.headlineSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = discovery.artist,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (discovery.album.isNotBlank()) {
            Text(
                text = discovery.album,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        MatchStrengthLabel(confidence = discovery.confidence)
        if (discovery.narrativeFlow.isNotBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = discovery.narrativeFlow,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilledIconButton(onClick = if (isPlaying) onPause else onPlay) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(
                        if (isPlaying) R.string.action_pause else R.string.action_play
                    )
                )
            }
            if (discovery.streamUrl != null) {
                FilledIconButton(onClick = onDownload) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = stringResource(R.string.action_download)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        androidx.compose.material3.TextButton(onClick = onFindSimilar) {
            Text(text = stringResource(R.string.match_find_similar))
        }
    }
}

@Composable
fun MatchStrengthLabel(confidence: Float, modifier: Modifier = Modifier) {
    if (confidence <= 0f) return
    Text(
        text = stringResource(R.string.match_strength, (confidence * 100).toInt()),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.secondary,
        modifier = modifier
    )
}

@Composable
fun DiscoveryArtwork(artworkUrl: String?, title: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        if (artworkUrl.isNullOrBlank()) {
            Icon(
                imageVector = Icons.Filled.GraphicEq,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Center).size(28.dp)
            )
        } else {
            AsyncImage(
                model = artworkUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun LoadingIndicator(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = RhythmRed)
    }
}

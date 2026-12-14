package com.algorhythm.pro.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.algorhythm.pro.R
import com.algorhythm.pro.model.StreamingLinks
import com.algorhythm.pro.ui.ListenPhase
import com.algorhythm.pro.ui.AlgoViewModel
import com.algorhythm.pro.ui.DiscoveryArtwork
import com.algorhythm.pro.ui.LyricsState
import com.algorhythm.pro.ui.MatchStrengthLabel
import com.algorhythm.pro.ui.theme.RhythmRed
import android.content.Context
import kotlin.math.sin

@Composable
fun ListenScreen(viewModel: AlgoViewModel, autoStart: Boolean, onOpenSearch: () -> Unit = {}) {
    val context = LocalContext.current
    val phase by viewModel.listenPhase.collectAsStateWithLifecycle()
    val amplitude by viewModel.amplitude.collectAsStateWithLifecycle()
    val latest by viewModel.latestDiscovery.collectAsStateWithLifecycle()
    val nowPlayingId by viewModel.nowPlayingId.collectAsStateWithLifecycle()
    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var pendingStart by remember { mutableStateOf(false) }
    var notificationsGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsGranted = granted
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        micGranted = granted
        if (granted && pendingStart) {
            pendingStart = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsGranted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            viewModel.startListening()
        } else if (!granted) {
            pendingStart = false
        }
    }

    fun beginListening() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsGranted) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (micGranted) {
            viewModel.startListening()
        } else {
            pendingStart = true
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(autoStart) {
        if (autoStart) beginListening()
    }

    val isListening = phase is ListenPhase.Listening

    Box(modifier = Modifier.fillMaxSize()) {
        IconButton(
            onClick = onOpenSearch,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 16.dp, end = 16.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = stringResource(R.string.action_search)
            )
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Waveform(amplitude = amplitude, active = isListening)
        Spacer(modifier = Modifier.height(32.dp))
        Text(
            text = when (phase) {
                is ListenPhase.Listening -> stringResource(R.string.listen_listening)
                is ListenPhase.NoMatch -> stringResource(R.string.listen_no_match)
                is ListenPhase.Failed -> (phase as ListenPhase.Failed).message
                else -> stringResource(R.string.listen_idle_hint)
            },
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.listen_tagline),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(40.dp))
        ListenButton(
            isListening = isListening,
            onClick = { if (isListening) viewModel.cancelListening() else beginListening() }
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = stringResource(
                if (isListening) R.string.listen_stop else R.string.listen_start
            ),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )

        latest?.let { discovery ->
            Spacer(modifier = Modifier.height(48.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DiscoveryArtwork(
                        artworkUrl = discovery.artworkUrl,
                        title = discovery.title,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.size(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = discovery.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = discovery.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        MatchStrengthLabel(
                            confidence = discovery.confidence,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    if (discovery.streamUrl != null) {
                        IconButton(
                            onClick = {
                                if (nowPlayingId == discovery.trackId) {
                                    viewModel.pausePreview()
                                } else {
                                    viewModel.playPreview(discovery)
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (nowPlayingId == discovery.trackId) {
                                    Icons.Filled.Pause
                                } else {
                                    Icons.Filled.PlayArrow
                                },
                                contentDescription = stringResource(
                                    if (nowPlayingId == discovery.trackId) {
                                        R.string.action_pause
                                    } else {
                                        R.string.action_play
                                    }
                                )
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { viewModel.showLyrics(discovery) }) {
                        Text(stringResource(R.string.action_lyrics))
                    }
                    Row {
                        StreamingLinks.forTrack(discovery.artist, discovery.title).forEach { link ->
                            TextButton(onClick = { openUrl(context, link.url) }) {
                                Text(
                                    text = link.label,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val lyricsState by viewModel.lyricsState.collectAsStateWithLifecycle()
    when (val state = lyricsState) {
        is LyricsState.Ready -> LyricsDialog(
            title = latest?.title.orEmpty(),
            artist = latest?.artist.orEmpty(),
            lyrics = state.lyrics,
            onDismiss = { viewModel.hideLyrics() }
        )
        is LyricsState.Loading -> LyricsDialog(
            title = latest?.title.orEmpty(),
            artist = latest?.artist.orEmpty(),
            lyrics = stringResource(R.string.lyrics_loading),
            onDismiss = { viewModel.hideLyrics() }
        )
        is LyricsState.Unavailable -> LyricsDialog(
            title = latest?.title.orEmpty(),
            artist = latest?.artist.orEmpty(),
            lyrics = stringResource(R.string.lyrics_unavailable),
            onDismiss = { viewModel.hideLyrics() }
        )
        LyricsState.Hidden -> Unit
    }
}

private fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url))
        )
    } catch (e: Exception) {
        Log.w("AlgoRhythm_Links", "No app can open $url")
    }
}

@Composable
private fun LyricsDialog(title: String, artist: String, lyrics: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(
                    artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column {
                Text(
                    text = lyrics,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.verticalScroll(rememberScrollState())
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}

@Composable
private fun Waveform(amplitude: Float, active: Boolean) {
    val transition = rememberInfiniteTransition(label = "waveform")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse"
    )
    val barColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.outline
    Canvas(modifier = Modifier.size(width = 260.dp, height = 80.dp)) {
        val bars = 28
        val barWidth = size.width / (bars * 1.7f)
        val gap = barWidth * 0.7f
        for (i in 0 until bars) {
            val position = (i - bars / 2f) / (bars / 2f)
            val envelope = 1f - (position * position) * 0.65f
            val wave = if (active) (0.55f + 0.45f * sin(i * 1.7f)) * pulse else 0.18f
            val height = size.height * (0.08f + envelope * wave * amplitude.coerceAtLeast(if (active) 0.25f else 0.6f))
            drawRoundRect(
                color = if (active) barColor else inactiveColor,
                topLeft = androidx.compose.ui.geometry.Offset(i * (barWidth + gap), (size.height - height) / 2f),
                size = androidx.compose.ui.geometry.Size(barWidth, height.coerceAtLeast(barWidth)),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f)
            )
        }
    }
}

@Composable
private fun ListenButton(isListening: Boolean, onClick: () -> Unit) {
    val scale by animateFloatAsState(
        targetValue = if (isListening) 0.82f else 1f,
        animationSpec = tween(300),
        label = "listenScale"
    )
    Box(
        modifier = Modifier
            .size(96.dp * scale)
            .background(
                color = if (isListening) MaterialTheme.colorScheme.error else RhythmRed,
                shape = CircleShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(if (isListening) 26.dp else 38.dp)
                .background(
                    color = if (isListening) Color.White else Color.White.copy(alpha = 0.95f),
                    shape = if (isListening) CircleShape else CircleShape
                )
        )
    }
}

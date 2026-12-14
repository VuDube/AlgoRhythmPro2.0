package com.algorhythm.pro.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.algorhythm.pro.R
import com.algorhythm.pro.ui.AlgoViewModel
import com.algorhythm.pro.ui.DiscoveryArtwork
import com.algorhythm.pro.ui.MatchStrengthLabel
import com.algorhythm.pro.ui.VoiceSearchState

@Composable
fun SearchScreen(viewModel: AlgoViewModel, onOpenCamera: () -> Unit) {
    val query by viewModel.unifiedQuery.collectAsStateWithLifecycle()
    val localResults by viewModel.unifiedLocalResults.collectAsStateWithLifecycle()
    val externalResults by viewModel.unifiedExternalResults.collectAsStateWithLifecycle()
    val searching by viewModel.unifiedSearching.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceSearchState.collectAsStateWithLifecycle()
    val visualState by viewModel.visualMatchState.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text(
            text = stringResource(R.string.search_title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(vertical = 16.dp)
        )
        OutlinedTextField(
            value = query,
            onValueChange = { viewModel.setUnifiedQuery(it) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.search_hint)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { viewModel.clearUnifiedSearch() }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_clear))
                    }
                }
            },
            singleLine = true
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledIconButton(onClick = { viewModel.startVoiceSearch() }) {
                Icon(
                    imageVector = Icons.Filled.Mic,
                    contentDescription = stringResource(R.string.action_voice_search)
                )
            }
            FilledIconButton(onClick = {
                viewModel.resetVoiceSearch()
                onOpenCamera()
            }) {
                Icon(
                    imageVector = Icons.Filled.PhotoCamera,
                    contentDescription = stringResource(R.string.action_visual_search)
                )
            }
            when (voiceState) {
                is VoiceSearchState.Listening -> Text(
                    text = stringResource(R.string.voice_listening),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
                is VoiceSearchState.Transcribing -> Text(
                    text = stringResource(R.string.voice_transcribing),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
                is VoiceSearchState.Failed -> Text(
                    text = (voiceState as VoiceSearchState.Failed).message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
                else -> Unit
            }
            when (visualState) {
                is com.algorhythm.pro.ui.VisualMatchState.Analyzing -> Text(
                    text = stringResource(R.string.visual_scanning),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
                is com.algorhythm.pro.ui.VisualMatchState.Failed -> Text(
                    text = (visualState as com.algorhythm.pro.ui.VisualMatchState.Failed).message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
                else -> Unit
            }
        }

        if (searching) {
            Spacer(modifier = Modifier.height(16.dp))
            CircularProgressIndicator(modifier = Modifier.size(28.dp))
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (localResults.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.search_local_section),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
                items(localResults, key = { "local_${it.id}" }) { discovery ->
                    LocalSearchCard(
                        title = discovery.title,
                        subtitle = discovery.artist,
                        artworkUrl = discovery.artworkUrl,
                        confidence = discovery.confidence,
                        onPlay = { viewModel.playPreview(discovery) },
                        onAddToQueue = { viewModel.addToQueue(discovery) }
                    )
                }
            }
            if (externalResults.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.search_web_section),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
                items(externalResults, key = { "ext_${it.trackId ?: it.trackName}" }) { track ->
                    LocalSearchCard(
                        title = track.trackName.orEmpty(),
                        subtitle = track.artistName.orEmpty(),
                        artworkUrl = track.artworkUrlLarge,
                        confidence = 0f,
                        onPlay = { viewModel.playITunesPreview(track) },
                        onAddToQueue = null
                    )
                }
            }
            if (!searching && query.isNotBlank() && localResults.isEmpty() && externalResults.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.search_no_results),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LocalSearchCard(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    confidence: Float,
    onPlay: () -> Unit,
    onAddToQueue: (() -> Unit)?
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (artworkUrl != null) {
                AsyncImage(
                    model = artworkUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                DiscoveryArtwork(
                    artworkUrl = null,
                    title = title,
                    modifier = Modifier.size(48.dp)
                )
            }
            Spacer(modifier = Modifier.size(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                MatchStrengthLabel(confidence = confidence)
            }
            IconButton(onClick = onPlay) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = stringResource(R.string.action_play)
                )
            }
            if (onAddToQueue != null) {
                IconButton(onClick = onAddToQueue) {
                    Icon(
                        imageVector = Icons.Filled.PlaylistAdd,
                        contentDescription = stringResource(R.string.action_add_to_queue)
                    )
                }
            }
        }
    }
}

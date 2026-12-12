package com.algorhythm.pro.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.algorhythm.pro.R
import com.algorhythm.pro.network.ITunesTrack
import com.algorhythm.pro.ui.AlgoViewModel
import com.algorhythm.pro.ui.LoadingIndicator

@Composable
fun DiscoverScreen(viewModel: AlgoViewModel) {
    val latest by viewModel.latestDiscovery.collectAsStateWithLifecycle()
    val recommendations by viewModel.recommendations.collectAsStateWithLifecycle()
    val recommendationsLoading by viewModel.recommendationsLoading.collectAsStateWithLifecycle()
    val itunesResults by viewModel.itunesResults.collectAsStateWithLifecycle()
    val itunesSearching by viewModel.itunesSearching.collectAsStateWithLifecycle()
    val nowPlayingId by viewModel.nowPlayingId.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.tab_discover),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
        item {
            SimilarSection(
                latestTitle = latest?.title.orEmpty(),
                latestGenre = latest?.genre.orEmpty(),
                latestNarrative = latest?.narrativeFlow.orEmpty(),
                loading = recommendationsLoading,
                recommendations = recommendations,
                onFindSimilar = {
                    viewModel.loadRecommendations(
                        genre = latest?.genre.orEmpty(),
                        characteristics = latest?.narrativeFlow.orEmpty()
                            .ifBlank { latest?.artist.orEmpty() }
                    )
                }
            )
        }
        item {
            Text(
                text = stringResource(R.string.discover_search_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 16.dp)
            )
            Text(
                text = stringResource(R.string.discover_search_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            SearchField(onSearch = { viewModel.searchITunes(it) })
        }
        if (itunesSearching) {
            item { LoadingIndicator() }
        }
        if (itunesResults.isNotEmpty()) {
            items(itunesResults, key = { it.trackId ?: it.hashCode().toLong() }) { track ->
                ITunesResultCard(
                    track = track,
                    isPlaying = nowPlayingId == track.trackId?.toString(),
                    onPlay = { viewModel.playITunesPreview(track) }
                )
            }
        }
    }
}

@Composable
private fun SimilarSection(
    latestTitle: String,
    latestGenre: String,
    latestNarrative: String,
    loading: Boolean,
    recommendations: List<com.algorhythm.pro.model.UserDiscovery>,
    onFindSimilar: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = if (latestTitle.isBlank()) {
                    stringResource(R.string.discover_similar_title_generic)
                } else {
                    stringResource(R.string.discover_similar_title, latestTitle)
                },
                style = MaterialTheme.typography.titleMedium
            )
            if (latestGenre.isNotBlank()) {
                Text(
                    text = latestGenre,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            if (loading) {
                LoadingIndicator()
            } else if (recommendations.isEmpty()) {
                Text(
                    text = stringResource(R.string.discover_similar_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = onFindSimilar) {
                    Text(stringResource(R.string.discover_find_similar_action))
                }
            } else {
                recommendations.forEach { recommendation ->
                    Column(modifier = Modifier.padding(vertical = 8.dp)) {
                        Text(
                            text = recommendation.title,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = recommendation.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (recommendation.narrativeFlow.isNotBlank()) {
                            Text(
                                text = recommendation.narrativeFlow,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(onClick = onFindSimilar) {
                    Text(stringResource(R.string.discover_refresh_action))
                }
            }
        }
    }
}

@Composable
private fun SearchField(onSearch: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(stringResource(R.string.discover_search_field_hint)) },
        singleLine = true,
        trailingIcon = {
            IconButton(onClick = { onSearch(query.trim()) }) {
                Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.action_search))
            }
        }
    )
}

@Composable
private fun ITunesResultCard(track: ITunesTrack, isPlaying: Boolean, onPlay: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.trackName.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artistName.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (track.previewUrl != null) {
                IconButton(onClick = onPlay) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.action_play)
                    )
                }
            }
        }
    }
}

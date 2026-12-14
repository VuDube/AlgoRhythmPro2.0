package com.algorhythm.pro.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.algorhythm.pro.AlgoApplication
import com.algorhythm.pro.R
import com.algorhythm.pro.biometric.BiometricAuthManager
import com.algorhythm.pro.biometric.UserSessionProfile
import com.algorhythm.pro.data.ConfigSnapshot
import com.algorhythm.pro.data.ConfigVault
import com.algorhythm.pro.data.DiscoveryRepository
import com.algorhythm.pro.data.RemoteConfig
import com.algorhythm.pro.data.synthesizeRhythmFlow
import com.algorhythm.pro.download.DownloadEngine
import com.algorhythm.pro.download.DownloadState
import com.algorhythm.pro.identification.IdentifiedTrack
import com.algorhythm.pro.identification.IdentificationResult
import com.algorhythm.pro.identification.LibraryMatchEngine
import com.algorhythm.pro.lowram.LowRamOptimizer
import com.algorhythm.pro.lowram.ResourceStrategy
import com.algorhythm.pro.model.UserDiscovery
import com.algorhythm.pro.network.ITunesDefaultClient
import com.algorhythm.pro.network.ITunesTrack
import com.algorhythm.pro.network.LrcLibClient
import com.algorhythm.pro.network.ShazamMatchResult
import com.algorhythm.pro.cactus.AgentTools
import com.algorhythm.pro.cactus.CactusEngine
import com.algorhythm.pro.cactus.IntelligenceGate
import com.algorhythm.pro.cactus.IntelligenceResult
import com.algorhythm.pro.cactus.WhistleFallbackEngine
import com.algorhythm.pro.model.SavedClipEmbedding
import com.algorhythm.pro.identification.ArtworkResolver
import com.algorhythm.pro.imaging.YuvToRgb
import com.algorhythm.pro.player.PlayerConnection
import com.algorhythm.pro.player.PlaybackSnapshot
import com.algorhythm.pro.recognition.AudioCaptureEngine
import com.algorhythm.pro.cactus.AudioVectors
import com.algorhythm.pro.cactus.FallbackMatch
import com.algorhythm.pro.recognition.LiveRecognitionEngine
import com.algorhythm.pro.recognition.LiveResult
import com.algorhythm.pro.telegram.BackupWorker
import com.algorhythm.pro.telegram.SyncState
import com.algorhythm.pro.telegram.TelegramSyncEngine
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface LyricsState {
    data object Hidden : LyricsState
    data object Loading : LyricsState
    data class Ready(val lyrics: String) : LyricsState
    data object Unavailable : LyricsState
}

sealed interface BindingState {
    data object Idle : BindingState
    data class Working(val code: String) : BindingState
    data object Connected : BindingState
    data object Failed : BindingState
}

sealed interface VoiceSearchState {
    data object Idle : VoiceSearchState
    data object Listening : VoiceSearchState
    data object Transcribing : VoiceSearchState
    data class Done(val query: String) : VoiceSearchState
    data class Failed(val message: String) : VoiceSearchState
}

sealed interface VisualMatchState {
    data object Idle : VisualMatchState
    data object Analyzing : VisualMatchState
    data class Ready(val query: String, val sourceHint: String) : VisualMatchState
    data class Failed(val message: String) : VisualMatchState
}

sealed interface LibraryMatchState {
    data object Idle : LibraryMatchState
    data object Matching : LibraryMatchState
    data class Done(val matchedCount: Int) : LibraryMatchState
    data class Failed(val message: String) : LibraryMatchState
}

sealed interface ListenPhase {
    data object Idle : ListenPhase
    data object Listening : ListenPhase
    data class Matched(val discovery: UserDiscovery) : ListenPhase
    data object NoMatch : ListenPhase
    data class Failed(val message: String) : ListenPhase
}

class AlgoViewModel(application: Application) : AndroidViewModel(application) {

    private val discoveryRepository = DiscoveryRepository()
    private val liveEngine: LiveRecognitionEngine by lazy {
        LiveRecognitionEngine(
            context = application,
            remoteConfig = RemoteConfig(application),
            clipFallback = { pcm, rate ->
                clipFallbackEngine(application).match(pcm, rate)
            }
        )
    }

    private fun clipFallbackEngine(application: Application): WhistleFallbackEngine {
        if (!::cachedFallbackEngine.isInitialized) {
            cachedFallbackEngine = WhistleFallbackEngine(
                dao = AlgoApplication.instance.database.clipEmbeddingDao()
            ) { pcm ->
                CactusEngine.getInstance(application).embedAudio(pcm)
            }
        }
        return cachedFallbackEngine
    }

    private lateinit var cachedFallbackEngine: WhistleFallbackEngine
    private val playerConnection = PlayerConnection(application)
    private val downloadEngine = DownloadEngine(application)

    val resourceStrategy: ResourceStrategy =
        LowRamOptimizer.getDeviceResourceStrategy(application)

    val profiles: List<UserSessionProfile> = BiometricAuthManager.sessionProfiles

    private val profileIdFlow = MutableStateFlow(AlgoApplication.instance.activeProfileId)
    private val databaseTick = MutableStateFlow(0)
    private val profileStream = combine(profileIdFlow, databaseTick) { id, _ -> id }

    val activeProfile: StateFlow<UserSessionProfile> = profileStream
        .map { id ->
            BiometricAuthManager.sessionProfiles.firstOrNull { it.id == id }
                ?: BiometricAuthManager.sessionProfiles.first()
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, BiometricAuthManager.sessionProfiles.first())

    val library: StateFlow<List<UserDiscovery>> = profileStream
        .flatMapLatest { discoveryRepository.observeAll() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val searchQueryFlow = MutableStateFlow("")
    private val _favoritesOnly = MutableStateFlow(false)
    val favoritesOnly: StateFlow<Boolean> = _favoritesOnly.asStateFlow()
    private val _exportMessage = MutableStateFlow<Int?>(null)
    val exportMessage: StateFlow<Int?> = _exportMessage.asStateFlow()

    val searchResults: StateFlow<List<UserDiscovery>> =
        combine(profileStream, searchQueryFlow, _favoritesOnly) { _, q, fav -> Triple(q, fav, Unit) }
            .flatMapLatest { (query, fav, _) ->
                when {
                    query.isNotBlank() -> discoveryRepository.search(query).map { list ->
                        if (fav) list.filter { it.favorite } else list
                    }
                    fav -> discoveryRepository.observeFavorites()
                    else -> discoveryRepository.observeAll()
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val searchQuery: StateFlow<String> = searchQueryFlow.asStateFlow()

    val latestDiscovery: StateFlow<UserDiscovery?> = profileStream
        .flatMapLatest { discoveryRepository.observeLatest() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _listenPhase = MutableStateFlow<ListenPhase>(ListenPhase.Idle)
    val listenPhase: StateFlow<ListenPhase> = _listenPhase.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val downloadStatus: StateFlow<DownloadState> = downloadEngine.downloadStatus

    private val _recommendations = MutableStateFlow<List<UserDiscovery>>(emptyList())
    val recommendations: StateFlow<List<UserDiscovery>> = _recommendations.asStateFlow()

    private val _recommendationsLoading = MutableStateFlow(false)
    val recommendationsLoading: StateFlow<Boolean> = _recommendationsLoading.asStateFlow()

    private val _itunesResults = MutableStateFlow<List<ITunesTrack>>(emptyList())
    val itunesResults: StateFlow<List<ITunesTrack>> = _itunesResults.asStateFlow()

    private val _itunesSearching = MutableStateFlow(false)
    val itunesSearching: StateFlow<Boolean> = _itunesSearching.asStateFlow()

    private val _syncState = MutableStateFlow<SyncState>(SyncState.Idle)
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    private val _bindingState = MutableStateFlow<BindingState>(BindingState.Idle)
    val bindingState: StateFlow<BindingState> = _bindingState.asStateFlow()

    private val _configSnapshot = MutableStateFlow(loadConfigSnapshot())
    val configSnapshot: StateFlow<ConfigSnapshot> = _configSnapshot.asStateFlow()

    private val _nowPlayingId = MutableStateFlow<String?>(null)
    val nowPlayingId: StateFlow<String?> = _nowPlayingId.asStateFlow()

    private val _lyricsState = MutableStateFlow<LyricsState>(LyricsState.Hidden)
    val lyricsState: StateFlow<LyricsState> = _lyricsState.asStateFlow()

    private var lyricsJob: Job? = null

    private val _libraryMatchState = MutableStateFlow<LibraryMatchState>(LibraryMatchState.Idle)
    val libraryMatchState: StateFlow<LibraryMatchState> = _libraryMatchState.asStateFlow()

    private var libraryMatchJob: Job? = null

    private var listeningJob: Job? = null

    private val _unifiedQuery = MutableStateFlow("")
    val unifiedQuery: StateFlow<String> = _unifiedQuery.asStateFlow()

    val unifiedLocalResults: StateFlow<List<UserDiscovery>> = _unifiedQuery
        .flatMapLatest { query ->
            if (query.isBlank()) kotlinx.coroutines.flow.flowOf(emptyList()) else discoveryRepository.search(query)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _unifiedExternalResults = MutableStateFlow<List<ITunesTrack>>(emptyList())
    val unifiedExternalResults: StateFlow<List<ITunesTrack>> = _unifiedExternalResults.asStateFlow()

    private val _unifiedSearching = MutableStateFlow(false)
    val unifiedSearching: StateFlow<Boolean> = _unifiedSearching.asStateFlow()

    private val _voiceSearchState = MutableStateFlow<VoiceSearchState>(VoiceSearchState.Idle)
    val voiceSearchState: StateFlow<VoiceSearchState> = _voiceSearchState.asStateFlow()

    private val _visualMatchState = MutableStateFlow<VisualMatchState>(VisualMatchState.Idle)
    val visualMatchState: StateFlow<VisualMatchState> = _visualMatchState.asStateFlow()

    private val voiceCaptureEngine = AudioCaptureEngine()
    private var voiceJob: Job? = null
    private var bindingJob: Job? = null

    val playback: StateFlow<PlaybackSnapshot> = playerConnection.playback

    private companion object {
        const val BACKUP_WORK_NAME = "telegram_backup"
        const val VISUAL_SYSTEM_PROMPT =
            "You resolve what the camera saw into a music search. Call resolve_music_query with " +
                "whatever artist, album, track titles or barcode digits are present. " +
                "Use empty strings for anything not visible."
    }

    fun startListening() {
        val app = getApplication<Application>()
        if (listeningJob?.isActive == true) return
        _statusMessage.value = null
        _listenPhase.value = ListenPhase.Listening
        _amplitude.value = 0f
        listeningJob = viewModelScope.launch {
            var capturedClip: ShortArray? = null
            when (val result = liveEngine.recognize(
                onAmplitude = { value -> _amplitude.value = value },
                onMatchClip = { pcm -> capturedClip = pcm }
            )) {
                is LiveResult.Match -> {
                    capturedClip?.let { pcm ->
                        rememberClipEmbedding(result.track.trackKey ?: result.track.title, result.track.title, result.track.artist, pcm)
                    }
                    finalizeMatch(result.track)
                }
                is LiveResult.LocalMatch -> finalizeLocalMatch(result.match)
                LiveResult.NoMatch ->
                    _listenPhase.value = ListenPhase.NoMatch
                is LiveResult.Failure ->
                    _listenPhase.value = ListenPhase.Failed(
                        app.getString(
                            when (result.reason) {
                                LiveResult.Reason.NO_AUDIO -> R.string.error_microphone_unavailable
                                LiveResult.Reason.DISABLED -> R.string.error_recognition_paused
                                LiveResult.Reason.RATE_LIMITED -> R.string.error_service
                                LiveResult.Reason.NETWORK_ERROR -> R.string.error_network
                            }
                        )
                    )
            }
        }
    }

    fun showLyrics(discovery: UserDiscovery) {
        lyricsJob?.cancel()
        _lyricsState.value = LyricsState.Loading
        lyricsJob = viewModelScope.launch {
            _lyricsState.value = try {
                val track = LrcLibClient.service.getLyrics(
                    artistName = discovery.artist,
                    trackName = discovery.title
                )
                val lyrics = track.readableLyrics()
                if (lyrics.isNullOrBlank()) LyricsState.Unavailable else LyricsState.Ready(lyrics)
            } catch (e: Exception) {
                try {
                    val results = LrcLibClient.service.searchLyrics("${discovery.artist} ${discovery.title}")
                    val lyrics = results.firstOrNull { it.plainLyrics != null || it.syncedLyrics != null }?.readableLyrics()
                    if (lyrics.isNullOrBlank()) LyricsState.Unavailable else LyricsState.Ready(lyrics)
                } catch (e2: Exception) {
                    LyricsState.Unavailable
                }
            }
        }
    }

    fun hideLyrics() {
        lyricsJob?.cancel()
        _lyricsState.value = LyricsState.Hidden
    }

    fun matchFromFiles(uris: List<Uri>) {
        if (uris.isEmpty() || libraryMatchJob?.isActive == true) return
        val app = getApplication<Application>()
        _libraryMatchState.value = LibraryMatchState.Matching
        libraryMatchJob = viewModelScope.launch {
            val engine = LibraryMatchEngine()
            var matched = 0
            for (uri in uris) {
                val result = engine.identifyFile(app, uri)
                if (result is IdentificationResult.Match) {
                    saveLibraryMatch(result.track)
                    matched++
                }
            }
            _libraryMatchState.value = if (matched > 0) {
                LibraryMatchState.Done(matched)
            } else {
                LibraryMatchState.Failed(app.getString(R.string.library_match_no_match))
            }
        }
    }

    fun clearLibraryMatch() {
        libraryMatchJob?.cancel()
        _libraryMatchState.value = LibraryMatchState.Idle
    }

    private suspend fun saveLibraryMatch(track: IdentifiedTrack) {
        val app = getApplication<Application>()
        val enrichment = try {
            ITunesDefaultClient.service.searchTrack("${track.artist} ${track.title}", limit = 1)
                .results.firstOrNull()
        } catch (e: Exception) {
            null
        }
        val narrative = synthesizeRhythmFlow(track.genre, "", track.title, track.artist)
        val discovery = UserDiscovery(
            trackId = track.mbid ?: "track_${System.currentTimeMillis()}",
            title = track.title,
            artist = track.artist,
            album = track.album.ifBlank { enrichment?.collectionName.orEmpty() },
            genre = track.genre.ifBlank { enrichment?.primaryGenreName.orEmpty() },
            confidence = track.score,
            narrativeFlow = narrative,
            streamUrl = enrichment?.previewUrl,
            artworkUrl = enrichment?.artworkUrlLarge,
            mbid = track.mbid,
            acoustid = track.acoustid,
            identifiedAt = System.currentTimeMillis()
        )
        discoveryRepository.insert(discovery)
    }

    fun cancelListening() {
        listeningJob?.cancel()
        listeningJob = null
        _listenPhase.value = ListenPhase.Idle
        _statusMessage.value = null
    }

    fun dismissMatch() {
        if (_listenPhase.value is ListenPhase.Matched) {
            _listenPhase.value = ListenPhase.Idle
        }
    }

    fun clearStatus() {
        _statusMessage.value = null
    }

    private suspend fun finalizeMatch(track: ShazamMatchResult) {
        val app = getApplication<Application>()
        _statusMessage.value = app.getString(R.string.status_found_adding_details)

        val enrichment = try {
            ITunesDefaultClient.service.searchTrack("${track.artist} ${track.title}", limit = 1)
                .results.firstOrNull()
        } catch (e: Exception) {
            null
        }

        val narrative = synthesizeRhythmFlow(
            enrichment?.primaryGenreName.orEmpty(),
            "",
            track.title,
            track.artist
        )

        val discovery = UserDiscovery(
            trackId = track.trackKey ?: "track_${System.currentTimeMillis()}",
            title = track.title,
            artist = track.artist,
            album = enrichment?.collectionName.orEmpty(),
            genre = enrichment?.primaryGenreName.orEmpty(),
            confidence = 1f,
            narrativeFlow = narrative,
            streamUrl = enrichment?.previewUrl,
            artworkUrl = enrichment?.artworkUrlLarge ?: track.artworkUrl,
            mbid = null,
            acoustid = null,
            identifiedAt = System.currentTimeMillis()
        )
        val savedId = discoveryRepository.insert(discovery)
        _listenPhase.value = ListenPhase.Matched(discovery.copy(id = savedId.toInt()))
        _statusMessage.value = null
    }

    private suspend fun finalizeLocalMatch(match: FallbackMatch) {
        val app = getApplication<Application>()
        val narrative = synthesizeRhythmFlow("", app.getString(R.string.local_match_source), match.title, match.artist)
        val discovery = UserDiscovery(
            trackId = match.trackId,
            title = match.title,
            artist = match.artist,
            album = "",
            genre = "",
            confidence = match.score,
            narrativeFlow = narrative,
            streamUrl = null,
            artworkUrl = null,
            mbid = null,
            acoustid = null,
            identifiedAt = System.currentTimeMillis()
        )
        val savedId = discoveryRepository.insert(discovery)
        _listenPhase.value = ListenPhase.Matched(discovery.copy(id = savedId.toInt()))
        _statusMessage.value = null
    }

    private fun rememberClipEmbedding(trackId: String, title: String, artist: String, pcm: ShortArray) {
        if (pcm.size < 16000 * WhistleFallbackEngine.MIN_CLIP_SECONDS) return
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.Default) {
            val engine = CactusEngine.getInstance(app)
            val result = engine.embedAudio(AudioVectors.toFloatPcm(pcm))
            if (result is IntelligenceResult.Success) {
                AlgoApplication.instance.database.clipEmbeddingDao().insert(
                    SavedClipEmbedding(
                        trackId = trackId,
                        title = title,
                        artist = artist,
                        embedding = WhistleFallbackEngine.encodePackedF16(result.value),
                        captureDate = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    fun setFavoritesOnly(enabled: Boolean) {
        _favoritesOnly.value = enabled
    }

    fun toggleFavorite(discovery: UserDiscovery) {
        viewModelScope.launch {
            discoveryRepository.setFavorite(discovery.id, !discovery.favorite)
        }
    }

    fun exportListeningData(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val discoveries = discoveryRepository.getAllOnce()
                app.contentResolver.openOutputStream(uri)?.use { output ->
                    output.bufferedWriter(Charsets.UTF_8).use { writer ->
                        for (discovery in discoveries) {
                            val record = org.json.JSONObject()
                                .put("prompt", "Identify the song the user heard")
                                .put("title", discovery.title)
                                .put("artist", discovery.artist)
                                .put("album", discovery.album)
                                .put("genre", discovery.genre)
                                .put("favorite", discovery.favorite)
                                .put("timestamp", discovery.timestamp)
                            writer.write(record.toString())
                            writer.newLine()
                        }
                    }
                } ?: throw IllegalStateException("Export target unavailable")
                _exportMessage.value = R.string.export_done
            } catch (e: Exception) {
                _exportMessage.value = R.string.export_error
            }
        }
    }

    fun clearExportMessage() {
        _exportMessage.value = null
    }

    fun switchProfile(profileId: Int) {
        if (profileIdFlow.value == profileId) return
        AlgoApplication.instance.switchDatabaseForProfile(profileId)
        profileIdFlow.value = profileId
        _recommendations.value = emptyList()
        _listenPhase.value = ListenPhase.Idle
    }

    fun searchLibrary(query: String) {
        searchQueryFlow.value = query
    }

    fun deleteDiscovery(id: Int) {
        viewModelScope.launch {
            discoveryRepository.deleteById(id)
            if ((_listenPhase.value as? ListenPhase.Matched)?.discovery?.id == id) {
                _listenPhase.value = ListenPhase.Idle
            }
        }
    }

    fun clearLibrary() {
        viewModelScope.launch {
            discoveryRepository.clearAll()
            _listenPhase.value = ListenPhase.Idle
        }
    }

    fun playPreview(discovery: UserDiscovery) {
        val url = discovery.streamUrl ?: return
        playerConnection.playUrl(url, discovery.title, discovery.artist, discovery.artworkUrl)
        _nowPlayingId.value = discovery.trackId
        persistQueue()
    }

    fun playFromLibrary(startIndex: Int) {
        val playable = library.value.filter { it.streamUrl != null }
        if (playable.isEmpty()) return
        val clampedIndex = startIndex.coerceIn(0, playable.size - 1)
        playerConnection.setQueue(
            playable.map { item ->
                PlayerConnection.QueuedItem(
                    mediaId = item.trackId,
                    title = item.title,
                    artist = item.artist,
                    sourceUri = item.streamUrl ?: return@map null,
                    artworkUrl = item.artworkUrl
                )
            }.filterNotNull(),
            clampedIndex
        )
        playable.getOrNull(clampedIndex)?.let { _nowPlayingId.value = it.trackId }
        persistQueue()
    }

    fun addToQueue(discovery: UserDiscovery) {
        val url = discovery.streamUrl ?: return
        playerConnection.addToQueue(url, discovery.title, discovery.artist, discovery.artworkUrl)
        persistQueue()
    }

    fun removeFromQueue(index: Int) {
        playerConnection.removeAt(index)
        persistQueue()
    }

    fun moveInQueue(from: Int, to: Int) {
        playerConnection.moveItem(from, to)
        persistQueue()
    }

    fun playQueueIndex(index: Int) {
        playerConnection.playAt(index)
    }

    fun togglePlayback() {
        if (playerConnection.isPlaying) playerConnection.pause() else playerConnection.resume()
    }

    fun nextTrack() {
        playerConnection.next()
    }

    fun previousTrack() {
        playerConnection.previous()
    }

    fun seekTo(positionMs: Long) {
        playerConnection.seekTo(positionMs)
    }

    fun seekBy(deltaMs: Long) {
        playerConnection.seekBy(deltaMs)
    }

    fun setPlaybackSpeed(speed: Float) {
        playerConnection.setSpeed(speed)
    }

    fun toggleShuffle() {
        playerConnection.setShuffle(!playerConnection.playback.value.shuffleEnabled)
    }

    fun cycleRepeatMode() {
        val next = when (playerConnection.playback.value.repeatMode) {
            PlaybackSnapshot.REPEAT_OFF -> PlaybackSnapshot.REPEAT_ALL
            PlaybackSnapshot.REPEAT_ALL -> PlaybackSnapshot.REPEAT_ONE
            else -> PlaybackSnapshot.REPEAT_OFF
        }
        playerConnection.setRepeatMode(next)
    }

    fun stopPlayback() {
        playerConnection.stop()
        _nowPlayingId.value = null
        viewModelScope.launch { currentPlaybackDao().clearQueue() }
    }

    private fun currentPlaybackDao() = AlgoApplication.instance.database.playbackDao()

    private fun persistQueue() {
        viewModelScope.launch(Dispatchers.IO) {
            val dao = currentPlaybackDao()
            dao.clearQueue()
            val snapshot = playerConnection.playback.value
            val items = playerQueueItems()
            if (items.isNotEmpty()) {
                dao.insertAll(items.mapIndexed { index, item ->
                    com.algorhythm.pro.model.QueuedTrack(
                        position = index,
                        mediaId = item.mediaId,
                        title = item.title,
                        artist = item.artist,
                        sourceUri = item.sourceUri,
                        artworkUrl = item.artworkUrl
                    )
                })
            }
        }
    }

    private fun playerQueueItems(): List<PlayerConnection.QueuedItem> {
        val controllerItems = playerConnection.queuedItems()
        if (controllerItems.isNotEmpty()) return controllerItems
        return library.value.filter { it.streamUrl != null }.map {
            PlayerConnection.QueuedItem(
                mediaId = it.trackId,
                title = it.title,
                artist = it.artist,
                sourceUri = it.streamUrl.orEmpty(),
                artworkUrl = it.artworkUrl
            )
        }
    }

    private fun restoreQueue() {
        viewModelScope.launch(Dispatchers.IO) {
            val saved = currentPlaybackDao().getQueue()
            if (saved.isEmpty()) return@launch
            val items = saved.map {
                PlayerConnection.QueuedItem(
                    mediaId = it.mediaId,
                    title = it.title,
                    artist = it.artist,
                    sourceUri = it.sourceUri,
                    artworkUrl = it.artworkUrl
                )
            }
            playerConnection.restoreQueue(items)
        }
    }

    fun pausePreview() {
        playerConnection.pause()
        _nowPlayingId.value = null
    }

    fun resumePreview() {
        playerConnection.resume()
    }

    fun downloadTrack(discovery: UserDiscovery) {
        downloadEngine.startDownload(
            trackId = discovery.trackId,
            streamUrl = discovery.streamUrl,
            title = discovery.title,
            artist = discovery.artist
        )
    }

    fun loadRecommendations(genre: String, characteristics: String) {
        if (_recommendationsLoading.value) return
        viewModelScope.launch {
            _recommendationsLoading.value = true
            _recommendations.value = discoveryRepository.fetchAiRecommendations(genre, characteristics)
            _recommendationsLoading.value = false
        }
    }

    fun clearRecommendations() {
        _recommendations.value = emptyList()
    }

    fun setUnifiedQuery(query: String) {
        _unifiedQuery.value = query
        if (query.isBlank()) {
            _unifiedExternalResults.value = emptyList()
        } else {
            searchITunesInternal(query)
        }
    }

    fun clearUnifiedSearch() {
        _unifiedQuery.value = ""
        _unifiedExternalResults.value = emptyList()
        _voiceSearchState.value = VoiceSearchState.Idle
        _visualMatchState.value = VisualMatchState.Idle
    }

    private fun searchITunesInternal(query: String) {
        if (_unifiedSearching.value) return
        viewModelScope.launch {
            _unifiedSearching.value = true
            _unifiedExternalResults.value = try {
                ITunesDefaultClient.service.searchTrack(query, limit = 15).results
            } catch (e: Exception) {
                emptyList()
            }
            _unifiedSearching.value = false
        }
    }

    fun intelligenceAvailable(): Boolean {
        val app = getApplication<Application>()
        val assets: List<String> = runCatching { app.assets.list("models").orEmpty().toList() }.getOrDefault(emptyList())
        val support = IntelligenceGate.evaluate(
            abiSupported = CactusEngine.getInstance(app).isSupported,
            assetPaths = assets,
            deviceCapable = IntelligenceGate.isDeviceCapable(app),
            featureEnabled = remotePolicy().voiceEnabled
        )
        return support.available
    }

    fun visualAvailable(): Boolean {
        val app = getApplication<Application>()
        val assets: List<String> = runCatching { app.assets.list("models").orEmpty().toList() }.getOrDefault(emptyList())
        val support = IntelligenceGate.evaluate(
            abiSupported = CactusEngine.getInstance(app).isSupported,
            assetPaths = assets,
            deviceCapable = IntelligenceGate.isDeviceCapable(app),
            featureEnabled = remotePolicy().visualEnabled
        )
        return support.available
    }

    private fun remotePolicy(): com.algorhythm.pro.data.LiveLookupPolicy =
        liveEngine.policySnapshot()

    fun startVoiceSearch() {
        if (voiceJob?.isActive == true) return
        val app = getApplication<Application>()
        if (!intelligenceAvailable()) {
            _voiceSearchState.value = VoiceSearchState.Failed(app.getString(R.string.error_voice_unavailable))
            return
        }
        voiceJob = viewModelScope.launch {
            _voiceSearchState.value = VoiceSearchState.Listening
            val capture = voiceCaptureEngine.capture(app, durationSeconds = 4, sampleRate = 16000)
            if (capture.pcm.isEmpty()) {
                _voiceSearchState.value = VoiceSearchState.Failed(
                    app.getString(R.string.error_microphone_unavailable)
                )
                return@launch
            }
            _voiceSearchState.value = VoiceSearchState.Transcribing
            val pcm = com.algorhythm.pro.cactus.AudioVectors.toFloatPcm(capture.pcm)
            when (val result = CactusEngine.getInstance(app).transcribe(pcm)) {
                is IntelligenceResult.Success -> {
                    val query = result.value.text.trim()
                    if (query.isBlank()) {
                        _voiceSearchState.value = VoiceSearchState.Failed(
                            app.getString(R.string.error_voice_no_speech)
                        )
                    } else {
                        _voiceSearchState.value = VoiceSearchState.Done(query)
                        setUnifiedQuery(query)
                    }
                }
                is IntelligenceResult.Failure -> {
                    _voiceSearchState.value = VoiceSearchState.Failed(
                        app.getString(R.string.error_service)
                    )
                }
            }
        }
    }

    fun resetVoiceSearch() {
        voiceJob?.cancel()
        _voiceSearchState.value = VoiceSearchState.Idle
    }
    fun clearVisualMatch() {
        _visualMatchState.value = VisualMatchState.Idle
    }

    fun runVisualMatch(
        yPlane: ByteArray,
        uPlane: ByteArray,
        vPlane: ByteArray,
        width: Int,
        height: Int,
        yRowStride: Int,
        uvRowStride: Int,
        uvPixelStride: Int,
        barcode: String?
    ) {
        if (_visualMatchState.value is VisualMatchState.Analyzing) return
        val app = getApplication<Application>()
        if (!visualAvailable()) {
            _visualMatchState.value = VisualMatchState.Failed(app.getString(R.string.error_visual_unavailable))
            return
        }
        viewModelScope.launch {
            _visualMatchState.value = VisualMatchState.Analyzing
            val rgb = YuvToRgb.convert(
                yPlane, uPlane, vPlane, width, height, yRowStride, uvRowStride, uvPixelStride
            )
            val engine = CactusEngine.getInstance(app)
            val describe = engine.describeImage(
                rgb = rgb,
                width = width,
                height = height,
                keywords = listOf("album cover", "record sleeve", "tracklist", "barcode", "poster")
            )
            val description = when (describe) {
                is IntelligenceResult.Success -> describe.value
                is IntelligenceResult.Failure -> ""
            }
            val extractionInput = buildString {
                append("Visual scene: ")
                append(description.ifBlank { app.getString(R.string.visual_no_scene) })
                barcode?.let { append(" Decoded barcode digits: $it") }
            }
            val turn = engine.runAgentTurn(
                input = extractionInput,
                systemPrompt = VISUAL_SYSTEM_PROMPT,
                toolsJson = AgentTools.buildExtractionToolsJson(
                    AgentTools.musicResolveSchema(),
                    "resolve_music_query",
                    "Extracts the artist, album, track titles and barcode from the visual description."
                )
            )
            when (turn) {
                is IntelligenceResult.Success -> {
                    val arguments = turn.value.actions.firstOrNull()?.argumentsJson
                    val query = parseVisualQuery(arguments)
                    if (query.isNullOrBlank()) {
                        _visualMatchState.value = VisualMatchState.Failed(
                            app.getString(R.string.visual_no_match)
                        )
                    } else {
                        _visualMatchState.value = VisualMatchState.Ready(query, description)
                        setUnifiedQuery(query)
                    }
                }
                is IntelligenceResult.Failure -> {
                    _visualMatchState.value = VisualMatchState.Failed(
                        app.getString(R.string.error_service)
                    )
                }
            }
        }
    }

    private fun parseVisualQuery(argumentsJson: String?): String? {
        val raw = argumentsJson ?: return null
        return runCatching {
            val json = org.json.JSONObject(raw)
            val artist = json.optString("artist")
            val album = json.optString("album")
            val tracks = mutableListOf<String>()
            val trackArray = json.optJSONArray("tracks")
            if (trackArray != null) {
                for (i in 0 until trackArray.length()) {
                    val track = trackArray.optString(i)
                    if (track.isNotBlank()) tracks.add(track)
                }
            }
            listOfNotNull(
                artist.takeIf { it.isNotBlank() },
                album.takeIf { it.isNotBlank() },
                tracks.firstOrNull { it.isNotBlank() }
            ).joinToString(" ").trim().takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun searchITunes(query: String) {
        if (query.isBlank() || _itunesSearching.value) return
        viewModelScope.launch {
            _itunesSearching.value = true
            _itunesResults.value = try {
                ITunesDefaultClient.service.searchTrack(query, limit = 15).results
            } catch (e: Exception) {
                emptyList()
            }
            _itunesSearching.value = false
        }
    }

    fun playITunesPreview(track: ITunesTrack) {
        val url = track.previewUrl ?: return
        playerConnection.playUrl(
            url,
            track.trackName.orEmpty(),
            track.artistName.orEmpty(),
            track.artworkUrlLarge
        )
        _nowPlayingId.value = track.trackId?.toString()
    }

    fun saveCredentials(geminiKey: String, acoustidKey: String, botToken: String, chatId: String) {
        ConfigVault.saveCredentials(geminiKey, acoustidKey, botToken, chatId)
        _configSnapshot.value = loadConfigSnapshot()
        schedulePeriodicBackup(_configSnapshot.value.telegramConfigured)
    }

    private fun schedulePeriodicBackup(configured: Boolean) {
        val workManager = WorkManager.getInstance(getApplication())
        if (configured) {
            val request = PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            workManager.enqueueUniquePeriodicWork(
                BACKUP_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        } else {
            workManager.cancelUniqueWork(BACKUP_WORK_NAME)
        }
    }

    fun setVaultLock(enabled: Boolean) {
        ConfigVault.setVaultLockEnabled(enabled)
        _configSnapshot.value = loadConfigSnapshot()
    }

    fun backupNow(passphrase: CharArray?, rememberKey: Boolean) {
        if (_syncState.value is SyncState.Working) return
        viewModelScope.launch {
            if (rememberKey && passphrase != null && passphrase.isNotEmpty()) {
                ConfigVault.saveBackupPassphrase(String(passphrase))
            }
            _syncState.value = TelegramSyncEngine.backup(getApplication(), passphrase)
        }
    }

    fun restoreBackup(passphrase: CharArray?) {
        if (_syncState.value is SyncState.Working) return
        viewModelScope.launch {
            _syncState.value = TelegramSyncEngine.restoreLatestBackup(getApplication(), passphrase)
            databaseTick.value += 1
        }
    }

    fun startChatBinding() {
        if (_bindingState.value is BindingState.Working) return
        val code = TelegramSyncEngine.generateBindingCode()
        _bindingState.value = BindingState.Working(code)
        bindingJob?.cancel()
        bindingJob = viewModelScope.launch {
            repeat(6) { attempt ->
                kotlinx.coroutines.delay(5000)
                val state = TelegramSyncEngine.bindChat(getApplication(), code)
                if (state is SyncState.Success) {
                    _bindingState.value = BindingState.Connected
                    _configSnapshot.value = loadConfigSnapshot()
                    schedulePeriodicBackup(true)
                    return@launch
                }
                if (attempt == 5) {
                    _bindingState.value = BindingState.Failed
                }
            }
        }
    }

    fun resetBinding() {
        bindingJob?.cancel()
        _bindingState.value = BindingState.Idle
    }

    private fun loadConfigSnapshot(): ConfigSnapshot = ConfigSnapshot(
        geminiConfigured = ConfigVault.isGeminiConfigured(),
        acoustidConfigured = ConfigVault.isAcoustidConfigured(),
        telegramConfigured = ConfigVault.isTelegramConfigured(),
        vaultLockEnabled = ConfigVault.isVaultLockEnabled()
    )

    private val _autoListenEnabled = MutableStateFlow(ConfigVault.getAutoListenEnabled())
    val autoListenEnabled: StateFlow<Boolean> = _autoListenEnabled.asStateFlow()

    fun setAutoListen(enabled: Boolean) {
        val app = getApplication<Application>()
        ConfigVault.saveAutoListenEnabled(enabled)
        _autoListenEnabled.value = enabled
        if (enabled) {
            com.algorhythm.pro.recognition.AutoListenService.start(app)
        } else {
            com.algorhythm.pro.recognition.AutoListenService.stop(app)
        }
    }

    init {
        schedulePeriodicBackup(ConfigVault.isTelegramConfigured())
        restoreQueue()
        if (ConfigVault.getAutoListenEnabled()) {
            com.algorhythm.pro.recognition.AutoListenService.start(getApplication())
        }
    }

    override fun onCleared() {
        playerConnection.release()
    }
}

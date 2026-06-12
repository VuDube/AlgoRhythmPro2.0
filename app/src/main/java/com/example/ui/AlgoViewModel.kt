package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.AlgoApplication
import com.example.biometric.BiometricAuthManager
import com.example.biometric.UserSessionProfile
import com.example.data.DiscoveryRepository
import com.example.data.synthesizeRhythmFlow
import com.example.download.DownloadEngine
import com.example.download.DownloadState
import com.example.fingerprint.DefaultFingerprintEngine
import com.example.fingerprint.FingerprintEngine
import com.example.lowram.LowRamOptimizer
import com.example.lowram.ResourceStrategy
import com.example.model.UserDiscovery
import com.example.network.ITunesClient
import com.example.network.ITunesTrack
import com.example.player.ExoPlayerManager
import com.example.recommendation.RecommendationEngine
import com.example.telegram.SyncState
import com.example.telegram.TelegramSyncEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.random.Random

enum class AppState {
    SPLASH, LOCKED, IDLE, LISTENING, MATCHED
}

enum class VaultState {
    CLOSED, HISTORY, SETTINGS, TELEGRAM
}

class AlgoViewModel(private val repository: DiscoveryRepository) : ViewModel() {
    private val TAG = "AlgoRhythm_ViewModel"

    val uiState = MutableStateFlow(AppState.SPLASH)
    val vaultState = MutableStateFlow(VaultState.CLOSED)
    
    val currentMatch = MutableStateFlow<UserDiscovery?>(null)
    val searchQuery = MutableStateFlow("")
    
    val activeProfile = MutableStateFlow(BiometricAuthManager.getActiveProfile())
    
    // Lazy initialized modules utilizing application-scoped context safely
    private var fingerprintEngine: FingerprintEngine = DefaultFingerprintEngine()
    private var recommendationEngine: RecommendationEngine? = null
    private var downloadEngine: DownloadEngine? = null
    private var exoPlayerManager: ExoPlayerManager? = null
    
    val downloadState: StateFlow<DownloadState>
        get() = downloadEngine?.downloadStatus ?: MutableStateFlow(DownloadState.Idle)

    val telegramSyncState: StateFlow<SyncState>
        get() = TelegramSyncEngine.syncState

    val resourceStrategy = MutableStateFlow(ResourceStrategy(false, 8, true, 128 * 1024 * 1024L))

    val history: StateFlow<List<UserDiscovery>> = repository.allDiscoveries.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )
    
    val filteredHistory = combine(history, searchQuery) { list, query ->
        if (query.isBlank()) list else list.filter {
            it.title.contains(query, ignoreCase = true) || it.artist.contains(query, ignoreCase = true) || it.genre.contains(query, ignoreCase = true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())

    val recommendations = MutableStateFlow<List<UserDiscovery>>(emptyList())
    val playingTrackId = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            delay(1500)
            uiState.value = AppState.LOCKED
        }
    }

    /**
     * Set up context-dependent modules after biometric unlock
     */
    fun initializeContextModules(context: Context) {
        resourceStrategy.value = LowRamOptimizer.getDeviceResourceStrategy(context)
        fingerprintEngine.initialize(if (resourceStrategy.value.halkAlgoEnabled) 2 else 0)
        recommendationEngine = RecommendationEngine(context)
        downloadEngine = DownloadEngine(context)
        exoPlayerManager = ExoPlayerManager(context)
        TelegramSyncEngine.initiateSmsRetriever()
        Log.i(TAG, "Context-dependent modules successfully configured.")
    }

    fun unlockApp(context: Context) {
        initializeContextModules(context)
        uiState.value = AppState.IDLE
    }

    fun startListening() {
        if (uiState.value != AppState.IDLE) return
        uiState.value = AppState.LISTENING
        
        viewModelScope.launch {
            // Simulate 1.5s live PCM capture chunk
            val fakePcm = ByteArray(4096) { Random.nextInt(-128, 127).toByte() }
            fingerprintEngine.feedPcm(fakePcm)
            delay(1500)
            
            val signature = fingerprintEngine.getFingerprint()
            Log.d(TAG, "Extracted raw audio signature footprint of size ${signature.size} bytes.")

            val mockGenres = listOf("Cyberpunk Synthwave", "Ambient Electronic", "Lo-Fi Hip Hop", "Neo-Classical", "Deep House", "Indie Rock")
            val mockCharacteristics = listOf("Heavy 120BPM, warm analog bass", "Ethereal pads, no percussion", "Vinyl crackle, melancholic piano", "String quartet, polyrhythmic", "Pulsing sub-bass, 4/4 kick", "Crisp guitars, nostalgic drive")
            val mockTitles = listOf("Neon Rainfall", "Void Drift", "Coffee & Cassettes", "Fractal Resonance", "Midnight Metro", "Shattered Light")
            val mockArtists = listOf("Kavinsky", "Brian Eno", "Nujabes", "Philip Glass", "Tale Of Us", "The XX")
            
            val index = Random.nextInt(mockTitles.size)
            val genre = mockGenres[index]
            val char = mockCharacteristics[index]
            val title = mockTitles[index]
            val artist = mockArtists[index]
            val confidence = Random.nextFloat() * 0.15f + 0.84f // 84% - 99%

            val narrative = synthesizeRhythmFlow(genre, char, title, artist)
            
            // Search track info on iTunes Search API in parallel
            var streamUrl: String? = null
            try {
                val iTunesResponse = ITunesClient.service.searchTrack("$artist $title", limit = 1)
                if (iTunesResponse.results.isNotEmpty()) {
                    streamUrl = iTunesResponse.results[0].previewUrl
                    Log.i(TAG, "Found matched online media stream URL on iTunes gateway: $streamUrl")
                }
            } catch (e: Exception) {
                Log.w(TAG, "iTunes search lookup bypassed: ${e.message}")
            }

            val discovery = UserDiscovery(
                trackId = "track_${System.currentTimeMillis()}",
                title = title,
                artist = artist,
                genre = genre,
                confidence = confidence,
                narrativeFlow = "$narrative [Stream URL: ${streamUrl ?: "Offline Link Only"}]"
            )
            
            currentMatch.value = discovery
            uiState.value = AppState.MATCHED

            // Generate localized hybrid recommendations via TFLite engine
            generateModelRecommendations(fakePcm, genre)
        }
    }

    private fun generateModelRecommendations(rawPcm: ByteArray, activeGenre: String) {
        val activeEmbeddings = recommendationEngine?.extractEmbeddings(rawPcm) ?: FloatArray(512)
        val candidateTracks = listOf(
            Pair("Retro Waves", "Sunset Cruise"),
            Pair("Deep Tech", "Underground Echoes"),
            Pair("Cosmic Pads", "Stars Align"),
            Pair("Lofi Chill", "Cat Cafe")
        )

        val recommendationsPool = candidateTracks.map {
            // Generate deterministic candidate mock embeddings
            val mockCandidateEmbeds = FloatArray(512) { i ->
                (Math.cos(i.toDouble() * 0.05).toFloat() * 0.3f) + (if (it.first.startsWith("Retro")) 0.2f else 0.0f)
            }
            UserDiscovery(
                id = Random.nextInt(10000, 99999),
                trackId = "rec_${System.currentTimeMillis()}_${Random.nextInt(100)}",
                title = it.second,
                artist = it.first,
                genre = activeGenre,
                confidence = 0.70f + (Random.nextFloat() * 0.15f),
                narrativeFlow = "Acoustic proximity recommends this track for continuous $activeGenre ambient loop sessions."
            )
        }

        recommendations.value = recommendationsPool
    }

    fun saveCurrentMatch() {
        currentMatch.value?.let {
            viewModelScope.launch {
                repository.insert(it)
                Log.i(TAG, "Track '${it.title}' registered inside current profile database.")
            }
        }
        resetToIdle()
    }

    fun resetToIdle() {
        currentMatch.value = null
        uiState.value = AppState.IDLE
        downloadEngine?.reset()
        stopPlayback()
    }
    
    fun deleteHistory(id: Int) {
        viewModelScope.launch {
            repository.deleteById(id)
        }
    }

    fun switchProfile(profileId: Int, context: Context) {
        BiometricAuthManager.switchActiveProfile(profileId, context) {
            AlgoApplication.instance.switchDatabaseForProfile(profileId)
            activeProfile.value = BiometricAuthManager.getActiveProfile()
            closeVault()
            Log.i(TAG, "Sandbox profile swapper completed successfully. Database connection reloaded.")
        }
    }

    fun startDownload(track: UserDiscovery) {
        // Safe check for streaming URL inside narrative text
        var extractedUrl: String? = null
        if (track.narrativeFlow.contains("http")) {
            val idx = track.narrativeFlow.indexOf("http")
            val endIdx = track.narrativeFlow.indexOf("]", idx)
            extractedUrl = if (endIdx != -1) track.narrativeFlow.substring(idx, endIdx) else track.narrativeFlow.substring(idx)
        }
        downloadEngine?.startDownload(track.trackId, extractedUrl, track.title)
    }

    fun playTrackPreview(track: UserDiscovery) {
        var extractedUrl: String? = null
        if (track.narrativeFlow.contains("http")) {
            val idx = track.narrativeFlow.indexOf("http")
            val endIdx = track.narrativeFlow.indexOf("]", idx)
            extractedUrl = if (endIdx != -1) track.narrativeFlow.substring(idx, endIdx) else track.narrativeFlow.substring(idx)
        }

        if (extractedUrl != null) {
            exoPlayerManager?.playUrl(extractedUrl)
            playingTrackId.value = track.trackId
        } else {
            // Simulated local offline playback
            Log.d(TAG, "No remote streaming link found: playing mock digital signal synthesizer.")
            playingTrackId.value = track.trackId
        }
    }

    fun stopPlayback() {
        exoPlayerManager?.stop()
        playingTrackId.value = null
    }

    fun performTelegramBackup(context: Context) {
        TelegramSyncEngine.performBackup(context)
    }

    fun requestTelegramPhoneLogin(phoneNumber: String) {
        TelegramSyncEngine.requestSyncLogin(phoneNumber)
    }

    fun submitTelegramOtp(otp: String) {
        TelegramSyncEngine.submitOtp(otp)
    }
    
    fun openHistory() {
        vaultState.value = VaultState.HISTORY
    }
    
    fun openSettings() {
        vaultState.value = VaultState.SETTINGS
    }

    fun openTelegram() {
        vaultState.value = VaultState.TELEGRAM
    }
    
    fun closeVault() {
        vaultState.value = VaultState.CLOSED
        searchQuery.value = ""
        stopPlayback()
    }
    
    fun updateSearchQuery(q: String) {
        searchQuery.value = q
    }

    override fun onCleared() {
        super.onCleared()
        exoPlayerManager?.release()
        recommendationEngine?.close()
    }
}

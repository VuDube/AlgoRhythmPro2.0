package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DiscoveryRepository
import com.example.data.synthesizeRhythmFlow
import com.example.model.UserDiscovery
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.random.Random

enum class AppState {
    SPLASH, LOCKED, IDLE, LISTENING, MATCHED
}

enum class VaultState {
    CLOSED, HISTORY, SETTINGS
}

class AlgoViewModel(private val repository: DiscoveryRepository) : ViewModel() {

    val uiState = MutableStateFlow(AppState.SPLASH)
    val vaultState = MutableStateFlow(VaultState.CLOSED)
    
    val currentMatch = MutableStateFlow<UserDiscovery?>(null)
    val searchQuery = MutableStateFlow("")
    
    val history: StateFlow<List<UserDiscovery>> = repository.allDiscoveries.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )
    
    val filteredHistory = combine(history, searchQuery) { list, query ->
        if (query.isBlank()) list else list.filter {
            it.title.contains(query, ignoreCase = true) || it.artist.contains(query, ignoreCase = true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())

    init {
        viewModelScope.launch {
            // Simulate splash loading (model cache logic validation)
            delay(1500)
            uiState.value = AppState.LOCKED
        }
    }

    fun unlockApp() {
        uiState.value = AppState.IDLE
    }

    fun startListening() {
        if (uiState.value != AppState.IDLE) return
        uiState.value = AppState.LISTENING
        
        viewModelScope.launch {
            // Simulate 500ms Edge-Native Data Lifecycle
            delay(1500)
            
            val mockGenres = listOf("Cyberpunk Synthwave", "Ambient Electronic", "Lo-Fi Hip Hop", "Neo-Classical", "Deep House")
            val mockCharacteristics = listOf("Heavy 120BPM, warm analog bass", "Ethereal pads, no percussion", "Vinyl crackle, melancholic piano", "String quartet, polyrhythmic", "Pulsing sub-bass, 4/4 kick")
            val mockTitles = listOf("Neon Rainfall", "Void Drift", "Coffee & Cassettes", "Fractal Resonance", "Midnight Metro")
            val mockArtists = listOf("Kavinsky", "Brian Eno", "Nujabes", "Philip Glass", "Tale Of Us")
            
            val genre = mockGenres.random()
            val char = mockCharacteristics.random()
            val title = mockTitles.random()
            val artist = mockArtists.random()
            val confidence = Random.nextFloat() * 0.15f + 0.84f // 84% - 99%

            val narrative = synthesizeRhythmFlow(genre, char, title, artist)
            
            val discovery = UserDiscovery(
                trackId = "track_${System.currentTimeMillis()}",
                title = title,
                artist = artist,
                genre = genre,
                confidence = confidence,
                narrativeFlow = narrative
            )
            
            currentMatch.value = discovery
            uiState.value = AppState.MATCHED
        }
    }

    fun saveCurrentMatch() {
        currentMatch.value?.let {
            viewModelScope.launch {
                repository.insert(it)
            }
        }
        resetToIdle()
    }

    fun resetToIdle() {
        currentMatch.value = null
        uiState.value = AppState.IDLE
    }
    
    fun deleteHistory(id: Int) {
        viewModelScope.launch {
            repository.deleteById(id)
        }
    }
    
    fun openHistory() {
        vaultState.value = VaultState.HISTORY
    }
    
    fun openSettings() {
        vaultState.value = VaultState.SETTINGS
    }
    
    fun closeVault() {
        vaultState.value = VaultState.CLOSED
        searchQuery.value = ""
    }
    
    fun updateSearchQuery(q: String) {
        searchQuery.value = q
    }
}

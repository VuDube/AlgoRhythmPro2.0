package com.algorhythm.pro.data

import com.algorhythm.pro.AlgoApplication
import com.algorhythm.pro.model.UserDiscovery
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.flow.Flow

@JsonClass(generateAdapter = true)
data class AiTrackRecommendation(
    val title: String,
    val artist: String,
    val genre: String = "",
    val narrative: String = ""
)

class DiscoveryRepository {

    private fun activeDao(): DiscoveryDao = AlgoApplication.instance.database.discoveryDao()

    fun observeAll(): Flow<List<UserDiscovery>> = activeDao().observeAll()

    fun observeLatest(): Flow<UserDiscovery?> = activeDao().observeLatest()

    fun search(query: String): Flow<List<UserDiscovery>> = activeDao().search(query)

    suspend fun getAllOnce(): List<UserDiscovery> =
        activeDao().getAllOnce()

    fun observeFavorites(): Flow<List<UserDiscovery>> = activeDao().observeFavorites()

    suspend fun setFavorite(id: Int, favorite: Boolean) {
        activeDao().setFavorite(id, favorite)
    }

    suspend fun insert(discovery: UserDiscovery): Long =
        activeDao().insertDiscovery(discovery)

    suspend fun insertAll(discoveries: List<UserDiscovery>) {
        activeDao().insertAll(discoveries)
    }

    suspend fun deleteById(id: Int) {
        activeDao().deleteDiscoveryById(id)
    }

    suspend fun clearAll() {
        activeDao().clearAll()
    }

    suspend fun fetchAiRecommendations(genre: String, characteristics: String): List<UserDiscovery> {
        val apiKey = ConfigVault.getGeminiApiKey()
        if (apiKey.isBlank()) {
            return emptyList()
        }

        val promptText = """
            Suggest exactly 4 real-world tracks that are stylistically similar to:
            Genre: $genre
            Characteristics: $characteristics

            Return the output ONLY as a raw, valid, minified JSON array of objects with the following exact keys:
            - "title": Name of the track
            - "artist": Name of the artist
            - "genre": The genre or a similar sub-genre
            - "narrative": A personalized 2-sentence explanation of why this track matches the listening mood.

            No markdown code blocks, outer tags, backticks or explanations are allowed.
        """.trimIndent()

        val request = GenerateContentRequest(
            contents = listOf(Content(parts = listOf(Part(text = promptText)))),
            systemInstruction = Content(
                parts = listOf(
                    Part(text = "You are a world-class playlist curator. Return objective JSON playlists only.")
                )
            ),
            generationConfig = GenerationConfig(temperature = 0.9, maxOutputTokens = 800)
        )

        for (model in GeminiClient.candidateModels) {
            try {
                val response = GeminiClient.service.generateContent(model, apiKey, request)
                val jsonText = response.candidates?.firstOrNull()?.content?.parts
                    ?.firstNotNullOfOrNull { it.text } ?: continue
                val parsed = parseRecommendations(jsonText)
                if (parsed.isNotEmpty()) {
                    return parsed
                }
            } catch (e: Exception) {
                continue
            }
        }
        return emptyList()
    }

    fun parseRecommendations(rawJson: String): List<UserDiscovery> {
        val cleanJson = rawJson.trim()
            .removePrefix("```json").removePrefix("```")
            .removeSuffix("```")
            .substringAfter('[').substringBeforeLast(']').let { "[$it]" }

        return try {
            val moshi = Moshi.Builder().build()
            val listType = Types.newParameterizedType(List::class.java, AiTrackRecommendation::class.java)
            val adapter = moshi.adapter<List<AiTrackRecommendation>>(listType)
            adapter.fromJson(cleanJson).orEmpty().map { track ->
                UserDiscovery(
                    trackId = "rec_${System.currentTimeMillis()}_${track.title.hashCode()}",
                    title = track.title,
                    artist = track.artist,
                    genre = track.genre,
                    confidence = 0f,
                    narrativeFlow = track.narrative
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}

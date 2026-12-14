package com.algorhythm.pro.identification

import java.util.concurrent.ConcurrentHashMap

object ArtworkResolver {

    private val cache = ConcurrentHashMap<String, String?>()

    fun resolve(
        cacheKey: String,
        shazamCoverArtHq: String? = null,
        shazamCoverArt: String? = null,
        itunesArtwork600: String? = null
    ): String? {
        if (cache.containsKey(cacheKey)) {
            return cache[cacheKey]
        }
        val resolved = shazamCoverArtHq?.takeIf { it.isNotBlank() }
            ?: shazamCoverArt?.takeIf { it.isNotBlank() }
            ?: itunesArtwork600?.takeIf { it.isNotBlank() }
        cache[cacheKey] = resolved
        return resolved
    }

    fun clearCache() {
        cache.clear()
    }
}

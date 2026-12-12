package com.algorhythm.pro.download

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.concurrent.TimeUnit

sealed class DownloadState {
    data object Idle : DownloadState()
    data class Progress(
        val percentage: Int,
        val bytesDownloaded: Long,
        val totalBytes: Long
    ) : DownloadState()

    data class Success(val uri: Uri?, val fileName: String) : DownloadState()
    data class Failure(val message: String) : DownloadState()
}

class DownloadEngine(private val context: Context) {

    private val scope = CoroutineScope(Dispatchers.IO)
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val _downloadStatus = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val downloadStatus = _downloadStatus.asStateFlow()

    @Volatile
    private var activeJob: Job? = null

    fun startDownload(trackId: String, streamUrl: String?, title: String, artist: String) {
        if (streamUrl.isNullOrBlank()) {
            _downloadStatus.value = DownloadState.Failure("No audio preview is available for this track.")
            return
        }
        _downloadStatus.value = DownloadState.Progress(0, 0, 0)
        activeJob = scope.launch {
            try {
                downloadHttpFile(trackId, streamUrl, title, artist)
            } catch (e: Exception) {
                Log.e(TAG, "Download failed: ${e.message}")
                _downloadStatus.value = DownloadState.Failure("Download interrupted: ${e.message ?: "unknown error"}")
            }
        }
    }

    fun cancel() {
        activeJob?.cancel()
        activeJob = null
        _downloadStatus.value = DownloadState.Idle
    }

    fun reset() {
        _downloadStatus.value = DownloadState.Idle
    }

    private suspend fun downloadHttpFile(
        trackId: String,
        sourceUrl: String,
        title: String,
        artist: String
    ) {
        val request = Request.Builder().url(sourceUrl).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                _downloadStatus.value = DownloadState.Failure("The audio source refused the download (code ${response.code}).")
                return
            }
            val contentType = response.header("Content-Type") ?: "audio/mp4"
            val extension = when {
                contentType.contains("mpeg") -> "mp3"
                contentType.contains("mp4") || contentType.contains("m4a") || contentType.contains("aac") -> "m4a"
                contentType.contains("ogg") -> "ogg"
                contentType.contains("wav") -> "wav"
                else -> sourceUrl.substringAfterLast('.', "m4a").take(4)
            }
            val fileName = sanitizeFileName("$artist - $title").ifBlank { "track_$trackId" } + ".$extension"
            val totalBytes = response.body?.contentLength() ?: -1L
            val body = response.body ?: run {
                _downloadStatus.value = DownloadState.Failure("Empty audio source.")
                return
            }

            val target = openTarget(fileName, contentType)
            var bytesCopied = 0L
            var lastPercent = -1
            try {
                target.openStream().use { output ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            if (activeJob?.isCancelled == true) return
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            bytesCopied += read
                            if (totalBytes > 0) {
                                val percent = (bytesCopied * 100 / totalBytes).toInt()
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    _downloadStatus.value = DownloadState.Progress(percent, bytesCopied, totalBytes)
                                }
                            }
                        }
                    }
                }
                target.onComplete()
                _downloadStatus.value = DownloadState.Success(target.uri, fileName)
            } catch (e: Exception) {
                target.onFailure()
                throw e
            }
        }
    }

    private fun sanitizeFileName(name: String): String =
        name.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(80).trim()

    private fun openTarget(fileName: String, contentType: String): TargetHandle {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, contentType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/AlgoRhythm")
            }
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create the music file.")
            TargetHandle(
                uri = uri,
                openStream = { resolver.openOutputStream(uri) ?: throw IllegalStateException("Could not open the music file.") },
                onComplete = { },
                onFailure = { resolver.delete(uri, null, null) }
            )
        } else {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
                ?: context.filesDir
            val albumDir = File(dir, "AlgoRhythm").apply { mkdirs() }
            val file = File(albumDir, fileName)
            TargetHandle(
                uri = null,
                openStream = { FileOutputStream(file) },
                onComplete = { },
                onFailure = { file.delete() }
            )
        }
    }

    private class TargetHandle(
        val uri: Uri?,
        val openStream: () -> OutputStream,
        val onComplete: () -> Unit,
        val onFailure: () -> Unit
    )

    companion object {
        private const val TAG = "AlgoRhythm_Download"
    }
}

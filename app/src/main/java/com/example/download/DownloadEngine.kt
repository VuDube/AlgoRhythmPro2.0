package com.example.download

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

sealed class DownloadState {
    object Idle : DownloadState()
    data class Progress(val percentage: Int, val bytesDownloaded: Long, val totalBytes: Long) : DownloadState()
    data class Success(val file: File) : DownloadState()
    data class Failure(val error: String) : DownloadState()
}

class DownloadEngine(private val context: Context) {
    private val TAG = "AlgoRhythm_Download"
    private val scope = CoroutineScope(Dispatchers.IO)
    private val _downloadStatus = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val downloadStatus = _downloadStatus.asStateFlow()

    fun startDownload(trackId: String, streamUrl: String?, title: String) {
        _downloadStatus.value = DownloadState.Progress(0, 0, 100)
        Log.i(TAG, "Initiated download request: TrackId=$trackId, Title=$title")

        scope.launch {
            try {
                val outputDir = File(context.cacheDir, "algo_downloads")
                if (!outputDir.exists()) outputDir.mkdirs()
                val outputFile = File(outputDir, "track_${trackId}.mp3")

                if (streamUrl != null && (streamUrl.startsWith("http://") || streamUrl.startsWith("https://"))) {
                    // Real HTTP Stream Download
                    downloadHttpFile(streamUrl, outputFile)
                } else {
                    // Simulate progressive download flow for local simulation compliance
                    simulateFileDownload(outputFile)
                }
            } catch (e: Exception) {
                _downloadStatus.value = DownloadState.Failure("Download interrupted: ${e.message}")
                Log.e(TAG, "Download error trace: ${e.message}")
            }
        }
    }

    private suspend fun downloadHttpFile(sourceUrl: String, destinationFile: File) {
        var connection: HttpURLConnection? = null
        try {
            val url = URL(sourceUrl)
            connection = url.openConnection() as HttpURLConnection
            connection.connect()

            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw Exception("HTTP Server returned code: ${connection.responseCode}")
            }

            val fileLength = connection.contentLength.toLong()
            val input = connection.inputStream
            val output = FileOutputStream(destinationFile)

            val data = ByteArray(4096)
            var total: Long = 0
            var count: Int
            while (input.read(data).also { count = it } != -1) {
                total += count
                if (fileLength > 0) {
                    val progressInt = (total * 100 / fileLength).toInt()
                    _downloadStatus.value = DownloadState.Progress(progressInt, total, fileLength)
                }
                output.write(data, 0, count)
            }

            output.flush()
            output.close()
            input.close()

            _downloadStatus.value = DownloadState.Success(destinationFile)
            Log.i(TAG, "Successfully downloaded remote stream: ${destinationFile.absolutePath}")
        } finally {
            connection?.disconnect()
        }
    }

    private suspend fun simulateFileDownload(destinationFile: File) {
        val totalBytes = 5 * 1024 * 1024L // 5MB simulated
        var bytesDownloaded = 0L
        val randomBytes = ByteArray(1024)

        val output = FileOutputStream(destinationFile)
        for (i in 1..20) {
            delay(100) // 2-second cumulative simulation
            bytesDownloaded += totalBytes / 20
            val percent = (bytesDownloaded * 100 / totalBytes).toInt()
            
            // Write mock bytes
            output.write(randomBytes)
            _downloadStatus.value = DownloadState.Progress(percent, bytesDownloaded, totalBytes)
        }
        output.flush()
        output.close()

        _downloadStatus.value = DownloadState.Success(destinationFile)
        Log.i(TAG, "Successfully captured track stream mock: ${destinationFile.absolutePath}")
    }

    fun reset() {
        _downloadStatus.value = DownloadState.Idle
    }
}

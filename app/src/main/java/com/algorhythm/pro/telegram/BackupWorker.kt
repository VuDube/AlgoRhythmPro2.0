package com.algorhythm.pro.telegram

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class BackupWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val state = TelegramSyncEngine.backup(applicationContext)
        return when (state) {
            is SyncState.Success -> Result.success()
            is SyncState.Failed -> if (runAttemptCount < 3) Result.retry() else Result.failure()
            SyncState.Idle, is SyncState.Working -> Result.retry()
        }
    }
}

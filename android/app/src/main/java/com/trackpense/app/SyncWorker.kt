package com.trackpense.app

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/** Runs when a network connection is available; retries transient failures. */
class SyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val dao = TrackPenseDatabase.get(applicationContext).dao()
        val accounts = dao.allAccounts()
        val pending = dao.pendingTransactions()
        if (pending.isEmpty()) return Result.success()
        val syncResult = SheetsSync.sync(accounts, pending)
        return syncResult.fold(
            onSuccess = {
                dao.markSynced(pending.map { it.transactionId })
                Result.success()
            },
            onFailure = { error ->
                val msg = error.message.orEmpty()
                if (msg.contains("Add your Apps Script") || msg.contains("Unauthorized")) Result.failure()
                else Result.retry()
            }
        )
    }
}

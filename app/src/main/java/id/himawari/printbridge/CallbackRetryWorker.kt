package id.himawari.printbridge

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.ExistingWorkPolicy
import java.util.concurrent.TimeUnit

object CallbackRetryScheduler {
    private const val UNIQUE_WORK = "himawari-callback-retry"

    fun enqueue(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<CallbackRetryWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.LINEAR, 60, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_WORK,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request
        )
    }
}

class CallbackRetryWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    private companion object { const val MAX_ATTEMPTS = 40 }

    override fun doWork(): Result {
        val store = PrintStore(applicationContext)
        try { store.prune() } catch (_: Exception) { }
        val pending = store.pendingCallbacks(50)
        if (pending.isEmpty()) return Result.success()

        var hadFailure = false
        for (event in pending) {
            try {
                CallbackClient.post(event)
                store.markCallbackDelivered(event)
            } catch (error: CallbackPermanentException) {
                store.markCallbackAbandoned(event, error.message ?: "ditolak server")
            } catch (error: Exception) {
                if (event.attempts + 1 >= MAX_ATTEMPTS) {
                    store.markCallbackAbandoned(event, "melebihi $MAX_ATTEMPTS percobaan: ${error.message}")
                } else {
                    hadFailure = true
                    store.markCallbackFailed(event, error.message ?: error.javaClass.simpleName)
                }
            }
        }
        return if (hadFailure || store.hasPendingCallbacks()) Result.retry() else Result.success()
    }
}

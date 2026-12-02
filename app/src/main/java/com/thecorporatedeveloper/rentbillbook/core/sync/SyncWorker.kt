package com.thecorporatedeveloper.rentbillbook.core.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.thecorporatedeveloper.rentbillbook.RentBillBookApp
import com.thecorporatedeveloper.rentbillbook.core.firebase.DeviceRevokedException
import java.util.concurrent.TimeUnit

class SyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val landlordId = inputData.getString(KEY_LANDLORD_ID) ?: return Result.success()
        val app = applicationContext as? RentBillBookApp ?: return Result.failure()
        if (!app.container.pinSecurityManager.isAutoSyncEnabled()) {
            return Result.success()
        }
        val deviceId = app.container.pinSecurityManager.getOrCreateDeviceId()
        val syncResult = app.container.syncService.syncAll(landlordId, deviceId)
        if (!app.container.pinSecurityManager.isAutoSyncEnabled()) {
            return Result.success()
        }
        return when {
            syncResult.isSuccess -> {
                runCatching {
                    app.container.repository.reconcileAndProcessReminders(
                        landlordId = landlordId,
                        emitDueNotifications = false
                    )
                }
                // Schedule exponential backoff retry if any queue item still failed while Auto Sync is ON
                val stillHasPending = runCatching {
                    app.container.pinSecurityManager.isAutoSyncEnabled() &&
                        app.container.syncService.hasPendingOrFailedWork(landlordId)
                }.getOrDefault(false)
                if (stillHasPending && runAttemptCount < MAX_BACKOFF_ATTEMPTS) {
                    Result.retry()
                } else {
                    Result.success()
                }
            }
            syncResult.exceptionOrNull() is DeviceRevokedException -> Result.failure()
            else -> {
                if (runAttemptCount < MAX_BACKOFF_ATTEMPTS) Result.retry() else Result.failure()
            }
        }
    }

    companion object {
        const val KEY_LANDLORD_ID = "landlord_id"
        private const val MAX_BACKOFF_ATTEMPTS = 5
        private const val UNIQUE_ONE_TIME = "rentbillbook_sync_now"
        private const val UNIQUE_PERIODIC = "rentbillbook_sync_periodic"

        fun enqueueNow(context: Context, landlordId: String) {
            try {
                val app = context.applicationContext as? RentBillBookApp
                if (app != null) {
                    val enabled = kotlinx.coroutines.runBlocking {
                        app.container.pinSecurityManager.isAutoSyncEnabled()
                    }
                    if (!enabled) return
                }
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val req = OneTimeWorkRequestBuilder<SyncWorker>()
                    .setConstraints(constraints)
                    .setInputData(Data.Builder().putString(KEY_LANDLORD_ID, landlordId).build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                    .build()
                WorkManager.getInstance(context).enqueueUniqueWork(
                    UNIQUE_ONE_TIME,
                    ExistingWorkPolicy.APPEND_OR_REPLACE,
                    req
                )
            } catch (_: Exception) {
                // Safe no-op in unit test contexts where WorkManager isn't initialized
            }
        }

        fun schedulePeriodic(context: Context, landlordId: String) {
            try {
                val app = context.applicationContext as? RentBillBookApp
                if (app != null) {
                    val enabled = kotlinx.coroutines.runBlocking {
                        app.container.pinSecurityManager.isAutoSyncEnabled()
                    }
                    if (!enabled) {
                        cancelAllScheduledSync(context)
                        return
                    }
                }
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val req = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
                    .setConstraints(constraints)
                    .setInputData(Data.Builder().putString(KEY_LANDLORD_ID, landlordId).build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                    .build()
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    UNIQUE_PERIODIC,
                    ExistingPeriodicWorkPolicy.KEEP,
                    req
                )
            } catch (_: Exception) {
                // Safe no-op in unit test contexts
            }
        }

        fun cancelAllScheduledSync(context: Context) {
            try {
                val wm = WorkManager.getInstance(context)
                wm.cancelUniqueWork(UNIQUE_ONE_TIME)
                wm.cancelUniqueWork(UNIQUE_PERIODIC)
            } catch (_: Exception) {
                // Safe no-op in unit test contexts
            }
        }
    }
}

package com.samsung.android.health.sdk.sample.healthdiary.medication

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.samsung.android.health.sdk.sample.healthdiary.repository.MedicationRepository
import java.util.concurrent.TimeUnit

/**
 * Fetches the user's medications and reschedules grouped AlarmManager
 * alarms (one per HH:mm slot). Runs:
 *  - one-time on app launch
 *  - every 24h as a safety net
 *  - on demand after create/update/delete of a medication
 */
class MedicationSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val TAG = "MedicationSyncWorker"
        private const val UNIQUE_ONE_TIME = "medication_sync_once"
        private const val UNIQUE_PERIODIC = "medication_sync_periodic"

        fun enqueueOnce(context: Context) {
            val request = OneTimeWorkRequestBuilder<MedicationSyncWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_ONE_TIME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun enqueuePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<MedicationSyncWorker>(
                24, TimeUnit.HOURS
            ).setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            ).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }

    override suspend fun doWork(): Result {
        return try {
            val repo = MedicationRepository(applicationContext)
            val result = repo.getMedications()
            result.fold(
                onSuccess = { meds ->
                    MedicationAlarmScheduler.reschedule(applicationContext, meds)
                    Log.i(TAG, "Synced ${meds.size} medications and rescheduled alarms")
                    Result.success()
                },
                onFailure = { err ->
                    Log.w(TAG, "Failed to fetch medications", err)
                    Result.retry()
                }
            )
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error during medication sync", e)
            Result.retry()
        }
    }
}

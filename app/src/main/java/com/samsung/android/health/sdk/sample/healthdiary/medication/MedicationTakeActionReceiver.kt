package com.samsung.android.health.sdk.sample.healthdiary.medication

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.samsung.android.health.sdk.sample.healthdiary.api.models.TakeMedicationBatchItem
import com.samsung.android.health.sdk.sample.healthdiary.repository.MedicationRepository
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch

/**
 * Handles the "Ya los tomé" action from the grouped medication
 * notification. Calls POST /medications/take-batch with every pill of
 * the slot so the backend records all takes and fires a SINGLE batched
 * event to the caregiver.
 */
class MedicationTakeActionReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "MedTakeAction"
        private const val NOTIFICATION_ID_BASE = 4000
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != MedicationAlarmReceiver.ACTION_TAKE) return

        val slot = intent.getStringExtra(MedicationAlarmScheduler.EXTRA_SLOT_TIME) ?: return
        val ids = intent.getStringArrayExtra(MedicationAlarmScheduler.EXTRA_MEDICATION_IDS)
            ?: emptyArray()
        if (ids.isEmpty()) {
            Log.w(TAG, "Take action without medication ids; dismissing notification")
            dismissNotification(context, slot)
            return
        }

        // Dismiss right away for snappy UX; the backend write happens async.
        dismissNotification(context, slot)

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        @OptIn(DelicateCoroutinesApi::class)
        GlobalScope.launch(Dispatchers.IO) {
            try {
                val repo = MedicationRepository(appContext)
                val items = ids.map { medicationId ->
                    TakeMedicationBatchItem(
                        medicationId = medicationId,
                        scheduledTime = slot
                    )
                }
                val result = repo.takeMedicationBatch(
                    items = items,
                    scheduledTime = slot
                )
                result.fold(
                    onSuccess = { resp ->
                        Log.i(TAG, "Batch take OK slot=$slot count=${resp.count}")
                    },
                    onFailure = { err ->
                        Log.e(TAG, "Batch take failed slot=$slot ids=${ids.size}", err)
                    }
                )
            } catch (e: Exception) {
                Log.e(TAG, "Unexpected error confirming batch take", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun dismissNotification(context: Context, slot: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NOTIFICATION_ID_BASE + (slot.hashCode() and 0x0FFF))
    }
}

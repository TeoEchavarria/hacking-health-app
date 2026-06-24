package com.samsung.android.health.sdk.sample.healthdiary.medication

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import com.samsung.android.health.sdk.sample.healthdiary.HealthDiaryApp
import com.samsung.android.health.sdk.sample.healthdiary.R
import com.samsung.android.health.sdk.sample.healthdiary.api.RetrofitClient
import com.samsung.android.health.sdk.sample.healthdiary.utils.TokenManager
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch

/**
 * Triggered by AlarmManager when a medication slot is due.
 *
 * Posts a SINGLE notification grouping every pill scheduled for the slot
 * with a "Ya los tomé" action. Reschedules the same alarm for next day.
 */
class MedicationAlarmReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "MedicationAlarmReceiver"
        const val ACTION_TAKE = "com.samsung.android.health.sdk.sample.healthdiary.medication.TAKE"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != MedicationAlarmScheduler.ACTION_MEDICATION_REMINDER) return

        val slot = intent.getStringExtra(MedicationAlarmScheduler.EXTRA_SLOT_TIME) ?: return
        val ids = intent.getStringArrayExtra(MedicationAlarmScheduler.EXTRA_MEDICATION_IDS)
            ?: emptyArray()
        val names = intent.getStringArrayExtra(MedicationAlarmScheduler.EXTRA_MEDICATION_NAMES)
            ?: emptyArray()

        if (ids.isEmpty()) {
            Log.w(TAG, "Alarm fired with no medication ids; skipping notification (slot=$slot)")
        } else {
            postGroupedNotification(context, slot, ids, names)
        }

        // Reschedule for next day. We refresh medication state in background
        // via the worker, but rescheduling here keeps daily reminders alive
        // even if the worker is delayed.
        rescheduleNextDay(context, slot, ids, names)
    }

    private fun postGroupedNotification(
        context: Context,
        slot: String,
        ids: Array<String>,
        names: Array<String>
    ) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val count = ids.size
        val title = if (count > 1) {
            "Hora de tus medicamentos ($slot)"
        } else {
            "Hora de tu medicamento ($slot)"
        }
        val namesPreview = names.filter { it.isNotBlank() }.joinToString(", ")
        val body = when {
            count > 1 && namesPreview.isNotBlank() ->
                "$namesPreview · $count medicamentos"
            count > 1 -> "$count medicamentos"
            namesPreview.isNotBlank() -> namesPreview
            else -> "Toca para confirmar"
        }

        // Full-screen alarm activity: rings + shows OVER the lock screen, so the
        // elder is actively alerted (not just a silent notification in the shade).
        val alarmActivityIntent = Intent(context, MedicationAlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MedicationAlarmScheduler.EXTRA_SLOT_TIME, slot)
            putExtra(MedicationAlarmScheduler.EXTRA_MEDICATION_IDS, ids)
            putExtra(MedicationAlarmScheduler.EXTRA_MEDICATION_NAMES, names)
        }
        val alarmActivityPendingIntent = PendingIntent.getActivity(
            context,
            MedicationAlarmScheduler.notificationIdFor(slot),
            alarmActivityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // "Ya los tomé" action → broadcast to MedicationTakeActionReceiver
        val takeIntent = Intent(context, MedicationTakeActionReceiver::class.java).apply {
            action = ACTION_TAKE
            putExtra(MedicationAlarmScheduler.EXTRA_SLOT_TIME, slot)
            putExtra(MedicationAlarmScheduler.EXTRA_MEDICATION_IDS, ids)
            putExtra(MedicationAlarmScheduler.EXTRA_MEDICATION_NAMES, names)
        }
        val takePendingIntent = PendingIntent.getBroadcast(
            context,
            MedicationAlarmScheduler.notificationIdFor(slot),
            takeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val actionLabel = if (count > 1) "Ya los tomé" else "Ya la tomé"
        val notification = NotificationCompat.Builder(context, HealthDiaryApp.CHANNEL_MEDICATION_ALARM)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setAutoCancel(true)
            .setContentIntent(alarmActivityPendingIntent)
            .setFullScreenIntent(alarmActivityPendingIntent, true)
            .addAction(0, actionLabel, takePendingIntent)
            .build()

        notificationManager.notify(MedicationAlarmScheduler.notificationIdFor(slot), notification)
        Log.i(TAG, "Posted full-screen medication alarm slot=$slot count=$count")
    }

    private fun rescheduleNextDay(
        context: Context,
        slot: String,
        ids: Array<String>,
        names: Array<String>
    ) {
        // We don't have Medication objects here, so we re-run a lightweight
        // remote fetch in the background to re-sync the full alarm grid.
        // This also covers cases where the user just added/removed a pill.
        @OptIn(DelicateCoroutinesApi::class)
        GlobalScope.launch(Dispatchers.IO) {
            try {
                val token = TokenManager.getToken()
                if (token.isNullOrEmpty()) {
                    Log.w(TAG, "No token available for reschedule, doing best-effort")
                    return@launch
                }
                val response = RetrofitClient.medicationApiService.getMedications(
                    authorization = "Bearer $token"
                )
                val meds = if (response.isSuccessful) response.body().orEmpty() else emptyList()
                if (meds.isNotEmpty()) {
                    MedicationAlarmScheduler.reschedule(context, meds)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Reschedule fetch failed; falling back to next-day for this slot", e)
                // Fallback: schedule same slot for next day so we don't lose reminders.
                MedicationAlarmScheduler.scheduleSlot(context, slot, emptyList())
            }
        }
    }
}

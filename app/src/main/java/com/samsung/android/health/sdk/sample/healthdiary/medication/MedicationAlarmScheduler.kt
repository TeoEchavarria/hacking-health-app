package com.samsung.android.health.sdk.sample.healthdiary.medication

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.samsung.android.health.sdk.sample.healthdiary.api.models.Medication
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Schedules ONE AlarmManager entry per unique reminder slot (HH:mm),
 * grouping every medication scheduled at the same time into a single
 * alarm. The user receives one notification "Hora de tus medicamentos
 * (08:00) · Aspirina, Metformina, …" instead of one per pill.
 */
object MedicationAlarmScheduler {

    private const val TAG = "MedicationAlarmScheduler"
    const val ACTION_MEDICATION_REMINDER =
        "com.samsung.android.health.sdk.sample.healthdiary.medication.REMINDER"
    const val EXTRA_SLOT_TIME = "slot_time"
    const val EXTRA_MEDICATION_IDS = "medication_ids"
    const val EXTRA_MEDICATION_NAMES = "medication_names"

    private const val REQUEST_CODE_PREFIX = "medication_alarm_"

    /**
     * Cancels every previously scheduled medication alarm and reschedules
     * one alarm per distinct slot present in [medications]. Should be
     * called by the sync worker after the medication list is refreshed.
     */
    fun reschedule(context: Context, medications: List<Medication>) {
        cancelAll(context)

        // Group active medications by reminder slot (HH:mm).
        val grouped = mutableMapOf<String, MutableList<Medication>>()
        medications
            .filter { it.isActive }
            .forEach { med ->
                med.scheduledTimes()
                    .map { it.trim() }
                    .filter { it.matches(Regex("^\\d{1,2}:\\d{2}$")) }
                    .distinct()
                    .forEach { slot ->
                        grouped.getOrPut(normalizeSlot(slot)) { mutableListOf() }.add(med)
                    }
            }

        if (grouped.isEmpty()) {
            Log.i(TAG, "No medication slots to schedule")
            persistKnownSlots(context, emptySet())
            return
        }

        grouped.forEach { (slot, meds) ->
            scheduleSlot(context, slot, meds)
        }
        persistKnownSlots(context, grouped.keys)
        Log.i(TAG, "Scheduled ${grouped.size} medication slot alarm(s)")
    }

    /**
     * Schedules a single alarm for [slotTime] (HH:mm) covering [medications].
     * Used both by [reschedule] and by the receiver to set the next-day alarm.
     */
    fun scheduleSlot(context: Context, slotTime: String, medications: List<Medication>) {
        val normalized = normalizeSlot(slotTime)
        val triggerMillis = nextTriggerMillis(normalized) ?: return

        val medicationIds = medications.map { it.id }.distinct().toTypedArray()
        val medicationNames = medications.map { it.name }.distinct().toTypedArray()

        val intent = Intent(context, MedicationAlarmReceiver::class.java).apply {
            action = ACTION_MEDICATION_REMINDER
            putExtra(EXTRA_SLOT_TIME, normalized)
            putExtra(EXTRA_MEDICATION_IDS, medicationIds)
            putExtra(EXTRA_MEDICATION_NAMES, medicationNames)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCodeFor(normalized),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        try {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                    if (alarmManager.canScheduleExactAlarms()) {
                        alarmManager.setAlarmClock(
                            AlarmManager.AlarmClockInfo(triggerMillis, pendingIntent),
                            pendingIntent
                        )
                    } else {
                        alarmManager.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            triggerMillis,
                            pendingIntent
                        )
                    }
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.M -> {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerMillis,
                        pendingIntent
                    )
                }
                else -> {
                    alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
                }
            }
            Log.i(
                TAG,
                "Slot $normalized scheduled (meds=${medicationIds.size}, trigger=$triggerMillis)"
            )
        } catch (e: SecurityException) {
            Log.e(TAG, "Cannot schedule exact alarm for slot $normalized", e)
        }
    }

    /**
     * Re-fire the alarm for [slotTime] in [minutes] minutes ("Posponer").
     * Uses a separate request code so it doesn't disturb the daily slot alarm,
     * and carries the same pills so the snoozed alarm rings with the same info.
     */
    fun scheduleSnooze(
        context: Context,
        slotTime: String,
        medicationIds: Array<String>,
        medicationNames: Array<String>,
        minutes: Int = 10
    ) {
        val normalized = normalizeSlot(slotTime)
        val triggerMillis = System.currentTimeMillis() + minutes * 60_000L

        val intent = Intent(context, MedicationAlarmReceiver::class.java).apply {
            action = ACTION_MEDICATION_REMINDER
            putExtra(EXTRA_SLOT_TIME, normalized)
            putExtra(EXTRA_MEDICATION_IDS, medicationIds)
            putExtra(EXTRA_MEDICATION_NAMES, medicationNames)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            snoozeRequestCodeFor(normalized),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarmManager.canScheduleExactAlarms()) {
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerMillis, pendingIntent),
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerMillis,
                    pendingIntent
                )
            }
            Log.i(TAG, "Snoozed slot $normalized for $minutes min")
        } catch (e: SecurityException) {
            Log.e(TAG, "Cannot schedule snooze for slot $normalized", e)
        }
    }

    /**
     * Stable notification id for a slot's alarm — shared by the receiver (post),
     * the take-action receiver (dismiss) and the full-screen activity (dismiss),
     * so all three address the exact same notification.
     */
    fun notificationIdFor(slot: String): Int = 4000 + (slot.hashCode() and 0x0FFF)

    /**
     * Cancels every alarm whose slot was previously persisted by
     * [persistKnownSlots]. Safe to call repeatedly.
     */
    fun cancelAll(context: Context) {
        val slots = readKnownSlots(context)
        if (slots.isEmpty()) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        slots.forEach { slot ->
            val intent = Intent(context, MedicationAlarmReceiver::class.java).apply {
                action = ACTION_MEDICATION_REMINDER
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCodeFor(slot),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(pendingIntent)
        }
        persistKnownSlots(context, emptySet())
        Log.i(TAG, "Cancelled ${slots.size} medication alarm(s)")
    }

    private fun normalizeSlot(slot: String): String {
        val parts = slot.split(":")
        if (parts.size != 2) return slot
        val hour = parts[0].toIntOrNull() ?: return slot
        val minute = parts[1].toIntOrNull() ?: return slot
        return String.format("%02d:%02d", hour, minute)
    }

    private fun nextTriggerMillis(slotTime: String): Long? {
        return try {
            val (hour, minute) = slotTime.split(":").let {
                it[0].toInt() to it[1].toInt()
            }
            val now = LocalDateTime.now()
            var trigger = LocalDateTime.of(LocalDate.now(), LocalTime.of(hour, minute))
            if (!trigger.isAfter(now)) {
                trigger = trigger.plusDays(1)
            }
            trigger.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        } catch (e: Exception) {
            Log.w(TAG, "Invalid slot time: $slotTime", e)
            null
        }
    }

    private fun requestCodeFor(slot: String): Int =
        ("$REQUEST_CODE_PREFIX$slot").hashCode() and 0x7FFFFFFF

    private fun snoozeRequestCodeFor(slot: String): Int =
        ("medication_snooze_$slot").hashCode() and 0x7FFFFFFF

    private fun persistKnownSlots(context: Context, slots: Set<String>) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_SLOTS, slots)
            .apply()
    }

    private fun readKnownSlots(context: Context): Set<String> {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_SLOTS, emptySet())
            ?: emptySet()
    }

    private const val PREFS_NAME = "medication_alarms"
    private const val KEY_SLOTS = "known_slots"
}

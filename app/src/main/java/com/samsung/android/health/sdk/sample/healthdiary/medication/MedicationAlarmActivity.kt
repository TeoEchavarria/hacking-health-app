package com.samsung.android.health.sdk.sample.healthdiary.medication

import android.app.KeyguardManager
import android.app.NotificationManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.SandboxOnSurface
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.SandboxOnSurfaceVariant
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.SandboxPrimary
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.SandboxSuccessDark

/**
 * Full-screen, ringing medication alarm shown to the PATIENT when a pill slot
 * is due. Launched via a full-screen-intent notification from
 * [MedicationAlarmReceiver], so it appears OVER the lock screen and turns the
 * screen on — unlike a plain notification, it actively tells the elder it is
 * time to take their medicine.
 *
 * Owns a looping alarm sound (USAGE_ALARM) + vibration while visible. The big
 * "Ya me la tomé" button confirms the take (reusing the same batch flow as the
 * notification action) and "Posponer" re-rings in 10 minutes.
 */
class MedicationAlarmActivity : ComponentActivity() {

    companion object {
        private const val TAG = "MedAlarmActivity"
        const val EXTRA_SLOT = MedicationAlarmScheduler.EXTRA_SLOT_TIME
        const val EXTRA_IDS = MedicationAlarmScheduler.EXTRA_MEDICATION_IDS
        const val EXTRA_NAMES = MedicationAlarmScheduler.EXTRA_MEDICATION_NAMES

        /** Stop ringing automatically after this long so it never plays forever. */
        private const val AUTO_STOP_MS = 120_000L
    }

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private val autoStop = Handler(Looper.getMainLooper())

    private var slot: String = ""
    private var ids: Array<String> = emptyArray()
    private var names: Array<String> = emptyArray()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Show over the lock screen and wake the screen, like a real alarm.
        showOverLockScreen()

        slot = intent.getStringExtra(EXTRA_SLOT).orEmpty()
        ids = intent.getStringArrayExtra(EXTRA_IDS) ?: emptyArray()
        names = intent.getStringArrayExtra(EXTRA_NAMES) ?: emptyArray()

        setContent {
            MaterialTheme {
                AlarmScreen(
                    slot = slot,
                    names = names.filter { it.isNotBlank() },
                    onTaken = ::onTaken,
                    onSnooze = ::onSnooze,
                )
            }
        }

        startRinging()
        autoStop.postDelayed({ stopRinging() }, AUTO_STOP_MS)
    }

    override fun onDestroy() {
        autoStop.removeCallbacksAndMessages(null)
        stopRinging()
        super.onDestroy()
    }

    /** "Ya me la tomé": reuse the same batch-take path as the notification action. */
    private fun onTaken() {
        stopRinging()
        if (ids.isNotEmpty()) {
            val takeIntent = android.content.Intent(this, MedicationTakeActionReceiver::class.java).apply {
                action = MedicationAlarmReceiver.ACTION_TAKE
                putExtra(EXTRA_SLOT, slot)
                putExtra(EXTRA_IDS, ids)
                putExtra(EXTRA_NAMES, names)
            }
            sendBroadcast(takeIntent)
        }
        cancelAlarmNotification()
        finish()
    }

    /** "Posponer 10 min": re-ring in 10 minutes and dismiss. */
    private fun onSnooze() {
        stopRinging()
        MedicationAlarmScheduler.scheduleSnooze(this, slot, ids, names, minutes = 10)
        cancelAlarmNotification()
        finish()
    }

    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        (getSystemService(KEYGUARD_SERVICE) as? KeyguardManager)
            ?.requestDismissKeyguard(this, null)
    }

    private fun startRinging() {
        val uri: Uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        try {
            player = MediaPlayer().apply {
                setDataSource(this@MedicationAlarmActivity, uri)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                isLooping = true
                prepare()
                start()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Could not play alarm sound", e)
        }

        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(VibratorManager::class.java))?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(VIBRATOR_SERVICE) as? Vibrator
        }
        vibrator = vib
        val pattern = longArrayOf(0, 700, 600)
        try {
            vib?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } catch (e: Exception) {
            Log.w(TAG, "Vibration failed", e)
        }
    }

    private fun stopRinging() {
        try {
            player?.let { if (it.isPlaying) it.stop() }
            player?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping player", e)
        }
        player = null
        vibrator?.cancel()
        vibrator = null
    }

    private fun cancelAlarmNotification() {
        (getSystemService(NOTIFICATION_SERVICE) as? NotificationManager)
            ?.cancel(MedicationAlarmScheduler.notificationIdFor(slot))
    }
}

@Composable
private fun AlarmScreen(
    slot: String,
    names: List<String>,
    onTaken: () -> Unit,
    onSnooze: () -> Unit,
) {
    val plural = names.size > 1
    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFFFFFDF7)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(text = "💊", fontSize = 96.sp)
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = if (plural) "¡Es hora de tus medicamentos!" else "¡Es hora de tu medicamento!",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = SandboxOnSurface,
                textAlign = TextAlign.Center,
            )
            if (slot.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = slot,
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Bold,
                    color = SandboxPrimary,
                )
            }
            if (names.isNotEmpty()) {
                Spacer(modifier = Modifier.height(20.dp))
                names.forEach { name ->
                    Text(
                        text = name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = SandboxOnSurface,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Spacer(modifier = Modifier.height(40.dp))

            Button(
                onClick = onTaken,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(80.dp),
                shape = RoundedCornerShape(22.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SandboxSuccessDark),
            ) {
                Text(
                    text = if (plural) "Ya me las tomé" else "Ya me la tomé",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedButton(
                onClick = onSnooze,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp),
                shape = RoundedCornerShape(22.dp),
            ) {
                Text(
                    text = "Posponer 10 minutos",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SandboxOnSurfaceVariant,
                )
            }
        }
    }
}

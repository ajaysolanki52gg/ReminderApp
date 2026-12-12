package com.reminderapp.notification

import android.app.KeyguardManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.text.TextUtils
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reminderapp.data.repository.AppSettings
import com.reminderapp.data.repository.ReminderRepository
import com.reminderapp.data.repository.SettingsRepository
import com.reminderapp.domain.model.ReminderStatus
import com.reminderapp.scheduler.ReminderScheduler
import com.reminderapp.ui.components.SnoozeSelector
import com.reminderapp.ui.theme.GlassBackdrop
import com.reminderapp.ui.theme.ReminderAppTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import javax.inject.Inject

@AndroidEntryPoint
class AlarmActivity : ComponentActivity() {

    @Inject lateinit var repository: ReminderRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var notificationHelper: NotificationHelper
    @Inject lateinit var scheduler: ReminderScheduler

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setupLockScreenFlags()

        val reminderId = intent.getLongExtra(ReminderScheduler.EXTRA_REMINDER_ID, -1L)
        val title = intent.getStringExtra(ReminderScheduler.EXTRA_REMINDER_TITLE) ?: "Reminder"
        val description = intent.getStringExtra(ReminderScheduler.EXTRA_REMINDER_DESCRIPTION) ?: ""

        startAlarmSound()
        startVibration()

        setContent {
            val settings by settingsRepository.settings.collectAsState(initial = AppSettings())
            ReminderAppTheme(
                themeMode = settings.themeMode,
                themePalette = settings.themePalette
            ) {
                AlarmScreen(
                    title = title,
                    description = description,
                    onDismiss = {
                        stopAlarm()
                        if (reminderId != -1L) {
                            CoroutineScope(Dispatchers.IO).launch {
                                repository.updateStatus(reminderId, ReminderStatus.MISSED)
                                val reminder = repository.getReminderById(reminderId)
                                reminder?.let { scheduler.resumeSeries(it) }
                            }
                            notificationHelper.cancelNotification(reminderId)
                        }
                        finish()
                    },
                    onComplete = {
                        stopAlarm()
                        if (reminderId != -1L) {
                            CoroutineScope(Dispatchers.IO).launch {
                                repository.updateStatus(reminderId, ReminderStatus.COMPLETED)
                                val reminder = repository.getReminderById(reminderId)
                                reminder?.let { scheduler.resumeSeries(it) }
                            }
                            notificationHelper.cancelNotification(reminderId)
                        }
                        finish()
                    },
                    onSnoozeMinutes = { minutes ->
                        stopAlarm()
                        if (reminderId != -1L) {
                            CoroutineScope(Dispatchers.IO).launch {
                                scheduler.snooze(reminderId, minutes)
                            }
                            notificationHelper.cancelNotification(reminderId)
                        }
                        finish()
                    },
                    onSnoozeDateTime = { dateTime ->
                        stopAlarm()
                        if (reminderId != -1L) {
                            CoroutineScope(Dispatchers.IO).launch {
                                scheduler.snooze(reminderId, dateTime)
                            }
                            notificationHelper.cancelNotification(reminderId)
                        }
                        finish()
                    }
                )
            }
        }
    }

    private fun setupLockScreenFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val keyguardManager = getSystemService(KeyguardManager::class.java)
            keyguardManager?.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }
    }

    private fun startAlarmSound() {
        val candidateUris = listOfNotNull(
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        )
        val alarmAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        for (uri in candidateUris) {
            try {
                val player = MediaPlayer().apply {
                    setAudioAttributes(alarmAttributes)
                    setDataSource(this@AlarmActivity, uri)
                    isLooping = true
                    prepare()
                    start()
                }
                mediaPlayer = player
                return
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        showRingtoneLoadFailedToast("Could not load alarm sound (vibration only)")
    }
    
    private fun showRingtoneLoadFailedToast(message: String?) {
        val toast = Toast.makeText(
            this@AlarmActivity,
            message ?: "Could not load alarm sound (vibration only)",
            Toast.LENGTH_SHORT
        )
        toast.show()
    }

    private fun startVibration() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = getSystemService(VibratorManager::class.java)
                vibrator = vibratorManager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                vibrator = getSystemService(VIBRATOR_SERVICE) as Vibrator
            }
            val pattern = longArrayOf(0, 500, 500, 500)
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun stopAlarm() {
        runCatching {
            mediaPlayer?.let { player ->
                if (player.isPlaying) {
                    player.stop()
                }
                player.release()
            }
        }
        mediaPlayer = null
        runCatching { vibrator?.cancel() }
    }

    override fun onDestroy() {
        stopAlarm()
        super.onDestroy()
    }
}

@Composable
private fun AlarmScreen(
    title: String,
    description: String,
    onDismiss: () -> Unit,
    onComplete: () -> Unit,
    onSnoozeMinutes: (Int) -> Unit,
    onSnoozeDateTime: (LocalDateTime) -> Unit
) {
    var showSnoozeOptions by remember { mutableStateOf(false) }

    GlassBackdrop {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
            modifier = Modifier.padding(32.dp)
        ) {
            PulsingAlarmOrb()

            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            if (description.isNotEmpty()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = onComplete,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Text("Mark Complete", fontSize = 16.sp)
            }

            if (!showSnoozeOptions) {
                OutlinedButton(
                    onClick = { showSnoozeOptions = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Snooze", fontSize = 16.sp)
                }

                TextButton(onClick = onDismiss) {
                    Text("Dismiss", color = MaterialTheme.colorScheme.error)
                }
            } else {
                SnoozeSelector(
                    title = title,
                    onSnoozeMinutes = onSnoozeMinutes,
                    onSnoozeDateTime = onSnoozeDateTime,
                    onCancel = { showSnoozeOptions = false }
                )
            }
        }
        }
    }
}

@Composable
private fun PulsingAlarmOrb() {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val infiniteTransition = rememberInfiniteTransition(label = "alarmPulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse"
    )

    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(160.dp)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val baseRadius = 46.dp.toPx()
            listOf(0f, 0.5f).forEach { offset ->
                val phase = (pulse + offset) % 1f
                val r = baseRadius + phase * 34.dp.toPx()
                drawCircle(
                    color = (if (offset == 0f) primary else secondary).copy(alpha = (1f - phase) * 0.28f),
                    radius = r
                )
            }
        }
        Surface(
            modifier = Modifier.size(92.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Alarm,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(48.dp)
                )
            }
        }
    }
}

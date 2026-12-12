package com.reminderapp.notification

import android.app.KeyguardManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.reminderapp.data.repository.AppSettings
import com.reminderapp.data.repository.ReminderRepository
import com.reminderapp.data.repository.SettingsRepository
import com.reminderapp.scheduler.ReminderScheduler
import com.reminderapp.ui.components.SnoozeSelector
import com.reminderapp.ui.theme.ReminderAppTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import javax.inject.Inject

@AndroidEntryPoint
class SnoozeActivity : ComponentActivity() {

    @Inject lateinit var repository: ReminderRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var scheduler: ReminderScheduler
    @Inject lateinit var notificationHelper: NotificationHelper

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        setupLockScreenFlags()

        val reminderId = intent.getLongExtra(ReminderScheduler.EXTRA_REMINDER_ID, -1L)
        if (reminderId == -1L) {
            finish()
            return
        }

        lifecycleScope.launch {
            try {
                val reminder = withTimeout(2000L) {
                    withContext(Dispatchers.IO) {
                        repository.getReminderById(reminderId)
                    }
                }
                if (reminder == null) {
                    showErrorDialog(
                        title = "Could not load reminder",
                        message = "The reminder could not be found."
                    )
                } else {
                    setContent {
                        val settings by settingsRepository.settings.collectAsState(initial = AppSettings())
                        ReminderAppTheme(
                            themeMode = settings.themeMode,
                            themePalette = settings.themePalette
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                            ) {
                                SnoozeSelector(
                                    title = reminder.title,
                                    onSnoozeMinutes = { minutes ->
                                        lifecycleScope.launch {
                                            withContext(Dispatchers.IO + NonCancellable) {
                                                scheduler.snooze(reminderId, minutes)
                                            }
                                            notificationHelper.cancelNotification(reminderId)
                                            finish()
                                        }
                                    },
                                    onSnoozeDateTime = { dateTime ->
                                        lifecycleScope.launch {
                                            withContext(Dispatchers.IO + NonCancellable) {
                                                scheduler.snooze(reminderId, dateTime)
                                            }
                                            notificationHelper.cancelNotification(reminderId)
                                            finish()
                                        }
                                    },
                                    onCancel = { finish() }
                                )
                            }
                        }
                    }
                }
            } catch (_: TimeoutCancellationException) {
                showErrorDialog(
                    title = "Timeout occurred",
                    message = "The database could not respond within the allowed time."
                )
            } catch (_: Exception) {
                finish()
            }
        }
    }

    private fun showErrorDialog(title: String, message: String) {
        setContent {
            val settings by settingsRepository.settings.collectAsState(initial = AppSettings())
            ReminderAppTheme(
                themeMode = settings.themeMode,
                themePalette = settings.themePalette
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                ) {
                    AlertDialog(
                        onDismissRequest = { finish() },
                        title = { Text(title) },
                        text = {
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodyLarge
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = { finish() }) {
                                Text("OK")
                            }
                        }
                    )
                }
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
}

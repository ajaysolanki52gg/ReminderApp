package com.reminderapp

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.compose.rememberNavController
import com.reminderapp.data.repository.AppSettings
import com.reminderapp.data.repository.SettingsRepository
import com.reminderapp.ui.ReminderNavGraph
import com.reminderapp.ui.theme.ReminderAppTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var settingsRepository: SettingsRepository

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Permission result handled silently */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Request notification permission on Android 13+. This applies to both Notification and
        // Alarm modes, so it's requested unconditionally; the alarm-only exact-alarm /
        // full-screen-intent permissions are requested contextually instead, from AddReminderScreen
        // and SettingsScreen, only when the user actually picks Alarm mode.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            val settings by settingsRepository.settings.collectAsState(initial = AppSettings())
            ReminderAppTheme(
                themeMode = settings.themeMode,
                themePalette = settings.themePalette
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val navController = rememberNavController()
                    ReminderNavGraph(navController = navController)
                }
            }
        }
    }
}
